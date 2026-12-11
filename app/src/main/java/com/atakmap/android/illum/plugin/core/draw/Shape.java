package com.atakmap.android.illum.plugin.core.draw;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * An outline made of elliptical arcs and straight lines, filled or stroked by
 * a {@link Drawing#shape} op. Arcs follow the Android Canvas convention:
 * angles in degrees, 0 = 3 o'clock, positive sweep clockwise (y down).
 */
public final class Shape {

    /** One piece of the outline. */
    public static final class Segment {
        public enum Kind {
            MOVE, LINE, ARC, CLOSE
        }

        public final Kind kind;
        /** MOVE/LINE: the point. ARC: unused. */
        public final float x, y;
        /** ARC: the ellipse's box, start angle and sweep. */
        public final float left, top, right, bottom, startDeg, sweepDeg;
        /** ARC: start a new contour at the arc's start instead of joining it. */
        public final boolean moveTo;

        Segment(Kind kind, float x, float y, float l, float t, float r, float b, float start,
                float sweep, boolean moveTo) {
            this.kind = kind;
            this.x = x;
            this.y = y;
            left = l;
            top = t;
            right = r;
            bottom = b;
            startDeg = start;
            sweepDeg = sweep;
            this.moveTo = moveTo;
        }
    }

    private final List<Segment> segments = new ArrayList<>();
    /** Mirror left to right about this x (NaN: not mirrored). */
    public final float mirrorX;

    public Shape() {
        this(Float.NaN);
    }

    public Shape(float mirrorX) {
        this.mirrorX = mirrorX;
    }

    public Shape moveTo(float x, float y) {
        segments.add(new Segment(Segment.Kind.MOVE, x, y, 0, 0, 0, 0, 0, 0, true));
        return this;
    }

    public Shape lineTo(float x, float y) {
        segments.add(new Segment(Segment.Kind.LINE, x, y, 0, 0, 0, 0, 0, 0, false));
        return this;
    }

    public Shape arcTo(float l, float t, float r, float b, float startDeg, float sweepDeg,
            boolean moveTo) {
        segments.add(new Segment(Segment.Kind.ARC, 0, 0, l, t, r, b, startDeg, sweepDeg,
                moveTo));
        return this;
    }

    public Shape close() {
        segments.add(new Segment(Segment.Kind.CLOSE, 0, 0, 0, 0, 0, 0, 0, 0, false));
        return this;
    }

    public List<Segment> segments() {
        return Collections.unmodifiableList(segments);
    }
}
