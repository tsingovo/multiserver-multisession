package com.wiyuka.multiserver.mixin;

import com.wiyuka.multiserver.compat.OptionalMixinPlugin;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = OptionalMixinPlugin.AUTH_SCREEN, remap = false)
abstract class MicrosoftAuthScreenMixin {
    // Auth Me 9.1.0 applies the session, builds a toast (potentially uploading glyphs), then
    // marks success. Running that callback on its HTTP worker can turn a good login into an error.
    @Redirect(method = {"init()V", "method_25426()V"}, at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;thenAccept(Ljava/util/function/Consumer;)Ljava/util/concurrent/CompletableFuture;"),
            remap = false, require = 0)
    private <T> CompletableFuture<Void> multiserver$finishLoginOnClient(CompletableFuture<T> login,
            Consumer<T> success) {
        var client = MinecraftClient.getInstance();
        // Keep the original future chain and error handler. A cancelled screen no longer owns the login.
        return login.thenAcceptAsync(user -> {
            if (client.currentScreen == (Object) this) success.accept(user);
        }, client);
    }
}
