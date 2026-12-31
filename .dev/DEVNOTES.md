# 999 AUTO OBD — developer notes (for Claude in future sessions)

Read this first when you continue work on this app. It is uploaded with every update to
`.dev/DEVNOTES.md` in the public update repo, so **never put passwords, keys or personal data here**.

## The app
- Android app `ge.auto999.obd`, owner: 999 AUTO PARTS & SERVICE (Georgia). Developer credit "Developer: O.T".
- Java `MainActivity` = Bluetooth SPP/BLE + `window.Native` bridge; all logic in WebView `app/assets/index.html`.
- Build: `build.sh` (aapt2 / javac / d8 build-tools 35 / zipalign / apksigner), no Gradle.
  Sign ONLY with the original `keystore.jks` (cert SHA-256 36:E1:17:C4:…:E2:A9). A new keystore breaks in-app updates.
  The owner has the keystore; ask for it in a new session.
- Updates: `release.sh` → GitHub repo kilermkvlela14-lgtm/999-auto-obd-updates (`update.json` + APK).
  The app checks `update.json` on start, verifies SHA-256, installs via PackageInstaller.
- Languages: EN + Georgian. Old strings translate through EN2KA/KA2EN dictionaries; new code uses `LK(en, ka)` inside `.notr`.

## Version history
- 2.7 no demo in the app · 2.8 short connect screen + fast scan · 2.9 in-app updates (published)
- 3.0 dark/light theme, "Developer: O.T", erase guard (engine off, battery ≥ 11.8 V), risky-command confirm,
  allowBackup=false, WebView locked to app files, background AI on Sonnet
- 3.1 (sent to owner as a file, installed by hand) VW coding (Customize page):
  - Check this car: reads F187/F189/F191/F197 + coding DID 0600 of 09,17,19,03,08,44,15,01,02 (UDS 22, 11-bit CAN)
  - Backups per VIN on the phone: first = Original (kept forever) + 5 newest; Share as text/JSON
  - Simple mode (Carista style): on/off switches. Only bits tied to the exact module part number (first 9 chars).
    `VW_MAP` (shipped, checked switches) is EMPTY on purpose until a bit is tested on a real car.
    Owner can add switches: Expert → change bit → it works → name it (stored in LS `vwMyMap`).
  - Expert mode: byte/bit editor + hex field, Write to car, Restore original, coding history (LS `vwHist`)
  - Write sequence: guard (rpm ≤ 50, 12.5–15.2 V) → fresh read must equal screen → 10 03 → 2E 0600 <coding>
    (manual ISO-TP: ATCAF0, FF, wait FC 30, CFs with ATST04 between, ATST32 on last) → read back must equal new.
  - NRC 0x33/0x35 = security login needed → stop. **No security bypass, no SFD bypass, ever.**
  - Erase with engine running: warning has an Override button that asks for the owner's shop PIN (ERASE_PIN in index.html;
    never write the PIN in this public file). Low battery has no override. Coding writes have no override.
- 3.2 (held, first in-app update test): automatic Simple mode + hybrid-only check:
  - Simple = Carista style: feature groups → Enable / Disable → Code. No bytes/bits shown. Bits come from VW_DB per
    module part number + coding length. First entry: 09 BCM25 5C0 937 087 (Jetta 16 / Beetle), 30 bytes, from the VCDS
    label file 6R0-937-08x-09.clb as seen on two real Jetta logs (5C0 937 087 C and E) on vagcode.info (labels identical).
    Option fields: b [byte,bit], req (also set on enable), need (equipment bit must be set or option is hidden).
  - IMPORTANT: on 2011-2013 Jetta logs this BCM talks VW TP2.0 / KWP2000 (gateway "GW-K-CAN TP20", .clb labels),
    NOT UDS. Only cluster (KOMBI UDS) and airbag are UDS there. The app is UDS-only → BCM will show "not found" until
    TP2.0 transport is added (next step; ELM327 clones may struggle; STN/OBDLink better).
  - Top of Customize: Backup card (Original date, changed modules) with "Restore code" (all changed modules back to
    Original, one confirm) + Share. Backups live in the app storage (WebView localStorage) per VIN; uninstall wipes them.
  - Expert keeps byte/bit editor and bit naming ("My switches").
  - Service page: hybrid battery check only shown for hybrids (carHybrid: PID 51 fuel type, AI id fuel, model name).
  - Chassis feature lists (names only) from Ross-Tech wiki Tweaks pages: Jetta 16/AJ, Golf 5K, Golf 1K/5M, Passat NMS.

## Not verified on real hardware yet
- Owner's adapter (generic ELM327) and phone; any real VW coding read or write; multi-frame write on clone adapters
  (ATCAF0 manual frames can be flaky on clones; OBDLink MX+ / vLinker MC+ recommended for coding).
- First real in-app update test.
- Test car: 2015 VW Jetta (16/AJ, BCM25 / PQ25 body module); VIN kept out of this public file.

## Rules from the owner
- Deliver fast, short rounds. Don't rebuild from scratch. Read-only first, then backups, then verified writes.
- No fake results; label anything simulated. No hard-coded universal coding values.
- Refused and must stay refused: cracking / reverse-engineering the Carista EVO locked protocol.
- Don't publish an update until the owner says so.

## Next ideas
- Map real bits for the Jetta BCM from the owner's backup + tests → fill `VW_MAP`.
- Adaptation channels (comfort turn signal flashes, needle sweep) — needs per-module data.
- PDF customer report with shop logo, car history per VIN, auto-saved log.

