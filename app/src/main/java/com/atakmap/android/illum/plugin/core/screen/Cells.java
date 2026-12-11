package com.atakmap.android.illum.plugin.core.screen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One row of a table: cells side by side, each a label (small, dim) or a
 * value (normal). Rows that follow each other form one table whose columns
 * line up.
 */
public final class Cells extends Item {

    public static final class Cell {
        public final Styled text;
        public final boolean label;

        public Cell(Styled text, boolean label) {
            this.text = text == null ? new Styled() : text;
            this.label = label;
        }
    }

    public final List<Cell> cells;

    public Cells(Cell... cells) {
        super(null);
        List<Cell> l = new ArrayList<>();
        Collections.addAll(l, cells);
        this.cells = Collections.unmodifiableList(l);
    }

    /** label, value, label, value. */
    public static Cells pairs(String label1, Styled value1, String label2, Styled value2) {
        return new Cells(new Cell(Styled.of(label1), true), new Cell(value1, false),
                new Cell(Styled.of(label2), true), new Cell(value2, false));
    }
}
