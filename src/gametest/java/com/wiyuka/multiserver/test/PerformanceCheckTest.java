package com.wiyuka.multiserver.test;

import com.wiyuka.multiserver.MultiServerClient;
import com.wiyuka.multiserver.session.ServerSession;
import com.wiyuka.multiserver.ui.SwitchAnimation;
import java.lang.ref.WeakReference;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screen.TitleScreen;

public final class PerformanceCheckTest implements FabricClientGameTest {
    private static final int VIEW_DISTANCE = 12;
    private static final int MOBS_PER_SERVER = 300;
    private static final int PHASE_SECONDS = 10;
    private static final int SWITCHES = 8;
    private static final int CONNECT_CYCLES = 8;
    private static final Map<String, String> LOAD = Map.of(
            "view-distance", Integer.toString(VIEW_DISTANCE), "simulation-distance", "8");

    @Override
    public void runTest(ClientGameTestContext context) {
        ClientTickEvents.START_CLIENT_TICK.register(client -> PerfStats.tickStarted());
        ClientTickEvents.END_CLIENT_TICK.register(client -> PerfStats.tickEnded());
        context.runOnClient(client -> {
            MultiServerClient.manager().animation().setStyle(SwitchAnimation.Style.FADE);
            client.options.getViewDistance().setValue(VIEW_DISTANCE);
        });
        Path root = Path.of(System.getProperty("multiserver.test.root"), "perf-" + System.currentTimeMillis());
        try (LocalTestServer a = new LocalTestServer(root, "server-a", null, LOAD);
             LocalTestServer b = new LocalTestServer(root, "server-b", null, LOAD);
             LocalTestServer c = new LocalTestServer(root, "server-c", null, LOAD);
             LocalTestServer d = new LocalTestServer(root, "server-d", null, LOAD)) {
            context.waitFor(client -> a.ready() && b.ready() && c.ready() && d.ready(), 16_000);
            List<ServerSession> sessions = new ArrayList<>();
            sessions.add(SessionFeaturesTest.connect(context, "Perf A", a.port));
            waitSeconds(context, 5);
            measure(context, sessions, "1 server");

            sessions.add(SessionFeaturesTest.connect(context, "Perf B", b.port));
            sessions.add(SessionFeaturesTest.connect(context, "Perf C", c.port));
            sessions.add(SessionFeaturesTest.connect(context, "Perf D", d.port));
            context.runOnClient(client -> MultiServerClient.manager().activate(sessions.getFirst()));
            waitSeconds(context, 5);
            measure(context, sessions, "4 servers, idle background");

            for (LocalTestServer server : List.of(b, c, d)) {
                for (int i = 0; i < MOBS_PER_SERVER; i++) {
                    server.command("execute at @a run summon minecraft:cow ~ ~ ~");
                }
            }
            waitSeconds(context, 5);
            measure(context, sessions, "4 servers, " + MOBS_PER_SERVER + " mobs on each background server");

            measureSwitches(context, sessions);
            checkRelease(context, sessions);
            checkRepeatedConnects(context, a.port, c.port);
            context.setScreen(TitleScreen::new);
            MultiServerClient.LOGGER.info("MULTISERVER PERFORMANCE CHECK FINISHED: {}", root);
        } catch (Exception exception) {
            throw new AssertionError("Performance check failed; logs: " + root, exception);
        }
    }

    private static void waitSeconds(ClientGameTestContext context, int seconds) {
        long deadline = System.nanoTime() + seconds * 1_000_000_000L;
        while (System.nanoTime() < deadline) context.waitTicks(5);
    }

    private static void measure(ClientGameTestContext context, List<ServerSession> sessions, String phase) {
        context.runOnClient(client -> PerfStats.begin());
        waitSeconds(context, PHASE_SECONDS);
        String stats = context.computeOnClient(client -> PerfStats.end());
        String worlds = context.computeOnClient(client -> {
            StringBuilder text = new StringBuilder();
            for (ServerSession session : sessions) {
                text.append(String.format(Locale.ROOT, " [%s: %d chunks, %d entities]", session.server.name,
                        session.state.world.getChunkManager().getLoadedChunkCount(),
                        session.state.world.getRegularEntityCount()));
            }
            return text.toString();
        });
        MultiServerClient.LOGGER.info("PERF {}: {}", phase, stats);
        MultiServerClient.LOGGER.info("PERF {}: heap {} MB,{}", phase, usedHeapMegabytes(), worlds);
    }

    private static long usedHeapMegabytes() {
        System.gc();
        Runtime runtime = Runtime.getRuntime();
        return (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024);
    }

