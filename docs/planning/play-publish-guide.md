# Публикация в Google Play: по шагам

Состояние на 04.12.2026. Названия пунктов Play Console даны на английском, в русском интерфейсе они переведены;
Google иногда переносит пункты меню.

## Шаг 1. Ключ загрузки (один раз)

1. В папке проекта дважды щёлкнуть `14-Create-upload-key.cmd`.
2. Придумать пароль: **не меньше 8 знаков, только латинские буквы и цифры** (русские буквы и `\` испортятся в файле
   настроек).
3. Появятся файл `C:\Users\<вы>\fitassistant-upload.jks` и четыре строки `RELEASE_*` в `local.properties`.
4. **Сразу сохранить копию файла `.jks` и пароль вне компьютера** (флешка и менеджер паролей).

## Шаг 2. App Bundle

Дважды щёлкнуть `15-Build-play-bundle.cmd`. Готовый файл:
`mobile\androidApp\build\outputs\bundle\release\androidApp-release.aab`.

При каждой следующей загрузке увеличивать `versionCode` в `mobile/androidApp/build.gradle.kts` (сейчас 2, версия 1.1).

## Шаг 3. Аккаунт и приложение

1. <https://play.google.com/console>: зарегистрировать аккаунт разработчика (разово 25 USD, потребуется
   удостоверение личности и телефон). Для личного аккаунта перед выпуском обязателен закрытый тест.
2. **All apps → Create app**: App name `FitAssistant`, язык Russian, тип App, бесплатно (Free), отметить обе
   декларации, **Create app**.

## Шаг 4. App content (анкеты)

Открыть **Policy → App content** (или задачи на Dashboard).

| Пункт | Что ответить |
|---|---|
| Privacy policy | `https://fit-assistent.ru/#privacy` |
| App access | Часть функций доступна только после входа. Добавить инструкцию и **тестовый аккаунт**: логин и пароль (создать в приложении заранее, почту подтвердить) |
| Ads | No, рекламы нет |
| Advertising ID | No (разрешение убрано из сборки) |
| Content rating | Анкета IARC; отметить, что есть пользовательский контент и взаимодействие пользователей |
| Target audience | только 18 and over |
| Health apps | Health and fitness: Nutrition and weight management |
| Government apps, Financial features, News | нет |

### Data safety

- Собираются ли данные: да. Шифруются при передаче: да. Можно запросить удаление: да,
  `https://fit-assistent.ru/#delete-account`.

| Данные | Зачем | Обязательны |
|---|---|---|
| Name, Email address, User IDs | аккаунт | да |
| Health info, Fitness info (вес, замеры, питание) | работа приложения | да |
| Photos (фото профиля, блюд, прогресса) | работа приложения | нет |
| Other user-generated content (рецепты, заметки, жалобы) | работа приложения | нет |
| App interactions, Crash logs, Diagnostics, Device or other IDs (Firebase) | аналитика и стабильность | нет (по согласию) |

Передачу данных подрядчикам, которые обрабатывают их по поручению (хостинг, почта, Firebase), Google «передачей
третьим лицам» не считает. Пожелания к меню уходят в Gemini без имени и почты - перечитать определения в анкете.

## Шаг 5. Страница в магазине

**Grow → Store presence → Main store listing**.

Готовые тексты и картинки: [docs/store/google-play](../store/google-play/listing.md).

- App name: `FitAssistant`
- Short description (до 80 знаков):

```
Дневник питания, подсчёт КБЖУ и стоимости, меню и рецепты под ваш бюджет
```

- Full description:

```
FitAssistant помогает питаться по своей цели и бюджету.

• Дневник питания с калориями, белками, жирами и углеводами
• Каталог продуктов и рецептов с ориентировочными ценами по Москве и Краснодарскому краю
• Свои продукты, рецепты и планы питания
• Меню и рецепты с помощью искусственного интеллекта по вашим пожеланиям
• Статистика, замеры и фото прогресса
• Совместная работа тренера и клиента
• Дневник работает без связи и синхронизируется позже

Вход по почте или с Яндекс ID. Приложение предназначено для людей от 12 лет (до 14 лет - с согласия родителей).

Значения КБЖУ и цены являются ориентирами. FitAssistant не является медицинским изделием, не ставит диагнозы,
не лечит и не предотвращает заболевания. По медицинским вопросам обратитесь к врачу.
```

- App icon: PNG 512×512. Feature graphic: 1024×500. Phone screenshots: не меньше 2, лучше 4-6.
- **Store settings**: Category Health & Fitness, контактная почта (будет видна всем).

## Шаг 6. Внутренний тест

1. **Test and release → Testing → Internal testing → Testers**: создать список, добавить свою почту.
2. Вкладка **Releases → Create new release**. При первой загрузке принять **Play App Signing**.
3. Загрузить `.aab`, в Release notes написать «Первая тестовая версия», **Next → Save and publish**.
4. На вкладке Testers скопировать ссылку приглашения, открыть на телефоне, установить из Play.
   Прежнюю тестовую сборку сначала удалить: подпись другая.

## Шаг 7. Отпечаток подписи (для ссылок на карточки)

**Protected with Play → Play Store protection → Manage Play app signing** (в старом меню
**Setup → App signing**): раздел **App signing key certificate**, скопировать **SHA-256**. Прислать его для
`assetlinks.json`: это открытый отпечаток, не секрет.

## Шаг 8. Закрытый тест и выпуск

1. **Testing → Closed testing**: создать выпуск с тем же bundle, добавить **не меньше 12 тестировщиков**; они должны
   принять приглашение и оставаться в тесте **14 дней подряд** (личный аккаунт).
2. После этого на Dashboard: **Apply for production access**, ответить на вопросы о тесте.
3. **Production → Create new release**, выбрать страны, отправить на проверку.

## Новая версия (обновление)

1. В `mobile/androidApp/build.gradle.kts` увеличить `versionCode` на 1 (номер не должен повторяться) и при
   желании `versionName` (его видят пользователи).
2. `15-Build-play-bundle.cmd` - собрать новый `.aab`.
3. **Test and release → Testing → Closed testing → Manage track → Create new release** (для внутреннего теста -
   Internal testing). **Upload** - выбрать `.aab`.
4. **Release notes** - поле внизу той же страницы, здесь описываются изменения. Текст пишется внутри тегов
   языка, до 500 знаков на язык:

```
<ru-RU>
- Что нового
</ru-RU>
```

5. **Next → Save**, затем **Publishing overview → Send changes for review**. После проверки тестировщики
   получают обновление из Play сами; переустанавливать не нужно.

Новая загрузка в закрытый тест 14 дней не сбрасывает. Пока предыдущий выпуск на проверке, новый встанет в
очередь вместе с ним.

## До отправки на проверку

- В политике и соглашении на сайте указать оператора (ФИО или организацию) и почту; они должны совпадать с
  разработчиком в Play.
- Уведомления в Роскомнадзор и подтверждение, что сервер в России.
- Верификация сервиса в Яндексе.

Источники: [создание приложения](https://support.google.com/googleplay/android-developer/answer/9859152),
[тестовые дорожки](https://support.google.com/googleplay/android-developer/answer/9845334),
[выпуск](https://support.google.com/googleplay/android-developer/answer/9859348),
[отпечаток подписи](https://support.google.com/googleplay/android-developer/answer/16641489),
[требования к личным аккаунтам](https://support.google.com/googleplay/android-developer/answer/14151465).
