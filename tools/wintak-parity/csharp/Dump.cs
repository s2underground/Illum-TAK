// Runs the WinTAK (C#) Illum core over cases.tsv and writes one line per
// field: id TAB field TAB value. ParityDump.java does the same for the Android
// (Java) core; compare.py lines the two up. Keep the two files in step: same
// field names, same order, same number formats.
//
// Usage: dotnet Dump.dll cases.tsv tzmap.bin out.tsv
using System;
using System.Collections.Generic;
using System.Globalization;
using System.IO;
using System.Linq;
using System.Text;
using Illum.Core;

internal static class Dump
{
    private static TextWriter output;
    private static string id;

    private static int Main(string[] args)
    {
        CultureInfo.DefaultThreadCurrentCulture = CultureInfo.InvariantCulture;
        CultureInfo.CurrentCulture = CultureInfo.InvariantCulture;
        TzMap map = TzMap.read(File.OpenRead(args[1]));
        output = new StreamWriter(args[2], false, new UTF8Encoding(false)) { NewLine = "\n" };
        int cases = 0;
        foreach (string line in File.ReadLines(args[0], Encoding.UTF8).Skip(1))
        {
            if (line.Trim().Length == 0) continue;
            RunCase(line.Split('\t'), map);
            cases++;
        }
        Ephemerides();
        TzMapCheck(map);
        Letters();
        FormatsCheck();
        output.Close();
        Console.Error.WriteLine("csharp: " + cases + " cases");
        return 0;
    }

    // ------------------------------------------------------------------
    // Cases

