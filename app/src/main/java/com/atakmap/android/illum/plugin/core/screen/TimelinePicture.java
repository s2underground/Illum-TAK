package com.atakmap.android.illum.plugin.core.screen;

import com.atakmap.android.illum.plugin.core.DisplayZone;
import com.atakmap.android.illum.plugin.core.Formats;
import com.atakmap.android.illum.plugin.core.LightStandard;
import com.atakmap.android.illum.plugin.core.NightReport;
import com.atakmap.android.illum.plugin.core.PlanSettings;
import com.atakmap.android.illum.plugin.core.draw.Drawing;
import com.atakmap.android.illum.plugin.core.draw.Pen;
import com.atakmap.android.illum.plugin.core.draw.Picture;

/**
 * One night as a horizontal strip:
 * <ul>
 * <li>background shaded by sun altitude (day, civil, nautical, astronomical, night)</li>
 * <li>top strip: moon above the horizon (dimmer while hidden behind terrain)</li>
 * <li>white curve: estimated illuminance, log scale 0.1 mlux to 1 lux; dashed line = HLL
 * threshold</li>
 * <li>bottom strip: stoplight colour per moment (HLL / LLL for the mission)</li>
 * <li>cyan brackets: the rated window; outside it is dimmed</li>
 * <li>event labels along the top, hours along the bottom</li>
 * </ul>
 * Moved from 1.1.1's Android TimelineView (refactor step 4): same geometry,
 * colours and order, now as a {@link Drawing} any host can replay.
 */
public final class TimelinePicture implements Picture {

    public static final int DAY = 0xFF4F6B85, CIVIL = 0xFF34485C, NAUT = 0xFF243241,
            ASTRO = 0xFF18212B, NIGHT = 0xFF0E1319;
    public static final int MOON = 0xFFFFF59D;
    public static final int MOON_HIDDEN = 0xFF6D6A4C;
    public static final int GOOD = 0xFF2E7D32, BAD = 0xFFC62828;

    private final NightReport night;
    private final DisplayZone zone;
    private final PlanSettings settings;
    private final long[] eventTimes = new long[16];
    private final String[] eventNames = new String[16];
    private int eventCount;

    public TimelinePicture(NightReport n, DisplayZone z, PlanSettings s) {
        night = n;
        zone = z == null ? DisplayZone.ZULU : z;
        settings = s == null ? PlanSettings.defaults() : s;
        if (n != null) {
            addEvent(n.sunset, "SS");
            addEvent(n.eent, "EENT");
            addEvent(n.bmnt, "BMNT");
            addEvent(n.sunrise, "SR");
            for (NightReport.MoonEvent m : n.moonEvents)
                addEvent(m.time, m.rise ? "MR" : "MS");
            // time-sort (insertion sort: stable, so equal times keep this order)
            for (int i = 1; i < eventCount; i++) {
                for (int j = i; j > 0 && eventTimes[j] < eventTimes[j - 1]; j--) {
                    long tt = eventTimes[j];
                    eventTimes[j] = eventTimes[j - 1];
                    eventTimes[j - 1] = tt;
                    String nn = eventNames[j];
                    eventNames[j] = eventNames[j - 1];
                    eventNames[j - 1] = nn;
                }
            }
        }
    }

    private void addEvent(long t, String name) {
        if (t == NightReport.NONE || eventCount >= eventTimes.length)
            return;
        eventTimes[eventCount] = t;
        eventNames[eventCount] = name;
        eventCount++;
    }

    @Override
    public String description() {
        return "Night illumination timeline";
    }

    /** Where things go for a picture of a given size; null when nothing is plotted. */
    public static final class Layout {
        /** Time at the left and right edges. */
        public final long t0, t1;
        public final float labelH, moonH, hllH, axisH, chartTop, chartBot;
        /** Hour labels every this many hours. */
        public final int every;
        /** False when the picture is too short for the chart. */
        public final boolean fits;

        Layout(long t0, long t1, float dp, int w, int h) {
            this.t0 = t0;
            this.t1 = t1;
            labelH = 13 * dp;
            moonH = 5 * dp;
            hllH = 7 * dp;
            axisH = 13 * dp;
            chartTop = labelH + moonH;
            chartBot = h - hllH - axisH;
            fits = chartBot > chartTop;
            every = w / dp < 260 ? 3 : 2;
        }
    }

    public Layout layout(int w, int h, float dp) {
        NightReport n = night;
        if (n == null || n.sampleLux == null || w <= 0)
            return null;
        // visible range: an hour either side of sunset/sunrise when they exist
        long t0 = n.sunset != NightReport.NONE
                ? Math.max(n.spanStart, n.sunset - 3600000L)
                : n.spanStart;
        long t1 = n.sunrise != NightReport.NONE
                ? Math.min(n.spanEnd, n.sunrise + 3600000L)
                : n.spanEnd;
        if (t1 <= t0) {
            t0 = n.spanStart;
            t1 = n.spanEnd;
        }
        return new Layout(t0, t1, dp, w, h);
    }

