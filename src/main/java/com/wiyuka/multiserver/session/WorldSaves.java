package com.wiyuka.multiserver.session;

import com.wiyuka.multiserver.MultiServerClient;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.MessageScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.text.Text;

final class WorldSaves {
    private final MinecraftClient client;
    private final List<IntegratedServer> saving = new ArrayList<>();
    private Screen progressScreen;

    WorldSaves(MinecraftClient client) {
        this.client = client;
    }

    void add(IntegratedServer server) {
        saving.add(server);
    }

    void tick() {
        saving.removeIf(IntegratedServer::isStopping);
        if (progressScreen != null && saving.isEmpty()) {
            if (client.currentScreen == progressScreen) {
                client.setScreen(new TitleScreen());
            }
            progressScreen = null;
        }
    }

    boolean showProgress() {
        if (saving.isEmpty()) return false;
        progressScreen = new MessageScreen(Text.translatable("menu.savingLevel"));
        client.setScreen(progressScreen);
        return true;
    }

    void awaitAll() {
        for (IntegratedServer server : saving) {
            try {
                server.getThread().join();
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                MultiServerClient.LOGGER.warn("Interrupted while saving a singleplayer world", exception);
                break;
            }
        }
        saving.clear();
    }
}
