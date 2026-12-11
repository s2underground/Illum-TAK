package com.atakmap.android.illum.plugin.core.screen;

/**
 * Illum's stoplight banner: a coloured box with a title (rating and light
 * level), a line underneath (window, standard, mission) and the moon.
 */
public final class Banner extends Item {

    public final Ink background;
    public final String title;
    public final String sub;
    public final Ink text;
    /** The moon beside the title, or null to leave it as it is. */
    public final MoonPicture moon;

    public Banner(String slot, Ink background, String title, String sub, Ink text,
            MoonPicture moon) {
        super(slot);
        this.background = background;
        this.title = title == null ? "" : title;
        this.sub = sub == null ? "" : sub;
        this.text = text;
        this.moon = moon;
    }
}
