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
