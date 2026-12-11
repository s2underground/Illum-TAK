package com.atakmap.android.illum.plugin.core.screen;

/**
 * One line of Illum's planning grid: date, light-level chip, moon
 * illumination, moonrise/set, HLL share and a small moon. The first row of
 * the grid is the column header ({@link #header}).
 */
public final class PlanRow extends Item {

    public final boolean header;
    public final String date, chip, illum, moon, hll;
    public final Ink chipBackground, chipText;
    /** The small moon, or null (header). */
    public final MoonPicture miniMoon;
    /** Row background (the selected night), or null. */
    public final Ink background;
    /** The night this row shows (not for the header). */
    public final long epochDay;
    /** This row is tonight. */
    public final boolean tonight;

    public PlanRow(boolean header, String date, String chip, Ink chipBackground, Ink chipText,
            String illum, String moon, String hll, MoonPicture miniMoon, Ink background,
            long epochDay, boolean tonight) {
        super(null);
        this.header = header;
        this.date = date;
        this.chip = chip;
        this.chipBackground = chipBackground;
        this.chipText = chipText;
        this.illum = illum;
        this.moon = moon;
        this.hll = hll;
        this.miniMoon = miniMoon;
        this.background = background;
        this.epochDay = epochDay;
        this.tonight = tonight;
    }
}