    private static void RunCase(string[] c, TzMap map)
    {
        id = c[0];
        double lat = P(c[1]), lon = P(c[2]);
        string[] ymd = c[3].Split('-');
        long day = CivilDate.fromCivil(int.Parse(ymd[0]), int.Parse(ymd[1]), int.Parse(ymd[2]));
        DisplayZone zone = Zone(c[4], lat, lon, map);
        PlanSettings ps = new PlanSettings.Builder()
            .standard(Standard(c[5]))
            .mission(Enum.Parse<PlanSettings.Mission>(c[6]))
            .window(Enum.Parse<PlanSettings.WindowMode>(c[7]))
            .customWindow(int.Parse(c[8]), int.Parse(c[9]))
            .tolerance(P(c[10]))
            .sky(PlanSettings.Sky.All.Single(s => SkyName(s) == c[11]))
            .includeNightSky(c[12] == "1")
            .sampleMinutes(int.Parse(c[13]))
            .build();
        HorizonProfile horizon = Terrain(c[14], lat, lon);
        if (c[14].StartsWith("ground:") || c[14].StartsWith("skyline:"))
            Horizon(horizon);

        NightReport n = NightCalculator.compute(lat, lon, day, zone, ps, horizon);
        long mid = n.spanStart + (n.spanEnd - n.spanStart) / 2;
        Put("label", CivilDate.label(day));
        Put("nightOf.mid", NightCalculator.nightOf(mid, lon));
        Put("zone.isUtc", zone.isUtc());
        foreach (long t in new[] { n.spanStart, mid, n.spanEnd })
        {
            string at = t == n.spanStart ? "start" : t == mid ? "mid" : "end";
            Put("zone.offset@" + at, zone.offsetMillis(t));
            Put("zone.suffix@" + at, zone.suffix(t));
            Put("zone.describe@" + at, zone.describe(t));
        }
        Put("spanStart", n.spanStart);
        Put("spanEnd", n.spanEnd);
        string[] names = { "sunset", "eect", "eent", "eeat", "bmat", "bmnt", "bmct", "sunrise" };
        long[] times = { n.sunset, n.eect, n.eent, n.eeat, n.bmat, n.bmnt, n.bmct, n.sunrise };
        for (int i = 0; i < names.Length; i++)
        {
            Put(names[i], times[i]);
            Put(names[i] + ".text", Formats.timeWithZulu(times[i], zone, true));
        }
        Put("noNauticalDarkness", n.noNauticalDarkness);
        Put("allNauticalDark", n.allNauticalDark);
        Put("sunUpAllSpan", n.sunUpAllSpan);
        Put("sunDownAllSpan", n.sunDownAllSpan);
        MoonEvents("moonEvents", n.moonEvents, zone);
        Put("moonUpAllSpan", n.moonUpAllSpan);
        Put("moonDownAllSpan", n.moonDownAllSpan);
        Put("illumPercent", n.illumPercent);
        Put("waxing", n.waxing);
        Put("phaseName", n.phaseName);
        Put("refTime", n.refTime);
        Put("hasWindow", n.hasWindow());
        Put("windowStart", n.windowStart);
        Put("windowEnd", n.windowEnd);
        Put("windowLabel", n.windowLabel);
        Put("window.text", Formats.time(n.windowStart, zone) + "–" + Formats.time(n.windowEnd, zone));
        Put("hllFraction", n.hllFraction);
        Put("hllFraction.text", Formats.percent(n.hllFraction));
        Put("lowMoonFraction", n.lowMoonFraction);
        Put("peakLux", n.peakLux);
        Put("peakLux.text", Formats.lux(n.peakLux));
        Put("minLux", n.minLux);
        Put("minLux.text", Formats.lux(n.minLux));
        Put("peakLuxTime", n.peakLuxTime);
        Put("peakMoonLux", n.peakMoonLux);
        Put("peakMoonLuxTime", n.peakMoonLuxTime);
        Put("moonMaxAltDeg", n.moonMaxAltDeg);
        Put("moonMaxAlt.text", Formats.altitude(n.moonMaxAltDeg));
        Put("moonMaxAltTime", n.moonMaxAltTime);
        Put("firstHll", n.firstHll);
        Put("lastHll", n.lastHll);
        Put("hllPeriods.count", n.hllPeriods.Count);
        for (int i = 0; i < n.hllPeriods.Count; i++)
        {
            var p = n.hllPeriods[i];
            string k = "hllPeriods[" + i + "]";
            Put(k + ".start", p.start);
            Put(k + ".end", p.end);
            Put(k + ".twilightOnly", p.twilightOnly);
        }
        Put("level", n.level.ToString());
        Put("rating", n.rating.ToString());
        Put("terrainApplied", n.terrainApplied);
        MoonEvents("terrainMoonEvents", n.terrainMoonEvents, zone);
        Put("doctrineLevel", n.doctrineLevel.ToString());
        Put("doctrineRating", n.doctrineRating.ToString());
        Put("doctrineHllFraction", n.doctrineHllFraction);
        ShadowOutlook s = n.shadows;
        Put("shadows.level", s.level.ToString());
        Put("shadows.longFraction", s.longFraction);
        Put("shadows.castFraction", s.castFraction);
        Put("shadows.terrainFraction", s.terrainFraction);
        Put("shadows.segments.count", s.segments.Count);
        for (int i = 0; i < s.segments.Count; i++)
        {
            var g = s.segments[i];
            string k = "shadows.segments[" + i + "]";
            Put(k + ".start", g.start);
            Put(k + ".end", g.end);
            Put(k + ".kind", g.kind.ToString());
            Put(k + ".moonAzDeg", g.moonAzDeg);
            Put(k + ".glare", g.glare);
        }
        Put("shadows.headline", s.headline());
        List<string> lines = s.lines(zone);
        for (int i = 0; i < lines.Count; i++)
            Put("shadows.lines[" + i + "]", lines[i]);
        Put("clockChange", Formats.clockChange(n, zone) ?? "null");
        Put("sampleStep", n.sampleStep);
        Put("samples.count", n.sampleLux.Length);
        Floats("sampleLux", n.sampleLux);
        Floats("sampleSunAlt", n.sampleSunAlt);
        Floats("sampleMoonAlt", n.sampleMoonAlt);
        Bools("sampleHll", n.sampleHll);
        Bools("sampleMoonVisible", n.sampleMoonVisible);
    }

    private static void MoonEvents(string key, List<NightReport.MoonEvent> list, DisplayZone zone)
    {
        Put(key + ".count", list.Count);
        for (int i = 0; i < list.Count; i++)
        {
            var e = list[i];
            string k = key + "[" + i + "]";
            Put(k + ".time", e.time);
            Put(k + ".rise", e.rise);
            Put(k + ".azimuthDeg", e.azimuthDeg);
            Put(k + ".text", Formats.moonEvent(e, zone));
        }
    }

