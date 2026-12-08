package com.wiyuka.multiserver.test;

import com.wiyuka.multiserver.MultiServerClient;
import com.wiyuka.multiserver.recording.RecordingMode;
import com.wiyuka.multiserver.session.SessionManager;
import com.wiyuka.multiserver.ui.ReplaySaveScreen;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipFile;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

/** Requires the real Flashback mod. Creates isolated archives, never opens a user save or edits installed mods. */
public final class FlashbackSessionsTest implements FabricClientGameTest {
    private static final String ALL_A_LIVE = "QA_ALL_ALPHA_VISIBLE";
    private static final String ALL_A_BACK = "QA_ALL_ALPHA_HIDDEN";
    private static final String ALL_B = "QA_ALL_BRAVO_VISIBLE";
    private static final String F_A1 = "QA_FOCUS_ALPHA_FIRST";
    private static final String F_A2 = "QA_FOCUS_ALPHA_RETURN";
    private static final String F_B = "QA_FOCUS_BRAVO_SECOND";
    private static final String F_HIDDEN_A = "QA_FOCUS_IGNORE_ALPHA";
    private static final String F_HIDDEN_B = "QA_FOCUS_IGNORE_BRAVO";
    private static final List<String> MARKERS = List.of(ALL_A_LIVE, ALL_A_BACK, ALL_B, F_A1, F_A2, F_B, F_HIDDEN_A, F_HIDDEN_B);
    private static final BlockPos POS = new BlockPos(2, -58, 2);
    private final Set<Path> seen = new HashSet<>();
    private final Set<Path> verified = new HashSet<>();
    private Path replays;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        check(FabricLoader.getInstance().isModLoaded("flashback"), "Install the real Flashback mod for this test");
        var manager = MultiServerClient.manager();
        Path root = Path.of(System.getProperty("multiserver.test.root"), "flashback-" + System.currentTimeMillis());
        try (var alpha = withRegistry(root, "alpha"); var bravo = withRegistry(root, "bravo")) {
            replays = (Path) nativeCall("getReplayFolder");
            seen.addAll(files());
            ctx.waitFor(mc -> alpha.ready() && bravo.ready(), 16000);
            ctx.runOnClient(mc -> check(manager.recordingMode() == RecordingMode.ALL, "Clean instance defaults to ALL"));
            Path toPlay = all(ctx, manager, alpha, bravo);
            foreground(ctx, manager, alpha, bravo);
            off(ctx, manager, alpha, bravo);
            playback(ctx, manager, toPlay);
            // Loom resets the game run directory on its next test. Retain only this fixture's proven artifacts.
            Path evidence = Files.createDirectory(root.resolve("verified-replays"));
            for (Path p : verified) Files.copy(p, evidence.resolve(p.getFileName()));
            Files.writeString(root.resolve("PASS.txt"), "PASS: three recording policies, only manual ALL saves prompt, "
                    + "hidden owner isolation, kick autosave, foreground continuation, source packet markers and real playback.\n"
                    + String.join("\n", verified.stream().map(p -> evidence.resolve(p.getFileName()).toString()).sorted().toList()) + "\n");
            MultiServerClient.LOGGER.info("FLASHBACK SESSIONS PASSED: {}", root);
        } catch (Exception ex) {
            throw new AssertionError("Flashback test at " + root, ex);
        }
    }

    private Path all(ClientGameTestContext ctx, SessionManager manager, LocalTestServer a, LocalTestServer b) throws IOException {
        var initialSpools = spools();
        var first = SessionLifecycleTest.connect(ctx, "alpha", a.port);
        marker(a, ALL_A_LIVE);
        ctx.waitTicks(12);
        var second = SessionLifecycleTest.connect(ctx, "bravo", b.port);
        // Keep our test block in both clients' chunk view, with different contents at the same position.
        a.command("tp @a 2 -56 2 37 0");
        b.command("tp @a 12 -56 2 -113 0");
        ctx.waitTicks(25);
        a.command("setblock 2 -58 2 minecraft:diamond_block");
        b.command("setblock 2 -58 2 minecraft:emerald_block");
        fixtureGear(a, "alpha");
        fixtureGear(b, "bravo");
        marker(a, ALL_A_BACK); marker(b, ALL_B);
        ctx.waitFor(mc -> first.state.world.getBlockState(POS).isOf(Blocks.DIAMOND_BLOCK)
                && second.state.world.getBlockState(POS).isOf(Blocks.EMERALD_BLOCK)
                && hasGear(first.state.world, "alpha") && hasGear(second.state.world, "bravo"), 1500);
        ctx.waitTicks(15);
        var writers = new HashSet<>(spools());
        writers.removeAll(initialSpools);
        check(writers.size() == 2, "ALL has two independent native recording directories for two servers");
        ctx.runOnClient(mc -> check(!(mc.currentScreen instanceof ReplaySaveScreen), "Switching in ALL did not prompt"));
        check(files().equals(seen), "Switching in ALL did not save or segment recordings");
        ctx.runOnClient(mc -> manager.disconnect(first));
        prompt(ctx, "alpha");
        ctx.runOnClient(mc -> check(manager.selected() == second && second.isOpen() && !manager.sessions().contains(first),
                "Manual hidden disconnect only removed its owner"));
        SessionLifecycleTest.press(ctx, Text.translatable("multiserver.replay.save"));
        var one = nextArchive(ctx);
        requireMarkers(one, Set.of(ALL_A_LIVE, ALL_A_BACK));
        check(b.command("list").contains("1 of a max"), "Foreground login remains alive while saving hidden world");
        b.command("kick @a QA_PASSIVE_KICK");
        ctx.waitFor(mc -> manager.sessions().isEmpty(), 1200);
        var two = nextArchive(ctx);
        ctx.runOnClient(mc -> check(!(mc.currentScreen instanceof ReplaySaveScreen), "Passive kick autosaves without asking"));
        requireMarkers(two, Set.of(ALL_B));
        ctx.setScreen(TitleScreen::new);

        var discard = SessionLifecycleTest.connect(ctx, "discard", a.port);
        ctx.waitTicks(12);
        ctx.runOnClient(mc -> manager.disconnect(discard));
        prompt(ctx, "discard");
        SessionLifecycleTest.press(ctx, Text.translatable("multiserver.replay.discard"));
        ctx.waitTicks(20);
        check(files().equals(seen), "Explicit discard creates no archive");
        ctx.setScreen(TitleScreen::new);
        return one.path;
    }

    private void foreground(ClientGameTestContext ctx, SessionManager manager, LocalTestServer a, LocalTestServer b) throws IOException {
        ctx.runOnClient(mc -> manager.setRecordingMode(RecordingMode.FOREGROUND));
        var first = SessionLifecycleTest.connect(ctx, "alpha", a.port);
        marker(a, F_A1);
        ctx.waitTicks(20);
        var second = SessionLifecycleTest.connect(ctx, "bravo", b.port);
        var initial = nextArchive(ctx);
        requireMarkers(initial, Set.of(F_A1));
        check(initial.name.contains("alpha - part 1"), "Initial foreground part identifies its session in Flashback");
        long aLogins = a.loginCount();
        marker(a, F_HIDDEN_A); marker(b, F_B);
        ctx.waitTicks(20);
        ctx.runOnClient(mc -> manager.activate(first));
        ctx.waitTicks(10);
        requireMarkers(nextArchive(ctx), Set.of(F_B));
        check(a.loginCount() == aLogins, "Returning to the same session did not reconnect it");
        marker(b, F_HIDDEN_B); marker(a, F_A2);
        ctx.waitTicks(20);
        ctx.runOnClient(mc -> manager.disconnect(second));
        ctx.waitTicks(10);
        ctx.runOnClient(mc -> check(!(mc.currentScreen instanceof ReplaySaveScreen) && manager.selected() == first,
                "Hidden FOREGROUND slot does not ask to save"));
        check(files().equals(seen), "Nothing recorded for the hidden slot");
        ctx.runOnClient(mc -> manager.disconnect(first));
        var resumed = nextArchive(ctx);
        requireMarkers(resumed, Set.of(F_A2));
        check(resumed.name.contains("alpha - part 2"), "Returning to the same live slot automatically labels part 2");
        ctx.runOnClient(mc -> check(!(mc.currentScreen instanceof ReplaySaveScreen), "Foreground segment saved automatically"));
        ctx.setScreen(TitleScreen::new);
    }

    private void off(ClientGameTestContext ctx, SessionManager manager, LocalTestServer a, LocalTestServer b) throws IOException {
        ctx.runOnClient(mc -> manager.setRecordingMode(RecordingMode.OFF));
        var previousSpools = spools();
        var first = SessionLifecycleTest.connect(ctx, "alpha", a.port);
        var second = SessionLifecycleTest.connect(ctx, "bravo", b.port);
        ctx.runOnClient(mc -> manager.activate(first));
        ctx.waitTicks(15);
        check(previousSpools.containsAll(spools()), "OFF does not start native writer spools, even while connected");
        ctx.runOnClient(mc -> manager.disconnect(second));
        ctx.waitTicks(10);
        ctx.runOnClient(mc -> {
            check(!(mc.currentScreen instanceof ReplaySaveScreen), "No hidden disconnect prompt in OFF");
            manager.disconnect(first);
        });
        ctx.waitTicks(30);
        ctx.runOnClient(mc -> check(!(mc.currentScreen instanceof ReplaySaveScreen) && manager.sessions().isEmpty(),
                "No final disconnect prompt in OFF"));
        check(files().equals(seen), "OFF mode creates no archive");
        ctx.setScreen(TitleScreen::new);
    }

    private void playback(ClientGameTestContext ctx, SessionManager manager, Path archive) throws IOException {
        // Restore ALL so recursively recording the integrated replay would not be masked by OFF.
        var previousSpools = spools();
        ctx.runOnClient(mc -> {
            manager.setRecordingMode(RecordingMode.ALL);
            // Fabric defers startIntegratedServer when inside a runOnClient task; that drops
            // Flashback's ThreadLocal factory and would quietly start an ordinary world instead.
            var once = new AtomicReference<>(archive);
            ClientTickEvents.END_CLIENT_TICK.register(ignored -> {
                Path target = once.getAndSet(null);
                if (target != null) nativeCall("openReplayWorld", new Class<?>[]{Path.class}, target);
            });
        });
        ctx.waitFor(mc -> mc.getServer() != null && mc.world != null && mc.player != null, 1200);
        ctx.runOnClient(mc -> {
            try {
                var server = mc.getServer();
                check(server.getClass().getName().equals("com.moulberry.flashback.playback.ReplayServer"),
                        "Expected native ReplayServer; actual playback server: " + server.getClass().getName());
                int total = (int) server.getClass().getMethod("getTotalReplayTicks").invoke(server);
                server.getClass().getMethod("goToReplayTick", int.class).invoke(server, Math.max(0, total - 1));
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        });
        try {
            ctx.waitFor(mc -> {
                if (mc.world == null || mc.getServer() == null || !mc.world.getBlockState(POS).isOf(Blocks.DIAMOND_BLOCK)
                        || !hasGear(mc.world, "alpha")) return false;
                var pov = mc.world.getEntityById(replayInt(mc, "getLocalPlayerId"));
                return pov != null && pov.getX() > 1 && pov.getX() < 4
                        && Math.abs(MathHelper.wrapDegrees(pov.getYaw() - 37f)) < 7;
            }, 600);
        } catch (AssertionError timeout) {
            String state = ctx.computeOnClient(mc -> {
                if (mc.getServer() == null || mc.world == null) return "replay world gone";
                var pov = mc.world.getEntityById(replayInt(mc, "getLocalPlayerId"));
                return "tick " + replayInt(mc, "getReplayTick") + '/' + replayInt(mc, "getTotalReplayTicks")
                        + ", block=" + mc.world.getBlockState(POS) + ", alpha gear=" + hasGear(mc.world, "alpha")
                        + ", original player=" + (pov == null ? "absent" : "x=" + pov.getX() + ", yaw=" + pov.getYaw());
            });
            throw new AssertionError("Native replay did not recover the hidden owner's state: " + state, timeout);
        }
        ctx.runOnClient(mc -> {
            check(mc.getServer() != null, "Native replay recovered the hidden owner's block, exclusive enchantment, position and yaw");
            try {
                check(!mc.getServer().getClass().getField("failedToLoadRegistryDataWarning").getBoolean(mc.getServer()),
                        "No registry-load warning in real playback");
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        });
        check(files().equals(seen), "Opening the replay made no new archive");
        check(previousSpools.containsAll(spools()), "No recursive native recording spool was opened by playback");
        // Release the replay viewer normally and let the integrated server leave Fabric's tick phaser.
        // Merely closing its screen (or just waiting for isStopping) leaves a live server at suite teardown.
        var replayServer = ctx.computeOnClient(MinecraftClient::getServer);
        ctx.runOnClient(mc -> mc.disconnect(Text.translatable("multiplayer.disconnect.generic")));
        ctx.waitFor(mc -> mc.world == null && mc.getServer() == null && !replayServer.getThread().isAlive(), 1200);
        ctx.runOnClient(mc -> check(!(mc.currentScreen instanceof ReplaySaveScreen), "Leaving replay did not prompt to save itself"));
        ctx.setScreen(TitleScreen::new);
        check(files().equals(seen), "Leaving replay did not save a recursive archive");
    }

    private static int replayInt(MinecraftClient client, String method) {
        try { return (int) client.getServer().getClass().getMethod(method).invoke(client.getServer()); }
        catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static Object nativeCall(String name) { return nativeCall(name, new Class<?>[0]); }
    private static Object nativeCall(String name, Class<?>[] params, Object... args) {
        try {
            return Class.forName("com.moulberry.flashback.Flashback").getMethod(name, params).invoke(null, args);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static void marker(LocalTestServer server, String value) {
        server.command("title @a title {\"text\":\"" + value + "\"}");
    }

    // Give the same equipment slot a dynamic registry value absent on the other server.
    // Recording a hidden A packet using B's registry is exactly the case a vanilla-only fixture misses.
    private static LocalTestServer withRegistry(Path root, String name) throws IOException {
        Path pack = root.resolve(name).resolve("world/datapacks/qa-exclusive-registry");
        Path enchantment = pack.resolve("data/msqa/enchantment/" + name + "_only.json");
        Files.createDirectories(enchantment.getParent());
        Files.writeString(pack.resolve("pack.mcmeta"), "{\"pack\":{\"description\":\"session registry fixture\",\"min_format\":[94,1],\"max_format\":[94,1]}}");
        try (var vanilla = FlashbackSessionsTest.class.getResourceAsStream("/data/minecraft/enchantment/smite.json")) {
            if (vanilla == null) throw new IOException("Missing vanilla enchantment fixture");
            Files.copy(vanilla, enchantment);
        }
        return new LocalTestServer(root, name, null, Map.of("initial-enabled-packs", "vanilla,file/qa-exclusive-registry"));
    }

    private static void fixtureGear(LocalTestServer server, String name) {
        server.command("summon minecraft:armor_stand 3 -57 3 {Tags:[\"msqa_holder\"],NoGravity:1b}");
        String result = server.command("item replace entity @e[type=minecraft:armor_stand,tag=msqa_holder,limit=1] weapon.mainhand with "
                + "minecraft:diamond_sword[minecraft:enchantments={\"msqa:" + name + "_only\":1}]");
        String entityData = server.command("data get entity @e[type=minecraft:armor_stand,tag=msqa_holder,limit=1]");
        check(entityData.contains("msqa:" + name + "_only"), "Fixture exposes " + name + " exclusive enchantment: " + result);
    }

    private static boolean hasGear(ClientWorld world, String name) {
        var key = RegistryKey.of(RegistryKeys.ENCHANTMENT, Identifier.of("msqa", name + "_only"));
        for (var entity : world.getEntities()) {
            if (entity instanceof ArmorStandEntity stand && stand.getMainHandStack().getEnchantments().getEnchantments().stream()
                    .anyMatch(entry -> entry.matchesKey(key))) return true;
        }
        return false;
    }

    private static void prompt(ClientGameTestContext ctx, String server) {
        ctx.waitFor(mc -> mc.currentScreen instanceof ReplaySaveScreen, 2000);
        ctx.runOnClient(mc -> check(mc.currentScreen.getTitle().getString().contains(server), "Save prompt identifies " + server));
    }

    private Set<Path> files() throws IOException {
        if (!Files.isDirectory(replays)) return Set.of();
        try (var stream = Files.walk(replays)) {
            return Set.copyOf(stream.filter(Files::isRegularFile).filter(p -> p.getFileName().toString().endsWith(".zip")).toList());
        }
    }

    private Set<Path> spools() throws IOException {
        Path directory = replays.getParent().resolve("temp/recording");
        if (!Files.isDirectory(directory)) return Set.of();
        try (var stream = Files.list(directory)) {
            return Set.copyOf(stream.filter(Files::isDirectory).toList());
        }
    }

    private FlashbackReplayProbe nextArchive(ClientGameTestContext ctx) throws IOException {
        for (int i = 0; i < 2400; i++) {
            var added = new HashSet<>(files());
            added.removeAll(seen);
            if (!added.isEmpty()) {
                check(added.size() == 1, "A single transition creates exactly one new archive: " + added);
                Path p = added.iterator().next();
                // The writer may not yet have produced the ZIP central directory.
                boolean finished;
                try (var zip = new ZipFile(p.toFile())) { finished = zip.getEntry("metadata.json") != null; }
                catch (IOException pending) { finished = false; }
                if (finished) {
                    var probe = new FlashbackReplayProbe(p, MARKERS);
                    seen.add(p);
                    verified.add(p);
                    return probe;
                }
            }
            ctx.waitTick();
        }
        throw new AssertionError("Timed out waiting for complete Flashback archive under " + replays);
    }

    private static void requireMarkers(FlashbackReplayProbe replay, Set<String> expected) {
        check(replay.liveMarkers.equals(expected) && replay.packetMarkers.equals(expected),
                "Exact owner/time-window packet markers in " + replay.path.getFileName() + ": " + replay.liveMarkers
                        + " (including snapshots " + replay.packetMarkers + "; expected " + expected + ")");
    }

    private static void check(boolean ok, String text) {
        if (!ok) throw new AssertionError(text);
        MultiServerClient.LOGGER.info("PASS: {}", text);
    }
}
