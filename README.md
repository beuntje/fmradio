# FM Radio POC

Android (Kotlin, minSdk 21) proof of concept, landscape, voor het Chinese autoradio-scherm (B9250L). Doel: de ingebouwde FM-radio-app ontdekken, starten en aansturen.

## Download

**[⬇ fmradio-poc.apk (laatste build)](https://github.com/beuntje/fmradio/releases/latest/download/fmradio-poc.apk)**

De APK wordt automatisch gebouwd door GitHub Actions (`.github/workflows/build.yml`) bij elke push naar `main`/`master` en verschijnt in de [release "latest"](https://github.com/beuntje/fmradio/releases/tag/latest). Het is een debug-build; sta "onbekende bronnen" toe bij installatie.

Installeren via adb:

```
adb install -r fmradio-poc.apk
```

## Functies

- **App-scanner**: lijst van apps (label + pakketnaam), kopieerknop per item, tik vult het doelveld.
- **Testknoppen**: Start Radio App, Media Prev / Play-Pause / Next (`AudioManager.dispatchMediaKeyEvent`), Broadcast-test (o.a. `com.microntek.radio.next`, `MEDIA_BUTTON`).
- **Stuurknop-logger**: `onKeyDown` en `dispatchKeyEvent` loggen keycode, naam en actie.
- **Logvenster** met tijdstempels, monospace, auto-scroll.
- **Online logging**: alle logs en info-data worden als JSON via POST verstuurd naar `https://logger.beuntje.com/fmradio` (best-effort, met wachtrij bij falen). Velden: `timestamp`, `type`, `message`, `data`, `deviceId`, `sessionId`.

## Zelf bouwen

Met Docker (geen lokale installaties nodig):

```
docker compose run --rm build
```

Resultaat: `fmradio-poc.apk` in de projectmap.

Of lokaal:

Open de map in Android Studio (JDK 17) en run `app`, of:

```
gradle assembleDebug
```

De APK staat dan in `app/build/outputs/apk/debug/app-debug.apk`.

## Structuur

| Bestand | Rol |
| --- | --- |
| `MainActivity.kt` | UI, log, key-logging, crash-handler |
| `AppScanner.kt` / `AppAdapter.kt` | App-lijst |
| `RadioController.kt` | Start, media keys, broadcasts |
| `OnlineLogger.kt` | POST naar de online logger |
