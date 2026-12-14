# Skriptor — Android-App

Android-App, die Gespräche aufnimmt (oder Audio-/Videodateien liest), sie über
**ElevenLabs Scribe** mit Sprechererkennung transkribiert und das Protokoll mit
Sprecherfarben, Redeanteilen, Wiedergabe und Export darstellt. Kein eigener
Server nötig — der ElevenLabs-Key wird verschlüsselt auf dem Gerät gespeichert.

## Aufbau

```
app/src/main/java/com/skriptor/android/
  model/Models.kt            Word, Segment, Transcript — 1:1 zu skriptor/models.py
  core/Segments.kt           Wörter → Sprecherblöcke (Port von segments.py)
  core/Exporters.kt          txt · md · srt · vtt · json · csv (Port von exporters.py)
  core/SpeakerLabels.kt      "speaker_0" → "Stimme 1"
  provider/ElevenLabsProvider.kt  Upload, Modell-Rückfallkette, Fehlertexte
  data/Settings.kt           EncryptedSharedPreferences (API-Key, Sprache)
  data/SessionStore.kt       Ablage: sessions/<id>/{audio, meta.json, transcript.json}
  audio/Recorder.kt          MediaRecorder → m4a
  ui/                        Compose-Screens: Home, Record, Transcript, Settings
  ui/SkriptorViewModel.kt    Zustand, Transkriptionslauf, Export
app/src/test/                JUnit-Tests der Kernlogik (Port der Python-Tests)
PLAYSTORE.md                 Anleitung zur Veröffentlichung
```

## Bauen

Voraussetzungen: JDK 17, Android SDK (Platform 35, Build-Tools 35). Mit
Android Studio ist beides dabei — Ordner `android/` öffnen, fertig.

```bash
./gradlew testDebugUnitTest      # Unit-Tests
./gradlew assembleDebug          # Debug-APK
./gradlew bundleRelease          # signiertes App Bundle (braucht keystore.properties)
```

Ohne Android Studio: `local.properties` mit `sdk.dir=/pfad/zum/sdk` anlegen.

## Stack

Kotlin 2.1 · Jetpack Compose (Material 3) · Navigation Compose · OkHttp ·
minSdk 26 (Android 8) · targetSdk 35
