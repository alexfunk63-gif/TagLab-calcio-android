# Analisi Tag Mobile Android (MVP)

Progetto separato dall'app desktop, pensato per tagging rapido da telefono durante la visione live.

## Funzioni MVP

- Pulsantiera tag con eventi istantanei (`TAG`).
- Tag continui con `START/STOP` (intervalli).
- Timestamp in millisecondi rispetto all'inizio sessione.
- Nota opzionale associata al prossimo evento.
- Offset sincronizzazione manuale (`syncOffsetMs`) per riallineare al video PC.
- Export JSON tramite selezione file (Storage Access Framework).
- Bozza locale automatica (SharedPreferences) per non perdere lavoro in caso di chiusura app.

## JSON export

File `application/json` con struttura:

- `sessionLabel`
- `createdEpochMs`
- `sessionStartEpochMs`
- `syncOffsetMs`
- `events[]`:
  - `tag`
  - `type` (`marker`, `interval`, `interval_open_closed_on_export`)
  - `startOffsetMs`
  - `endOffsetMs`
  - `note`

## Build APK (cloud, senza Android Studio)

Puoi generare l'APK senza installare Android Studio in locale usando GitHub Actions.

Prerequisito: repository caricato su GitHub.

### Procedura

1. Apri il repository su GitHub.
2. Vai in `Actions`.
3. Seleziona workflow `TagLab Sport Android APK`.
4. Clicca `Run workflow`.
5. Attendi il job `build-apk`.
6. In fondo alla pagina del job, scarica l'artifact:
   - `taglab-sport-debug-apk`
7. Dentro l'artifact trovi:
   - `app-debug.apk`

## Build APK (Android Studio, opzionale)

1. Apri la cartella `AnalisiTagMobileAndroid` in Android Studio.
2. Attendi sync Gradle.
3. Build debug APK:
   - `Build > Build Bundle(s) / APK(s) > Build APK(s)`.
4. APK debug atteso in:
   - `app/build/outputs/apk/debug/app-debug.apk`

## Note integrazione futura con desktop

Per import nel programma desktop, basta leggere il JSON e convertire:

- `startMs = startOffsetMs + syncOffsetMs`
- `endMs = endOffsetMs + syncOffsetMs` (se presente)

In questo MVP i tag sono hardcoded in `MainActivity.kt`; prossimo step: caricarli da preset JSON.
