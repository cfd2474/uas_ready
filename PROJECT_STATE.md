# Project State: UAS Ready

## System Overview
- **App Name**: UASReady
- **Package**: `com.taksolutions.uasready`
- **Target Platform**: Android 8.0+ (API 26+)
- **Architecture**: Jetpack Compose + Clean Architecture + MVI/MVVM StateFlow + Deterministic Aviation Safety Engine
- **Target Device Profile**: DJI RC Pro Enterprise (5.5" IPS 1920x1080, fixed landscape canvas 640 × 360 dp)
- **Current Version**: `v1.5.1` (Build 60)
- **Key Store (upload key)**: `D:\Code\ANDROID\APK Keys\UASReady-upload-2026-11-05.jks` (alias `upload`). `AppSign.jks` / `key0` retired 2026-11-05.
- **Remote Repo**: `https://github.com/cfd2474/uas_ready.git` (public; renamed from `UAS_Ready`, which still redirects) (Branch: `main` only; `dev` deleted 2026-11-12)

---

## What Is In Progress

### Chunk 1 — Secrets & Repo Hygiene (owner approved 2026-11-04)
1. Move release signing credentials out of `app/build.gradle.kts` into gitignored `local.properties` (env-var fallback); debug builds must not need them.
2. Stop tracking release binaries: untrack `releases/**/*.apk` and `bundle/**/*.aab`, update `.gitignore`; release script keeps copying artifacts locally.
3. Back up the full repository (mirror clone outside the working tree) before any rewrite.
4. Rewrite history with `git filter-repo`: strip all `*.apk`/`*.aab` blobs and redact the leaked keystore password from every commit.
5. Verify: debug build + unit tests, repo size, no password string reachable from any ref.
6. Update this file (decisions, operational notes).
7. STOP — owner approval required before force-pushing `dev`, `main`, and tags to GitHub. Owner must rotate the keystore password (it remains retrievable from GitHub PR refs regardless of the rewrite).

**Status: steps 1–6 done locally (2026-11-04). Owner approved step 7 (force-push + delete orphan tags), but the agent's force-push was blocked by the Claude Code permission classifier → owner must run the push commands. Nothing pushed yet.**
- Local history rewritten (all SHAs changed). Repo ~1.53 GB → 180 MB. 0 APK/AAB blobs, 0 commits/trees containing the secret.
- Remaining 167 MB = abandoned `nasr_airspace.db.gz`, reachable ONLY via orphan tags `v1.5.6–v1.5.8`. Dropping those tags → 13 MB. Not done (not approved).
- Pre-rewrite backup: `D:\Projects\cursor\UAS_Ready_backup_2026-11-04.git` (mirror, all 25 refs). Keep until GitHub push is confirmed good.
- Tests: 33/34 pass; the 1 failure is the pre-existing date-dependent test (Chunk 2).

### Chunk 8 — Release v1.4.0 (owner requested 2026-11-05) — DONE (SIGNED WITH NEW UPLOAD KEY; PLAY RESET APPROVED 2026-11-08)
1. Check the keystore opens with the password in `local.properties` (keytool, password via env var, never printed). **Result: wrong password** (`AppSign.jks` modified 2026-10-26) — same blocker as v1.3.50.
2. Release notes `docs/RELEASE_NOTES.md` (user-facing, `## v1.4.0 — date`) + Play "What's new" text (≤ 500 chars) + test that the newest section equals `version.properties`.
3. Check in-app source disclosures and `PRIVACY_POLICY.md` / `STORE_LISTING.md` against the new data sources (tfr.faa.gov, FAA national-security and Boundary_Airspace layers).
4. When the password works: `.\scripts\bump_and_release.ps1 -BumpType minor` (no `-GitPush`: it pushes to `main`) → v1.4.0 (Build 58).
5. Verify: `apksigner verify` on APK, versionCode 58 / versionName 1.4.0 in the AAB, release APK smoke test on the emulator.
6. Commit + annotated tag `v1.4.0` on `dev`. Push is blocked until the owner force-pushes the rewritten history (a normal push is non-fast-forward).
7. Update this file; STOP.

**Status (2026-11-05):** steps 1–3 done. Step 1 failed (wrong keystore password), so nothing is bumped or built.
- Step 2: `docs/RELEASE_NOTES.md` (v1.4.0 section + 424-char Play "What's new") and `ReleaseNotesTest` are written but **deliberately uncommitted**: the test fails until `version.properties` says 1.4.0, so they go into the release commit together with the bump.
- Step 3 (committed): Settings → Government Sources lists FAA TFR (tfr.faa.gov) and FAA UAS Data Delivery System (udds-faa.opendata.arcgis.com); `STORE_LISTING.md` lists both and the new capabilities (full description trimmed to 3,922 / 4,000 chars); `PRIVACY_POLICY.md` "Last Updated" Nov 5 2026, purposes include TFR and national-security checks, and states the TFR list is fetched without location. The owner must paste the store text and republish the privacy policy where it is hosted.

- **Outcome (2026-11-05):** the owner confirmed the password in `local.properties` is the one they have; a real `packageRelease` still fails ("keystore password was incorrect"), and `APK Keys\backup-20261026\AppSign.jks` is byte-identical with the same result. Owner chose to go through Play upload-key handling and asked for a bundle only. Steps 4–5 replaced by: version bumped by hand to 1.4.0 / Build 58; `:app:packageReleaseBundle` (the unsigned intermediary bundle, does not trip the fail-fast signing check); repacked deflated (AGP's final sign step normally does this) → `bundle/UASReady-v1.4.0.aab` (15.0 MB, 231 entries, manifest 1.4.0, **no signature**); v1.3.49 bundle moved to `bundle/archive/`. No APK built, no emulator smoke test of a release build. Tests: 119 run, 0 fail, 8 skipped. Commit + tag `v1.4.0` on `dev`, not pushed.
- **Upload-key reset (owner, 2026-11-05):** new upload keystore `D:\Code\ANDROID\APK Keys\UASReady-upload-2026-11-05.jks` (PKCS12, alias `upload`, RSA 4096, valid to 2054; random 24-char password, store = key, only in `local.properties`, never printed). Certificate for the Play reset request: `APK Keys\UASReady-upload-certificate-2026-11-05.pem`, SHA-256 `27:D5:A4:A1:C4:0B:D0:5C:0F:91:CC:99:09:4D:86:40:34:1B:42:96:64:A1:D1:4D:7D:61:AD:94:70:D5:16:65`. Old `local.properties` saved as `APK Keys\local.properties.before-upload-reset-2026-11-05`; `AppSign.jks` untouched. ✅ Reset approved in Play Console (owner, 2026-11-08); the console shows the same upload-key SHA-256. The signed v1.4.0 bundle (hash unchanged, cert re-checked) is ready to upload.
- **versionCode bug found and fixed:** every shipped build was versionCode 1. `version.properties` was written with a UTF-8 BOM (since 2026-09-04, by `bump_and_release.ps1`), so `Properties` saw a key "ï»¿VERSION_CODE" and Gradle fell back to its default `"1"` (archived APKs before the BOM are also versionCode 1). Fixed: file without BOM, script writes UTF-8 without BOM, Gradle throws instead of defaulting, `VersionPropertiesTest` guards it. Tag `v1.4.0` moved (local, never pushed) to the fix commit.
- **Final artifacts (signed with the new upload key, verified):** `bundle/UASReady-v1.4.0.aab` (SHA-256 2780ce35…21eb91) and `releases/current/UASReady-v1.4.0.apk` — versionCode 58 / 1.4.0 (aapt2), apksigner + keytool cert match the new key. Release APK installed on the emulator: launches to first-time setup, location and CTAF resolved, no crash. Tests: 121 run, 0 fail, 8 skipped.

### Chunk 9 — Public APK mirror for sideloading (owner requested 2026-11-12) — CANCELLED
Owner: "If there are no secrets, disregard the request to make a mirror repo." Steps 1 and a repo-wide scan were done; no mirror was created.
- **Release APK v1.4.0:** clean. No keystore password (old or new), no Google/GitHub/AWS/Slack/OpenAI-style keys, no private keys, no key or properties files (227 entries).
- **Local branches and tags (all 23 refs that would be pushed):** clean. The old AppSign password is in no commit reachable from them; no `*.jks`/`*.pem`/`*.p12`/`local.properties` was ever committed in any reachable history; current tracked files are clean.
- **Only `refs/remotes/origin/*` (GitHub's pre-rewrite history) still contains the old AppSign password**, in `c835d90` (2026-08-20) and `bcab1d2` (2026-08-22). That is what is public on GitHub until the owner force-pushes. Impact is low: the password is useless without `AppSign.jks` (never committed), and the key is retired since the Play upload-key reset.
- ⚠️ During the scan, the agent printed a 7-character prefix of the retired AppSign password in its transcript. Scans now print counts and commit IDs only.
- Hosting: the APK can be offered from GitHub Releases on `cfd2474/UAS_Ready` while that repo stays public. A private repo's release assets need a GitHub login, so the owner's plan to make it private and this are mutually exclusive.

### GitHub release v1.4.0 for sideloading (owner requested 2026-11-12) — DONE
- Pushed ONLY the annotated tag `v1.4.0` (→ `1cc78d1`); no branch or existing tag was touched. GitHub's `dev`/`main` still carry the pre-rewrite history until the owner force-pushes, so the tag is not on a GitHub branch yet.
- Public release https://github.com/cfd2474/uas_ready/releases/tag/v1.4.0 (latest, not draft or pre-release). Assets: `UASReady-v1.4.0.apk` (SHA-256 167e8813…f408ab8, versionCode 58, upload-key cert 27:D5:…:16:65) and `SHA256SUMS.txt`. The notes cover install on devices without Play, the signature caveat (Play copies and pre-1.4.0 APKs need an uninstall first), verification and the v1.4.0 release notes.
- Verified: anonymous download via `/releases/download/v1.4.0/…` and `/releases/latest/download/…` is byte-identical.

### Branch prune (owner requested 2026-11-12) — DONE
- Only branch: `main`. Local `main` fast-forwarded from v1.3.32 (`13dab53`) to `dev` (`8182436`; 40 commits, nothing lost, no merge commit); local `dev` deleted; GitHub `dev` (`864a8bc`, pre-rewrite) deleted. Its 3 commits not in GitHub's `main` (Sep 5–6: v1.3.48, Play-policy disclaimer, store-text trim) are in the rewritten `main` and in the backup mirror.
- GitHub `main` is still `1ce25bb` (pre-rewrite) until the owner force-pushes `main`.
- Release channels: with no `dev`, releases go straight to `main`.

### Chunk 10 — UAS Facility Map (LAANC grid) layer (owner requested 2026-11-28) — DONE, awaiting review
Owner 2026-11-28: layer on by default, but only rendered when zoomed in far enough to read the details.
Research done (see `docs/PLATFORM_REFERENCE.md` → "FAA UAS Facility Maps"): current layer `FAA_UAS_FacilityMap_Data` (381k cells, effective 11/26/2026); the V5 layer Gemini used is frozen at 2022. Cells are uniform 30-arc-second squares, so they can be rebuilt from their centres (no geometry download). A 30 NM area is about 2,000–3,350 cells.
1. Data: `UasFacilityMapRepository` (interface + live) via `ArcGisQueryClient`: envelope around the launch point, `returnGeometry=false`, only the needed fields, paginated (2,000 per page), quota and truncation handling; cached with its effective date so the layer works offline in the field.
2. Domain: `UasfmCell` / `UasfmGrid` (O(1) lookup of the cell at a point from the 1/120° index); launch-point cell into `AirspaceInfo` (ceiling, facility, LAANC availability and capabilities, effective date, sourced flag).
3. Rules (owner 2026-11-28): launch point in a grid cell with ceiling > 0 → CAUTION "get LAANC authorization up to X ft from <airport>" (when the facility has no LAANC for that cell: same CAUTION, "authorization required up to X ft; LAANC not available here, use FAADroneZone"); ceiling 0 → NO-GO; grid could not be loaded → CAUTION "unverified"; outside any grid cell → no UASFM rule. The planned altitude does not change the status.
4. Map: custom osmdroid overlay that draws only the visible cells straight onto the canvas (no Polygon object per cell), coloured by ceiling, LAANC-unavailable cells marked, each cell labelled with its ceiling. **Layer on by default, drawn only when readable:** each frame the overlay measures one cell on screen and draws the grid only if it is at least ~28 dp wide (room for a legible "400"; about osmdroid zoom 12.5 on the RC Pro, ~300 visible cells). Zoomed out, a hint says "Zoom in to see the LAANC grid". Legend toggle and colour key; tapping a cell shows ceiling, facility, LAANC options and effective date in the inspection card.
5. Tests: grid index maths (centres, edges), parser and pagination (MockWebServer), quota and truncation failures, rules matrix (authority × ceiling × LAANC × planned altitude), cache; opt-in live test (KSAN 0 ft / LAANC 0, a 400 ft cell).
6. Emulator check: render, frame times with `map_bench.py` around LAX (about 3,300 cells), inspection, home card; update the platform reference.
7. Update this file; STOP.

**Results (2026-11-28):**
- New: `UasFacilityMapRepository` (live + 24 h / 56-day cache, paged via new `ArcGisQueryClient.fetchAllFeatures`), `UasfmGrid` / `UasfmGridMath`, `UasFacilityMapRules` (replaces the old unbacked AIR-UASFM block), `UasfmGridOverlay` + `UasfmGridStyle`, `UasfmText`; `AirspaceInfo.uasFacilityMapMaxAltitudeFt` replaced by `uasFacilityMapSourced` / `uasFacilityMapCell` / `uasFacilityMapEffectiveDate`. Home card shows "LAANC up to X ft (KSAN)", "0 ft LAANC grid (KLAX)", "Authorization up to X ft (FAADroneZone)" or "LAANC grid unverified".
- Map: layer on by default; drawn only when a cell is ≥ 28 dp on screen. On the emulator that is one zoom step in from the map's default (the map draws tiles at physical pixel size, so the threshold is later than the 12.5 estimate). Hint "Zoom in to see the LAANC grid" otherwise. Legend toggle, colour key, effective date; tap shows the cell in the inspection card.
- Grid draw cost (probe, emulator, ~190 visible cells): 0.74 ms/frame UI-thread recording with cached label bitmaps vs 1.19 ms with shadowed text → bitmaps kept, probe removed. Whole-frame gfxinfo (grid on 35–57 % janky, off 17–53 %) is dominated by emulator noise. RC Pro measurement still open (same as chunk 7).
- Fixed on the way: legend card ran under the location bar (now bottom margin 54 dp, scrolls); 0 ft LAANC cells no longer advertise automatic approval; `ReleaseNotesTest` failed after the branch switch because `core.autocrlf=true` checked the notes out with CRLF — the test now normalises line endings.
- Tests: 141 run, 0 fail, 9 skipped (live). New `UasFacilityMapTest` (19) and opt-in `LiveUasFacilityMapIntegrationTest` (passed against the live layer).
- Open: the status badge prints the enum name ("NO_GO") on the Home card (pre-existing); the open legend overlaps the zoom hint.

### Release v1.5.0 (owner "ready", 2026-11-28) — DONE locally, not pushed
- `version.properties` 1.5.0 / 59 (written by `bump_and_release.ps1 -BumpType minor`, no BOM); `docs/RELEASE_NOTES.md` v1.5.0 (Play "What's new" 349 chars); annotated tag `v1.5.0`.
- `PRIVACY_POLICY.md` (Last Updated Nov 28 2026): LAANC grid added to location purposes, and a new "Offline Airspace Cache" item — the policy said location stays in memory only, but since chunk 4 the airspace cache (28 days) and now the LAANC grid cache (56 days) store each area's centre coordinates on the device. Owner must republish the policy.
- `STORE_LISTING.md`: LAANC grid capability line; full description 3,956 / 4,000 chars. Owner must paste it into Play Console.
- Artifacts: `bundle/UASReady-v1.5.0.aab` (SHA-256 2295192b…406d9eb) and `releases/current/UASReady-v1.5.0.apk` (0d7d8097…41e46b4): versionCode 59 / 1.5.0, signed with the upload key (cert 27:D5:…:16:65). Release APK on the emulator: setup, live grid (4,050 cells), 0 ft KLAX NO-GO, no crash. Tests 141 / 0 fail / 9 skipped.
- GitHub: only the tag `v1.5.0` pushed (owner chose a public release, 2026-11-28); release https://github.com/cfd2474/uas_ready/releases/tag/v1.5.0 with `UASReady-v1.5.0.apk` + `SHA256SUMS.txt`, anonymous download verified byte-identical. `main` still needs the owner's force-push.
- Sideload requested to both devices on the "ADB access confirmation" Remote Control machine (XCover6 Pro, Tab S10 FE; Android 16; ATLAS MDM device owner). ✅ Installed 2026-11-28 by that session: hash and signer cert verified, `adb install` Success on both (ATLAS did not block), versionName 1.5.0 / versionCode 59, MainActivity in the foreground, 0 FATAL EXCEPTION lines; no MDM or device settings changed.

### Chunk 11 — Resilience to FAA ArcGIS quota saturation (owner approved 2026-11-28) — DONE, awaiting review
Trigger: org-wide 429 saturation 2026-11-28 ≥ 5 min; fresh installs (owner's two MDM test devices) showed Airspace DATA_UNAVAILABLE. Owner did not choose a national-security cache → kept live-only (unverified during an outage), current design.
1. Research: FAA Open Data hub whole-dataset downloads (Class_Airspace, Special_Use_Airspace, maybe UASFM) — are they outside the query quota (test during saturation), size, format, update cadence.
2. Cache-first class/SUA airspace: snapshot < 24 h near the point served without a network call (like the LAANC grid).
3. Quota-aware retry: on 429, one background re-fetch after the server's 60 s hint; stagger requests; "FAA service busy, retrying" wording instead of plain unavailable.
4. If step 1 is viable: download national class + SUA once per cycle and evaluate on device; queries become the fallback.
5. Tests incl. simulated 429.
6. Emulator check with simulated 429.
7. Update this file; STOP.

**Results (2026-11-28):**
- Step 1: hub GeoJSON downloads are current (same edit date and counts as the live layers) but full resolution only: class 192 MB gzip (app-relevant subset ~101 MB), SUA 10.7 MB → step 4 dropped (too large per cycle on a controller). Recorded in the platform reference.
- Step 2: `CachingAirspaceRepository` serves a snapshot < 24 h old within 5 NM without a network call, as current data (`isCached=false`); the 28-day marked fallback is unchanged. Emulator: second refresh logged "Using airspace fetched 0 min ago (fresh, no network)", same result.
- Step 3: `FaaQuotaRetryPolicy` (60 s, 3 attempts; detects `AirspaceQuotaExceededException` directly, as cause or suppressed). `MainViewModel` re-runs the refresh after a quota hit on airspace / national security / LAANC grid; a user refresh resets the counter. Home card: "FAA service busy" / "Retrying automatically" or "Tap refresh to try again". Staggering dropped: our load is a few dozen units against the org-wide 6,000/min, so it would not change the outcome.
- Tests: 147 run, 0 fail, 9 skipped; new `FaaQuotaResilienceTest` (6).
- Not verified end to end: the 60 s retry in the view model (a real 429 cannot be injected on the device without a debug server override). Fresh installs during a saturation still show no airspace until a retry succeeds. Not released (VERSION 1.5.0).

### Chunk 16 — Enable R8 (Play Console: "DEX code optimization below threshold, Obfuscation 0%"; Play deadline Feb 2027) — owner approved 2026-12-01 ("proceed"); DONE, v1.5.5 (Build 64)
Cause: `app/build.gradle.kts` release has `isMinifyEnabled = false`, and `app/proguard-rules.pro` does not exist. Still true in v1.5.4 (Build 63).
1. Turn on `isMinifyEnabled = true` and `isShrinkResources = true` for release. Create `proguard-rules.pro` with keep rules for kotlinx.serialization `@Serializable` models and osmdroid. OkHttp and AndroidX ship their own rules.
2. Build the release APK and AAB. Fix R8 missing-class and warning errors with targeted rules, not blanket `-dontwarn`/`-keep **`.
3. Crash deobfuscation: AGP embeds the R8 mapping in the AAB (BUNDLE-METADATA), so Play uses it without a separate upload. Verify it is in the built AAB. The release script also keeps a copy of `mapping.txt` beside the AAB in `bundle/` for the sideloaded GitHub APK. Mapping files stay out of git.
4. Smoke-test the minified release build on the emulator. Cover every screen: GPS off, then a fix; weather (live, then cached); airspace, TFR, terrain and space weather; map; aircraft and pilot profiles saved and reloaded (serialization). Watch logcat for ClassNotFound, SerializationException and FATAL.
4a. (Added 2026-12-01 during step 4.) Fix the custom-aircraft reload bug this test exposed. `PersistentAircraftRepository` called `loadCustomAircraft()` inside `allAircraft`'s own initializer, so it hit an NPE (swallowed by the catch), and custom aircraft were dropped on every restart. This was confirmed on the unminified v1.5.4 as well, so it is not caused by R8. It has to be fixed before the R8 serialization round-trip can be tested. Inject `SharedPreferences` so a unit test can cover the round-trip.
5. Unit tests still pass. Compare APK size before and after.
6. Release v1.5.5 (patch): version, notes, tag. The Play upload and tablet installs are owner-driven.
7. STOP: report the results and the size change.
Results (2026-12-01):
- R8 is on (minify and shrinkResources). `proguard-rules.pro` keeps source/line info, serializers of our `@Serializable` models, and all of osmdroid. R8 builds with no warnings.
- Obfuscation: 3,590 of 4,034 classes renamed (89%). App classes: 310 renamed, 49 kept.
- Size: APK 16.2 MB → 6.3 MB, AAB 15.9 MB → 8.8 MB.
- The AAB embeds the mapping at `BUNDLE-METADATA/com.android.tools.build.obfuscation/proguard.map`. The release script copies `bundle/UASReady-vX-mapping.txt` and archives old ones.
- Emulator (in-place upgrade from the unminified v1.5.4):
  - Kept: selected aircraft, pilot status, and the airspace, TFR detail, Facility Map and national-security caches.
  - Worked with no ClassNotFound or Serialization errors: live weather; detailed report; map (street and hybrid tiles, LAANC grid); checklists; offline refresh (cached weather, CAUTION, DATA UNAVAILABLE); GPS off (No GPS fix banner).
- Step 4a fixed. A custom aircraft saved by the minified build reloaded and stayed selected after a restart. New `CustomAircraftPersistenceTest` (2).
- Tests: 173 run, 0 fail, 9 skipped.
- Not yet verified: v1.5.5 on the tablets or the XCover6, and Play Console's re-scored obfuscation (shown after the upload is processed).
- Noticed, not fixed (pre-existing, cosmetic): a long custom aircraft name squeezes the header pilot-status chip into a narrow column.

### Chunk 15 — No assessment without a GPS fix → v1.5.4; scrub published tags (owner 2026-11-29: "go ahead with chunk 15, rewrite the info on the tags") — DONE, released v1.5.4 (Build 63)
1. `LocationInfo.defaultLocation()` (a fixed city, assessed whenever GPS failed) is replaced by `LocationInfo.unknown()` and `hasFix`. ScenarioSimulator gets an explicit `DEMO_LOCATION` (KONT) for demos and tests.
2. `fetchLiveData`: with no fix, nothing is assessed; state is cleared and `locationUnavailable = true`. Home shows a "NO GPS FIX • NOT ASSESSED" banner. The map shows the US and no marker until a fix.
3. Tests, full suite, emulator: GPS off, then a fix.
4. Release v1.5.4: version, notes, tag kept local until the history rewrite.
5. History rewrite (`git filter-repo --replace-text`), after a backup mirror:
   - device serials become model names;
   - the test city and agency names become neutral names in docs and tests;
   - FAA airport data (KAJO) is untouched;
   - all tags are re-pointed.
6. Owner force-pushes `main` and all tags (Claude is blocked). Claude then verifies, publishes the v1.5.4 GitHub release, and checks that the existing releases follow their tags.
Progress:
- Steps 1–4 done.
  - `LocationInfo.unknown()` and `hasFix`; `ScenarioSimulator.DEMO_LOCATION`.
  - The `fetchLiveData` gate; `NoGpsFixBanner` and `NoGpsFixText`.
  - "CTAF: no location yet"; the weather card says "Waiting for GPS fix".
  - The map shows the US and no marker until a fix.
- `NoGpsFixTest`: 2 tests. Suite: 171 passed.
- Emulator, location off on a cold start: log "No GPS fix: not assessing", the banner shows, and no airspace or weather is fetched. Location on: assessed normally.
- v1.5.4 (Build 63) built; tag local only.
- Seen on the emulator: Open-Meteo read timeouts on 2 of 4 refreshes. The 30-min cache served correctly. Host requests take about 0.12 s, so this is emulator networking.
- Open: a GPS fix taken earlier in the session is reused without an age limit (LocationInfo has no timestamp).
- Step 5 done (2026-11-29). Backups first: `D:/Projects/cursor/UAS_Ready_backup_2026-11-29.git` (mirror, 26 refs), and `UAS_Ready_backup_2026-11-29_files` (CLAUDE.md, local.properties, version.properties, releases/, bundle/).
  - `git filter-repo --replace-text` with 25 literal rules (scratchpad `scrub-replacements.txt`).
  - Afterwards, all history contains only the KAJO airport name ("Corona Municipal" / "Corona Muni"), which is kept on purpose. No serials; no city or agency text.
  - App code is identical to before. All 23 tags re-pointed (22 old plus v1.5.4); none contains the old password. 171 tests pass.
  - filter-repo removed `origin`; it has been re-added.
- Step 6 done.
  - The owner force-pushed `main` and all tags. GitHub `main` and all 23 tags equal local, verified with ls-remote.
  - Old releases v1.4.0–v1.5.3 still carry their APK and SHA256SUMS assets; the v1.5.3 download is byte-identical.
  - Devices 2026-11-29: v1.5.4 installed in place on the Tab S10 FE and Tab S10+. With a GPS fix they assess normally (Class G, groundFt 1230/1233, live weather). No "No GPS fix", weather-error or FATAL lines. XCover6 not attached.
  - v1.5.4 GitHub release published. APK SHA-256 57ed9822e71001ef0b622a682d522242f03ae086e2dd2723fe9555b7ba3a360e, anonymous download verified, same signing cert.
  - Remaining copies of the old history exist only in PR #1–#7 refs on GitHub; purging them needs GitHub Support. Pre-rewrite copies also sit in the local backup mirrors (2026-11-04, 2026-11-29). Keep or delete them as the owner decides.

### GitHub history replaced (owner ran the force-push, 2026-11-29)
- GitHub `main` = local rewritten `main` (`b9a6764`). It no longer contains the password literal. Only branch: `main`.
- Orphan tags `v1.5.6`–`v1.5.8` deleted on GitHub and locally.
- **Still open:** GitHub tags `v1.3.33`–`v1.3.49` point to pre-rewrite commits that contain the old password (matched by hash, never printed). The local tags are the rewritten ones. The owner must run `git push --force origin v1.3.33 … v1.3.49`; Claude is blocked from force-pushing.
- After that, pull requests #1–#7 still reference the old commits. Purging them needs a GitHub Support request.
- `git fetch` warns "would clobber existing tag" for `v1.3.x` until those tags are replaced. That warning is harmless.

### Repo scrub (owner 2026-11-29: "remove the city and agency references as well") — DONE (not a release)
- Removed device serial numbers (now model names), the test city and the agency name from tracked docs and tests. Test coordinates are unchanged, so results are the same.
- Kept: "Corona Municipal Airport" (KAJO) in `airports_ctaf.json` and `airport_warning_zones.db`. That is public FAA airport data the app needs.
- Still published: the v1.4.0–v1.5.3 tags on GitHub contain the old `PROJECT_STATE.md` and `guidance.md`, with serials, city and agency. Removing those means rewriting the tagged commits and re-pointing the tags and releases. That is the owner's decision, and force-pushes and tag deletion are blocked for Claude.
- Held for the next release: the app's default location is labelled "Anytown, CA" (`LocationInfo.defaultLocation()`).
- **Safety finding:** with no GPS fix, `fetchLiveData` still assesses that default point and shows it as the location. Proposed chunk 15: no assessment without a GPS fix or a location the user chose, and a neutral label.

### Chunk 14 — Honest labels, offline wording, real cloud data → v1.5.3 (owner "Make fixes" 2026-11-29) — DONE, released v1.5.3 (Build 62)
1. Status labels: `AssessmentStatus.label` ("NO-GO", "DATA UNAVAILABLE"). Use it on every badge that shows `status.name`.
2. Offline rule DAT-NET-001: replace "Offline cached evaluations are strictly disabled" with what the app does. Cached data is shown and marked, and never makes a flight GO.
3. Cloud cover: request Open-Meteo `cloud_cover` and `cloud_cover_low` (current and hourly), stop estimating from the weather code, and add `lowCloudCoverPercent`.
4. Ceiling: Open-Meteo has no cloud base, so stop inventing 1200/1500 ft.
   - No reported ceiling and low cloud (below 3 km) ≥ 50 % (broken or more), or fog: CAUTION "ceiling height not reported".
   - Low cloud < 50 %: GO.
   - Low cloud unknown: CAUTION.
   - Same rule for the forecast blocks, and the UI no longer says "Unlimited" without data.
5. Tests, full suite, emulator check. docs/PLATFORM_REFERENCE.md: Open-Meteo forecast cloud fields.
6. Release v1.5.3 (version, tag, notes, GitHub release). Device install only if the owner asks.
Result:
- `AssessmentStatus.label` and `PrecipitationType.label` are used on every badge.
- DAT-NET-001 wording now matches the caches.
- `CloudCeiling` (domain) is shared by WX-CEIL-004/005/006 and the forecast blocks.
- `LiveWeatherRepository` requests `cloud_cover`/`cloud_cover_low` and never sets a ceiling height.
- The model gains `lowCloudCoverPercent`, and cover is nullable.
- `HonestLabelsAndCloudsTest`: 7 tests. Chunk 13 fixtures now carry low cloud, because unknown cloud is CAUTION by design. Suite: 169 passed.
- Emulator: live weather, blocks show "No low ceiling • 0% Cover", WX-CEIL-004 GO "No low ceiling (low cloud 0%)". The first weather attempt timed out and the retry recovered, as chunk 13 intended.
- Devices 2026-11-29: v1.5.3 installed in place on the Tab S10 FE and Tab S10+. Live weather; CLOUDS show "No low ceiling" / "0% Cover", never "Unlimited"; WX-CEIL-004 GO; no underscores; no errors. XCover6 not attached.
- Decision: a ceiling with unknown height is CAUTION at ≥ 50 % low cloud (broken = 5/8), and also when cloud is unknown. Cloudy days will show more CAUTION. That is deliberate: the app can no longer confirm 500 ft clearance from data.

### Chunk 13 — Weather honesty & resilience → v1.5.2 (owner "go" 2026-11-29) — DONE, released v1.5.2 (Build 61)
Found while diagnosing the Tab S10 FE (an MDM policy blocked Open-Meteo): with no weather data the Detailed Report's 120-min forecast showed invented values (72°F, 8/14 mph, Clear) graded GO, and the weather failure was never logged.
1. Forecast blocks: move `calculateForecastBlocks` out of the screen into a pure, tested presentation class; a block with no live/cached source has no values and is DATA_UNAVAILABLE, never GO; an hourly interval is used only within 90 min of the block.
2. Failure reason: log weather failures (exception class + message); short reason on the Home weather card ("Weather service: timed out").
3. Retry & timeouts: retry a failed weather fetch once (2 s); bound the OkHttp call (callTimeout 15 s); elevation timeouts 4 s → 10 s.
4. Weather cache: last weather within 30 min and 5 km served when live fails, marked stale (DAT-WX-001 CAUTION with its age), labelled "Cached" on the card; not counted as live.
5. Unit tests for 1–4, full suite, emulator check (online + airplane mode).
6. Release v1.5.2 (VERSION/version.properties, tag, release notes, privacy policy cache line, GitHub release); install on the test tablets via the ADB session.
Result:
- `ui/presentation/ForecastBlocks` (pure): a block's `conditions` is null when there is no source, so its status is DATA_UNAVAILABLE.
- `FetchFailureText` gives the short reason.
- `RetryingWeatherRepository` retries once after 2 s.
- `CachingWeatherRepository` plus `FileWeatherSnapshotStore` (`weather_cache.json`, 30 min, 5 km).
- WX-CACHE-001 grades cached weather CAUTION. Added after the emulator showed the cached card badged GO.
- OkHttp callTimeout is 15 s; elevation timeout is 10 s.
- `WeatherResilienceTest`: 9 tests. The full suite passes: 163 tests, 9 live tests skipped.
- Emulator, on this build:
  - online: live blocks;
  - offline at the same spot: "64.8°F • Cached 0 min", CAUTION;
  - offline 17 km away: "Weather service: no connection", and every block shows "No forecast data", DATA UNAVAILABLE.

Devices (2026-11-29, via the ADB session):
- v1.5.2 installed in place on the Tab S10 FE and Tab S10+. Settings were kept.
- On both: live weather, live and varying forecast blocks, groundFt 1230/1233, and no Weather or FATAL log lines.
- XCover6 not attached; still on 1.5.1.
- Not a bug: the Home forecast card shows CAUTION after civil dusk because it combines the weather and daylight grades.

Open, not in scope:
- The Detailed Report bullet still says "Offline cached evaluations are strictly disabled". That has been inaccurate since chunks 11–13 added the caches.
- The repo still estimates cloud cover from the weather code (20 or 75 %, and 15 or 75 % hourly).
- Status badges elsewhere still show underscores (DATA_UNAVAILABLE, NO_GO).

### Chunk 12 — 24 h cache for national-security / DC SFRA (owner 2026-11-28) — DONE, awaiting review
Owner: "national-security should have 24hr cache". Design: fallback only (live first; these restrictions are added at short notice), cached result ≤ 24 h old, reused only within 0.1 NM of where it was fetched (the "inside" decision is a server-side point intersection), marked cached; a cached "clear" is CAUTION not GO; inside stays NO-GO.
1. Model: `SecurityAirspaceSnapshot` serializable, with its point and an `isCached` flag; `AirspaceInfo.securityAirspaceCachedAtEpochMs`.
2. `CachingSecurityAirspaceRepository` decorator + file store.
3. Rules / Home card wording for cached results.
4. Tests.
5. Emulator: network off → cached result used at the same point, unverified elsewhere.
6. Update this file; STOP.

**Results (2026-11-28):**
- `CachingSecurityAirspaceRepository` + `FileSecuritySnapshotStore` (`security_cache.json`): live first; on failure a snapshot ≤ 24 h old fetched within 0.1 NM is served with `isCached`. `AirspaceInfo.securityAirspaceCachedAtEpochMs`; freshness counts a cached check as not live.
- Rules: cached → `AIR-NSUAS-005` CAUTION "National-Security Check From Cache — checked N min/h ago … confirm with B4UFLY / UDDS" instead of `AIR-NSUAS-003` GO; inside (`AIR-NSUAS-001`) stays NO-GO. Home card: "No-drone zones: cached check" (when no higher-priority line, e.g. the LAANC line, takes the slot).
- Emulator (network off at the same point): log "Live national-security layers failed (Unable to resolve host …); using check from …"; report shows AIR-NSUAS-005 with "2 min ago". First attempt said "0 min ago": the age was measured against the airspace snapshot's time (cache-first makes that old) — fixed to use the evaluation time, test added.
- Tests: 154 run, 0 fail, 9 skipped; new `SecurityAirspaceCacheTest` (7).
- Not released (VERSION 1.5.0). Chunks 11 + 12 are ready for a v1.5.1 patch release.

### Release v1.5.1 (owner "go", 2026-11-28) — DONE locally, not pushed
- Chunks 11 + 12 (FAA quota resilience, national-security 24 h fallback cache). `version.properties` 1.5.1 / 60 (no BOM); release notes v1.5.1 (Play "What's new" 305 chars); tag `v1.5.1`.
- `PRIVACY_POLICY.md`: offline cache paragraph now also covers national-security checks (launch-point coordinates, up to 24 h). Same "Last Updated" date (Nov 28 2026). Owner must republish it.
- Artifacts: `bundle/UASReady-v1.5.1.aab` (SHA-256 ff4118e1…f97abae), `releases/current/UASReady-v1.5.1.apk` (35040d64…c6470f); versionCode 60 / 1.5.1, upload-key cert 27:D5:…:16:65. Release APK fresh install on the emulator: live airspace, national security, LAANC grid, no crash. Tests 154 / 0 fail / 9 skipped.
- GitHub: only tag `v1.5.1` pushed (owner "do the git update", 2026-11-28); release https://github.com/cfd2474/uas_ready/releases/tag/v1.5.1, anonymous download verified byte-identical. `main` still needs the owner's force-push.
- Device update to 1.5.1 (in place, `install -r`) on both MDM test devices ✅ done 2026-11-28 by the "ADB access confirmation" session: hash and cert verified, `install -r` Success on both (no MDM block, app data kept), 1.5.1 / 60, no FATAL or quota lines. At the test location both evaluated live: Class G, national security clear (18 map zones), LAANC grid loaded (3,317 cells, launch outside every grid); card "Class G • No TFRs / No flight restrictions".

## Decisions
- 2026-12-01, R8: keep all of osmdroid (it loads tile providers reflectively and ships no consumer rules) rather than guess narrower rules. Obfuscation is still 89%, well above Play's 25% threshold.
- 2026-12-01: fixed the custom-aircraft reload bug inside Chunk 16 (step 4a). Without it the R8 serialization round-trip could not be tested. `PersistentAircraftRepository` now takes `SharedPreferences` (DIP) so the round-trip has a JVM test.
- **Classification separated from fetching** (2026-11-04, SOLID/SRP): `AirspaceRepository` returns raw `AirspaceSnapshot`; `AirspaceClassifier` (pure) decides relevance/class at the launch point; `CachingAirspaceRepository` decorates the live source.
- **Unknown ground elevation → treat MSL floors as possibly low** (over-report, never under-report) + `AIR-ELEV-001` caution. Rejected: falling back to GPS altitude (code defaults to 206 m when absent; unreliable).
- **Prohibited area = NO-GO; Restricted area = CAUTION** with agency wording (activation schedule unknown to the app). LAANC wording only for B/C/D/E-surface.
- **Airspace cache: ≤ 28 days (NASR cycle), ≤ 5 NM from the cached lookup**, clearly marked; overall verdict still requires live telemetry.
- **Last-known location trusted only ≤ 60 s; fresh-fix wait bounded at 20 s** (was 5 min / unbounded).
- **TFR source = tfr.faa.gov list + detail XML** (2026-11-05). Rejected: the WFS layer (no times or altitudes, drops some areas) and the FAA NOTAM API (needs credentials). Snapshot is all-or-nothing; per-NOTAM details cached by `mod_abs_time`. Ambiguities resolve conservatively: unknown ground → MSL floor treated as surface; non-Daily day codes → active all window; open-ended dates → in effect.
- **Pilot authority persisted** (2026-11-05, owner request): asked once, remembered in SharedPreferences (`uas_ready_pilot_prefs`), changeable in Settings/Pilot screens.
- **Header freshness = live data only** (2026-11-05): age counts from the last refresh that brought live data; OFFLINE red, PARTIAL amber (cached airspace counts as not live). Auto-refresh timing uses the last attempt.
- **Home cards show "No live data"** instead of fallback values when a source is missing.
- **National-security UAS restrictions from FAA layers, not hard-coded geometry** (2026-11-05, chunk 6): `DoD_Mar_13` (99.7 sites incl. border strip) + `Boundary_Airspace` DC SFRA/FRZ. Server point intersection decides "inside" (full resolution, holes respected); simplified envelope geometry only for the 1 NM caution and map. Rejected: bundling a border line (stale when FAA amends) and a 30 NM DCA ring (FAA publishes the real polygons).
- **Border strip widened 0.15 NM** (2026-11-05): FAA polygon ≈ 0.87 NM in CA/AZ vs NOTAM "1NM"; the NOTAM text is the legal definition, so the app errs toward NO-GO.
- **TFR state matching uses NOTAM text states** (2026-11-05): the list's single `state` missed CA, NM, MD, VA.
- **Unverified TFRs are CAUTION, not GO** (2026-11-04). The live app has no TFR feed; it previously showed GO "No TFRs" — a false safety claim (and a Play "misleading claims" risk). Consequence: live assessments can no longer reach overall GO until a real TFR feed is integrated. `AirspaceInfo.tfrDataSourced` defaults to false so nothing claims coverage by accident.
- **Airspace lookup failure → DATA_UNAVAILABLE**, never Class G. Either FAA query failing fails the whole lookup (partial airspace data would understate restrictions).
- **Removed fabricated UASFM 400 ft ceiling** from the live repo (UASFM queries were removed in v1.3.34; the GO "conforms with UASFM ceiling" rule was unbacked).
- **Live-network tests are opt-in** (`-PliveTests`) so the default suite is deterministic.
- **MockWebServer** (test-only) used for repository failure tests; JDK `com.sun.net.httpserver` is not on the Android unit-test compile classpath.
- **Release notes in `docs/RELEASE_NOTES.md`, enforced by `ReleaseNotesTest`** (2026-11-05, CLAUDE.md §9), committed with the version bump.
- **Keystore not rotated; repo to be made private** (owner, 2026-11-05). The leaked password stays valid; the owner accepts that, with the repository private.
- **Keep `version.properties` + `scripts/bump_and_release.ps1`** release flow (owner, 2026-11-04). CLAUDE.md `VERSION`-file convention not adopted.
- **App ships via Google Play Console (public).** `AppSign.jks` is the Play upload key; release builds must stay signed with it.
- **Signing secrets in `local.properties` / env vars only**; release packaging fails fast if absent (an unsigned AAB would be rejected by Play anyway — fail early and clearly).
- **Release binaries not tracked in git** (owner approved cleanup); they live in local `releases/` and `bundle/` and are uploaded to Play.
- **History rewritten with `git filter-repo`** rather than only untracking, so fresh clones are small and the password is gone from branch history.

## Operational notes
- **Test emulator:** AVD `uasready-rcpro` (API 30 google_apis x86_64, 1920×1080 @ 480 dpi landscape = RC Pro 640×360 dp). Start: `emulator -avd uasready-rcpro -port 5620 -no-snapshot -no-boot-anim -no-audio` → serial `emulator-5620`. Other emulators on this machine (5580, 5600) belong to other projects — leave them alone.
- **Mock GPS on emulator:** `adb emu geo fix <lon> <lat>` only reaches the app while it has an active location request, and the app reuses any last-known fix < 5 min old. To move regions: `settings put secure location_mode 0` then `3` (clears last-known), tap Refresh, and keep sending `geo fix` until the app logs `AirspaceRepo: Successfully resolved…`. Driver: `python scripts/survey/emulator_airspace_survey.py [REGION_KEYS...]` (outputs to scripts/survey/out/, gitignored).
- **FAA ArcGIS quota is shared org-wide** — bulk exploration scripts can be throttled by other users' traffic. Check header `x-esri-org-request-units-per-min`; pace queries; point queries are cheap (2 units).
- Emulator driver reads `MainViewModel: Airspace classified: primary=… auth=… specialUse=… zones=… groundFt=… cached=…` (added in chunk 4). Cache test: `adb shell svc wifi disable; svc data disable` → refresh at a previously visited point → `cached=true`; re-enable after.
- Survey: `./gradlew testDebugUnitTest -PliveTests --tests '*AirspaceAccuracySurveyTest*'` → report at `app/build/reports/airspace-survey.md` (~3 min).
- TFR feed logs: `TfrRepo: TFR feed: N current TFRs (M mapped), K details downloaded` and `MainViewModel: TFRs evaluated: active=[…] scheduled=[…] unmappedRegional=[…] …`. TFR detail cache: app files dir `tfr_cache.json`. `pm clear` wipes it (and the saved pilot) → next refresh re-downloads all details.
- National-security logs: `SecurityAirspace: National security: atPoint=[…] nearby=N dc=…` and `MainViewModel: National security evaluated: …` / `National security unverified: …`. Live tests: `./gradlew testDebugUnitTest -PliveTests --tests '*LiveSecurityAirspace*'` (~75 s; waits 65 s on a quota error).
- After `adb install -r` the app is stopped; relaunch with `adb shell monkey -p com.taksolutions.uasready -c android.intent.category.LAUNCHER 1` before driving it. The first refresh after launch uses the previous location — match the expected `state=` in the log before trusting a result.
- **MDM policies can silently break Open-Meteo (2026-11-29, Tab S10 FE):**
  - **Symptom:** Weather & Wind and the 120-min forecast showed "No live data". The elevation lookup timed out (`LiveTerrainRepo: … Read timed out`, `groundFt=null`). FAA, NOAA and TFR loaded fine.
  - **Ruled out:** TCP to api.open-meteo.com connected in about 0.2 s; there was no IPv6, VPN, proxy or Private DNS; and the Mac on the same LAN got 200 in 0.25 s.
  - **Fix:** the owner removed all ATLAS MDM policies, one of which blocked Play services. Weather loaded and `groundFt=1233` returned.
  - **Unknown:** which policy was responsible. The app does not use Play services, so it was probably another policy, such as a network or domain filter.
  - **What to check next time:** look at MDM policies before debugging the app. The app does not log weather failures, which is an open gap; see proposed chunk 13.
- Map benchmark: open the map, then `python scripts/perf/map_bench.py LABEL` (gfxinfo frames + `MapOverlays: rebuilt …` counts). gfxinfo varies ±20 points between identical runs on the emulator — compare several runs, not one.
- adb is not on PATH in Git Bash: `/c/Users/Michael/AppData/Local/Android/Sdk/platform-tools/adb.exe`.
- Git Bash + adb: set `MSYS_NO_PATHCONV=1`, or `/sdcard/...` paths are rewritten to `C:/Program Files/Git/sdcard/...`.
- Release signing needs these keys in `local.properties` (gitignored): `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`. After rotating the keystore password, update them there.
- `git filter-repo` installed via `python -m pip install --user git-filter-repo`; invoke as `python -m git_filter_repo`. It deletes the `origin` remote; re-add with `git remote add origin https://github.com/cfd2474/UAS_Ready.git`.
- After the rewrite, `main` has no upstream; first push must be `git push --force-with-lease -u origin main` (GitHub's `main` is still the pre-rewrite history, so a normal push is rejected).
- `./gradlew testDebugUnitTest | tail` reports exit 0 even on failure (pipe). Check `app/build/test-results/` or the Gradle exit code directly.
- Live FAA tests: `./gradlew testDebugUnitTest -PliveTests` (skipped otherwise).
- `validateSigningRelease` reporting UP-TO-DATE does NOT prove the keystore opens. Only `assembleRelease`/`bundleRelease` actually decrypts the key.
- `bump_and_release.ps1` writes the version bump BEFORE building; if the build fails, revert with `git checkout -- version.properties` and move the archived artifacts back, or the next run skips a version. Its "Previous:" line prints the already-bumped name (cosmetic bug).
- `AppSign.jks` was modified 2026-10-26; the password from the old build file no longer opens it. The `backup-20261026` copy is byte-identical (same failure). Retired: releases are signed with `UASReady-upload-2026-11-05.jks` (see Chunk 8).
- `version.properties` must have no BOM (Gradle reads it as Latin-1 `Properties`). Check the real versionCode of a build with `build-tools/36.0.0/aapt2.exe dump badging <apk> | head -1`.
- The debug and release builds are signed with different keys: `adb uninstall com.taksolutions.uasready` before installing the other one.
- Sideload release for a new version: stage the APK and `SHA256SUMS.txt`, write notes from the `docs/RELEASE_NOTES.md` section (drop the Play block), `git push origin refs/tags/vX.Y.Z`, then `gh release create vX.Y.Z -R cfd2474/uas_ready --verify-tag --latest --notes-file notes.md <apk> SHA256SUMS.txt`. Keep the APK asset name `UASReady-vX.Y.Z.apk`.
- Emulator perf probes: instrument the overlay's `draw` with `System.nanoTime()` and log an average every 60 frames; compare variants with the same gestures (`map_bench.py`). Whole-frame gfxinfo cannot separate a ~1 ms change from emulator noise.
- Secret scans: compare against values from `local.properties` loaded into env vars, and print counts / commit IDs only. Never print regex match text (it leaked a password prefix once). `git rev-list --all --objects` includes `refs/remotes/origin/*`, i.e. GitHub's old history.
- Unsigned bundle without touching signing config: `.\gradlew.bat :app:packageReleaseBundle` → `app/build/intermediates/intermediary_bundle/release/packageReleaseBundle/intermediary-bundle.aab` (stored uncompressed, ~50 MB; repack deflated). `app/build/outputs/bundle/release/app-release.aab` is only written by a successful signed `bundleRelease` — it may be stale.

### Chunk 2 — Safety & Correctness (owner approved 2026-11-04) — CODE DONE, RELEASE BLOCKED
1. Tests: pin `testLocal1707IsDaylight` to 2026-08-22 America/Los_Angeles; move the 2 live-FAA tests to a separate class gated by `-PliveTests`.
2. Airspace repo: any FAA query failure (exception / non-200 / unparseable) → `Result.failure` → engine reports DATA_UNAVAILABLE. Never silently Class G. Remove the fabricated `uasFacilityMapMaxAltitudeFt = 400.0` (UASFM lookups were removed in v1.3.34). Close connections.
3. TFR honesty: `AirspaceInfo.tfrDataSourced` (default false). When false, TFR rule is CAUTION "TFRs not verified — check FAA TFR list / B4UFLY" instead of a false GO "No TFRs"; Home card text follows.
4. ViewModel: one refresh job at a time (cancel superseded refresh so stale results can't overwrite newer); run weather/space/airspace/terrain fetches in parallel; move CTAF + SQLite lookups to `Dispatchers.IO`.
5. Unit tests for 2–4 (deterministic, no network).
6. Verify (build + tests), patch release v1.3.50 via `bump_and_release.ps1`, tag, update this file.
7. STOP for owner review. Live TFR feed integration → proposed as its own chunk (needs FAA TFR API research + `docs/PLATFORM_REFERENCE.md` entry).

**Status (2026-11-04):** steps 1–5 done and committed (no version bump). Tests: 41 pass, 2 live-FAA skipped by default; live run (`-PliveTests`) also 2/2 pass.
Step 6 BLOCKED: signed release build fails — "keystore password was incorrect". The password copied from the old build file matches byte-for-byte, but `AppSign.jks` was modified 2026-10-26 (after v1.3.49), so the keystore changed before this session. Half-run release was rolled back (version.properties back to 57 / 1.3.49; v1.3.49 artifacts restored to current). Owner must put the current keystore password in `local.properties`, then run `.\scripts\bump_and_release.ps1 -BumpType patch` → v1.3.50 (Build 58).
Not unit-tested: ViewModel job cancellation (MainViewModel needs an Android Application; no ViewModel test harness yet).

### Chunk 3 — Airspace Accuracy Survey (owner requested 2026-11-04) — DONE, awaiting review
Goal: verify the live FAA airspace source and the app's interpretation of it across US regions, on the JVM and on an emulator. Test + diagnose; fixes are proposed for the next chunk.
1. Record the FAA ArcGIS service contract (fields, codes, limits) in `docs/PLATFORM_REFERENCE.md`, marked verified.
2. Build a region matrix (~25 points): Class B/C/D/E-surface airports coast to coast, Class G rural, P/R areas, FL-floor R areas, Class B shelves over high terrain.
3. Opt-in survey test (`-PliveTests`): run the app's `LiveAirspaceRepository` at each point and compare with an independent truth: FAA server-side point intersection at full resolution + correct floor logic (floor vs ground elevation + 400 ft AGL; FL floors excluded). Write a report.
4. Emulator end-to-end: dedicated AVD (RC Pro profile, 1920×1080 landscape), install debug APK, mock GPS to a subset of regions, capture Airspace card/map + logs; confirm the device matches the JVM result.
5. Update this file + platform reference with findings; STOP with discrepancy report and proposed fixes.
Known before survey (verified against service data 2026-11-04): FL floors are in `LOWER_UOM='FL'` (code checks `LOWER_CODE=="FL"`, never true) → 37 SUA with FL180–FL310 floors treated as low-level. Floors compared as raw MSL, not AGL.

**Results (2026-11-04)** — full report: `docs/airspace-survey-2026-11-04.md`; contract facts: `docs/PLATFORM_REFERENCE.md`.
- JVM survey (`AirspaceAccuracySurveyTest`, opt-in `-PliveTests`): **27/30 agree** with FAA full-resolution truth across West, Northwest, Mountain, Southwest, Plains, Midwest, South, Southeast, Northeast, Gulf, Alaska, Hawaii; all classes B/C/D/E-surface/G/P/R incl. D-under-B-shelf, B shelf ~597 ft AGL, MOA overhead.
- Emulator (AVD `uasready-rcpro`): 17 regions run end-to-end; device results identical to JVM (same class, same polygon counts).
- **3/30 wrong — FL-floor defect confirmed** (R-5002G NJ, R-4008 MD, R-5107F NM): app says SPECIAL_USE + authorization required; truth Class G (floors FL200–FL250). Reproduced on device ("Special Use • LAANC Approval Required").
- High-terrain shelves: 1,115 samples in 10 western cities, none < 400 ft AGL (closest 591). Raw-MSL filter safe today by margin, not by logic.
- **FAA ArcGIS quota is org-wide (6000 units/min shared with all FAA-service users worldwide; baseline 2000–4000 used by others).** Each app lookup costs 2 units, but users can be throttled at any time by others' traffic → "Airspace Unavailable" (pre-chunk-2 code showed Class G).
- `AirspaceAccuracySurveyTest` intentionally FAILS until the FL-floor fix lands (it is the regression test for it).

### Chunk 4 — Airspace Accuracy Fixes (owner approved 2026-11-04) — DONE, awaiting review
Design: repository fetches raw FAA zones (floor + reference kept); pure `AirspaceClassifier` decides relevance/class at the launch point from ground elevation (Open-Meteo DEM via terrain repo) + planned altitude; `CachingAirspaceRepository` decorator serves the last good snapshot (≤28 days, ≤5 NM) when live fails. Unknown ground elevation → MSL floors treated as possibly low (conservative, flagged CAUTION).
Steps: (1) model + classifier with correct floor semantics (FL/SFC=AGL/MSL−ground), exceededTransferLimit = failure; (2) P → NO-GO, R → CAUTION with controlling-agency wording, no LAANC wording for SUA; Home card text; (3) 429 retry once + cache decorator + cached/elevation-unknown cautions; (4) location: last-known ≤60 s, single-update timeout (was unbounded); (5) longitude box scaled by 1/cos(lat) (airspace + warning zones); (6) unit tests, survey 30/30, emulator re-run, state + platform reference.
**Results (2026-11-04):** JVM survey **30/30** (was 27/30); live FAA integration tests 2/2; unit tests 64 pass / 3 live skipped; emulator 16 regions all correct + offline cache verified. Report: `docs/airspace-survey-2026-11-04-postfix.md`.
Behaviour changes a pilot will notice: Prohibited area (e.g. P-56) is now NO-GO (was CAUTION); Restricted area shows controlling-agency guidance, not "LAANC Approval Required"; FL-floor restricted areas no longer flagged; Home card shows "Prohibited Area"/"Restricted Area" and "Cached:" when serving cached airspace.
Pre-existing issues seen during emulator runs (NOT fixed, not in scope): (a) offline, the Weather card still shows plausible values (75°F, Vis 10 SM) under a DATA_UNAVAILABLE badge; (b) header "Last update · 0m" stays green while offline; (c) pilot authority is not persisted — the pilot prompt reappears on every launch; (d) Warren Grove NJ visibility NO-GO looked like real fog on second visit (current 1.2 SM) — likely not a bug.
Not done: polygon holes (inner rings) are still ignored — not observed to matter in 30-point survey; unverified.
Original proposal:
1. Floor semantics per platform reference: `LOWER_UOM='FL'` → value×100 ft MSL; `LOWER_CODE='SFC'` → AGL; `MSL` → minus ground elevation; include airspace only if floor < planned altitude AGL (400). Fixes the FL defect and makes the terrain case correct by logic.
2. Restricted/Prohibited guidance: replace "LAANC Approval Required" (LAANC cannot authorize P/R areas) with controlling-agency guidance.
3. Quota resilience: one retry with backoff on ArcGIS 429; cache last successful airspace per area for the NASR cycle (airspace changes on a 28/56-day cycle) so throttling degrades to "cached, dated" rather than unavailable. Longer term: consider a bundled/periodically-downloaded airspace dataset (like `airport_warning_zones.db`).
4. Launch location staleness: `DeviceLocationManager` reuses any last-known fix < 5 min old — tighten (fresh fix, or last-known only if very recent/accurate).
5. Search box: 0.55° longitude is only ~25 NM at 40°N / ~22 NM at 48°N vs the "30 NM" map claim — scale longitude by 1/cos(lat).
6. Re-run JVM survey + emulator regions; survey must reach 30/30.
Also observed, not investigated: Warren Grove NJ weather card showed NO-GO "forecast visibility 0.2 SM" while current visibility read 10.0 SM — check visibility units/forecast parsing.

### Chunk 5 — Offline Honesty, Pilot Persistence, Live TFR Feed (owner approved 2026-11-05) — DONE, awaiting review
1. Home cards never show invented values: pure presenter for card text; no live data → "No live data" (remove fabricated fallbacks 75°F / Wind 8 MPH / Vis 10 SM / Kp 2.0 / 12+ Sats / HDOP / Full Daylight). Unit tests.
2. Header freshness chip reflects real data: pure `TelemetryFreshness` (LIVE / PARTIAL / OFFLINE) from source results; "last update" time only advances when live data arrived; chip turns amber/red with "Partial"/"Offline". Auto-refresh scheduled on attempt time. Unit tests.
3. Persist pilot authority (SharedPreferences behind `PilotRepository`); skip the start-up prompt when a choice is saved; still changeable in Settings / Pilot screen. Unit tests with a fake store.
4. Live TFR feed: research + verify an official FAA source, record it in `docs/PLATFORM_REFERENCE.md`; `TfrRepository` (fetch/parse) + pure evaluation at the launch point (active in the flight window, floor below planned altitude); TFR rules use it (`tfrDataSourced=true` only when the feed answered). Feed failure → stays "TFRs unverified" CAUTION.
5. Tests: MockWebServer TFR parsing/failure, evaluation, rules; opt-in live test.
6. Emulator check: offline cards/chip, pilot choice survives restart, a point inside a current TFR.
7. Update this file; STOP for owner review (release v1.4.0 still blocked on keystore password).

**Results (2026-11-05):** unit tests 94 pass / 4 live skipped; live TFR test 1/1 (65 notices, 50 mapped; active TFR 6/5156 NH detected at its centroid). Emulator: NH TFR → NO-GO "Class G • ACTIVE TFR"; Kansas → "Class G • No TFRs"; offline → chip "Offline • live data 0m ago" (red), Weather/GNSS/Kp/120-min cards "No live data", Airspace "Cached: Class G • TFRs unverified"; pilot prompt did not reappear after force-stop + relaunch, nor after `install -r`.
Extra fix found during the emulator check: the 120 Minute Forecast card showed "Window Cleared" (GO) with no weather data; it now shows "No live data".
TFR design: list + per-NOTAM detail XML (cached on device by `mod_abs_time`); pure `TfrEvaluator`; mapped TFR areas also appear on the map as RESTRICTED / TFR zones. Details in `docs/PLATFORM_REFERENCE.md` "FAA TFR feed".
Known limits: (a) regional TFRs without a boundary (US–Mexico border TX/AZ, DC 5/7224) give CAUTION statewide in that state, so every TX/AZ/DC assessment is CAUTION while they last. A border-distance check would fix this. (b) 14 CFR 99.7 national-security UAS sites (nationwide NOTAM 6/3366) are not evaluated. The FAA ArcGIS layer `DoD_Mar_13` (2,291 polygons, surface–400 ft) could cover them and is proposed next. (c) First refresh after install downloads ~65 detail files (~37 s on the emulator); later refreshes fetch the list only. (d) Manual location entry has no state code, so unmapped regional TFRs give CAUTION.

**⚠️ Correction found 2026-11-05 (after chunk 5 was committed, before release):** limit (a) is worse than stated. The FAA list gives each border NOTAM a single state: 6/9954 covers CA + AZ but is listed "AZ"; 6/9978 covers AZ + NM + TX but is listed "TX". So commit `7e9e7f1` gives **no caution in California or New Mexico border areas** (San Ysidro, Calexico, Columbus NM could show GO). 5/7224 (DC SFRA, 30 NM ring incl. MD/VA) is listed "DC", so MD/VA pilots inside the SFRA get no caution either. **Do not release `7e9e7f1` without chunk 6.** → Fixed by chunk 6 (text states + FAA layers).

### Chunk 6 — Border & National-Security UAS Restrictions (owner approved 2026-11-05) — DONE, awaiting review
Evidence: the three border NOTAM texts (6/9954 ZLA, 6/9978 ZAB, 6/9956 ZHU) prohibit UAS "WI 1NM INLAND FROM THE U.S. SIDE OF THE U.S./MEXICO BORDER", SFC–400 ft AGL, 2026-10-20 0000 UTC – 2027-10-19 2359 UTC (feed vertical limits wrongly say 0–0). The FAA ArcGIS layer `DoD_Mar_13` ("National Security UAS Flight Restrictions") now holds the three border strips (`20261016-DHS-ZLA-1`, `-ZAB-2`, `-ZHU-3`, ~0.9 NM wide) plus ~2,290 99.7 sites (ports of entry, National Defense Areas, bases).
1. Record the layer contract, the border NOTAM facts, and the list-state discrepancy in `docs/PLATFORM_REFERENCE.md`.
2. `NationalSecurityUasRepository`: envelope query around the launch point (polygons, WGS84), paging, all-or-nothing; HTTP/429 errors → failure.
3. Pure evaluator: launch point inside a site → NO-GO (`AIR-NSUAS-001`, facility + waiver contact); nearby sites → map zones; layer unreachable → CAUTION "national-security sites unverified".
4. Unmapped TFRs: the border notices are covered by the layer's strips (no statewide caution once the layer has answered). DC 5/7224 → caution within the 30 NM SFRA ring around the DCA VOR/DME. For any other unmapped regional notice, take the states from the NOTAM text, not the list's single state.
5. Wire into MainViewModel (parallel fetch, freshness, map); update the GO explanation.
6. Tests: unit + MockWebServer + opt-in live probes (San Ysidro, Nogales, Brownsville = inside; 5 NM inland = outside; Bethesda MD = SFRA caution).
7. Emulator check at the border, inland and at DC; update this file; STOP for review.

**Results (2026-11-05):** unit tests 114 run / 106 pass / 8 live skipped / 0 fail. Live tests (`*LiveSecurityAirspace*`) 4/4: border strip found at San Ysidro, Nogales, El Paso, Brownsville; 0.93 NM point treated as inside; 1.3 NM point → nearby caution; 5 NM inland clear; DCA = FRZ, Gaithersburg = SFRA, 39.25,-77.45 = neither; live border NOTAMs parse text states CA,AZ / AZ,NM,TX / TX.
Emulator: San Ysidro 32.550,-117.03 → NO-GO "Class D • NO-DRONE ZONE" (ZLA-1, + San Ysidro port of entry nearby); Nogales +5 NM → no border caution (was statewide CAUTION); Deming NM → no border caution; Bethesda → NO-GO "Class G • DC FRZ" (plus live security TFR 4/9383). Gaithersburg twice hit the FAA org-wide quota (429) → "Partial data" chip, national security unverified, and the fallback correctly listed 5/7224 for an MD pilot; the SFRA-only card was verified by unit test + live JVM test, not on the emulator.
Found during the work: (1) the FAA border polygons are ≈ 0.87 NM wide in CA/AZ (about one statute mile) while the NOTAMs say 1 NM → border strips are widened by 0.15 NM (NO-GO); recorded as a source disagreement in `docs/PLATFORM_REFERENCE.md`. (2) My first probe points were wrong (an earlier query used a 3 km buffer); the live test caught it.
Design: `ArcGisQueryClient` (shared transport, extracted from `LiveAirspaceRepository`), `LiveSecurityAirspaceRepository` (3 queries, all-or-nothing, not cached), pure `SecurityAirspaceEvaluator`, `SecurityAirspaceRules` (AIR-NSUAS-001..004, AIR-DC-001/002), `UnmappedTfrCoverage` (which unmapped TFRs another layer covers + their states), `AirspaceCardText` presenter. TFR cache entries carry `parserVersion`; v1 entries are re-downloaded once.
Known limits: (a) the FAA quota is org-wide; when other users exhaust it the app shows national-security restrictions as unverified (CAUTION), never clear. (b) Not cached, so offline = unverified. (c) The 1 NM proximity check uses geometry simplified to ~50 m. (d) DC SFRA conditions are shown as text; the app does not check registration/VLOS.

### Chunk 7 — Map Performance (owner approved 2026-11-05) — DONE, awaiting review
Problem: `MapScreen`'s `AndroidView.update` runs on every recomposition (each tap, legend toggle, loading flag) and rebuilds every polygon and airport-marker bitmap; tap listeners capture stale data. Also found: the map's bottom bar shows "12+ Sats Visible / HDOP <= 1.5" with no live data (same invented-value problem fixed on Home in chunk 5).
1. Baseline on the emulator at a dense location (San Diego): `dumpsys gfxinfo` janky-frame % and overlay rebuild count/time while tapping, toggling layers and panning.
2. Pure `AirspaceInspector` (what a tap point is inside) with unit tests; drop MapScreen's duplicate geometry helpers in favour of `GeoMath`.
3. `MapOverlayController` (plain class): owns the osmdroid overlays, rebuilds a layer only when its inputs change, caches marker bitmaps, one tap handler that reads the current data.
4. `MapScreen` delegates to the controller; `update` becomes cheap.
5. Map bottom bar: "No live data" instead of invented GNSS values.
6. Re-measure, emulator check (taps, layer toggles, basemap switch, recenter); tests.
   Added after the step-1 baseline (San Diego, emulator): rebuilds cost 7–13 ms per tap, but **drawing** the airspace polygons dominates — 91 % janky frames (median 25 ms, p95 48 ms) with all layers vs 38 % (13 / 31 ms) with airspace layers off. So step 6 also measures per-frame drawing changes one at a time and keeps only what helps.
7. Update this file; STOP for review.
   Owner request during the chunk (2026-11-05): map cards (inspection, airport) and the location bar must not cover or sit under the layers or location buttons.

**Results (2026-11-05):** unit tests 117 run / 109 pass / 8 live skipped / 0 fail.
- Rebuilds: San Diego (110 overlays, 4,920 vertices): before, every tap/toggle/recomposition rebuilt all overlays (7–13 ms on the UI thread each; 6 in one benchmark run). After: 0 rebuilds while tapping/panning/switching basemaps; a layer toggle rebuilds only that layer (1–5 ms). Taps always inspect current data.
- Drawing (emulator, `scripts/perf/map_bench.py`): polygon **outlines** are the dominant per-frame cost — outlines off: 40 % janky / median 14 ms vs 71–95 % / 20–28 ms with them. Fills, osmdroid downgrade mode, hairline strokes, no anti-aliasing and polyline outlines made no change beyond run-to-run noise (the unchanged build measured 71 % and 95 % in two runs). No drawing change kept. Emulator GPU (host Vulkan) is not the RC Pro's; measure on the device before choosing a drawing fix.
- Layout: right-hand control column (layers + location buttons, 48 dp, 8 dp from the edge); cards and location bar end before it. Root cause of the buttons touching the screen edge: Material enlarges a 34 dp IconButton to its 48 dp minimum touch target, overflowing 7 dp each side. The header's menu button (MainActivity) still touches the right edge — likely the same cause, not changed.
- Map bottom bar: "GNSS: No live data / Needs NOAA space weather" instead of "12+ Sats Visible / HDOP <= 1.5" (code change; not exercised offline on the emulator).
Design: `ui/map/MapOverlayController` (layer ownership, identity-keyed rebuilds, single tap path), `ui/map/BitmapMarkerIcons` (cached icons behind `MarkerIconFactory`), pure `ui/presentation/AirspaceInspector`, `GeoMath.distanceMeters`; MapScreen lost its duplicate geometry helpers (1,096 → ~815 lines).
Open: the inspection card can still cover the basemap selector and the zoom buttons on the left when it has several layers.

---

## What Has Been Completed

### 1. Google Play Store Policy Compliance: Government Sources & Non-Affiliation Disclaimers (v1.3.49, Build 57)
- **Policy Remediation & Store Listing (`STORE_LISTING.md`)**:
  - Authored compliant Google Play Store Listing documentation in `STORE_LISTING.md` including Short Description (79 characters) and Full Description.
  - Added prominent **IMPORTANT DISCLAIMER** at the very beginning of the store listing stating that UASReady is an independent application developed by Taktical Application and Knowledge Solutions, LLC, and does not represent, and is not affiliated with or endorsed by the FAA, NOAA, or any government entity.
  - Added dedicated **SOURCES OF GOVERNMENT INFORMATION** section with official functional `.gov` URLs for FAA Aeronautical Data, FAA Open GIS ArcGIS Services, FAA 14 CFR Part 107 Small UAS Regulations, NOAA Space Weather Prediction Center (SWPC), and National Weather Service (NWS).
- **In-App Attributions & Disclaimer UI (`SettingsScreen.kt`)**:
  - Renamed category to **"Government Sources & Legal Notice"** with `Icons.Default.Gavel`.
  - Added high-contrast, amber-bordered **DISCLAIMER OF NON-OFFICIAL STATUS** card detailing independent status and non-affiliation with FAA/NOAA.
  - Implemented interactive `GovernmentSourceItem` cards providing exact `.gov` links with one-tap web browser launching via Compose `LocalUriHandler.openUri()`.
  - Removed obsolete references to openAIP across `HomeScreen.kt` status indicator, `MainActivity.kt` navigation drawer, and `SettingsScreen.kt`.
- **Automated Verification**:
  - Executed `./gradlew testDebugUnitTest` verifying 100% of tests pass green.
- **Release Archiving Compliance**:
  - Release engine (`bump_and_release.ps1`) generated signed release APK and AAB for `v1.3.49` (Build 57).
  - Archived `v1.3.48` artifacts to `releases/archive/` and `bundle/archive/`.
  - Current release folders strictly hold `releases/current/UASReady-v1.3.49.apk` and `bundle/UASReady-v1.3.49.aab`.

### 2. Airspace Floor Filtering (< 500' Lower Limit Only) (v1.3.48, Build 56)
- **Airspace Floor Filtering Implementation**:
  - Filtered both FAA Class Airspace (B, C, D, E) and Special Use Airspace (SUA: Prohibited, Restricted, MOA, Alert, Warning) to strictly exclude any airspace with a floor/starting altitude of 500 ft or greater (`lowerVal >= 500.0 || lowerCode == "FL"`).
  - Only airspace sectors touching the surface or starting below 500' AGL/MSL are rendered on the map and evaluated for airspace authorization.
  - Correctly treats drone operations below elevated shelves (e.g. Class B sectors starting at 1,500' or 3,000' MSL, Class C outer shelves at 1,200', Class E5 transition areas at 700'/1200' AGL, and high MOAs) as uncontrolled Class G operations without false authorization requirements.
- **UI & Disclaimer Synchronization**:
  - Updated `MapScreen.kt` top disclaimer banner to: `"Surface to 500' Airspace within 30 NM radius"`.
- **Automated Verification**:
  - Added unit test assertions in `DataLayerTest.kt` verifying `airspace.zones.all { it.floorFt < 500.0 }` and `airspace.zones.none { it.floorFt >= 500.0 }` across both San Francisco and Ontario/test-location scenarios.
  - Verified 100% of unit tests pass green (`./gradlew testDebugUnitTest`).
- **Release Archiving Compliance**:
  - Automated release engine (`bump_and_release.ps1`) incremented version to `v1.3.48` (Build 56).
  - Moved `UASReady-v1.3.47.apk` to `releases/archive/` and `UASReady-v1.3.47.aab` to `bundle/archive/`.
  - Current release folders contain strictly active artifacts: `releases/current/UASReady-v1.3.48.apk` and `bundle/UASReady-v1.3.48.aab`.

### 2. High Risk Zone Bowtie Additional 30% Reduction (5,250m Extent) (v1.3.47, Build 55)
- **Bowtie Dimension Optimization**:
  - Reduced total flare length from threshold by an additional 30%: from 7,500m to **5,250 m** (~2.83 NM).
  - Corridor extension past runway threshold reduced from 1,500m to **1,050 m**.
  - Flaring fan expands at 15% divergence from 1,200m corridor out to **2,460 m** full width at the 5,250m boundary.
  - Preserved separate **3,000m (3km)** runway centerline buffer polygon.
- **Database & UI Synchronization**:
  - Recompiled all 9,646 CONUS records into `app/src/main/assets/airport_warning_zones.db`.
  - Updated `MapScreen.kt` inspection card subtitle to reflect *"5.25km extent"*.
- **Automated Verification**:
  - All unit tests pass green (`./gradlew testDebugUnitTest`).
- **Release Archiving Compliance**:
  - Automated release engine (`bump_and_release.ps1`) incremented version to `v1.3.47` (Build 55).
  - Moved `UASReady-v1.3.46.apk` to `releases/archive/` and `UASReady-v1.3.46.aab` to `bundle/archive/`.
  - Current release folders contain strictly active artifacts: `releases/current/UASReady-v1.3.47.apk` and `bundle/UASReady-v1.3.47.aab`.

### 2. High Risk Zone Bowtie (50% Length) & Separate 3km Runway Buffer (v1.3.46, Build 54)
- **Geometry Restructuring**:
  - Removed outer 6km warning polygon and separated the runway buffer from the approach bowtie.
  - **High Risk Zone (Bowtie)**: Reduced total length by 50% (1,200m runway corridor + 1,500m constant corridor + 15% flare to 7,500m total distance from threshold).
  - **Runway Buffer (3km)**: Separate stadium/capsule buffer of 3,000m radius around runway centrelines.
- **Database Recompilation (`airport_warning_zones.db`)**:
  - Rebuilt spatial database for all 4,823 active CONUS airports (9,646 records).
  - Database footprint decreased from 8.82 MB to **5.64 MB** with float32 binary packing and spatial bounding box indexes.
- **Model & Architecture**:
  - Updated `AirportWarningZone.kt` with `zoneType` (`HIGH_RISK_BOWTIE` vs `RUNWAY_BUFFER_3KM`) and `zoneName`.
  - Updated `AirportWarningZoneRepository.kt` to unpack and expose distinct zone types.
- **Tactical Map & UI (`MapScreen.kt`)**:
  - Labeled bowtie zone as **"High Risk Zone"** with `#EE8815` orange accent.
  - Labeled buffer zone as **"Runway Buffer (3km)"** with `#FFCC00` yellow accent.
  - Updated advisory notice on inspection cards: *"Advisory: Airport proximity warning zone, monitor local traffic."*
  - Updated legend toggle to *"Airport Warning / High Risk"*.
- **Automated Verification**:
  - Updated `DataLayerTest.kt` unit tests verifying both `HIGH_RISK_BOWTIE` and `RUNWAY_BUFFER_3KM` for Ontario (`KONT`) and San Francisco (`KSFO`).
  - 100% of unit tests pass green (`./gradlew testDebugUnitTest`).
- **Release Archiving Compliance**:
  - Automated release engine (`bump_and_release.ps1`) incremented version to `v1.3.46` (Build 54).
  - Moved `UASReady-v1.3.45.apk` to `releases/archive/` and `UASReady-v1.3.45.aab` to `bundle/archive/`.
  - Current release folders contain strictly active artifacts: `releases/current/UASReady-v1.3.46.apk` and `bundle/UASReady-v1.3.46.aab`.

### 2. CONUS Airport Warning Zones (DJI GEO 2.0 Bow-Tie & Runway Buffer Overlay) (v1.3.45, Build 53)
- **Geometry Engine Validation & Dataset**:
  - Validated geometry engine against DJI live API fixtures (`validate_geofence.py`): Check A analytic area achieved **0.0 ppm error**; Check B IoU against live published DJI polygons achieved **up to 0.998 IoU**.
  - Generated all 9,646 CONUS warning zones (Enhanced Warning 4,000m buffer + Warning 6,000m buffer with 15km approach bow-tie corridor) from OurAirports data.
- **High-Performance Spatial Database (`airport_warning_zones.db`)**:
  - Bundled indexed SQLite database in `app/src/main/assets/airport_warning_zones.db`.
  - Coordinates stored as binary packed float32 byte buffers for minimum footprint and zero JSON parsing overhead.
  - Spatial bounding box queries for 30 NM radius execute in **0.36 to 0.63 ms**.
- **Domain & Repository Architecture**:
  - Created `AirportWarningZone` model and `AirportWarningZoneRepository` for clean architecture separation and testability.
  - Automatic background queries triggered in `MainViewModel.kt` during GPS acquisition, position updates, and telemetry refresh cycles.
- **Tactical Map Rendering & Multi-Layer Inspection (`MapScreen.kt`)**:
  - Rendered warning zones as translucent polygons adhering to DJI palette: `#EE8815` (Level 3 Enhanced Warning, 4km buffer + 15km bow-tie) and `#FFCC00` (Level 0 Warning, 6km buffer + 15km bow-tie).
  - Added "Airport Warning Zones (DJI)" layer toggle with `#EE8815` orange accent in the "AIRSPACE LAYERS" floating legend.
  - Multi-layer tap inspection card shows combined count of aeronautical airspace sectors and airport warning zones, displaying airport ident/name, level badge, buffer distance, and advisory instructions.
- **Automated Verification**:
  - Added unit tests `testAirportWarningZonesDatabaseQueryInlandEmpire` and `testAirportWarningZonesSanFrancisco` in `DataLayerTest.kt`.
  - Verified 100% of unit tests pass green (`./gradlew testDebugUnitTest`).
- **Release Artifacts & Archiving Compliance**:
  - Bumped version in `version.properties` to `VERSION_CODE=53`, `VERSION_NAME=1.3.45`.
  - Compiled signed release Android App Bundle `bundle/UASReady-v1.3.45.aab` and signed release APK `releases/current/UASReady-v1.3.45.apk`.
  - Enforced release archiving rules: moved historic `v1.3.43` and `v1.3.44` APKs from `releases/current/` to `releases/archive/` (leaving only `v1.3.45` as current), and moved historic AABs to `bundle/archive/`.
  - Updated `scripts/bump_and_release.ps1` to automatically build both `.apk` and `.aab` bundles and archive prior versions on future releases.

### 2. 30 NM Airport Overlay & CTAF Comms Frequency Markers (v1.3.44, Build 52)
- **30 NM Radius Spatial Airport Query**:
  - Added `lat` and `lon` fields to `AirportCtafResult` in `CtafLookupHelper.kt`.
  - Implemented `findAirportsWithinRadius(lat, lon, radiusNm = 30.0)` returning all airports within 30 NM sorted ascending by distance from launch point.
  - Added modular `initializeFromJson(jsonText)` for instant loading and unit testing without Android context dependencies.
- **ViewModel & State Management**:
  - Added `nearbyAirports: List<AirportCtafResult>` to `MainUiState`.
  - Automatically populated `nearbyAirports` on GPS acquisition, location updates, and telemetry refresh cycles in `MainViewModel.kt`.
- **High-Contrast Tactical Map Markers (`MapScreen.kt`)**:
  - Implemented custom `createAirportMarkerDrawable(context, ident, freqMhz)` producing a high-contrast aviation pill marker (`✈ $ident $freqMhz`) with deep slate background (`#0F172A`), sky cyan border (`#38BDF8`), and crisp typography.
  - Displayed markers directly over all airports within the 30 NM radius circle.
  - Added "Airports & Comms (30 NM)" layer toggle with cyan accent in the "AIRSPACE LAYERS" floating legend.
- **Interactive Airport Comms Callout Card**:
  - Tapping any airport marker opens an airport detail card positioned above the bottom telemetry bar.
  - Displays Airport Identifier, Airport Name, Primary Comms Frequency (e.g. `120.6 MHz`), Frequency Type badge (`TOWER`, `CTAF`, `UNICOM`), Distance in NM from launch point, GPS coordinates, and traffic monitoring advisory.
  - Sized and padded for glove-friendly touch targets on the DJI RC Pro Enterprise canvas (640 × 360 dp).
- **Automated Verification**:
  - Added `testAirportsWithinRadiusInlandEmpire()` in `DataLayerTest.kt` verifying airports within 30 NM radius are returned with CTAF frequencies, coordinates, and sorted ascending by distance.
  - All 32 unit tests pass green (`./gradlew testDebugUnitTest`).
- **Release Artifacts**:
  - Bumped version in `version.properties` to `VERSION_CODE=52`, `VERSION_NAME=1.3.44`.
  - Generated signed release App Bundle `bundle/UASReady-v1.3.44.aab` and signed release APK `releases/current/UASReady-v1.3.44.apk`.

### 3. Google Play Target API 36 Compliance (v1.3.43, Build 51)
- **Target & Compile SDK 36**: Updated `compileSdk = 36` and `targetSdk = 36` in `app/build.gradle.kts` to satisfy Google Play's requirement for target API level 36.
- **Gradle Properties**: Added `android.suppressUnsupportedCompileSdk=36` to suppress legacy AGP compileSdk warning.
- **Version Bump**: Bumped to `VERSION_CODE=51`, `VERSION_NAME=1.3.43` so Google Play accepts the replacement bundle upload.
- **Artifacts**: Compiled signed release bundle `bundle/UASReady-v1.3.43.aab` and signed release APK `releases/current/UASReady-v1.3.43.apk`.

### 4. Application Bundle Compilation (`.aab`)
- **Bundle Generation**: Compiled signed release Android App Bundle using `./gradlew bundleRelease` with release signing keystore.
- **Dedicated Bundle Directory**: Created `bundle/` folder in repo root with versioned bundle `bundle/UASReady-v1.3.43.aab`.
- **Git Tracking**: Updated `.gitignore` to track release `.aab` bundles in the `bundle/` directory.

### 5. Full Package Refactor to `com.taksolutions.uasready` (v1.3.42, Build 50)
- **Official Application ID & Namespace**: Updated `applicationId = "com.taksolutions.uasready"` and `namespace = "com.taksolutions.uasready"` in `app/build.gradle.kts`.
- **Directory Hierarchy Migration**: Moved all source packages and classes from `app/src/main/java/com/uasready/` to `app/src/main/java/com/taksolutions/uasready/` and test suites to `app/src/test/java/com/taksolutions/uasready/`.
- **Full Codebase Refactor**: Migrated package declarations and import references across all 52 Kotlin and XML source/test files to `com.taksolutions.uasready`.
- **Automated Verification**: All 31 unit tests pass green under the new package namespace (`./gradlew testDebugUnitTest`).
- **Release Assembly**: Generated signed release APK `releases/current/UASReady-v1.3.42.apk`.

### 6. Non-Surface Class E Airspace Filtering & Acceleration (v1.3.41, Build 49)
- **Excluded Non-Surface Class E**: Filtered out non-surface Class E airspace (such as `CLASS_E5` 700 ft AGL / 1200 ft AGL transition areas and `CLASS_E6` enroute areas) that do not reach down to the surface (0 ft AGL/MSL), preventing non-surface transition layers from cluttering low-altitude UAS telemetry.
- **Retained Surface Class E**: Preserved all surface-based Class E airport designations (`CLASS_E2`, `CLASS_E3`, `CLASS_E4` surface extensions where `lowerVal <= 0.0` or `lowerCode == "SFC"`).
- **Concurrent Async Queries & Geometry Simplification**: Leveraged Kotlin coroutines `async` to query Class Airspace and Special Use Airspace concurrently with `maxAllowableOffset=0.001`, dropping network payload from ~4MB to ~45KB and speeding up queries by >4x.
- **Unit Test Coverage**: Validated against live FAA telemetry for San Francisco (46 controlled sectors) and Ontario / Inland Empire (39 controlled sectors).

### 3. Pure Live FAA Airspace Engine (Purged All Hardcoded Sectors)
- **Zero Hardcoded Sectors**: Completely removed `regionalFallbackSectors`, artificial circle polygons, and hardcoded regional caches.
- **Pure Live Telemetry**: All airspace polygons, classifications, altitudes, and authorizations now derive 100% directly from live FAA OpenData servers (`Class_Airspace` and `Special_Use_Airspace`) without masking testing accuracy.
- **Uncontrolled Default**: When no controlled or special use airspace exists within the 30 NM radius (or offline), cleanly reports pure Class G uncontrolled airspace with empty polygon arrays.

### 4. Nationwide Live FAA Class & Special Use Airspace Integration
- **Official FAA Class Airspace Integration**: Updated `AirspaceRepository.kt` to query the official FAA OpenData `Class_Airspace` FeatureServer across the entire United States via 30 NM bounding box envelope.
- **Official FAA Special Use Airspace (SUA)**: Integrated live queries to FAA `Special_Use_Airspace` FeatureServer for Prohibited, Restricted, Warning, Alert, and Military Operations Area (MOA) boundaries nationwide.
- **MultiPolygon & Sector Boundary Extraction**: Built robust GeoJSON parser for `Polygon` and `MultiPolygon` geometries with altitude MSL floor/ceiling attributes and launch point containment detection.

### 5. Airspace-Only Map, Left-Center Zoom Controls, 30NM Disclaimer, & Local CTAF Detail
- **Removed UAS Facility Maps**: Completely purged UAS Facility Map API queries and grid cell overlays; map rendering and inspection is now 100% focused on pure aeronautical airspace sectors (Class B/C/D/E, Restricted/Prohibited, and MOA/SUA areas).
- **Map Disclaimer**: Added a top-center disclaimer banner stating *"Aeronautical Airspace within 30 NM radius"*.
- **Left-Center Map Zoom Controls**: Positioned dedicated glove-friendly Zoom In (`+`) and Zoom Out (`-`) touch targets at `Alignment.CenterStart` (left center vertically) adhering to DJI RC Pro Enterprise layout constraints. Disabled OS default zoom controls.
- **Local CTAF Detail Item**:
  - Bundled high-performance spatial database of 3,916 US airports with CTAF and Tower frequencies in [airports_ctaf.json](file:///d:/Projects/cursor/UAS_Ready/app/src/main/assets/airports_ctaf.json).
  - Created [CtafLookupHelper.kt](file:///d:/Projects/cursor/UAS_Ready/app/src/main/java/com/taksolutions/uasready/data/repository/CtafLookupHelper.kt) for instant Haversine distance spatial lookups.
  - Displayed local CTAF frequency, nearest airport identifier, and distance on the Home Screen Location metric card and Map Screen bottom telemetry bar.
- **Location Card**: Displayed City, State directly alongside GPS coordinates and local CTAF frequency.