## 999 AUTO LOG (separate log-collector app) — added 2026-12-10
- Same source as the main app. `build-log.sh` builds `999_AUTO_LOG.apk`: package `ge.auto999.obdlog`, label "999 AUTO LOG", same keystore. Never published to the update repo; no self-update in it.
- Page detects it with `Native.flavor()` ending in `obdlog` (web: `?log=1`). `LOG_APP` → `body.logapp` hides the main UI; `#logApp` is drawn by `laRender()`.
- Flow: Connect OBD → `onConnected` → `logCollect()`: initCar → all supported mode-01 PIDs, readiness, mode 03/07/0A, freeze frame, CALID/ECU name → deep `scanModules(true,false,true,false)` → VW only: `vwCheck()` (read only) + `tp20Probe()` (open TP2.0 channel C0 on 0x200 per address, note reply, close with A8; no service requests) → ATRV.
- Send log: `Native.shareFile(name, text)` writes cache/share/<name> and shares it via `ShareProvider` (content://<pkg>.share/<name>, read-only). Text = header + steps + summary + raw log from `la.from`. Log cap is 120000 lines in the log app.
- When the user sends a log: read the SUMMARY first (VW lines give part numbers + coding; TP2.0 lines show which modules need TP2.0 transport).
- Send log (added 2026-12-10): uploads to the owner's PRIVATE GitHub repo (default kilermkvlela14-lgtm/999-auto-logs) at logs/999log_<VIN>_<YYYYMMDD-HHMMSS>.txt via the Contents API (PUT). Repo and fine-grained token are kept in Java SharedPreferences "gh" (Native.ghSet/ghRepo/ghHasToken/ghUpload → onNative 'ghUp'); the token is never read back into the page. "Share as file instead" keeps the old share sheet. When the user says "log sent": add_repo that repo (read) and read the newest file in logs/.
- All brands (2026-12-10, at the user's request): logCollect also runs, for every car, `laIdent` (UDS 22 F180–F19F on every module the scan found, 11- and 29-bit; Toyota 750-gateway modules are skipped there), `odoCollect` (mileage from every known module + OBD A6), and the hybrid battery reader when `carHybrid()` (Toyota/Honda readers; other brands say "no reader yet"). VW coding + TP2.0 stay VW-only.

## 999 AUTO ADAPTER (adapter tester) — added 2026-12-10
- `./build-log.sh test` → `999_AUTO_ADAPTER.apk` (package ge.auto999.obdtest, label "999 AUTO ADAPTER"). Same page; `LA_KIND = 'test'` when Native.flavor() ends with `obdtest` (web: `?adapter=1`).
- `atCollect()`: link round-trip (ATI ×6), chip (ATI, AT@1, AT@2, STI, STDI; ELM327 "v1.5" is flagged as a clone — ELM Electronics never released 1.5), 32 AT commands ("?" = unsupported; ATD + applyBase afterwards), car (initCar), CAN tests (VIN multi-frame, physical header 7E0, ATCRA, ATCF/ATCM filter, ATCAF0 raw single frame, custom flow control ATFCSH/FCSD/FCSM1 + 0902, 29-bit DB33F1), speed (010C ×12, multi-PID 010C0D05). All read-only. `atCaps()` turns the results into "what it can do in 999 AUTO OBD".
- Report uploads to the same private GitHub repo (logs/999adapter_<device>_<date>.txt). The GitHub token is per app (SharedPreferences), so each companion app asks for it once.
- Simulator now honours ATCRA and ATCF/ATCM (11-bit, spaced lines) and answers raw single OBD frames with ATCAF0.
- Settings (p-conn) ends with a centered footer "Created by: Omar Tetradze" (#aboutCard), added at the owner's request 2026-12-10. The start screen still shows "Developer: O.T".

## 3.3 (versionCode 24) — customer report, car history, safer erase
- Settings → Shop details (LS 'shop': name, phone, address); default name "999 AUTO PARTS & SERVICE".
- Car history: every Diagnostic scan saves a visit (LS 'visits', max 400) keyed by VIN, or by the car name when the car sends no VIN.
  A visit = first scan's codes per module (mods), erase result (erased.left = codes that came back right away), a later re-scan (after),
  mileage (PID A6 if the car supports it, or typed in the report sheet), plate, customer, notes. A new connection starts a new visit.
  "Came back": codes in this visit that were erased at the previous visit of the same car. Car tab → Car history → car → visits.
- Customer report: Diagnostic page "Customer report (PDF)" or a visit's "Customer report". Sheet: mileage, plate, customer, notes, language EN/GEO.
  Drawn on canvas (A4, 1240×1754) with the phone's fonts, then packed as JPEG pages into a small PDF (pdfFromCanvases, no library).
  Android: Native.shareBin(name, base64, mime, view) saves to cache/share and opens the share sheet (Send PDF) or a viewer (Open / Print).
  ShareProvider.getType now answers by extension (.pdf → application/pdf).
- Erase guard: battery limit raised from 11.8 V to 12.0 V.

## 3.4 (versionCode 25) — Service page: shop tools, read-only checks, service record
- Service page = brand card, Shop (customer report, service record, car history, shop details), Checks, Reset & adaptation (honest "Not yet" list), Clear all codes.
- visitCur(): the visit of this connection, created on first use, so checks and service records work without a full scan. checkSave(name, data) stores results in visit.checks.
- Checks (read only, results go on the PDF and in car history; texts from chkText(name, data, lang) in EN/GEO):
  - bt Battery & charging: ATRV at rest (refuses if rpm > 50), min while cranking (polls ATRV, needs a dip > 0.6 V), idle charging, charging with load. Hybrids: rest + READY (DC-DC).
    Limits: rest 12.6/12.4/12.2, crank 10.0/9.6, charge 13.8–14.9 (13.2 low), load 13.2.
  - mf Misfire: OBD mode 06 (CAN only). 06A0 bitmap → MIDs A2–AD = cylinders 1–12; TID 0C = this/last drive count, 0B = average. A cylinder is flagged at ≥5 and ≥3×(median+1).
  - ft Fuel mixture: PIDs 06–09 averaged 15 s at idle, then 15 s at ~2500 rpm. Total trim per bank: ±10% OK, ±20% attention, beyond = problem. Lean at idle only → air leak.
  - rd Inspection readiness: PID 01 monitors, MIL, distance since clear (31).
- Service record: SR_ITEMS checklist, oil, other work, next service in km / months (next km = mileage + interval). srText() for screen and PDF.
- Reset & adaptation functions are NOT implemented on purpose (they write to the car and differ per make). Add them one by one, only from verified per-car data.
- Simulator: 7E8 answers mode 06 (4 cylinders, cylinder 3 misfires).
- 3.4 also: "Ask in the Claude app" in the AI Mechanic sheet (big card when no API key, small button otherwise). Native.askClaude(text) sends
  ACTION_SEND text to package com.anthropic.claude (falls back to the share sheet, emits 'claudeMissing'). The text is a mechanic question
  plus aiContext() (car, VIN, module, code, status, freeze frame, other codes). Uses the owner's own Claude plan, so no API key is needed.
  A Claude Pro subscription cannot be used by the app itself: only an API key can, so no login or session reuse.

## 3.5 (versionCode 26)
- At the owner's request, every battery-voltage restriction is removed:
  - erase: no block below 12.0 V and no "system may be running" question above 13.4 V (eraseGuard keeps only the engine-running / PIN check);
  - VW coding write: no 12.5 V minimum and no 15.2 V maximum (vwCodingGuard keeps engine-off and the fresh-read / read-back checks);
  - connect screen: no "battery low, results may be unreliable" note.
- Battery voltage is still read, logged and shown; the Service battery test still reports a weak battery as a result.

## 3.6 (versionCode 27) — from the first real VW log (2012 Passat CC, STN1151-based BLE adapter)
- Long answers from VW modules stopped after the first frame (e.g. part number "3C8" instead of the full number). Cause: 714 answers on 77E,
  and the adapter's automatic flow control goes to the wrong ID. elm.req now notices a cut-short answer on an 11-bit physical header,
  sends flow control to that header (ATFCSH/ATFCSD300000/ATFCSM1), asks again, and keeps doing it for that header (elm.fcNeed).
  setHeader switches it off (ATFCSM0) for other headers. Skipped in Toyota extended mode and when the adapter has no ATFCSH.
- 7F xx 21 (module busy) is asked once more after 300 ms. NRC numbers in logs are now shown as hex (0x21 was printed as "33").
- Log app TP2.0 check: no module answered the channel setup on the CC. It now tries 3 ways per address: as before; with ATCRA 2xx and
  a 1 s timeout; and on STN chips with STPX. The log says which way answered.
- Car in that log: engine 06J906027FD (KWP/TP2.0, no UDS answer), gearbox 02E300062C; UDS modules found: 17 cluster, 08 climate, 16 steering
  column, 65 tyre pressure, two door modules, 77 phone. 09/19/03/15/44 did not answer UDS: TP2.0 is needed there.

## 3.7 (versionCode 28)
- Live misfire view (Service → Checks → Misfire → Live): re-reads the OBD mode 06 misfire counters (MIDs A2–AD, TID 0C) every ~2.5 s
  while the sheet is open, plus rpm. Big number = misfires added since Live started; small = the engine's count for this drive.
  A counter that drops (engine started a new drive cycle) is carried over, not lost. Flags a cylinder that adds 3+ and 3× the median.
  Stops on Stop, closing the sheet, another check, disconnect. Read-only. Saves the last reading as the misfire check result.
- mfRead()/mfBars() shared by the snapshot and the live view. Simulator: cylinder 3 keeps adding misfires (16-bit counter encoded properly).
- From the second CC log (LOG 3.6): the flow-control fix works (full part numbers: 17 = 3C8920970Q, 08 = 7N0907426L, 16 = 3C5953501BG,
  65 = 3AA907273B, doors 3C8959701/702, 77 = 7P6035730C). TP2.0: no reply to any of the 3 ways; the adapter answers "?" to STPX,
  so its STN command set is closed (Carista EVO firmware). VAG_MOD names added for 70B/74A/74B/76B (seen in F197). The "09 did not
  answer" text now says TP2.0 on 2006–2014 VWs instead of only "unlock the doors".

## 3.8 (versionCode 29)
- Connected home is now ONE FIXED WINDOW with no scrolling (user asked; called the up/down scroll unprofessional). body.home.hconn
  (toggled in setPhase when phase==='connected') makes main a 100dvh flex column (overflow hidden, padding 6/14/84); #p-home and #hConn
  become flex columns; the car card is smaller (svg max 108px), the "What do you want to do?" heading is hidden, the 4 action rows are
  centred (rows flex:1), Disconnect is pinned at the bottom and the version line sits under it. Tested 360x640 / 375x667 / 360x760 / 412x915:
  bodyScroll 0, all rows and Disconnect above the tab bar.
- #hConn display switched from 'block' to 'flex' in setPhase so the inline style doesn't override the flex layout.
- Removed a stray always-visible DTC counter (#cntDtc) from the home screen (body.home #cntDtc{display:none}); the real badge is #cntMod on the Diagnostic row.
- Also fixes the adapter app's "VW TP2.0: YES" → "not tested / possible" (from the Carista EVO report, which showed a false YES).

## 3.9 (versionCode 30)
- Extended the one-window fix to the WHOLE home page (user's video showed the Connect/disconnected screen still scrolling). body.home main is now the
  100dvh flex column for every phase; body.home .hcenter overrides its min-height:calc(100vh-60px) and fills with flex:1 (centred); padding-bottom
  is 84px only when the tab bar shows (body.home.tabs), 12px otherwise (connecting state). Connect, Connecting and connected home all have no scroll.
  Tested idle + connecting at 360x640 / 375x667 / 412x915: scroll 0.
- Georgian Connect button (დაკავშირება) was wider than the circle; html[lang="ka"] .bigcircle now uses 20px, no letter-spacing, so it fits.

## 4.0 (versionCode 31)
- Home title renamed from "999 Auto" to "999 Diagnostic" (user request). Georgian shows "999 დიაგნოსტიკა" automatically, since EN2KA already
- Home footer trimmed to just "Version X" (user request); the OBDb CC BY-SA 4.0 attribution moved to Settings → About (license still credited in-app).
  maps Diagnostic→დიაგნოსტიკა. Only the home .appname (line ~742) changed; the inner-page header still reads "999 AUTO OBD" and the Android
  launcher label is unchanged.

## 4.1 (versionCode 32)
- Connect screen: the rotating arc is replaced by a white car drifting around the ring (glowing trail + tyre smoke).
- Drift pose: nose angled into the circle (rotate 22-28deg, keyframe `cardrift`; `drift` is the #bgfx dot-grid keyframe, don't reuse the name).
- Trail = two tyre marks from the rear wheels (conic fade masked to two thin rings, r~121 and ~144px), not a glowing line.
- The car is a real top-down photo supplied by the owner, cut out and repainted white (embedded as a small WebP, ~9 KB). Only on the main app's Connect hero (#hDisc); LOG/ADAPTER keep the old arc.

## 4.2 (versionCode 33)
- Car drift slowed (owner: too fast): one lap 2.6s -> 5s (car and tyre marks share the same duration), drift wobble 1.6s -> 2.2s.

## 4.3 (versionCode 34)
- Service page: an icon badge (SVI icons, svIco()) before every row: brand functions (4th field in SV_BRAND), Shop, Checks, Reset & adaptation; checks tint green/yellow/red by result; bin icon on Clear all codes; .svb rows now have a light-theme style.

## 4.3 (continued): live hybrid battery
- Battery page (#p-batt): `#hbBtns` holds Live / Stop live and Read again. `showBattery()` reads once, then starts `hvLiveStart()` on its own.
- `hvL` state: `on`, `run` (token: a new start or a new read stops the old loop), `t0`, `reads`, `miss`, `dip` (per cell: furthest below the read's average, with the current at that moment), `cur` / `pv` / `cv` (session min/max), `soc0`.
- The loop runs while the battery page is open, connected, and on the same connection epoch. About 1.5 s per cycle. After 4 reads in a row with no answer, it stops. At the end it calls `obdBus()`.
- `toyotaBattery(fixG)` re-reads only the generation that answered first (`res.g`). The PID 5B SOC fallback is read live only if the first read needed it (`res.socPid`).
- `hvPaint()` builds `hvHtml(res, {live, lo, hi, box})` and keeps the old `.hvbars` / `.hvir` nodes, so heights and widths animate with a CSS transition. `.hvb.live *{animation:none}`. The bar scale is fixed to the session's min/max, so it doesn't jump.
- `hvBox()`: the session panel (current range, pack voltage range, SOC change, the cell furthest below the average). It gives a verdict only after 3+ reads and when the current swing is at least 8 A (cells) or 6 A (blocks).
- When the live current is ≥15 A, the verdict box adds a note that spread under load is always bigger.
- In `hvHtml`, the local Georgian word variable is `LKw`, so `LK()` stays the bilingual helper.
- SIM: `load()` = sin²(t/3) half the time. Honda: all cells −42 mV·L; A41 −30 mV at rest and −125 mV·L more; current −5…+57 A. Toyota: blocks −0.32·L; block 8 −0.5·L more; current +52·L.

## 4.3 (continued): battery graph page
- Tapping the bars (or "Tap the graph to open it bigger") on the battery page opens `#p-hvg`: `hvGraph()`. Back (button or Android back) returns to the battery page.
- The chart has a fixed voltage scale on the left (`#hvgY`, 5 ticks, the session range from `hvgRange`), horizontal grid lines, and the cell or block number under every bar.
- Tap zoom: `hvG.z` goes 0 → 1 → 2 → 3, and the 4th tap goes back to 0. Factors from `HVG_Z(n)`: [1, 2.4, 4, 6.5] for more than 30 cells, [1, 1.8, 2.8, 4.2] otherwise. The tapped bar stays under the finger (scrollLeft).
- Numbers turn vertical below a 15 px pitch. At normal size with 72 cells, only every Nth number fits; from zoom 1 every number shows. Voltage values sit above the bars from a 13.5 px pitch.
- Live keeps running on the graph page: `hvPaint` → `hvgUpdate`, heights glide. `--h` is unitless here (it is used in calc).

## 4.3 (continued): Car X-Ray
- Diagnostic page → "Car X-Ray" button → `#p-xray` (`openXray()`). It shows only real scan results from `modules`. With no modules yet and a connection, it starts `diagnoseAll()`.
- `xrKind(m)` sorts modules: Honda by `HONDA_ICON`, others by name rules (door, seat, tyre, park, light, boot, roof, media, battery, hybrid control, airbag, brakes, steering, gearbox, engine, dashboard, display, radar, camera, gateway, keys, climate, body). `XR_SLOT` holds the typical positions (% of the car box, nose up). Same-kind modules fill the next slot; extras use the `other` pool. Positions are typical, not measured per car.
- Hooks: `renderModules()` and `setProg()` call `xrRender()`; `state.xrProg` holds the scan %.
- During a scan `#xrTilt.scan` tilts the car 32° (hologram look), the beam follows the progress, and the wire to the module being read animates (dash flow). When the scan ends, the car lays flat with a final light sweep (`.fin`) and a haptic. The phone's tilt (deviceorientation) or the mouse adds small parallax.
- Faults: dots pulse red, with labels in left/right columns and leader lines (SVG in the plane). Tapping a dot or label → `xrFocus(i)`: zooms the plane ×2.1 onto the dot and opens a bottom sheet with codes, `aiOpen` per code and Erase (`modClear`). Back / Android back → `xrUnfocus()`, then back to the Diagnostic list.
- Hybrid (`carHybrid()`): HV pack grid. If the battery was read (`lastHv`), cells are coloured by real voltage (weak = red, pulsing). Tapping the pack opens the battery page. Other cars: a 12 V battery box in the engine bay with `car.volt` (no colour judgement; the user wants no voltage limits). Tapping it runs `svBattTest()`.
- The car image is the user's white car photo cut-out, rotated nose up (360x826 webp, base64).

## 4.3 (continued): 3D Car X-Ray
- The X-Ray page now uses a real 3D car (WebGL, three.js 0.170) when WebGL works; otherwise the 2D drawing stays.
- Files in `app/assets/x3d/`, loaded lazily by `x3init()` the first time the page opens:
  - `x3dlib.js`: three.js + GLTFLoader + OrbitControls + bloom, bundled as an IIFE with esbuild (file:// can't load ES modules). Exposes `window.X3D` with `xMat()` (fresnel X-ray shader: rim glow, scanlines, scan band on z).
  - `carglb.js`: `window.CAR_GLB` = base64 GLB (file:// can't fetch()). Model: "Car Concept" by Eric Chadwick, © 2024 Darmstadt Graphics Group GmbH, CC BY 4.0, Khronos glTF Sample Assets, based on a public-domain model by Unity Fan. Textures and the License/Emblem (logo) meshes removed, simplified. Credited in Settings → About; keep the credit.
  - `xview.js`: `window.XView` (mount / set(items, scan, opt) / focus / unfocus / view / start / stop / resize / onTap / onChipTap).
  - `x3d.css`: dots, labels, lines, battery chip.
- Model axes: +Z front, +X the car's LEFT, +Y up. It is a concept car (central steering wheel), not the customer's car. Module positions are typical places for that kind of module (anchor table `A` in xview.js), not measured per car.
- A fault whose text names a wheel ("left front …") is pinned to that wheel (`x3wheel()`).
- Hybrid: HV pack under the rear seat with the cell colours from the last battery read; chip opens the battery page. Others: 12 V box in the engine bay with the measured voltage (no colour judgement); chip runs the 12 V test.
- Rendering stops when the page is left (`showPage`) or the app is hidden.
- Source of the bundle and the GLB optimiser lived in the session scratchpad (m3d/src/x3d.js, m3d/opt.mjs).

## 4.3 (continued): 3D X-ray smoothness fix + live ABS wheel speeds
- The user said the 3D X-ray was buggy while moving it: the screen flickered and the labels jumped around. Fixes in x3d/:
  - The post-processing target now has 4x MSAA (`WebGLRenderTarget` with `samples`); before, edges had no antialiasing at all behind the bloom pass and shimmered. Half-float only when the GPU can render to it, else 8-bit. Pixel ratio capped at 1.5.
  - World-space scanlines removed from the shader (moiré while turning). No backdrop-filter or SVG drop-shadow on moving overlay elements (a second wide line gives the glow).
  - Labels: fixed rows above the car (row = place in the list), slide sideways only, smoothed, pushed apart within a row and never swapping. Measured while dragging: about 1 px per frame on average against about 17 before; the biggest jump fell from 246 px to 20.
  - The overlay is keyed by module id (no innerHTML rebuild on each update). The HV pack is rebuilt only when cells change, and old geometry is disposed.
  - The camera view offset leaves room for the label rows.
- Live wheel speeds: page `#p-whl` (`openWheels(from)`); Service → Checks → "ABS wheel speeds (live)", and a button in the X-ray sheet for brake modules. `WH_DEF` comes from OBDb (CC BY-SA 4.0):
  - Toyota: 7D2 22 1075 (2016+), 7B0 21 03, 7B1 22 1003.
  - VW: 713 22 1800–1803 (MQB), 70F 22 2B1B–2B1E (PQ).
  - Dacia/Renault Duster: 748 22 3006 (wheel rpm ×10).
  The app probes the definitions in order and uses the first that answers. A refresh takes about 0.35 s plus the bus time.
  Each wheel is compared with the median of the four, only above 5 km/h: matches / ± difference / "0 while the others turn".
- Honda has no public wheel-speed data, so the page says so honestly; Suzuki 2000 ABS isn't on OBD. "Try every known request" probes all definitions.
- Demo: Toyota FL drops to 0 for ~2.5 s every 9 s (matches its C0035); VW all fine.
- Real-car status: not tested on a real car yet. The user's 2012 CC ABS (03) gave no UDS answer in the log (TP2.0), so it probably can't be read with this adapter.
- 4.3: at the owner's request, NO engine-running restriction on erasing codes or VW coding writes. The erase PIN override was removed with it. The engine speed and voltage are only logged. Coding writes keep the backup, the fresh read equal to the screen, the read-back check and Restore. If a module itself refuses (NRC 0x22), the app says so; some modules only accept writes with the engine off. Don't add the engine restriction back.

## 4.4: BMW (about 2008–2022) over Bluetooth (D-CAN) and the ENET cable
- Brand `bmw` from the VIN (WBA, WBS, WBX, WBY, WB1–WB8, 4US, 5UX, 5UM, 5YM, 3AV, X4X, LBV, NC0). MINI is not included.
- D-CAN over a Bluetooth ELM/STN adapter: extended addressing. Requests go out on 6F1 with the module address as the first byte; answers come back on 600 + address with F1 first. `extOn(ea, 'bmw')` sets ATCAF0, ATFCSH6F1, ATFCSM1, ATCF600, ATCM700 and ATFCSD<ea>300000 (the same approach as ediabaslib's ELM interface). `extOn(ea)` without a kind is still the Toyota 750/758 gateway. `elm.extKind` tracks which one is set. Single-frame requests only (≤ 6 bytes), which covers reads, DTCs and clearing.
- ENET cable: `Enet.java` (HSFZ, from ediabaslib EdInterfaceEnet.cs).
  - Discovery: UDP `00 00 00 00 00 11` to port 6811 (255.255.255.255, 169.254.255.255 and each interface's broadcast address). The answer holds DIAGADR, BMWMAC and BMWVIN.
  - TCP 6801 with TCP_NODELAY. Frame = 4-byte length + 2-byte control + payload. 0x0001 diagnostic data [src F4, dst, UDS…]; 0x0002 acknowledge (ignored); 0x0012 alive check → answer 0x0013 [00 F4]; 0x0040–0x004F / 0x00FF gateway errors → "enetErr".
  - When Android has a plain Ethernet `Network` (Android 5–10 with a static IP), the sockets are bound to it; with Ethernet tethering, normal routing is used.
  - Bridge: enetInfo, enetDiscover(ms), enetConnect(ip), enetSend(dst, hex), enetOpen, openTetherSettings. Events: enetFound, enetScanDone, enetRx, enetErr, enetLog, plus the usual connected / disconnected / connectFailed. ACCESS_NETWORK_STATE permission added.
- `ENX` (JS) stands in for an ELM327 when `state.mode === 'enet'` (`TX()`), so every screen works unchanged.
  - 6F1 frames go to that module address; 7DF and 7E0 go to the engine computer (12); 7E1 goes to the gearbox (18).
  - Answers are turned back into ELM-style CAN lines (ISO-TP split). 7F xx 78 waits up to 8 s for the real answer.
  - ATRV reads OBD PID 42 from the DME.
  - If the DME does not answer OBD-II over ENET, init still continues, and the VIN from the discovery answer is used.
- Home screen: "Bluetooth | ENET cable" switch (`LS link`, `setLink` / `paintLink`). Connect with ENET opens `enetFlow()`: it searches, lists the cars found (VIN · IP), takes a manual IP, and has setup help (Android 11+ Ethernet tethering; Android 5–10 static IP 169.254.250.250 / 255.255.0.0, gateway and DNS 0.0.0.0).
- Features:
  - Module scan (`bmwScan`): a list of known addresses, then 00–EF on a deep scan. Any 50 or 7F answer to 10 01 counts as a module. ID via 22 F197 / F187 / F18A / F195. DTCs via 19 02, with KWP 18 02 FF FF as a fallback.
  - BMW codes are shown as BMW hex (6 digits for UDS, 4 for KWP) with an honest "description not in the app" text.
  - Clear: 14 FF FF FF, or 14 FF FF for KWP. No engine restriction.
  - Mileage: KOMBI 60 22 D10D, DME 12 22 558E, EGS 18 22 DA23 (×8), module 40 22 1700, plus OBD A6.
  - Wheel speeds: DSC 29 22 DBE4 (signed /100), with 29 21 01 for the E-series.
  - Live data: 733 OBDb BMW signals (only those OBDb has not marked debug; little-endian and enum signals left out). Same-name variants are labelled "variant N". Picker items are "B:<addr>:<req>:<i>", with a search field. "Tyre pressures (live)" is a preset.
  - BMW coding: shows "not yet".
- Data: OBDb BMW signalsets, CC BY-SA 4.0 (About updated).
- Demo (browser only): "999 DEMO · BMW" (F30 330i 2018, invented, VIN WBA8E9C50JK000999) on D-CAN, plus a simulated car in the ENET flow. The FL wheel drops to 0 like the Toyota demo.
- Tests: both demo paths, EN and KA (scan, mileage, wheels, live, picker, clear), and the earlier regressions.
  - `Enet.java` ran on the desktop JVM, with Android stubs, against a Python fake gateway. Checked: discovery VIN/MAC, alive check answer, request framing, 78 pending passed through, error 0x43.
  - Not tested on a real BMW yet.

## 4.5 (versionCode 36) — Nissan Leaf 2013–2018 EV battery
Includes everything from 4.4 (BMW + ENET, never published on its own).
- Nissan brand added (`BRAND_WMI` JN1/1N4/SJN/5N1…, `BRAND_NAME.nissan`, `brandFromMake`). Leaf detection `isLeaf()`: probe result (`car.leaf`), VIN (`leafVin`: AZ0/AZ1/BZ0/BZ1/ZE0/ZE1 in positions 4–10), or Nissan + model "Leaf".
- The Leaf answers no OBD-II (it is an EV). `initCar` now asks the battery computer (`leafProbe`: ATSP6, 79B `21 01`) when 0100 gets no answer, reads the VIN from the VCM (797 `21 81`) and continues. This also fixes 999 AUTO LOG, which stopped at "car is not responding" on a Leaf.
- Leaf modules for the scan (`LEAF_MOD`, `brandMap11`): 79B LBC, 797 VCM, 743 cluster, 740 ABS, 758 TPMS.
- Battery computer (LBC) 79B → 7BB, service 21 (`leafRead`, raw answers logged as `LEAF …` lines):
  - 01: pack V (bytes 18–19 /100), 12 V (20–21 mV), insulation kΩ (22–23), AZE0/ZE0: Hx 26–27 /100, SOC 29–31 /10000, Ah 32–35 /10000; ZE1: SOC 31–33, Ah 35–37. Raw LBC current (0–3, /1024 assumed) only logged.
  - 02: 96 cell-pair voltages (mV), pack V at 192–193. 04: 3–4 sensors (2 bytes raw + 1 byte °C). 06: balancing shunts, 1 bit per cell, LSB first (Battery-Emulator layout, not yet confirmed here).
  - 61: Hx (0–1, ZE1), SOH (2–3 /100), bars (4), ZE1 capacity (12–15 /10000). 62: L1/L2 and quick-charge counts. 83 part no., 84 serial. DTCs 19 02 0E (then FF).
  - VCM 797 → 79A, 22: 1248 HV current (signed /2 A), 1103 12 V (/12.5), 1203 QC count, 1205 L1/L2 count. Cluster 743 22 0E01 odometer (2018+, also in `ODO_SRC.nissan`).
  - Sources: OBDb Nissan-Leaf (CC BY-SA 4.0), cross-checked with OVMS vehicle_nissanleaf and Battery-Emulator. NOT yet checked on a real Leaf: the first real log decides.
- Analysis (`leafAnalyse`): each cell against the median: ≤ −50 mV weak (bad), ≤ −25 low, ≤ −15 watch, ≥ +25 high; limits widen under load (> 10 A). SOH (LBC, or Ah ÷ new-pack Ah, pack size guessed from VIN/Ah and changeable per VIN, `LS leafPack`), estimated bars, Hx, temperatures, insulation, 12 V, DTCs. Module number estimated: 24/30 kWh = cell ÷ 2 (48 modules), 40 kWh = cell ÷ 4.
- Live load test (`leafLiveStart`): cells + VCM current every ~1.5–2.5 s, keeps the calmest and the hardest stable read; per cell (V_rest − V_load) ÷ ΔI = resistance of that cell pair in mΩ; flags ×1.5 and +15 mV (bad), ×1.25 and +8 mV (watch). Needs ΔI ≥ 20 A.
- New page `p-leaf` (Service → Nissan service functions, and Service → Checks "Leaf EV battery"): verdict, 8 tiles, 96-cell map (tap a cell), problem cells with module, stats, temperatures, charges, part/serial, LBC codes, Ask AI, "Share battery report" (text file with all decoded values + raw hex). Cell graph reuses `p-hvg`. Result saved as visit check `lf` (customer PDF + car history).
- Misfire / fuel-trim checks hidden for the Leaf.
- 999 AUTO LOG: the "hv" step reads the Leaf battery (full read + 6 quick re-reads with current) and writes every raw answer to the log.
- Demo (browser only): "999 DEMO · Nissan Leaf" (2015 SV, 24 kWh, invented, VIN 1N4AZ0CP2FC000999): cell 23 low at rest, cell 57 high resistance under load, cell 71 high and balancing.

## 4.6 (versionCode 37) — Leaf cell map shows volts
- Each square of the Leaf cell map now shows: cell number, its voltage in V (3 decimals) and mV against the middle cell.
- During the live load test the voltages update in place on every read (a short blue flash when a value changes); the header says "LIVE". The min/middle/avg/max/σ line also updates live (lfStHtml, #lfSt).
- Header text: lfMapHd() (also refreshed from hvHead so it drops "LIVE" when the test stops).
- (still 4.6) From the first real Leaf log (2017 car, OBDLink LX):
  - LBC answered group 01 with 51 bytes (ZE1 type) in a 2017 car → o.swap (VIN year ≤ 2017 + ZE1 LBC): "battery replaced/upgraded" line; pack size from Ah (92 Ah → 40 kWh), SOH 79.8 % from group 61 matched Ah/115. Cell sum = pack V exactly, so group 02 decode is right.
  - Hx on ZE1-type LBC is info only (not in the verdict).
  - Group 06 can be a held list (55 55 55…, 47 cells): >24 flagged → o.shuntHold, no dots, info line.
  - Module averages (A.mods, module map #lfMods). Module gap ≥60 mV → pack imbalance line (≥150 bad); then cells are judged against the other cells of their module (ZE1) or ±4 neighbours, and "high" is not flagged.
  - VCM 22 1248 answered FFFF on that car → current from LBC group 01 (s32/1024, scale unconfirmed; o.curSrc 'lbc').
  - Live test also reads 2101 every cycle: "Charge % / range jumping" check (leafJump): LBC SOC at rest vs under load (≥30 A), lowest cell sag. Report includes module averages and the live series.
  - Nissan modules: 10 01 / 10 03 refused (NRC 12). elm.fcAll: flow control always to the module header (answers on request+0x20; HVAC 744 code list was cut short). Retry after a cut-short answer waits 1.1 s. 10 C0 used as the Nissan session for code read retry and erase. A cut-short 59 answer is "answer cut short", never "no codes".
  - LEAF_MOD names: 744 HVAC, 745 BCM (OVMS), 752 airbag (likely), 742 EPS (likely).
  - Wheel speeds for Nissan: ABS 740 10 C0 then 22 1102–1105 (OBDb, 1 byte km/h), fallback without session. Not confirmed on the car yet.
  - 999 AUTO LOG: samples include LBC SOC; module summary says NOT READABLE instead of "none".

## 4.7 (versionCode 38) — Leaf battery screen layout
- User said the Leaf page was messy and wanted the pack voltage bigger on top, plus the kWh in the battery now.
- Order: hero (pack voltage 48px, cell range) → energy now (lfEnergy: Ah × SOC × 360 V nominal, estimate) + SOH with bar → verdict card (short title before ':' per finding, tap to open the rest; 'na' lines as small notes; 'info' level = blue dot, used for the battery-swap line) → 8 tiles (charge, Ah, bars, Hx, current, spread, temp max, 12 V) → live panel → module map → cell map (with an imbalance the number is mV vs its own module, lfDv, so colour and number agree) → min/middle/max/σ boxes → compact "cells to look at" rows (8, "Show all").
- Live: pack voltage, range line, kWh, charge and tiles update in place.
- Pack top view (lfPackHtml / leafSections / leafSec): 3 physical sections by cell number — rear stack cells 1–48 (module 1 on the passenger side), front left (driver, LHD) 49–72, front right 73–96. Source: Nissan service manual order as cited on mynissanleaf.com (24 kWh); assumed the same for 40 kWh (not confirmed). The first real Leaf log's imbalance breaks exactly at 48/49 and 72/73, which supports it. A section ≥40 mV off the other two gives a "Problem section" finding (≥100 bad).
- Physical top view (lfPackHtml): each module drawn where it sits. 24/30 kWh: rear stack 24 upright modules, M1 passenger side … M24 driver side (Qnovo teardown + service-manual numbering as cited by owners); front stacks 12 flat modules each drawn as 3 piles of 4 (M25–28 under the rear driver footwell, then M29–32, M33–36 forward; passenger side M37–40 front … M45–48 rear) — pile positions inferred, not confirmed. 40 kWh: 12 rear + 6 per side ASSUMED (Nissan only states 24 modules with separate side/rear stack part numbers). leafMod(m) shows the module's cells and highlights them in the cell map.

## 4.8 (versionCode 39) — held until "send update"
- Leaf: top big number = whole-battery cell difference in mV (highest − lowest cell, like LeafSpy; amber ≥60, red ≥150), highest/lowest cell under it; pack V moved to a tile. Same mV pill (with pack V, kWh) stays at the top centre once the big number scrolls away; live-updated; tap to scroll up.
- Leaf 40 kWh top view now follows a real pack photo: 12 upright modules in the rear stack, and 4 flat stacks of 3 modules (2 per side, front + back). Series order inside the stacks is still assumed (left: M13–15 back, M16–18 front; right: M19–21 front, M22–24 back).

## 4.9 (versionCode 40)
- Leaf: each pack section (front left, front right, rear) opens its own window (page p-lfsec): section highest − lowest cell mV, average vs pack, highest/lowest cell, then each module in its physical order with its cells (live voltage + mV). Tabs switch sections; live test keeps running there; back returns to the pack view.
- Connect: the adapter list no longer re-renders/re-sorts on every BLE advert (taps were lost or hit another row). Stable order, in-place RSSI updates, no re-render while a finger is on the list, double-tap guard.
- Android: BLE scan/discovery stopped before connecting (Classic and BLE); one automatic BLE retry (status 133); only one Classic connect at a time (a 2nd tap opened a 2nd RFCOMM socket to the same adapter, e.g. OBDLink LX, and both failed).

## 5.0 (versionCode 41) — held until "send update"
- Connecting screen (before the adapter link opens) had no buttons and hid the tab bar, so a silent adapter left the user stuck. Now: Cancel button (#connCancelRow) while connecting and not yet linked; 45 s timeout → back to Connect with a message.
- Android Classic connect is cancellable: Cancel/disconnect closes the pending RFCOMM socket at once (pendingSock); requests run one at a time (classicLock + classicGen), a newer request stops the older one instead of opening a 2nd socket.
- BUG FIX (the user's phone after a real Leaf scan): udsReadDtc's "answer cut short" result (added in 4.6) had no `list`, so `m.dtcs.list.length` threw in updateCounters/renderModules. That broke boot before setPhase('idle') (no tab bar) and connectDev before Native.connect (tapping the adapter did nothing). Fixed: result has list: []; saved modules are repaired on load; counters guarded; boot steps run one by one in try/catch; connectDev reaches the adapter even if a screen update fails; state.phase starts as 'idle'.

## 5.1 (versionCode 42) — held until "send update"
- Leaf Hx: raw / 102.4 everywhere (group 1 bytes 28–29 on ZE1, 26–27 on older, group 61 bytes 0–1). The real 40 kWh car gives 0x0EBC → 36.84%, same as LeafSpy (was 37.72% from group 61 / 100). AZE0/ZE0 now also /102.4 (not yet checked on a real older car).
- Leaf pack layout now from Nissan's service manual pages the user sent (2013 24 kWh: wiring diagram + Fig. 10 module layout; 2018+ 40 kWh: wiring diagram, MD/cell table, module layout). Cells 1–48 rear (MD1 passenger side), 49–72 front LH, 73–96 front RH — as before. Front sides corrected: 24 kWh = 4-high block of 8 at the front + 2-high block of 4 behind; 40 kWh = 2-high block of 4 at the front (LH MD17/16, MD18/15; RH MD20/21, MD19/22) + MD13, MD14 / MD24, MD23 behind. Kept a "Change ›" option (LS lfLay: lr = swap front sides, rr = rear module 1 on driver side, fb = swap front/back stacks); sections, top view and section windows follow it.
- Checked by search (Dec 20): Nissan 2016 press kit: 30 kWh = 24 modules × 8 cells → leafModule groups 4 cell pairs per module when kwh ≥ 30 (lfBigMods); 30 kWh places inside the front sides follow the 40 kWh layout (not confirmed). Front vs back of the front sides confirmed: summet.com 2013 teardown ("2-high packs of 4 … 4-high packs of 8", "near the front of the battery is the main contactors") + Nissan sketch (tall block beside J/B) + the user's pack photo (contactor box at the top = front). Note: Nissan's 2018 dismantling guide says 48 modules; the 2018 service manual says 24 (manual used).

### 5.1 (held) additions: Gids and the charging screen
- Gids like LeafSpy: the adapter listens (ATMA, filter ATCRA 5B3) for the vehicle computer's 0x5B3 broadcast; gids = ((b4&3)<<8)|b5, 1 Gid = 77.5 Wh.
  Sent only in READY (0 / absent otherwise, LeafSpy too). Source: leaf-dash (checked on an AZE0 next to LeafSpy). Fallback: estimate Ah × SOC × 360 V, labelled.
  elm.mon(id, ms): the stop key goes out only while that listen is still the waiting one, never at the prompt. Read in leafRead, every 8th live read, every 6th charging read.
- Charging page p-lfchg (button "⚡ Charging" on the Leaf page): VCM 1234 plug, 114E mode (0 none, 1 AC L1, 2 AC L2, 3 DC), 1236 OBC output ×100 W
  (OBDb Nissan-Leaf + leaf-dash; = LeafSpy's Plug State / Charge Mode / OBC Out Pwr; not yet checked on our Leaf).
  Power into battery = pack V × LBC current bytes 6-9 /1024 (+ = into battery; real car parked −0.7 A). Energy added = integrated; per-cell rise since start, fastest/slowest, spread trend, balancing.
- Swap note: dash bars come from the CAN bridge. Bars reset NOT added: no verified LBC command, and writing 12 bars is not a measurement.
- Recorder (home screen under Bluetooth/ENET + Service › Tools, page p-rec; connects first if needed): ATMA listen only (ATCSM1 silent, ATCF700/ATCM700), lines with time, share as text. Never replayed.
  For decoding what Launch/Autel send (user asked about a bars reset; only to be added if it is a plain documented routine with no security key and real re-measurement).

### 5.2 (held)
- Car history removed (user request): car tab and Service row gone; visits from older versions cleared at start; only the current visit is kept (its report and service record still work). Recorder: "All CAN ids" option (default on for VW).
- Leaf energy use page p-lfpow (VCM 1146 motor x40 W, 1151 climate x250, 1152 aux x100, 121A speed /10; economy and range from this screen only). Leaf tyre pressures p-lftyre (listen 0x385, b2-5 FL FR RR RL /4 PSI) under ABS wheel speeds. Leaf rows in Service only while connected to a Leaf (lfOn()).

## Log-analysis methodology (agreed Dec 20) — how we decode a recorded function
User's framework: build a serious multi-brand tool, never crack/steal/bypass security credentials, but never abandon a function just because it *might* be gated — investigate before concluding.
For each recorded function, produce a report with these fields:
1. Transport & protocol: physical bus (CAN 11/29-bit, K-line), and protocol — UDS (ISO 14229), KWP2000 (ISO 14230), or OBD-II (ISO 15031). Addressing: request/response CAN ids, ISO-TP framing.
2. ECU: which module (by address/id) and its role.
3. Services & commands: each SID and sub-function in order. Key SIDs:
   - 0x22 ReadDataByIdentifier, 0x19 ReadDTC, 0x14 ClearDTC — reads/clears, almost never gated.
   - 0x10 DiagnosticSessionControl (0x03 extended, 0x02 programming), 0x3E TesterPresent — session setup.
   - 0x2E WriteDataByIdentifier, 0x31 RoutineControl (0x01 start), 0x27 SecurityAccess, 0x34-0x37 transfer, 0x28 CommunicationControl, 0x85 ControlDTCSetting.
4. Security required? Look for 0x27 (seed request sub-fn odd, send-key even) BEFORE the write/routine, and for a 0x7F <sid> 0x33 (securityAccessDenied) / 0x35 (invalidKey) negative response. No 0x27 and no 0x33 = the function ran unauthenticated → implementable.
5. Legitimate auth available? VW/Audi recent = SFD (needs VW online token / GeKo — we do NOT have it, so SFD-gated functions are out). Others: security-access only if the seed→key algorithm is officially documented/open; we never copy a key computed by another tool from a log (one seed/key pair reveals nothing and copying is the bypass).
6. Implementable without protected access? reads and any write/routine that completed with a positive response (0x6E / 0x71) and no 0x27 before it.
7-9. Implement the safe ones (plain command, positive response, re-measures where relevant); document the gated ones with the exact SID and the reason (needs 0x27 level N / SFD / immobilizer) and stop.
Principles kept in code review: don't invent commands (only ones seen in a real log or an OBDb/OVMS-documented DID); reads ≠ config writes; no safety-critical writes without validation (backup + read-back + Restore already in app); preserve raw logs (recorder shares the raw text, never a cleaned summary).

## 5.3 (versionCode 44) — Chevrolet / GM recognition
- Added 'chevrolet' brand: BRAND_WMI /^(1G1|2G1|3G1|6G1|9BG|KL1|KL8)/, BRAND_NAME, BRAND_MODELS (Cruze, Aveo, Spark, Lacetti, Captiva, Malibu, Orlando, Trax, Camaro).
- GM_MOD = {7E0 Engine/ECM, 7E1 Transmission/TCM} (ISO 15765-4 standard powertrain) hooked into brandMap11(). Other GM modules are still found by the existing 0x700–0x7F7 sweep; names left as raw id until confirmed on a real car.
- renderSvBrand: honest Chevrolet/GM note — full scan reads engine, transmission and any module on the standard protocol (codes + live data); GM body/chassis modules that use GMLAN (GMW3110) or the single-wire low-speed bus may not report yet; that part is being added.
- NOT done (deliberately, per the no-invented-commands rule): GMLAN service dialect ($1A ReadDataByIdentifier, $A9 ReadDiagnosticInformation). 2011 Cruze enhanced modules use GMW3110, not UDS $22/$19, so their DTCs likely won't read via the current UDS path. To add: need a recording/scan from a real Cruze (Launch/Autel via the recorder), then implement $A9 against verified data and verify each module's codes. Low-speed single-wire GMLAN (SAE J2411, pin 1) is not reachable on a pins-6/14 BT adapter.
- Verified: brand detection for 1G1/KL1 Cruze + all existing brands (no regression); boot smoke test 5 demo cars errs []; Chevrolet service screen renders note, CAN scan enabled.

## 5.4 (versionCode 45) — Deep read log (for support)
- New page p-dlog + home-screen button "Read this car for support" (blue dot, under "Record another tool"). deepLog() runs a READ-ONLY probe of the whole car with just our adapter (no second scanner needed) and saves a raw text log to share.
- What it does: generic OBD (0100/0101/0105/0120/0140/0902/03/07/0A on 7DF), then 11-bit module discovery (broadcast 1001 + 0x700–0x7F7 sweep), then per responding module a read-only probe battery: UDS 1001/1003/3E00/22F190/22F18C/22F194/22F195/1902FF and GMLAN candidates 1A90/1AB0/1AC1. Logs each as "<addr> | <req> (note) | <raw>".
- Purpose: on a GM/Chevrolet car this shows, from the real car, which modules answer and in which dialect (UDS 22/19 vs GMLAN 1A) — the exact input needed to add GMLAN DTC reading. Raw only; the app makes no claims from it.
- Strictly read-only: session control, tester present, ReadDataByIdentifier, ReadDTC. No 2E/3B writes, no 27 security, no 31 routines, no AE device control. Reuses udsSetup/elm.req/udsRestore; udsRestore() in finally.
- Wiring: TITLES.dlog; back-button chain (header + onBack) include p-dlog→dlogBack; iniEnter routes state.afterConn==='dlog'→dlogOpen after connect.
- Best-quality alternative still the recorder (listen-only) + Launch/Autel on the car for DTC ground truth; deep log is the standalone single-adapter path.
- Verified: dlog.js in demo (vag) → 7 modules found, 110 lines, raw responses logged, errs []; smoke45 5 cars errs [] (no regression).

## GM / Chevrolet Cruze — verified from a real deep-read log (2011 1.4, HS bus via Carista/STN1151)
Ground truth from one car (VIN kept out of notes). HS-CAN 11-bit 500k, pins 6/14.
- Responders on 0x700–0x7F7: powertrain 7E0 (ECM), 7E2, 7E3 (resp 7E8/7EA/7EB) + one module 7F1 (resp 7F9). NOTE: discovery also listed 7E8/7EA/7EB themselves — a bug: it added broadcast RESPONSE ids as modules; they return NO DATA when probed as a request header. Fix: drop 0x7E8–0x7EF and the (found+8) echoes from the probe list.
- PROTOCOL DIALECT (key finding):
  - Powertrain 7E0/7E2/7E3 = GMLAN GMW3110. UDS 0x22 ReadDataByIdentifier present but standard F1xx DIDs → NRC 0x31 (out of range). UDS 0x19 ReadDTC → NRC 0x11 (service not supported). GMLAN 0x1A ReadDataByIdentifier WORKS: 1A90 → positive 5A 90 + VIN; 1AB0 → 1 byte; 1AC1 → 4 bytes. 0x10 service present (1001 → 7F 10 12 subfn-not-supported; 1003 → positive 50).
  - 7F1 (resp 7F9) = UDS ISO 14229. 22F190 → positive 62 F190 + VIN. 0x1A → NRC 0x11 (not supported). Opposite dialect to powertrain. Identity TBD.
  - So the Cruze is mixed: GMLAN powertrain + at least one UDS module. GM DTCs on GMLAN modules need service 0xA9 (ReadDiagnosticInformation) — NOT probed yet; add to the logger next.
- ENGINE already fully readable via GENERIC OBD (no GM code needed): Mode 03 = 0 confirmed, MIL off; Mode 07 pending = P0301, P0480; Mode 0A permanent = P0171, P0480, P0301 (+ 7EB permanent P2635). GM uses a count byte after 43/47/4A then DTC pairs.
- NOT seen: ABS/EBCM, SRS/airbag, BCM, IPC. Either on the LS single-wire GMLAN bus (pin 1, unreachable on pins 6/14) OR on HS-GMLAN with 11-bit diagnostic ids OUTSIDE 0x700–0x7F7 (GM body/chassis often use lower ids). To find them without guessing: record a Launch/Autel full scan (Record another tool) to capture their exact request ids + services, then widen the logger sweep to those ids.

## 5.5 (versionCode 46) — deep-read log improvements for GM
From the first real Cruze log: powertrain = GMLAN (service 1A), not UDS; body/chassis modules not on 0x700–0x7F7. Three safe, read-only changes to the deep-read log:
- Discovery: map broadcast RESPONSE ids back to request ids; no longer lists 7E8–7EF echoes as modules.
- Per-module battery: added GMLAN DTC probes A98112 (A9 81 mask 12) and A9A1, so GM modules' DTC format is captured.
- New GM GMLAN body/chassis phase: probes candidate ids 0x241–0x24F (BCM 241, EBCM 243, radio 244, IPC 24C …; GMW3110, community-documented — NOT GM spec), response id = request+0x400, via ATCRA per id; sends 1A90/A98112/1AB0, logs raw, records any that answer. ATCRA cleared after.
- All read-only (1A/A9/22/19/10/3E). No writes, no security, no routines. IDs are probed and logged only; the app makes no claims from them.
- Verified: dlog demo (vag) 141 lines, GM phase logs "no response" cleanly, A9 probes logged, no echo modules, errs []; smoke45 5 cars errs [].
- Next input still best from a Launch/Autel recording for exact body-module ids + DTC format, but a 5.5 deep-read log alone should now reach GM body modules if they sit on the HS bus at 0x24x.

## 5.6 — Leaf battery graph + faster reads + AZE0 odometer
- **LeafSpy-style cell-voltage bar graph** (p-lfgraph): one bar per cell (odd=blue, even=red, weak=amber, lowest marked), voltage window zooms with ◀ ▶ buttons (LF_SCALES 100..1600 mV), spread shown big, min/avg/max + weak-cell list, updates live. Replaced the earlier time-series line chart (that was a misread of the request — the user wants the LeafSpy cell bars with a left/right scale, "left side V goes up and down").
- **Faster battery read**: leafRead now reads core first (221248 current, 2101 health, 2102 cells) and paints via an onCore callback after ~3 reads; temps/SOH/part/serial/12V+counters/Gids/DTCs/odometer fill in after. leafFull wires onCore (guards connEpoch + p-leaf active).
- **Faster live loop**: cycle target 1500→700 ms; Gids listen every 12th read (was 8th) so the 1.5 s broadcast listen stalls the loop less.
- **AZE0 (2013–2017) odometer**: added the cluster broadcast 0x5C5 (data bytes 1–3, big-endian 24-bit, in the dash's own unit). Verified against sethfischer/nissan-leaf-obd-manual (0x9BDC=39900). North-American-built VIN (^[145]) → value is miles, converted to km; else km. Added both to the Mileage check (odoCollect, listen via lfBcast) and as a fallback in leafRead when 743 220E01 is silent. The old nissan source (743 22 0E01) was ZE1-only, so a 2017 AZE0 Leaf reported no mileage.
- Note: the "Battery replaced or upgraded" line (o.swap) is unchanged — it fires only when the battery computer answers as ZE1/2018+ type but the VIN year ≤2017; a sound mismatch inference, correct for the shop's own swapped-pack 2017 Leaf.

## 5.7 — Full-screen cell graph
- Cell graph: added a full-screen mode (lfg.full). Tap the chart or the ⛶ button → a fixed overlay (.lfgf) fills the whole display with tall bars, like holding LeafSpy upright. Header/sticky pill hidden (body.lfgfull). viewBox height matched to the real screen aspect (preserveAspectRatio none) so bars fill without distortion; gridline count and font scale to size. ✕ / hardware-back exits full first, then back again leaves the page. Scale ◀ ▶ work in full too. The in-card chart is also a bit taller now (H 230).

## 5.8 — Faster connect (remember the protocol)
- Connect was slow mainly because every connect ran ATSP0 auto-search + a 15 s 0100 probe. Added saveConnCache(proto, leaf) keyed by state.devName (localStorage 'connCache'): on connect, try the adapter's last protocol first — for a cached CAN car do ATSP<proto> + 0100 (5 s); for a cached Leaf go straight to leafProbe (skips the dead 0100 wait entirely). Falls back to ATSP0 15 s if nothing answers, then re-reads ATDPN and re-caches the real proto (self-correcting if the car type changed). Cache saved on all three success paths (fast leaf, first-time leaf, normal). ENET/manual untouched. Can't be tested in demo (initCar only runs against a real adapter); guarded fallback keeps old behavior if the guess is wrong.

## 5.9 — Live load test survives navigation
- Bug: starting the Leaf live load test, then opening Read again / Charging / Energy / Graph stopped it and wiped the collected rest/load data.
- Graph now coexists: lfGraphBack no longer calls hvLiveStop, so leaving the graph keeps the test running (the live loop's open() already includes p-leaf). Opening the graph already kept it running.
- Resume instead of wipe: leafLiveStart now tags lf.live with the connEpoch (ep) and only resets lf.live when there is none for this connection (new connect or after a full re-read, which sets lf.live=null). So Charging/Energy still pause the loop (they poll the same bus) but the rest/load/ser data is kept, and pressing "Live load test" again resumes the same test. Verified: tag + series preserved across graph→back and stop→restart.

## 5.10 — Faster live reads + fast auto-reconnect
**Faster Leaf live reads** (`leafLiveStart`):
- `ATAT2` (aggressive adaptive timing) set for the duration of the live loop, restored to `ATAT1` when it stops. The adapter returns as soon as the battery computer answers instead of waiting out a fixed inter-message gap. Safe on STN1151/STN1155 (adaptive timing *learns* the real response time; a slow response just adapts the wait back up, and the loop already tolerates a miss).
- On the cell graph (`p-lfgraph` active) only the 96 cell voltages are drawn, so the loop now reads just 2102 and skips the VCM current (221248) and group-1 (2101) reads → about twice as many bar updates per second while watching the graph. On the battery/load-test page both current reads still run (the load test needs ΔI).
- 2101 timeout trimmed 3000→2500 (response-bound; only lowers the worst case).

**Fast auto-reconnect** (`onDisconnected`/`onConnected` + `recoBegin`/`recoTry`/`recoGiveUp`/`fastReinit`):
- When an established, fully-initialised session (`ini.done`) drops on its own — car switched off, adapter power-cycled — the app reconnects quietly instead of going idle and making the user tap Connect + sit through a full scan. A user-tapped disconnect (`state.userDisc`, set in `disconnect()`) never auto-reconnects; demo/LOG app never do.
- `recoTry` re-opens the last adapter (up to 8 attempts, ~13 s each, self-managed timing; `connectFailed` during reco just schedules the next try). The identified car (`car.id`) stays on screen through the gap.
- On reconnect, `onConnected` calls `fastReinit()` instead of `runInit()`: `applyBase` → restore the cached protocol (5.8 connCache / `car.baseProto`) → `leafProbe()` for a Leaf, else `0100` → confirm the car answers. If it cannot confirm, it falls back to the full `runInit()` (so a reconnect is never *worse* than today's manual connect). No module scan / AI / DTC re-read on the fast path.
- **Untestable in-container**: there is no real Bluetooth adapter here and the demo bypasses the native connect layer, so the reconnect *trigger* (native 'disconnected' → recoBegin → native reconnect → onConnected) can only be verified on a real car. In-container tests confirm the helpers are defined, the connect/scan path is unregressed across all demo brands, and the live-faster changes work. Needs a real-car test: turn the car off/on mid-session and confirm it comes back without a full re-scan.

## 5.11 — Power run test + battery live auto-start
**Power run** (`leafPowerRun`/`leafPowerGo`/`leafPowerCalc`/`leafRunPaint`, button "⚡ Power run" in the Leaf battery section):
- Guided one-shot test: safety modal first (safe/legal place, eyes on the road, passenger holds the phone), then from a standstill the driver floors it for a few seconds and lifts off. The loop reads the 96 cells + pack current as fast as the adapter allows (`ATAT2`, ~200 ms cap) and keeps three snapshots: the calm moment (rest), the biggest current draw (acceleration peak, sign-agnostic — whichever of the +/- peaks has the larger magnitude), and the opposite-sign peak (regen).
- Reports peak discharge power (kW = packV×I), peak current (A), pack-voltage droop at peak (rest→peak V), biggest regen (kW/A), and per-cell worst sag under the pull (same rest→load resistance maths as the load test, flagging bad/warn cells + mΩ bars).
- Auto-finishes ~2.6 s after the pull once the car is calm again (|I|<12 A), or on a 120 s safety timeout, or Stop. Reads only; results saved via leafSave. State in `lf.run`, rendered into a new `#lfRun` container, cleared on a fresh Read/Read-again.
- **Untestable with real current in-container** (demo current is ~0): in-container tests confirm the flow runs, auto-finishes, and the result card renders (injected pull → correct kW/A/sag/regen and worst-cell pick), with no errors. Needs a real-car run to confirm the captured numbers.

**Battery live auto-start** (`openLeaf`): opening the battery section now starts the live test by itself (reads the battery if needed, then `leafLiveStart`), instead of waiting for a tap on "Live load test". A power run in progress is not interrupted. Verified: hvL.on + lf.live set on open, no regression across all demo brands.

## 5.12 — Self-discharge (leak) check
New page `p-lfleak` (💧 Leak check button in the Leaf battery section), functions `lfLeakOpen/Back/Clear/Read/Snap/Calc/Paint`.
- Finds a cell that leaks charge (self-discharges) while the car sits. A single reading can't tell a leaking cell from a merely weak one, so it takes a **baseline** snapshot now (96 cell mV + SOC + insulation), the user leaves the car OFF for a few hours (best overnight), then **Compare** reads again.
- Calc: pack-median drop = normal self-discharge of the whole pack; a cell whose drop exceeds the median by a threshold (5 mV ≥8 h, 8 mV ≥2 h, 12 mV under 2 h — bigger margin for short intervals since cell voltage is ~1 mV resolution) is the leaker, reported by cell # and module (M), with a mV/day rate when ≥2 h. Under 2 h it shows an "early result, leave it longer" warning.
- Baseline persisted per VIN in LS `leafLeak`. Warns if the car isn't at rest (|current|>12 A) when reading. Reads only.
- Also surfaces the pack **HV isolation** value (o.insul, kΩ; <300 flagged) as a separate "leak to car body" readout, honestly labelled whole-pack (can't localise to a cell).
- **Untestable with real self-discharge in-container**: demo gives two near-identical reads, so detection was verified by injecting a known leaker (cell #50, +40 mV over 6 h → correctly flagged, pack drift 6 mV ignored, module shown). No regression across demo brands. Needs a real baseline→overnight→compare run on the car to confirm thresholds.

## 5.13 / 5.14 — Engine Health by Sound, first version
- 5.13: native microphone recording (AudioCap), recording-quality score, optional AI text. 5.14: wording of the note only.
- Two measurements in it were wrong and are replaced in 5.15 (see below).

## 5.15 — Engine sound: correct measurements, car's own healthy sound, car data in step; sensor agreement check
**Problems confirmed in 5.13/5.14** (artificial signals with known answers + public recordings):
- "Background noise" compared quiet and loud moments of the same recording, so a steady healthy engine was called noisy (82 of 83 healthy public clips). It never measured the surroundings.
- Rhythm looked only at 2–40 Hz and took a multiple of the true period: 26.7 / 50 / 83 / 117 per second were all shown as 2–3.
- Reducing the sample rate without a filter folded high tones down (10 kHz appeared at 1 kHz).

**EngineDsp.java** (new, plain Java, no Android classes, so it is tested on a computer): third-octave levels 20 Hz–16 kHz from the full-rate signal, loudness curve in 4 frequency ranges (0.5 ms), rhythm 5–200 per second (shortest strong repeat, must be equal in both halves, otherwise "none"), rhythm against the car's rpm (2 s pieces, only where rpm is steady within 3 %, must stand out ≥ 10 dB), steadiness (jumps, muted parts). No trained model, no health score, no fault names.
**AudioCap.java**: two recordings, "surroundings" (engine off, 5 s) and "engine". Background is reported only if really measured (≤ 10 min old, same microphone settings); bands where the engine is < 6 dB above it are not compared. Start time of the sound = AudioRecord time stamps on the boot-time clock (`t0`, `t0Exact`). `micShare` zips engine.wav + surroundings.wav + info.json (no VIN).
**Car data in step** (`sndCarLoop`): rpm every cycle plus one other supported PID in turn (05 04 0B 10 0E 06 07 08 09 0F 11 42). Every value has its own time (middle of question and answer, ± half) on the same clock (`Native.clock()`). Only supported PIDs; works without an adapter too.
**Healthy samples** (`sndBase` in localStorage, key = VIN or typed name; max 10 per car and engine-speed zone): saved only by the user after a good, warm, steady recording. ≥ 3 needed. Results: *No clear change* / *The sound has changed* / *Not enough evidence* + reason. Change = three neighbouring third-octave bands each > 8 dB and > 3× spread off, surroundings measured, and seen in two recordings in a row.
- **Limits are NOT proven on workshop cars.** On a public set (25 cars, uncontrolled phone clips, 3 samples each, idle) this kind of rule called about 9 % of a car's own clips changed, and noticed only about 22 % of clips from other cars. So "no clear change" is not proof of health; the page says so. The real limits must come from the 10-car recordings.
- AI text is now only on tap (cost), gets the correct numbers, and may not name faulty parts.
**Sensor agreement** (`svSense`, Service → Checks): manifold vs outside pressure (engine off), two gas pedal sensors, temperatures after standing ≥ 6 h, measured vs wanted λ (closed loop only), car vs adapter 12 V, sensors stuck at −40 °C. Agree / do not agree / not clear; never says which one is wrong. On 129 recorded trips of one real car (Toyota Etios): pressure limit 0 of 126 false; pedal limit (< 0.7) under 1 % false. Throttle A/B was dropped: it did not follow on that healthy car. λ, temperature and 12 V limits have not been tried on real recordings.
**Checked**: artificial signals, 569 public clips, 44 page checks EN + KA, side-by-side tour 5.14 vs 5.15 with 6 simulated cars, and in an Android 11 emulator: 5.14 with data → installed 5.15 over it → settings and saved keys identical, recording → analysis → zip worked. **Not checked**: a real phone microphone, a real car, a real adapter.

## 5.16 — Engine sound only in Service; clear verdict and "What it may be"
- At the user's request everything about engine sound is in one place: Service → card "Engine sound & sensors" (`#svSound`, above Checks), with Engine Health by Sound and "Do the sensors agree?". The button on the Diagnostic page is gone; don't put it back. Hidden on the Nissan Leaf (no engine).
- The user wants a plain answer at the end: does it sound unhealthy, and what may it be (knock, timing chain…). Tested first on public labelled clips: naming a fault from sound alone, learned on one collection and tried on another, does NOT work (knock: no better than a coin toss; healthy cars called faulty in 30–90 %). There were no usable timing chain recordings. So causes are never derived from sound alone as a fact.
- **Three kinds of evidence**, always labelled: measured noise, what the car reports (codes, fuel trims, misfire check), what the user hears (7 kinds + when). `SND_CAUSE` / `SND_HEAR` = workshop knowledge, "possibilities to check, not a diagnosis". Codes with evidence come first (P0008/9, P0016–19, P052A–D → chain; P030x → misfire; P052x → oil pressure…).
- **New measurements**: `EngineDsp.sharp` (sharp peaks above the usual loudness per range), `EngineDsp.beats` (their timing against the crankshaft; artificial signals only), `sndHigh` (5 kHz range above 400–1250 Hz). Verdict "Unusual high-pitched noise" works without healthy samples but only if the surroundings were measured (> 10 dB: 0–3 % of healthy clips; 51–98 % of belt clips, 19 % of steering pump clips). "Does not sound right" = bands rule or new sharp peaks (> 6 dB idle / 8 dB raised, 3× spread) against ≥ 3 own samples, two recordings in a row (three at raised rpm).
- App code on public clips: own car wrongly "changed" at idle 12 % for one recording, 4 % after two in a row; tappet 62 %, low oil 75 %, belt 73–99 %, misfire 29 % noticed, against other healthy cars of the same collection (6–14 % false there). One collection (Revix knock) failed: no difference. Not proven on workshop cars.
- Healthy samples saved in 5.15 have no `sharp` values: ticking is compared only after 3 new samples.
- Removed at the user's request ("remove 999 shop everything"): Service → Shop (Customer report PDF, Service record, Shop details), Shop details in Settings, the report buttons, and the shop's name everywhere. The code is in the 5.15 source if it is ever wanted again. Check results stay on the Service page. Saved shop data on the phone is not deleted, only unused.

## 5.17 (58) — remote block (kill switch), asked for by the user
- `app-status.json` next to `update.json`: `{"blocked": true|false, "message": "", "message_ka": ""}`. Read natively together with update.json at start, on return after 30 min and every 10 min while open. Turn on / off with `block.sh` (only when the owner says so); `release.sh` does not touch the file.
- Only a readable `blocked: true/false` changes the state; no internet or no file keeps the last known state, also after a restart. It waits while a scan, coding or erase runs and 8 s after any write. Nothing saved is deleted.
- Limits: a phone must be online once after the switch; versions before 5.17 cannot be blocked; the owner's phone is blocked too.
