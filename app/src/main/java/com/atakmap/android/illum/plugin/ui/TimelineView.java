package com.atakmap.android.illum.plugin.ui;

import android.content.Context;

import com.atakmap.android.illum.plugin.core.DisplayZone;
import com.atakmap.android.illum.plugin.core.NightReport;
import com.atakmap.android.illum.plugin.core.PlanSettings;
import com.atakmap.android.illum.plugin.core.screen.TimelinePicture;

/** The night timeline strip; the core's {@link TimelinePicture} draws it. */
public class TimelineView extends DrawingView {

    public TimelineView(Context context) {
        super(context);
        setPicture(new TimelinePicture(null, null, null));
    }

    public void setData(NightReport n, DisplayZone z, PlanSettings s) {
        setPicture(new TimelinePicture(n, z, s));
    }
}
