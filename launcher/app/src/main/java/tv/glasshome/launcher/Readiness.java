package tv.glasshome.launcher;

import android.os.Handler;
import android.os.SystemClock;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executor;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tells how ready the TV is to be used: still waking up after power-on, stretching, or wide awake.
 *
 * It reads the system's 1-minute load average every 10 s while Home is on screen. Apps may not read
 * {@code /proc/loadavg} on Android 9 (SELinux), but the {@code uptime} command gets it from the sysinfo() system
 * call, which apps may use.
 *
 * Cut-offs come from a recorded power-on of the Xiaomi MiTV-AXSO0 (1 GB RAM), 2026-12-03: load 18.8 at 3 min,
 * 11.6 at 4, 9.1 at 5, then 3 to 6 in ordinary use (6.4 while the owner said it felt smooth, with memory being
 * swapped). On a 1 GB TV load stays fairly high in normal use because tasks waiting on memory count too, so only
 * the boot rush is "busy".
 *
 * Tried and dropped: how long our own main thread waits for a CPU turn. Android gives the Home screen's thread top
 * priority, so it stayed low (0.18 ms per turn) even at load 18.8.
 *
 * The level moves towards "awake" only after three calm readings in a row (30 s) and back after two busy ones,
 * one step at a time, so a single spike doesn't make it flicker. Coming back to Home after more than a minute
 * in an app, the first reading counts straight away, so a stale mood never lingers.
 */
final class Readiness {

    static final int WAKING = 0, STRETCHING = 1, AWAKE = 2;

    /** 1-minute load at or above which the TV counts as waking up / stretching. */
    static final float WAKING_LOAD = 10f, STRETCHING_LOAD = 7.5f;
    private static final int UP_SAMPLES = 3, DOWN_SAMPLES = 2;
    private static final long SAMPLE_MS = 10_000;
    private static final Pattern LOAD = Pattern.compile("load average:\\s*([0-9]+(?:\\.[0-9]+)?)");

    interface Listener {
        void onLevel(int level);
    }

    private final Handler ui;
    private final Executor io;
    private final Listener listener;
    private boolean running;
    private int level = -1, streakLevel = -1, streak;
    /** True when the next reading should be taken as it is, without stepping (Home was away a while). */
    private boolean fresh;
    private long stoppedAt;

    Readiness(Handler ui, Executor io, Listener listener) {
        this.ui = ui;
        this.io = io;
        this.listener = listener;
    }

    /** Starts sampling (Home came to the front); the first reading is taken straight away. */
    void start() {
        if (running) return;
        running = true;
        // Back after more than a minute in an app: what we last showed may be stale, so trust the next reading.
        if (level >= 0 && SystemClock.elapsedRealtime() - stoppedAt > 60_000) fresh = true;
        ui.post(sample);
    }

    /** Stops sampling (Home left the screen). The level is kept for when Home comes back. */
    void stop() {
        running = false;
        stoppedAt = SystemClock.elapsedRealtime();
        ui.removeCallbacks(sample);
    }

    private final Runnable sample = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            io.execute(() -> {
                float load = readLoad();
                if (load >= 0) ui.post(() -> apply(classify(load)));
            });
            ui.postDelayed(this, SAMPLE_MS);
        }
    };

    static int classify(float load) {
        if (load >= WAKING_LOAD) return WAKING;
        if (load >= STRETCHING_LOAD) return STRETCHING;
        return AWAKE;
    }

    private void apply(int raw) {
        if (!running) return;
        if (level < 0 || fresh) {
            fresh = false;
            if (raw != level) setLevel(raw); // first reading, or back from an app: take it as it is
            return;
        }
        if (raw == level) {
            streak = 0;
            return;
        }
        // One step at a time keeps the story "waking → stretching → awake", never a jump.
        int next = raw > level ? level + 1 : level - 1;
        streak = next == streakLevel ? streak + 1 : 1;
        streakLevel = next;
        if (streak >= (raw > level ? UP_SAMPLES : DOWN_SAMPLES)) setLevel(next);
    }

    private void setLevel(int l) {
        level = l;
        streak = 0;
        streakLevel = -1;
        listener.onLevel(l);
    }

    /** The 1-minute load average from {@code uptime}, or -1 if it can't be read. Runs off the main thread. */
    private static float readLoad() {
        Process p = null;
        try {
            p = new ProcessBuilder("uptime").redirectErrorStream(true).start();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8));
            for (String line; (line = r.readLine()) != null; ) {
                Matcher m = LOAD.matcher(line);
                if (m.find()) return Float.parseFloat(m.group(1));
            }
        } catch (Exception ignored) {
        } finally {
            if (p != null) p.destroy();
        }
        return -1;
    }
}
