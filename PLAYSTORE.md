# Skriptor in den Google Play Store bringen

Schritt-für-Schritt vom fertigen Projekt bis zur Veröffentlichung. Zeitbedarf:
Konto und Build an einem Nachmittag, die Prüfung durch Google dauert danach
meist 1–7 Tage (beim allerersten Release eines neuen Kontos eher länger).

---

## 0. Was du brauchst

| | |
|---|---|
| **Google-Play-Entwicklerkonto** | https://play.google.com/console — einmalig 25 US-$, Identitätsprüfung (Ausweis) nötig |
| **Android Studio** *(empfohlen)* oder JDK 17 + Android SDK | https://developer.android.com/studio |
| **Testgerät** | ein echtes Android-Handy (ab Android 8 / API 26) |
| **ElevenLabs-Key** | nur zum Testen der App, kommt **nicht** in die App |

> **Wichtig seit 2023/24:** Neue **Privatkonten** müssen vor dem Produktions-Release
> einen *geschlossenen Test* mit mindestens **12 Testern über 14 Tage** durchlaufen
> und danach einen Antrag auf Produktionszugang stellen. Organisationskonten
> (mit D-U-N-S-Nummer) sind davon ausgenommen. Plane das ein.

---

## 1. Projekt öffnen und auf dem Handy testen

```
Android Studio → Open → Ordner  android/
```

Gradle synchronisiert sich selbst (Wrapper, Gradle 8.11, AGP 8.9). Danach:

1. Handy per USB anschließen, **Entwickleroptionen → USB-Debugging** aktivieren
2. ▶ *Run 'app'* — die Debug-Variante installiert sich als `com.skriptor.android.debug`
3. In der App: Einstellungen → API-Key eintragen → eine Aufnahme transkribieren

Ohne Android Studio geht es auch per Kommandozeile:

```bash
cd android
./gradlew assembleDebug            # → app/build/outputs/apk/debug/app-debug.apk
adb install app/build/outputs/apk/debug/app-debug.apk
```

---

## 2. Applikations-ID und Version festlegen

In `app/build.gradle.kts`:

```kotlin
applicationId = "com.skriptor.android"   // ⚠️ nach dem ersten Upload NIE mehr änderbar
versionCode = 1                          // bei jedem Upload um 1 erhöhen
versionName = "1.0.0"                    // frei, wird im Store angezeigt
```

Wenn du eine eigene Domain hast, nimm sie umgekehrt (`de.deinname.skriptor`).
Die ID muss weltweit eindeutig sein — Play lehnt bereits vergebene ab.

---

## 3. Upload-Schlüssel erzeugen (einmalig)

Google signiert die App für die Nutzer selbst (*Play App Signing*); du brauchst
nur einen **Upload-Key**, mit dem du Google beweist, dass die Uploads von dir kommen.

```bash
cd android
keytool -genkeypair -v \
  -keystore skriptor-upload.jks \
  -alias upload \
  -keyalg RSA -keysize 2048 -validity 10000
```

Dann `keystore.properties.example` nach `keystore.properties` kopieren und ausfüllen:

```ini
storeFile=skriptor-upload.jks
storePassword=…
keyAlias=upload
keyPassword=…
```

Beide Dateien stehen in `.gitignore`. **Sichere die `.jks` und die Passwörter**
(Passwort-Manager, verschlüsseltes Backup). Geht der Upload-Key verloren, kannst
du ihn über die Play Console zurücksetzen — das dauert aber Tage.

---

## 4. Release-Bundle bauen

Play akzeptiert für neue Apps nur **App Bundles (.aab)**, keine APKs.

```bash
./gradlew bundleRelease
# → app/build/outputs/bundle/release/app-release.aab
```

Der Build ist minimiert (R8) und signiert, sofern `keystore.properties` vorhanden ist.
Zur Kontrolle vorher einmal die Release-Variante auf dem Handy installieren:

```bash
./gradlew assembleRelease && adb install -r app/build/outputs/apk/release/app-release.apk
```

Oder in Android Studio: **Build → Generate Signed Bundle / APK → Android App Bundle**.

---

## 5. App in der Play Console anlegen

https://play.google.com/console → **App erstellen**