    @Override
    public Drawing draw(int w, int h, float dp, float sp) {
        Drawing d = new Drawing(w, h, description());
        d.clear("background", 0xFF000000);
        NightReport n = night;
        Layout lay = layout(w, h, dp);
        if (lay == null || !lay.fits)
            return d;
        long t0 = lay.t0, t1 = lay.t1;
        float labelH = lay.labelH, moonH = lay.moonH, hllH = lay.hllH;
        float chartTop = lay.chartTop, chartBot = lay.chartBot;

        int count = n.sampleLux.length;
        boolean nvg = settings.mission == PlanSettings.Mission.NVG;
        Pen stroke = Pen.stroke(0xFFFFFFFF, 1.6f * dp).smoothed();
        Pen text = Pen.fill(0xFFFFFFFF).smoothed().text(10 * sp, Pen.Align.CENTER);

        // background, moon strip, stoplight strip
        for (int i = 0; i < count; i++) {
            long ta = n.sampleTime(i), tb = ta + n.sampleStep;
            if (tb < t0 || ta > t1)
                continue;
            float xa = x(ta, t0, t1, w), xb = x(tb, t0, t1, w) + 0.5f;
            d.rect("sky", Pen.fill(sky(n.sampleSunAlt[i])), xa, labelH, xb, chartBot);
            if (n.sampleMoonAlt[i] > 0) {
                // dim when the moon is up but hidden behind terrain
                boolean visible = n.sampleMoonVisible == null || n.sampleMoonVisible[i];
                d.rect("moon", Pen.fill(visible ? MOON : MOON_HIDDEN), xa, labelH, xb,
                        labelH + moonH);
            }
            boolean hll = n.sampleHll[i];
            d.rect("stoplight", Pen.fill(hll == nvg ? GOOD : BAD), xa, chartBot, xb,
                    chartBot + hllH);
        }

        // lux curve, log scale 1e-4 .. 1 lux
        float[] xy = new float[2 * count];
        int np = 0;
        for (int i = 0; i < count; i++) {
            long t = n.sampleTime(i);
            if (t < t0 || t > t1)
                continue;
            xy[2 * np] = x(t, t0, t1, w);
            xy[2 * np + 1] = y(n.sampleLux[i], chartTop, chartBot);
            np++;
        }
        float[] pts = new float[2 * np];
        System.arraycopy(xy, 0, pts, 0, pts.length);
        d.polyline("lux", stroke, pts);

        // HLL threshold line (lux method)
        if (settings.standard.method == LightStandard.Method.LUX) {
            float ty = y(settings.standard.luxThreshold, chartTop, chartBot);
            d.line("threshold", Pen.stroke(0xCCFFFFFF, 1f * dp).smoothed().dashed(4 * dp,
                    3 * dp), 0, ty, w, ty);
            d.text("threshold", text.color(0xCCFFFFFF).aligned(Pen.Align.RIGHT),
                    Formats.lux(settings.standard.luxThreshold), w - 2 * dp, ty - 2 * dp);
        }

        // dim outside the rated window, then bracket it
        if (n.hasWindow()) {
            Pen dim = Pen.fill(0x88000000);
            float ws = x(n.windowStart, t0, t1, w), we = x(n.windowEnd, t0, t1, w);
            if (ws > 0)
                d.rect("dim", dim, 0, labelH, Math.min(ws, w), chartBot);
            if (we < w)
                d.rect("dim", dim, Math.max(we, 0), labelH, w, chartBot);
            Pen bracket = stroke.color(0xFF4DD0E1);
            if (ws >= 0 && ws <= w)
                d.line("bracket", bracket, ws, labelH, ws, chartBot + hllH);
            if (we >= 0 && we <= w)
                d.line("bracket", bracket, we, labelH, we, chartBot + hllH);
        }

        // event labels along the top
        float lastX = -1000;
        for (int i = 0; i < eventCount; i++) {
            long t = eventTimes[i];
            if (t < t0 || t > t1)
                continue;
            float px = x(t, t0, t1, w);
            String tag = "event:" + eventNames[i];
            d.line(tag, text, px, labelH - 2 * dp, px, labelH + moonH);
            if (px - lastX > 30 * dp) {
                float tx = Math.max(14 * dp, Math.min(w - 14 * dp, px));
                d.text(tag, text, eventNames[i], tx, labelH - 3 * dp);
                lastX = px;
            }
        }

        // hour ticks along the bottom
        Pen hours = text.color(0xFFBDBDBD);
        long hour = 3600000L;
        long off = zone.offsetMillis(t0);
        long first = ((t0 + off + hour - 1) / hour) * hour - off;
        int every = lay.every;
        for (long t = first; t <= t1; t += hour) {
            float px = x(t, t0, t1, w);
            d.line("hour", hours, px, chartBot + hllH, px, chartBot + hllH + 3 * dp);
            String hh = Formats.hhmm(t, zone).substring(0, 2);
            int hv = Integer.parseInt(hh);
            if (hv % every == 0 && px > 8 * dp && px < w - 8 * dp)
                d.text("hour", hours, hh, px, h - 2 * dp);
        }
        return d;
    }

    static float x(long t, long t0, long t1, int w) {
        return (float) ((t - t0) / (double) (t1 - t0) * w);
    }

    static float y(double lux, float top, float bot) {
        double l = Math.log10(Math.max(1e-4, Math.min(1.0, lux)));
        double f = (l + 4.0) / 4.0; // 0 at 1e-4, 1 at 1 lux
        return (float) (bot - f * (bot - top));
    }

    public static int sky(float sunAlt) {
        if (sunAlt > -0.833f)
            return DAY;
        if (sunAlt > -6f)
            return CIVIL;
        if (sunAlt > -12f)
            return NAUT;
        if (sunAlt > -18f)
            return ASTRO;
        return NIGHT;
    }
}
