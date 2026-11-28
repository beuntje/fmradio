---
applyTo: "**"
---
# Bevindingen op het echte apparaat (B9250L)

Bron: online logs van 2026-11-28 (deviceId `alps-B9250L`).

## Apparaat
- `Build.MANUFACTURER`/`MODEL`: `alps` / `B9250L`, MediaTek-platform.
- **Android 9.1, SDK_INT = 27** (de User-Agent meldt "Android 10.0", maar dat is onbetrouwbaar). Gebruik `minSdk 21`: met 29 gaf installatie "probleem bij het parseren van het pakket". Gebruik geen API's boven niveau 27 zonder `Build.VERSION.SDK_INT`-check.
- Logger werkt: HTTP POST naar `https://logger.beuntje.com/fmradio` komt aan.

## App-scan (47 apps)
- `com.android.fmradio` (label "FM-radio"): staat in de lijst, maar `getLaunchIntentForPackage` geeft **null**. Starten via deze weg werkt dus niet; probeer een expliciete activity/component of een andere radio-app.
- `com.acloud.stub.localradio` (label "Radio"), `com.acloud.stub.extradio` (label "localradio"), `com.acloud.stub.localmusic` ("muziek"), `com.acloud.stub.video`: waarschijnlijke head-unit radio/media-apps. Nog niet gestart getest.
- Overig head-unit: `com.autochips.bluetooth`, `com.autochips.android.backcar`, `com.xyauto.Settings`, `com.xyauto.dspSetting`, `com.xygala.canbus`, `com.zjinnova.zlink`, `altergames.carlauncher` (launcher), `com.pve.*` (download/navi/theme).
- Overig: Spotify, Waze, Podcast Addict, YouTube, Chrome, Maps.

## Stuurknoppen
- Toetsen komen binnen in de app via `onKeyDown` én `dispatchKeyEvent` (DOWN en UP): `KEYCODE_MEDIA_NEXT` = 87, `KEYCODE_MEDIA_PREVIOUS` = 88.
- Deze logs vielen samen met onze eigen `dispatchMediaKeyEvent`/broadcast-tests; verifieer met een echte stuurknop-druk.

## Actietests
- `AudioManager.dispatchMediaKeyEvent` (PREVIOUS): verstuurd zonder exception (effect op de radio niet bevestigd).
- Broadcasts `com.microntek.radio.next/prev/power`, `com.android.fmradio.next` en `MEDIA_BUTTON` (action 0 en 1): allemaal "OK" (geen exception; bewijst niet dat iemand ze ontvangt).

## Volgende stappen
- Test Start voor `com.acloud.stub.localradio` en `com.acloud.stub.extradio`.
- Onderzoek activities/receivers van `com.android.fmradio` (`PackageManager.getPackageInfo(..., GET_ACTIVITIES | GET_RECEIVERS)`) en log die online.
