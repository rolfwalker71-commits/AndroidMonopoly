# Eidgenoss für Android

Handelsspiel nach dem Vorbild der **Schweizer Monopoly-Ausgabe** für Android-Smartphones und -Tablets (Android 8.0+, Kotlin/Jetpack Compose). Portierung der iOS-App Eidgenoss mit gleichem Funktionsumfang.

## Funktionen

- **Gegen Computer**: 1–5 Computergegner in drei Stufen (Leicht, Mittel, Schwer), inkl. Tauschhandel und Versteigerungen.
- **Mehrspieler an einem Gerät**: 2–6 Spieler reihum, auch gemischt mit Computergegnern.
- **Nearby-Mehrspieler**: mehrere Android-Geräte spielen über WLAN/Bluetooth (Google Nearby Connections, ohne Server). Ein Gerät ist Gastgeber, Computergegner können dazugeschaltet werden. Bricht ein Gerät weg, übernimmt der Computer dessen Figur.
- **Online mit Familie und Freunden**: Raum eröffnen, sechsstelligen Code weitergeben, beitreten, bis 6 Geräte. Läuft über den eigenen [GameHub-Server](https://github.com/rolfwalker71-commits/gameserver) und ersetzt Game Center der iOS-Version. Nach einem Verbindungsabbruch nimmt das Gerät seinen Platz wieder ein.
- Vollständige klassische Regeln: Gefängnis (Pasch, Busse, Befreiungskarte), Chance- und Kanzlei-Karten, Häuser und Hotels mit gleichmässigem Bauen, Hypotheken, Versteigerung, Tauschhandel, Schulden und Bankrott.
- Hausregeln: Startkapital, Los-Bonus, Parkplatz-Jackpot, Versteigerungen, Rundenlimit.
- Spielhilfen: Gefahr in Wurfweite, Farbgruppen-Übersicht, Vermögensvergleich.
- Spielbrett mit den 40 Feldern der Schweizer Ausgabe, Beträge in Franken (de-CH), Brett zoombar (Pinch/Doppeltipp).
- Audio komplett synthetisch erzeugt (keine Audiodateien), Haptik; alles abschaltbar.
- Spielstand wird bei Einzel- und Geräte-Partien automatisch gespeichert und kann fortgesetzt werden.
- Homescreen-Widget mit Spielstand.
- App-Update direkt aus den GitHub-Releases: Die App sucht beim Öffnen des Menüs (höchstens alle 6 Stunden) nach einer neuen Version und installiert sie auf Wunsch.
- Layouts für Smartphone (hoch/quer) und Tablet (mit Seitenleiste).

## Bauen

Voraussetzungen: JDK 17+, Android SDK (Plattform 36).

```bash
./gradlew :app:testDebugUnitTest   # Regel-Engine und 30 simulierte KI-Partien
./gradlew :app:assembleDebug       # Debug-APK
sh scripts/release.sh 1.1.1        # signierte Release-APK + GitHub-Release mit icon.png
```

Signierung über `keystore.properties` im Projektordner (nicht im Repo):

```properties
storeFile=/Users/…/.android/eidgenoss-release.jks
storePassword=…
keyAlias=eidgenoss
keyPassword=…
```

## Online-Modus (GameHub)

Standardadresse ist `wss://gamehub.rolfwalker.ch/ws`; Konto oder Einrichtung braucht es nicht.

- Spiel-Kennung `eidgenoss`, `gameVersion` `1`, höchstens 6 Geräte. Erhöht sich das Nachrichtenformat inkompatibel, `HubService.GAME_VERSION` erhöhen.
- Der Gastgeber ist massgebend (Peer 0). Mitspieler senden Aktionen, der Gastgeber den ganzen Spielstand. Nachrichten sind die JSON-Form von `NetMessage`.
- Verlangt der Server einen App-Schlüssel, `hubKey=…` in `keystore.properties` setzen.
- Lokaler Testserver: `./gradlew :app:assembleRelease -PhubUrl=ws://10.0.2.2:5467/ws`.

## Aufbau

| Ordner | Inhalt |
| --- | --- |
| `model` | Felder, Karten, Spielzustand, Regel-Engine, KI, Spielhilfen (rein, ohne UI, serialisierbar) |
| `game` | `GameController` (Ablauf, Animationen, KI-Takt, Netzwerk), Speichern |
| `net` | `GameTransport` mit `NearbyService` (Nearby Connections) und `HubService` (GameHub); Gastgeber ist autoritativ |
| `audio` | Klang-Synthese (AudioTrack) und Haptik |
| `ui` | Compose-Oberfläche, `AppModel` (ViewModel) als Einstieg |
| `widget` | Glance-Widget «Spielstand» |

## Hinweise

- «Monopoly» ist eine Marke von Hasbro. Dieses Projekt trägt deshalb einen eigenen Namen und eigenes Design; vor einer Veröffentlichung im Play Store sollte die Verwendung der originalen Feldnamen rechtlich geprüft werden.
- Nearby und Online verbinden nur Android-Geräte untereinander (kein Zusammenspiel mit der iOS-Version).
