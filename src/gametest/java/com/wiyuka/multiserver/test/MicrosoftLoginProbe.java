package com.wiyuka.multiserver.test;

import com.wiyuka.multiserver.MultiServerClient;
import com.wiyuka.multiserver.compat.OptionalMixinPlugin;
import java.io.IOException;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.session.Session;
import net.minecraft.text.Text;

public final class MicrosoftLoginProbe {
    public static volatile CompletableFuture<Session> result;
    public static volatile Thread appliedOn;

    static void run(ClientGameTestContext ctx) {
        Screen parent = ctx.computeOnClient(client -> client.currentScreen);
        Screen success = ctx.computeOnClient(client -> new Screen(Text.literal("Success")) {});
        // A fresh glyph makes the real welcome toast exercise the font atlas upload.
        Session sample = new Session("TestPlayer鹊", UUID.randomUUID(), "", Optional.empty(), Optional.empty());

        open(ctx, parent, success);
        CompletableFuture.runAsync(() -> result.complete(sample)).join();
        ctx.waitTicks(2);
        ctx.runOnClient(client -> check(appliedOn == Thread.currentThread(), "Auth Me applies login on the client thread"));
        ctx.waitFor(client -> client.currentScreen == success, 100);

        Screen error = open(ctx, parent, success);
        CompletableFuture.runAsync(() -> result.completeExceptionally(new IOException("Simulated login failure"))).join();
        ctx.waitFor(client -> client.currentScreen == error && hasLabel(error, "gui.authme.error.generic")
                && hasLabel(error, "gui.back"), 100);
        check(appliedOn == null, "Auth Me still shows a failed login without applying a session");
        SessionLifecycleTest.press(ctx, Text.translatable("gui.back"));
        ctx.waitFor(client -> client.currentScreen == parent, 100);

        open(ctx, parent, success);
        SessionLifecycleTest.press(ctx, Text.translatable("gui.cancel"));
        CompletableFuture.runAsync(() -> result.complete(sample)).join();
        ctx.waitTicks(3);
        ctx.runOnClient(client -> check(client.currentScreen == parent && appliedOn == null,
                "Late login after cancellation cannot replace the current session"));
        result = null;
    }

    private static Screen open(ClientGameTestContext ctx, Screen parent, Screen success) {
        result = new CompletableFuture<>();
        appliedOn = null;
        return ctx.computeOnClient(client -> {
            try {
                Screen screen = (Screen) Class.forName(OptionalMixinPlugin.AUTH_SCREEN)
                        .getConstructor(Screen.class, Screen.class, boolean.class).newInstance(parent, success, false);
                client.setScreen(screen);
                return screen;
            } catch (ReflectiveOperationException ex) { throw new AssertionError(ex); }
        });
    }

    private static boolean hasLabel(Screen screen, String key) {
        return screen.children().stream().anyMatch(child -> child instanceof ClickableWidget widget
                && widget.getMessage().getString().equals(Text.translatable(key).getString()));
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
        MultiServerClient.LOGGER.info("PASS: {}", message);
    }
}
