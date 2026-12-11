package com.atakmap.android.illum.plugin.core;

import com.atakmap.android.illum.plugin.core.screen.MoonPicture;
import com.atakmap.android.illum.plugin.core.screen.PaneScreen;
import com.atakmap.android.illum.plugin.core.screen.TimelinePicture;

import org.junit.BeforeClass;
import org.junit.Test;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * Refactor step 1: locks everything Illum 1.1.1 computes and shows, for a
 * matrix of places, dates, settings, terrain and time zones, in the golden
 * files under src/test/resources/golden/. Any change to them must be
 * intended and reviewed. What the pane shows and the timeline and moon
 * pictures come from the core's screen and drawings ({@link ScreenText},
 * {@link DrawingText}). Until step 4 they came from transcriptions of the
 * 1.1.1 Android display code; pane.txt and timeline.txt have not changed
 * since.
 *
 * <p>Regenerate on purpose with
 * {@code gradle testCivDebugUnitTest -Pillum.golden.update=true} and read
 * the diff before committing.
 */
public class GoldenSnapshotTest {

    /** A place in the matrix. */
    static final class Site {
        final String name;
        final double lat, lon;

        Site(String name, double lat, double lon) {
            this.name = name;
            this.lat = lat;
            this.lon = lon;
        }
    }

    static final Site DC = new Site("Washington DC", 38.8895, -77.0353);
    static final Site IRAN = new Site("Southern Iran", 28.0, 55.5);
    static final Site SYDNEY = new Site("Sydney", -33.8688, 151.2093);
    static final Site LONGYEARBYEN = new Site("Longyearbyen", 78.2232, 15.6267);
    static final Site USHUAIA = new Site("Ushuaia", -54.8019, -68.3030);
    static final Site OCEAN = new Site("Open Pacific", 10.0, -150.0);
    static final Site KABUL = new Site("Kabul", 34.5553, 69.2075);
    static final Site DELHI = new Site("New Delhi", 28.6139, 77.2090);
    static final Site KATHMANDU = new Site("Kathmandu", 27.7172, 85.3240);
    static final Site ST_JOHNS = new Site("St. John's NL", 47.5615, -52.7126);
    static final Site PHOENIX = new Site("Phoenix", 33.4484, -112.0740);
    static final Site QUITO = new Site("Quito", -0.1807, -78.4678);
    static final Site LONDON = new Site("London", 51.5074, -0.1278);

    static final Site[] SITES = { DC, IRAN, SYDNEY, LONGYEARBYEN, USHUAIA, OCEAN, KABUL,
            DELHI, KATHMANDU, ST_JOHNS, PHOENIX, QUITO, LONDON };

    /** Evening dates: today's work, the winter solstice, the US spring-forward night, midsummer. */
    static final long[] DATES = { CivilDate.fromCivil(2026, 11, 16),
            CivilDate.fromCivil(2026, 12, 21), CivilDate.fromCivil(2027, 3, 13),
            CivilDate.fromCivil(2027, 6, 21) };

    static final TimeZone NEW_YORK = TimeZone.getTimeZone("America/New_York");
    /** 2026-11-16 17:00Z: "now" for the pane cases. */
    static final long NOW = 1794848400000L;

    static TzMap map;

    @BeforeClass
    public static void loadMap() throws Exception {
        File f = new File("src/main/assets/tzmap.bin");
        if (!f.isFile())
            f = new File("app/src/main/assets/tzmap.bin");
        try (InputStream in = new FileInputStream(f)) {
            map = TzMap.read(in);
        }
    }

    /** The zone the pane would use for a site with default settings. */
    static DisplayZone zoneAt(Site s) {
        return IllumPrefs.zone(new HashMap<String, Object>(), s.lat, s.lon, Double.NaN,
                Double.NaN, NEW_YORK, NOW, map);
    }

    // ------------------------------------------------------------------

    @Test
    public void nights() {
        Golden.check("nights.txt", nightsSnapshot());
    }

    @Test
    public void settings() {
        Golden.check("settings.txt", settingsSnapshot());
    }

    @Test
    public void terrain() {
        Golden.check("terrain.txt", terrainSnapshot());
    }

    @Test
    public void pane() {
        Golden.check("pane.txt", paneSnapshot());
    }

    @Test
    public void timeline() {
        Golden.check("timeline.txt", timelineSnapshot());
    }

    @Test
    public void zonesAndFormats() {
        Golden.check("zones-formats.txt", zonesSnapshot());
    }

    @Test
    public void preferences() {
        Golden.check("prefs.txt", prefsSnapshot());
    }

    @Test
    public void tzmap() {
        Golden.check("tzmap.txt", tzmapSnapshot());
    }

    @Test
    public void ephemeris() {
        Golden.check("ephemeris.txt", ephemerisSnapshot());
    }

