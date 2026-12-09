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
- CI/CD: `.github/workflows/build-android.yml` upgraded to Node 24 native actions (`checkout@v5`, `setup-java@v5`, `setup-android@v4`, `setup-gradle@v6`, `upload/download-artifact@v7`, `action-gh-release@v3`), read/write job split, explicit SDK 36.1/36 `--sdk_root`, isolated Gradle 9.3.1 wrapper bootstrap, CRLF-safe keystore decode, 3GB runner JVM cap.
- Audit & Fix Loops (1–4): Fixed `DefaultLocale`, `InlinedApi` Bluetooth permissions, `ApplySharedPref`, `NoCredentialException`, HTML/Firestore XSS & ID validation, Arabic `assetIdFor` collision, `GnssNmeaAdapter` socket leak & `SupervisorJob`, `MainViewModel` malformed-file crash guard & merged-asset ID sync, XML XXE/SAX crash guard in `SmartFileImporter`, dependency-ordered `AutoSyncCoordinator` queue drain, and compiler/lint warnings (`!!`, `KTLC-288`, unchecked casts, `UseKtx`, `RedundantLabel`).
- Verification: `compile_applet` succeeded; `EngineeringEngineTest` + `ExampleUnitTest` (all 8 tests) passed.

## Next Step
Ready for the user's sync/push to GitHub (`https://github.com/enterproo1599/V2-alrife-`) so GitHub Actions builds cleanly without Node 20 or `setup-java v4` warnings.
