package com.wiyuka.multiserver.ui;

final class AnimationMath {
    static final double FADE_SWITCH_MS = 100;
    static final double FADE_DURATION_MS = 1000;
    static final double GLITCH_DISSOLVE_MS = 2200;
    static final double GLITCH_REVEAL_MS = 1900;
    static final double GLITCH_REVEAL_WAIT_MS = 300;

    private static final double GLITCH_BREAK_MS = 0.36 * GLITCH_DISSOLVE_MS;
    private static final double GLITCH_LAND_MS = 0.6 * GLITCH_REVEAL_MS;
    private static final double GLITCH_FREEZE_MS = 110;

    private AnimationMath() {}

    static double elapsedMillis(long startNanos, long nowNanos) {
        return (nowNanos - startNanos) / 1_000_000.0;
    }

    static float seconds(double millis) { return (float) (millis / 1000); }

    private static float clampUnit(double value) {
        return (float) Math.max(0, Math.min(1, value));
    }

    static double fadeShade(double elapsed) {
        return elapsed < FADE_SWITCH_MS ? elapsed / FADE_SWITCH_MS
                : Math.max(0, 1 - (elapsed - FADE_SWITCH_MS) / 160);
    }

    static double bannerOpacity(double elapsed, double remaining) {
        return Math.min(1, elapsed / 100) * Math.max(0, Math.min(1, remaining / 300));
    }

    static int bannerSlide(double elapsed, int direction) {
        return (int) (direction * 36 * Math.pow(Math.max(0, 1 - elapsed / 300), 3));
    }

    static int bannerJitter(double random, float shake) {
        return (int) Math.round((random - 0.5) * 10 * shake);
    }

    static int argb(int rgb, double opacity, int maxAlpha) {
        return ((int) (opacity * maxAlpha) << 24) | rgb;
    }

    static float glitchProgress(double time, boolean incoming) {
        return clampUnit(time / (incoming ? GLITCH_REVEAL_MS : GLITCH_DISSOLVE_MS));
    }

    static float glitchHudStrength(double time, boolean incoming) {
        return incoming ? 1 : clampUnit((time - GLITCH_BREAK_MS) / 200);
    }

    static float glitchHudSettle(double time) {
        return clampUnit((time - GLITCH_LAND_MS + 60) / 700);
    }

    static float glitchCharge(double time, boolean incoming) {
        double impact = time - glitchImpactTime(incoming);
        if (impact >= 0) return (float) Math.exp(-impact / 160);
        double build = glitchBuildUp(time, incoming);
        return (float) (incoming ? 0.55 + 0.45 * build * build : build * build);
    }

    static float glitchFlash(double time, boolean incoming) {
        double impact = time - glitchImpactTime(incoming);
        return impact < 0 ? 0 : (float) Math.exp(-impact / 120);
    }

    static float glitchShake(double time, boolean incoming) {
        double impact = time - glitchImpactTime(incoming);
        if (impact >= 0) return (float) (Math.exp(-impact / 260) + (incoming ? 0 : 0.06));
        if (!incoming && time > GLITCH_BREAK_MS - GLITCH_FREEZE_MS) return 0;
        double build = glitchBuildUp(time, incoming);
        return (float) (incoming ? 0.05 + 0.3 * build * build * build : 0.3 * build * build);
    }

    static float glitchWave(double time, boolean incoming) {
        double impact = time - glitchImpactTime(incoming);
        return impact < 0 ? -1 : seconds(impact);
    }

    private static double glitchImpactTime(boolean incoming) {
        return incoming ? GLITCH_LAND_MS : GLITCH_BREAK_MS;
    }

    private static double glitchBuildUp(double time, boolean incoming) {
        return clampUnit(time / glitchImpactTime(incoming));
    }

    static int shardTileSize(int width, int height) {
        return Math.max(2, (int) Math.ceil(Math.sqrt((double) width * height / 120_000)));
    }

    static int shardVertexCount(int width, int height, int tile) {
        int columns = (width + tile - 1) / tile;
        int rows = (height + tile - 1) / tile;
        return columns * rows * 6;
    }

    static float wrappedCameraCoordinate(double coordinate) {
        return (float) (coordinate % 4096);
    }
}
