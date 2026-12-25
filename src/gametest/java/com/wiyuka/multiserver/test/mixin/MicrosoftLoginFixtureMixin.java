package com.wiyuka.multiserver.test.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.wiyuka.multiserver.compat.OptionalMixinPlugin;
import com.wiyuka.multiserver.test.MicrosoftLoginProbe;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import net.minecraft.client.session.Session;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Test source set only. Exercise Auth Me's actual completion, toast and error UI without OAuth. */
@Pseudo
@Mixin(targets = OptionalMixinPlugin.AUTH_SCREEN, remap = false)
abstract class MicrosoftLoginFixtureMixin {
    // Never start a browser or allow any of the network stages to run.
    @Redirect(method = "init", at = @At(value = "INVOKE",
            target = "Lme/axieum/mcmod/authme/api/util/MicrosoftUtils;acquireMSAuthCode(Ljava/util/function/Function;Ljava/util/concurrent/Executor;Lme/axieum/mcmod/authme/api/util/MicrosoftUtils$MicrosoftPrompt;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<String> test$noBrowser(Function<Boolean, String> message, Executor executor, @Coerce Object prompt) {
        return new CompletableFuture<>();
    }

    @ModifyExpressionValue(method = "init", at = @At(value = "INVOKE", ordinal = 4,
            target = "Ljava/util/concurrent/CompletableFuture;thenComposeAsync(Ljava/util/function/Function;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<Session> test$localResult(CompletableFuture<Session> unused) {
        return MicrosoftLoginProbe.result;
    }

    // Record the thread instead of modifying the test client's identity.
    @Redirect(method = "lambda$init$7", at = @At(value = "INVOKE",
            target = "Lme/axieum/mcmod/authme/api/util/SessionUtils;setUser(Lnet/minecraft/client/session/Session;)V"))
    private void test$observeApply(Session session) {
        MicrosoftLoginProbe.appliedOn = Thread.currentThread();
    }
}
