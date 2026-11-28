# Instructies: FM-radio POC (Android, Kotlin)

Bouw een eenvoudige Android Proof of Concept (POC) app in Kotlin (Android Studio, minSdk 29 / Android 11) in **landscape-modus**, bedoeld voor een Chinees Android-autoradio-scherm (model B9250L).

Doel: testen hoe we de ingebouwde FM-radio-app kunnen ontdekken, starten en aansturen.

## 1. App-scanner (PackageManager)
- Lees alle geïnstalleerde apps uit die een launcher-intent hebben, of waarvan pakketnaam/label woorden bevat zoals `radio`, `fm`, `tuner`, `car`, `bt`, `media` of `key`.
- Toon ze in een scrollbare lijst (RecyclerView) met weergavenaam en exacte pakketnaam (bijv. `com.xxx.fm`).
- Per item een knop om de pakketnaam naar het klembord te kopiëren.
- Tikken op een item vult het doel-pakketnaamveld.
- Declareer `<queries>` of `QUERY_ALL_PACKAGES` in de manifest, zodat alle apps zichtbaar zijn (package visibility).

## 2. Testknoppen voor radio-aansturing
- Invoerveld voor doel-pakketnaam (standaard `com.android.fmradio`, of de geselecteerde app uit de lijst).
- **Start Radio App**: `packageManager.getLaunchIntentForPackage(pkg)` met `FLAG_ACTIVITY_NEW_TASK`; meld in het log als de intent `null` is.
- **Media Next / Prev / PlayPause**: stuur `KeyEvent` (`KEYCODE_MEDIA_NEXT`, `KEYCODE_MEDIA_PREVIOUS`, `KEYCODE_MEDIA_PLAY_PAUSE`) via `AudioManager.dispatchMediaKeyEvent` (ACTION_DOWN gevolgd door ACTION_UP) en log het resultaat.
- **Stuur Broadcast-test**: probeer gangbare head-unit broadcast-actions, o.a. `com.microntek.radio.next` en `android.intent.action.MEDIA_BUTTON` (met `KeyEvent` extra `EXTRA_KEY_EVENT`). Log per actie succes of exception.

## 3. Stuurknop-logger
- Overschrijf `onKeyDown` én `dispatchKeyEvent` in `MainActivity`.
- Log `keyCode` en `KeyEvent.keyCodeToString(keyCode)` (plus action) in het logvenster, zodat zichtbaar is welke codes de stuurknoppen sturen terwijl de app actief is.
- Geef de event door aan `super` zodat normaal gedrag behouden blijft.

## UI-eisen
- Eenvoudig, landscape (`android:screenOrientation="landscape"`), grote goed leesbare knoppen en tekst (autoscherm).
- Layout: links de app-lijst, rechts invoerveld en knoppen, onderaan een scrollbaar logvenster (monospace, nieuwste regel onderaan, auto-scroll).

## Foutafhandeling
- Alle acties (scan, start, key-dispatch, broadcast, kopiëren) in `try/catch`; exceptions (klasse + message) komen in het logvenster, de app mag niet crashen.
- Optioneel: globale `Thread.setDefaultUncaughtExceptionHandler` die naar het log schrijft.
- Voorzie log-regels van tijdstempel.

## Online logging
- Stuur alle logregels en info-data (app-scanresultaten, key-events, start-/broadcast-resultaten, exceptions, apparaatinfo zoals `Build.MODEL`/`Build.VERSION.SDK_INT`) als JSON-payload via HTTP POST (`Content-Type: application/json`) naar `https://logger.beuntje.com/fmradio`.
- Payload bevat minimaal: `timestamp`, `type` (`log`/`scan`/`key`/`action`/`error`/`info`), `message`/`data` en een `deviceId`/`sessionId`.
- Declareer `android.permission.INTERNET` in de manifest; gebruik `HttpURLConnection` (geen extra dependencies) op een achtergrondthread/executor, nooit op de UI-thread.
- Verzenden is best-effort: fouten (geen netwerk, timeout) komen als regel in het logvenster, mogen de app niet laten crashen en blokkeren niets. Queue bij falen en probeer opnieuw.
- Ook de uncaught exception handler stuurt de crash naar de online logger.
- Zet de URL als constante op één plek.

## Technisch
- Taal: Kotlin, `minSdk 29`, View-based UI (XML) of eenvoudige Compose; houd dependencies minimaal.
- Eén `MainActivity` is voldoende; helpers mogen in aparte kleine klassen.