    private static void measureSwitches(ClientGameTestContext context, List<ServerSession> sessions) {
        double swapTotal = 0;
        double swapMax = 0;
        double meshTotal = 0;
        double meshMax = 0;
        for (int i = 1; i <= SWITCHES; i++) {
            ServerSession target = sessions.get(i % sessions.size());
            double swap = context.computeOnClient(client -> {
                long start = System.nanoTime();
                MultiServerClient.manager().activate(target);
                return (System.nanoTime() - start) / 1e6;
            });
            long start = System.nanoTime();
            context.waitFor(client -> client.worldRenderer.getCompletedChunkCount() > 0
                    && client.worldRenderer.isTerrainRenderComplete(), 6000);
            double mesh = (System.nanoTime() - start) / 1e6;
            swapTotal += swap;
            swapMax = Math.max(swapMax, swap);
            meshTotal += mesh;
            meshMax = Math.max(meshMax, mesh);
            context.waitTicks(20);
        }
        MultiServerClient.LOGGER.info(String.format(Locale.ROOT,
                "PERF switch x%d: session swap avg %.1fms max %.1fms | terrain rebuilt avg %.0fms max %.0fms",
                SWITCHES, swapTotal / SWITCHES, swapMax, meshTotal / SWITCHES, meshMax));
    }

    private static void checkRepeatedConnects(ClientGameTestContext context, int stablePort, int cyclePort) {
        long before = usedHeapMegabytes();
        ServerSession stable = SessionFeaturesTest.connect(context, "Perf A", stablePort);
        waitSeconds(context, 2);
        List<WeakReference<Object>> worlds = new ArrayList<>();
        for (int i = 0; i < CONNECT_CYCLES; i++) {
            worlds.add(connectAndDisconnect(context, stable, cyclePort, i % 2 == 0));
            MultiServerClient.LOGGER.info("PERF cycle {}: heap {} MB, {} worlds still retained",
                    i + 1, usedHeapMegabytes(), worlds.stream().filter(ref -> ref.get() != null).count());
        }
        context.runOnClient(client -> MultiServerClient.manager().disconnect(stable));
        context.waitFor(client -> MultiServerClient.manager().sessions().isEmpty(), 200);
        MultiServerClient.LOGGER.info("PERF cycles: heap {} MB before, {} MB after {} connect/disconnect cycles",
                before, usedHeapMegabytes(), CONNECT_CYCLES);
    }

    private static WeakReference<Object> connectAndDisconnect(ClientGameTestContext context, ServerSession stable,
                                                              int port, boolean inBackground) {
        ServerSession cycle = SessionFeaturesTest.connect(context, "Perf cycle", port);
        waitSeconds(context, 2);
        WeakReference<Object> world = new WeakReference<>(cycle.state.world);
        context.runOnClient(client -> {
            if (inBackground) MultiServerClient.manager().activate(stable);
            MultiServerClient.manager().disconnect(cycle);
        });
        context.waitFor(client -> MultiServerClient.manager().sessions().size() == 1, 200);
        context.waitTicks(20);
        return world;
    }

    private static void logRetainers(ClientGameTestContext context, Map<String, WeakReference<Object>> tracked) {
        context.runOnClient(client -> {
            List<Object> targets = new ArrayList<>();
            Map<Object, String> names = new java.util.IdentityHashMap<>();
            tracked.forEach((name, ref) -> {
                Object target = ref.get();
                if (target != null) {
                    targets.add(target);
                    names.put(target, name);
                }
            });
            List<Object> roots = new ArrayList<>(List.of(client, MultiServerClient.manager()));
            roots.addAll(Thread.getAllStackTraces().keySet());
            ReferencePaths.find(roots, targets).forEach((target, path) ->
                    MultiServerClient.LOGGER.info("PERF retained {}: {}", names.get(target), path));
        });
    }

    private static void checkRelease(ClientGameTestContext context, List<ServerSession> sessions) {
        context.runOnClient(client -> MultiServerClient.manager().activate(sessions.getFirst()));
        Map<String, WeakReference<Object>> tracked = new LinkedHashMap<>();
        for (ServerSession session : sessions) {
            String name = session.server.name;
            tracked.put(name + " session", new WeakReference<>(session));
            tracked.put(name + " world", new WeakReference<>(session.state.world));
            tracked.put(name + " player", new WeakReference<>(session.state.player));
        }
        // 先断后台会话，再断前台会话，两条释放路径都要覆盖
        context.runOnClient(client -> {
            for (ServerSession session : sessions.reversed()) MultiServerClient.manager().disconnect(session);
        });
        sessions.clear();
        context.waitFor(client -> MultiServerClient.manager().sessions().isEmpty(), 200);
        context.setScreen(TitleScreen::new);

        for (int attempt = 0; attempt < 40 && tracked.values().stream().anyMatch(ref -> ref.get() != null); attempt++) {
            System.gc();
            context.waitTicks(5);
        }
        List<String> retained = new ArrayList<>();
        tracked.forEach((name, ref) -> {
            if (ref.get() != null) retained.add(name);
        });
        MultiServerClient.LOGGER.info("PERF release: {} of {} objects retained after disconnect {}",
                retained.size(), tracked.size(), retained);
        if (!retained.isEmpty()) logRetainers(context, tracked);
        MultiServerClient.LOGGER.info("PERF release: heap {} MB", usedHeapMegabytes());
    }
}
