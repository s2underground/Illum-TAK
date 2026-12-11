package com.atakmap.android.illum.plugin.core;

import java.util.Locale;

/**
 * What the timeline strip and the moon pictures draw, written as text for
 * the golden snapshot.
 *
 * <p>Refactor step 1: a transcription of {@code ui/TimelineView} (setData,
 * onDraw) and {@code ui/MoonPhaseView} (onDraw) as released in 1.1.1, with
 * the Canvas calls written out instead of drawn. Consecutive samples that
 * paint the same colour are merged into one run so the file stays short.
 * Step 4 turns these drawings into data from the core; the golden files
 * must then come out unchanged.
 */
final class TimelineSpec {

    static final int DAY = 0xFF4F6B85, CIVIL = 0xFF34485C, NAUT = 0xFF243241,
            ASTRO = 0xFF18212B, NIGHT = 0xFF0E1319;
    static final int MOON = 0xFFFFF59D;
    static final int MOON_HIDDEN = 0xFF6D6A4C;

    private TimelineSpec() {
    }

    /**
     * TimelineView.onDraw for a view of w x h pixels.
     *
     * @param dp display density (pixels per dp)
     */
    static String draw(NightReport n, DisplayZone zone, PlanSettings settings, int w, int h,
            float dp) {
        StringBuilder sb = new StringBuilder();
        sb.append("view ").append(w).append('x').append(h).append(" px, density ")
                .append(Golden.num(dp, 2)).append('\n');
        sb.append("  clear #FF000000\n");
        if (n == null || n.sampleLux == null || w <= 0)
            return sb.toString();

        // setData: event labels, time-sorted (insertion sort, as the view)
        long[] eventTimes = new long[16];
        String[] eventNames = new String[16];
        int eventCount = 0;
        long[] ts = { n.sunset, n.eent, n.bmnt, n.sunrise };
        String[] nm = { "SS", "EENT", "BMNT", "SR" };
        for (int i = 0; i < 4; i++)
            if (ts[i] != NightReport.NONE && eventCount < 16) {
                eventTimes[eventCount] = ts[i];
                eventNames[eventCount++] = nm[i];
            }
        for (NightReport.MoonEvent m : n.moonEvents)
            if (m.time != NightReport.NONE && eventCount < 16) {
                eventTimes[eventCount] = m.time;
                eventNames[eventCount++] = m.rise ? "MR" : "MS";
            }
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
        sb.append("  range ").append(Dump.iso(t0)).append(" .. ").append(Dump.iso(t1))
                .append('\n');

        float labelH = 13 * dp, moonH = 5 * dp, hllH = 7 * dp, axisH = 13 * dp;
        float chartTop = labelH + moonH, chartBot = h - hllH - axisH;
        if (chartBot <= chartTop) {
            sb.append("  (too short to draw)\n");
            return sb.toString();
        }
        sb.append("  bands: label 0..").append(f(labelH)).append(" moon ").append(f(labelH))
                .append("..").append(f(labelH + moonH)).append(" chart ").append(f(chartTop))
                .append("..").append(f(chartBot)).append(" stoplight ").append(f(chartBot))
                .append("..").append(f(chartBot + hllH)).append('\n');

        int count = n.sampleLux.length;
        boolean nvg = settings.mission == PlanSettings.Mission.NVG;
        int good = 0xFF2E7D32, bad = 0xFFC62828;

        Runs sky = new Runs("sky", labelH, chartBot);
        Runs moon = new Runs("moon", labelH, labelH + moonH);
        Runs light = new Runs("stoplight", chartBot, chartBot + hllH);
        for (int i = 0; i < count; i++) {
            long ta = n.sampleTime(i), tb = ta + n.sampleStep;
            if (tb < t0 || ta > t1) {
                sky.gap();
                moon.gap();
                light.gap();
                continue;
            }
            float xa = x(ta, t0, t1, w), xb = x(tb, t0, t1, w) + 0.5f;
            sky.add(xa, xb, sky(n.sampleSunAlt[i]));
            if (n.sampleMoonAlt[i] > 0) {
                boolean visible = n.sampleMoonVisible == null || n.sampleMoonVisible[i];
                moon.add(xa, xb, visible ? MOON : MOON_HIDDEN);
            } else {
                moon.gap();
            }
            boolean hll = n.sampleHll[i];
            light.add(xa, xb, hll == nvg ? good : bad);
        }
        sb.append(sky.text()).append(moon.text()).append(light.text());

        // lux curve
        StringBuilder pts = new StringBuilder();
        int np = 0;
        String first = null, last = null;
        float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int i = 0; i < count; i++) {
            long t = n.sampleTime(i);
            if (t < t0 || t > t1)
                continue;
            float px = x(t, t0, t1, w);
            float py = y(n.sampleLux[i], chartTop, chartBot);
            String p = f(px) + "," + f(py);
            if (first == null)
                first = p;
            last = p;
            pts.append(p).append(' ');
            np++;
            minY = Math.min(minY, py);
            maxY = Math.max(maxY, py);
        }
        sb.append("  lux path #FFFFFFFF width ").append(f(1.6f * dp)).append(": ").append(np)
                .append(" points");
        if (np > 0)
            sb.append(" from ").append(first).append(" to ").append(last).append(" y ")
                    .append(f(minY)).append("..").append(f(maxY)).append(" crc ")
                    .append(Dump.crc(pts.toString()));
        sb.append('\n');

