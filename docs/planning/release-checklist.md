# Задачи перед релизом

Состояние на 4 декабря 2026. Значения вписываются на сервере или при сборке; ключи и пароли не коммитятся
и не присылаются в чат. Устройство боевого сервера — [infrastructure/k8s/production/README.md](../../infrastructure/k8s/production/README.md).

## Сделано
- [x] Домен `fit-assistent.ru` (`auth.`, `api.`), HTTPS на шлюзе, k3s за Tailscale, автовыкатка из `master`.
- [x] Релизная сборка Android смотрит на боевой сервер (`api.fit-assistent.ru:443`, вход на `auth.fit-assistent.ru`).
- [x] Почта (Mail.ru) и обязательное подтверждение адреса в боевом realm `FitAssistant`.
- [x] Ежедневная копия PostgreSQL на сервере.
- [x] Подпись релиза настраивается в `local.properties` (см. ниже).

## Срочно
- [x] **Схемы баз зафиксированы** (волна 42): на сервере только новые changeset, в приложении миграции Room с
  версии 4; правило в `AGENTS.md` §4.6.
- [ ] **Продление сертификата** (действует до 3 марта 2027, сам не продлится): одна команда на шлюзе,
  `certbot reconfigure` из инструкции сервера. Сделать до конца января.
- [x] **Ключ Gemini на боевом сервере** добавлен и проверен 04.12. Замена ключа:
  ```bash
  read -rs -p "KEY: " K; echo; printf %s "$K" | k3s kubectl -n budget-nutritionist create secret generic recipe-llm --from-file=api-key=/dev/stdin --dry-run=client -o yaml | k3s kubectl apply -f - && k3s kubectl -n budget-nutritionist rollout restart deployment/recipe-ai-service; unset K
  ```
- [ ] **Сброс пароля выключен** в realm `FitAssistant` (почта уже настроена): Realm settings → Login → Forgot password.
- [ ] **Тестовый realm `FitAssistant-ip`** (2 тестовых пользователя) всё ещё на боевом Keycloak: удалить.
- [x] **FortiGuard**: домен разблокирован (04.12).

## До публикации в магазинах
- [ ] **Релизный ключ подписи.** Создать keystore, сохранить копию вне этого компьютера (потеря ключа не даст выпускать
  обновления) и вписать в `local.properties`: `RELEASE_KEYSTORE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`,
  `RELEASE_KEY_PASSWORD`. Проверочная сборка без ключа: `-PRELEASE_SIGN_WITH_DEBUG_KEY=true` (в магазин нельзя).
- [ ] Увеличивать `versionCode` с каждой публикацией (сейчас 1).
- [x] **Политика конфиденциальности** (страница на сайте), согласие на обработку данных при регистрации. Назвать в ней
  замеры тела («Мой прогресс», данные о здоровье), Firebase и Tracer. (волна 43)
- [x] **Удаление аккаунта** из приложения и по ссылке на сайте (требование Google Play и РКН): в коде этого нет. (волна 43)
- [ ] **Пароли**: задать политику паролей в Keycloak (сейчас не задана, защита от перебора включена).
- [ ] Копии базы выгружать за пределы сервера: сейчас они на том же диске.
- [ ] Если включить сжатие кода, сохранять файл соответствия имён, иначе стек в отчётах не прочитать.

## Ждут ключей и решений владельца
- [ ] **Вход через Google** и **Telegram**: идентификаторы и секреты, затем настроить провайдеры в боевом Keycloak
  (сейчас ни одного). Скрипт `11-Mail-and-Google.cmd` рассчитан на локальный кластер, на боевом — консоль Keycloak
  или `admin.sh keycloak`. Подробности — [login-setup.md](login-setup.md).
- [ ] **Firebase**: `google-services.json`; **Tracer**: `TRACER_PLUGIN_TOKEN`, `TRACER_APP_TOKEN` —
  [firebase-setup.md](firebase-setup.md). Перед релизом показать выбор об отправке при первом запуске.
- [ ] **App Links**: собрать с `-PCARD_LINK_DOMAIN=fit-assistent.ru`, положить `/.well-known/assetlinks.json`
  с отпечатком SHA-256 релизного ключа (сейчас 404) и веб-страницы `/product/…`, `/recipe/…`, `/user/…`, `/plan/…`.
- [ ] DKIM и DMARC для почты, если письма пойдут с собственного домена.
- [ ] **Источник КБЖУ** для расширения каталога (300–500 продуктов). Значения не придумываются: USDA FoodData Central,
  Open Food Facts (указывать источник, открывать производную базу), своя таблица. Справочник Скурихина–Тутельяна
  защищён авторским правом.
- [ ] Платежи: RuStore и Google Play.

## Известные недоделки в коде
- [ ] После ответа `UNAUTHENTICATED` вызов не повторяется с обновлённым токеном.
- [ ] Аналитика (`getRange`) всё ещё ждёт сервер до 20 с.
- [ ] Токены входа лежат в `EncryptedSharedPreferences`, а `AGENTS.md` §3.6 требует Keystore/Tink напрямую.
- [ ] Отладочная сборка в CI смотрит на эмулятор, пока не задана переменная репозитория `DEV_BACKEND_HOST`.

## Google Play (волна 43) — что сделать владельцу перед загрузкой
1. `14-Create-upload-key.cmd` — один раз; сохранить копию `fitassistant-upload.jks` и пароль вне компьютера.
2. `15-Build-play-bundle.cmd` — получить `androidApp-release.aab`.
3. В Play Console: политика конфиденциальности `https://fit-assistent.ru/#privacy`, ссылка удаления аккаунта
   `https://fit-assistent.ru/#delete-account`, анкета «Безопасность данных» (почта, анкета, дневник, фото,
   диагностика; шифрование в пути; удаление по запросу), возрастной рейтинг, скриншоты.
4. Запросы на удаление: `bash admin.sh reports` (тема `account-deletion <id>`), затем `bash admin.sh delete-user <id>`.
