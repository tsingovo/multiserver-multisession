package com.wiyuka.multiserver.ui;

import net.minecraft.client.gui.DrawContext;

final class FadeAnimation extends SwitchEffect {
    @Override
    double switchDelay() { return AnimationMath.FADE_SWITCH_MS; }

    @Override
    boolean tick() { return elapsed() >= AnimationMath.FADE_DURATION_MS; }

    @Override
    void render(DrawContext draw) {
        double time = elapsed();
        double shade = AnimationMath.fadeShade(time);
        if (shade > 0) {
            draw.fill(0, 0, draw.getScaledWindowWidth(), draw.getScaledWindowHeight(), AnimationMath.argb(0, shade, 255));
        }
        renderBanner(draw, AnimationMath.FADE_DURATION_MS - time, 0, 0);
    }
}
