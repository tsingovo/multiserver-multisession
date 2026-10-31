package com.wiyuka.multiserver.resource;

import com.google.common.hash.HashCode;
import com.wiyuka.multiserver.MultiServerClient;
import com.wiyuka.multiserver.mixin.ServerResourcePackLoaderAccessor;
import com.wiyuka.multiserver.session.ServerSession;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.ServerList;
import net.minecraft.client.resource.server.PackStateChangeCallback;
import net.minecraft.client.resource.server.ReloadScheduler;
import net.minecraft.client.resource.server.ServerResourcePackManager;
import net.minecraft.network.packet.c2s.common.ResourcePackStatusC2SPacket;
import net.minecraft.network.packet.s2c.common.ResourcePackRemoveS2CPacket;
import net.minecraft.network.packet.s2c.common.ResourcePackSendS2CPacket;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.Text;

public final class SessionResourcePacks implements AutoCloseable {
    private final MinecraftClient client;
    private final ServerSession owner;
    private final ServerResourcePackManager manager;
    private final Set<UUID> required = new HashSet<>();

    private List<ReloadScheduler.PackInfo> packs = List.of();
    private ReloadScheduler.ReloadContext pending;
    private Screen prompt;
    private Screen promptParent;
    private boolean closed;

    public SessionResourcePacks(MinecraftClient client, ServerSession owner) {
        this.client = client;
        this.owner = owner;

        var loader = loader();
        var downloader = loader.multiserver$createDownloader(
                loader.multiserver$getDownloader(),
                client::send,
                client.getSession(),
                client.getNetworkProxy()
        );

        this.manager = new ServerResourcePackManager(
                downloader,
                createPackStateCallback(),
                this::scheduleReload,
                () -> client.send(this::update),
                ServerResourcePackManager.AcceptanceStatus.PENDING
        );
    }

    private ServerResourcePackLoaderAccessor loader() {
        return (ServerResourcePackLoaderAccessor) client.getServerResourcePackProvider();
    }

    private PackStateChangeCallback createPackStateCallback() {
        return new PackStateChangeCallback() {
            @Override
            public void onStateChanged(UUID id, State state) {
                ResourcePackStatusC2SPacket.Status status = (state == State.ACCEPTED)
                        ? ResourcePackStatusC2SPacket.Status.ACCEPTED
                        : ResourcePackStatusC2SPacket.Status.DOWNLOADED;
                send(id, status);
            }

            @Override
            public void onFinish(UUID id, FinishState state) {
                send(id, mapFinishState(state));
            }
        };
    }

    private static ResourcePackStatusC2SPacket.Status mapFinishState(PackStateChangeCallback.FinishState state) {
        return switch (state) {
            case APPLIED -> ResourcePackStatusC2SPacket.Status.SUCCESSFULLY_LOADED;
            case DOWNLOAD_FAILED -> ResourcePackStatusC2SPacket.Status.FAILED_DOWNLOAD;
            case DECLINED -> ResourcePackStatusC2SPacket.Status.DECLINED;
            case DISCARDED -> ResourcePackStatusC2SPacket.Status.DISCARDED;
            case ACTIVATION_FAILED -> ResourcePackStatusC2SPacket.Status.FAILED_RELOAD;
        };
    }

    public List<ReloadScheduler.PackInfo> packs() {
        return packs;
    }

    public ReloadScheduler.ReloadContext pending() {
        return pending;
    }

    private void update() {
        if (!closed) {
            manager.update();
        }
    }

    private void send(UUID id, ResourcePackStatusC2SPacket.Status status) {
        if (!closed && owner.connection != null && owner.connection.isOpen()) {
            owner.connection.send(new ResourcePackStatusC2SPacket(id, status));
        }
    }

