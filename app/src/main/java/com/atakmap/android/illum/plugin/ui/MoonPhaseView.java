package com.atakmap.android.illum.plugin.ui;

import android.content.Context;

import com.atakmap.android.illum.plugin.core.screen.MoonPicture;

/** A moon phase disk; the core's {@link MoonPicture} draws it. */
public class MoonPhaseView extends DrawingView {

    public MoonPhaseView(Context context) {
        super(context);
        setPicture(new MoonPicture(0.5, true, false));
        setContentDescription(null);
    }

    /**
     * @param illumFraction illuminated fraction 0..1
     * @param waxing true while the moon is waxing
     * @param southernHemisphere observer latitude below 0
     */
    public void setPhase(double illumFraction, boolean waxing, boolean southernHemisphere) {
        setPicture(new MoonPicture(illumFraction, waxing, southernHemisphere));
    }
}
