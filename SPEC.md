# Wall Level — Spec

## Purpose
Single-purpose Android app for Sean's Pixel 10 Pro: hold the phone up to
a wall and get a truly level line to mark against — plus the placement
rules for deciding *where* the line goes, an AR mode that pins the line
to the wall so he can walk up and mark along it, a predicted stud map,
and guided job checklists. Permissions: CAMERA + VIBRATE only. No
network, no accounts, no analytics.

## Modes

### Camera level (home)
- Back-camera preview (CameraX) with a bright green level line that
  counter-rotates against phone roll and stays locked to the true
  horizon, a toggleable plumb (vertical) line, a centre crosshair, and
  a digital deviation readout to 0.1°. The line turns solid green and
  (optionally, settings on the Calibrate screen) beeps/vibrates once
  when within 0.1° of level. Vibration defaults on, beep off.
- **HOLD** freezes the preview frame (PreviewView bitmap) and the
  line's exact screen angle, and switches to a marking display:
  thicker amber line with pencil ticks at the midpoint and quarter
  points. While locked, level-state feedback is suppressed — the lock
  is the reference.
- A placement TARGET banner (set from the Placement guide) rides at
  the top of the screen while he works.

### Bubble level
Phone laid flat: two-axis bubble in a circle (the bubble floats toward
the high side, like a real vial), edge bars, and X/Y readouts to 0.1°.
Sensitive range ±10°.

### Sensors and accuracy design
- Orientation comes from **TYPE_ROTATION_VECTOR** (fused
  accel/gyro/mag). Fallbacks, in order: TYPE_GRAVITY, then
  TYPE_ACCELEROMETER (sign-flipped). The Calibrate screen names the
  sensor actually in use.
- Sampling at SENSOR_DELAY_GAME with a one-pole low-pass filter
  (alpha 0.25 per component): settles in ~0.3–0.5 s without jitter.
- The horizon angle is computed in the pure layer (`LevelMath`) from
  the gravity vector and the display-rotation image basis, so portrait
  and landscape holds are both correct; the camera sensor orientation
  is handled by CameraX's preview transform, and the overlay works in
  display coordinates.
- All math (level, placement, stud layout, magnetometer spikes, guide
  progression, AR line direction) lives in a pure-Kotlin layer with
  JVM unit tests; the activities are thin shells over it.

### Calibration
- **Zero here**: store the current reading as the offset (camera roll,
  or bubble X/Y) against a surface/line Sean knows is level.
- **Flip-average**: measure, rotate the phone 180° in place, measure
  again. A constant bias b appears as r1 = t + b and r2 = −t + b, so
  bias = (r1 + r2)/2; the stored offset −bias cancels it. Applied to
  roll and both bubble axes from one pair of measurements.
- Raw vs corrected readings are shown live; **Reset** restores factory
  zero. Offsets persist in SharedPreferences.

### Placement guide
Pick the item (Picture/art, Shelf, TV, Mirror, Curtain rod), enter cm
(inches shown alongside), get suggestions with the rule printed next
to each number:
- Picture: gallery centre 145 cm (57 in); wall-ratio variant, centre
  at 57–60% of wall height from the floor (58.5% used); above
  furniture (sofa/console/mantel top entered): bottom edge 15–20 cm
  above the furniture top (17.5 used). Results are reported as the
  **top-edge** height — the mark he actually makes — plus the centre.
- TV: centre at seated eye level ≈107 cm (42 in).
- Mirror: centre 145–152 cm (57–60 in), 148.5 used.
- Shelf: above a desk/counter, 40–60 cm above the surface (50 used);
  decorative floating shelf at 145 cm.
- Curtain rod: 10–15 cm above the window frame (12.5 used), or
  halfway between frame top and ceiling.
