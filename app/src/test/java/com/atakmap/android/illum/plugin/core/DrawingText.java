package com.atakmap.android.illum.plugin.core;

import com.atakmap.android.illum.plugin.core.draw.Drawing;
import com.atakmap.android.illum.plugin.core.draw.Shape;
import com.atakmap.android.illum.plugin.core.screen.MoonPicture;
import com.atakmap.android.illum.plugin.core.screen.TimelinePicture;

import java.util.Locale;

/**
 * Writes the core's timeline and moon drawings as text for the golden
 * snapshot, in the format of step 1's TimelineSpec (a transcription of the
 * 1.1.1 Android views): same lines, same rounding, same-colour neighbouring
 * strip rectangles merged into runs. Since step 4 the text is made from the
 * drawing ops the hosts replay, so timeline.txt staying the same shows the
 * pictures did not change.
 */
final class DrawingText {

    private DrawingText() {
    }

    static String timeline(TimelinePicture p, int w, int h, float dp) {
        Drawing d = p.draw(w, h, dp, dp);
        StringBuilder sb = new StringBuilder();
        sb.append("view ").append(w).append('x').append(h).append(" px, density ")
                .append(Golden.num(dp, 2)).append('\n');
        for (Drawing.Op op : d.ops())
            if (op instanceof Drawing.Clear)
                sb.append("  clear ").append(argb(op.pen.argb)).append('\n');
        TimelinePicture.Layout lay = p.layout(w, h, dp);
        if (lay == null)
            return sb.toString();
        sb.append("  range ").append(Dump.iso(lay.t0)).append(" .. ").append(Dump.iso(lay.t1))
                .append('\n');
        if (!lay.fits)
            return sb.append("  (too short to draw)\n").toString();
        sb.append("  bands: label 0..").append(f(lay.labelH)).append(" moon ")
                .append(f(lay.labelH)).append("..").append(f(lay.labelH + lay.moonH))
                .append(" chart ").append(f(lay.chartTop)).append("..").append(f(lay.chartBot))
                .append(" stoplight ").append(f(lay.chartBot)).append("..")
                .append(f(lay.chartBot + lay.hllH)).append('\n');

        Runs sky = new Runs("sky", lay.labelH, lay.chartBot);
        Runs moon = new Runs("moon", lay.labelH, lay.labelH + lay.moonH);
        Runs light = new Runs("stoplight", lay.chartBot, lay.chartBot + lay.hllH);
        StringBuilder rest = new StringBuilder(), ticks = new StringBuilder(),
                labels = new StringBuilder();
        boolean moonSeen = false, eventOpen = false;
        for (Drawing.Op op : d.ops()) {
            if (eventOpen && !op.tag.startsWith("event:")) {
                rest.append('\n');
                eventOpen = false;
            }
            if (op.tag.equals("sky")) {
                Drawing.Rect r = (Drawing.Rect) op;
                sky.add(r.left, r.right, op.pen.argb);
                moonSeen = false;
            } else if (op.tag.equals("moon")) {
                Drawing.Rect r = (Drawing.Rect) op;
                moon.add(r.left, r.right, op.pen.argb);
                moonSeen = true;
            } else if (op.tag.equals("stoplight")) {
                Drawing.Rect r = (Drawing.Rect) op;
                if (!moonSeen)
                    moon.gap();
                light.add(r.left, r.right, op.pen.argb);
            } else if (op.tag.equals("lux")) {
                Drawing.Polyline l = (Drawing.Polyline) op;
                StringBuilder pts = new StringBuilder();
                float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
                for (int i = 0; i < l.points(); i++) {
                    pts.append(f(l.x(i))).append(',').append(f(l.y(i))).append(' ');
                    minY = Math.min(minY, l.y(i));
                    maxY = Math.max(maxY, l.y(i));
                }
                rest.append("  lux path ").append(argb(op.pen.argb)).append(" width ")
                        .append(f(op.pen.width)).append(": ").append(l.points())
                        .append(" points");
                if (l.points() > 0) {
                    int n = l.points() - 1;
                    rest.append(" from ").append(f(l.x(0))).append(',').append(f(l.y(0)))
                            .append(" to ").append(f(l.x(n))).append(',').append(f(l.y(n)))
                            .append(" y ").append(f(minY)).append("..").append(f(maxY))
                            .append(" crc ").append(Dump.crc(pts.toString()));
                }
                rest.append('\n');
            } else if (op.tag.equals("threshold") && op instanceof Drawing.Line) {
                rest.append("  threshold dashed ").append(argb(op.pen.argb)).append(" y=")
                        .append(f(((Drawing.Line) op).y0));
            } else if (op.tag.equals("threshold") && op instanceof Drawing.Text) {
                Drawing.Text t = (Drawing.Text) op;
                rest.append(" label \"").append(t.text).append("\" ")
                        .append(op.pen.align.name().toLowerCase(Locale.ROOT)).append(" at ")
                        .append(f(t.x)).append(',').append(f(t.y)).append('\n');
            } else if (op.tag.equals("dim")) {
                Drawing.Rect r = (Drawing.Rect) op;
                rest.append("  dim ").append(argb(op.pen.argb)).append(' ').append(f(r.left))
                        .append("..").append(f(r.right)).append('\n');
            } else if (op.tag.equals("bracket")) {
                rest.append("  bracket ").append(argb(op.pen.argb)).append(" x=")
                        .append(f(((Drawing.Line) op).x0)).append('\n');
            } else if (op.tag.startsWith("event:") && op instanceof Drawing.Line) {
                if (eventOpen)
                    rest.append('\n');
                rest.append("  event ").append(op.tag.substring(6)).append(" tick x=")
                        .append(f(((Drawing.Line) op).x0));
                eventOpen = true;
            } else if (op.tag.startsWith("event:") && op instanceof Drawing.Text) {
                rest.append(" label at ").append(f(((Drawing.Text) op).x));
            } else if (op.tag.equals("hour") && op instanceof Drawing.Line) {
                ticks.append(f(((Drawing.Line) op).x0)).append(' ');
            } else if (op.tag.equals("hour") && op instanceof Drawing.Text) {
                Drawing.Text t = (Drawing.Text) op;
                labels.append(t.text).append('@').append(f(t.x)).append(' ');
            }
        }
        if (eventOpen)
            rest.append('\n');
        sb.append(sky.text()).append(moon.text()).append(light.text()).append(rest);
        sb.append("  hour ticks: ").append(ticks.toString().trim()).append('\n');
        sb.append("  hour labels (every ").append(lay.every).append(" h): ")
                .append(labels.toString().trim()).append('\n');
        return sb.toString();
    }

