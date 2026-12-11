package com.atakmap.android.illum.plugin.ui;

import android.app.DatePickerDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PointF;
import android.os.Handler;
import android.os.Looper;
import android.preference.PreferenceManager;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.DatePicker;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;
import android.widget.Toast;

import com.atak.plugins.impl.PluginLayoutInflater;
import com.atakmap.android.illum.plugin.R;
import com.atakmap.android.illum.plugin.core.CivilDate;
import com.atakmap.android.illum.plugin.core.DisplayZone;
import com.atakmap.android.illum.plugin.core.TzMap;
import com.atakmap.android.illum.plugin.core.HorizonProfile;
import com.atakmap.android.illum.plugin.core.IllumPrefs;
import com.atakmap.android.illum.plugin.core.NightCalculator;
import com.atakmap.android.illum.plugin.core.PlanSettings;
import com.atakmap.android.illum.plugin.core.screen.Banner;
import com.atakmap.android.illum.plugin.core.screen.Cells;
import com.atakmap.android.illum.plugin.core.screen.Ink;
import com.atakmap.android.illum.plugin.core.screen.Item;
import com.atakmap.android.illum.plugin.core.screen.NightPlan;
import com.atakmap.android.illum.plugin.core.screen.PaneScreen;
import com.atakmap.android.illum.plugin.core.screen.PaneScreen.TerrainStatus;
import com.atakmap.android.illum.plugin.core.screen.PictureItem;
import com.atakmap.android.illum.plugin.core.screen.PlanRow;
import com.atakmap.android.illum.plugin.core.screen.Screen;
import com.atakmap.android.illum.plugin.core.screen.Styled;
import com.atakmap.android.illum.plugin.core.screen.Text;
import com.atakmap.android.maps.MapEvent;
import com.atakmap.android.maps.MapEventDispatcher;
import com.atakmap.android.maps.MapItem;
import com.atakmap.android.maps.MapView;
import com.atakmap.android.maps.Marker;
import com.atakmap.android.maps.PointMapItem;
import com.atakmap.android.toolbar.widgets.TextContainer;
import com.atakmap.android.util.ATAKUtilities;
import com.atakmap.app.SettingsActivity;
import com.atakmap.coremap.conversions.CoordinateFormat;
import com.atakmap.coremap.conversions.CoordinateFormatUtilities;
import com.atakmap.coremap.log.Log;
import com.atakmap.coremap.maps.coords.GeoPoint;
import com.atakmap.coremap.maps.coords.GeoPointMetaData;

import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The Illum pane: location, night card, timeline and the planning grid.
 * All astronomy runs on one background thread; what the pane shows comes
 * from the core ({@link PaneScreen}) and this class only renders it into
 * the layout's views. UI-thread only unless noted.
 */
public final class IllumPane implements SharedPreferences.OnSharedPreferenceChangeListener {

    private static final String TAG = "IllumPane";
    public static final String TOOL_KEY = "illum_preferences";

    private final Context plugin;
    private final MapView mapView;
    private final SharedPreferences prefs;
    private final View root;
    private final ScrollView scroll;
    private final TextView shadowTitle, shadowLines, timesZone;
    private final TextView locName, locCoord, dateLabel, bannerTitle, bannerSub, notes,
            planHeader, standardRef;
    private final LinearLayout banner, planRows;
    private final TableLayout timesTable;
    private final TimelineView timeline;
    private final MoonPhaseView bannerMoon;
    private final TextView glossaryToggle, glossary;
    private final Button pickBtn;

    private final ExecutorService exec = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private int generation;
    private boolean disposed;

    private double lat = Double.NaN, lon = Double.NaN;
    private String source = "self";
    private String placeName = "";
    private long selectedDay = Long.MIN_VALUE;
    private boolean followTonight = true;

    private boolean picking;
    private MapEventDispatcher.MapEventDispatchListener pickListener;

    /** Immutable inputs for one computation. */
    static final class Inputs {
        double lat, lon;
        PlanSettings settings;
        /** Set on the compute thread (needs the time zone map). */
        DisplayZone zone;
        Map<String, ?> prefs;
        double selfLat, selfLon;
        long firstDay;
        int nights;
        long selectedDay;
        boolean showZulu, allTwilight, terrain;
    }

