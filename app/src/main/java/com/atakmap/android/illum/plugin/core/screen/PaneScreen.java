package com.atakmap.android.illum.plugin.core.screen;

import com.atakmap.android.illum.plugin.core.CivilDate;
import com.atakmap.android.illum.plugin.core.DisplayZone;
import com.atakmap.android.illum.plugin.core.Formats;
import com.atakmap.android.illum.plugin.core.HorizonProfile;
import com.atakmap.android.illum.plugin.core.LightStandard;
import com.atakmap.android.illum.plugin.core.NightReport;
import com.atakmap.android.illum.plugin.core.PlanSettings;
import com.atakmap.android.illum.plugin.core.ShadowOutlook;

import java.util.List;
import java.util.Locale;

/**
 * What the Illum pane shows for a computed plan: the date line, the
 * stoplight banner, the times table, the timeline, shadows, notes, the
 * planning grid and the standard's reference line. Moved from 1.1.1's
 * Android IllumPane (refactor step 4): the same words, colours and choices,
 * as a {@link Screen} the host only renders.
 *
 * <p>Slots: {@code date}, {@code banner}, {@code times_zone},
 * {@code timeline}, {@code shadows_title}, {@code shadows_lines},
 * {@code notes}, {@code plan_header}, {@code standard}. The times table is
 * the {@link Cells} items, the grid the {@link PlanRow} items. A section
 * whose slot is missing is hidden. When {@link #partial} is set (the
 * computation failed) only the date and banner are given and everything
 * else stays as it was.
 */
public final class PaneScreen {

    public static final int GREEN = 0xFF2E7D32, AMBER = 0xFFF9A825, RED = 0xFFC62828,
            GRAY = 0xFF616161;
    public static final int WHITE = 0xFFFFFFFF, BLACK = 0xFF000000, LTGRAY = 0xFFCCCCCC,
            TRANSPARENT = 0;
    /** Background of the selected night in the grid. */
    public static final int SELECTED_ROW = 0x33FFFFFF;

    /** Outcome of the terrain lookup for the location. */
    public enum TerrainStatus {
        OFF, OK, NO_DATA, ERROR
    }

    /** Everything one pane state depends on. */
    public static final class Input {
        public double lat, lon;
        public PlanSettings settings = PlanSettings.defaults();
        public DisplayZone zone = DisplayZone.ZULU;
        public boolean showZulu, allTwilight;
        /** Tonight, and the night the user chose. */
        public long firstDay, selectedDay;
        public NightPlan plan;
        public TerrainStatus terrainStatus = TerrainStatus.OFF;
        /** The skyline when terrain status is OK, else null. */
        public HorizonProfile horizon;
        public long terrainMillis;
    }

    public final Screen screen;
    /** Only date and banner: leave the rest of the pane as it is. */
    public final boolean partial;

    private PaneScreen(Screen screen, boolean partial) {
        this.screen = screen;
        this.partial = partial;
    }

    // ------------------------------------------------------------------
    // Texts the host also shows before the computation finishes

    /** The location's name line. */
    public static String placeText(String name) {
        return name == null || name.isEmpty() ? "Location" : name;
    }

    /** Coordinates, for hosts without a coordinate format of their own. */
    public static String coordText(double lat, double lon) {
        return String.format(Locale.US, "%.5f, %.5f", lat, lon);
    }

    /** "Night of Mon 16 NOV 26", with " (tonight)" for tonight. */
    public static String dateText(long epochDay, boolean tonight) {
        return "Night of " + CivilDate.label(epochDay) + (tonight ? " (tonight)" : "");
    }

    // ------------------------------------------------------------------

    public static PaneScreen build(Input in) {
        Screen s = new Screen();
        NightPlan plan = in.plan;
        NightReport n = plan == null ? null : plan.selected;
        if (plan == null || plan.error != null || n == null) {
            s.add(Text.of(dateText(in.selectedDay, false), 0, Tone.TEXT, false).inSlot("date"));
            s.add(new Banner("banner", Ink.argb(GRAY), "NO DATA",
                    plan != null && plan.error != null ? plan.error : "", Ink.argb(WHITE),
                    null));
            return new PaneScreen(s, true);
        }
        PlanSettings ps = in.settings;
        DisplayZone z = in.zone;
        s.add(Text.of(dateText(n.epochDay, n.epochDay == in.firstDay), 0, Tone.TEXT, false)
                .inSlot("date"));
        s.add(banner(n, ps, z, in.lat < 0));
        times(s, n, z, in.showZulu, in.allTwilight);
        s.add(new PictureItem("timeline", new TimelinePicture(n, z, ps)));
        shadows(s, n, z);
        String notes = notes(n, z, ps, in.terrainStatus, in.horizon, in.terrainMillis);
        if (!notes.isEmpty())
            s.add(Text.of(notes, 0, Tone.TEXT, false).inSlot("notes"));
        grid(s, plan.nights, n, in.firstDay, z, in.horizon != null, in.lat < 0);
        s.add(Text.of(ps.standard.reference
                + (ps.sky != PlanSettings.Sky.CLEAR ? " Sky: " + ps.sky.label + "." : "")
                + (ps.includeNightSky ? " Includes 0.5 mlux starlight/airglow." : ""), 0,
                Tone.TEXT, false).inSlot("standard"));
        return new PaneScreen(s, false);
    }

