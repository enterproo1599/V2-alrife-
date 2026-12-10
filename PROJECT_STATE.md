# PROJECT_STATE.md

## Quick Context
Native Android Jetpack Compose supervision app ("الريف المصري" / `com.aistudio.siteprogress.kmzpro`), Room offline-first (v6, `exportSchema = true`), Google Auth (`CredentialManager`), named Firestore DB (`R.string.firestore_database_id`), App Check, Firebase AI Logic, CameraX, GNSS NMEA, KMZ/DXF/CSV/WhatsApp parsers, PDF/Web exports, Consultant Chat, Secure KeyStore, and Debug APK export.

## Completed
- **Phase 0–5**: Foundation, Room v1->v4 migrations, Google Auth, AutoSyncCoordinator, responsive Dashboard, Google Maps Compose + Rich KMZ / GroundOverlay parser.
- **Phase 6**: Dual-stage handover engine, camera EXIF/SHA-256 site photo processor, CameraX live barcode/QR scanner (`مسح كود`), KMZ placemark linking, attachment upload fallback, unit tests (`DualStageHandoverTest`, `DatabaseMigrationTest`).
- **Phase 7**: Consultant Chat (text, photo, voice notes with MediaRecorder/MediaPlayer), Room v6 `chat_messages` migration, SecureKeyStore AES-256-GCM for custom Gemini keys, 4 primary tabs + `المزيد` (`More` hub under `AppTab.SETTINGS`), full JUnit test suite & lint pass, and generated debug APK at `/apk/SiteProgress-debug.apk`.

## Status
- All 8 phases completed successfully with green Gradle build, passing JVM/Robolectric tests, and final APK bundle ready.

