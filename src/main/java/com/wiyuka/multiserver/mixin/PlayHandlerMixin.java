package com.wiyuka.multiserver.mixin;

import com.wiyuka.multiserver.MultiServerClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
abstract class PlayHandlerMixin {
    @Inject(method = "onGameJoin", at = @At("TAIL"))
    private void multiserver$joined(CallbackInfo ci) {
        MultiServerClient.manager().joined((ClientPlayNetworkHandler) (Object) this);
    }
}
