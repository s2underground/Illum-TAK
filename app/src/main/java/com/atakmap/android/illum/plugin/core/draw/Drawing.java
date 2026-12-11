package com.atakmap.android.illum.plugin.core.draw;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A picture described as data: an ordered list of drawing ops in pixel
 * coordinates (origin top left, y down). The core builds it for a given
 * size; a host replays the ops in order on its own canvas (Android Canvas,
 * Java2D). Each op carries a tag naming what it is ("sky", "lux", ...), for
 * tests and accessibility; hosts can ignore it.
 */
public final class Drawing {

    public final int width, height;
    /** What the picture shows, for screen readers. */
    public final String description;
    private final List<Op> ops = new ArrayList<>();

    public Drawing(int width, int height, String description) {
        this.width = width;
        this.height = height;
        this.description = description == null ? "" : description;
    }

    public List<Op> ops() {
        return Collections.unmodifiableList(ops);
    }

    Drawing add(Op op) {
        ops.add(op);
        return this;
    }

    // ------------------------------------------------------------------
    // Building

    /** Fill the whole picture with one colour. */
    public Drawing clear(String tag, int argb) {
        return add(new Clear(tag, Pen.fill(argb)));
    }

    public Drawing rect(String tag, Pen pen, float l, float t, float r, float b) {
        return add(new Rect(tag, pen, Float.NaN, l, t, r, b));
    }

    public Drawing line(String tag, Pen pen, float x0, float y0, float x1, float y1) {
        return add(new Line(tag, pen, x0, y0, x1, y1));
    }

    /** Connected line segments through {x0, y0, x1, y1, ...}. */
    public Drawing polyline(String tag, Pen pen, float[] xy) {
        return add(new Polyline(tag, pen, xy));
    }

    /** An ellipse inside the box. */
    public Drawing oval(String tag, Pen pen, float l, float t, float r, float b) {
        return add(new Oval(tag, pen, Float.NaN, l, t, r, b));
    }

    /** An ellipse, mirrored left to right about x = mirrorX (NaN: not mirrored). */
    public Drawing oval(String tag, Pen pen, float mirrorX, float l, float t, float r,
            float b) {
        return add(new Oval(tag, pen, mirrorX, l, t, r, b));
    }

    /** Text with its baseline at y; x is placed by the pen's alignment. */
    public Drawing text(String tag, Pen pen, String text, float x, float y) {
        return add(new Text(tag, pen, text, x, y));
    }

    public Drawing shape(String tag, Pen pen, Shape shape) {
        return add(new ShapeOp(tag, pen, shape));
    }

    // ------------------------------------------------------------------
    // Ops

    /** One drawing step. */
    public abstract static class Op {
        public final String tag;
        public final Pen pen;
        /**
         * Mirror the op left to right about this x before drawing it; NaN
         * (the usual case) for no mirroring.
         */
        public final float mirrorX;

        Op(String tag, Pen pen, float mirrorX) {
            this.tag = tag == null ? "" : tag;
            this.pen = pen;
            this.mirrorX = mirrorX;
        }

        public boolean mirrored() {
            return !Float.isNaN(mirrorX);
        }
    }

    public static final class Clear extends Op {
        Clear(String tag, Pen pen) {
            super(tag, pen, Float.NaN);
        }
    }

    public static final class Rect extends Op {
        public final float left, top, right, bottom;

        Rect(String tag, Pen pen, float mirrorX, float l, float t, float r, float b) {
            super(tag, pen, mirrorX);
            left = l;
            top = t;
            right = r;
            bottom = b;
        }
    }

    public static final class Oval extends Op {
        public final float left, top, right, bottom;

        Oval(String tag, Pen pen, float mirrorX, float l, float t, float r, float b) {
            super(tag, pen, mirrorX);
            left = l;
            top = t;
            right = r;
            bottom = b;
        }
    }

    public static final class Line extends Op {
        public final float x0, y0, x1, y1;

        Line(String tag, Pen pen, float x0, float y0, float x1, float y1) {
            super(tag, pen, Float.NaN);
            this.x0 = x0;
            this.y0 = y0;
            this.x1 = x1;
            this.y1 = y1;
        }
    }

    public static final class Polyline extends Op {
        private final float[] xy;

        Polyline(String tag, Pen pen, float[] xy) {
            super(tag, pen, Float.NaN);
            this.xy = xy.clone();
        }

        public int points() {
            return xy.length / 2;
        }

        public float x(int i) {
            return xy[2 * i];
        }

        public float y(int i) {
            return xy[2 * i + 1];
        }
    }

    public static final class Text extends Op {
        public final String text;
        public final float x, y;

        Text(String tag, Pen pen, String text, float x, float y) {
            super(tag, pen, Float.NaN);
            this.text = text == null ? "" : text;
            this.x = x;
            this.y = y;
        }
    }

    public static final class ShapeOp extends Op {
        public final Shape shape;

        ShapeOp(String tag, Pen pen, Shape shape) {
            super(tag, pen, shape.mirrorX);
            this.shape = shape;
        }
    }
}
