package com.atakmap.android.illum.plugin.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * What the Illum pane shows, written as text for the golden snapshot.
 *
 * <p>Refactor step 1: this is a line-by-line transcription of the display
 * code in {@code ui/IllumPane} as released in 1.1.1 (compute, render,
 * renderTimes, renderShadows, renderNotes, renderPlan). The Android views
 * cannot run in a JVM test, so the decisions they make (texts, colours,
 * visibility) are copied here. Step 4 moves these decisions into the core;
 * the golden files must then come out unchanged. Text the pane shows small
 * and grey (its {@code small()} spans) is written {@code {small:...}}.
 */
final class PaneSpec {

    static final int GREEN = 0xFF2E7D32, AMBER = 0xFFF9A825, RED = 0xFFC62828,
            GRAY = 0xFF616161;
    static final int WHITE = 0xFFFFFFFF, BLACK = 0xFF000000, LTGRAY = 0xFFCCCCCC,
            TRANSPARENT = 0;

    enum TerrainStatus {
        OFF, OK, NO_DATA, ERROR
    }

    /** One pane state: the pane's Inputs plus the compute thread's results. */
    static final class Case {
        String title;
        double lat, lon;
        String placeName = "";
        Map<String, ?> prefs;
        double selfLat = Double.NaN, selfLon = Double.NaN;
        TimeZone deviceZone;
        long nowUtc;
        TzMap map;
        long firstDay;
        long selectedDay;
        /** For TerrainStatus.OK: the profile; NO_DATA/ERROR: none. */
        TerrainStatus terrainStatus = TerrainStatus.OFF;
        HorizonProfile horizon;
        long terrainMillis;
        /** Make the computation fail, as a RuntimeException would. */
        boolean fail;
    }

    /** IllumPane.compute + render. */
    static String render(Case c) {
        StringBuilder sb = new StringBuilder();
        Map<String, ?> all = c.prefs;
        PlanSettings ps = IllumPrefs.settings(all);
        int nights = IllumPrefs.planNights(all);
        boolean showZulu = IllumPrefs.showZulu(all);
        boolean allTwilight = IllumPrefs.allTwilight(all);
        boolean terrain = IllumPrefs.terrain(all);
        DisplayZone z = IllumPrefs.zone(all, c.lat, c.lon, c.selfLat, c.selfLon,
                c.deviceZone, c.nowUtc, c.map);

        // showLocation (ATAK's coordinate formatter aside: its fallback)
        sb.append("location: ").append(c.placeName.isEmpty() ? "Location" : c.placeName)
                .append(" | ").append(String.format(Locale.US, "%.5f, %.5f", c.lat, c.lon))
                .append('\n');

        // compute
        List<NightReport> plan = Collections.emptyList();
        NightReport selected = null;
        String error = null;
        HorizonProfile horizon = null;
        TerrainStatus status = TerrainStatus.OFF;
        if (terrain) {
            status = c.terrainStatus;
            horizon = status == TerrainStatus.OK ? c.horizon : null;
        }
        if (c.fail) {
            error = "Could not compute light data for this location.";
        } else {
            plan = NightCalculator.range(c.lat, c.lon, c.firstDay, nights, z, ps, horizon);
            long idx = c.selectedDay - c.firstDay;
            if (idx >= 0 && idx < plan.size())
                selected = plan.get((int) idx);
            else
                selected = NightCalculator.compute(c.lat, c.lon, c.selectedDay, z, ps,
                        horizon);
        }

        // render
        if (error != null || selected == null) {
            sb.append("date: Night of ").append(CivilDate.label(c.selectedDay)).append('\n');
            banner(sb, GRAY, "NO DATA", error != null ? error : "", WHITE);
            sb.append("(rest of the pane unchanged)\n");
            return sb.toString();
        }
        NightReport n = selected;
        sb.append("date: Night of ").append(CivilDate.label(n.epochDay))
                .append(n.epochDay == c.firstDay ? " (tonight)" : "").append('\n');

        String mission = ps.mission == PlanSettings.Mission.NVG ? "NVG ops" : "Concealment";
        if (n.rating == NightReport.Rating.NONE) {
            String why = n.noNauticalDarkness && ps.windowMode != PlanSettings.WindowMode.CUSTOM
                    ? "No nautical darkness tonight (sun never 12° below the horizon)"
                    : "No rated window tonight";
            banner(sb, GRAY, "NO RATING", why + " · " + ps.standard.label + " · " + mission,
                    WHITE);
        } else {
            int color = colorFor(n.rating);
            String title = n.rating.name() + " · " + levelText(n.level)
                    + (n.terrainApplied ? " (terrain)" : "");
            String sub = Formats.percent(n.hllFraction) + " of " + n.windowLabel + " ("
                    + Formats.time(n.windowStart, z) + "–" + Formats.time(n.windowEnd, z)
                    + ") is HLL · " + ps.standard.label + " · " + mission;
            if (n.terrainApplied)
                sub += "\nDoctrine (flat terrain): " + n.doctrineRating.name() + " · "
                        + levelText(n.doctrineLevel) + " · HLL "
                        + Formats.percent(n.doctrineHllFraction);
            banner(sb, color, title, sub,
                    n.rating == NightReport.Rating.AMBER ? BLACK : WHITE);
        }

        sb.append("banner moon: ").append(moon(n.illumPercent / 100.0, n.waxing, c.lat < 0))
                .append('\n');
        times(sb, n, z, showZulu, allTwilight);
        sb.append("timeline: see timeline.txt\n");
        shadows(sb, n, z);
        notes(sb, n, z, ps, status, horizon, c.terrainMillis);
        plan(sb, plan, selected, c.firstDay, z, horizon != null, c.lat < 0);
        sb.append("standard: ").append(ps.standard.reference
                + (ps.sky != PlanSettings.Sky.CLEAR ? " Sky: " + ps.sky.label + "." : "")
                + (ps.includeNightSky ? " Includes 0.5 mlux starlight/airglow." : ""))
                .append('\n');
        return sb.toString();
    }

