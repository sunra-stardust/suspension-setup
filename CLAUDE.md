# Fahrwerk — agent instructions

Android app (Kotlin, Jetpack Compose) for ambitious mountain bikers: understand, set and save
suspension settings. Manufacturer recommendations per model year are preselected; the rider's
own changes are shown as deviations. Everything is stored on the device. Owner speaks German —
answer in German. Vision, phases and decisions: [`docs/ROADMAP.md`](docs/ROADMAP.md).

## A push is a release

Every push to `main` or `claude/*` runs `.github/workflows/ship.yml`: tests → signed APK →
emulator test (upgrade from the last release + fresh install) → GitHub Release → the owner's
phone offers the update. `claude/*` branches are fast-forwarded onto `main` and deleted.
So:

- `./gradlew verify` must be green **before** you push (unit + Robolectric UI tests, Android Lint, both flavors, debug builds).
- Push only your `claude/<topic>` branch — in the cloud and locally; `ship.yml` moves `main`. Agents never push `main` or tags.
- After pushing, check the run (`gh run list --workflow ship.yml --limit 3`) and report the outcome with the version number.
- Commit subjects become the release notes shown in the app: write them as short German change notes ("Dämpfer: HSC-Regler ergänzt").
- Pipeline details, failed runs, rollback: skill **`ship`**.
- Exception: a `claude/*` push whose head commit contains `[catalog-review]` does not ship — the monthly catalog research routine (skill **`catalog-research`**) proposes data as a PR against `main`; the owner's merge ships it.
- Same for `[owner-review]`: changes to protected paths (risk class R3 in [`docs/HARNESS.md`](docs/HARNESS.md) — storage format, manifest, updater, build, workflows, hooks, `.claude/settings.json`, this file) go as a PR labelled `needs-owner`; every commit body ends with `[owner-review]`.

## Rules

1. **Manufacturer data** (pressures, clicks, charts, adjusters, model years) only from verified primary sources — skill **`catalog-data`**. A wrong number is worse than a missing one.
2. **UI text** lives in `res/values/strings.xml` (English, default) and `res/values-de/strings.xml` (German) — every string in both; damping controls use rotation vocabulary, never +/− — skill **`ui-text`**.
3. **Stored data is rollback-safe:** only add keys/fields; never rename or delete stored keys without a migration and a test (an older release must still read what a newer one wrote). `garage.json` changes go through `GarageDoc` (edits the JSON in place, so unknown fields survive). The pre-phase-3 DataStores are imported once on the very first start and never written or deleted (`LegacyStorageTest`, `GarageRepositoryTest`); `rollback.yml` refuses releases that only know them. New files go through `JsonFile`/`JsonSaver`.
4. **Logic change ⇒ unit test. New screen or flow ⇒ extend `AppSmokeTest`.** Reproduce a bug as a failing test first.
5. **Two flavors:** `github` (sideload, self-updater, INTERNET + REQUEST_INSTALL_PACKAGES) and `play` (no self-update code or permissions — Google Play policy). Flavor-specific code goes in `src/github` / `src/play` behind `update/Distribution`.
6. No new permissions, network use, analytics or accounts unless the owner asks. (Exceptions so far, both for the Pflege reminders: POST_NOTIFICATIONS, requested when the rider switches them on, and RECEIVE_BOOT_COMPLETED, so they go on after a reboot; WorkManager's foreground-service additions are removed in the main manifest.)
7. Never force-push `main`, delete tags/releases, or touch the signing secrets.

Rules 6–7, "verify before push" and the protected paths are enforced by the PreToolUse hook
`.claude/hooks/guard.py` (tests: `python3 scripts/test_harness.py`). A denied command comes with
the reason — follow it, don't work around it. Protected paths: `.claude/hooks/protected-paths.txt`.

## Commands

| | |
|---|---|
| Verify (Linux/cloud) | `./gradlew verify` |
| Verify (Windows) | `.\scripts\verify.ps1` (sets Android Studio's JBR 21; the Bash tool is broken on this machine — use PowerShell) |
| Harness hook tests | `python3 scripts/test_harness.py` |
| Single test class | `./gradlew :app:testGithubDebugUnitTest --tests '*ScenarioDataTest'` |
| Ship status | `gh run list --workflow ship.yml --limit 3` |
| Roll back | `gh workflow run rollback.yml -f version=<x.y.z>` (details: skill `ship`) |

Cloud sessions install the Android SDK via the SessionStart hook (`scripts/cloud-setup.sh`); it needs `dl.google.com` in the environment's allowed domains. Without it, rely on CI.

## Code map (`app/src/main/java/dev/suspension/app/`)

- `data/` — catalog (`ComponentCatalog`, data in `src/main/resources/catalog/catalog.json`), bike profile, scenario rows and defaults, temperature model, storage (`GarageRepository` → `files/garage.json`; `JsonFile`/`JsonSaver` write atomically and report trouble; `LegacyStorage`/`LegacyStores` read the pre-phase-3 DataStores for the one-time import).
- `data/BikeTraits` — what the app knows for sure about the selected bike (motor from the catalog bike's `motor` or the profile, Bosch drive, SRAM brakes/AXS, ONOFF post, Level RR frame, Fox fork/shock, air/coil shock). Every text that names a motor, maker or part carries a condition on these traits and has a neutral variant or disappears; `BikeConsistencyTest` checks every catalog bike. New bike-specific text ⇒ add a condition.
- `care/` — Pflege tab: static content (`CareContent`, `MaintCatalog`, verbatim from the owner's spec, tags are an enum), `DueCalculator`, `ReminderPlanner` (pure), `CareRepository` → `files/care.json` per bike (the garage's first bike keeps the top-level data so older releases read it; other bikes under `bikes`), `CareReminders` + worker (WorkManager, daily 09:00, all bikes). UI in `ui/care/`.
- `data/BikeState` — everything the tabs show about the selected bike, derived from the garage in one pure function. `data/RideLog` + `RideLogRepository` → `files/history.json` (rides and automatic copies, `BikeSnapshot` take/restore); `data/Backup` — all three documents in one file, checked before import.
- `ui/AppRoot` + `ui/TabViewModels` — tabs, overlays, one ViewModel per tab, `MessagesViewModel` for the bottom line with undo.
- `ui/` — Compose screens (Setup with Vorlage tabs, Diagnose, Basics, component pickers, `BikesOverlay`, `RideLogOverlay`, `BackupSection`), dialogs in `components/Dialogs.kt`, `UpdateUi` (banner, app card, safe mode), `components/`, `theme/`.
- `update/` — OTA logic shared by both flavors (`Release`, `UpdateViewModel`); `src/github/…/update/GitHubUpdater` does the network + install.
- `safety/CrashGuard` — crash-loop detection → safe-mode screen with update check.
- Tests: `app/src/test/…` (JUnit 5 + Robolectric/JUnit 4 via the vintage engine). Device test: `scripts/device-smoke.sh`.
