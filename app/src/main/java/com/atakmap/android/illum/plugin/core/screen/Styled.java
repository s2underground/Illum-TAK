package com.atakmap.android.illum.plugin.core.screen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Text made of runs, each in its own relative size and colour, e.g. a time
 * with a smaller grey note under it. Built by appending; hosts map a run to
 * their own spans (Android: RelativeSizeSpan + ForegroundColorSpan).
 */
public final class Styled {

    /** The size and colour of a "small" run: the grey notes under values. */
    public static final float SMALL_SIZE = 0.8f;
    public static final Ink SMALL_INK = Ink.argb(0xFFAAAAAA);

    /** One run of text. */
    public static final class Run {
        public final String text;
        /** Size relative to the item's text size (1 = same). */
        public final float relSize;
        /** Colour, or null for the item's own colour. */
        public final Ink ink;

        Run(String text, float relSize, Ink ink) {
            this.text = text == null ? "" : text;
            this.relSize = relSize;
            this.ink = ink;
        }

        public boolean small() {
            return relSize == SMALL_SIZE && ink == SMALL_INK;
        }
    }

    private final List<Run> runs = new ArrayList<>();

    public static Styled of(String text) {
        return new Styled().plain(text);
    }

    public Styled plain(String text) {
        runs.add(new Run(text, 1f, null));
        return this;
    }

    public Styled small(String text) {
        runs.add(new Run(text, SMALL_SIZE, SMALL_INK));
        return this;
    }

    public List<Run> runs() {
        return Collections.unmodifiableList(runs);
    }

    public boolean isEmpty() {
        for (Run r : runs)
            if (!r.text.isEmpty())
                return false;
        return true;
    }

    /** The words without styling. */
    public String plainText() {
        StringBuilder sb = new StringBuilder();
        for (Run r : runs)
            sb.append(r.text);
        return sb.toString();
    }
}
