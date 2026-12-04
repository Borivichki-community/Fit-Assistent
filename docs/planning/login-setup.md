# Подтверждение почты, вход через Google и Telegram

Пошаговая инструкция на момент 01.12.2026. Ключи и пароли вводятся только на сервере: в чат и в репозиторий
не присылаются.

Порядок: **почта → адрес с https → Google → Telegram**. Почте домен не нужен, остальному — нужен.

## 0. Что уже готово

- `11-Mail-and-Google.cmd` на сервере настраивает Keycloak: `m` — почта, `v` — обязательное подтверждение адреса,
  `g` — Google, `t` — Telegram (добавлен 01.12). Секреты вводятся скрытым вводом.
- В приложении есть кнопка Google. Вход через Telegram появится кнопкой на странице входа Keycloak.
- Скрипт проверен на подставном кластере. **На настоящем Keycloak пункты `g` и `t` не запускались.**

## 1. Почта и подтверждение адреса

1. Заведите ящик для писем приложения. Подойдёт Яндекс или Mail.ru; для них нужен **пароль приложения**
   (создаётся в настройках безопасности ящика), обычный пароль не подойдёт. У Яндекса ещё включите доступ
   почтовых программ по SMTP.

   | Почта | Сервер | Порт |
   |---|---|---|
   | Яндекс | `smtp.yandex.ru` | 465 |
   | Mail.ru | `smtp.mail.ru` | 465 |

2. На сервере запустите `11-Mail-and-Google.cmd`, выберите `m` и введите: сервер, порт, адрес отправителя
   (тот же ящик), пользователя (полный адрес) и пароль приложения.
3. Откройте консоль Keycloak (`http://<адрес сервера>:8080/admin`), realm `FitAssistant` → Realm settings → Email →
   **Test connection**. Письмо уходит на почту администратора, поэтому сначала укажите её в профиле админа.
4. Письмо пришло — снова запустите скрипт, выберите `v` и ответьте `y`.
5. Проверка: зарегистрируйте новый аккаунт на телефоне. Должно прийти письмо, до перехода по ссылке вход не
   завершается. Ссылка ведёт на адрес Keycloak, поэтому открывать её нужно с устройства, которое этот адрес видит
   (сейчас — из сети Tailscale).

## 2. Адрес с https (нужен для Google и Telegram)

Сейчас приложение ходит на `http://<адрес>:8080`. Google принимает только `https` с доменным именем
(исключение — localhost; голый IP не подходит).

Варианты:

