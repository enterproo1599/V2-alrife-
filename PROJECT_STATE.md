# PROJECT_STATE.md

## Context
- Native Android (Kotlin/Compose M3, RTL) app `com.aistudio.siteprogress.kmzpro` ("الريف المصري").
- Offline-first Room v6 (`exportSchema=true`, explicit migrations 1->6) + Firestore named DB + App Check + Firebase AI.
- Repo: https://github.com/enterproo1599/V2-alrife- (main). Work dir: `/tmp/opencode/v2-alrife`.

## Upgrade progress (this run)
- Phase 0 done: AGENTS/Design reconciled (D1-D2-D3), baseline verified, `gemini-autofix.yml` workflow_dispatch-only. CI green.
- Phase 1 done (delta): app branding set to `الريف المصري` (+legacy migration incl. `THE KING 👑`), splash vector emblem (A + green leaves + golden `الريف`), theme toggle cycles SYSTEM/LIGHT/DARK/HIGH_CONTRAST (shell/login), hardcoded auth/chat gold text colors removed. CI green.
- Phase 2 done (delta): Permissions aligned to prompt matrix + `Permission/can()` added; login simplified to Google + invite-code redemption (no role pick/sample codes/seal clutter); Firestore rules tightened (request create owner/contractor, contractor-scoped section writes, consultant_chat rules added for D3). CI green.

## Already present in codebase (verify before rework)
- Room v6 + migrations + migration test; Google/CredentialManager auth; access-requests gate; role model incl. `owner_engineer`/`site_eng` alias; maps/KMZ/CameraX/chat/attachments/sync/bootstrap modules exist (needs prompt-specific audit per phase).

## Remaining / needs next pass (prompt Phases 3-7 detailed acceptance)
- Phase 3: audit/fix drain loop storm/backoff+BLOCKED, snapshot reconcile deletes, listener cleanup on uid/signout, SessionBootstrapper/AppCheck diagnostics edge cases.
- Phase 4: dashboard 360dp/fontScale1.3 overflow/clipping Compose UI test + fixes.
- Phase 5: Google Maps key/fallback/controls/fullscreen; KMZ polygon/point/style/folder/overlay fidelity; tap/long-press sector linkage.
- Phase 6: barcode scan/manual+camera flow polish, KMZ linkage badges/method, dual-stage handover fields/queues/photos/Storage rules+fallback.
- Phase 7: role-scoped settings/tabs, consultant chat tab visibility (D3), AI tab/default visibility per role.

## Constraints
- No local Android SDK/Gradle runtime here; authoritative verification is GitHub Actions.
- Do not stage/delete `apk/SiteProgress-debug.apk` (tracked upstream, missing locally).
- Do not touch `/root/workspace`.
