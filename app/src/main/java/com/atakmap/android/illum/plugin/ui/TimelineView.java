package com.atakmap.android.illum.plugin.ui;

import android.content.Context;

import com.atakmap.android.illum.plugin.core.screen.TimelinePicture;

/**
 * The night timeline strip. The core's {@link TimelinePicture} draws it; the
 * pane passes the picture from its screen with {@link #setPicture}.
 */
public class TimelineView extends DrawingView {

    public TimelineView(Context context) {
        super(context);
        setPicture(new TimelinePicture(null, null, null)); // black until data comes
    }
}
