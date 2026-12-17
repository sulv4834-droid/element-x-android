# TEMA — передача проекта программисту

TEMA — мессенджер для Android. Это форк **Element X Android** (клиент протокола Matrix). Все сообщения хранятся на своём сервере **Matrix Synapse**.
В этом архиве лежит полный исходный код приложения и скрипты настройки сервера.

> **Секретов в архиве нет:** пароля сервера, ключа Firebase и ключа подписи релиза.
> Владелец передаёт их отдельно и лично, не через этот архив и не через чат.

---

## 1. Что где лежит

| Что | Где |
|---|---|
| Исходники приложения | этот архив, или GitHub `sulv4834-droid/element-x-android` (ветка `develop`) |
| Сборка APK в облаке | `codemagic.yaml`: workflow «TEMA APK», запускается на ветке `develop` |
| Скрипты сервера | папка `tema-server/` (звонки, push, поиск @юзеров, веб-версия) |
| Сервер сейчас | Contabo VPS (Германия), Ubuntu, Docker, всё в `/opt/matrix` |

- **Технологии:** Kotlin, Jetpack Compose, Appyx (навигация), Molecule (презентеры), Metro (DI).
- **Ядро Matrix:** `matrix-rust-sdk` подключается готовой библиотекой.
- **Архитектура и правила кода:** `AGENTS.md`, `CONTRIBUTING.md`, папка `docs/`.

**ID приложения:** `kg.tema.app` (`plugins/src/main/kotlin/config/BuildTimeConfig.kt`).

---

## 2. Как собрать APK

Нужны JDK 21 и Android SDK (проще всего Android Studio).

```bash
echo "sdk.dir=/путь/к/Android/sdk" > local.properties
./gradlew :app:assembleGplayDebug
# готовые APK: app/build/outputs/apk/gplay/debug/
```

- **Релиз:** нужно создать свой keystore и прописать его в `app/build.gradle.kts` (`signingConfigs`). Сейчас TEMA собирается только как debug.
- **Вариант без Google:** `assembleFdroidDebug`. В нём push идут через UnifiedPush, а не Firebase (см. раздел 4).

---

## 3. Что поменять при переезде на российский сервер

### 3.1 Адрес сервера в приложении
Сейчас везде прописан `77-216-202-188.sslip.io`. Это временный домен, привязанный к IP старого сервера. Замените его на новый домен:

```bash
grep -rn "77-216-202-188\|77.216.202.188" --exclude-dir=.git --exclude-dir=build .
```

Файлы:
- `libraries/matrix/api/.../accountprovider/AccountProvider.kt`: сервер по умолчанию на экране входа.
- `features/login/impl/.../onboarding/TemaQuickStart.kt`: быстрая регистрация.
- `libraries/pushproviders/firebase/.../FirebaseConfig.kt`: адрес push-шлюза (`https://<домен>/_matrix/push/v1/notify`).
- `tema-server/*.sh`: домен и IP (в `setup-calls.sh` есть `node_ip`).

### 3.2 Старые аккаунты на новый сервер не перенесутся
Домен сервера входит в ID каждого пользователя (`@имя:77-216-202-188.sslip.io`). Новый домен — это новый Matrix-сервер, поэтому всем пользователям придётся зарегистрироваться заново. Сохранить аккаунты можно только одним способом: оставить тот же `server_name`. С доменом sslip.io так не получится, потому что он привязан к старому IP. Для продакшена сразу берите свой постоянный домен (например `tema.ru`), чтобы при следующих переездах ID не менялись.

---

## 4. Push-уведомления

Как это работает сейчас: **Synapse → Sygnal → Firebase (FCM) → телефон.**

- Проект Firebase: `tema-53655`. Клиентские ключи лежат в `libraries/pushproviders/firebase/src/*/res/values/firebase.xml`. Это обычные публичные ключи приложения, они не секретные.
- Серверный ключ — `service_account.json`. Он лежит **только на сервере** (`/opt/matrix/sygnal/service_account.json`), в архив не входит. Владелец передаст его отдельно, или создайте новый проект Firebase и свой ключ.
- Для России: Firebase/FCM — сервис Google. Он может работать нестабильно. Запасной вариант — **UnifiedPush** с собственным сервером ntfy. Он уже поддерживается в коде (`libraries/pushproviders/unifiedpush`), но пользователю нужно поставить приложение-дистрибьютор, например ntfy.

