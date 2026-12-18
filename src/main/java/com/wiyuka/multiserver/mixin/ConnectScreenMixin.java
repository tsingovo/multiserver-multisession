package com.wiyuka.multiserver.mixin;

import com.wiyuka.multiserver.MultiServerClient;
import com.wiyuka.multiserver.session.ConnectionAttempt;
import com.wiyuka.multiserver.session.ServerSession;
import net.minecraft.network.ClientConnection;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.CookieStorage;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ConnectScreen.class)
abstract class ConnectScreenMixin implements ConnectionAttempt {
    @Shadow volatile ClientConnection connection;
    @Shadow volatile boolean connectingCancelled;
    @Unique private ServerSession multiserver$owner;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void multiserver$captureAttempt(CallbackInfo ci) {
        multiserver$owner = MultiServerClient.manager().selected();
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void multiserver$trackConnection(CallbackInfo ci) {
        if (multiserver$owner != null && connection != null) MultiServerClient.manager().bind(multiserver$owner, connection);
    }

    @Override
    public ClientConnection multiserver$getConnection() { return connection; }

    @Override
    public boolean multiserver$isCancelled() { return connectingCancelled; }

    @Override
    public void multiserver$cancelSession() {
        if (multiserver$owner == null) return;
        var manager = MultiServerClient.manager();
        if (connection != null) manager.bind(multiserver$owner, connection);
        manager.cancelAttempt(multiserver$owner);
    }

    @Inject(method = "connect(Lnet/minecraft/client/gui/screen/Screen;Lnet/minecraft/client/MinecraftClient;Lnet/minecraft/client/network/ServerAddress;Lnet/minecraft/client/network/ServerInfo;ZLnet/minecraft/client/network/CookieStorage;)V",
            at = @At("HEAD"), cancellable = true)
    private static void multiserver$preserveConnection(Screen parent, MinecraftClient client, ServerAddress address,
            ServerInfo info, boolean quickPlay, CookieStorage cookies, CallbackInfo ci) {
        var manager = MultiServerClient.manager();
        boolean allowed = cookies == null ? manager.prepareConnection(info) : manager.prepareTransfer(info);
        if (!allowed) ci.cancel();
    }
}