    /** The same output under another default time zone and locale. */
    @Test
    public void deterministicAcrossLocales() {
        TimeZone tz = TimeZone.getDefault();
        Locale loc = Locale.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kathmandu"));
            Locale.setDefault(Locale.forLanguageTag("ar-EG"));
            Golden.check("nights.txt", nightsSnapshot());
            Golden.check("settings.txt", settingsSnapshot());
            Golden.check("terrain.txt", terrainSnapshot());
            Golden.check("pane.txt", paneSnapshot());
            Golden.check("timeline.txt", timelineSnapshot());
            Golden.check("zones-formats.txt", zonesSnapshot());
            Golden.check("prefs.txt", prefsSnapshot());
            Golden.check("tzmap.txt", tzmapSnapshot());
            Golden.check("ephemeris.txt", ephemerisSnapshot());
        } finally {
            TimeZone.setDefault(tz);
            Locale.setDefault(loc);
        }
    }

    // ------------------------------------------------------------------
    // Nights: every field of every report, 13 places x 4 dates

    static String nightsSnapshot() {
        StringBuilder sb = new StringBuilder();
        PlanSettings ps = PlanSettings.defaults();
        for (Site s : SITES) {
            DisplayZone z = zoneAt(s);
            for (long day : DATES) {
                NightReport n = NightCalculator.compute(s.lat, s.lon, day, z, ps);
                sb.append("== ").append(s.name).append(' ').append(CivilDate.label(day))
                        .append(" | ").append(z.describe(n.spanStart)).append('\n');
                sb.append(Dump.of(n));
            }
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // Settings: 17 variants x 3 places x 2 dates

    static Map<String, PlanSettings> variants() {
        Map<String, PlanSettings> v = new LinkedHashMap<>();
        PlanSettings d = PlanSettings.defaults();
        v.put("defaults (USAF, NVG, EENT-BMNT)", d);
        v.put("USN", d.toBuilder().standard(LightStandard.USN).build());
        v.put("Army", d.toBuilder().standard(LightStandard.ARMY).build());
        v.put("custom lux 1.0 mlux", d.toBuilder().standard(LightStandard.custom(
                LightStandard.Method.LUX, 0.001, 20, 30)).build());
        v.put("custom moon 50% 20deg", d.toBuilder().standard(LightStandard.custom(
                LightStandard.Method.MOON_RULE, 0.0022, 50, 20)).build());
        v.put("concealment", d.toBuilder().mission(PlanSettings.Mission.CONCEAL).build());
        v.put("sunset-sunrise", d.toBuilder().window(PlanSettings.WindowMode.SUNSET_SUNRISE)
                .build());
        v.put("custom 2200-0400", d.toBuilder().window(PlanSettings.WindowMode.CUSTOM)
                .customWindow(22 * 60, 4 * 60).build());
        v.put("custom 1800-0600", d.toBuilder().window(PlanSettings.WindowMode.CUSTOM)
                .customWindow(18 * 60, 6 * 60).build());
        v.put("custom 0100-0300", d.toBuilder().window(PlanSettings.WindowMode.CUSTOM)
                .customWindow(60, 180).build());
        v.put("tolerance 0", d.toBuilder().tolerance(0).build());
        v.put("tolerance 25%", d.toBuilder().tolerance(0.25).build());
        v.put("thin clouds", d.toBuilder().sky(PlanSettings.Sky.THIN_CLOUDS).build());
        v.put("average clouds", d.toBuilder().sky(PlanSettings.Sky.AVERAGE_CLOUDS).build());
        v.put("dark stratus", d.toBuilder().sky(PlanSettings.Sky.DARK_STRATUS).build());
        v.put("night sky term", d.toBuilder().includeNightSky(true).build());
        v.put("10-minute samples", d.toBuilder().sampleMinutes(10).build());
        return v;
    }

    static String settingsSnapshot() {
        StringBuilder sb = new StringBuilder();
        Site[] sites = { DC, IRAN, SYDNEY };
        long[] days = { DATES[0], DATES[2] };
        for (Map.Entry<String, PlanSettings> e : variants().entrySet()) {
            for (Site s : sites) {
                DisplayZone z = zoneAt(s);
                for (long day : days) {
                    NightReport n = NightCalculator.compute(s.lat, s.lon, day, z, e.getValue());
                    sb.append("== ").append(e.getKey()).append(" | ").append(s.name)
                            .append(' ').append(CivilDate.label(day)).append('\n');
                    sb.append(Dump.of(n));
                }
            }
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // Terrain: synthetic ridges around Washington DC

    static final double TLAT = 38.89, TLON = -77.04;

    /** Flat plain at 100 m with features; NaN where there is no data. */
    interface Ground {
        double at(double eastM, double northM);
    }

    static HorizonProfile.ElevationSampler sampler(final Ground g) {
        return new HorizonProfile.ElevationSampler() {
            @Override
            public void sample(double[] lat, double[] lon, double[] out) {
                double mPerDegLon = 111320 * Math.cos(Math.toRadians(TLAT));
                for (int i = 0; i < lat.length; i++)
                    out[i] = g.at((lon[i] - TLON) * mPerDegLon, (lat[i] - TLAT) * 110540);
            }
        };
    }

    static Map<String, HorizonProfile.ElevationSampler> grounds() {
        Map<String, HorizonProfile.ElevationSampler> m = new LinkedHashMap<>();
        m.put("flat", sampler(new Ground() {
            @Override
            public double at(double e, double n) {
                return 100;
            }
        }));
        m.put("900 m ridge 5 km east", sampler(new Ground() {
            @Override
            public double at(double e, double n) {
                return Math.abs(e - 5000) < 1000 ? 1000 : 100;
            }
        }));
        m.put("600 m ridge 3 km west", sampler(new Ground() {
            @Override
            public double at(double e, double n) {
                return Math.abs(e + 3000) < 800 ? 700 : 100;
            }
        }));
        m.put("valley: 500 m hills all round at 4 km", sampler(new Ground() {
            @Override
            public double at(double e, double n) {
                double d = Math.sqrt(e * e + n * n);
                return d > 4000 && d < 6000 ? 600 : 100;
            }
        }));
        m.put("data only to the east (partial coverage)", sampler(new Ground() {
            @Override
            public double at(double e, double n) {
                if (e < -1)
                    return Double.NaN;
                return Math.abs(e - 5000) < 1000 ? 1000 : 100;
            }
        }));
        m.put("no data at the point", sampler(new Ground() {
            @Override
            public double at(double e, double n) {
                return Double.NaN;
            }
        }));
        return m;
    }

    static String terrainSnapshot() {
        StringBuilder sb = new StringBuilder();
        DisplayZone z = DisplayZone.localAtPoint(NEW_YORK);
        long[] days = { CivilDate.fromCivil(2026, 10, 29), DATES[0], DATES[3] };
        PlanSettings[] ps = { PlanSettings.defaults(), PlanSettings.defaults().toBuilder()
                .standard(LightStandard.ARMY).mission(PlanSettings.Mission.CONCEAL).build() };
        for (Map.Entry<String, HorizonProfile.ElevationSampler> g : grounds().entrySet()) {
            HorizonProfile p = HorizonProfile.build(TLAT, TLON, g.getValue(),
                    HorizonProfile.DEFAULT_RADIUS_M);
            sb.append("== ground: ").append(g.getKey()).append('\n');
            if (p == null) {
                sb.append("profile: null (no elevation at the point)\n");
                continue;
            }
            sb.append(Dump.of(p));
            double[] hi = p.highest();
            sb.append("highest=").append(Golden.num(hi[0], 4)).append(" @ ")
                    .append(Golden.num(hi[1], 1)).append('\n');
            sb.append("skyline:");
            for (int az = 0; az < 360; az += 15)
                sb.append(' ').append(az).append('=').append(Golden.num(p.altitudeAt(az), 3));
            sb.append('\n');
            for (int k = 0; k < ps.length; k++)
                for (long day : days) {
                    NightReport n = NightCalculator.compute(TLAT, TLON, day, z, ps[k], p);
                    sb.append("-- ").append(k == 0 ? "defaults" : "Army, concealment")
                            .append(' ').append(CivilDate.label(day)).append('\n');
                    sb.append(Dump.of(n));
                    for (String line : n.shadows.lines(z))
                        sb.append("shadow line: ").append(line).append('\n');
                }
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // Pane: what IllumPane shows (the core's PaneScreen, see ScreenText)

    static Map<String, Object> prefMap(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2)
            m.put((String) kv[i], kv[i + 1]);
        if (!m.containsKey(IllumPrefs.PLAN_NIGHTS))
            m.put(IllumPrefs.PLAN_NIGHTS, "7");
        return m;
    }

    static ScreenText.Case paneCase(String title, Site s, String place, Map<String, ?> p,
            long firstDay, long selectedDay) {
        ScreenText.Case c = new ScreenText.Case();
        c.title = title;
        c.lat = s.lat;
        c.lon = s.lon;
        c.placeName = place;
        c.prefs = p;
        c.deviceZone = NEW_YORK;
        c.nowUtc = NOW;
        c.map = map;
        c.firstDay = firstDay;
        c.selectedDay = selectedDay;
        return c;
    }

    static java.util.List<ScreenText.Case> paneCases() {
        java.util.List<ScreenText.Case> l = new java.util.ArrayList<>();
        long d0 = DATES[0];
        ScreenText.Case c;

        c = paneCase("My Pos, Washington DC, defaults", DC, "My Pos", prefMap(), d0, d0);
        c.selfLat = DC.lat;
        c.selfLon = DC.lon;
        l.add(c);
        l.add(paneCase("DC, two nights ahead, all twilight, no Zulu", DC, "Map Ctr",
                prefMap(IllumPrefs.ALL_TWILIGHT, true, IllumPrefs.SHOW_ZULU, false), d0, d0 + 2));

        HorizonProfile ridge = HorizonProfile.build(TLAT, TLON,
                grounds().get("900 m ridge 5 km east"), HorizonProfile.DEFAULT_RADIUS_M);
        c = paneCase("DC point, terrain on, ridge to the east", new Site("ridge", TLAT, TLON),
                "Map point", prefMap(IllumPrefs.TERRAIN, true), d0, d0);
        c.terrainStatus = PaneScreen.TerrainStatus.OK;
        c.horizon = ridge;
        c.terrainMillis = 1234;
        l.add(c);
        HorizonProfile partial = HorizonProfile.build(TLAT, TLON,
                grounds().get("data only to the east (partial coverage)"),
                HorizonProfile.DEFAULT_RADIUS_M);
        c = paneCase("DC point, terrain on, partial coverage", new Site("partial", TLAT, TLON),
                "Map point", prefMap(IllumPrefs.TERRAIN, true), d0, d0);
        c.terrainStatus = PaneScreen.TerrainStatus.OK;
        c.horizon = partial;
        c.terrainMillis = 87;
        l.add(c);
        c = paneCase("DC, terrain on, no elevation data", DC, "Map point",
                prefMap(IllumPrefs.TERRAIN, true), d0, d0);
        c.terrainStatus = PaneScreen.TerrainStatus.NO_DATA;
        l.add(c);
        c = paneCase("DC, terrain on, elevation read failed", DC, "Map point",
                prefMap(IllumPrefs.TERRAIN, true), d0, d0);
        c.terrainStatus = PaneScreen.TerrainStatus.ERROR;
        l.add(c);
        c = paneCase("DC, terrain switch off (status ignored)", DC, "Map point", prefMap(), d0,
                d0);
        c.terrainStatus = PaneScreen.TerrainStatus.OK;
        c.horizon = ridge;
        l.add(c);

        l.add(paneCase("Southern Iran from a US tablet, local time at the point", IRAN,
                "Map point", prefMap(), d0, d0));
        l.add(paneCase("Southern Iran, military time zone", IRAN, "Map point",
                prefMap(IllumPrefs.TIME_ZONE, "military"), d0, d0));
        l.add(paneCase("Southern Iran, 1.0 setting \"ao\"", IRAN, "Map point",
                prefMap(IllumPrefs.TIME_ZONE, "ao"), d0, d0));
        l.add(paneCase("Southern Iran, Zulu", IRAN, "Map point",
                prefMap(IllumPrefs.TIME_ZONE, "zulu"), d0, d0));
        l.add(paneCase("Southern Iran, manual +3.5", IRAN, "Map point",
                prefMap(IllumPrefs.TIME_ZONE, "manual", IllumPrefs.MANUAL_OFFSET, "3.5"), d0,
                d0));
        c = paneCase("Southern Iran, no time zone map, device far away", IRAN, "Map point",
                prefMap(), d0, d0);
        c.map = null;
        c.selfLat = DC.lat;
        c.selfLon = DC.lon;
        l.add(c);
        c = paneCase("DC, no time zone map, device nearby", DC, "My Pos", prefMap(), d0, d0);
        c.map = null;
        c.selfLat = DC.lat + 0.1;
        c.selfLon = DC.lon;
        l.add(c);

        l.add(paneCase("Longyearbyen midsummer (no nautical darkness)", LONGYEARBYEN,
                "Map point", prefMap(), DATES[3], DATES[3]));
        l.add(paneCase("Longyearbyen midsummer, custom window", LONGYEARBYEN, "Map point",
                prefMap(IllumPrefs.WINDOW, "custom"), DATES[3], DATES[3]));
        l.add(paneCase("Longyearbyen polar night", LONGYEARBYEN, "Map point", prefMap(),
                DATES[1], DATES[1]));
        l.add(paneCase("Sydney, Army standard, concealment", SYDNEY, "Map point",
                prefMap(IllumPrefs.STANDARD, "army", IllumPrefs.MISSION, "conceal"), d0, d0));
        l.add(paneCase("Sydney, custom moon rule", SYDNEY, "Map point",
                prefMap(IllumPrefs.STANDARD, "custom", IllumPrefs.CUSTOM_METHOD, "moon",
                        IllumPrefs.CUSTOM_ILLUM, "40", IllumPrefs.CUSTOM_ALT, "25"),
                d0, d0));
        l.add(paneCase("DC spring-forward night, custom 2200-0400", DC, "Map point",
                prefMap(IllumPrefs.WINDOW, "custom", IllumPrefs.WINDOW_START, "2200",
                        IllumPrefs.WINDOW_END, "0400"),
                DATES[2] - 3, DATES[2]));
        l.add(paneCase("DC fall-back night, sunset-sunrise", DC, "Map point",
                prefMap(IllumPrefs.WINDOW, "sun"), CivilDate.fromCivil(2026, 10, 31),
                CivilDate.fromCivil(2026, 10, 31)));
        l.add(paneCase("London, dark stratus, night sky, USN", LONDON, "Map point",
                prefMap(IllumPrefs.SKY, "stratus", IllumPrefs.NIGHT_SKY, true,
                        IllumPrefs.STANDARD, "usn"),
                d0, d0));
        l.add(paneCase("Kathmandu, custom lux 0.5 mlux, tolerance 0", KATHMANDU, "Map point",
                prefMap(IllumPrefs.STANDARD, "custom", IllumPrefs.CUSTOM_LUX, "0.5",
                        IllumPrefs.TOLERANCE, "0"),
                d0, d0));
        l.add(paneCase("St. John's, thin clouds, 3-night plan", ST_JOHNS, "Map point",
                prefMap(IllumPrefs.SKY, "thin", IllumPrefs.PLAN_NIGHTS, "3"), d0, d0));
        l.add(paneCase("Phoenix midsummer", PHOENIX, "Map point", prefMap(), DATES[3],
                DATES[3]));
        l.add(paneCase("Open Pacific (no civil zone)", OCEAN, "Map point", prefMap(), d0, d0));
        l.add(paneCase("Ushuaia midsummer", USHUAIA, "Map point", prefMap(), DATES[1],
                DATES[1]));
        l.add(paneCase("DC, date picked outside the plan", DC, "Map point", prefMap(), d0,
                d0 + 40));
        c = paneCase("DC, computation failed", DC, "Map point", prefMap(), d0, d0);
        c.fail = true;
        l.add(c);
        return l;
    }

    static String paneSnapshot() {
        StringBuilder sb = new StringBuilder();
        for (ScreenText.Case c : paneCases()) {
            sb.append("== ").append(c.title).append('\n');
            sb.append(ScreenText.render(c)).append('\n');
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // Timeline and moon pictures (core drawings, see DrawingText)

    static String timelineSnapshot() {
        StringBuilder sb = new StringBuilder();
        HorizonProfile ridge = HorizonProfile.build(TLAT, TLON,
                grounds().get("900 m ridge 5 km east"), HorizonProfile.DEFAULT_RADIUS_M);
        PlanSettings d = PlanSettings.defaults();
        Object[][] cases = {
                { "DC, defaults", DC, DATES[0], d, null },
                { "DC point, ridge to the east", new Site("ridge", TLAT, TLON),
                        CivilDate.fromCivil(2026, 10, 29), d, ridge },
                { "DC spring-forward night, custom 2200-0400", DC, DATES[2],
                        d.toBuilder().window(PlanSettings.WindowMode.CUSTOM).build(), null },
                { "Southern Iran", IRAN, DATES[0], d, null },
                { "Sydney, Army, concealment", SYDNEY, DATES[0], d.toBuilder()
                        .standard(LightStandard.ARMY).mission(PlanSettings.Mission.CONCEAL)
                        .build(), null },
                { "Longyearbyen polar night", LONGYEARBYEN, DATES[1], d, null },
                { "Longyearbyen midsummer", LONGYEARBYEN, DATES[3], d, null },
                { "Kathmandu, dark stratus", KATHMANDU, DATES[0],
                        d.toBuilder().sky(PlanSettings.Sky.DARK_STRATUS).build(), null }, };
        int[][] sizes = { { 240, 128 }, { 400, 128 }, { 320, 128 } };
        for (Object[] k : cases) {
            Site s = (Site) k[1];
            DisplayZone z = zoneAt(s);
            NightReport n = NightCalculator.compute(s.lat, s.lon, (Long) k[2], z,
                    (PlanSettings) k[3], (HorizonProfile) k[4]);
            sb.append("== ").append(k[0]).append(' ').append(CivilDate.label(n.epochDay))
                    .append('\n');
            for (int[] wh : sizes)
                sb.append(DrawingText.timeline(new TimelinePicture(n, z, (PlanSettings) k[3]), wh[0],
                        wh[1], 1f));
            // a high-density screen: 320 x 128 dp at 2.625 px/dp
            sb.append(DrawingText.timeline(new TimelinePicture(n, z, (PlanSettings) k[3]), 840, 336,
                    2.625f));
        }
        sb.append("== too short to draw\n");
        NightReport n = NightCalculator.compute(DC.lat, DC.lon, DATES[0], zoneAt(DC), d);
        sb.append(DrawingText.timeline(new TimelinePicture(n, zoneAt(DC), d), 320, 30, 1f));

        sb.append("== moon pictures\n");
        double[] fr = { 0, 0.004, 0.006, 0.12, 0.25, 0.5, 0.79, 0.994, 0.996, 1 };
        for (double f : fr)
            for (int k = 0; k < 4; k++) {
                boolean waxing = (k & 1) == 0, south = k >= 2;
                // banner (56 dp) and plan row (16 dp) at 2 px/dp; a 1 px view
                sb.append(DrawingText.moon(new MoonPicture(f, waxing, south), 112, 112, 2f));
                sb.append(DrawingText.moon(new MoonPicture(f, waxing, south), 32, 32, 2f));
            }
        sb.append(DrawingText.moon(new MoonPicture(0.5, true, false), 4, 4, 2f));
        sb.append(DrawingText.moon(new MoonPicture(0.5, true, false), 60, 40, 0.75f));
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // Zones and formats

    static String zonesSnapshot() {
        StringBuilder sb = new StringBuilder();
        sb.append("== letters and offsets\n");
        for (int m = -12 * 60; m <= 14 * 60; m += 15) {
            long off = m * 60000L;
            sb.append(m).append(" min: ").append(DisplayZone.letterFor(off)).append(' ')
                    .append(DisplayZone.formatOffset(off)).append(" | ")
                    .append(DisplayZone.fixedMinutes(m).describe(0)).append('\n');
        }
        sb.append("== nautical zones by longitude\n");
        for (double lon = -180; lon <= 180; lon += 3.75) {
            DisplayZone z = DisplayZone.nautical(lon);
            sb.append(Golden.num(lon, 2)).append(": ").append(z.suffix(0)).append(' ')
                    .append(z.offsetMillis(0) / 60000L).append(" | ").append(z.describe(0))
                    .append('\n');
        }
        sb.append("== civil zones (local time at the point)\n");
        long jan = 1799582400000L; // 2027-01-10 12:00Z
        long jul = 1815220800000L; // 2027-07-10 12:00Z
        String[] ids = { "America/New_York", "America/Phoenix", "America/St_Johns",
                "Asia/Tehran", "Asia/Kabul", "Asia/Kolkata", "Asia/Kathmandu",
                "Australia/Sydney", "Australia/Lord_Howe", "Europe/London", "Europe/Paris",
                "Pacific/Chatham", "Pacific/Kiritimati", "Pacific/Pago_Pago",
                "America/Sao_Paulo", "Africa/Nairobi", "Asia/Tokyo", "UTC" };
        for (String id : ids) {
            TimeZone tz = TimeZone.getTimeZone(id);
            DisplayZone z = DisplayZone.localAtPoint(tz);
            DisplayZone dev = DisplayZone.of(tz);
            sb.append(id).append(":\n");
            for (long t : new long[] { jan, jul })
                sb.append("  ").append(Dump.iso(t)).append(' ').append(z.suffix(t)).append(' ')
                        .append(z.offsetMillis(t) / 60000L).append(" | ").append(z.describe(t))
                        .append(" | ").append(dev.describe(t)).append('\n');
        }
        sb.append("== zone changes\n");
        DisplayZone ny = DisplayZone.localAtPoint(NEW_YORK);
        long[][] spans = { { 1793466000000L, 1793552400000L }, // 31 Oct-1 Nov 2026 US fall back
                { 1804957200000L, 1805043600000L }, // 13-14 Mar 2027 US spring forward
                { 1794848400000L, 1794934800000L } }; // no change
        for (long[] s : spans) {
            long t = ny.offsetChange(s[0], s[1]);
            sb.append(Dump.iso(s[0])).append(" .. ").append(Dump.iso(s[1])).append(": ")
                    .append(Dump.time(t)).append('\n');
        }
        sb.append("ZULU utc=").append(DisplayZone.ZULU.isUtc()).append(' ')
                .append(DisplayZone.ZULU.describe(0)).append('\n');

        sb.append("== times\n");
        DisplayZone[] zs = { DisplayZone.ZULU, ny, DisplayZone.fixedMinutes(210),
                DisplayZone.fixedMinutes(-570), DisplayZone.nautical(56) };
        long[] ts = { NightReport.NONE, 0L, 1794848400000L, 1794848429999L, 1794848430000L,
                1794877199999L, -86399999L };
        for (DisplayZone z : zs)
            for (long t : ts)
                sb.append(Dump.time(t)).append(" | ").append(z.suffix(t == NightReport.NONE
                        ? 0 : t)).append(": hhmm=").append(Formats.hhmm(t, z)).append(" time=")
                        .append(Formats.time(t, z)).append(" withZulu=")
                        .append(Formats.timeWithZulu(t, z, true)).append(" noZulu=")
                        .append(Formats.timeWithZulu(t, z, false)).append('\n');
        sb.append("== numbers\n");
        double[] lux = { Double.NaN, 0, 0.00005, 0.0001, 0.00049, 0.0022, 0.0999, 0.1, 0.25,
                9.999, 10, 54.4, 120000 };
        for (double v : lux)
            sb.append("lux ").append(Golden.num(v, 6)).append(" = ").append(Formats.lux(v))
                    .append('\n');
        double[] pc = { Double.NaN, 0, 0.004, 0.005, 0.5, 0.995, 1 };
        for (double v : pc)
            sb.append("percent ").append(Golden.num(v, 4)).append(" = ")
                    .append(Formats.percent(v)).append('\n');
        double[] deg = { Double.NaN, -1, 0, 0.5, 71.4, 359.4, 359.6, 360, 725 };
        for (double v : deg)
            sb.append("degrees ").append(Golden.num(v, 2)).append(" = ")
                    .append(Formats.degrees(v)).append(" altitude=")
                    .append(Formats.altitude(v)).append('\n');
        NightReport.MoonEvent me = new NightReport.MoonEvent(1794880000000L, true, 71.2);
        sb.append("moon event: ").append(Formats.moonEvent(me, ny)).append('\n');

        sb.append("== clock changes in a night\n");
        Object[][] cc = { { DC, CivilDate.fromCivil(2026, 10, 31), "America/New_York" },
                { DC, DATES[2], "America/New_York" },
                { DC, DATES[0], "America/New_York" },
                { LONDON, CivilDate.fromCivil(2027, 3, 27), "Europe/London" },
                { SYDNEY, CivilDate.fromCivil(2027, 4, 3), "Australia/Sydney" },
                { new Site("Lord Howe", -31.55, 159.08), CivilDate.fromCivil(2027, 4, 3),
                        "Australia/Lord_Howe" },
                { ST_JOHNS, CivilDate.fromCivil(2026, 10, 31), "America/St_Johns" } };
        for (Object[] k : cc) {
            Site s = (Site) k[0];
            DisplayZone z = DisplayZone.localAtPoint(TimeZone.getTimeZone((String) k[2]));
            NightReport n = NightCalculator.compute(s.lat, s.lon, (Long) k[1], z,
                    PlanSettings.defaults());
            String c = Formats.clockChange(n, z);
            sb.append(s.name).append(' ').append(CivilDate.label((Long) k[1])).append(": ")
                    .append(c == null ? "none" : ScreenText.esc(c)).append('\n');
        }

        sb.append("== calendar\n");
        long[] days = { -719468, -1, 0, 59, 11016, 20773, DATES[2], 2932896 };
        for (long d : days) {
            int[] c = CivilDate.toCivil(d);
            sb.append(d).append(": ").append(c[0]).append('-').append(c[1]).append('-')
                    .append(c[2]).append(" back=").append(CivilDate.fromCivil(c[0], c[1], c[2]))
                    .append(" label=").append(CivilDate.label(d)).append(" short=")
                    .append(CivilDate.shortLabel(d)).append(" weekday=")
                    .append(CivilDate.weekday(d)).append('\n');
        }
        for (DisplayZone z : zs) {
            sb.append("local 0130 on ").append(CivilDate.label(DATES[2] + 1)).append(" in ")
                    .append(z.suffix(0)).append(": ")
                    .append(Dump.iso(CivilDate.localToUtc(DATES[2] + 1, 90, z)))
                    .append("; 0230: ")
                    .append(Dump.iso(CivilDate.localToUtc(DATES[2] + 1, 150, z)))
                    .append("; day of NOW: ").append(CivilDate.epochDayOf(NOW, z)).append('\n');
        }
        sb.append("== night frames\n");
        for (double lon : new double[] { -180, -77.04, 0, 55.5, 85.3, 179.9 }) {
            sb.append("lon ").append(Golden.num(lon, 2)).append(": frame ")
                    .append(NightCalculator.frameFor(lon).describe(0)).append(", night of NOW ")
                    .append(CivilDate.label(NightCalculator.nightOf(NOW, lon))).append('\n');
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // Preferences

    static String prefsSnapshot() {
        StringBuilder sb = new StringBuilder();
        sb.append("== settings from preferences\n");
        Object[][] maps = { {}, { IllumPrefs.STANDARD, "usn" },
                { IllumPrefs.STANDARD, "army" }, { IllumPrefs.STANDARD, "bogus" },
                { IllumPrefs.STANDARD, "custom" },
                { IllumPrefs.STANDARD, "custom", IllumPrefs.CUSTOM_LUX, "0.5" },
                { IllumPrefs.STANDARD, "custom", IllumPrefs.CUSTOM_LUX, "-3" },
                { IllumPrefs.STANDARD, "custom", IllumPrefs.CUSTOM_LUX, "abc" },
                { IllumPrefs.STANDARD, "custom", IllumPrefs.CUSTOM_LUX, 5000.0 },
                { IllumPrefs.STANDARD, "custom", IllumPrefs.CUSTOM_METHOD, "moon",
                        IllumPrefs.CUSTOM_ILLUM, "150", IllumPrefs.CUSTOM_ALT, "-5" },
                { IllumPrefs.STANDARD, "custom", IllumPrefs.CUSTOM_METHOD, "moon",
                        IllumPrefs.CUSTOM_ILLUM, 35, IllumPrefs.CUSTOM_ALT, "NaN" },
                { IllumPrefs.MISSION, "conceal" }, { IllumPrefs.MISSION, "other" },
                { IllumPrefs.WINDOW, "sun" }, { IllumPrefs.WINDOW, "custom" },
                { IllumPrefs.WINDOW, "custom", IllumPrefs.WINDOW_START, "21:30",
                        IllumPrefs.WINDOW_END, "0345L" },
                { IllumPrefs.WINDOW, "custom", IllumPrefs.WINDOW_START, "2500",
                        IllumPrefs.WINDOW_END, "12" },
                { IllumPrefs.TOLERANCE, "0" }, { IllumPrefs.TOLERANCE, "75" },
                { IllumPrefs.TOLERANCE, " 25 " }, { IllumPrefs.SKY, "thin" },
                { IllumPrefs.SKY, "average" }, { IllumPrefs.SKY, "stratus" },
                { IllumPrefs.SKY, "fog" }, { IllumPrefs.NIGHT_SKY, true },
                { IllumPrefs.NIGHT_SKY, "TRUE" }, { IllumPrefs.NIGHT_SKY, "yes" },
                { IllumPrefs.STANDARD, "" } };
        for (Object[] kv : maps) {
            Map<String, Object> m = new HashMap<>();
            for (int i = 0; i < kv.length; i += 2)
                m.put((String) kv[i], kv[i + 1]);
            sb.append("-- ").append(describe(kv)).append('\n');
            sb.append(Dump.of(IllumPrefs.settings(m)));
        }
        sb.append("-- null map\n").append(Dump.of(IllumPrefs.settings(null)));

        sb.append("== display zone choices\n");
        Object[][] zones = { {}, { IllumPrefs.TIME_ZONE, "auto" },
                { IllumPrefs.TIME_ZONE, "device" }, { IllumPrefs.TIME_ZONE, "military" },
                { IllumPrefs.TIME_ZONE, "ao" }, { IllumPrefs.TIME_ZONE, "zulu" },
                { IllumPrefs.TIME_ZONE, "manual" },
                { IllumPrefs.TIME_ZONE, "manual", IllumPrefs.MANUAL_OFFSET, "3.5" },
                { IllumPrefs.TIME_ZONE, "manual", IllumPrefs.MANUAL_OFFSET, "-9.75" },
                { IllumPrefs.TIME_ZONE, "manual", IllumPrefs.MANUAL_OFFSET, "20" },
                { IllumPrefs.TIME_ZONE, "manual", IllumPrefs.MANUAL_OFFSET, "x" },
                { IllumPrefs.TIME_ZONE, "something" } };
        Site[] at = { DC, IRAN, KATHMANDU, OCEAN, PHOENIX };
        for (Object[] kv : zones) {
            Map<String, Object> m = new HashMap<>();
            for (int i = 0; i < kv.length; i += 2)
                m.put((String) kv[i], kv[i + 1]);
            sb.append("-- ").append(describe(kv)).append('\n');
            for (Site s : at) {
                sb.append("  ").append(s.name).append(": map, self far: ")
                        .append(IllumPrefs.zone(m, s.lat, s.lon, Double.NaN, Double.NaN,
                                NEW_YORK, NOW, map).describe(NOW));
                sb.append(" | no map, self here: ")
                        .append(IllumPrefs.zone(m, s.lat, s.lon, s.lat + 0.2, s.lon,
                                NEW_YORK, NOW).describe(NOW));
                sb.append(" | no map, self far: ")
                        .append(IllumPrefs.zone(m, s.lat, s.lon, s.lat + 2, s.lon, NEW_YORK,
                                NOW).describe(NOW))
                        .append('\n');
            }
        }
        sb.append("== local time without the map\n");
        TimeZone[] devs = { NEW_YORK, TimeZone.getTimeZone("UTC"),
                TimeZone.getTimeZone("America/Chicago"), TimeZone.getTimeZone("Asia/Tehran") };
        double[][] selves = { { Double.NaN, Double.NaN }, { DC.lat, DC.lon },
                { DC.lat + 0.85, DC.lon }, { DC.lat + 0.95, DC.lon }, { IRAN.lat, IRAN.lon } };
        for (TimeZone dev : devs)
            for (double[] self : selves)
                for (Site s : new Site[] { DC, IRAN })
                    sb.append(dev.getID()).append(" self=").append(Golden.num(self[0], 4))
                            .append(',').append(Golden.num(self[1], 4)).append(" at ")
                            .append(s.name).append(": ")
                            .append(IllumPrefs.localAt(s.lat, s.lon, self[0], self[1], dev, NOW)
                                    .describe(NOW))
                            .append('\n');
        sb.append("null device zone: ")
                .append(IllumPrefs.localAt(DC.lat, DC.lon, DC.lat, DC.lon, null, NOW)
                        .describe(NOW))
                .append('\n');
        sb.append("== civil zone lookups\n");
        for (Site s : SITES) {
            TimeZone tz = IllumPrefs.civilZone(map, s.lat, s.lon);
            sb.append(s.name).append(": ").append(map.zoneAt(s.lat, s.lon)).append(" -> ")
                    .append(tz == null ? "null" : tz.getID()).append('\n');
        }
        sb.append("no map: ").append(IllumPrefs.civilZone(null, DC.lat, DC.lon)).append('\n');
        sb.append("== migration\n");
        for (Object v : new Object[] { null, "device", "ao", "auto", "military", "zulu",
                "manual", 5 })
            sb.append(v).append(" -> ").append(IllumPrefs.migrateZone(v)).append('\n');
        sb.append("== clock text\n");
        for (String s : new String[] { null, "", "2200", "22:00", "2200L", "0", "930", "0930",
                "12345", "2400", "2360", "-100", "ab" })
            sb.append(s == null ? "null" : "\"" + s + "\"").append(" -> ")
                    .append(IllumPrefs.hhmmToMinutes(s, -1)).append('\n');
        sb.append("== flags\n");
        Object[][] flags = { {}, { IllumPrefs.SHOW_ZULU, false },
                { IllumPrefs.SHOW_ZULU, "false" }, { IllumPrefs.ALL_TWILIGHT, true },
                { IllumPrefs.TERRAIN, "true" }, { IllumPrefs.PLAN_NIGHTS, "0" },
                { IllumPrefs.PLAN_NIGHTS, "7" }, { IllumPrefs.PLAN_NIGHTS, 120 },
                { IllumPrefs.PLAN_NIGHTS, "14.6" }, { IllumPrefs.PLAN_NIGHTS, "x" } };
        for (Object[] kv : flags) {
            Map<String, Object> m = new HashMap<>();
            for (int i = 0; i < kv.length; i += 2)
                m.put((String) kv[i], kv[i + 1]);
            sb.append(describe(kv)).append(": showZulu=").append(IllumPrefs.showZulu(m))
                    .append(" allTwilight=").append(IllumPrefs.allTwilight(m))
                    .append(" terrain=").append(IllumPrefs.terrain(m)).append(" planNights=")
                    .append(IllumPrefs.planNights(m)).append('\n');
        }
        sb.append("== standards\n");
        for (LightStandard s : new LightStandard[] { LightStandard.USAF, LightStandard.USN,
                LightStandard.ARMY, LightStandard.byId("other"), LightStandard.byId(null),
                LightStandard.custom(LightStandard.Method.LUX, 0.0005, 0, 0),
                LightStandard.custom(LightStandard.Method.MOON_RULE, 0.0022, 33.3, 12.5) }) {
            sb.append(Dump.of(s));
            sb.append("  isHighLight(0.003,0,10,10)=").append(s.isHighLight(0.003, 0, 10, 10))
                    .append(" (0.001,0.003,0,0)=").append(s.isHighLight(0.001, 0.003, 0, 0))
                    .append(" (0.001,0,35,50)=").append(s.isHighLight(0.001, 0, 35, 50))
                    .append('\n');
        }
        return sb.toString();
    }

    static String describe(Object[] kv) {
        if (kv.length == 0)
            return "(empty)";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < kv.length; i += 2) {
            if (i > 0)
                sb.append(", ");
            Object v = kv[i + 1];
            sb.append(kv[i]).append('=').append(v instanceof String ? "\"" + v + "\"" : v)
                    .append(v == null ? "" : " (" + v.getClass().getSimpleName() + ")");
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // Time zone map: 1 degree grid

    static String tzmapSnapshot() {
        StringBuilder sb = new StringBuilder();
        sb.append("zones: ").append(map.zoneCount()).append('\n');
        for (int row = 0; row < 180; row++) {
            double lat = 89.5 - row;
            StringBuilder ids = new StringBuilder();
            java.util.Set<String> distinct = new java.util.TreeSet<>();
            int none = 0;
            for (int col = 0; col < 360; col++) {
                String id = map.zoneAt(lat, -179.5 + col);
                ids.append(id).append(',');
                if (id == null)
                    none++;
                else
                    distinct.add(id);
            }
            sb.append(Golden.num(lat, 1)).append(": ").append(distinct.size())
                    .append(" zones, ").append(none).append(" none, crc ")
                    .append(Dump.crc(ids.toString())).append('\n');
        }
        double[][] pts = { { 90, 0 }, { -90, 0 }, { 0, 180 }, { 0, -180 }, { 91, 0 },
                { 0, 540 }, { Double.NaN, 0 }, { 36.0, -114.7 }, { 36.9, -110.3 },
                { 35.3, -111.4 }, { 33.0, 74.5 }, { 31.6, 34.8 } };
        for (double[] p : pts)
            sb.append(Golden.num(p[0], 2)).append(',').append(Golden.num(p[1], 2)).append(": ")
                    .append(map.zoneAt(p[0], p[1])).append('\n');
        for (Site s : SITES)
            sb.append(s.name).append(": ").append(map.zoneAt(s.lat, s.lon)).append('\n');
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // Ephemeris and illuminance

    static String ephemerisSnapshot() {
        StringBuilder sb = new StringBuilder();
        long[] ts = { 946728000000L, // J2000.0
                1794848400000L, 1794891600000L, 1805002200000L, 1813633200000L,
                4102444800000L }; // 2100-01-01
        for (long t : ts)
            sb.append("JD ").append(Dump.iso(t)).append(" = ")
                    .append(Golden.num(Ephemeris.julianDay(t), 8)).append('\n');
        Site[] sites = { DC, SYDNEY, LONGYEARBYEN, QUITO, OCEAN };
        for (Site s : sites)
            for (long t : ts) {
                SkyState st = Ephemeris.compute(t, s.lat, s.lon);
                sb.append("== ").append(s.name).append(' ').append(Dump.iso(t)).append('\n');
                sb.append(Dump.of(st));
                sb.append("sunAltitude=")
                        .append(Golden.num(Ephemeris.sunAltitude(t, s.lat, s.lon), 6))
                        .append(" sunLux=").append(Golden.num(Illuminance.sunLux(st), 9))
                        .append(" moonLux=").append(Golden.num(Illuminance.moonLux(st), 9))
                        .append(" norm360(-725.5)=")
                        .append(Golden.num(Ephemeris.norm360(-725.5), 4)).append('\n');
            }
        sb.append("== sun illuminance by altitude\n");
        for (int a = -24; a <= 20; a += 1)
            sb.append(a).append(": ").append(Golden.num(Illuminance.sunLux(a), 9)).append('\n');
        sb.append("== moon illuminance (altitude, elongation, distance)\n");
        for (int a = -2; a <= 90; a += 8)
            for (int e = 0; e <= 180; e += 30)
                sb.append(a).append(',').append(e).append(",384400: ")
                        .append(Golden.num(Illuminance.moonLux(a, e, 384400), 9))
                        .append(" | 356500: ")
                        .append(Golden.num(Illuminance.moonLux(a, e, 356500), 9)).append('\n');
        sb.append("night sky lux: ").append(Golden.num(Illuminance.NIGHT_SKY_LUX, 6))
                .append('\n');
        return sb.toString();
    }
}