    // ------------------------------------------------------------------
    // Banner

    static Banner banner(NightReport n, PlanSettings ps, DisplayZone z, boolean southern) {
        MoonPicture moon = new MoonPicture(n.illumPercent / 100.0, n.waxing, southern);
        String mission = ps.mission == PlanSettings.Mission.NVG ? "NVG ops" : "Concealment";
        if (n.rating == NightReport.Rating.NONE) {
            String why = n.noNauticalDarkness && ps.windowMode != PlanSettings.WindowMode.CUSTOM
                    ? "No nautical darkness tonight (sun never 12° below the horizon)"
                    : "No rated window tonight";
            return new Banner("banner", Ink.argb(GRAY), "NO RATING",
                    why + " · " + ps.standard.label + " · " + mission, Ink.argb(WHITE), moon);
        }
        String title = n.rating.name() + " · " + levelText(n.level)
                + (n.terrainApplied ? " (terrain)" : "");
        String sub = Formats.percent(n.hllFraction) + " of " + n.windowLabel + " ("
                + Formats.time(n.windowStart, z) + "–" + Formats.time(n.windowEnd, z)
                + ") is HLL · " + ps.standard.label + " · " + mission;
        if (n.terrainApplied)
            sub += "\nDoctrine (flat terrain): " + n.doctrineRating.name() + " · "
                    + levelText(n.doctrineLevel) + " · HLL "
                    + Formats.percent(n.doctrineHllFraction);
        return new Banner("banner", Ink.argb(colorFor(n.rating)), title, sub,
                Ink.argb(textOn(n.rating)), moon);
    }

    public static int colorFor(NightReport.Rating r) {
        switch (r) {
            case GREEN:
                return GREEN;
            case AMBER:
                return AMBER;
            case RED:
                return RED;
            default:
                return GRAY;
        }
    }

    /** Text colour on a rating's colour. */
    static int textOn(NightReport.Rating r) {
        return r == NightReport.Rating.AMBER ? BLACK : WHITE;
    }

    static String levelText(NightReport.LightLevel l) {
        switch (l) {
            case HLL:
                return "HLL";
            case LLL:
                return "LLL";
            case MIXED:
                return "MIXED";
            default:
                return "N/A";
        }
    }

    // ------------------------------------------------------------------
    // Times table

    static void times(Screen s, NightReport n, DisplayZone z, boolean zu,
            boolean allTwilight) {
        long ref = n.hasWindow() ? n.windowStart : n.spanStart;
        s.add(Text.of(z.isUtc() ? "Times in Zulu (UTC)"
                : "Times in " + z.describe(ref) + (zu ? ". Zulu underneath." : "."), 0,
                Tone.TEXT, false).inSlot("times_zone"));
        s.add(Cells.pairs("Sunset", time(n.sunset, z, zu), "EENT", time(n.eent, z, zu)));
        s.add(Cells.pairs("BMNT", time(n.bmnt, z, zu), "Sunrise", time(n.sunrise, z, zu)));
        if (allTwilight) {
            s.add(Cells.pairs("EECT", time(n.eect, z, zu), "BMCT", time(n.bmct, z, zu)));
            s.add(Cells.pairs("EEAT", time(n.eeat, z, zu), "BMAT", time(n.bmat, z, zu)));
        }
        s.add(Cells.pairs("Moonrise", moon(n, true, z), "Moonset", moon(n, false, z)));
        Styled clears = terrainMoon(n, true, z), hides = terrainMoon(n, false, z);
        if (clears != null || hides != null)
            s.add(Cells.pairs("Clears terrain", clears != null ? clears : Styled.of("--"),
                    "Behind terrain", hides != null ? hides : Styled.of("--")));
        Styled illum = Styled.of(String.format(Locale.US, "%.0f%% %s", n.illumPercent,
                n.waxing ? "↑" : "↓")).small("\n" + n.phaseName);
        Styled max = Double.isNaN(n.moonMaxAltDeg) ? Styled.of("--")
                : n.moonMaxAltDeg < 0 ? Styled.of("down").small("\nall window")
                        : Styled.of(Formats.altitude(n.moonMaxAltDeg))
                                .small("\n@ " + Formats.time(n.moonMaxAltTime, z));
        s.add(Cells.pairs("Illum", illum, "Moon max", max));
        Styled light = Double.isNaN(n.peakMoonLux) || n.peakMoonLux <= 0 ? Styled.of("none")
                : Styled.of(Formats.lux(n.peakMoonLux))
                        .small("\npeak @ " + Formats.time(n.peakMoonLuxTime, z));
        Styled window = n.hasWindow()
                ? Styled.of(Formats.time(n.windowStart, z) + "–" + Formats.time(n.windowEnd, z))
                        .small("\n" + n.windowLabel)
                : Styled.of("none");
        s.add(Cells.pairs("Moonlight", light, "Window", window));
    }

