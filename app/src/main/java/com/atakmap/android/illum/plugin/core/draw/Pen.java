package com.atakmap.android.illum.plugin.core.draw;

/**
 * How a {@link Drawing} op is painted: colour, fill or outline, line width,
 * dashes, smoothing and, for text, size and alignment. Immutable; the
 * builder-style methods return a new pen. Sizes are in pixels of the
 * picture being drawn.
 */
public final class Pen {

    public enum Style {
        FILL, STROKE
    }

    public enum Align {
        LEFT, CENTER, RIGHT
    }

    public final int argb;
    public final Style style;
    /** Line width in pixels; 0 = the thinnest line the host can draw. */
    public final float width;
    /** Smoothed (anti-aliased) edges. */
    public final boolean smooth;
    private final float[] dash;
    /** Text size in pixels (text ops). */
    public final float textSize;
    /** Where a text op's x sits relative to the text. */
    public final Align align;

    private Pen(int argb, Style style, float width, boolean smooth, float[] dash,
            float textSize, Align align) {
        this.argb = argb;
        this.style = style;
        this.width = width;
        this.smooth = smooth;
        this.dash = dash;
        this.textSize = textSize;
        this.align = align;
    }

    /** A solid fill, unsmoothed. */
    public static Pen fill(int argb) {
        return new Pen(argb, Style.FILL, 0, false, null, 0, Align.LEFT);
    }

    /** An outline of the given width, unsmoothed. */
    public static Pen stroke(int argb, float width) {
        return new Pen(argb, Style.STROKE, width, false, null, 0, Align.LEFT);
    }

    public Pen smoothed() {
        return new Pen(argb, style, width, true, dash, textSize, align);
    }

    /** Dashed: {@code on} pixels drawn, {@code off} pixels skipped, from the start. */
    public Pen dashed(float on, float off) {
        return new Pen(argb, style, width, smooth, new float[] {
                on, off
        }, textSize, align);
    }

    public Pen text(float size, Align a) {
        return new Pen(argb, style, width, smooth, dash, size, a == null ? Align.LEFT : a);
    }

    public Pen color(int newArgb) {
        return new Pen(newArgb, style, width, smooth, dash, textSize, align);
    }

    public Pen aligned(Align a) {
        return new Pen(argb, style, width, smooth, dash, textSize, a == null ? Align.LEFT : a);
    }

    /** Dash lengths {on, off} in pixels, or null for a solid line. */
    public float[] dash() {
        return dash == null ? null : dash.clone();
    }
}