    /** Immutable results. */
    static final class Result {
        Inputs in;
        NightPlan plan;
        TerrainStatus terrainStatus = TerrainStatus.OFF;
        HorizonProfile horizon;
        long terrainMillis;
    }

    /** Last terrain lookup; touched only on the compute thread. */
    private static final class TerrainCache {
        final double lat, lon;
        final HorizonProfile profile;
        final TerrainStatus status;
        final long millis;

        TerrainCache(double lat, double lon, HorizonProfile profile, TerrainStatus status,
                long millis) {
            this.lat = lat;
            this.lon = lon;
            this.profile = profile;
            this.status = status;
            this.millis = millis;
        }
    }

    private TerrainCache terrainCache;

    private Result last;

    private final Runnable debouncedRecompute = new Runnable() {
        @Override
        public void run() {
            recompute();
        }
    };

    public IllumPane(Context pluginContext, MapView mapView) {
        this.plugin = pluginContext;
        this.mapView = mapView;
        this.prefs = PreferenceManager.getDefaultSharedPreferences(mapView.getContext());
        migrateZonePref(prefs);

        root = PluginLayoutInflater.inflate(pluginContext, R.layout.illum_pane, null);
        scroll = root.findViewById(R.id.illum_scroll);
        locName = root.findViewById(R.id.loc_name);
        locCoord = root.findViewById(R.id.loc_coord);
        dateLabel = root.findViewById(R.id.date_label);
        banner = root.findViewById(R.id.banner);
        bannerTitle = root.findViewById(R.id.banner_title);
        bannerSub = root.findViewById(R.id.banner_sub);
        timesTable = root.findViewById(R.id.times_table);
        timesZone = root.findViewById(R.id.times_zone);
        notes = root.findViewById(R.id.notes);
        shadowTitle = root.findViewById(R.id.shadow_title);
        shadowLines = root.findViewById(R.id.shadow_lines);
        planHeader = root.findViewById(R.id.plan_header);
        planRows = root.findViewById(R.id.plan_rows);
        standardRef = root.findViewById(R.id.standard_ref);
        pickBtn = root.findViewById(R.id.btn_pick);

        timeline = new TimelineView(pluginContext);
        FrameLayout holder = root.findViewById(R.id.timeline_holder);
        holder.addView(timeline, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        bannerMoon = new MoonPhaseView(pluginContext);
        FrameLayout moonHolder = root.findViewById(R.id.moon_holder);
        moonHolder.addView(bannerMoon, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        glossaryToggle = root.findViewById(R.id.glossary_toggle);
        glossary = root.findViewById(R.id.glossary);
        glossaryToggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean show = glossary.getVisibility() != View.VISIBLE;
                glossary.setVisibility(show ? View.VISIBLE : View.GONE);
                glossaryToggle.setText(show ? R.string.glossary_hide : R.string.glossary_show);
            }
        });

