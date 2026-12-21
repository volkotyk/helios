# Agent Log

Newest entries go at the top. Format: [kb_maintenance_rules.md](rules/kb_maintenance_rules.md) § Log.

## [2026-12-21] feature | menu entry "Uruchom ponownie Heliosa"
- The owner asked for a clock reboot in the menu. Helios is an ordinary app: Android lets only a system app reboot, and the sc2t tools bridge has no reboot operation. A Helios restart is what cleared the stuck dock lamp on 2026-12-21, so the menu gets that instead.
- New glue class `AppRestart`: sets an alarm for `MainActivity` (2.2 s), stops `HeliosService`, finishes the activities, ends the process after 700 ms. The HOME role also brings Helios back.
- `NavigationMenu`: entry after `Aplikacje`, with a confirm dialog; refused while an update installs.
- New strings in en, de, uk: `Uruchom ponownie Heliosa`, `Uruchomić Heliosa ponownie?`, `Uruchom ponownie`, `Trwa aktualizacja Heliosa. Spróbuj później.`
- Risk: Android 10 can block the alarm activity start in the background; then the HOME role restarts Helios (hypothesis, not checked on a clock).
- Verified: CI (Gradle test, lint, build). Not checked on a clock.
- roles: Android Developer, Localization Translator
- fork-only: yes; upstream files touched: `NavigationMenu.java`, `en.json`, `de.json`

## [2026-12-21] fix | dock lamp: read it again after a dock reconnect, retry on/off
- Incident 2026-12-21 (HA history and error log): the dock lamp stayed on and the dock button did nothing. HA `light.toggle` at 08:53 and 08:59 returned `Helios refused the command: error NullPointerException`; the exception came from the OEM binder through `reply.readException()`. The dock disconnected and connected again at 09:08, 10:12 and 10:16.
- Cause 1 (confirmed in source): `dock_disconnect` clears `ledOn`, and `dock_connect` does not read it again. HA showed the lamp unavailable and refused commands until the binder restarted (a power cycle fixed it).
- Cause 2 (hypothesis, no device log): the wake-word wink (`HeliosService.blinkLamp`) turned the lamp on, the OEM refused the second call, and the error was ignored, so the lamp stayed on.
- Fix: `dock_connect` posts `DockController.refreshLamp` after 1 s; it reads `isLedOn` (or keeps the blink restore state). New pure class `LampRetry`: on/off and the reconnect read run up to 3 times, 300 ms apart (`switchLamp`, `restoreLamp`). `LampRetryTest` covers it.
- Risk: a retry sleeps under `lampLock`; on the main thread (reconnect read) the worst case is 600 ms. A permanent OEM failure still needs a restart.
- Verified: `javac` of `DockController` and `LampRetry` against android.jar, `LampRetryTest` 3/3 with JUnit. Local Gradle could not start (loopback refused in the sandbox); Gradle test, build and lint run in CI. Not checked on a clock.
- roles: Android Developer, Debugger, QA Engineer
- fork-only: yes; upstream files touched: `DockController.java`

## [2026-12-08] fix | fewer false wake-ups: stricter wake word, follow-up only on a question
- The owner reported up to 10 voice sessions a day without "Okay Nabu". HA history of the voice state sensor (2026-12-03..06) shows 5-9 sessions a day, and chains of up to 20 runs in one session (2026-12-06 14:54-14:59).
- Cause 1 (hypothesis, no transcripts kept): the wake engine used cutoff 0.85, window 5, the most lenient preset of the model. New pure class `WakeTuning`: cutoff 0.95, window 7.
- Cause 2 (confirmed in source): `AssistClient.runVoice` listened again 6 s after every answer, so TV sound or the clock's own answer started the next run. Now it listens again (15 s) only when HA returns `continue_conversation`; otherwise the session ends (`follow_up_skipped` event).
- Risk: a real "Okay Nabu" from far away can now be missed. If so, lower `WakeTuning.CUTOFF` to 0.90-0.92.
- Verified: `WakeTuningTest` with javac + JUnit in a cloud container. Gradle build and lint run in CI. Not checked on a clock.
- roles: Android Developer, QA Engineer
- fork-only: yes; upstream files touched: `AssistClient.java`, `WakeWordListener.java`

## [2026-11-28] fix | light panel sized in screen units, not dp
- The owner's photo of v0.21.192: the panel was cut on the right (switch, close) and at the bottom (presets). Cause: the layout used dp; the clock density is above 1, so 760 dp is wider than the 800-pixel screen.
- The dialog window now covers the whole screen; a tap on the free space around the panel closes it (the owner could not close it: the close button was off-screen and there was no free space outside the dialog).
- `LightPanel` now uses its own unit: pixels per 800 x 480 screen unit (`min(long side/800, short side/480)`), for sizes, margins and text. `VerticalSlider` thumb height follows the slider width.
- Verified: `javac` against android-all 10. Not checked on a clock yet.
- roles: Android Developer, Frontend Developer
- fork-only: yes; upstream files touched: none

