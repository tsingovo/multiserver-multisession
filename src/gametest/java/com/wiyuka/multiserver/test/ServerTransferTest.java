package com.wiyuka.multiserver.test;

import com.mojang.authlib.GameProfile;
import com.wiyuka.multiserver.MultiServerClient;
import com.wiyuka.multiserver.recording.RecordingMode;
import com.wiyuka.multiserver.session.ServerSession;
import com.wiyuka.multiserver.ui.ReplaySaveScreen;
import com.wiyuka.multiserver.ui.SessionScreen;
import io.netty.buffer.Unpooled;
import java.io.EOFException;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screen.DisconnectedScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.network.DisconnectionInfo;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.listener.PacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.CookieResponseC2SPacket;
import net.minecraft.network.packet.c2s.handshake.ConnectionIntent;
import net.minecraft.network.packet.c2s.handshake.HandshakeC2SPacket;
import net.minecraft.network.packet.c2s.login.EnterConfigurationC2SPacket;
import net.minecraft.network.packet.c2s.login.LoginHelloC2SPacket;
import net.minecraft.network.packet.s2c.common.CookieRequestS2CPacket;
import net.minecraft.network.packet.s2c.common.ServerTransferS2CPacket;
import net.minecraft.network.packet.s2c.common.StoreCookieS2CPacket;
import net.minecraft.network.packet.s2c.login.LoginSuccessS2CPacket;
import net.minecraft.network.state.ConfigurationStates;
import net.minecraft.network.state.HandshakeStates;
import net.minecraft.network.state.LoginStates;
import net.minecraft.network.state.NetworkState;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** Loopback only: two configuration-phase redirects followed by vanilla's in-world /transfer. */
public final class ServerTransferTest implements FabricClientGameTest {
    private static final Identifier KEY = Identifier.of("multiserver", "transfer_test");
    private static final byte[] VALUE = {4, 2};

    @Override public void runTest(ClientGameTestContext ctx) {
        var manager = MultiServerClient.manager();
        var root = Path.of(System.getProperty("multiserver.test.root"), "transfer-" + System.currentTimeMillis());
        var accept = Map.of("accepts-transfers", "true");
        try (var survivor = new LocalTestServer(root, "survivor");
             var a = new LocalTestServer(root, "a", null, accept);
             var b = new LocalTestServer(root, "b", null, accept);
             var entry = listen(); var hop = listen(); var pending = listen()) {
            ctx.waitFor(mc -> survivor.ready() && a.ready() && b.ready(), 16000);
            var first = SessionLifecycleTest.connect(ctx, "Other", survivor.port);
            ctx.runOnClient(mc -> manager.setMaxSessions(2));
            var chain = redirect(entry, ConnectionIntent.LOGIN, hop.getLocalPort())
                    .thenCompose(ignored -> redirect(hop, ConnectionIntent.TRANSFER, a.port));
            var original = ctx.computeOnClient(mc -> {
                var info = new ServerInfo("Gateway", "127.0.0.1:" + entry.getLocalPort(), ServerInfo.ServerType.OTHER);
                ConnectScreen.connect(new SessionScreen(manager), mc, ServerAddress.parse(info.address), info, false, null);
                var source = manager.selected();
                check(!manager.prepareConnection(info) && manager.selected() == source,
                        "An ordinary duplicate connection is still blocked");
                return source;
            });
            ctx.waitFor(mc -> chain.isDone() || manager.selected() == first, 2000);
            check(chain.isDone(), "Configuration transfer reached the second gateway instead of closing the slot");
            chain.join();
            var inA = awaitJoin(ctx, first, a.port);
            ctx.runOnClient(mc -> {
                check(original.closed && original.connection != null && manager.isRetired(original.connection),
                        "Configuration connection retired after handoff");
                original.connection.getPacketListener().onDisconnected(new DisconnectionInfo(Text.literal("late")));
            });
            ctx.waitTicks(15);
            check(a.command("list").contains("1 of a max"), "Late callback did not close the replacement");
            a.command("transfer 127.0.0.1 " + b.port + " @a");
            var inB = awaitJoin(ctx, first, b.port);
            ctx.runOnClient(mc -> check(inA.closed && manager.isRetired(inA.connection) && mc.player == inB.state.player,
                    "Play transfer owns the new world and retires the old connection"));
            check(a.loginCount() == 1 && b.loginCount() == 1, "Each transfer destination received exactly one login");
            b.command("transfer 127.0.0.1 " + pending.getLocalPort() + " @a");
            ctx.waitFor(mc -> mc.currentScreen instanceof ConnectScreen && port(manager.selected()) == pending.getLocalPort(), 1600);
            SessionLifecycleTest.press(ctx, ScreenTexts.CANCEL);
            ctx.waitFor(mc -> manager.selected() == first && mc.currentScreen == null && mc.world == first.state.world, 1200);
            check(survivor.loginCount() == 1 && survivor.command("list").contains("1 of a max"),
                    "Cancelling the transfer restores the other server without reconnecting");
            ctx.runOnClient(mc -> {
                check(manager.sessions().equals(List.of(first)), "No orphaned transfer attempt");
                manager.setRecordingMode(RecordingMode.OFF);
                manager.disconnect(first);
                manager.setMaxSessions(1);
            });
            var single = redirect(entry, ConnectionIntent.LOGIN, a.port);
            var only = SessionLifecycleTest.connect(ctx, "Single gateway", entry.getLocalPort());
            single.join();
            ctx.runOnClient(mc -> check(port(only) == a.port && manager.sessions().equals(List.of(only)),
                    "First join through a configuration gateway works with a single slot"));
            // The original survivor is now empty and rejects transfer handshakes by default.
            a.command("transfer 127.0.0.1 " + survivor.port + " @a");
            ctx.waitFor(mc -> mc.currentScreen instanceof DisconnectedScreen && manager.sessions().isEmpty(), 800);
            ctx.runOnClient(mc -> check(mc.currentScreen.getTitle().equals(ScreenTexts.CONNECT_FAILED_TRANSFER),
                    "Destination rejection preserves vanilla transfer failure and frees the slot"));
            ctx.setScreen(TitleScreen::new);
            MultiServerClient.LOGGER.info("MULTISERVER TRANSFER PASSED: {}", root);
        } catch (IOException ex) { throw new AssertionError(ex); }
    }

