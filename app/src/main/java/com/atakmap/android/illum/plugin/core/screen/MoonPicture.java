package com.atakmap.android.illum.plugin.core.screen;

import com.atakmap.android.illum.plugin.core.draw.Drawing;
import com.atakmap.android.illum.plugin.core.draw.Pen;
import com.atakmap.android.illum.plugin.core.draw.Picture;
import com.atakmap.android.illum.plugin.core.draw.Shape;

import java.util.Locale;

/**
 * The moon's phase as seen from the observer: a dark disk with the lit part
 * drawn from the illuminated fraction. The terminator is an ellipse whose
 * half-width is r x |2k - 1|. Waxing is lit on the right as seen from the
 * northern hemisphere; the image is mirrored for waning and for the southern
 * hemisphere (where the moon appears upside down). Moved from 1.1.1's
 * Android MoonPhaseView (refactor step 4).
 */
public final class MoonPicture implements Picture {

    public static final int LIT = 0xFFF2EEDB;
    public static final int DARK = 0xFF262B33;
    public static final int RIM = 0xFF6B7380;

    /** Illuminated fraction, 0..1. */
    public final double fraction;
    public final boolean waxing;
    /** Observer south of the equator. */
    public final boolean southern;

    public MoonPicture(double illumFraction, boolean waxing, boolean southernHemisphere) {
        this.fraction = Math.max(0, Math.min(1, illumFraction));
        this.waxing = waxing;
        this.southern = southernHemisphere;
    }

    @Override
    public String description() {
        return String.format(Locale.US, "Moon %.0f%% illuminated, %s", fraction * 100,
                waxing ? "waxing" : "waning");
    }

    @Override
    public Drawing draw(int width, int height, float density, float scaledDensity) {
        Drawing d = new Drawing(width, height, description());
        float w = width, h = height;
        float rimW = Math.max(1f, density);
        float r = Math.min(w, h) / 2f - rimW;
        if (r <= 1)
            return d;
        float cx = w / 2f, cy = h / 2f;
        float l = cx - r, t = cy - r, rt = cx + r, b = cy + r;
        d.oval("disk", Pen.fill(DARK).smoothed(), l, t, rt, b);

        if (fraction > 0.005) {
            // Base drawing: lit limb on the right (waxing, northern hemisphere).
            float mirror = waxing == southern ? cx : Float.NaN;
            Pen lit = Pen.fill(LIT).smoothed();
            if (fraction >= 0.995) {
                d.oval("lit", lit, mirror, l, t, rt, b);
            } else {
                float e = (float) (r * Math.abs(2 * fraction - 1));
                // right half of the disk, top to bottom, then the terminator
                // back from bottom to top: bulging left (gibbous) or right
                // (crescent)
                Shape s = new Shape(mirror)
                        .arcTo(l, t, rt, b, -90f, 180f, true)
                        .arcTo(cx - e, cy - r, cx + e, cy + r, 90f,
                                fraction > 0.5 ? 180f : -180f, false)
                        .close();
                d.shape("lit", lit, s);
            }
        }
        d.oval("rim", Pen.stroke(RIM, rimW).smoothed(), l, t, rt, b);
        return d;
    }
}
