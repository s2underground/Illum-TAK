package com.atakmap.android.illum.plugin.core.screen;

/**
 * Colour roles for screen text. Each host maps them to its own palette, so a
 * light desktop theme can differ without the core knowing. Copied from
 * Blast (its plugin-specific roles left out); where Illum needs an exact
 * colour it uses an {@link Ink} with an ARGB value instead.
 */
public enum Tone {
    /** The host's default text colour (dialogs follow the host theme). */
    DEFAULT,
    /** Normal text. */
    TEXT,
    /** Secondary text. */
    DIM,
    /** Caution. */
    AMBER,
    /** Danger. */
    RED,
    /** Good. */
    GREEN,
    /** Section headings. */
    BLUE
}
