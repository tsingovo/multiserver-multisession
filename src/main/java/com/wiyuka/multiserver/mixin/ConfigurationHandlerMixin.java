package com.wiyuka.multiserver.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.wiyuka.multiserver.MultiServerClient;
import net.minecraft.client.network.ClientConfigurationNetworkHandler;
import net.minecraft.network.DisconnectionInfo;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ClientConfigurationNetworkHandler.class)
abstract class ConfigurationHandlerMixin {
    @WrapMethod(method = "onDisconnected")
    private void multiserver$disconnectInOwnedContext(DisconnectionInfo info, Operation<Void> original) {
        var manager = MultiServerClient.manager();
        var connection = ((CommonHandlerAccessor) this).multiserver$getConnection();
        if (manager.isRetired(connection)) return;
        var session = manager.find(connection);
        if (session == null) original.call(info);
        else manager.inSession(session, () -> original.call(info));
    }
}
