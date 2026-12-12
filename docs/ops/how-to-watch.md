# Как следить за боевым сервером

Состояние на 12.12.2026. Сервер: `fit-assistent.ru`, шлюз `85.132.34.71` (Nginx), узел k3s `100.92.171.64`
(доступен только через Tailscale). Сервисы работают в namespace `budget-nutritionist`.

Все команды ниже только **читают**. То, что меняет сервер, отмечено отдельно и делается только после решения
владельца.

## 0. Как попасть на сервер

1. Включите Tailscale на компьютере.
2. Проще всего запустить `07-Check-server.cmd` (общая проверка) или `13-Admin.cmd` (меню администратора).
3. Вручную:

   ```powershell
   ssh -o HostName=100.92.171.64 -o HostKeyAlias=5.35.99.154 fitassistant-vps
   ```

   Дальше на сервере:

   ```bash
   cd /root/fitassistant-current/infrastructure/k8s/production
   ```

## 1. Всё ли живо — одной командой

```bash
bash admin.sh status
```

Покажет узел, все поды (`Running` и `1/1` — хорошо; `CrashLoopBackOff`, `Error`, `Pending` — плохо), диски
базы, сертификаты и свободную память.

Что упало и почему:

```bash
k3s kubectl -n budget-nutritionist get pods                      # кто не Running
k3s kubectl -n budget-nutritionist describe pod <имя-пода> | tail -30   # причина: OOMKilled, образ, проба
k3s kubectl -n budget-nutritionist get events --sort-by=.lastTimestamp | tail -30
k3s kubectl -n budget-nutritionist logs <имя-пода> --previous | tail -100  # журнал до падения
```

`OOMKilled` — не хватило памяти. `Readiness probe failed` — сервис запущен, но не готов (часто нет базы или Kafka).

## 2. Журналы (логи) сервисов

Сервисы пишут журнал в формате JSON (поля `traceId`, `spanId`, `userId`, `service`). Последние строки:

```bash
k3s kubectl -n budget-nutritionist logs deployment/recipe-ai-service --since=1h | tail -200
k3s kubectl -n budget-nutritionist logs deployment/profile-service --since=1h | tail -200
k3s kubectl -n budget-nutritionist logs deployment/diary-service --since=1h | tail -200
k3s kubectl -n budget-nutritionist logs deployment/catalog-price-service --since=1h | tail -200
k3s kubectl -n budget-nutritionist logs deployment/keycloak --since=1h | tail -200
```

Только ошибки:

```bash
k3s kubectl -n budget-nutritionist logs deployment/recipe-ai-service --since=24h | grep -E '"level":"(ERROR|WARN)"' | tail -50
```

Найти один запрос по его `traceId` во всех сервисах:

```bash
for d in profile-service diary-service catalog-price-service recipe-ai-service; do
  k3s kubectl -n budget-nutritionist logs deployment/$d --since=24h | grep <traceId>; done
```

Журналы хранятся только пока жив под (после перезапуска остаётся `--previous`). Долговременного хранилища
(Loki) пока нет — см. `docs/ops/observability-plan.md`.

## 3. ИИ-генерация

Кто сейчас отвечает и почему пришло блюдо без ИИ:

```bash
k3s kubectl -n budget-nutritionist logs deployment/recipe-ai-service --since=24h \
  | grep -E 'LLM providers in order|LLM |Gemini |Serving fallback|CallNotPermitted|429|RESOURCE_EXHAUSTED' | tail -50
```

- `LLM providers in order: gemini` — включён только Gemini.
- `Serving fallback` — ни один поставщик не ответил, человек получил блюдо из шаблона.
- `CallNotPermittedException` — Circuit Breaker открыт: после череды сбоев поставщика временно не спрашивают
  (по умолчанию 30 секунд, настройка `recipe.breaker-open-for`).

Состояние Circuit Breaker и счётчики — служебный порт сервиса (наружу не открыт):

```bash
k3s kubectl -n budget-nutritionist port-forward deployment/recipe-ai-service 18084:8084 >/dev/null & sleep 2
curl -s localhost:18084/actuator/health | head -c 2000; echo
curl -s localhost:18084/actuator/prometheus | grep -E '^resilience4j_circuitbreaker_state|^resilience4j_circuitbreaker_calls' | head -20
kill %1
```

`state="open"` со значением `1.0` — выключатель открыт.

