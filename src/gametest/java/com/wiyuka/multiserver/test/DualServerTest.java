package com.wiyuka.multiserver.test;

import com.wiyuka.multiserver.MultiServerClient;
import com.wiyuka.multiserver.session.ServerSession;
import com.wiyuka.multiserver.test.mixin.ChatHudAccessor;
import com.wiyuka.multiserver.ui.SessionScreen;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.item.Items;
import net.minecraft.world.World;
import org.lwjgl.glfw.GLFW;

public final class DualServerTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        context.runOnClient(client -> MultiServerClient.manager().animation().setStyle(com.wiyuka.multiserver.ui.SwitchAnimation.Style.FADE));
        Path root = Path.of(System.getProperty("multiserver.test.root"), Long.toString(System.currentTimeMillis()));
        try (LocalTestServer a = new LocalTestServer(root, "server-a");
             LocalTestServer b = new LocalTestServer(root, "server-b")) {
            context.waitFor(client -> a.ready() && b.ready(), 12_000);
            connect(context, "Test A", a.port);
            ServerSession first = context.computeOnClient(client -> MultiServerClient.manager().selected());
            a.command("tp @a 10 -60 10");
            a.command("give @a minecraft:diamond 3");
            connect(context, "Test B", b.port);
            ServerSession second = context.computeOnClient(client -> MultiServerClient.manager().selected());
            check(first != second, "Two distinct sessions");
            check(a.command("list").contains("1 of a max"), "A remains logged in after joining B");
            check(b.command("list").contains("1 of a max"), "B is logged in");
            b.command("give @a minecraft:emerald 7");
            a.command("tellraw @a {\"text\":\"ONLY_SERVER_A\"}");
            b.command("tellraw @a {\"text\":\"ONLY_SERVER_B\"}");
            a.command("tp @a 25.0 -60 25.0");
            context.waitFor(client -> first.state.player.getX() == 25
                    && first.state.player.getInventory().count(Items.DIAMOND) == 3
                    && second.state.player.getInventory().count(Items.EMERALD) == 7, 2000);
            context.runOnClient(client -> {
                check(client.world == second.state.world, "Background teleport cannot change visible world");
                check(client.player == second.state.player, "Background teleport cannot change visible player");
                check(client.player.getInventory().count(Items.DIAMOND) == 0, "Inventories are isolated");
                check(chatContains(second, "ONLY_SERVER_B"), "B chat received");
                check(!chatContains(second, "ONLY_SERVER_A"), "A chat does not leak into B");
                check(chatContains(first, "ONLY_SERVER_A"), "A chat received in background");
                try {
                    MultiServerClient.manager().inSession(first, () -> {
                        check(client.player == first.state.player, "Background context is installed");
                        MultiServerClient.manager().inSession(second, () ->
                                check(client.player == second.state.player, "Nested context selects its own player"));
                        throw new TestContextException();
                    });
                } catch (TestContextException expected) {
                    check(client.player == second.state.player && !MultiServerClient.inBackground(), "Exception restores foreground context");
                }
            });
            for (int i = 0; i < 6; i++) {
                ServerSession target = i % 2 == 0 ? first : second;
                int key = i % 2 == 0 ? GLFW.GLFW_KEY_LEFT : GLFW.GLFW_KEY_RIGHT;
                context.runOnClient(client -> MultiServerClient.handleKey(client.getWindow().getHandle(), GLFW.GLFW_PRESS,
                        new KeyInput(key, 0, GLFW.GLFW_MOD_ALT)));
                context.waitFor(client -> MultiServerClient.manager().selected() == target, 2000);
                context.waitFor(client -> client.currentScreen == null, 2000);
            }
            check(a.loginCount() == 1 && b.loginCount() == 1, "Switches preserve the original network connections");
            context.waitTicks(25);
            context.runOnClient(client -> {
                client.getToastManager().clear();
                MultiServerClient.manager().openScreen();
            });
            context.takeScreenshot("dual-sessions");
            context.setScreen(() -> null);

            a.command("execute in minecraft:the_nether run tp @a 0 90 0");
            context.waitFor(client -> first.state.world != null && first.state.world.getRegistryKey() == World.NETHER
                    && first.state.player.networkHandler.isLoaded(), 4000);
            context.runOnClient(client -> check(client.world == second.state.world && client.world.getRegistryKey() == World.OVERWORLD,
                    "Background dimension change leaves B in the overworld"));
            a.command("gamemode survival @a");
            a.command("kill @a");
            context.waitFor(client -> first.state.player.isDead(), 2000);
            context.runOnClient(client -> MultiServerClient.manager().inSession(first, () -> first.state.player.requestRespawn()));
            context.waitFor(client -> !first.state.player.isDead(), 4000);
            context.runOnClient(client -> check(client.player == second.state.player, "Background respawn leaves B selected"));

            long keepAliveDeadline = System.nanoTime() + 25_000_000_000L;
            while (System.nanoTime() < keepAliveDeadline) {
                context.waitTicks(5);
                Thread.sleep(20);
            }
            check(a.command("list").contains("1 of a max") && b.command("list").contains("1 of a max"), "Both sessions survive keepalive checks");
            context.runOnClient(client -> MultiServerClient.manager().disconnect(second));
            context.waitFor(client -> MultiServerClient.manager().selected() == first && client.player == first.state.player, 2000);
            check(a.loginCount() == 1, "Disconnecting the visible server restores the background connection");
            connect(context, "Test B", b.port);
            ServerSession reopened = context.computeOnClient(client -> MultiServerClient.manager().selected());
            a.command("kick @a Background test complete");
            context.waitFor(client -> MultiServerClient.manager().sessions().size() == 1, 2000);
            context.runOnClient(client -> check(client.player == reopened.state.player && reopened.connection.isOpen(), "Kicking A leaves B usable"));

            int unavailablePort = LocalTestServer.freePort();
            context.runOnClient(client -> ConnectScreen.connect(new SessionScreen(MultiServerClient.manager()), client,
                    ServerAddress.parse("127.0.0.1:" + unavailablePort),
                    new ServerInfo("Unavailable", "127.0.0.1:" + unavailablePort, ServerInfo.ServerType.OTHER), false, null));
            context.waitFor(client -> MultiServerClient.manager().selected() == reopened && client.world == reopened.state.world, 4000);
            check(b.loginCount() == 2, "Failed new connection restores the existing session without reconnecting");
            context.runOnClient(client -> MultiServerClient.manager().disconnect(reopened));
            context.waitFor(client -> MultiServerClient.manager().sessions().isEmpty(), 1000);
            context.setScreen(TitleScreen::new);
            Files.writeString(root.resolve("PASS.txt"), "PASS: dual login, background teleport, isolated inventory/chat, nested context and exception recovery, six shortcut switches, background dimension/respawn, keepalive, foreground disconnect, background kick, connection failure recovery, cleanup.\n");
            MultiServerClient.LOGGER.info("MULTISERVER INTEGRATION PASSED: {}", root);
        } catch (Exception exception) {
            throw new AssertionError("Dual-server integration failed; logs: " + root, exception);
        }
    }

    private static boolean chatContains(ServerSession session, String text) {
        boolean[] found = {false};
        MultiServerClient.manager().inSession(session, () -> found[0] = ((ChatHudAccessor) net.minecraft.client.MinecraftClient.getInstance()
                .inGameHud.getChatHud()).multiserver$messages().stream().anyMatch(line -> line.content().getString().contains(text)));
        return found[0];
    }

    private static void connect(ClientGameTestContext context, String name, int port) {
        context.runOnClient(client -> ConnectScreen.connect(new TitleScreen(), client, ServerAddress.parse("127.0.0.1:" + port),
                new ServerInfo(name, "127.0.0.1:" + port, ServerInfo.ServerType.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.world != null && client.currentScreen == null
                && MultiServerClient.manager().selected().server.name.equals(name), 4000);
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
        MultiServerClient.LOGGER.info("PASS: {}", message);
    }

    private static final class TestContextException extends RuntimeException {}
}