- **Свой домен** (нужен для релиза и для ссылок на карточки): купить домен, направить его на сервер, выдать
  сертификат (Let's Encrypt) и поставить перед Keycloak. Сервер должен быть доступен из интернета.
- **Только для проверки**: имя Tailscale с сертификатом (`tailscale serve`, адрес вида `https://<пк>.<сеть>.ts.net`).
  Телефон должен быть в той же сети Tailscale. **Не проверено**, примет ли Google такой адрес.

Что потом сделаю я (напишите, какой вариант выбрали и какое получилось имя):

- настрою Keycloak на этот адрес (`hostname`, заголовки прокси) и проверку токенов на шлюзе;
- добавлю в сборку приложения адрес входа вместо `http://…:8080` — сейчас он собирается только из адреса сервера.

## 3. Вход через Google (боевой сервер, 04.12.2026)

> **Сначала прочитайте.** Владелец российского приложения вправе авторизовать пользователей из России только по
> российскому номеру, через Госуслуги, биометрию или российскую систему (ч. 10 ст. 8 149-ФЗ). С 07.07.2026 за
> нарушение штрафуют по ст. 13.55 КоАП: граждан на 10-20 тыс. руб., должностных лиц на 30-50 тыс., юридических
> лиц на 500-700 тыс. ([разбор ГАРАНТ](https://www.garant.ru/article/2136195/)). Вход через Google и Telegram под
> разрешённые способы не подпадает. Свой вход по почте и паролю на своём сервере остаётся как есть; для кнопки
> «войти через» подходят Яндекс ID или VK ID. Инструкция ниже - на случай, если решение всё же принято.

Состояние: провайдеры входа на боевом Keycloak не настроены; с узла сервера адреса Google открываются.
Команды ниже на боевом Keycloak ещё не выполнялись.

### 3.1 Google Cloud

1. [Google Auth Platform](https://console.cloud.google.com/auth/overview): создайте проект и нажмите Get started.
2. **Branding**: название `FitAssistant`, почта поддержки, главная страница `https://fit-assistent.ru`,
   политика `https://fit-assistent.ru/#privacy`, соглашение `https://fit-assistent.ru/#terms`,
   Authorized domain `fit-assistent.ru`, почта разработчика.
3. **Audience**: External. Пока статус Testing, добавьте свои адреса в Test users.
4. **Data Access**: только `openid`, `.../auth/userinfo.email`, `.../auth/userinfo.profile`.
5. **Clients → Create client**: тип **Web application** (не Android: входом занимается Keycloak).
   Authorized redirect URI, символ в символ:
   `https://auth.fit-assistent.ru/realms/FitAssistant/broker/google/endpoint`
6. Сохраните Client ID и Client secret. Секрет показывается один раз. В чат и репозиторий не присылайте.

### 3.2 Keycloak на сервере

Подключитесь (нужен Tailscale):

```powershell
ssh -o HostName=100.92.171.64 -o HostKeyAlias=5.35.99.154 fitassistant-vps
```

На сервере вставьте блок и введите значения (секрет при вводе не виден):

```bash
cd /root/fitassistant-current/infrastructure/k8s/production
read -rp 'Client ID: ' GID
read -rsp 'Client secret: ' GSECRET; echo
bash admin.sh keycloak create identity-provider/instances -r FitAssistant -f /dev/stdin <<JSON
{"alias":"google","providerId":"google","enabled":true,"trustEmail":true,
 "config":{"clientId":"$GID","clientSecret":"$GSECRET"}}
JSON
unset GSECRET
```

При первом входе пусть человек сам выберет имя пользователя (иначе именем может стать его почта):

```bash
id=$(bash admin.sh keycloak get 'authentication/flows/first%20broker%20login/executions' -r FitAssistant --fields providerId,authenticationConfig --format csv --noquotes </dev/null | grep '^idp-review-profile,' | cut -d, -f2)
bash admin.sh keycloak update "authentication/config/$id" -r FitAssistant -s 'config."update.profile.on.first.login"=on' </dev/null
```

Отключить вход обратно:

```bash
bash admin.sh keycloak delete identity-provider/instances/google -r FitAssistant </dev/null
```

### 3.3 Приложение и политика

1. В `local.properties` добавьте строку `GOOGLE_LOGIN_ENABLED=true` и пересоберите приложение - появится кнопка.
2. До включения в политике конфиденциальности должно быть сказано, что при входе через Google приложение получает
   почту и имя из аккаунта Google.
3. Проверка: кнопка Google → выбор аккаунта → страница профиля → вход. `redirect_uri_mismatch` - адрес из
   пункта 3.1.5 отличается. Если адрес почты уже занят своим аккаунтом, Keycloak предложит их связать.
4. Перед выпуском: Audience → Publish app.

## 4. Вход через Telegram

> Для пользователей из России действует то же ограничение, что и для Google (см. раздел 3).

Telegram поддерживает OpenID Connect, поэтому Keycloak подключает его как обычный провайдер.

1. В @BotFather создайте отдельного бота (`/newbot`). Если у бота уже работает старый Login Widget, переход на
   OpenID Connect может его отключить — поэтому лучше новый бот.
2. Выберите бота → **Login Widget** → Allowed URLs, добавьте
   `https://<ваш адрес>/realms/FitAssistant/broker/telegram/endpoint`
3. BotFather покажет **Client ID** и **Client Secret** (это не токен бота).
4. На сервере: `11-Mail-and-Google.cmd`, пункт `t`, вставьте оба значения.
5. Проверка: на странице входа Keycloak кнопка **Telegram** → подтверждение в Telegram → страница профиля →
   вход.

Особенности:

- **Telegram не отдаёт почту.** Человек вводит её на странице профиля; при включённом подтверждении (шаг 1.4)
  получает письмо. По почте его потом находят тренеры и клиенты.
- Сервер Keycloak должен сам открывать `https://oauth.telegram.org`. Проверьте на сервере:

  ```powershell
  curl.exe -I https://oauth.telegram.org/.well-known/openid-configuration
  ```

  Если не открывается, нужен прокси или VPS.
- Можно запросить телефон (scope `phone`), но тогда это персональные данные: их надо назвать в политике. Сейчас
  не запрашивается.

Источники: [Log In With Telegram](https://core.telegram.org/bots/telegram-login),
[адреса OpenID Connect](https://oauth.telegram.org/.well-known/openid-configuration),
[Google: Manage OAuth Clients](https://support.google.com/cloud/answer/15549257).

## Что прислать мне после настройки

Текст ошибки на экране и вывод `07-Check-server.cmd`. Секреты, пароли и токены не присылайте.
