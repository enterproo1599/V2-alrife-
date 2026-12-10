# PROJECT_STATE.md

## Context
- Native Android (Kotlin/Compose M3, RTL) app `com.aistudio.siteprogress.kmzpro` ("الريف المصري").
- Offline-first Room v6 (`exportSchema=true`, explicit migrations 1->6) + Firestore named DB + App Check + Firebase AI.
- Repo: https://github.com/enterproo1599/V2-alrife- (main). Work dir for this upgrade: `/tmp/opencode/v2-alrife`.

## Phase 0 (Safety net) — done
- Verified Room v6 has explicit migrations (no destructive fallback) and `DatabaseMigrationTest` covers v1 rows/sync_queue survival.
- Reconciled `AGENTS.md` with upgrade rules (D1/D2, role-from-code only, 14-day offline verified membership cache, rules+tests per feature).
- `gemini-autofix.yml` is `workflow_dispatch` only (no auto-push on CI failure).
- Build/CI baseline: AGP 8.8.2 / Kotlin 2.1.10 / KSP 2.1.10-1.0.31 / Gradle 8.11.1; CI green on commit `4ab30c4` before this phase.

## Known constraints / risks
- No Android SDK in this execution environment; local verification is static + unit-test source checks; authoritative build/test is GitHub Actions `build-android.yml`.
- Large files to avoid refactoring except touched behavior: `MainViewModel.kt`, `MainAppShell.kt`, `CloudSyncRepository.kt`.
- `apk/SiteProgress-debug.apk` is tracked upstream but missing locally; never stage its deletion.

## Next phases (per upgrade prompt)
- Phase 1: BrandConstants + theme system (SYSTEM/LIGHT/DARK/HIGH_CONTRAST) + splash.
- Phase 2: Login/access requests/roles/contractor isolation (rules+tests).
- Phase 3: Sync engine + SessionBootstrapper + App Check diagnostics.
- Phase 4: Dashboard cleanup/overflow fixes.
- Phase 5: Google Maps + KMZ fidelity + map interactions.
- Phase 6: Sectors/handover workflow + attachments/photos.
- Phase 7: Settings/tabs/consultant chat/AI tab.
