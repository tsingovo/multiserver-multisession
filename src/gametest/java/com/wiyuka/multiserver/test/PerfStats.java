package com.wiyuka.multiserver.test;

import com.wiyuka.multiserver.MultiServerClient;
import com.wiyuka.multiserver.session.ServerSession;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public final class PerfStats {
    private static final List<Long> tickNanos = new ArrayList<>();
    private static boolean recording;
    private static long tickStart;
    private static long backgroundNanos;
    private static long backgroundSpike;
    private static long phaseStart;

    private PerfStats() {}

    public static void session(ServerSession session, long nanos) {
        if (!recording || session == MultiServerClient.manager().selected()) return;
        backgroundNanos += nanos;
        backgroundSpike = Math.max(backgroundSpike, nanos);
    }

    static void tickStarted() {
        tickStart = System.nanoTime();
    }

    static void tickEnded() {
        if (recording && tickStart != 0) tickNanos.add(System.nanoTime() - tickStart);
    }

    static void begin() {
        tickNanos.clear();
        backgroundNanos = 0;
        backgroundSpike = 0;
        phaseStart = System.nanoTime();
        recording = true;
    }

    static String end() {
        recording = false;
        double seconds = (System.nanoTime() - phaseStart) / 1e9;
        List<Long> sorted = new ArrayList<>(tickNanos);
        Collections.sort(sorted);
        int ticks = sorted.size();
        double average = sorted.stream().mapToLong(Long::longValue).average().orElse(0) / 1e6;
        double p99 = ticks == 0 ? 0 : sorted.get(Math.min(ticks - 1, (int) (ticks * 0.99))) / 1e6;
        double max = ticks == 0 ? 0 : sorted.getLast() / 1e6;
        return String.format(Locale.ROOT,
                "%d ticks in %.1fs | client tick avg %.2fms p99 %.2fms max %.2fms | background %.1fms/s (%.2f%% of main thread), spike %.2fms",
                ticks, seconds, average, p99, max, backgroundNanos / 1e6 / seconds,
                backgroundNanos / 1e9 / seconds * 100, backgroundSpike / 1e6);
    }
}
