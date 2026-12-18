/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.renderer;

/**
 * Central quality preset for Bailey's rendering backbone (Config -> Rendering).
 * Off restores stock Meteor behaviour; higher presets enable the smoother
 * outline glow, gradient fills and near/far distance opacity, with the
 * outline search radius capped on lower presets as a performance safeguard
 * (the outline shader loops over a (2*width+1)^2 neighbourhood per pixel).
 */
public enum RenderQuality {
    Off(0),
    Low(2),
    Medium(4),
    High(10);

    /** Maximum outline width (in pixels) the post-process shader may use. */
    public final int outlineWidthCap;

    RenderQuality(int outlineWidthCap) {
        this.outlineWidthCap = outlineWidthCap;
    }

    public boolean enabled() {
        return this != Off;
    }
}