        if (settings.standard.method == LightStandard.Method.LUX) {
            float ty = y(settings.standard.luxThreshold, chartTop, chartBot);
            sb.append("  threshold dashed #CCFFFFFF y=").append(f(ty)).append(" label \"")
                    .append(Formats.lux(settings.standard.luxThreshold)).append("\" right at ")
                    .append(f(w - 2 * dp)).append(',').append(f(ty - 2 * dp)).append('\n');
        }

        if (n.hasWindow()) {
            float ws = x(n.windowStart, t0, t1, w), we = x(n.windowEnd, t0, t1, w);
            if (ws > 0)
                sb.append("  dim #88000000 0..").append(f(Math.min(ws, w))).append('\n');
            if (we < w)
                sb.append("  dim #88000000 ").append(f(Math.max(we, 0))).append("..")
                        .append(w).append('\n');
            if (ws >= 0 && ws <= w)
                sb.append("  bracket #FF4DD0E1 x=").append(f(ws)).append('\n');
            if (we >= 0 && we <= w)
                sb.append("  bracket #FF4DD0E1 x=").append(f(we)).append('\n');
        }

        float lastX = -1000;
        for (int i = 0; i < eventCount; i++) {
            long t = eventTimes[i];
            if (t < t0 || t > t1)
                continue;
            float px = x(t, t0, t1, w);
            sb.append("  event ").append(eventNames[i]).append(" tick x=").append(f(px));
            if (px - lastX > 30 * dp) {
                float tx = Math.max(14 * dp, Math.min(w - 14 * dp, px));
                sb.append(" label at ").append(f(tx));
                lastX = px;
            }
            sb.append('\n');
        }

        long hour = 3600000L;
        long off = zone.offsetMillis(t0);
        long firstHour = ((t0 + off + hour - 1) / hour) * hour - off;
        int every = w / dp < 260 ? 3 : 2;
        StringBuilder ticks = new StringBuilder(), labels = new StringBuilder();
        for (long t = firstHour; t <= t1; t += hour) {
            float px = x(t, t0, t1, w);
            ticks.append(f(px)).append(' ');
            String hh = Formats.hhmm(t, zone).substring(0, 2);
            int hv = Integer.parseInt(hh);
            if (hv % every == 0 && px > 8 * dp && px < w - 8 * dp)
                labels.append(hh).append('@').append(f(px)).append(' ');
        }
        sb.append("  hour ticks: ").append(ticks.toString().trim()).append('\n');
        sb.append("  hour labels (every ").append(every).append(" h): ")
                .append(labels.toString().trim()).append('\n');
        return sb.toString();
    }

    /** Merges same-colour neighbouring rectangles of one strip. */
    static final class Runs {
        final String name;
        final float top, bottom;
        final StringBuilder sb = new StringBuilder();
        boolean open;
        float start, end;
        int color;

        Runs(String name, float top, float bottom) {
            this.name = name;
            this.top = top;
            this.bottom = bottom;
        }

        void add(float xa, float xb, int c) {
            if (open && c == color) {
                end = xb;
                return;
            }
            gap();
            open = true;
            start = xa;
            end = xb;
            color = c;
        }

        void gap() {
            if (!open)
                return;
            sb.append("    ").append(PaneSpec.argb(color)).append(' ').append(f(start))
                    .append("..").append(f(end)).append('\n');
            open = false;
        }

        String text() {
            gap();
            return "  " + name + " " + f(top) + ".." + f(bottom) + ":\n" + sb;
        }
    }

    static float x(long t, long t0, long t1, int w) {
        return (float) ((t - t0) / (double) (t1 - t0) * w);
    }

    static float y(double lux, float top, float bot) {
        double l = Math.log10(Math.max(1e-4, Math.min(1.0, lux)));
        double f = (l + 4.0) / 4.0;
        return (float) (bot - f * (bot - top));
    }

    static int sky(float sunAlt) {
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

    static String f(float v) {
        return Golden.num(v, 2);
    }

    /**
     * MoonPhaseView.onDraw for a w x h pixel view after setPhase(fraction,
     * waxing, southern).
     */
    static String moon(double fraction, boolean waxing, boolean southern, float w, float h,
            float density) {
        double fr = Math.max(0, Math.min(1, fraction));
        float rimW = Math.max(1f, density);
        float r = Math.min(w, h) / 2f - rimW;
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US, "moon %sx%s px f=%s %s%s: ", f(w), f(h),
                Golden.num(fr, 4), waxing ? "waxing" : "waning", southern ? " south" : ""));
        if (r <= 1)
            return sb.append("nothing drawn\n").toString();
        float cx = w / 2f, cy = h / 2f;
        sb.append("disk c=").append(f(cx)).append(',').append(f(cy)).append(" r=").append(f(r))
                .append(" #FF262B33");
        if (fr > 0.005) {
            sb.append(waxing == southern ? ", mirrored" : "");
            if (fr >= 0.995) {
                sb.append(", lit full disk");
            } else {
                float e = (float) (r * Math.abs(2 * fr - 1));
                sb.append(", lit right half + terminator half-width ").append(f(e))
                        .append(fr > 0.5 ? " bulging out (gibbous)" : " bulging in (crescent)");
            }
            sb.append(" #FFF2EEDB");
        } else {
            sb.append(", unlit");
        }
        sb.append(", rim #FF6B7380 width ").append(f(rimW)).append('\n');
        return sb.toString();
    }
}
