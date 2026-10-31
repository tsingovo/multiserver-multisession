package com.wiyuka.multiserver.mixin;

import com.wiyuka.multiserver.MultiServerClient;
import net.minecraft.client.network.ClientLoginNetworkHandler;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.DisconnectionInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLoginNetworkHandler.class)
abstract class LoginHandlerMixin {
    @Shadow @Final private ClientConnection connection;

    @Inject(method = "onDisconnected", at = @At("HEAD"), cancellable = true)
    private void multiserver$ignoreCancelledAttempt(DisconnectionInfo info, CallbackInfo ci) {
        if (MultiServerClient.manager().isRetired(connection)) ci.cancel();
    }
}
