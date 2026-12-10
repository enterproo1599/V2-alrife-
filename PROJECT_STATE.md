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
- CI/CD: `.github/workflows/build-android.yml` (Node 24 native actions, explicit SDK 36.1/36, isolated Gradle 9.3.1 wrapper) + `.github/workflows/gemini-autofix.yml` + `scripts/auto_fix.py` (max 5-attempt Gemini API autofix & verify loop on build failures, auto-commit/push).
- Audit & Fix Loops (1–5): Fixed `DefaultLocale`, `InlinedApi`, `ApplySharedPref`, `NoCredentialException`, HTML/Firestore XSS, Arabic `assetIdFor` collision, `GnssNmeaAdapter` socket leak, `MainViewModel`/`SmartFileImporter` guards, `AutoSyncCoordinator` dependency-ordered drain, compiler/lint warnings, and `auto_fix.py` path-traversal & `.github` prefix sanitization.
- Verification: `compile_applet` & `./gradlew :app:assembleDebug` succeeded; `EngineeringEngineTest` + `ExampleUnitTest` (8/8) passed; `scripts/auto_fix.py` security/patch tests passed; signed APK packaged at `apk/SiteProgress-debug.apk` (31.13 MB).

## Next Step
Install or download `apk/SiteProgress-debug.apk` directly, or push to GitHub (`https://github.com/enterproo1599/V2-alrife-`) with `GEMINI_API_KEY` + Actions write permissions enabled.