    private static void Horizon(HorizonProfile h)
    {
        if (h == null) { Put("horizon", "null"); return; }
        Put("horizon.groundElevM", h.groundElevM);
        Put("horizon.coverage", h.coverage);
        double[] hi = h.highest();
        Put("horizon.highest.deg", hi[0]);
        Put("horizon.highest.az", hi[1]);
        var sb = new StringBuilder();
        for (int az = 0; az < 360; az++)
        {
            if (az > 0) sb.Append(',');
            sb.Append(D(h.altitudeAt(az + 0.5)));
        }
        Put("horizon.altitudeAt", sb.ToString());
    }

    private static DisplayZone Zone(string spec, double lat, double lon, TzMap map)
    {
        if (spec == "zulu") return DisplayZone.ZULU;
        if (spec == "nautical") return DisplayZone.nautical(lon);
        if (spec.StartsWith("fixed:")) return DisplayZone.fixedMinutes(int.Parse(spec.Substring(6)));
        // "point": the WinTAK pane's rule
        return DisplayZone.atPoint(map, lat, lon);
    }

    private static LightStandard Standard(string spec)
    {
        if (spec.StartsWith("lux:") || spec.StartsWith("moon:"))
        {
            string[] p = spec.Split(':');
            return LightStandard.custom(p[0] == "lux" ? LightStandard.Method.LUX : LightStandard.Method.MOON_RULE,
                P(p[1]), P(p[2]), P(p[3]));
        }
        return LightStandard.byId(spec);
    }

    private static string SkyName(PlanSettings.Sky s) =>
        s == PlanSettings.Sky.CLEAR ? "CLEAR" : s == PlanSettings.Sky.THIN_CLOUDS ? "THIN_CLOUDS"
        : s == PlanSettings.Sky.AVERAGE_CLOUDS ? "AVERAGE_CLOUDS" : "DARK_STRATUS";

    // ------------------------------------------------------------------
    // Terrain: the same synthetic grounds as GoldenSnapshotTest, around the case point

    private sealed class Sampler : HorizonProfile.ElevationSampler
    {
        private readonly string g; private readonly double lat, lon;
        internal Sampler(string g, double lat, double lon) { this.g = g; this.lat = lat; this.lon = lon; }
        public void sample(double[] la, double[] lo, double[] el)
        {
            double mPerDegLon = 111320 * Math.Cos(lat * Math.PI / 180.0);
            for (int i = 0; i < la.Length; i++)
                el[i] = Ground(g, (lo[i] - lon) * mPerDegLon, (la[i] - lat) * 110540);
        }
    }

    private static HorizonProfile Terrain(string spec, double lat, double lon)
    {
        if (spec == "flat") return null;
        if (spec.StartsWith("skyline:"))
        {
            double[] sky = new double[HorizonProfile.BINS];
            Array.Fill(sky, P(spec.Substring(8)));
            return HorizonProfile.of(lat, lon, sky);
        }
        return HorizonProfile.build(lat, lon, new Sampler(spec.Substring("ground:".Length), lat, lon),
            HorizonProfile.DEFAULT_RADIUS_M);
    }

    private static double Ground(string g, double e, double n)
    {
        switch (g)
        {
            case "flat100": return 100;
            case "ridge-east-900": return Math.Abs(e - 5000) < 1000 ? 1000 : 100;
            case "ridge-west-600": return Math.Abs(e + 3000) < 800 ? 700 : 100;
            case "valley": { double d = Math.Sqrt(e * e + n * n); return d > 4000 && d < 6000 ? 600 : 100; }
            case "partial-east": return e < -1 ? double.NaN : Math.Abs(e - 5000) < 1000 ? 1000 : 100;
            case "nodata": return double.NaN;
            default: throw new ArgumentException(g);
        }
    }

    // ------------------------------------------------------------------
    // Extra checks outside the night reports

    private static readonly double[][] EphSites = {
        new[] { 38.8895, -77.0353 }, new[] { 28.0, 55.5 }, new[] { -33.8688, 151.2093 },
        new[] { 78.2232, 15.6267 }, new[] { -54.8019, -68.3030 }, new[] { 10.0, -150.0 },
        new[] { 34.5553, 69.2075 }, new[] { 28.6139, 77.2090 }, new[] { 27.7172, 85.3240 },
        new[] { 47.5615, -52.7126 }, new[] { 33.4484, -112.0740 }, new[] { -0.1807, -78.4678 },
        new[] { 51.5074, -0.1278 } };