    private static int port(ServerSession s) {
        return s != null && s.connection != null && s.connection.getAddress() instanceof InetSocketAddress addr ? addr.getPort() : -1;
    }

    private static ServerSession awaitJoin(ClientGameTestContext ctx, ServerSession first, int port) {
        var manager = MultiServerClient.manager();
        ctx.waitFor(mc -> manager.selected() == first || (mc.player != null && mc.currentScreen == null
                && port(manager.selected()) == port && manager.selected().canSwitchTo()), 2000);
        ctx.waitTicks(10);
        return ctx.computeOnClient(mc -> {
            var selected = manager.selected();
            check(manager.sessions().equals(List.of(first, selected)) && first.isOpen() && port(selected) == port
                    && !(mc.currentScreen instanceof ReplaySaveScreen), "Retained the same two slots at capacity, no manual prompt");
            return selected;
        });
    }

    private static ServerSocket listen() throws IOException {
        var socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
        socket.setSoTimeout(30000);
        return socket;
    }

    // A vanilla /transfer command runs only in PLAY. These small offline gateways send the
    // real packets in CONFIGURATION, before the client has a player or leaves ConnectScreen.
    private static CompletableFuture<Void> redirect(ServerSocket listener, ConnectionIntent expected, int nextPort) {
        return CompletableFuture.runAsync(() -> {
            try { serve(listener, expected, nextPort); }
            catch (IOException ex) { throw new CompletionException(ex); }
        });
    }

    private static void serve(ServerSocket listener, ConnectionIntent expected, int nextPort) throws IOException {
        try (var socket = listener.accept()) {
            socket.setSoTimeout(15000);
            var hello = (HandshakeC2SPacket) read(socket, HandshakeStates.C2S);
            check(hello.intendedState() == expected, "Handshake intent: " + expected);
            var login = (LoginHelloC2SPacket) read(socket, LoginStates.C2S);
            send(socket, LoginStates.S2C, new LoginSuccessS2CPacket(new GameProfile(login.profileId(), login.name())));
            check(read(socket, LoginStates.C2S) instanceof EnterConfigurationC2SPacket, "Client entered configuration");
            if (expected == ConnectionIntent.LOGIN) {
                send(socket, ConfigurationStates.S2C, new StoreCookieS2CPacket(KEY, VALUE));
            } else {
                send(socket, ConfigurationStates.S2C, new CookieRequestS2CPacket(KEY));
                Packet<?> packet;
                do { packet = read(socket, ConfigurationStates.C2S); } while (!(packet instanceof CookieResponseC2SPacket));
                var response = (CookieResponseC2SPacket) packet;
                check(KEY.equals(response.key()) && Arrays.equals(VALUE, response.payload()), "Vanilla transfer cookie survived");
            }
            send(socket, ConfigurationStates.S2C, new ServerTransferS2CPacket("127.0.0.1", nextPort));
            // Some proxies close their sending side immediately rather than waiting for the client.
            if (expected == ConnectionIntent.TRANSFER) socket.shutdownOutput();
            while (socket.getInputStream().read() != -1) { /* client closes the old transport */ }
        }
    }

    private static Packet<?> read(Socket socket, NetworkState<?> state) throws IOException {
        var in = socket.getInputStream();
        int length = 0;
        for (int shift = 0; shift < 21; shift += 7) {
            int b = in.read();
            if (b == -1) throw new EOFException();
            length |= (b & 127) << shift;
            if (b < 128) {
                var bytes = Unpooled.wrappedBuffer(in.readNBytes(length));
                try { return state.codec().decode(bytes); }
                finally { bytes.release(); }
            }
        }
        throw new IOException("Invalid test frame size");
    }

    private static <T extends PacketListener> void send(Socket socket, NetworkState<T> state, Packet<? super T> packet) throws IOException {
        var bytes = new PacketByteBuf(Unpooled.buffer());
        try {
            state.codec().encode(bytes, packet);
            var out = socket.getOutputStream();
            int length = bytes.readableBytes();
            while (length >= 128) {
                out.write(length & 127 | 128);
                length >>>= 7;
            }
            out.write(length);
            bytes.readBytes(out, bytes.readableBytes());
        } finally { bytes.release(); }
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
        MultiServerClient.LOGGER.info("PASS: {}", message);
    }
}