- **Use this target** pins the mark ("Top edge: 178 cm (70.1 in) from
  floor") as a banner in camera and AR modes. Heights are never
  estimated from the camera — tape + level line is the workflow.

### AR wall tools (ARCore)
Pixel-class ARCore, camera-only (no location services). If ARCore is
unavailable or the session fails, the AR screen explains and every
other mode keeps working.
- **One combined view (v1.1)**: the anchored level line, the stud
  map (with distance labels and magnetometer-confirmed markers) and
  the measure readouts all composite over the SAME live camera feed
  at the same time. The Line / Studs / Measure buttons are layer
  toggles (pure state in `ArLayerState`, all ON by default); a layer
  renders whenever it is on and its data exists. Each layer's
  controls sit in a scrollable stack under the toggles, so anchor /
  release, reference placement, the per-line dialog and the measure
  corner taps are all reachable without leaving the view. Guide deep
  links name a layer and simply guarantee it is on. The magnetometer
  verify sweep keeps its own screen (it needs the live µT graph);
  its "Place confirmed" results land in this combined view.
- **v1.1 black-camera root cause (found in code, fixed)**: the
  background fragment shader opened with
  `#extension GL_OES_EGL_image_external_essl3 : require`. The
  `_essl3` variant exists only for GLSL ES 3.00 shaders in ES 3.x
  contexts; this app renders in an ES 2.0 context with an ESSL 1.00
  shader, where the extension is `GL_OES_EGL_image_external` — with
  `: require`, the unsupported name is a hard compile error on
  spec-conformant drivers (Pixel 10 Pro). Shader compile/link status
  was never checked, so the failure was silent: the black clear
  colour was all the background quad ever showed, while tracking
  (which needs no GL) kept reporting PAUSED/limited — Sean's exact
  screenshot. Fixes: correct extension name; compile/link status now
  checked and surfaced in-app instead of silently drawing nothing;
  the camera texture name and display geometry are re-applied on the
  GL thread whenever the session/texture/viewport/rotation changes
  (the surface callbacks alone race with session creation — a
  session that never gets the texture name renders black too); and a
  camera still held by the camera level's CameraX binding (released
  only when the home screen stops, after this screen resumes) now
  retries for ~2.5 s instead of latching "camera busy" forever.
- **No-frame guard**: if no new camera image arrives within ~2 s of
  the AR session starting (pure timing logic in `FrameWatchdog`),
  the screen says "Camera isn't starting for AR — try again, or use
  Lock mode" instead of sitting on a silent black screen; the
  message clears itself once frames flow.
- **Anchor line here**: centre-crosshair hit test (vertical planes
  preferred, any plane, then feature points) creates an Anchor; a
  ~2 m level segment is defined through it — direction from
  `LevelMath.anchoredLineDirection` (perpendicular to gravity and to
  the wall-plane normal). Rendered every frame from the AR camera's
  matrices (minimal GL renderer: camera background + line segments +
  projected 2D labels), so the line stays fixed on the wall as Sean
  walks up to mark along it. **Release anchor** detaches it. Tracking
  state is shown; when tracking is PAUSED the lines render amber,
  when STOPPED they hide.
- **Lock (non-AR)** remains the fallback for blank walls — see HOLD
  above.
- **Blank-wall caveat (honest)**: plane detection needs texture and
  light. A miss shows: "No wall surface found yet — move the phone
  slowly side to side, or use Lock instead". No anchor is ever faked
  without a real hit test.
- **Low light**: TYPE_LIGHT below ~8 lux shows "Low light — AR may
  drift".