        root.findViewById(R.id.btn_self).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopPick();
                useSelf(true);
            }
        });
        root.findViewById(R.id.btn_center).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopPick();
                useCenter();
            }
        });
        pickBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (picking)
                    stopPick();
                else
                    startPick();
            }
        });
        root.findViewById(R.id.btn_prev).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shiftDay(-1);
            }
        });
        root.findViewById(R.id.btn_next).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shiftDay(1);
            }
        });
        root.findViewById(R.id.btn_today).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                followTonight = true;
                recompute();
            }
        });
        dateLabel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickDate();
            }
        });
        root.findViewById(R.id.btn_settings).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SettingsActivity.start(TOOL_KEY, null);
            }
        });

        restoreLocation();
        prefs.registerOnSharedPreferenceChangeListener(this);
    }

    public View getView() {
        return root;
    }

    /** Called each time the pane is shown. */
    public void onShow() {
        if ("self".equals(source))
            useSelf(false);
        else
            recompute();
    }

    public void dispose() {
        disposed = true;
        stopPick();
        ui.removeCallbacks(debouncedRecompute);
        prefs.unregisterOnSharedPreferenceChangeListener(this);
        exec.shutdownNow();
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences sp, String key) {
        if (key == null || !key.startsWith(IllumPrefs.PREFIX) || key.startsWith("illum_last_"))
            return;
        ui.removeCallbacks(debouncedRecompute);
        ui.postDelayed(debouncedRecompute, 300);
    }

    // ------------------------------------------------------------------
    // Location
    // ------------------------------------------------------------------

    private void restoreLocation() {
        double la = parse(prefs.getString(IllumPrefs.LAST_LAT, null));
        double lo = parse(prefs.getString(IllumPrefs.LAST_LON, null));
        if (!Double.isNaN(la) && !Double.isNaN(lo)) {
            lat = la;
            lon = lo;
            source = prefs.getString(IllumPrefs.LAST_SOURCE, "pick");
            placeName = prefs.getString(IllumPrefs.LAST_NAME, "");
        } else {
            source = "self";
        }
    }

    private static double parse(String s) {
        if (s == null)
            return Double.NaN;
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    private void useSelf(boolean userAsked) {
        Marker self = ATAKUtilities.findSelf(mapView);
        GeoPoint gp = self != null ? self.getPoint() : null;
        if (gp != null && gp.isValid() && !(gp.getLatitude() == 0 && gp.getLongitude() == 0)) {
            setLocation(gp.getLatitude(), gp.getLongitude(), "self",
                    plugin.getString(R.string.loc_self));
            return;
        }
        if (userAsked || Double.isNaN(lat)) {
            if (userAsked)
                Toast.makeText(mapView.getContext(), plugin.getString(R.string.no_self),
                        Toast.LENGTH_SHORT).show();
            useCenter();
        } else {
            recompute(); // keep the last known place
        }
    }

    private void useCenter() {
        GeoPointMetaData c = mapView.getCenterPoint();
        GeoPoint gp = c != null ? c.get() : null;
        if (gp != null && gp.isValid())
            setLocation(gp.getLatitude(), gp.getLongitude(), "center",
                    plugin.getString(R.string.loc_center));
    }

    private void setLocation(double la, double lo, String src, String name) {
        lat = la;
        lon = lo;
        source = src;
        placeName = name == null ? "" : name;
        prefs.edit()
                .putString(IllumPrefs.LAST_LAT, Double.toString(la))
                .putString(IllumPrefs.LAST_LON, Double.toString(lo))
                .putString(IllumPrefs.LAST_SOURCE, src)
                .putString(IllumPrefs.LAST_NAME, placeName)
                .apply();
        recompute();
    }

    private void startPick() {
        final MapEventDispatcher d = mapView.getMapEventDispatcher();
        d.pushListeners();
        d.clearListeners(MapEvent.MAP_CLICK);
        d.clearListeners(MapEvent.ITEM_CLICK);
        d.clearListeners(MapEvent.MAP_LONG_PRESS);
        pickListener = new MapEventDispatcher.MapEventDispatchListener() {
            @Override
            public void onMapEvent(MapEvent event) {
                onPicked(event);
            }
        };
        d.addMapEventListener(MapEvent.MAP_CLICK, pickListener);
        d.addMapEventListener(MapEvent.ITEM_CLICK, pickListener);
        d.addMapEventListener(MapEvent.MAP_LONG_PRESS, pickListener);
        picking = true;
        pickBtn.setText(R.string.cancel);
        TextContainer.getInstance().displayPrompt(plugin.getString(R.string.pick_prompt));
    }

    private void onPicked(MapEvent event) {
        GeoPoint gp = null;
        String name = "Map point";
        MapItem item = event.getItem();
        if (MapEvent.ITEM_CLICK.equals(event.getType()) && item instanceof PointMapItem) {
            gp = ((PointMapItem) item).getPoint();
            String n = ATAKUtilities.getDisplayName(item);
            if (n != null && !n.isEmpty())
                name = n;
        } else {
            PointF p = event.getPointF();
            if (p != null) {
                GeoPointMetaData m = mapView.inverseWithElevation(p.x, p.y);
                if (m != null)
                    gp = m.get();
            }
        }
        stopPick();
        if (gp != null && gp.isValid())
            setLocation(gp.getLatitude(), gp.getLongitude(), "pick", name);
    }

    private void stopPick() {
        if (!picking)
            return;
        picking = false;
        MapEventDispatcher d = mapView.getMapEventDispatcher();
        if (pickListener != null) {
            d.removeMapEventListener(MapEvent.MAP_CLICK, pickListener);
            d.removeMapEventListener(MapEvent.ITEM_CLICK, pickListener);
            d.removeMapEventListener(MapEvent.MAP_LONG_PRESS, pickListener);
            pickListener = null;
        }
        d.popListeners();
        TextContainer.getInstance().closePrompt();
        pickBtn.setText(R.string.loc_pick);
    }

    // ------------------------------------------------------------------
    // Dates
    // ------------------------------------------------------------------

    private static long tonight(double lonDeg) {
        // the night (at the location) whose noon-to-noon frame contains "now"
        return NightCalculator.nightOf(System.currentTimeMillis(), lonDeg);
    }

    private void shiftDay(int delta) {
        if (last == null || last.in == null)
            return;
        selectedDay = last.in.selectedDay + delta;
        followTonight = false;
        recompute();
    }

    private void pickDate() {
        if (last == null || last.in == null)
            return;
        int[] c = CivilDate.toCivil(last.in.selectedDay);
        DatePickerDialog dlg = new DatePickerDialog(mapView.getContext(),
                new DatePickerDialog.OnDateSetListener() {
                    @Override
                    public void onDateSet(DatePicker view, int y, int m, int d) {
                        selectedDay = CivilDate.fromCivil(y, m + 1, d);
                        followTonight = false;
                        recompute();
                    }
                }, c[0], c[1] - 1, c[2]);
        dlg.show();
    }

    // ------------------------------------------------------------------
    // Compute
    // ------------------------------------------------------------------

    private void recompute() {
        if (disposed)
            return;
        if (Double.isNaN(lat) || Double.isNaN(lon)) {
            // no place yet: self, else map center; either one calls back here
            useSelf(false);
            return;
        }
        Map<String, ?> all = prefs.getAll();
        final Inputs in = new Inputs();
        in.lat = lat;
        in.lon = lon;
        in.settings = IllumPrefs.settings(all);
        double[] self = selfPosition();
        in.prefs = all;
        in.selfLat = self[0];
        in.selfLon = self[1];
        in.nights = IllumPrefs.planNights(all);
        in.showZulu = IllumPrefs.showZulu(all);
        in.allTwilight = IllumPrefs.allTwilight(all);
        in.terrain = IllumPrefs.terrain(all);
        in.firstDay = tonight(in.lon);
        if (followTonight || selectedDay == Long.MIN_VALUE) {
            selectedDay = in.firstDay;
            followTonight = true;
        }
        in.selectedDay = selectedDay;

        showLocation(in);
        dateLabel.setText(PaneScreen.dateText(in.selectedDay, false));
        bannerSub.setText(R.string.computing);

        final int gen = ++generation;
        try {
            exec.execute(new Runnable() {
                @Override
                public void run() {
                    final Result r = compute(in);
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            if (gen == generation && !disposed)
                                render(r);
                        }
                    });
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException e) {
            Log.w(TAG, "compute rejected (pane disposed)");
        }
    }

    /** Background thread. */
    Result compute(Inputs in) {
        Result r = new Result();
        r.in = in;
        in.zone = IllumPrefs.zone(in.prefs, in.lat, in.lon, in.selfLat, in.selfLon,
                TimeZone.getDefault(), System.currentTimeMillis(), tzMap());
        try {
            if (in.terrain) {
                TerrainCache c = terrainCache;
                if (c == null || c.lat != in.lat || c.lon != in.lon) {
                    HorizonProfile p = null;
                    TerrainStatus st;
                    long t0 = android.os.SystemClock.elapsedRealtime();
                    try {
                        p = HorizonProfile.build(in.lat, in.lon, new AtakElevationSampler(),
                                HorizonProfile.DEFAULT_RADIUS_M);
                        st = p != null ? TerrainStatus.OK : TerrainStatus.NO_DATA;
                    } catch (RuntimeException e) {
                        Log.w(TAG, "terrain lookup failed", e);
                        st = TerrainStatus.ERROR;
                    }
                    c = new TerrainCache(in.lat, in.lon, p, st,
                            android.os.SystemClock.elapsedRealtime() - t0);
                    Log.i(TAG, "terrain lookup " + st + " in " + c.millis + " ms");
                    terrainCache = c;
                }
                r.terrainStatus = c.status;
                r.horizon = c.profile;
                r.terrainMillis = c.millis;
            }
            r.plan = NightPlan.compute(in.lat, in.lon, in.firstDay, in.nights, in.selectedDay,
                    in.zone, in.settings, r.horizon);
        } catch (RuntimeException e) {
            r.plan = NightPlan.failed(e);
        }
        if (r.plan.failure != null)
            Log.e(TAG, "illumination computation failed", r.plan.failure);
        return r;
    }

    private TzMap tzMap;
    private boolean tzMapFailed;

    /** The offline time zone map, loaded once on the compute thread. */
    private TzMap tzMap() {
        if (tzMap == null && !tzMapFailed) {
            long t0 = android.os.SystemClock.elapsedRealtime();
            try {
                tzMap = TzMap.read(plugin.getAssets().open("tzmap.bin"));
                Log.i(TAG, "time zone map: " + tzMap.zoneCount() + " zones in "
                        + (android.os.SystemClock.elapsedRealtime() - t0) + " ms");
            } catch (java.io.IOException | RuntimeException e) {
                tzMapFailed = true;
                Log.w(TAG, "time zone map unavailable; using military zones", e);
            }
        }
        return tzMap;
    }

    // ------------------------------------------------------------------
    // Render
    // ------------------------------------------------------------------

    /** Device position, or NaN if there is no fix yet. */
    private double[] selfPosition() {
        try {
            Marker self = ATAKUtilities.findSelf(mapView);
            GeoPoint gp = self != null ? self.getPoint() : null;
            if (gp != null && gp.isValid()
                    && !(gp.getLatitude() == 0 && gp.getLongitude() == 0))
                return new double[] {
                        gp.getLatitude(), gp.getLongitude()
                };
        } catch (RuntimeException e) {
            Log.w(TAG, "no self position", e);
        }
        return new double[] {
                Double.NaN, Double.NaN
        };
    }

    /** 1.0's "device" becomes "auto", and "ao" becomes "military". */
    private static void migrateZonePref(SharedPreferences prefs) {
        try {
            String now = IllumPrefs.migrateZone(prefs.getString(IllumPrefs.TIME_ZONE, null));
            if (now != null)
                prefs.edit().putString(IllumPrefs.TIME_ZONE, now).apply();
        } catch (RuntimeException e) {
            Log.w(TAG, "could not migrate the time zone setting", e);
        }
    }

    private void showLocation(Inputs in) {
        locName.setText(PaneScreen.placeText(placeName));
        String coord;
        try {
            CoordinateFormat fmt = CoordinateFormat.find(prefs);
            coord = CoordinateFormatUtilities.formatToString(new GeoPoint(in.lat, in.lon), fmt);
        } catch (RuntimeException e) {
            coord = null;
        }
        if (coord == null || coord.isEmpty())
            coord = PaneScreen.coordText(in.lat, in.lon);
        locCoord.setText(coord);
    }

    /** Shows the core's screen for a result. */
    private void render(final Result r) {
        last = r;
        Inputs in = r.in;
        PaneScreen.Input pi = new PaneScreen.Input();
        pi.lat = in.lat;
        pi.lon = in.lon;
        pi.settings = in.settings;
        pi.zone = in.zone;
        pi.showZulu = in.showZulu;
        pi.allTwilight = in.allTwilight;
        pi.firstDay = in.firstDay;
        pi.selectedDay = in.selectedDay;
        pi.plan = r.plan;
        pi.terrainStatus = r.terrainStatus;
        pi.horizon = r.horizon;
        pi.terrainMillis = r.terrainMillis;
        PaneScreen pane = PaneScreen.build(pi);
        Screen s = pane.screen;

        Text date = (Text) s.slot("date");
        if (date != null)
            dateLabel.setText(date.text);
        Banner b = (Banner) s.slot("banner");
        if (b != null) {
            banner.setBackgroundColor(color(b.background));
            bannerTitle.setText(b.title);
            bannerTitle.setTextColor(color(b.text));
            bannerSub.setText(b.sub);
            bannerSub.setTextColor(color(b.text));
            if (b.moon != null)
                bannerMoon.setPicture(b.moon);
        }
        if (pane.partial)
            return; // the rest of the pane stays as it was

        timesZone.setText(text(s, "times_zone"));
        timesTable.removeAllViews();
        planRows.removeAllViews();
        for (Item it : s.items()) {
            if (it instanceof Cells)
                addRow((Cells) it);
            else if (it instanceof PlanRow)
                addPlanRow((PlanRow) it);
        }
        Item pic = s.slot("timeline");
        if (pic instanceof PictureItem)
            timeline.setPicture(((PictureItem) pic).picture);

        Text title = (Text) s.slot("shadows_title");
        int shown = title != null ? View.VISIBLE : View.GONE;
        shadowTitle.setVisibility(shown);
        shadowLines.setVisibility(shown);
        if (title != null) {
            shadowTitle.setText(title.text);
            if (title.ink != null)
                shadowTitle.setTextColor(color(title.ink));
            shadowLines.setText(text(s, "shadows_lines"));
        }
        Text n = (Text) s.slot("notes");
        notes.setVisibility(n != null ? View.VISIBLE : View.GONE);
        if (n != null)
            notes.setText(n.text);
        planHeader.setText(text(s, "plan_header"));
        standardRef.setText(text(s, "standard"));
    }

    private static String text(Screen s, String slot) {
        Item it = s.slot(slot);
        return it instanceof Text ? ((Text) it).text : "";
    }

    private static int color(Ink ink) {
        if (ink == null)
            return Color.WHITE;
        if (ink.tone == null)
            return ink.argb;
        switch (ink.tone) {
            case DIM:
                return 0xFF9E9E9E;
            case AMBER:
                return 0xFFF9A825;
            case RED:
                return 0xFFC62828;
            case GREEN:
                return 0xFF2E7D32;
            case BLUE:
                return 0xFF4DD0E1;
            default:
                return Color.WHITE;
        }
    }

    /** A core styled text as Android spans. */
    private static CharSequence spans(Styled st) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        for (Styled.Run run : st.runs()) {
            int start = sb.length();
            sb.append(run.text);
            int end = sb.length();
            if (end == start)
                continue;
            if (run.relSize != 1f)
                sb.setSpan(new RelativeSizeSpan(run.relSize), start, end,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (run.ink != null)
                sb.setSpan(new ForegroundColorSpan(color(run.ink)), start, end,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sb;
    }

    private void addRow(Cells cells) {
        TableRow row = new TableRow(plugin);
        row.setPadding(0, dp(2), 0, dp(2));
        for (Cells.Cell c : cells.cells)
            row.addView(c.label ? label(spans(c.text)) : value(spans(c.text)));
        timesTable.addView(row);
    }

    private TextView label(CharSequence s) {
        TextView t = new TextView(plugin);
        t.setText(s);
        t.setTextColor(0xFF9E9E9E);
        t.setTextSize(12);
        t.setPadding(0, 0, dp(6), 0);
        return t;
    }

    private TextView value(CharSequence s) {
        TextView t = new TextView(plugin);
        t.setText(s);
        t.setTextColor(Color.WHITE);
        t.setTextSize(14);
        t.setPadding(0, 0, dp(8), 0);
        return t;
    }

    private int dp(int v) {
        return Math.round(v * plugin.getResources().getDisplayMetrics().density);
    }

    private void addPlanRow(final PlanRow p) {
        View row = PluginLayoutInflater.inflate(plugin, R.layout.illum_plan_row, null);
        ((TextView) row.findViewById(R.id.row_date)).setText(p.date);
        TextView c = row.findViewById(R.id.row_chip);
        c.setText(p.chip);
        c.setBackgroundColor(color(p.chipBackground));
        c.setTextColor(color(p.chipText));
        c.setGravity(Gravity.CENTER);
        ((TextView) row.findViewById(R.id.row_illum)).setText(p.illum);
        ((TextView) row.findViewById(R.id.row_moon)).setText(p.moon);
        ((TextView) row.findViewById(R.id.row_hll)).setText(p.hll);
        if (p.miniMoon != null) {
            MoonPhaseView mini = new MoonPhaseView(plugin);
            mini.setPicture(p.miniMoon);
            ((FrameLayout) row.findViewById(R.id.row_moon_holder)).addView(mini,
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT));
        }
        if (p.background != null)
            row.setBackgroundColor(color(p.background));
        if (!p.header) {
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectedDay = p.epochDay;
                    followTonight = p.tonight;
                    recompute();
                    scroll.smoothScrollTo(0, 0);
                }
            });
        }
        planRows.addView(row);
    }
}
