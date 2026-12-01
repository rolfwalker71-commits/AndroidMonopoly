# Eidgenoss für Android

Handelsspiel nach dem Vorbild der **Schweizer Monopoly-Ausgabe** für Android-Smartphones und -Tablets (Android 8.0+, Kotlin/Jetpack Compose). Portierung der iOS-App Eidgenoss mit gleichem Funktionsumfang.

## Funktionen

- **Gegen Computer**: 1–5 Computergegner in drei Stufen (Leicht, Mittel, Schwer), inkl. Tauschhandel und Versteigerungen.
- **Mehrspieler an einem Gerät**: 2–6 Spieler reihum, auch gemischt mit Computergegnern.
- **Nearby-Mehrspieler**: mehrere Android-Geräte spielen über WLAN/Bluetooth (Google Nearby Connections, ohne Server). Ein Gerät ist Gastgeber, Computergegner können dazugeschaltet werden. Bricht ein Gerät weg, übernimmt der Computer dessen Figur.
- **Online mit Familie und Freunden**: Raum eröffnen, sechsstelligen Code weitergeben, beitreten (Firebase Realtime Database, anonyme Anmeldung). Ersetzt Game Center der iOS-Version.
- Vollständige klassische Regeln: Gefängnis (Pasch, Busse, Befreiungskarte), Chance- und Kanzlei-Karten, Häuser und Hotels mit gleichmässigem Bauen, Hypotheken, Versteigerung, Tauschhandel, Schulden und Bankrott.
- Hausregeln: Startkapital, Los-Bonus, Parkplatz-Jackpot, Versteigerungen, Rundenlimit.
- Spielhilfen: Gefahr in Wurfweite, Farbgruppen-Übersicht, Vermögensvergleich.
- Spielbrett mit den 40 Feldern der Schweizer Ausgabe, Beträge in Franken (de-CH), Brett zoombar (Pinch/Doppeltipp).
- Audio komplett synthetisch erzeugt (keine Audiodateien), Haptik; alles abschaltbar.
- Spielstand wird bei Einzel- und Geräte-Partien automatisch gespeichert und kann fortgesetzt werden.
- Homescreen-Widget mit Spielstand.
- Layouts für Smartphone (hoch/quer) und Tablet (mit Seitenleiste).

## Bauen

Voraussetzungen: JDK 17+, Android SDK (Plattform 36).

```bash
./gradlew :app:testDebugUnitTest   # Regel-Engine und 30 simulierte KI-Partien
./gradlew :app:assembleDebug       # Debug-APK
sh scripts/release.sh 1.0.1        # signierte Release-APK + GitHub-Release mit icon.png
```

Signierung über `keystore.properties` im Projektordner (nicht im Repo):

```properties
storeFile=/Users/…/.android/eidgenoss-release.jks
storePassword=…
keyAlias=eidgenoss
keyPassword=…
```

## Online-Modus einrichten (Firebase)

1. In der [Firebase-Konsole](https://console.firebase.google.com) ein Projekt anlegen, Android-App mit Paketname `ch.rolfwalker.eidgenoss` hinzufügen.
2. **Authentication** › Anmeldemethode **Anonym** aktivieren.
3. **Realtime Database** anlegen und die Regeln aus `firebase/database.rules.json` übernehmen.
4. `google-services.json` herunterladen und nach `app/google-services.json` legen (ist ignoriert), neu bauen.

Ohne diese Datei baut die App trotzdem; der Online-Modus meldet dann «nicht eingerichtet».

## Aufbau

| Ordner | Inhalt |
| --- | --- |
| `model` | Felder, Karten, Spielzustand, Regel-Engine, KI, Spielhilfen (rein, ohne UI, serialisierbar) |
| `game` | `GameController` (Ablauf, Animationen, KI-Takt, Netzwerk), Speichern |
| `net` | `GameTransport` mit `NearbyService` (Nearby Connections) und `OnlineService` (Firebase); Gastgeber ist autoritativ |
| `audio` | Klang-Synthese (AudioTrack) und Haptik |
| `ui` | Compose-Oberfläche, `AppModel` (ViewModel) als Einstieg |
| `widget` | Glance-Widget «Spielstand» |

## Hinweise

- «Monopoly» ist eine Marke von Hasbro. Dieses Projekt trägt deshalb einen eigenen Namen und eigenes Design; vor einer Veröffentlichung im Play Store sollte die Verwendung der originalen Feldnamen rechtlich geprüft werden.
- Nearby und Online verbinden nur Android-Geräte untereinander (kein Zusammenspiel mit der iOS-Version).
