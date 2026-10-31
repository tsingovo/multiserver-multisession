package com.wiyuka.multiserver.session;

import com.wiyuka.multiserver.mixin.GameOptionsAccessor;
import com.wiyuka.multiserver.mixin.MinecraftClientAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.network.SocialInteractionsManager;
import net.minecraft.client.network.message.MessageHandler;
import net.minecraft.client.session.report.AbuseReportContext;
import net.minecraft.client.toast.ToastManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.network.ClientConnection;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.hit.HitResult;

public final class ClientState {
    public ClientWorld world;
    public ClientPlayerEntity player;
    public ClientPlayerInteractionManager interaction;
    public Screen screen;
    private InGameHud hud;
    private MessageHandler messages;
    private ToastManager toasts;
    private SocialInteractionsManager social;
    private AbuseReportContext reports;
    private Entity camera;
    private Entity targetedEntity;
    private HitResult crosshair;
    private int itemUseCooldown;
    private int attackCooldown;
    private int serverViewDistance;
    private IntegratedServer integratedServer;
    private boolean singleplayer;
    private ClientConnection integratedConnection;

    public ClientState(MinecraftClient client) {
        capture(client);
    }

    public void capture(MinecraftClient client) {
        MinecraftClientAccessor access = (MinecraftClientAccessor) client;
        captureWorld(client);
        captureUi(client);
        captureInteraction(client, access);
        captureIntegratedServer(client, access);
    }

    private void captureWorld(MinecraftClient client) {
        world = client.world;
        player = client.player;
        interaction = client.interactionManager;
    }

    private void captureUi(MinecraftClient client) {
        screen = client.currentScreen;
        hud = client.inGameHud;
        messages = client.getMessageHandler();
        toasts = client.getToastManager();
        social = client.getSocialInteractionsManager();
        reports = client.getAbuseReportContext();
    }

    private void captureInteraction(MinecraftClient client, MinecraftClientAccessor access) {
        camera = client.getCameraEntity();
        targetedEntity = client.targetedEntity;
        crosshair = client.crosshairTarget;
        itemUseCooldown = access.multiserver$getItemUseCooldown();
        attackCooldown = client.attackCooldown;
        serverViewDistance = ((GameOptionsAccessor) client.options).multiserver$getServerViewDistance();
    }

    private void captureIntegratedServer(MinecraftClient client, MinecraftClientAccessor access) {
        integratedServer = client.getServer();
        singleplayer = client.isInSingleplayer();
        integratedConnection = access.multiserver$getIntegratedServerConnection();
    }

    public void apply(MinecraftClient client) {
        MinecraftClientAccessor access = (MinecraftClientAccessor) client;
        applyWorld(client);
        applyUi(client, access);
        applyInteraction(client, access);
        applyIntegratedServer(access);
    }

    private void applyWorld(MinecraftClient client) {
        client.world = world;
        client.player = player;
        client.interactionManager = interaction;
    }

    private void applyUi(MinecraftClient client, MinecraftClientAccessor access) {
        client.currentScreen = screen;
        access.multiserver$setHud(hud);
        access.multiserver$setMessages(messages);
        access.multiserver$setToasts(toasts);
        access.multiserver$setSocial(social);
        access.multiserver$setReports(reports);
    }

    private void applyInteraction(MinecraftClient client, MinecraftClientAccessor access) {
        access.multiserver$setCamera(camera);
        client.targetedEntity = targetedEntity;
        client.crosshairTarget = crosshair;
        access.multiserver$setItemUseCooldown(itemUseCooldown);
        client.attackCooldown = attackCooldown;
        client.options.setServerViewDistance(serverViewDistance);
    }

    private void applyIntegratedServer(MinecraftClientAccessor access) {
        access.multiserver$setServer(integratedServer);
        access.multiserver$setIntegratedServerRunning(singleplayer);
        access.multiserver$setIntegratedServerConnection(integratedConnection);
    }
}
