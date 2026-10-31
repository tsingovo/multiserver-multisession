package com.wiyuka.multiserver.ui;

import com.wiyuka.multiserver.MultiServerClient;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.BooleanSupplier;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.Camera;
import org.joml.Matrix4f;

public final class SwitchAnimation {
    public enum Style { GLITCH, FADE }
    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("multiserver-animation.txt");

    private final FadeAnimation fade = new FadeAnimation();
    private final GlitchAnimation glitch = new GlitchAnimation();
    private Style style = loadStyle();
    private SwitchEffect active;
    private Runnable switchAction;
    private BooleanSupplier valid;

    public Style style() { return style; }
    public void setStyle(Style style) { this.style = style; }
    public boolean isRunning() { return active != null; }
    public boolean isGlitchActive() { return active == glitch; }
    public boolean incoming() { return active != null && active.incoming(); }
    public float seconds() { return active == null ? 0 : active.seconds(); }
    public boolean isSwitchPending() { return switchAction != null || isGlitchActive(); }

    public GlitchRenderer renderer() { return glitch.renderer(); }
    public float worldProgress() { return glitch.worldProgress(); }

    public void cycleStyle() {
        style = style == Style.GLITCH ? Style.FADE : Style.GLITCH;
        try {
            Files.createDirectories(CONFIG.getParent());
            Files.writeString(CONFIG, style.name() + "\n");
        } catch (IOException exception) {
            MultiServerClient.LOGGER.warn("Unable to save animation preference", exception);
        }
    }

    private static Style loadStyle() {
        try {
            return Files.exists(CONFIG) ? Style.valueOf(Files.readString(CONFIG).trim()) : Style.FADE;
        } catch (IOException | IllegalArgumentException exception) {
            return Style.FADE;
        }
    }

    public void start(String label, int direction, Runnable action, BooleanSupplier valid) {
        cancel();
        switchAction = action;
        this.valid = valid;
        active = switch (style) {
            case FADE -> fade;
            case GLITCH -> glitch;
        };
        active.start(label, direction);
    }

    public void cancel() {
        if (active != null) active.cancel();
        active = null;
        switchAction = null;
        valid = null;
    }

    public void tick() {
        if (active == null) return;
        if (!valid.getAsBoolean()) {
            cancel();
            return;
        }
        if (switchAction != null && active.elapsed() >= active.switchDelay()) {
            Runnable action = switchAction;
            switchAction = null;
            active.markSwitched();
            action.run();
        }
        // 切换回调可能取消动画，比如连接已断开
        if (active != null && active.tick()) cancel();
    }

    public void render(DrawContext draw) {
        if (active != null) active.render(draw);
    }

    public void renderWorld(Camera camera, Matrix4f view, Matrix4f projection) {
        if (isGlitchActive()) glitch.renderer().renderWorld(glitch, camera, view, projection);
    }

    public void renderHud() {
        if (isGlitchActive()) glitch.renderer().renderHud(glitch);
    }
}
