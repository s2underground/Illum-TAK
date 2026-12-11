package com.atakmap.android.illum.plugin.core.draw;

/**
 * Something the core can draw at whatever size the host gives it (a view's
 * width and height in pixels, and its screen density).
 */
public interface Picture {

    /** What it shows, for screen readers. */
    String description();

    /**
     * @param density pixels per dp
     * @param scaledDensity pixels per sp (text, follows the user's font size)
     */
    Drawing draw(int widthPx, int heightPx, float density, float scaledDensity);
}
