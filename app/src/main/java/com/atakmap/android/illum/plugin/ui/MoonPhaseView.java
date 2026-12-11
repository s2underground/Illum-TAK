package com.atakmap.android.illum.plugin.ui;

import android.content.Context;

import com.atakmap.android.illum.plugin.core.screen.MoonPicture;

/**
 * A moon phase disk. The core's {@link MoonPicture} draws it; the pane
 * passes the picture from its screen with {@link #setPicture}.
 */
public class MoonPhaseView extends DrawingView {

    public MoonPhaseView(Context context) {
        super(context);
        setPicture(new MoonPicture(0.5, true, false));
        setContentDescription(null); // as 1.1.1: described once a phase is set
    }
}
