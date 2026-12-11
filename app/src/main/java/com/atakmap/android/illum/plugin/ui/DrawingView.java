package com.atakmap.android.illum.plugin.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

import com.atakmap.android.illum.plugin.core.draw.Drawing;
import com.atakmap.android.illum.plugin.core.draw.Pen;
import com.atakmap.android.illum.plugin.core.draw.Picture;
import com.atakmap.android.illum.plugin.core.draw.Shape;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Shows a core {@link Picture}: asks the core for a {@link Drawing} at the
 * view's size and replays its ops on the Canvas. Knows nothing about what
 * is drawn. The drawing is kept until the picture or the size changes, so
 * onDraw allocates nothing in between.
 */
public class DrawingView extends View {

    private Picture picture;
    private Drawing drawing;
    private final Map<Pen, Paint> paints = new IdentityHashMap<>();
    private final Path path = new Path();
    private final RectF box = new RectF();

    public DrawingView(Context context) {
        super(context);
    }

    public void setPicture(Picture p) {
        picture = p;
        drawing = null;
        setContentDescription(p == null ? null : p.description());
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (picture == null)
            return;
        int w = getWidth(), h = getHeight();
        if (drawing == null || drawing.width != w || drawing.height != h) {
            float density = getResources().getDisplayMetrics().density;
            float scaled = getResources().getDisplayMetrics().scaledDensity;
            drawing = picture.draw(w, h, density, scaled);
            paints.clear();
        }
        for (Drawing.Op op : drawing.ops()) {
            if (op.mirrored()) {
                c.save();
                c.scale(-1f, 1f, op.mirrorX, 0f);
                draw(c, op);
                c.restore();
            } else {
                draw(c, op);
            }
        }
    }

    private void draw(Canvas c, Drawing.Op op) {
        Paint p = paint(op.pen);
        if (op instanceof Drawing.Clear) {
            c.drawColor(op.pen.argb);
        } else if (op instanceof Drawing.Rect) {
            Drawing.Rect r = (Drawing.Rect) op;
            c.drawRect(r.left, r.top, r.right, r.bottom, p);
        } else if (op instanceof Drawing.Oval) {
            Drawing.Oval o = (Drawing.Oval) op;
            box.set(o.left, o.top, o.right, o.bottom);
            c.drawOval(box, p);
        } else if (op instanceof Drawing.Line) {
            Drawing.Line l = (Drawing.Line) op;
            c.drawLine(l.x0, l.y0, l.x1, l.y1, p);
        } else if (op instanceof Drawing.Polyline) {
            Drawing.Polyline l = (Drawing.Polyline) op;
            path.reset();
            for (int i = 0; i < l.points(); i++) {
                if (i == 0)
                    path.moveTo(l.x(i), l.y(i));
                else
                    path.lineTo(l.x(i), l.y(i));
            }
            c.drawPath(path, p);
        } else if (op instanceof Drawing.Text) {
            Drawing.Text t = (Drawing.Text) op;
            c.drawText(t.text, t.x, t.y, p);
        } else if (op instanceof Drawing.ShapeOp) {
            path.reset();
            for (Shape.Segment s : ((Drawing.ShapeOp) op).shape.segments()) {
                switch (s.kind) {
                    case MOVE:
                        path.moveTo(s.x, s.y);
                        break;
                    case LINE:
                        path.lineTo(s.x, s.y);
                        break;
                    case ARC:
                        box.set(s.left, s.top, s.right, s.bottom);
                        path.arcTo(box, s.startDeg, s.sweepDeg, s.moveTo);
                        break;
                    default:
                        path.close();
                        break;
                }
            }
            c.drawPath(path, p);
        }
    }

    private Paint paint(Pen pen) {
        Paint p = paints.get(pen);
        if (p != null)
            return p;
        p = new Paint(pen.smooth ? Paint.ANTI_ALIAS_FLAG : 0);
        p.setColor(pen.argb);
        p.setStyle(pen.style == Pen.Style.STROKE ? Paint.Style.STROKE : Paint.Style.FILL);
        p.setStrokeWidth(pen.width);
        float[] dash = pen.dash();
        if (dash != null)
            p.setPathEffect(new DashPathEffect(dash, 0));
        if (pen.textSize > 0)
            p.setTextSize(pen.textSize);
        p.setTextAlign(pen.align == Pen.Align.RIGHT ? Paint.Align.RIGHT
                : pen.align == Pen.Align.CENTER ? Paint.Align.CENTER : Paint.Align.LEFT);
        paints.put(pen, p);
        return p;
    }
}
