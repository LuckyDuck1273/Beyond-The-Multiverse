package com.plaguegiver132.btm.vfx;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

import com.plaguegiver132.btm.power.PowerCredit;

import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Runs server actions later, on the server thread at the end of a server tick: telegraphed impacts (meteor), lingering
 * areas (flame trail), effects that grow over several ticks (inferno ring). Forgotten when the server stops; nothing is saved.
 */
public final class Scheduler {
    private record Task(long at, Runnable action) {}

    private static final List<Task> TASKS = new ArrayList<>();

    private Scheduler() {}

    /** Runs {@code action} {@code delay} ticks from now (at least 1), crediting the power whose ability scheduled it. */
    public static void later(int delay, Runnable action) {
        TASKS.add(new Task(ServerLifecycleHooks.getCurrentServer().getTickCount() + Math.max(1, delay), PowerCredit.wrap(action)));
    }

    /** Calls {@code step} with 0, 1 ... {@code times - 1}: step 0 right away, then one every {@code interval} ticks. */
    public static void repeat(int interval, int times, IntConsumer step) {
        if (times <= 0) return;
        step.accept(0);
        for (int i = 1; i < times; i++) {
            int n = i;
            later(i * Math.max(1, interval), () -> step.accept(n));
        }
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        long now = event.getServer().getTickCount();
        List<Task> due = new ArrayList<>();
        TASKS.removeIf(t -> t.at <= now && due.add(t));
        for (Task task : due) task.action.run(); // may schedule more: those go into TASKS for a later tick
    }

    public static void onServerStopped(ServerStoppedEvent event) {
        TASKS.clear();
    }
}
