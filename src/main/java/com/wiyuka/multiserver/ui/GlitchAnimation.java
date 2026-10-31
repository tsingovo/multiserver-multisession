package com.wiyuka.multiserver.ui;

import com.wiyuka.multiserver.MultiServerClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.world.LevelLoadingScreen;
import net.minecraft.client.input.KeyboardInput;

final class GlitchAnimation extends SwitchEffect {
    private static final double BANNER_HOLD_MS = 1000;

    private final GlitchRenderer renderer = new GlitchRenderer();
    private long revealStarted;
    private int targetFrames;

    GlitchRenderer renderer() { return renderer; }

    @Override
    double switchDelay() { return AnimationMath.GLITCH_DISSOLVE_MS; }

    @Override
    boolean tick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.currentScreen != null && !(client.currentScreen instanceof LevelLoadingScreen)) return true;
        if (revealStarted == 0 && canReveal(client)) revealStarted = System.nanoTime();
        return revealStarted != 0 && since(revealStarted) >= AnimationMath.GLITCH_REVEAL_MS;
    }

    private boolean canReveal(MinecraftClient client) {
        return incoming() && since(switched) >= AnimationMath.GLITCH_REVEAL_WAIT_MS && targetFrames >= 3
                && client.getOverlay() == null && !MultiServerClient.manager().resourcePacks().cache().isPreparing();
    }

    @Override
    void cancel() {
        super.cancel();
        revealStarted = 0;
        targetFrames = 0;
        renderer.close();
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) client.player.input = new KeyboardInput(client.options);
    }

    void worldFrameRendered() {
        if (incoming()) targetFrames++;
    }

    float worldProgress()   { return AnimationMath.glitchProgress               (phaseTime(), incoming()); }
    float hudStrength()     { return AnimationMath.glitchHudStrength            (phaseTime(), incoming()); }
    float charge()          { return AnimationMath.glitchCharge                 (phaseTime(), incoming()); }
    float flash()           { return AnimationMath.glitchFlash                  (phaseTime(), incoming()); }
    float shake()           { return AnimationMath.glitchShake                  (phaseTime(), incoming()); }
    float wave()            { return AnimationMath.glitchWave                   (phaseTime(), incoming()); }
    float hudSettle()       { return incoming() ? AnimationMath.glitchHudSettle (phaseTime()) : 0; }

    private double phaseTime() {
        if (!incoming()) return elapsed();
        return revealStarted == 0 ? 0 : since(revealStarted);
    }

    @Override
    void render(DrawContext draw) {
        double remaining = revealStarted == 0 ? BANNER_HOLD_MS : AnimationMath.GLITCH_REVEAL_MS - since(revealStarted);
        int jitter = AnimationMath.bannerJitter(Math.random(), shake());
        renderBanner(draw, remaining, jitter, flash());
    }
}