    static String moon(MoonPicture p, int w, int h, float density) {
        Drawing d = p.draw(w, h, density, density);
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US, "moon %sx%s px f=%s %s%s: ", f(w), f(h),
                Golden.num(p.fraction, 4), p.waxing ? "waxing" : "waning",
                p.southern ? " south" : ""));
        if (d.ops().isEmpty())
            return sb.append("nothing drawn\n").toString();
        boolean lit = false;
        for (Drawing.Op op : d.ops()) {
            if (op.tag.equals("disk")) {
                Drawing.Oval o = (Drawing.Oval) op;
                sb.append("disk c=").append(f((o.left + o.right) / 2f)).append(',')
                        .append(f((o.top + o.bottom) / 2f)).append(" r=")
                        .append(f((o.right - o.left) / 2f)).append(' ')
                        .append(argb(op.pen.argb));
            } else if (op.tag.equals("lit")) {
                lit = true;
                sb.append(op.mirrored() ? ", mirrored" : "");
                if (op instanceof Drawing.Oval) {
                    sb.append(", lit full disk");
                } else {
                    Shape.Segment term = ((Drawing.ShapeOp) op).shape.segments().get(1);
                    sb.append(", lit right half + terminator half-width ")
                            .append(f((term.right - term.left) / 2f))
                            .append(term.sweepDeg > 0 ? " bulging out (gibbous)"
                                    : " bulging in (crescent)");
                }
                sb.append(' ').append(argb(op.pen.argb));
            } else if (op.tag.equals("rim")) {
                if (!lit)
                    sb.append(", unlit");
                sb.append(", rim ").append(argb(op.pen.argb)).append(" width ")
                        .append(f(op.pen.width)).append('\n');
            }
        }
        return sb.toString();
    }

    /** Merges same-colour neighbouring rectangles of one strip. */
    static final class Runs {
        final String name;
        final float top, bottom;
        final StringBuilder sb = new StringBuilder();
        boolean open;
        float start, end;
        int color;

        Runs(String name, float top, float bottom) {
            this.name = name;
            this.top = top;
            this.bottom = bottom;
        }

        void add(float xa, float xb, int c) {
            if (open && c == color) {
                end = xb;
                return;
            }
            gap();
            open = true;
            start = xa;
            end = xb;
            color = c;
        }

        void gap() {
            if (!open)
                return;
            sb.append("    ").append(argb(color)).append(' ').append(f(start)).append("..")
                    .append(f(end)).append('\n');
            open = false;
        }

        String text() {
            gap();
            return "  " + name + " " + f(top) + ".." + f(bottom) + ":\n" + sb;
        }
    }

    static String f(float v) {
        return Golden.num(v, 2);
    }

    static String argb(int c) {
        return String.format(Locale.US, "#%08X", c);
    }
}
