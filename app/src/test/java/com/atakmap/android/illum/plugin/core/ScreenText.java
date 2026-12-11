package com.atakmap.android.illum.plugin.core;

import com.atakmap.android.illum.plugin.core.screen.Banner;
import com.atakmap.android.illum.plugin.core.screen.Cells;
import com.atakmap.android.illum.plugin.core.screen.Item;
import com.atakmap.android.illum.plugin.core.screen.MoonPicture;
import com.atakmap.android.illum.plugin.core.screen.NightPlan;
import com.atakmap.android.illum.plugin.core.screen.PaneScreen;
import com.atakmap.android.illum.plugin.core.screen.PictureItem;
import com.atakmap.android.illum.plugin.core.screen.PlanRow;
import com.atakmap.android.illum.plugin.core.screen.Screen;
import com.atakmap.android.illum.plugin.core.screen.Styled;
import com.atakmap.android.illum.plugin.core.screen.Text;

import java.util.Map;
import java.util.TimeZone;

/**
 * Writes what the Illum pane shows as text for the golden snapshot, in the
 * format of step 1's PaneSpec (a transcription of the 1.1.1 IllumPane). Since
 * step 4 the text is made from the core's {@link PaneScreen}, the data the
 * Android pane renders, so pane.txt staying the same shows the pane did not
 * change. Text the pane shows small and grey is written {@code {small:...}}.
 */
final class ScreenText {

    private ScreenText() {
    }

    /** One pane state: the pane's inputs plus the compute thread's results. */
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
        /** For OK: the profile; NO_DATA/ERROR: none. */
        PaneScreen.TerrainStatus terrainStatus = PaneScreen.TerrainStatus.OFF;
        HorizonProfile horizon;
        long terrainMillis;
        /** Make the computation fail, as a RuntimeException would. */
        boolean fail;
    }

    /** What IllumPane.recompute and compute do, then the core's screen. */
    static String render(Case c) {
        Map<String, ?> all = c.prefs;
        PaneScreen.Input in = new PaneScreen.Input();
        in.lat = c.lat;
        in.lon = c.lon;
        in.settings = IllumPrefs.settings(all);
        int nights = IllumPrefs.planNights(all);
        in.showZulu = IllumPrefs.showZulu(all);
        in.allTwilight = IllumPrefs.allTwilight(all);
        in.zone = IllumPrefs.zone(all, c.lat, c.lon, c.selfLat, c.selfLon, c.deviceZone,
                c.nowUtc, c.map);
        in.firstDay = c.firstDay;
        in.selectedDay = c.selectedDay;
        if (IllumPrefs.terrain(all)) {
            in.terrainStatus = c.terrainStatus;
            in.horizon = c.terrainStatus == PaneScreen.TerrainStatus.OK ? c.horizon : null;
            in.terrainMillis = c.terrainMillis;
        }
        in.plan = c.fail ? NightPlan.failed(new RuntimeException("test"))
                : NightPlan.compute(c.lat, c.lon, c.firstDay, nights, c.selectedDay, in.zone,
                        in.settings, in.horizon);

        StringBuilder sb = new StringBuilder();
        sb.append("location: ").append(PaneScreen.placeText(c.placeName)).append(" | ")
                .append(PaneScreen.coordText(c.lat, c.lon)).append('\n');
        PaneScreen pane = PaneScreen.build(in);
        Screen screen = pane.screen;
        sb.append("date: ").append(((Text) screen.slot("date")).text).append('\n');
        banner(sb, (Banner) screen.slot("banner"));
        if (pane.partial)
            return sb.append("(rest of the pane unchanged)\n").toString();
        sb.append("times zone: ").append(((Text) screen.slot("times_zone")).text)
                .append('\n');
        for (Item it : screen.items())
            if (it instanceof Cells) {
                Cells r = (Cells) it;
                sb.append("  row: ").append(styled(r.cells.get(0).text)).append(" = ")
                        .append(esc(styled(r.cells.get(1).text))).append(" | ")
                        .append(styled(r.cells.get(2).text)).append(" = ")
                        .append(esc(styled(r.cells.get(3).text))).append('\n');
            }
        if (screen.slot("timeline") instanceof PictureItem)
            sb.append("timeline: see timeline.txt\n");
        Text title = (Text) screen.slot("shadows_title");
        if (title == null) {
            sb.append("shadows: hidden\n");
        } else {
            sb.append("shadows: ").append(title.text).append(" color=").append(title.ink)
                    .append('\n');
            String lines = ((Text) screen.slot("shadows_lines")).text;
            if (!lines.isEmpty())
                for (String line : lines.split("\n", -1))
                    sb.append("  ").append(esc(line)).append('\n');
        }
        Text notes = (Text) screen.slot("notes");
        if (notes == null) {
            sb.append("notes: hidden\n");
        } else {
            sb.append("notes:\n");
            for (String line : notes.text.split("\n", -1))
                sb.append("  ").append(line).append('\n');
        }
        sb.append("plan header: ").append(((Text) screen.slot("plan_header")).text)
                .append('\n');
        for (Item it : screen.items())
            if (it instanceof PlanRow) {
                PlanRow p = (PlanRow) it;
                sb.append("  plan: ").append(p.date).append(" | ").append(p.chip).append(" bg=")
                        .append(p.chipBackground).append(" text=").append(p.chipText)
                        .append(" | ").append(p.illum).append(" | ").append(p.moon)
                        .append(" | ").append(p.hll);
                if (p.miniMoon != null)
                    sb.append(" | moon ").append(moon(p.miniMoon));
                if (p.background != null)
                    sb.append(" | row bg=").append(p.background);
                sb.append('\n');
            }
        sb.append("standard: ").append(((Text) screen.slot("standard")).text).append('\n');
        return sb.toString();
    }

    static void banner(StringBuilder sb, Banner b) {
        sb.append("banner: bg=").append(b.background).append(" text=").append(b.text)
                .append('\n');
        sb.append("  title: ").append(b.title).append('\n');
        sb.append("  sub: ").append(esc(b.sub)).append('\n');
        if (b.moon != null)
            sb.append("banner moon: ").append(moon(b.moon)).append('\n');
    }

    static String styled(Styled s) {
        StringBuilder sb = new StringBuilder();
        for (Styled.Run r : s.runs())
            sb.append(r.small() ? "{small:" + r.text + "}" : r.text);
        return sb.toString();
    }

    /** What the moon view is told to draw. */
    static String moon(MoonPicture m) {
        return "\"" + m.description() + "\" southern=" + m.southern;
    }

    static String esc(String s) {
        return s.replace("\n", "\\n");
    }

}