    static Styled time(long t, DisplayZone z, boolean zulu) {
        Styled s = Styled.of(Formats.time(t, z));
        if (zulu && !z.isUtc() && t != NightReport.NONE)
            s.small("\n" + Formats.time(t, DisplayZone.ZULU));
        return s;
    }

    static Styled moon(NightReport n, boolean rise, DisplayZone z) {
        Styled s = new Styled();
        boolean any = false;
        for (NightReport.MoonEvent e : n.moonEvents) {
            if (e.rise != rise)
                continue;
            if (any)
                s.plain("\n");
            s.plain(Formats.time(e.time, z));
            s.small(" @" + Formats.degrees(e.azimuthDeg));
            any = true;
        }
        if (!any) {
            if (n.moonUpAllSpan)
                s.plain(rise ? "up all night" : "--");
            else if (n.moonDownAllSpan)
                s.plain(rise ? "down all night" : "--");
            else
                s.plain("--");
        }
        return s;
    }

    /**
     * Terrain moon events that differ from the astronomical ones by more than
     * a few minutes (where the skyline actually matters); null if none.
     */
    static Styled terrainMoon(NightReport n, boolean rise, DisplayZone z) {
        Styled s = new Styled();
        boolean any = false;
        for (NightReport.MoonEvent t : n.terrainMoonEvents) {
            if (t.rise != rise)
                continue;
            boolean same = false;
            for (NightReport.MoonEvent e : n.moonEvents)
                same |= e.rise == rise && Math.abs(e.time - t.time) <= 3 * 60000L;
            if (same)
                continue;
            if (any)
                s.plain("\n");
            s.plain(Formats.time(t.time, z));
            s.small(" @" + Formats.degrees(t.azimuthDeg));
            any = true;
        }
        return any ? s : null;
    }

    // ------------------------------------------------------------------
    // Shadows and notes

    static void shadows(Screen s, NightReport n, DisplayZone z) {
        if (!n.hasWindow())
            return;
        int color;
        switch (n.shadows.level) {
            case HEAVY:
                color = 0xFFFFB74D;
                break;
            case MODERATE:
                color = 0xFFFFF176;
                break;
            case LIGHT:
                color = 0xFFAED581;
                break;
            default:
                color = 0xFFBDBDBD;
                break;
        }
        s.add(Text.of("SHADOWS: " + n.shadows.headline(), 0, Tone.TEXT, true)
                .inked(Ink.argb(color)).inSlot("shadows_title"));
        StringBuilder sb = new StringBuilder();
        for (String line : n.shadows.lines(z)) {
            if (sb.length() > 0)
                sb.append('\n');
            sb.append("• ").append(line);
        }
        s.add(Text.of(sb.toString(), 0, Tone.TEXT, false).inSlot("shadows_lines"));
    }

