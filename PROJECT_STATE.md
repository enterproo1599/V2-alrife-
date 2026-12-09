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
- CI/CD: `.github/workflows/build-android.yml` added (auto-runs unit tests, builds `SiteProgress-debug.apk` on every push, optional Release AAB/APK with secrets).
- Verification: `EngineeringEngineTest` + `ExampleUnitTest` passed; `compile_applet` succeeded; security grep clean.

## Next Step
Ready for user review on streaming Android emulator, project creation/import, and optional HTML portal publishing.
