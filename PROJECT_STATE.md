# PROJECT_STATE.md

## Quick Context
Multi-project construction supervision Android platform ("متابعة التنفيذ") built with Jetpack Compose (RTL Arabic + English), Room offline-first cache, zero-intervention Firebase Firestore auto-sync, Firebase AI Logic + optional user Gemini API key, and live connected HTML Web Portal.

## Completed
- Phase 0 docs (`Design.md`, `AGENTS.md`, `PROJECT_STATE.md`).
- Firebase provisioned (`gen-lang-client-0453109611` / DB `ai-studio-android-498349d4-cc66-49d8-b3ac-2ed0ae730c17`), `firestore.rules` verified via emulator tests (2/2) and deployed.
- Bespoke visual branding: Luxury `'A'` monogram launcher icon + drawable + `LuxuryIntroSplash` + calligraphic seals (`مكتب أ.د/ حسن مهدى`, `الريف المصرى`, `تنفيذ م/ عمرو حسين عيسى`).
- Domain & parsers: `ChainageEngine` (RTL flipped `500+0`, union math, overlap detection), `GeoCoordinateConverter`, `WhatsAppChatParser`, `SmartFileImporter` (`KMZ/KML/DXF/CSV/TXT`), `KmzGenerator`.
- Data & Sync: Room DB (`AppDatabase`), DataStore (`AppPreferencesStore`), `AppCheckInit`, `CloudSyncRepository`, `AutoSyncCoordinator`.
- Services: `AiAssistantService` (`Firebase.ai` + custom API key), `GnssNmeaAdapter`, `PdfReportExporter` (A4 Landscape RTL), `WebPortalExporter` (connected live HTML portal).
- UI: `AuthScreen` (Google + `طرق أخرى` role codes), `MainAppShell` + 5 tabs (`Dashboard`, `Map`, `Sections`, `Requests+Camera`, `Settings`).
- CI/CD: `.github/workflows/build-android.yml` hardened (read/write job split, explicit SDK 36.1/36 `--sdk_root` + 4 licenses, isolated-dir Gradle 9.3.1 wrapper bootstrap, CRLF-safe keystore decode, 3GB runner JVM cap, 3-secret guarded release build).
- Audit & Fix Loops (1–3): Fixed `DefaultLocale`, `InlinedApi` Bluetooth permissions, `ApplySharedPref`, `NoCredentialException` handling, HTML/Firestore XSS & ID validation in `WebPortalExporter`, Arabic-only `assetIdFor` collision bug, Bitmap recycling, Gemini model fallback, Kotlin compiler warnings (`!!`, `KTLC-288`, unchecked casts, AutoMirrored icons), and `UseKtx` / `RedundantLabel`.
- Verification: `compile_applet` succeeded; `EngineeringEngineTest` + `ExampleUnitTest` (all 8 tests) passed; Android Lint clean (`0 errors`, 0 code warnings).

## Next Step
Ready to sync to GitHub and verify the remote Actions workflow run (or paste any remote CI log if a runner-specific secret/environment issue appears).