Проверить ключи поставщиков (один короткий запрос каждому, расходует их квоту): `bash admin.sh ai-check`.
Ввести ключи: `bash admin.sh ai-keys` (это **изменение** сервера). Подробно — `docs/planning/ai-providers.md`.

## 4. Keycloak (вход и регистрация)

Наружу открыты только `/realms/FitAssistant` и `/resources`; консоль администратора (`/admin`) снаружи
недоступна — и это правильно. Открыть консоль у себя на компьютере через туннель:

```powershell
ssh -o HostName=100.92.171.64 -o HostKeyAlias=5.35.99.154 -L 18080:localhost:18080 fitassistant-vps "k3s kubectl -n budget-nutritionist port-forward deployment/keycloak 18080:8080"
```

Потом в браузере `http://localhost:18080/admin`, логин и пароль администратора:

```bash
k3s kubectl -n budget-nutritionist get secret keycloak-secret -o jsonpath='{.data.password}' | base64 -d; echo
```

Пароль не пересылайте и не вставляйте в чат.

Полезное в консоли (realm `FitAssistant`):
- **Events → User events** — входы, регистрации, ошибки (`LOGIN_ERROR`, `SEND_VERIFY_EMAIL_ERROR`,
  `IDENTITY_PROVIDER_FIRST_LOGIN`). События нужно включить один раз: Realm settings → Events → Save events.
- **Realm settings → Email** — почтовый сервер (SMTP) и кнопка **Test connection**.
- **Users** — кто зарегистрирован, подтверждена ли почта, связан ли Яндекс (вкладка Identity provider links).

Без консоли — из командной строки:

```bash
bash admin.sh keycloak get realms/FitAssistant --fields smtpServer,verifyEmail,resetPasswordAllowed,bruteForceProtected
bash admin.sh keycloak get users -r FitAssistant --fields username,emailVerified,createdTimestamp
k3s kubectl -n budget-nutritionist logs deployment/keycloak --since=24h | grep -iE 'error|failed to send|expired' | tail -40
```

`smtpServer` пустой — письма не уходят (`Failed to send email`).

Удаление неподтверждённых аккаунтов (таймер каждую минуту):

```bash
journalctl -u fitassistant-unverified.service --since today | tail -30
```

## 5. Шлюз (Nginx), сертификат, сайт

На шлюзе `85.132.34.71`:

```bash
sudo tail -100 /var/log/nginx/access.log
sudo tail -100 /var/log/nginx/error.log
sudo certbot certificates                     # срок сертификата (до 03.03.2027)
sudo certbot renew --cert-name fit-assistent.ru --dry-run
```

С любого компьютера:

```powershell
curl.exe -sI https://fit-assistent.ru
curl.exe -s https://auth.fit-assistent.ru/realms/FitAssistant/.well-known/openid-configuration
```

## 6. База и резервные копии

```bash
bash admin.sh backups                         # список копий (каждый день в 02:15 UTC, хранится 7)
k3s kubectl -n budget-nutritionist exec postgres-0 -- psql -U postgres -c '\l+'   # размер баз
df -h /var/lib/rancher /var/backups           # место на диске
```

Скачать копию к себе: `16-Download-backup.cmd`. В копии персональные данные — храните её бережно.

## 7. Телефон: падения и статистика

- **Firebase Crashlytics** — падения приложения: <https://console.firebase.google.com> → проект → Crashlytics.
- **Firebase Analytics** — события (только названия, без личных данных): там же → Analytics → Events.
- **Жалобы и «Написать нам»** из приложения: `bash admin.sh reports` (подробно — `bash admin.sh reports <id>`).
- **Журнал на самом телефоне** присылает пользователь (Настройки → Журнал → Поделиться).

## 8. Что сейчас не настроено

| Что | Статус | Где план |
|---|---|---|
| Графики (Prometheus + Grafana) | нет; метрики сервисы отдают на `/actuator/prometheus` | `observability-plan.md`, KAN-106 |
| Хранилище журналов (Loki) | нет; журнал живёт пока жив под | KAN-107 |
| Трассировки (OpenTelemetry → Tempo) | `traceparent` передаётся между сервисами, сборщика нет | KAN-105 |
| Оповещения в Telegram | нет | KAN-108 |
| Внешняя проверка доступности | нет | KAN-108 |

Пока этого нет, раз в день достаточно: `bash admin.sh status`, ошибки в журнале `recipe-ai-service` и Keycloak
(разделы 2–4), Crashlytics.