    private static void Ephemerides()
    {
        long[] days = { CivilDate.fromCivil(2026, 11, 16), CivilDate.fromCivil(2026, 12, 21),
            CivilDate.fromCivil(2027, 3, 13), CivilDate.fromCivil(2027, 6, 21) };
        foreach (double[] s in EphSites)
            foreach (long day in days)
                for (int h = 0; h < 24; h += 3)
                {
                    long t = day * 86400000L + h * 3600000L + 17 * 60000L + 31000L;
                    id = "eph/" + JavaDouble(s[0]) + "/" + JavaDouble(s[1]) + "/" + t;
                    SkyState k = Ephemeris.compute(t, s[0], s[1]);
                    Put("sunAltDeg", k.sunAltDeg);
                    Put("sunAzDeg", k.sunAzDeg);
                    Put("moonAltDeg", k.moonAltDeg);
                    Put("moonAzDeg", k.moonAzDeg);
                    Put("moonParallaxDeg", k.moonParallaxDeg);
                    Put("moonDistKm", k.moonDistKm);
                    Put("elongationDeg", k.elongationDeg);
                    Put("phaseAngleDeg", k.phaseAngleDeg);
                    Put("illumFraction", k.illumFraction);
                    Put("waxing", k.waxing);
                }
    }

    private static void TzMapCheck(TzMap map)
    {
        id = "tzmap";
        Put("zoneCount", map.zoneCount());
        for (double lat = -89.5; lat < 90; lat += 2)
            for (double lon = -179.25; lon < 180; lon += 2.5)
            {
                id = "tzmap/" + JavaDouble(lat) + "/" + JavaDouble(lon);
                Put("zoneAt", map.zoneAt(lat, lon) ?? "null");
            }
    }

    private static void Letters()
    {
        for (int m = -15 * 60; m <= 15 * 60; m += 15)
        {
            id = "offset/" + m;
            Put("letterFor", DisplayZone.letterFor(m * 60000L));
            Put("formatOffset", DisplayZone.formatOffset(m * 60000L));
        }
    }

    private static void FormatsCheck()
    {
        double[] lux = { double.NaN, 0, 0.00005, 0.0001, 0.00022, 0.0022, 0.0499, 0.09995, 0.1,
            0.215, 9.994, 9.996, 10, 54.4, 120000 };
        for (int i = 0; i < lux.Length; i++)
        {
            double v = lux[i];
            id = "format/" + i;
            Put("lux", Formats.lux(v));
            Put("percent", Formats.percent(v));
            Put("degrees", Formats.degrees(v * 37.3 - 400));
            Put("altitude", Formats.altitude(v - 4.5));
            Put("compass8", ShadowOutlook.compass8(v * 41.0));
        }
        for (long day = CivilDate.fromCivil(2026, 12, 25); day < CivilDate.fromCivil(2027, 1, 9); day++)
        {
            id = "date/" + day;
            Put("label", CivilDate.label(day));
            Put("shortLabel", CivilDate.shortLabel(day));
        }
    }

    // ------------------------------------------------------------------
    // Output: longs as integers (NONE for NightReport.NONE), doubles in
    // round-trip form, booleans lower case, text with tabs/newlines escaped.

    private static double P(string s) => double.Parse(s, CultureInfo.InvariantCulture);

    private static void Put(string field, string value)
    {
        output.Write(id);
        output.Write('\t');
        output.Write(field);
        output.Write('\t');
        output.Write(value.Replace("\\", "\\\\").Replace("\t", "\\t").Replace("\n", "\\n"));
        output.Write('\n');
    }

    private static void Put(string field, long v) => Put(field, v == NightReport.NONE ? "NONE" : v.ToString(CultureInfo.InvariantCulture));
    private static void Put(string field, double v) => Put(field, D(v));
    private static void Put(string field, bool v) => Put(field, v ? "true" : "false");

    private static string D(double v) => v.ToString("R", CultureInfo.InvariantCulture);

    // Case ids must match the Java side's Double.toString spelling.
    private static string JavaDouble(double v)
    {
        if (double.IsNaN(v)) return "NaN";
        string r = v.ToString("R", CultureInfo.InvariantCulture);
        if (r.Contains('E')) return r; // not used for ids in practice
        return r.Contains('.') ? r : r + ".0";
    }

    private static void Floats(string field, float[] a) =>
        Put(field, string.Join(",", a.Select(x => x.ToString("R", CultureInfo.InvariantCulture))));

    private static void Bools(string field, bool[] a) =>
        Put(field, new string(a.Select(b => b ? '1' : '0').ToArray()));
}
