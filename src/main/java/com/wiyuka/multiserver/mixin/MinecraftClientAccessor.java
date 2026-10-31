package com.wiyuka.multiserver.mixin;

import com.mojang.authlib.minecraft.UserApiService;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.network.SocialInteractionsManager;
import net.minecraft.client.network.message.MessageHandler;
import net.minecraft.client.session.report.AbuseReportContext;
import net.minecraft.client.toast.ToastManager;
import net.minecraft.entity.Entity;
import net.minecraft.network.ClientConnection;
import net.minecraft.server.integrated.IntegratedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MinecraftClient.class)
public interface MinecraftClientAccessor {
    @Mutable @Accessor("inGameHud") void multiserver$setHud(InGameHud value);
    @Mutable @Accessor("messageHandler") void multiserver$setMessages(MessageHandler value);
    @Mutable @Accessor("toastManager") void multiserver$setToasts(ToastManager value);
    @Mutable @Accessor("socialInteractionsManager") void multiserver$setSocial(SocialInteractionsManager value);
    @Accessor("abuseReportContext") void multiserver$setReports(AbuseReportContext value);
    @Accessor("cameraEntity") void multiserver$setCamera(Entity value);
    @Accessor("userApiService") UserApiService multiserver$getUserApiService();
    @Accessor("itemUseCooldown") int multiserver$getItemUseCooldown();
    @Accessor("itemUseCooldown") void multiserver$setItemUseCooldown(int value);
    @Accessor("server") void multiserver$setServer(IntegratedServer value);
    @Accessor("integratedServerRunning") void multiserver$setIntegratedServerRunning(boolean value);
    @Accessor("integratedServerConnection") ClientConnection multiserver$getIntegratedServerConnection();
    @Accessor("integratedServerConnection") void multiserver$setIntegratedServerConnection(ClientConnection value);
}
