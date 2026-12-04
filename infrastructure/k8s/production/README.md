# Боевой сервер: устройство, выкатка, сертификаты

## Путь запроса

```
телефон → 85.132.34.71 (шлюз, Nginx, публичный сертификат Let's Encrypt)
        → Tailscale → 100.92.171.64:443 (k3s, Envoy Gateway, внутренний сертификат)
        → сервисы в namespace budget-nutritionist
```

| Имя | Что отвечает |
|---|---|
| `fit-assistent.ru` | информационная страница |
| `auth.fit-assistent.ru` | Keycloak, realm `FitAssistant` |
| `api.fit-assistent.ru` | gRPC четырёх сервисов (HTTP/2) |

## Выкатка

Слияние в `master` запускает `.github/workflows/deploy.yml`: проверки `build.yml`, затем архив коммита уходит на k3s
через шлюз (SSH `ProxyJump`), и `deploy.sh <SHA>` собирает образы, делает dry-run, применяет манифесты и ждёт готовности.
Последний успешный релиз — `/root/fitassistant-current` (ссылка на `/root/fitassistant-releases/<SHA>`).
Откат: `bash /root/fitassistant-releases/<прежний SHA>/infrastructure/k8s/production/deploy.sh <прежний SHA>`.
Схемы баз при откате не возвращаются.

Секреты репозитория: `VPS_HOST` (шлюз), `VPS_USER` (пользователь узла k3s), `VPS_SSH_KEY`, `VPS_KNOWN_HOSTS`
(ключ шлюза; ключ узла k3s лежит в `ssh_known_hosts` рядом с этим файлом).

Первая установка пустого кластера: `bootstrap-secrets.py` (секреты), `deploy.sh <SHA>`, `enable-https.sh`.

## Сертификат внутри (шлюз ↔ Envoy)

Выпускает cert-manager по `upstream-tls.json`: свой центр `fitassistant-upstream-ca` и сертификат в Secret `public-tls`
(namespace `envoy-gateway-system`). Применяет `enable-https.sh`. Этот Secret **не** место для публичного сертификата.

Шлюз проверяет Envoy по открытой части центра. Если центр перевыпущен, обновить файл на шлюзе:

```bash
# на узле k3s
k3s kubectl -n envoy-gateway-system get secret fitassistant-upstream-ca -o jsonpath='{.data.tls\.crt}' | base64 -d
# на шлюзе: сохранить вывод в /etc/nginx/fitassistant/upstream.crt, затем
sudo nginx -t && sudo systemctl reload nginx
```

## Публичный сертификат (телефон ↔ шлюз)

Конфиги Nginx на шлюзе — копии `edge/http.conf` и `edge/https.conf` в `/etc/nginx/conf.d/fitassistant-*.conf`.
Обычная выкатка их не копирует. Сертификат: `/etc/letsencrypt/live/fit-assistent.ru/`, действует до **3 марта 2027**.

Продление автоматическое: certbot проверяет домен по HTTP через `/var/www/fitassistant-acme` (порт 80 отдаёт
`/.well-known/acme-challenge/`), после выпуска перезагружает Nginx. Настроено 04.12; прежняя настройка сохранена в
`/root/fit-assistent.ru.renewal.bak` на шлюзе. Проверить: `sudo certbot renew --cert-name fit-assistent.ru --dry-run`.

## Обслуживание

`bash admin.sh` на узле k3s: `status`, `reports`, `trusted`, `hide recipe|product ID`, `delete-user ID`, `backup`,
`backups`, `restore`, `keycloak …` (kcadm).

Жалобы и обращения («Пожаловаться», «Написать нам») смотрятся через `reports`; обещанный на сайте срок для
правообладателей — три рабочих дня, для запросов о персональных данных — десять.

Копии PostgreSQL: ежедневно в 02:15 UTC, семь штук в `/var/backups/fitassistant/postgres`. Они на том же диске:
потерю сервера не переживут. Свежую копию на свой компьютер забирает `16-Download-backup.cmd` (нужны Tailscale и
SSH); в ней персональные данные пользователей. Постоянная выгрузка в стороннее хранилище не настроена.

## Сайт и ссылки на карточки

`fit-assistent.ru` отдаёт `index.html`, а адреса `/product|recipe|user|plan/<id>` — `card.html` с кнопкой «Открыть
в приложении» (настройки Nginx в `site.conf`). Чтобы Android открывал такие ссылки сразу в приложении, положите
рядом `assetlinks.json` и выпустите в `master`. Отпечаток берётся в Play Console → «Целостность приложения» →
«Подписание приложения» (SHA-256 ключа подписи Google Play):

```json
[{"relation": ["delegate_permission/common.handle_all_urls"],
  "target": {"namespace": "android_app", "package_name": "dev.andre.nutritionist.android",
             "sha256_cert_fingerprints": ["AA:BB:..."]}}]
```

## Нельзя

Отключать вход по паролю в SSH без согласия владельца; открывать наружу PostgreSQL, Redis, Kafka, API k3s и админки;
писать в репозиторий секреты (пароли, ключи, токены).