## [2026-11-28] feature | light panel v2: fits the screen, quick colours, the light's presets
- The owner reported on the clock: the hue slider of v0.21.190 was below the screen edge (the panel was taller than 480 units, a Dialog does not scroll) and asked for real colours (green, blue) and the lamp presets, with vertical sliders like the WallPanel more-info.
- `LightPanel` new layout, about 760 x 416 units, no scroll: header (name, `Włączone` switch, `Zamknij`), then vertical brightness and white temperature sliders (temperature track painted warm to cold), 8 quick colour buttons (`LightControls.PRESET_HUES`, full saturation), and one button per entry of the light's `effect_list` (`off` reads `Bez efektu`). The active colour button gets an outline; the active preset gets the accent fill. The hue slider is removed.
- New glue view `VerticalSlider` (drawn in code): sends once on release, a refresh does not move it while it is under the finger.
- `LightControls`: `effect` and `effect_list` added to `ATTRIBUTES`; new `effects`, `effect`, `inColor`, `effectData(name)` (only a name from the light's own list), `active(name)`, `presetIndex()` (nearest preset hue within 15 degrees, colour mode only), `list(json)`. Tests in `LightControlsTest`.
- New strings `Efekty`, `Bez efektu` in en, de, uk.
- Security: no new permission or service; `effect` is sent only when the light itself lists the name.
- Verified in a cloud container without the Android SDK: `javac` against the Robolectric android-all 10 jar and the JUnit suite: 281 tests, the same 10 environment failures as the base commit. Gradle runs in CI. Not checked on a clock: the layout size on the real density, the touch feel of the sliders.
- roles: Android Developer, Frontend Developer, Localization Translator, QA Engineer
- fork-only: yes; upstream files touched: `en.json`, `de.json`

## [2026-11-28] feature | light panel on a long press, menu hold only in the top-left corner
- Collapsed bar: the 1 s menu hold now starts only in the top-left corner (`TopBar.MENU_CORNER_W/H` = 96 x 72 units, `TopBar.inMenuCorner`). Before, a hold anywhere opened the menu and cancelled the tile under the finger, so tiles had no long press.
- New pure class `LightControls` (+ `LightControlsTest`): which controls a light supports, from `supported_color_modes` (brightness, `color_temp`, hs/xy/rgb/rgbw/rgbww); current values stay -1 when unknown; service data `brightness_pct` 1-100, `color_temp_kelvin` clamped to the light's range (2000-6500 K when it reports none), `hs_color` [hue, 100]. Never mireds.
- New glue `LightPanel`: on/off switch, brightness, white temperature and a hue slider; a slider sends one `light.turn_on` when the finger lifts and is not moved by a refresh while it is held. `MainActivity.lightPanel` re-checks live HA, a known entity and `turn_on`/`turn_off` only before each call.
- `DashboardView.Actions` gets a default `onHold`; a tile whose entity is `light.*` gets a long-click listener. Other tiles keep the old behavior. `DashboardSpec.attributes()` keeps `LightControls.ATTRIBUTES` for light entities.
- New strings `Kolor`, `Temperatura bieli: ` in en, de, uk. Reused `Jasność: `, `Włączone`, `Zamknij`.
- Security: no new permission, host or command type; service data is built in code, never from config text.
- Verified in a cloud container without the Android SDK: `javac` of all main and test sources against the Robolectric android-all 10 jar, then the JUnit suite: 279 tests, 10 failures that also fail on the base commit (Android stubs: AppearanceTest, ThemeTest, UpdaterTest, OverlayGeometryTest). `TranslationsTest`, `TopBarTest`, `LightControlsTest`, `DashboardSpecV6Test` pass. Gradle `testDebugUnitTest assembleDebug lintDebug` runs in CI on the PR. Not checked on a clock: the long press, the sliders, the light reaction.
- roles: Android Developer, Frontend Developer, Localization Translator, QA Engineer, Critic
- fork-only: yes; upstream files touched: `DashboardView.java`, `MainActivity.java`, `DashboardSpec.java`, `DashboardSpecV6Test.java`, `en.json`, `de.json`

## [2026-11-27] feature | tile name larger than its state (test release for the in-app update)
- `DashboardView.Tile.scale`, FIT layout only: the title fits 19-24 units (was a fixed 17), the value fits 14-18 units (was 24-28). BIG_FIT, LARGE_VALUE, ROWS and CLOCK are not changed. The owner asked for it on the clock to test an update over the air.
- Risk: a FIT tile that shows a reading (`entity`, `tile` with a sensor) now shows the number smaller than its name.
- Verified: `testDebugUnitTest assembleDebug lintDebug` with `-PheliosVersionName=0.21.999 -PheliosVersionCode=100999 -PheliosReleaseRepository=volkotyk/helios`. No new unit test: the change is two text sizes in View glue.
- roles: Frontend Developer, DevOps / Build Engineer
- fork-only: yes; upstream files touched: `DashboardView.java`
- pages: `.agents/rules/fork-upstream-sync.md`

## [2026-11-27] feature | automatic update check with a one-tap install
- New pure class `UpdateCheck` (+ `UpdateCheckTest`): first check 2 min after the service starts, then every 6 h; each failure doubles the wait from 15 min up to 6 h; never sooner than 2 min. It offers a stored version only while it is newer than `BuildConfig.VERSION_NAME`, so an installed update clears the offer.
- New glue `UpdateWatch` in `HeliosService`: calls the new `Updater.latest()` (metadata only, the same `ReleaseInfo.parse` and `Updater.decision`, no status, no download) on the `network` executor. Prefs in `helios`: `update_check_off`, `update_checked_at`, `update_check_failures`, `update_found`. The attempt time is stored before the request, so a restart loop cannot exceed the limit.
- `DashboardView`: button `Aktualizuj X.Y.Z` in the bar left of the HA icon; a tap runs `HeliosService.update()` (`Updater.run()`, all checks unchanged). Touch area: the bar and the gap under it, 60 units high (under the 64-unit guideline; the bar is 52). Collapsed bar: `TopBar.shown` has a 5-argument form, so each find brings the bar back for 8 s.
- `MainActivity.onDestroy` clears the update listener next to the music and appearance listeners, so the service does not keep the old dashboard.
- Menu: `Aktualizacja Heliosa` reads `Zainstaluj nową wersję Heliosa: X.Y.Z` while there is an offer; new entry `Sprawdzanie aktualizacji: włączone/wyłączone`.
- Security review: no new host, permission or install path. A non-200 answer (also a GitHub rate limit) reads as "nothing new" and keeps an earlier find; only an `IOException` or another exception counts as a failure.
- Verified: `testDebugUnitTest assembleDebug lintDebug`, also with `-PheliosVersionName=0.21.999 -PheliosVersionCode=100999 -PheliosReleaseRepository=volkotyk/helios`. Not checked on a clock: the bar button, the system install confirmation, the behavior after reboot.
- roles: Android Developer, Frontend Developer, Security Analyst, Localization Translator, QA Engineer, Critic
- fork-only: yes; upstream files touched: `Updater.java`, `HeliosService.java`, `MainActivity.java`, `DashboardView.java`, `NavigationMenu.java`, `en.json`, `de.json`
- pages: `.agents/memory/CURRENT.md`, `.agents/rules/fork-upstream-sync.md`, `.agents/references/System_Map.md`

## [2026-11-27] fix | first main CI run failed in ReleaseSourceTest
- Root cause: `ReleaseSourceTest` compared `ReleaseInfo.HELIOS.apiUrl()` with the literal `SychPL/helios`; the main build passes `-PheliosReleaseRepository=volkotyk/helios`. The PR run did not pass the properties, so it stayed green. No release was published.
- Fix: the test expects `BuildConfig.RELEASE_REPOSITORY`. Pull request runs now use the same Gradle properties as main; only signing and publishing differ.
- Verified locally: the full CI command with the release properties, and the tests without them.
- roles: Debugger, DevOps / Build Engineer, QA Engineer
- fork-only: yes; upstream files touched: `ReleaseSourceTest.java`

## [2026-11-27] release | fork signing key and CI secrets
- Generated an RSA 4096 PKCS12 key (alias `helios`, 10000 days, `CN=Helios, O=volkotyk/helios`). Certificate SHA-256 `d51bedb4f1df539b9148a342db8d703694bf956f43f3af460dc5cd377c46aa19`.
- Set `HELIOS_KEYSTORE_BASE64`, `HELIOS_KEYSTORE_PASSWORD`, `HELIOS_KEY_ALIAS`, `HELIOS_KEY_PASSWORD` on `volkotyk/helios`. Checked the base64 round trip and an `apksigner sign` + `verify` of the debug APK with the same flags as the workflow.
- The keystore and passwords stay outside the repository with the owner.
- roles: DevOps / Build Engineer, Security Analyst
- fork-only: yes; upstream files touched: none
- pages: `.agents/memory/CURRENT.md`, `.agents/skills/project-release-checklist/SKILL.md`

## [2026-11-27] release | CI workflow builds, signs and publishes the APK from main
- `.github/workflows/android.yml`: tests, lint and `assembleDebug` on pull requests and pushes; on `main` it re-signs the debug APK with the `HELIOS_KEYSTORE_*` secrets and creates release `vX.Y.Z` with `helios-X.Y.Z.apk`.
- Version per build: `X.Y` from `versionName`, patch = `git rev-list --count HEAD`, `versionCode` = 100000 + patch. A second run on the same commit skips the existing release.
- Fork block at the end of `app/build.gradle`: `-PheliosVersionName`, `-PheliosVersionCode`, `-PheliosReleaseRepository` (validated `owner/name`, written to `BuildConfig.RELEASE_REPOSITORY`). `ReleaseInfo.HELIOS` reads it, so fork releases reach fork clocks. Verified with `aapt2 dump badging` and the generated `BuildConfig`.
- Found: on this Windows host Gradle needs `-Djdk.net.unixdomain.tmpdir` (Setup_And_Commands.md).
- roles: DevOps / Build Engineer, Security Analyst, Critic
- fork-only: yes; upstream files touched: `app/build.gradle`, `ReleaseInfo.java`
- pages: `.agents/references/Setup_And_Commands.md`, `.agents/skills/project-release-checklist/SKILL.md`, `.agents/references/System_Map.md`

## [2026-11-27] feature | hideable top bar
- New pure class `TopBar` (+ `TopBarTest`). Menu entry `Górny pasek: widoczny/ukryty`, pref `top_bar_hidden`, default off (upstream behavior).
- Collapsed: the grid starts at the top edge; a still hold of 1 s anywhere opens the menu (the tile under the finger gets `ACTION_CANCEL`); an issue, or a status message for 8 s, shows the bar over the grid.
- Not changed: climate panel and fullscreen music geometry (they keep the strip under the bar height).
- roles: Android Developer, Frontend Developer, QA Engineer, Critic
- fork-only: yes; upstream files touched: `DashboardView.java`, `MainActivity.java`, `NavigationMenu.java`, `en.json`, `de.json`

## [2026-11-27] feature | Ukrainian interface
- New `app/src/main/assets/i18n/uk.json` (same key set as `en.json` and `de.json`). `Translations.CATALOGUES` replaces the hard-coded `en`/`de` pairs; `I18n.init` loads each catalogue separately, so one broken file does not drop the others.
- Menu cycle: auto, pl, en, de, uk. Locale `uk_UA` for dates and numbers.
- New test `everyCatalogueTranslatesTheSameKeys` checks key parity, empty values and edge spaces.
- roles: Localization Translator, Android Developer, QA Engineer
- fork-only: yes; upstream files touched: `I18n.java`, `Translations.java`, `TranslationsTest.java`, `NavigationMenu.java`

## [2026-11-27] fix | Assist speech no longer stops after 30 s (from english-ui)
- Ported `markgraham924/helios` `fda65d1`: `SpeechPlaybackWatchdog` with separate preparation (30 s), stall (45 s) and duration (+60 s, or 10 min when unknown) limits. Kept the upstream `I18n.t("Odpowiadam…")` state. Attribution in `NOTICE`.
- Reviewed and not ported: `1e20795` (wide clock tile, changes the upstream layout without a defect), `1fa0316` and `lenovo-spotify-toggle.sh` (a Magisk service for one rooted clock). Upstream 0.21 already has `995ec6b`, `c61dcaf`, `20a1b92`.
- roles: Android Developer, Code Reviewer
- fork-only: yes; upstream files touched: `AssistClient.java`, `NOTICE`

## [2026-11-27] init | agent KB adopted from CrabbyGo3 + Paramodo
- Added `AGENTS.md`, `CLAUDE.md` (`@AGENTS.md`), `.agents/` (index, memory, 7 rules, 14 roles, 5 references, 9 skills), `.claude/skills/` stubs, `tools/check_agent_kb.ps1` and `tools/sync_claude_skill_stubs.ps1`.
- Android structure from CrabbyGo3, retargeted from Kotlin, AndroidX and Hilt to Java 8 with platform APIs only. Style and stance, gates, Critic role and third-party skills from Paramodo.
- New rule `fork-upstream-sync.md`: small isolated diffs against `SychPL/helios`, remotes, merge procedure, known conflict points.
- Dropped Figma, AWS, CUDA, SketchUp, Ruby, Modus, Linear, Lemon Squeezy, SonarQube, Graphify, Kiro, OpenAI and Claude API, and ASO material. Removed the sample dependency manifests from `dependency-auditor`.
- Found: `ReleaseInfo.HELIOS` points the updater at `SychPL/helios`; no test checks i18n key parity; the `AlertsDrawer` plural rule is simplified (recorded in the localization role).
- roles: Project Manager, Architect, Technical Writer, Critic
- fork-only: yes; upstream files touched: none
- pages: all files listed above
