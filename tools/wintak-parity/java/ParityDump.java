import com.atakmap.android.illum.plugin.core.CivilDate;
import com.atakmap.android.illum.plugin.core.DisplayZone;
import com.atakmap.android.illum.plugin.core.Ephemeris;
import com.atakmap.android.illum.plugin.core.Formats;
import com.atakmap.android.illum.plugin.core.HorizonProfile;
import com.atakmap.android.illum.plugin.core.IllumPrefs;
import com.atakmap.android.illum.plugin.core.LightStandard;
import com.atakmap.android.illum.plugin.core.NightCalculator;
import com.atakmap.android.illum.plugin.core.NightReport;
import com.atakmap.android.illum.plugin.core.PlanSettings;
import com.atakmap.android.illum.plugin.core.ShadowOutlook;
import com.atakmap.android.illum.plugin.core.SkyState;
import com.atakmap.android.illum.plugin.core.TzMap;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.FileReader;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Runs Illum's Android (Java) core over cases.tsv and writes one line per
 * field: id TAB field TAB value. Dump.cs does the same for the WinTAK (C#)
 * core; compare.py lines the two up. Keep the two files in step: same field
 * names, same order, same number formats.
 *
 * Usage: java ParityDump cases.tsv tzmap.bin out.tsv
 */
public final class ParityDump {

    static PrintWriter out;
    static String id;

    public static void main(String[] args) throws IOException {
        Locale.setDefault(Locale.US);
        TzMap map;
        try (FileInputStream in = new FileInputStream(args[1])) {
            map = TzMap.read(in);
        }
        out = new PrintWriter(new OutputStreamWriter(new FileOutputStream(args[2]),
                StandardCharsets.UTF_8));
        int cases = 0;
        try (BufferedReader r = new BufferedReader(new FileReader(args[0], StandardCharsets.UTF_8))) {
            String line = r.readLine(); // header
            while ((line = r.readLine()) != null) {
                if (line.trim().isEmpty())
                    continue;
                runCase(line.split("\t", -1), map);
                cases++;
            }
        }
        ephemeris();
        tzmap(map);
        letters();
        formats();
        out.close();
        System.err.println("java: " + cases + " cases");
    }

    // ------------------------------------------------------------------
    // Cases

    static void runCase(String[] c, TzMap map) {
        id = c[0];
        double lat = Double.parseDouble(c[1]), lon = Double.parseDouble(c[2]);
        String[] ymd = c[3].split("-");
        long day = CivilDate.fromCivil(Integer.parseInt(ymd[0]), Integer.parseInt(ymd[1]),
                Integer.parseInt(ymd[2]));
        DisplayZone zone = zone(c[4], lat, lon, map);
        PlanSettings ps = new PlanSettings.Builder()
                .standard(standard(c[5]))
                .mission(PlanSettings.Mission.valueOf(c[6]))
                .window(PlanSettings.WindowMode.valueOf(c[7]))
                .customWindow(Integer.parseInt(c[8]), Integer.parseInt(c[9]))
                .tolerance(Double.parseDouble(c[10]))
                .sky(PlanSettings.Sky.valueOf(c[11]))
                .includeNightSky("1".equals(c[12]))
                .sampleMinutes(Integer.parseInt(c[13]))
                .build();
        HorizonProfile horizon = terrain(c[14], lat, lon);
        if (c[14].startsWith("ground:") || c[14].startsWith("skyline:"))
            horizon(horizon);

        NightReport n = NightCalculator.compute(lat, lon, day, zone, ps, horizon);
        long mid = n.spanStart + (n.spanEnd - n.spanStart) / 2;
        put("label", CivilDate.label(day));
        put("nightOf.mid", NightCalculator.nightOf(mid, lon));
        put("zone.isUtc", zone.isUtc());
        for (long t : new long[] { n.spanStart, mid, n.spanEnd }) {
            String at = t == n.spanStart ? "start" : t == mid ? "mid" : "end";
            put("zone.offset@" + at, zone.offsetMillis(t));
            put("zone.suffix@" + at, zone.suffix(t));
            put("zone.describe@" + at, zone.describe(t));
        }
        put("spanStart", n.spanStart);
        put("spanEnd", n.spanEnd);
        String[] names = { "sunset", "eect", "eent", "eeat", "bmat", "bmnt", "bmct", "sunrise" };
        long[] times = { n.sunset, n.eect, n.eent, n.eeat, n.bmat, n.bmnt, n.bmct, n.sunrise };
        for (int i = 0; i < names.length; i++) {
            put(names[i], times[i]);
            put(names[i] + ".text", Formats.timeWithZulu(times[i], zone, true));
        }
        put("noNauticalDarkness", n.noNauticalDarkness);
        put("allNauticalDark", n.allNauticalDark);
        put("sunUpAllSpan", n.sunUpAllSpan);
        put("sunDownAllSpan", n.sunDownAllSpan);
        moonEvents("moonEvents", n.moonEvents, zone);
        put("moonUpAllSpan", n.moonUpAllSpan);
        put("moonDownAllSpan", n.moonDownAllSpan);
        put("illumPercent", n.illumPercent);
        put("waxing", n.waxing);
        put("phaseName", n.phaseName);
        put("refTime", n.refTime);
        put("hasWindow", n.hasWindow());
        put("windowStart", n.windowStart);
        put("windowEnd", n.windowEnd);
        put("windowLabel", n.windowLabel);
        put("window.text", Formats.time(n.windowStart, zone) + "–" + Formats.time(n.windowEnd, zone));
        put("hllFraction", n.hllFraction);
        put("hllFraction.text", Formats.percent(n.hllFraction));
        put("lowMoonFraction", n.lowMoonFraction);
        put("peakLux", n.peakLux);
        put("peakLux.text", Formats.lux(n.peakLux));
        put("minLux", n.minLux);
        put("minLux.text", Formats.lux(n.minLux));
        put("peakLuxTime", n.peakLuxTime);
        put("peakMoonLux", n.peakMoonLux);
        put("peakMoonLuxTime", n.peakMoonLuxTime);
        put("moonMaxAltDeg", n.moonMaxAltDeg);
        put("moonMaxAlt.text", Formats.altitude(n.moonMaxAltDeg));
        put("moonMaxAltTime", n.moonMaxAltTime);
        put("firstHll", n.firstHll);
        put("lastHll", n.lastHll);
        put("hllPeriods.count", n.hllPeriods.size());
        for (int i = 0; i < n.hllPeriods.size(); i++) {
            NightReport.HllPeriod p = n.hllPeriods.get(i);
            String k = "hllPeriods[" + i + "]";
            put(k + ".start", p.start);
            put(k + ".end", p.end);
            put(k + ".twilightOnly", p.twilightOnly);
        }
        put("level", n.level.name());
        put("rating", n.rating.name());
        put("terrainApplied", n.terrainApplied);
        moonEvents("terrainMoonEvents", n.terrainMoonEvents, zone);
        put("doctrineLevel", n.doctrineLevel.name());
        put("doctrineRating", n.doctrineRating.name());
        put("doctrineHllFraction", n.doctrineHllFraction);
        ShadowOutlook s = n.shadows;
        put("shadows.level", s.level.name());
        put("shadows.longFraction", s.longFraction);
        put("shadows.castFraction", s.castFraction);
        put("shadows.terrainFraction", s.terrainFraction);
        put("shadows.segments.count", s.segments.size());
        for (int i = 0; i < s.segments.size(); i++) {
            ShadowOutlook.Segment g = s.segments.get(i);
            String k = "shadows.segments[" + i + "]";
            put(k + ".start", g.start);
            put(k + ".end", g.end);
            put(k + ".kind", g.kind.name());
            put(k + ".moonAzDeg", g.moonAzDeg);
            put(k + ".glare", g.glare);
        }
        put("shadows.headline", s.headline());
        List<String> lines = s.lines(zone);
        for (int i = 0; i < lines.size(); i++)
            put("shadows.lines[" + i + "]", lines.get(i));
        put("clockChange", String.valueOf(Formats.clockChange(n, zone)));
        put("sampleStep", n.sampleStep);
        put("samples.count", n.sampleLux.length);
        floats("sampleLux", n.sampleLux);
        floats("sampleSunAlt", n.sampleSunAlt);
        floats("sampleMoonAlt", n.sampleMoonAlt);
        bools("sampleHll", n.sampleHll);
        bools("sampleMoonVisible", n.sampleMoonVisible);
    }

    static void moonEvents(String key, List<NightReport.MoonEvent> list, DisplayZone zone) {
        put(key + ".count", list.size());
        for (int i = 0; i < list.size(); i++) {
            NightReport.MoonEvent e = list.get(i);
            String k = key + "[" + i + "]";
            put(k + ".time", e.time);
            put(k + ".rise", e.rise);
            put(k + ".azimuthDeg", e.azimuthDeg);
            put(k + ".text", Formats.moonEvent(e, zone));
        }
    }

    static void horizon(HorizonProfile h) {
        if (h == null) {
            put("horizon", "null");
            return;
        }
        put("horizon.groundElevM", h.groundElevM);
        put("horizon.coverage", h.coverage);
        double[] hi = h.highest();
        put("horizon.highest.deg", hi[0]);
        put("horizon.highest.az", hi[1]);
        StringBuilder sb = new StringBuilder();
        for (int az = 0; az < 360; az++) {
            if (az > 0)
                sb.append(',');
            sb.append(d(h.altitudeAt(az + 0.5)));
        }
        put("horizon.altitudeAt", sb.toString());
    }

    static DisplayZone zone(String spec, double lat, double lon, TzMap map) {
        if (spec.equals("zulu"))
            return DisplayZone.ZULU;
        if (spec.equals("nautical"))
            return DisplayZone.nautical(lon);
        if (spec.startsWith("fixed:"))
            return DisplayZone.fixedMinutes(Integer.parseInt(spec.substring(6)));
        // "point": Android's rule (IllumPrefs.zone, "auto", no self marker nearby)
        TimeZone tz = IllumPrefs.civilZone(map, lat, lon);
        return tz != null ? DisplayZone.localAtPoint(tz) : DisplayZone.nautical(lon);
    }

    static LightStandard standard(String spec) {
        if (spec.startsWith("lux:") || spec.startsWith("moon:")) {
            String[] p = spec.split(":");
            return LightStandard.custom(p[0].equals("lux") ? LightStandard.Method.LUX
                    : LightStandard.Method.MOON_RULE, Double.parseDouble(p[1]),
                    Double.parseDouble(p[2]), Double.parseDouble(p[3]));
        }
        return LightStandard.byId(spec);
    }

    // ------------------------------------------------------------------
    // Terrain: the same synthetic grounds as GoldenSnapshotTest, around the case point

    static HorizonProfile terrain(String spec, final double lat, final double lon) {
        if (spec.equals("flat"))
            return null;
        if (spec.startsWith("skyline:")) {
            double[] sky = new double[HorizonProfile.BINS];
            java.util.Arrays.fill(sky, Double.parseDouble(spec.substring(8)));
            return HorizonProfile.of(lat, lon, sky);
        }
        final String g = spec.substring("ground:".length());
        return HorizonProfile.build(lat, lon, new HorizonProfile.ElevationSampler() {
            @Override
            public void sample(double[] la, double[] lo, double[] el) {
                double mPerDegLon = 111320 * Math.cos(Math.toRadians(lat));
                for (int i = 0; i < la.length; i++)
                    el[i] = ground(g, (lo[i] - lon) * mPerDegLon, (la[i] - lat) * 110540);
            }
        }, HorizonProfile.DEFAULT_RADIUS_M);
    }

    static double ground(String g, double e, double n) {
        switch (g) {
            case "flat100":
                return 100;
            case "ridge-east-900":
                return Math.abs(e - 5000) < 1000 ? 1000 : 100;
            case "ridge-west-600":
                return Math.abs(e + 3000) < 800 ? 700 : 100;
            case "valley": {
                double d = Math.sqrt(e * e + n * n);
                return d > 4000 && d < 6000 ? 600 : 100;
            }
            case "partial-east":
                if (e < -1)
                    return Double.NaN;
                return Math.abs(e - 5000) < 1000 ? 1000 : 100;
            case "nodata":
                return Double.NaN;
            default:
                throw new IllegalArgumentException(g);
        }
    }

    // ------------------------------------------------------------------
    // Extra checks outside the night reports

    static final double[][] EPH_SITES = {
            { 38.8895, -77.0353 }, { 28.0, 55.5 }, { -33.8688, 151.2093 },
            { 78.2232, 15.6267 }, { -54.8019, -68.3030 }, { 10.0, -150.0 },
            { 34.5553, 69.2075 }, { 28.6139, 77.2090 }, { 27.7172, 85.3240 },
            { 47.5615, -52.7126 }, { 33.4484, -112.0740 }, { -0.1807, -78.4678 },
            { 51.5074, -0.1278 } };

    static void ephemeris() {
        long[] days = { CivilDate.fromCivil(2026, 11, 16), CivilDate.fromCivil(2026, 12, 21),
                CivilDate.fromCivil(2027, 3, 13), CivilDate.fromCivil(2027, 6, 21) };
        for (double[] s : EPH_SITES)
            for (long day : days)
                for (int h = 0; h < 24; h += 3) {
                    long t = day * 86400000L + h * 3600000L + 17 * 60000L + 31000L;
                    id = "eph/" + s[0] + "/" + s[1] + "/" + t;
                    SkyState k = Ephemeris.compute(t, s[0], s[1]);
                    put("sunAltDeg", k.sunAltDeg);
                    put("sunAzDeg", k.sunAzDeg);
                    put("moonAltDeg", k.moonAltDeg);
                    put("moonAzDeg", k.moonAzDeg);
                    put("moonParallaxDeg", k.moonParallaxDeg);
                    put("moonDistKm", k.moonDistKm);
                    put("elongationDeg", k.elongationDeg);
                    put("phaseAngleDeg", k.phaseAngleDeg);
                    put("illumFraction", k.illumFraction);
                    put("waxing", k.waxing);
                }
    }

    static void tzmap(TzMap map) {
        id = "tzmap";
        put("zoneCount", map.zoneCount());
        for (double lat = -89.5; lat < 90; lat += 2)
            for (double lon = -179.25; lon < 180; lon += 2.5) {
                id = "tzmap/" + lat + "/" + lon;
                put("zoneAt", String.valueOf(map.zoneAt(lat, lon)));
            }
    }

    static void letters() {
        for (int m = -15 * 60; m <= 15 * 60; m += 15) {
            id = "offset/" + m;
            put("letterFor", DisplayZone.letterFor(m * 60000L));
            put("formatOffset", DisplayZone.formatOffset(m * 60000L));
        }
    }

    static void formats() {
        double[] lux = { Double.NaN, 0, 0.00005, 0.0001, 0.00022, 0.0022, 0.0499, 0.09995, 0.1,
                0.215, 9.994, 9.996, 10, 54.4, 120000 };
        for (int i = 0; i < lux.length; i++) {
            double v = lux[i];
            id = "format/" + i;
            put("lux", Formats.lux(v));
            put("percent", Formats.percent(v));
            put("degrees", Formats.degrees(v * 37.3 - 400));
            put("altitude", Formats.altitude(v - 4.5));
            put("compass8", ShadowOutlook.compass8(v * 41.0));
        }
        for (long day = CivilDate.fromCivil(2026, 12, 25); day < CivilDate.fromCivil(2027, 1, 9); day++) {
            id = "date/" + day;
            put("label", CivilDate.label(day));
            put("shortLabel", CivilDate.shortLabel(day));
        }
    }

    // ------------------------------------------------------------------
    // Output: longs as integers (NONE for NightReport.NONE), doubles in
    // round-trip form, booleans lower case, text with tabs/newlines escaped.

    static void put(String field, String value) {
        out.print(id);
        out.print('\t');
        out.print(field);
        out.print('\t');
        out.print(value.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n"));
        out.print('\n');
    }

    static void put(String field, long v) {
        put(field, v == NightReport.NONE ? "NONE" : Long.toString(v));
    }

    static void put(String field, double v) {
        put(field, d(v));
    }

    static void put(String field, boolean v) {
        put(field, v ? "true" : "false");
    }

    static String d(double v) {
        return Double.toString(v);
    }

    static void floats(String field, float[] a) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < a.length; i++) {
            if (i > 0)
                sb.append(',');
            sb.append(Float.toString(a[i]));
        }
        put(field, sb.toString());
    }

    static void bools(String field, boolean[] a) {
        StringBuilder sb = new StringBuilder();
        for (boolean b : a)
            sb.append(b ? '1' : '0');
        put(field, sb.toString());
    }
}