    static void banner(StringBuilder sb, int color, String title, String sub, int text) {
        sb.append("banner: bg=").append(argb(color)).append(" text=").append(argb(text))
                .append('\n');
        sb.append("  title: ").append(title).append('\n');
        sb.append("  sub: ").append(esc(sub)).append('\n');
    }

    static int colorFor(NightReport.Rating r) {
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

    static void times(StringBuilder sb, NightReport n, DisplayZone z, boolean zu,
            boolean allTwilight) {
        long ref = n.hasWindow() ? n.windowStart : n.spanStart;
        sb.append("times zone: ").append(z.isUtc() ? "Times in Zulu (UTC)"
                : "Times in " + z.describe(ref) + (zu ? ". Zulu underneath." : "."))
                .append('\n');
        row(sb, "Sunset", time(n.sunset, z, zu), "EENT", time(n.eent, z, zu));
        row(sb, "BMNT", time(n.bmnt, z, zu), "Sunrise", time(n.sunrise, z, zu));
        if (allTwilight) {
            row(sb, "EECT", time(n.eect, z, zu), "BMCT", time(n.bmct, z, zu));
            row(sb, "EEAT", time(n.eeat, z, zu), "BMAT", time(n.bmat, z, zu));
        }
        row(sb, "Moonrise", moon(n, true, z), "Moonset", moon(n, false, z));
        String clears = terrainMoon(n, true, z), hides = terrainMoon(n, false, z);
        if (clears != null || hides != null)
            row(sb, "Clears terrain", clears != null ? clears : "--", "Behind terrain",
                    hides != null ? hides : "--");
        row(sb, "Illum", String.format(Locale.US, "%.0f%% %s", n.illumPercent,
                n.waxing ? "↑" : "↓") + small("\n" + n.phaseName),
                "Moon max",
                Double.isNaN(n.moonMaxAltDeg) ? "--"
                        : n.moonMaxAltDeg < 0 ? "down" + small("\nall window")
                                : Formats.altitude(n.moonMaxAltDeg)
                                        + small("\n@ " + Formats.time(n.moonMaxAltTime, z)));
        row(sb, "Moonlight",
                Double.isNaN(n.peakMoonLux) || n.peakMoonLux <= 0 ? "none"
                        : Formats.lux(n.peakMoonLux)
                                + small("\npeak @ " + Formats.time(n.peakMoonLuxTime, z)),
                "Window",
                n.hasWindow() ? Formats.time(n.windowStart, z) + "–"
                        + Formats.time(n.windowEnd, z) + small("\n" + n.windowLabel)
                        : "none");
    }

    static void row(StringBuilder sb, String l1, String v1, String l2, String v2) {
        sb.append("  row: ").append(l1).append(" = ").append(esc(v1)).append(" | ")
                .append(l2).append(" = ").append(esc(v2)).append('\n');
    }

    static String time(long t, DisplayZone z, boolean zulu) {
        String s = Formats.time(t, z);
        if (zulu && !z.isUtc() && t != NightReport.NONE)
            s += small("\n" + Formats.time(t, DisplayZone.ZULU));
        return s;
    }

    static String moon(NightReport n, boolean rise, DisplayZone z) {
        StringBuilder sb = new StringBuilder();
        for (NightReport.MoonEvent e : n.moonEvents) {
            if (e.rise != rise)
                continue;
            if (sb.length() > 0)
                sb.append("\n");
            sb.append(Formats.time(e.time, z));
            sb.append(small(" @" + Formats.degrees(e.azimuthDeg)));
        }
        if (sb.length() == 0) {
            if (n.moonUpAllSpan)
                sb.append(rise ? "up all night" : "--");
            else if (n.moonDownAllSpan)
                sb.append(rise ? "down all night" : "--");
            else
                sb.append("--");
        }
        return sb.toString();
    }

    static String terrainMoon(NightReport n, boolean rise, DisplayZone z) {
        StringBuilder sb = new StringBuilder();
        for (NightReport.MoonEvent t : n.terrainMoonEvents) {
            if (t.rise != rise)
                continue;
            boolean same = false;
            for (NightReport.MoonEvent e : n.moonEvents)
                same |= e.rise == rise && Math.abs(e.time - t.time) <= 3 * 60000L;
            if (same)
                continue;
            if (sb.length() > 0)
                sb.append("\n");
            sb.append(Formats.time(t.time, z));
            sb.append(small(" @" + Formats.degrees(t.azimuthDeg)));
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    static void shadows(StringBuilder sb, NightReport n, DisplayZone z) {
        if (!n.hasWindow()) {
            sb.append("shadows: hidden\n");
            return;
        }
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
        sb.append("shadows: SHADOWS: ").append(n.shadows.headline()).append(" color=")
                .append(argb(color)).append('\n');
        for (String line : n.shadows.lines(z))
            sb.append("  • ").append(esc(line)).append('\n');
    }

    static void notes(StringBuilder out, NightReport n, DisplayZone z, PlanSettings ps,
            TerrainStatus status, HorizonProfile h, long terrainMillis) {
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
        if (sb.length() == 0) {
            out.append("notes: hidden\n");
        } else {
            out.append("notes:\n");
            for (String line : sb.toString().trim().split("\n", -1))
                out.append("  ").append(line).append('\n');
        }
    }

    static void plan(StringBuilder sb, List<NightReport> plan, NightReport selected,
            long firstDay, DisplayZone z, boolean terrain, boolean southern) {
        sb.append("plan header: ").append(plan.size()).append("-NIGHT PLAN · times ")
                .append(z.suffix(selected.spanStart)).append(terrain ? " · terrain" : "")
                .append('\n');
        planRow(sb, "Night", "Light", TRANSPARENT, LTGRAY, "Illum", "Rise / Set", "HLL", null,
                false);
        for (NightReport n : plan) {
            String chip = n.rating == NightReport.Rating.NONE ? "N/A" : levelChip(n.level);
            planRow(sb, CivilDate.weekday(n.epochDay) + " " + CivilDate.shortLabel(n.epochDay),
                    chip, colorFor(n.rating),
                    n.rating == NightReport.Rating.AMBER ? BLACK : WHITE,
                    String.format(Locale.US, "%.0f%%%s", n.illumPercent, n.waxing ? "↑" : "↓"),
                    moonSummary(n, z),
                    Double.isNaN(n.hllFraction) ? "--" : Formats.percent(n.hllFraction),
                    moon(n.illumPercent / 100.0, n.waxing, southern),
                    n.epochDay == selected.epochDay);
        }
    }

    static void planRow(StringBuilder sb, String date, String chip, int chipColor,
            int chipText, String illum, String moon, String hll, String miniMoon,
            boolean selected) {
        sb.append("  plan: ").append(date).append(" | ").append(chip).append(" bg=")
                .append(argb(chipColor)).append(" text=").append(argb(chipText)).append(" | ")
                .append(illum).append(" | ").append(moon).append(" | ").append(hll);
        if (miniMoon != null)
            sb.append(" | moon ").append(miniMoon);
        if (selected)
            sb.append(" | row bg=").append(argb(0x33FFFFFF));
        sb.append('\n');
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

    /** MoonPhaseView.setPhase: what it is told to draw. */
    static String moon(double fraction, boolean waxing, boolean southern) {
        double f = Math.max(0, Math.min(1, fraction));
        return String.format(Locale.US, "\"Moon %.0f%% illuminated, %s\"", f * 100,
                waxing ? "waxing" : "waning") + " southern=" + southern;
    }

    static String small(String s) {
        return "{small:" + s + "}";
    }

    static String esc(String s) {
        return s.replace("\n", "\\n");
    }

    static String argb(int c) {
        return String.format(Locale.US, "#%08X", c);
    }

    static List<String> lines(String s) {
        List<String> l = new ArrayList<>();
        Collections.addAll(l, s.split("\n", -1));
        return l;
    }
}
