package com.atakmap.android.illum.plugin.core.screen;

import com.atakmap.android.illum.plugin.core.draw.Picture;

/** A picture the host sizes and the core draws (see {@link Picture}). */
public final class PictureItem extends Item {

    public final Picture picture;

    public PictureItem(String slot, Picture picture) {
        super(slot);
        this.picture = picture;
    }
}