### Stud map (AR)
- Sean sets a reference on a known feature — wall corner, doorframe
  edge, window frame edge, or electrical outlet (typically screwed to
  a stud's side) — and picks 16 in (40.64 cm) or 24 in (60.96 cm)
  on-centre. Vertical predicted lines project across the wall in both
  directions from the reference, each labelled with its distance.
- Corner reference: the first stud centre is taken as ~19 mm (half a
  38 mm stud) in from the corner face — the assumption is stated in
  the Guides tips.
- Openings: marking a door/window's two edges suppresses predicted
  lines inside the span and adds edge (king/jack) lines.
- Lines can be toggled off individually (Lines on/off…).
- The overlay is labelled in-app: **"Probable studs — standard
  framing layout, not detected. Verify before drilling."**

### Verify stud (magnetometer)
TYPE_MAGNETIC_FIELD sweep: baseline is calibrated away from the wall;
a live µT graph (baseline + threshold lines) runs while Sean sweeps
along a predicted stud; a sharp spike (default +15 µT over baseline,
rising-edge, pure logic in `MagMath`) beeps, buzzes and flashes —
a nail/screw head is likely there. **Mark confirmed stud** returns to
AR, where **Place confirmed** aims at the spot: the confirmed marker
snaps to the nearest predicted line within 10 cm or creates a new
line; confirmed lines render orange, predicted ones cyan.
Warnings in-app: remove magnetic cases/mounts first; readings are
indicative, not guaranteed.

### Measure wall (AR)
Tap bottom-left, bottom-right, then top corner: width × height from
the hit points (plane extents/depth when AR provides them, hit points
otherwise). The height pre-fills the Placement guide, and the width
bounds the stud map to the real wall. Weak data never blocks manual
entry.

### Guides
Checklist job flows with per-step deep links and persisted progress:
- **Hang a picture**: measure → placement → stud check (anchor note
  if no stud near the point) → anchor line → mark.
- **Put up a shelf**: stud map (two studs) → placement height →
  anchor line → mark bracket holes.
- **Mount a TV**: placement (seated eye level) → stud map → anchor
  line → mark.
- **Hang a curtain rod**: placement (above frame / halfway) → anchor
  line → mark.
Plus a **Tips & how it works** page: calibration and flip-average,
blank-wall AR advice, the magnetometer case warning, and the
"probable studs — verify before drilling" note.

### Back navigation (Sean's standing rule, Dec 6, 2026)
Android back inside the app returns to the previous in-app screen
(standard activity stack). Only on the home (camera level) screen —
where back would leave the app — a confirmation appears first:
"Leave Wall Level?" (Stay / Leave).

## Failure-mode matrix (extract)
| # | Case | Behaviour |
|---|------|-----------|
| 1 | No rotation-vector sensor | Gravity sensor, then accelerometer fallback; Calibrate screen names the live source |
| 2 | Camera looks straight up/down | Horizon undefined → last angle kept, no crash (pure layer returns null) |
| 3 | Camera permission denied | Explanation toast; other modes reachable from Guides still need it only for camera/AR |
| 4 | ARCore not installed/supported | AR screen explains; install offered when ARCore supports it; all non-AR modes unaffected |
| 5 | No plane found on a blank wall | Hint to move slowly side to side or use Lock; no fake anchor |
| 6 | AR tracking PAUSED/STOPPED | Lines tint amber (paused) or hide (stopped); status line says which |
| 7 | No magnetometer | Verify screen says so and disables calibration |
| 8 | Placement inputs missing | Inline message naming what's needed; no suggestion invented |
| 9 | Stud reference not set | Opening/confirmed/lines actions refuse with a toast |
| 10 | Measure with < 3 taps | Prompts continue; nothing saved until the third tap |
| 11 | AR camera still held by CameraX on entry | Session resume retries ~10 × 250 ms before showing the busy message |
| 12 | AR session runs but no camera image arrives | After ~2 s the no-frame guard explains and offers Lock mode; clears when frames flow |
| 13 | GL shader compile/link failure | Detected via status checks and surfaced in-app (was silent → black screen in v1.0) |

## Verification
- Local Gradle is **not viable in the build sandbox** (no JDK on PATH
  for Gradle; the Gradle daemon's TCP channel is blocked by the egress
  layer — same constraint as the Fernie Cam app), so CI is the
  verification route: the `android-release` workflow runs
  `gradle testDebugUnitTest assembleRelease` on JDK 17 / Gradle 8.9.
- **v1.1 release run (2026-12-06):**
  https://github.com/Sean864367/level-app/actions/runs/47664586219 —
  conclusion **success**, `BUILD SUCCESSFUL in 51s`.
  Unit test totals, verbatim from the run:
  **`UNIT TEST TOTALS: tests=66 failures=0 errors=0 skipped=0`**
  (the v1 suite of 56 untouched, plus ArLayerStateTest 4 and
  FrameWatchdogTest 6 for the new pure logic).
  APK inspection (local, aapt/apksigner from Android build-tools
  35.0.0): `package: name='ca.seansarrasin.level' versionCode='2'
  versionName='1.1'`, targetSdk 35, permissions CAMERA and VIBRATE
  only (plus the AndroidX signature-level self-permission).
  `apksigner verify`: **signature valid**, signer SHA-256
  `19dbb35464378fd6122714c3301e232a2a5bbe0d12cf44bc05d34ae2e2638006`
  — identical to v1, the dedicated Wall Level keystore. APK
  4,251,546 bytes. Prerelease: tag `apk-v1.1-47664586219`,
  https://github.com/Sean864367/level-app/releases/download/apk-v1.1-47664586219/level-v1.1.apk
  Code-path verification for the combined view: `onDrawFrame` draws
  the camera background first, then the scene; each layer's segments
  and labels are gated on its `ArLayerState` flag, and the measure
  points follow the same gate — so stud lines, confirmed markers and
  measure crosses render over the live image whenever their layer is
  on and their data exists. The magnetometer sweep
  (StudVerifyActivity) is untouched and independent of the AR view;
  its "Place confirmed" path writes the same scene state the
  combined view renders. Still unverifiable without Sean's phone:
  that frames actually flow on the Pixel 10 Pro's driver (the fixed
  shader now follows the ES 2.0 spec, and the no-frame guard will
  say so in-app if they ever don't), AR anchor stability, and
  on-device layer-toggle feel.
- **v1 release run (2026-12-06):**
  https://github.com/Sean864367/level-app/actions/runs/47662500055 —
  conclusion **success**, `BUILD SUCCESSFUL in 56s`.
  Unit test totals, verbatim from the run:
  **`UNIT TEST TOTALS: tests=56 failures=0 errors=0 skipped=0`**
  (LevelMathTest 23, PlacementMathTest 13, StudMathTest 8,
  MagMathTest 6, GuideProgressTest 6 — 56 total across the pure
  layer).
- APK inspection (local, aapt/apksigner from Android build-tools
  35.0.0): `package: name='ca.seansarrasin.level' versionCode='1'
  versionName='1.0'`, label "Wall Level", minSdk 26, targetSdk 35.
  Permissions: **CAMERA and VIBRATE only** (plus AndroidX's internal
  signature-level DYNAMIC_RECEIVER_NOT_EXPORTED self-permission,
  which is not a system permission). `apksigner verify`: signature
  valid, signer CN=Sean Sarrasin / Buckwheat Media Group, SHA-256
  `19dbb35464378fd6122714c3301e232a2a5bbe0d12cf44bc05d34ae2e2638006`
  — the dedicated Wall Level keystore. APK 4,251,502 bytes.
- Prerelease: tag `apk-v1-47662500055`,
  https://github.com/Sean864367/level-app/releases/download/apk-v1-47662500055/level-v1.apk
- Build history (all fixed in code/config, no test weakened): run 1
  failed compile — ARCore 1.46 `transformCoordinates2d` needs the
  output coordinate type; run 2 — three `downFromRotationMatrix`
  tests caught negated zero matrix entries producing −0.0 components
  (fixed by normalizing in the implementation; tests untouched);
  run 3 — signing failed because the first keystore was PKCS12
  (single-password format) while distinct store/key passwords were
  configured; regenerated as JKS with distinct passwords, secrets
  updated; run 4 green.
- On-device accuracy (line truth against a physical level, AR anchor
  stability on Sean's actual walls) can only be confirmed on the
  Pixel; the flip-average calibration exists precisely to close that
  last gap in the field.