    public void receive(ResourcePackSendS2CPacket packet) {
        URL url = parseUrl(packet.url());
        if (url == null) {
            send(packet.id(), ResourcePackStatusC2SPacket.Status.INVALID_URL);
            return;
        }

        var policy = owner.server.getResourcePackPolicy();
        boolean ask = policy == ServerInfo.ResourcePackPolicy.PROMPT
                || (packet.required() && policy == ServerInfo.ResourcePackPolicy.DISABLED);

        required.remove(packet.id());
        if (ask && packet.required()) {
            required.add(packet.id());
        }

        if (ask) {
            manager.resetAcceptanceStatus();
        } else if (policy == ServerInfo.ResourcePackPolicy.ENABLED) {
            manager.acceptAll();
        } else {
            manager.declineAll();
        }

        HashCode hash = parseHash(packet.hash());
        manager.addResourcePack(packet.id(), url, hash);

        if (ask) {
            askPermission(packet.prompt().orElse(null));
        }
    }

    private static URL parseUrl(String urlString) {
        try {
            URL url = URI.create(urlString).toURL();
            return "http".equals(url.getProtocol()) || "https".equals(url.getProtocol()) ? url : null;
        } catch (MalformedURLException | IllegalArgumentException invalid) {
            return null;
        }
    }

    private static HashCode parseHash(String hash) {
        return hash.matches("[a-fA-F0-9]{40}") ? HashCode.fromString(hash.toLowerCase(Locale.ROOT)) : null;
    }

    private void askPermission(Text serverPrompt) {
        if (client.currentScreen != prompt) {
            promptParent = client.currentScreen;
        }

        boolean mandatory = !required.isEmpty();
        Text description = Text.translatable(
                mandatory ? "multiplayer.requiredTexturePrompt.line2" : "multiplayer.texturePrompt.line2"
        );
        if (serverPrompt != null) {
            description = Text.translatable("multiplayer.texturePrompt.serverPrompt", description, serverPrompt);
        }

        Text title = Text.translatable(
                mandatory ? "multiplayer.requiredTexturePrompt.line1" : "multiplayer.texturePrompt.line1"
        );
        Text yesText = mandatory ? ScreenTexts.PROCEED : ScreenTexts.YES;
        Text noText = mandatory ? ScreenTexts.DISCONNECT : ScreenTexts.NO;

        prompt = new ConfirmScreen(
                this::handlePromptResponse,
                title,
                description,
                yesText,
                noText
        );
        client.setScreen(prompt);
    }

    private void handlePromptResponse(boolean accepted) {
        if (closed || owner.closed) {
            return;
        }

        MultiServerClient.manager().inSession(owner, () -> {
            client.setScreen(promptParent);
            prompt = null;

            if (accepted) {
                owner.server.setResourcePackPolicy(ServerInfo.ResourcePackPolicy.ENABLED);
                manager.acceptAll();
            } else {
                manager.declineAll();
                if (!required.isEmpty()) {
                    owner.connection.disconnect(Text.translatable("multiplayer.requiredTexturePrompt.disconnect"));
                } else {
                    owner.server.setResourcePackPolicy(ServerInfo.ResourcePackPolicy.DISABLED);
                }
            }

            required.clear();
            ServerList.updateServerListEntry(owner.server);
        });
    }

    public void remove(ResourcePackRemoveS2CPacket packet) {
        packet.id().ifPresentOrElse(
                id -> {
                    required.remove(id);
                    manager.remove(id);
                },
                () -> {
                    required.clear();
                    manager.removeAll();
                }
        );
    }

    private void scheduleReload(ReloadScheduler.ReloadContext context) {
        if (closed) {
            context.onFailure(true);
            return;
        }

        pending = context;
        packs = List.copyOf(context.getPacks());

        if (MultiServerClient.manager().selected() != owner) {
            // 准备而不直接替换
            if (loader().multiserver$validate(packs) == null) {
                failed(context, false);
            }
            applied(context);
        }
    }

    public void applied(ReloadScheduler.ReloadContext context) {
        if (pending != context) {
            return;
        }
        pending = null;
        context.onSuccess();
    }

    public void failed(ReloadScheduler.ReloadContext context, boolean force) {
        if (context != null && pending == context) {
            context.onFailure(force);
            packs = force ? List.of() : List.copyOf(context.getPacks());
            if (force) {
                pending = null;
            }
        } else {
            packs = List.of();
            manager.removeAll();
        }
    }

    @Override
    public void close() {
        closed = true;
        if (pending != null) {
            pending.onFailure(true);
        }
        pending = null;
        packs = List.of();
        required.clear();
        prompt = null;
        promptParent = null;
    }
}