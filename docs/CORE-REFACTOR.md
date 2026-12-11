# Illum core refactor

Illum is moving to a plain-Java core with a thin TAK layer, following Blast
(`s2underground/Blast-TAK`, branch `core-refactor`, `docs/CORE.md`). The work
is on the `core-refactor` branch, built from v1.1.1 (6449c6c).

The first attempt (Nov 2026) was lost before it was pushed. Steps 1 and 2 and
the WinTAK parity check were rebuilt from scratch on 11 Dec 2026.

## Build and test

Put the project at `<ATAK-CIV-5.5.1.8-SDK>/plugins/Illum`, then run:

```
gradle testCivDebugUnitTest -PatakVersion=5.5.0
```

## Step 0: inventory

- `core/` has 14 files, all plain Java, with no Android or ATAK imports.
- `ui/IllumPane` (about 1,000 lines) makes every display decision: banner,
  times table, shadows, notes, plan rows and standard line.
- `TimelineView` and `MoonPhaseView` are Android drawings.
- Illum sends no CoT and draws no map shapes, so step 3 (overlay model) does
  not apply.
- Ports needed: optional position, map pick, optional elevation sampler,
  settings, clock, time zone map stream and log.

## Step 1: golden snapshots (550063d, tests only)

- `GoldenSnapshotTest` writes 9 snapshot files to
  `app/src/test/resources/golden/`: nights, settings, terrain, pane, timeline,
  zones-formats, prefs, tzmap and ephemeris.
- It covers 13 places and 4 dates, including polar night, midnight sun, the
  open ocean, half-hour and 45-minute zones and the US spring change.
- `PaneSpec` and `TimelineSpec` are test-side copies of the 1.1.1 display code
  (`IllumPane`, `TimelineView`, `MoonPhaseView`). The screen model in step 4
  must reproduce `pane.txt` and `timeline.txt` exactly.
- The snapshots are identical under the ar-EG locale and the Asia/Kathmandu
  zone.
- To regenerate on purpose, add `-Pillum.golden.update=true`.

## Step 2: wall off the core (9ae6e1d)

- Added `CoreBoundaryTest` from Blast. It rejects Android or ATAK imports, the
  default locale or zone, clock reads and post-Android-5 library calls in
  `core/`.
- The only violation was `DisplayZone.device()`, which read
  `TimeZone.getDefault()` and was unused since 1.1. It is removed.
- The goldens are unchanged.

## WinTAK parity

`tools/wintak-parity/` compares this core with the C# port in PR #1, field by
field over 216 nights. The README there has the results.

Two things for 1.2, fixed in their own commits rather than in refactor steps:

- Android custom windows should keep both clock times across a clock change.
  WinTAK already does.
- A zero-length twilight HLL period can appear at the window's end, for
  example DC on the night of 14 Mar 2027: `0622Q–0622Q (twilight)`.

## Step 4: screen model (in progress)

### 4a: pictures as data

- `core/draw` holds a small drawing model, which any host can replay:
  - `Drawing`: an ordered list of ops (clear, rect, line, polyline, oval,
    text, shape) in pixels;
  - `Pen`: colour, fill or stroke, width, dashes, smoothing, text size and
    alignment;
  - `Shape`: arcs and lines;
  - `Picture`: something drawn at whatever size the host asks for.
- `core/screen/TimelinePicture` and `MoonPicture` are the 1.1.1
  `TimelineView` and `MoonPhaseView` drawing code, moved into the core
  unchanged in geometry, colours and order.
- On Android, `ui/DrawingView` replays a drawing on the Canvas. It knows
  nothing about what it draws. `TimelineView` and `MoonPhaseView` are now
  thin subclasses of it.
- `timeline.txt` is now written from the core's drawing ops (test-side
  `DrawingText`, in the same format as step 1). It is byte-for-byte unchanged.

## Next

- **Step 4b, the pane.** Bring Blast's generic `core/screen` items into the
  core. The pane's banner, times table, shadows, notes, plan rows and standard
  line become data from the core, and Android only renders them. `pane.txt`
  must not change. Needs before-screenshots and a device check.
- **Step 5, ports.**
- **Step 6, desktop harness**, then TAK-X.
