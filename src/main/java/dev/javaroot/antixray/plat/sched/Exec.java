package dev.javaroot.antixray.plat.sched;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

public final class Exec {

    private static final boolean FOLIA = detectFolia();

    private final Plugin plug;

    public Exec(Plugin plug) {
        this.plug = plug;
    }

    public static boolean isFolia() {
        return FOLIA;
    }

    private static boolean detectFolia() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        }
    }

    public void runEntity(Entity ent, Runnable task) {
        runEntity(ent, task, null);
    }

    public void runEntity(Entity ent, Runnable task, Runnable retired) {
        if (!plug.isEnabled()) {
            if (retired != null) retired.run();
            return;
        }
        try {
            ent.getScheduler().run(plug, t -> task.run(), retired);
        } catch (RejectedExecutionException | IllegalStateException ex) {
            if (retired != null) retired.run();
        }
    }

    public void runEntityDelayed(Entity ent, Runnable task, long delayTicks) {
        if (!plug.isEnabled()) return;
        try {
            ent.getScheduler().runDelayed(plug, t -> task.run(), null, delayTicks);
        } catch (RejectedExecutionException | IllegalStateException ignored) {
        }
    }

    public void runRegion(Location loc, Runnable task) {
        if (!plug.isEnabled()) return;
        try {
            Bukkit.getRegionScheduler().run(plug, loc, t -> task.run());
        } catch (RejectedExecutionException | IllegalStateException ignored) {
        }
    }

    public void runRegion(World w, int cx, int cz, Runnable task) {
        if (!plug.isEnabled()) return;
        try {
            Bukkit.getRegionScheduler().run(plug, w, cx, cz, t -> task.run());
        } catch (RejectedExecutionException | IllegalStateException ignored) {
        }
    }

    public void runRegionOwned(World w, int cx, int cz, Runnable task) {
        if (!plug.isEnabled() || w == null) return;
        if (Bukkit.isOwnedByCurrentRegion(w, cx, cz)) {
            task.run();
        } else {
            runRegion(w, cx, cz, task);
        }
    }

    public void runGlobal(Runnable task) {
        if (!plug.isEnabled()) return;
        try {
            Bukkit.getGlobalRegionScheduler().run(plug, t -> task.run());
        } catch (RejectedExecutionException | IllegalStateException ignored) {
        }
    }

    public void runForSnd(CommandSender snd, Runnable task) {
        if (snd instanceof Player p) {
            runEntity(p, task);
        } else {
            runGlobal(task);
        }
    }

    public void runAsync(Runnable task) {
        if (!plug.isEnabled()) return;
        try {
            Bukkit.getAsyncScheduler().runNow(plug, t -> task.run());
        } catch (RejectedExecutionException | IllegalStateException ignored) {
        }
    }

    public ScheduledTask runAsyncTimer(Runnable task, long delaySec, long periodSec) {
        if (!plug.isEnabled()) return null;
        return Bukkit.getAsyncScheduler().runAtFixedRate(plug, t -> {
            if (plug.isEnabled()) {
                task.run();
            }
        }, delaySec, periodSec, TimeUnit.SECONDS);
    }

    public void cancelAll() {
        Bukkit.getAsyncScheduler().cancelTasks(plug);
        Bukkit.getGlobalRegionScheduler().cancelTasks(plug);
    }
}