| Feld | Wert |
|---|---|
| Name | Skriptor |
| Standardsprache | Deutsch (Deutschland) |
| App oder Spiel | App |
| Kostenlos/Kostenpflichtig | Kostenlos (Umstellung auf kostenpflichtig ist später nicht möglich — umgekehrt schon) |

### 5a. Dashboard „App einrichten" — alle Punkte abarbeiten

1. **Datenschutzerklärung** — Pflicht, weil die App Audio aufnimmt und an
   ElevenLabs sendet. Eine öffentliche URL ist nötig (GitHub Pages, eigene
   Website). Inhalt: welche Daten (Audioaufnahmen, API-Key), wohin (ElevenLabs,
   USA), was lokal bleibt, Kontaktadresse. Vorlage: `PRIVACY-TEMPLATE.md` unten.
2. **App-Zugriff** — „Alle Funktionen sind ohne besondere Zugangsdaten nutzbar"
   stimmt hier **nicht**: Google-Tester brauchen einen ElevenLabs-Key. Wähle
   „Eingeschränkter Zugriff" und hinterlege einen Test-Key mit Anleitung
   („Einstellungen → API-Key → einfügen"). Lege dafür bei ElevenLabs einen
   separaten Key mit kleinem Kontingent an.
3. **Werbung** — Nein
4. **Inhaltseinstufung** — Fragebogen ausfüllen (Tool/Produktivität, keine
   anstößigen Inhalte) → ergibt „USK 0 / PEGI 3"
5. **Zielgruppe** — 18 und älter (vermeidet die Kinder-Richtlinien)
6. **Nachrichten-Apps / COVID / Datensicherheit** — Nein / Nein / **Ausfüllen:**

   **Datensicherheit (wichtig, wird geprüft):**
   - Erhebt Daten: **Ja**
   - *Audiodateien* → wird geteilt mit Dritten (ElevenLabs) → Zweck: App-Funktionalität → nicht optional
   - *Andere Nutzerinhalte* (Sprechernamen, Titel) → nur auf dem Gerät → nicht geteilt
   - Verschlüsselung bei der Übertragung: **Ja** (HTTPS)
   - Löschung: Nutzer kann Daten löschen (Sitzung löschen in der App)
   - Sammelt keine Standort-, Kontakt-, Finanz-, Gesundheitsdaten

7. **Staatliche Apps / Finanzfunktionen** — Nein

### 5b. Store-Eintrag (Hauptseite)

Pflichtmaterial — liegt fertig in `store/` (erzeugt von `store/render_store_assets.py`,
Texte in `store/STORE-TEXT.md`). Die drei Screenshots sind Mockups der echten
Oberfläche; Google akzeptiert das, besser sind aber echte Aufnahmen vom Gerät —
ersetze sie, sobald du die App auf dem Handy hast.

| Element | Anforderung |
|---|---|
| App-Symbol | 512 × 512 px PNG, 32-bit, ≤ 1 MB — aus `ic_launcher` exportieren |
| Vorstellungsgrafik | 1024 × 500 px PNG/JPG |
| Screenshots Handy | mind. 2, max. 8; 16:9 oder 9:16, min. 320 px, max. 3840 px |
| Kurzbeschreibung | ≤ 80 Zeichen |
| Vollständige Beschreibung | ≤ 4000 Zeichen |
| Kategorie | Produktivität |
| E-Mail-Kontakt | Pflicht, wird öffentlich angezeigt |

Screenshots: App auf dem Handy öffnen, **Power + Leiser** — oder in Android
Studio den Emulator und dessen Kamera-Button. Mindestens: Startseite mit
Sitzungen, Protokoll mit Sprecherfarben, Aufnahme-Screen.

Textvorschlag:

> **Kurz:** Gespräche aufnehmen, mitschreiben lassen, jede Stimme ihrer Person zuordnen.
>
> **Lang:** Skriptor transkribiert Besprechungen, Interviews und Gesprächsrunden
> und ordnet jeden Satz dem Sprecher zu, der ihn gesagt hat — erkannt an der Stimme.
> Aufnahme direkt in der App oder aus einer Datei, Sprecher per Fingertipp
> benennen, Redeanteile auf einen Blick, Export als Text, Markdown, Untertitel
> (SRT/VTT), JSON oder CSV. Die Transkription läuft über ElevenLabs Scribe —
> du brauchst einen eigenen ElevenLabs-API-Key. Alles andere bleibt auf deinem
> Gerät.

---

## 6. Release hochladen

**Testen → Interner Test → Neuen Release erstellen**

1. *Play App Signing* akzeptieren (Google verwaltet den App-Signaturschlüssel)
2. `app-release.aab` hochladen
3. Versionshinweise eintragen (z. B. „Erste Version")
4. Speichern → Release überprüfen → **Rollout starten**
5. Unter *Tester* eine E-Mail-Liste anlegen und den Opt-in-Link verteilen —
   innerhalb von Minuten kannst du die App aus dem Store installieren

Dann die Stufen hochgehen:

```
Interner Test  →  Geschlossener Test (≥ 12 Tester, 14 Tage, nur Privatkonten)
               →  Antrag auf Produktionszugang  →  Produktion
```

Bei **Produktion → Neuen Release erstellen** dasselbe Bundle (oder ein neueres
mit höherem `versionCode`) hochladen, Länder auswählen (z. B. alle), Rollout
starten. Nach der Google-Prüfung ist die App unter
`https://play.google.com/store/apps/details?id=com.skriptor.android` erreichbar.

---

## 7. Updates veröffentlichen

1. `versionCode` +1, `versionName` anpassen
2. `./gradlew bundleRelease`
3. Play Console → Produktion → Neuen Release erstellen → hochladen → Rollout
   (optional *gestaffelt*, z. B. erst 20 % der Nutzer)

---

## Typische Ablehnungsgründe und wie du sie vermeidest

| Ablehnung | Ursache | Abhilfe |
|---|---|---|
| „Datensicherheitsformular stimmt nicht mit App überein" | Audio-Weitergabe an Dritte nicht deklariert | Abschnitt 5a Punkt 6 genau so ausfüllen |
| „Prüfer konnte App nicht testen" | kein API-Key hinterlegt | Test-Key unter *App-Zugriff* mit Schritt-für-Schritt-Anleitung |
| „Foreground-Service ohne erkennbaren Zweck" | dataSync-Service muss erklärt werden | Unter *App-Inhalte → Foreground-Service-Berechtigungen* Typ **dataSync** wählen, Begründung: „Upload und Transkription langer Aufnahmen laufen weiter, wenn die App in den Hintergrund geht"; kurzes Video/Screenshot der Fortschritts-Benachrichtigung anhängen |
| „Mikrofon-Berechtigung ohne erkennbaren Zweck" | Prominent Disclosure fehlt | Die App fragt erst beim Antippen von *Aufnehmen* — das reicht; im Store-Text die Aufnahme-Funktion nennen |
| „Fehlende Datenschutzerklärung" | URL nicht erreichbar oder Inhalt generisch | Eigene, konkrete Erklärung mit ElevenLabs als Empfänger |
| Target-API zu alt | Play verlangt jährlich das aktuelle Level | `targetSdk` in `build.gradle.kts` erhöhen, neu bauen |

---

## PRIVACY-TEMPLATE.md

```
# Datenschutzerklärung — Skriptor

Verantwortlich: <Name>, <Adresse>, <E-Mail>

## Welche Daten verarbeitet werden
- Audioaufnahmen, die du in der App aufnimmst oder auswählst
- Dein ElevenLabs-API-Key (verschlüsselt auf dem Gerät gespeichert)
- Titel und Sprechernamen, die du eingibst (nur auf dem Gerät)

## Wohin Daten übertragen werden
Zur Transkription wird die Audiodatei per verschlüsselter Verbindung an
ElevenLabs, Inc. (USA) übertragen. Es gelten die Datenschutzbestimmungen von
ElevenLabs: https://elevenlabs.io/privacy-policy
Skriptor selbst betreibt keinen Server und erhält keine Daten.

## Speicherung und Löschung
Aufnahmen und Protokolle liegen ausschließlich im privaten Speicher der App.
Über „Sitzung löschen" werden sie vollständig entfernt; das Deinstallieren der
App löscht alle Daten.

## Berechtigungen
- Mikrofon: nur für Aufnahmen, die du selbst startest
- Internet: nur für die Verbindung zu ElevenLabs

## Deine Rechte
Auskunft, Berichtigung, Löschung — schreib an <E-Mail>.

Stand: <Datum>
```
