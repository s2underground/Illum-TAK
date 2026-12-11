package com.atakmap.android.illum.plugin.core.screen;

import com.atakmap.android.illum.plugin.core.DisplayZone;
import com.atakmap.android.illum.plugin.core.HorizonProfile;
import com.atakmap.android.illum.plugin.core.NightCalculator;
import com.atakmap.android.illum.plugin.core.NightReport;
import com.atakmap.android.illum.plugin.core.PlanSettings;

import java.util.Collections;
import java.util.List;

/**
 * The nights the pane shows: the planning grid from tonight, and the
 * selected night (from the grid, or computed on its own when it is outside
 * it). A failed computation keeps the error for the host to show and log.
 */
public final class NightPlan {

    public static final String FAILED = "Could not compute light data for this location.";

    public final List<NightReport> nights;
    /** The selected night; null when the computation failed. */
    public final NightReport selected;
    /** What to tell the user when it failed, or null. */
    public final String error;
    /** What went wrong, for the host's log, or null. */
    public final RuntimeException failure;

    private NightPlan(List<NightReport> nights, NightReport selected, String error,
            RuntimeException failure) {
        this.nights = nights;
        this.selected = selected;
        this.error = error;
        this.failure = failure;
    }

    public static NightPlan compute(double lat, double lon, long firstDay, int nights,
            long selectedDay, DisplayZone zone, PlanSettings settings, HorizonProfile horizon) {
        try {
            List<NightReport> plan = NightCalculator.range(lat, lon, firstDay, nights, zone,
                    settings, horizon);
            long idx = selectedDay - firstDay;
            NightReport selected = idx >= 0 && idx < plan.size() ? plan.get((int) idx)
                    : NightCalculator.compute(lat, lon, selectedDay, zone, settings, horizon);
            return new NightPlan(plan, selected, null, null);
        } catch (RuntimeException e) {
            return failed(e);
        }
    }

    public static NightPlan failed(RuntimeException e) {
        return new NightPlan(Collections.<NightReport> emptyList(), null, FAILED, e);
    }
}
