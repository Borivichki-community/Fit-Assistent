#!/usr/bin/env python3
"""По одному короткому запросу каждому включённому поставщику ИИ. Ключи не печатаются.

Расходует по одному запросу из квоты каждого поставщика; дневные лимиты приложения не трогает.
"""
import base64
import json
import subprocess
import urllib.error
import urllib.request

NAMESPACE = "budget-nutritionist"
PROMPT = 'Верни JSON: {"ok": true}'
TIMEOUT = 40


def kubectl(*arguments):
    return subprocess.run(["k3s", "kubectl", "-n", NAMESPACE, *arguments],
                          check=True, capture_output=True, text=True).stdout


def secrets():
    data = json.loads(kubectl("get", "secret", "recipe-llm", "-o", "json")).get("data", {})
    return {name: base64.b64decode(value).decode().strip() for name, value in data.items()}


def gemini_model():
    path = '{.spec.template.spec.containers[0].env[?(@.name=="RECIPE_LLM_MODEL")].value}'
    return kubectl("get", "deployment", "recipe-ai-service", "-o", "jsonpath=" + path).strip()


def providers(keys):
    """Имя, адрес, заголовки и тело запроса каждого поставщика, для которого заданы ключи."""
    if keys.get("api-key"):
        model = gemini_model() or "gemini-flash-lite-latest"
        yield ("gemini", model,
               f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent",
               {"x-goog-api-key": keys["api-key"]},
               {"contents": [{"parts": [{"text": PROMPT}]}]})
    open_ai = []
    if keys.get("groq-api-key"):
        open_ai.append(("groq", "https://api.groq.com/openai/v1", keys.get("groq-model", "openai/gpt-oss-120b"), keys["groq-api-key"]))
    if keys.get("cloudflare-api-token") and keys.get("cloudflare-account-id"):
        base = f"https://api.cloudflare.com/client/v4/accounts/{keys['cloudflare-account-id']}/ai/v1"
        open_ai.append(("cloudflare", base, keys.get("cloudflare-model", "@cf/google/gemma-4-26b-a4b-it"), keys["cloudflare-api-token"]))
    if keys.get("openrouter-api-key"):
        open_ai.append(("openrouter", "https://openrouter.ai/api/v1", keys.get("openrouter-model", "openrouter/free"), keys["openrouter-api-key"]))
    if keys.get("ollama-url"):
        open_ai.append(("ollama", keys["ollama-url"], keys.get("ollama-model", "qwen3:8b"), ""))
    if keys.get("custom-url") and keys.get("custom-model"):
        open_ai.append(("custom", keys["custom-url"], keys["custom-model"], keys.get("custom-api-key", "")))
    for name, base, model, key in open_ai:
        headers = {"Authorization": f"Bearer {key}"} if key else {}
        body = {"model": model, "messages": [{"role": "user", "content": PROMPT}], "max_tokens": 600}
        yield name, model, base.rstrip("/") + "/chat/completions", headers, body


def answer(name, reply):
    if name == "gemini":
        parts = reply["candidates"][0]["content"]["parts"]
        return "".join(part.get("text", "") for part in parts)
    return reply["choices"][0]["message"].get("content") or ""


def hide(text, keys):
    for value in keys.values():
        if len(value) > 6:
            text = text.replace(value, "***")
    return " ".join(text.split())


def ask(name, url, headers, body):
    request = urllib.request.Request(
        url, data=json.dumps(body).encode(), method="POST",
        headers={"Content-Type": "application/json", "User-Agent": "fitassistant-check", **headers})
    try:
        with urllib.request.urlopen(request, timeout=TIMEOUT) as response:
            text = answer(name, json.load(response))
        return ("РАБОТАЕТ" if '"ok"' in text else "ОТВЕЧАЕТ, НО НЕ ТЕМ"), text[-80:]
    except urllib.error.HTTPError as error:
        return f"ОШИБКА HTTP {error.code}", error.read().decode(errors="replace")[:240]
    except Exception as error:  # сеть, таймаут или неожиданный вид ответа
        return "ОШИБКА", f"{type(error).__name__}: {error}"


def main():
    keys = secrets()
    found = list(providers(keys))
    if not found:
        print("Ни у одного поставщика не заданы ключи")
    for name, model, url, headers, body in found:
        verdict, details = ask(name, url, headers, body)
        print(f"{name:11} {verdict}  [{model}]\n            {hide(details, keys)}")


if __name__ == "__main__":
    main()
