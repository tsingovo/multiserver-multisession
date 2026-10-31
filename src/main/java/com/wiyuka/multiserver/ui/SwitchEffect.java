package com.wiyuka.multiserver.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

abstract class SwitchEffect {
    private static final int BANNER_Y = 16;
    private static final int BANNER_HEIGHT = 26;
    private static final int COLOR_RGB_CARD_BG = 0x101B29;
    private static final int COLOR_RGB_ACCENT = 0x65D6C5;
    private static final int COLOR_RGB_FLASH = 0xE6FAFF;
    private static final int COLOR_RGB_TEXT = 0xFFFFFF;

    private long started;
    protected long switched;
    private String label = "";
    private int direction;

    final void start(String label, int direction) {
        this.label = label;
        this.direction = direction;
        started = System.nanoTime();
    }

    void cancel() { started = switched = 0; }
    final void markSwitched() { switched = System.nanoTime(); }
    final boolean incoming() { return switched != 0; }
    final int direction() { return direction; }
    final float seconds() { return AnimationMath.seconds(elapsed()); }
    protected final double elapsed() { return started == 0 ? 0 : since(started); }
    protected static double since(long time) { return AnimationMath.elapsedMillis(time, System.nanoTime()); }

    abstract double switchDelay();
    // 返回 true 表示效果已结束或需要取消
    abstract boolean tick();
    abstract void render(DrawContext draw);

    protected final void renderBanner(DrawContext draw, double remaining, int extraOffset, float flash) {
        double time = elapsed();
        double fade = AnimationMath.bannerOpacity(time, remaining);
        int offset = AnimationMath.bannerSlide(time, direction) + extraOffset;
        int screenWidth = draw.getScaledWindowWidth();
        MinecraftClient client = MinecraftClient.getInstance();
        Text text = Text.literal(label);
        int boxWidth = Math.min(screenWidth - 24, client.textRenderer.getWidth(text) + 36);
        int x = (screenWidth - boxWidth) / 2 + offset;
        int y = BANNER_Y;

        draw.fill(x, y, x + boxWidth, y + BANNER_HEIGHT, AnimationMath.argb(COLOR_RGB_CARD_BG, fade, 220));
        draw.fill(x, y, x + 3, y + BANNER_HEIGHT, AnimationMath.argb(COLOR_RGB_ACCENT, fade, 255));
        if (flash > 0.01) {
            draw.fill(x, y, x + boxWidth, y + BANNER_HEIGHT, AnimationMath.argb(COLOR_RGB_FLASH, fade * flash, 200));
        }
        String trimmedLabel = client.textRenderer.trimToWidth(label, boxWidth - 16);
        draw.drawCenteredTextWithShadow(client.textRenderer, trimmedLabel,
                screenWidth / 2 + offset, y + 9, AnimationMath.argb(COLOR_RGB_TEXT, fade, 255));
    }
}
