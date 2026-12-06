# Поставщики ИИ: регистрация и ключи

Сервис рецептов спрашивает поставщиков по очереди: `ollama, gemini, groq, cloudflare, openrouter, custom`
(`RECIPE_LLM_ORDER`). Поставщик включается, когда задан его ключ (для Ollama - адрес). Если один отказал или
исчерпал лимит, вопрос уходит следующему; когда не ответил никто, пользователь получает блюдо без ИИ.

## Лимиты

| Что | Значение | Где менять |
|---|---|---|
| Запросов к модели в день на человека (повторы и «другой вариант» тоже) | 10 | `RECIPE_DAILY_ATTEMPT_LIMIT` в configmap |
| Запросов в день на весь сервис | 1000 | ключ `llm-daily-limit` |
| Gemini | 450 | `RECIPE_GEMINI_DAILY_LIMIT` |
| Groq | 28 | `RECIPE_GROQ_DAILY_LIMIT` |
| Cloudflare | 130 | `RECIPE_CLOUDFLARE_DAILY_LIMIT` |
| OpenRouter | 45, после пополнения на 10 $ ставить 950 | ключ `openrouter-daily-limit` |

Сутки считаются по UTC (новый день в 03:00 по Москве). Ответ из кэша лимит не расходует. Запрос без ответа
модели человеку не засчитывается.

## Что зарегистрировать

Бесплатные тарифы и модели меняются: перед включением посмотреть лимиты в кабинете сервиса. Ключи в чат,
репозиторий и скриншоты не отправлять.

1. **Google Gemini** (уже подключён): <https://aistudio.google.com/apikey>.
2. **Groq**: <https://console.groq.com/keys> - войти, **Create API Key**. Модель `openai/gpt-oss-120b`.
3. **Cloudflare Workers AI**: <https://dash.cloudflare.com/sign-up/workers-and-pages>, затем
   **Workers AI → Use REST API → Create a Workers AI API Token**. Нужны два значения: **Account ID** и токен.
4. **OpenRouter**: <https://openrouter.ai> - войти, в разделе **Keys** создать ключ. Модель `openrouter/free`
   (сам выбирает бесплатную). Без пополнения 50 запросов в день; после покупки 10 кредитов - 1000.
   Если все бесплатные модели отклоняют запрос, в настройках Privacy разрешить поставщиков, использующих данные
   (тогда тексты пожеланий могут идти на обучение).

Mistral не подключён: на бесплатном тарифе у него нет доступа по API.

## Ввод ключей на сервере

После выкладки этой версии, на сервере:

```bash
cd /root/fitassistant-current && bash infrastructure/k8s/production/admin.sh ai-keys
```

Команда спрашивает значения по очереди, ввод на экране не виден, пустая строка пропускает пункт и оставляет
прежнее. Затем она перезапускает сервис рецептов и печатает строку `LLM providers in order: ...` - в ней должны
быть названия включённых поставщиков.

## Проверить, что поставщики работают

```bash
cd /root/fitassistant-current && bash infrastructure/k8s/production/admin.sh ai-check
```

Каждому включённому поставщику уходит один короткий запрос; ключи не печатаются. Запрос расходует квоту
поставщика, но не лимит пользователя в приложении.

## Ollama и свой поставщик

- Ollama: на ПК с видеокартой `ollama pull qwen3:8b`, в переменной среды Windows `OLLAMA_HOST` указать адрес
  Tailscale этого ПК, на сервере в `Ollama URL` ввести `http://100.x.x.x:11434/v1`. В интернет порт не
  открывать. Сервис ждёт ответ 30 секунд.
- Свой (в том числе платный) поставщик с интерфейсом `chat/completions`: адрес, модель и ключ в пунктах
  `Own provider ...`.

## Как проверить, кто отвечает

```bash
k3s kubectl -n budget-nutritionist logs deployment/recipe-ai-service | grep -E "LLM |Gemini |Serving fallback"
```