    static String notes(NightReport n, DisplayZone z, PlanSettings ps, TerrainStatus status,
            HorizonProfile h, long terrainMillis) {
        StringBuilder sb = new StringBuilder();
        switch (status) {
            case OK: {
                double[] hi = h.highest();
                sb.append("• Terrain on (beyond doctrine): skyline from elevation data within ")
                        .append(Math.round(h.radiusM / 1000)).append(" km. Highest: ")
                        .append(String.format(Locale.US, "%.0f°", hi[0]))
                        .append(" to the ").append(ShadowOutlook.compass8(hi[1]))
                        .append(". Bare earth only, for this exact point.")
                        .append(String.format(Locale.US, " (Elevation read in %.1f s.)",
                                terrainMillis / 1000.0))
                        .append('\n');
                if (h.coverage < 0.9)
                    sb.append("• Elevation data covers only ")
                            .append(Formats.percent(h.coverage))
                            .append(" of the area around this point.\n");
                break;
            }
            case NO_DATA:
                sb.append("• Terrain is on, but no elevation data is loaded for this point."
                        + " Showing doctrine (flat terrain) results.\n");
                break;
            case ERROR:
                sb.append("• Could not read elevation data. Showing doctrine (flat terrain)"
                        + " results.\n");
                break;
            default:
                break;
        }
        String clocks = Formats.clockChange(n, z);
        if (clocks != null)
            sb.append(clocks);
        if (n.noNauticalDarkness)
            sb.append("• The sun never gets 12° below the horizon tonight: no EENT/BMNT.\n");
        else if (n.allNauticalDark)
            sb.append("• Polar night: nautical darkness all day.\n");
        if (n.level != NightReport.LightLevel.HLL && !n.hllPeriods.isEmpty()) {
            sb.append("• HLL: ");
            for (int i = 0; i < n.hllPeriods.size(); i++) {
                NightReport.HllPeriod p = n.hllPeriods.get(i);
                if (i > 0)
                    sb.append(", ");
                sb.append(Formats.time(p.start, z)).append("–")
                        .append(Formats.time(p.end, z));
                if (p.twilightOnly)
                    sb.append(" (twilight)");
            }
            sb.append(". The rest of the window is LLL.\n");
        }
        if (!Double.isNaN(n.lowMoonFraction) && n.lowMoonFraction >= 0.10
                && n.level != NightReport.LightLevel.LLL)
            sb.append("• Moon below ")
                    .append(String.format(Locale.US, "%.0f", ps.standard.minMoonAltDeg))
                    .append("° for ").append(Formats.percent(n.lowMoonFraction))
                    .append(" of the window: long shadows; NVGs degain looking toward the moon.\n");
        if (ps.standard.method == LightStandard.Method.MOON_RULE)
            sb.append("• Rated by moon illumination and elevation (")
                    .append(String.format(Locale.US, "≥%.0f%%, ≥%.0f°",
                            ps.standard.minIllumPercent, ps.standard.minMoonAltDeg))
                    .append("); the lux curve is shown for reference.\n");
        return sb.toString().trim();
    }

    // ------------------------------------------------------------------
    // Planning grid

    static void grid(Screen s, List<NightReport> plan, NightReport selected, long firstDay,
            DisplayZone z, boolean terrain, boolean southern) {
        s.add(Text.of(plan.size() + "-NIGHT PLAN · times " + z.suffix(selected.spanStart)
                + (terrain ? " · terrain" : ""), 0, Tone.TEXT, false).inSlot("plan_header"));
        s.add(new PlanRow(true, "Night", "Light", Ink.argb(TRANSPARENT), Ink.argb(LTGRAY),
                "Illum", "Rise / Set", "HLL", null, null, NightReport.NONE, false));
        for (NightReport n : plan) {
            String chip = n.rating == NightReport.Rating.NONE ? "N/A" : levelChip(n.level);
            boolean sel = n.epochDay == selected.epochDay;
            s.add(new PlanRow(false,
                    CivilDate.weekday(n.epochDay) + " " + CivilDate.shortLabel(n.epochDay),
                    chip, Ink.argb(colorFor(n.rating)), Ink.argb(textOn(n.rating)),
                    String.format(Locale.US, "%.0f%%%s", n.illumPercent, n.waxing ? "↑" : "↓"),
                    moonSummary(n, z),
                    Double.isNaN(n.hllFraction) ? "--" : Formats.percent(n.hllFraction),
                    new MoonPicture(n.illumPercent / 100.0, n.waxing, southern),
                    sel ? Ink.argb(SELECTED_ROW) : null, n.epochDay, n.epochDay == firstDay));
        }
    }

    static String levelChip(NightReport.LightLevel l) {
        return l == NightReport.LightLevel.MIXED ? "MIX" : levelText(l);
    }

    static String moonSummary(NightReport n, DisplayZone z) {
        String rise = "--", set = "--";
        for (NightReport.MoonEvent e : n.moonEvents) {
            if (e.rise && "--".equals(rise))
                rise = Formats.hhmm(e.time, z);
            if (!e.rise && "--".equals(set))
                set = Formats.hhmm(e.time, z);
        }
        if (n.moonEvents.isEmpty())
            return n.moonUpAllSpan ? "up all night" : "down all night";
        return "R " + rise + " / S " + set;
    }
}
