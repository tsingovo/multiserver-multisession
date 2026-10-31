package com.wiyuka.multiserver.mixin;

import com.wiyuka.multiserver.MultiServerClient;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @Inject(method = "render", at = @At("RETURN"))
    private void multiserver$glitchHotbar(CallbackInfo ci) {
        MultiServerClient.manager().animation().renderHud();
    }

    @Inject(method = "renderHand", at = @At("HEAD"), cancellable = true)
    private void multiserver$hideHandDuringGlitch(CallbackInfo ci) {
        if (MultiServerClient.manager().animation().isGlitchActive()) ci.cancel();
    }

    @Inject(method = {"reset", "setWorld", "onCameraEntitySet", "showFloatingItem"}, at = @At("HEAD"), cancellable = true)
    private void multiserver$keepForegroundEffects(CallbackInfo ci) {
        if (MultiServerClient.inBackground()) ci.cancel();
    }
}
