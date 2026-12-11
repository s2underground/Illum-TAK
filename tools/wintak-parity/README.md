# WinTAK parity check

Runs Illum's Android core (Java, `app/src/main/java/.../core`) and the WinTAK
port's core (C#, `wintak/Illum.Core` in pull request #1) over the same nights
and compares every field they produce.

The WinTAK code is not in this folder. `run.sh` fetches it from PR #1 into a
temporary worktree, or uses a `wintak/` folder you point it at.

## Run

Needs JDK 11+, the .NET 8 SDK, python3 and git.

```
tools/wintak-parity/run.sh                  # fetch PR #1
tools/wintak-parity/run.sh path/to/wintak   # or use a local copy
```

It writes `out/java.tsv`, `out/csharp.tsv` and `out/report.md`. The `out/`
folder is ignored by git. Nothing in the repository changes. The port targets
.NET Framework 4.8 for WinTAK. The script builds a copy of it for .NET 8 so the
check runs on any OS, and changes nothing else.

## What it compares

`cases.tsv` (made by `gen_cases.py`) lists 216 nights:

- **base**: 13 places × 5 nights. The places include Longyearbyen (polar
  night, midnight sun), Ushuaia, the open Pacific, Kabul, Kathmandu (UTC+5:45),
  St. John's (UTC−3:30), Phoenix (no daylight saving) and Quito. The nights
  include both US clock changes and both solstices.
- **settings**: 15 variants × 6 nights. The variants are every standard,
  custom lux and moon rules, the conceal mission, every window, tolerances,
  sky conditions, night-sky light and 1-minute sampling.
- **zone**: Zulu, nautical and manual offsets (+5:45, −3:30).
- **terrain**: the golden tests' synthetic grounds (ridges, valley, partial
  coverage, no data) plus a fixed 8° skyline, around a point near DC.
- **dst**: custom windows (2200–0400, 0000–0600, 0130–0230, 0230–0330) on
  five clock-change nights: US autumn and spring, UK spring, and Australia
  spring and autumn.

For each night it compares:

- the frame, the zone offset, suffix and description;
- all 8 sun times and their text;
- moon events, terrain moon events and phase;
- the window, HLL fraction and periods, rating and doctrine rating;
- peak and minimum lux, the moon's highest point;
- shadow segments and text, and the clock-change note;
- every sample (lux, sun and moon altitude, HLL and moon visibility).

It also compares:

- 416 ephemeris states;
- 12,960 time zone map lookups;
- military letters and offsets from −15 h to +15 h;
- lux, percent, degree and date formats.

`ParityDump.java` and `csharp/Dump.cs` must write the same fields in the same
order. Change both together.

## Reading the report

Values compare exactly. Doubles that differ only in their last bits (relative
difference ≤ 1e-12) are listed apart as floating-point noise. The JVM and .NET
compute sine, cosine and atan slightly differently. Noise never changes a time,
a rating or any text, because those compare exactly.

## Result, 11 Dec 2026

Android core: `core-refactor`. WinTAK core: PR #1 at 86297bf. Of 42,245
values, 39,975 are identical and 1,232 are floating-point noise (worst 4.6e-14
relative). Every sample, sun time, moon event, flag and rating is identical, and
so are all time zone lookups. The 1,038 remaining differences fall into four
groups:

1. **Wording, by design.** The time zone line differs on every night, for
   example `Q = UTC−4 (EDT, daylight saving), local time at this point` against
   `Q = UTC−4, America/New_York (EDT)`. The clock-change note differs on the 29
   nights with a change, for example `Clocks go back 1 h at 0200Q (0600Z), to
   0100R` against `Clocks go back 60 min at 0600Z`.
2. **Custom windows across a clock change** (12 nights). Android adds the
   window's length to its start, so on a clock-change night 2200–0400 ends at
   0300 or 0500 on the clock. WinTAK keeps both clock times, which is the
   intended behaviour. The window, HLL fraction, peaks and shadows follow from
   that. The Android fix is planned for 1.2.
3. **WinTAK loses a custom window that starts in the skipped hour.** On a
   spring-forward night, if a custom window starts inside the missing hour and
   ends at or before the first time after it, the port moves the start forward
   to the end. The window then has no length, so there is no rating. This
   happened on 3 nights: DC 0230–0330 on 13 Mar 2027, London 0130–0230 on
   27 Mar 2027 and Sydney 0230–0330 on 3 Oct 2026. Android rates a one-hour
   window there. This is a bug in the port to raise on PR #1.
4. **Offsets below UTC−12.** For a manual offset of −13 or −14 h, WinTAK
   writes `Y*` and Android writes `Y`. No real time zone is that far west.