---

## 5. Сервер

Сейчас на сервере в `/opt/matrix` через Docker Compose работают:
- **Synapse** — сам Matrix-сервер; конфиг в `data/homeserver.yaml`.
- **Caddy** — HTTPS и сертификаты; конфиг в `Caddyfile`.
- **Sygnal** — push-шлюз; ставится скриптом `tema-server/setup-push.sh`.
- **LiveKit + lk-jwt-service** — звонки; скрипт `tema-server/setup-calls.sh`.
- **Element Web** под названием TEMA — веб-версия; скрипт `tema-server/setup-web.sh`.
- **Поиск людей и @юзернеймы** — скрипт `tema-server/setup-search.sh`.

Базовая установка Synapse делалась вручную по официальной инструкции, скрипта для неё нет:
https://element-hq.github.io/synapse/latest/setup/installation.html (Docker).

**Порядок на новом сервере:**
1. Купить домен, направить его A-запись на IP нового сервера.
2. Поставить Docker, поднять Synapse и Caddy (лучше с PostgreSQL), включить регистрацию.
3. По очереди запустить скрипты из `tema-server/`, заменив в них домен и IP.
4. Открыть порты: 80 и 443, для звонков ещё 7881/tcp и 50100–50200/udp.
5. Поменять адрес в приложении (п. 3.1), собрать APK, проверить вход, сообщения, push и звонки.

Можно скопировать `/opt/matrix` со старого сервера: там лежат готовые `compose.yml`, `Caddyfile` и `homeserver.yaml`. Перед копированием уберите секреты (`.env`, `*.signing.key`, `service_account.json`, пароли в `homeserver.yaml`) и сгенерируйте их заново.

---

## 6. Что добавлено в TEMA поверх Element X

Изменено около 200 файлов, примерно +9 000 строк. Все коммиты TEMA начинаются с `TEMA:` (`git log --grep TEMA`).
Основная часть кода лежит в папках `tema/` внутри модулей:

| Функция | Где |
|---|---|
| Исчезающие сообщения (таймер, точка с временем, жёлтая подсказка) | `features/messages/impl/.../tema/TemaDisappearing.kt`, `libraries/matrix/api/.../tema/TemaExpiry.kt` |
| Напоминания / «Уведомления» и полоска под шапкой чата | `.../tema/TemaReminderSheet.kt`, `appnav/ScheduledMessagesEnforcer.kt`, `appnav/TemaReminderWorker.kt` |
| Скрытые сообщения («Не видно собеседнику») | `.../tema/TemaHiddenMode.kt`, `TemaDisappearing.kt` |
| Быстрые ответы с папками | `.../tema/TemaQuickReplies.kt`, `ChatToolsStore` |
| Пересылка с пометкой «Переслано от», выбор нескольких сообщений | `TimelineItemEventRow`, `RoomContentForwarder` |
| Иконки приложения на выбор (13 штук) | `features/preferences/impl/.../root/TemaAppIcon.kt`, `app/src/main/AndroidManifest.xml` (activity-alias), `appicon/element/` |
| Настройки по разделам с цветными иконками | `PreferencesRootView`, `libraries/designsystem/.../TemaSettingIcon.kt` |
| Истории, кружки, рисунки, подсветка, @юзернеймы, быстрый вход | `features/home/impl/.../tema/`, `features/messages/impl/.../tema/`, `features/login/impl/.../TemaQuickStart.kt` |

**Метки TEMA в сообщениях:** SDK вырезает нестандартные HTML-атрибуты. Поэтому метки TEMA записываются ещё и в
`data-mx-maths="tema:<имя>=<значение>"` (`TemaExpiry.mark()` / `readMark()`). Имена меток: expires, timer, vanish, reminder, hidden, fwd.
Обычные Matrix-клиенты видят такие сообщения как обычный текст.

---

## 7. Лицензия и закон

- Element X распространяется под **AGPL-3.0** (`LICENSE`) или по коммерческой лицензии Element (`LICENSE-COMMERCIAL`). По AGPL исходники изменённой версии нужно давать пользователям. Если это не подходит, нужна коммерческая лицензия от Element (licensing@element.io).
- Мессенджер на серверах в России может подпадать под требования к «организаторам распространения информации». Это стоит проверить с юристом до запуска.
