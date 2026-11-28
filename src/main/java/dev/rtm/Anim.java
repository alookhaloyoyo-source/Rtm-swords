package dev.rtm;

import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Weapon animations. A floating copy of the weapon (an item display) swings, spins or stabs around the player.
 * Everyone nearby can see it, and it uses the weapon's own texture when the resource pack is installed.
 */
public final class Anim {
    private Anim() {}

    /** Where one animated item is. right/fwd/up are in blocks from the player's feet, relative to where they face. */
    public static final class Frame {
        public double right, fwd, up = 1.0, scale = 1.0, yaw, pitch, roll;
    }

    /** Fills in the frame for progress t (0 to 1). */
    public interface Pose {
        void at(double t, Frame f);
    }

    private static final Map<String, Long> LAST = new HashMap<>();

    /** Simple per-player throttle so rapid hits do not spawn dozens of displays. */
    public static boolean ready(Player p, String key, long ms) {
        String k = p.getUniqueId() + key;
        long now = System.currentTimeMillis();
        if (LAST.getOrDefault(k, 0L) > now) return false;
        LAST.put(k, now + ms);
        return true;
    }

    private static double ease(double t) {
        return t * t * (3 - 2 * t);
    }

    /** Plays one display per pose for the given number of ticks. */

    public static Runnable play(Player p, ItemStack item, int ticks, Pose... poses) {
        try {
            return playUnsafe(p, item, ticks, poses);
        } catch (Exception ex) {
            RtmSwords.get().getLogger().warning("Animation failed (ignored): " + ex);
            return () -> { };
        }
    }

    private static Runnable playUnsafe(Player p, ItemStack item, int ticks, Pose... poses) {
        if (item == null || item.getType().isAir() || poses.length == 0) return () -> { };
        final List<ItemDisplay> ds = new ArrayList<>();
        Location base = p.getLocation().clone();
        base.setPitch(0);
        for (int i = 0; i < poses.length; i++) {
            ItemDisplay d = p.getWorld().spawn(base, ItemDisplay.class);
            d.setItemStack(item.clone());
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setPersistent(false);
            d.setTeleportDuration(1);
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(1);
            d.setBrightness(new Display.Brightness(15, 15));
            ds.add(d);
        }
        final BukkitRunnable task = new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                t++;
                if (!p.isOnline() || p.isDead() || t > ticks) {
                    for (ItemDisplay d : ds) d.remove();
                    cancel();
                    return;
                }
                double prog = (double) t / ticks;
                Location l = p.getLocation().clone();
                l.setPitch(0);
                for (int i = 0; i < ds.size(); i++) {
                    ItemDisplay d = ds.get(i);
                    if (!d.isValid()) continue;
                    Frame f = new Frame();
                    poses[i].at(prog, f);
                    d.teleport(l);
                    Quaternionf q = new Quaternionf().rotateY((float) f.yaw).rotateX((float) f.pitch).rotateZ((float) f.roll);
                    d.setTransformation(new Transformation(
                            new Vector3f((float) -f.right, (float) f.up, (float) f.fwd), q,
                            new Vector3f((float) f.scale, (float) f.scale, (float) f.scale), new Quaternionf()));
                }
            }
        };
        task.runTaskTimer(RtmSwords.get(), 0L, 1L);
        return () -> {
            for (ItemDisplay d : ds) d.remove();
            try {
                task.cancel();
            } catch (IllegalStateException ignored) {
                // already finished
            }
        };
    }

    // ------------------------------------------------------------------ the animations

    /** Sweeping slash across the front of the player (katana, vampire blade, scythe, whip). */
    public static void arcSlash(Player p, ItemStack item, int ticks, double fromDeg, double toDeg, double radius, double scale) {
        play(p, item, ticks, (t, f) -> {
            double a = Math.toRadians(fromDeg + (toDeg - fromDeg) * ease(t));
            f.right = Math.sin(a) * radius;
            f.fwd = Math.cos(a) * radius;
            f.up = 1.15;
            f.yaw = -a;
            f.roll = Math.toRadians(-45 + 100 * t);
            f.scale = scale;
        });
    }

    /** Raised overhead, then slammed down in front (hammer, mace). */
    public static void overhead(Player p, ItemStack item, int ticks, double scale) {
        play(p, item, ticks, (t, f) -> {
            if (t < 0.45) {
                double k = t / 0.45;
                f.up = 1.0 + 1.5 * k;
                f.fwd = 0.3 + 0.2 * k;
                f.pitch = Math.toRadians(-70 * k);
            } else {
                double k = (t - 0.45) / 0.55;
                k = k * k;
                f.up = 2.5 - 2.1 * k;
                f.fwd = 0.5 + 1.8 * k;
                f.pitch = Math.toRadians(-70 + 150 * k);
            }
            f.roll = Math.toRadians(-45);
            f.scale = scale;
        });
    }

    /** Stabs forward and pulls back (spear, earth hands). */
    public static void thrust(Player p, ItemStack item, int ticks, double scale) {
        play(p, item, ticks, (t, f) -> {
            double k = t < 0.4 ? t / 0.4 : 1 - (t - 0.4) / 0.6;
            f.fwd = 0.4 + 2.6 * k;
            f.up = 1.1;
            f.roll = Math.toRadians(-45);
            f.pitch = Math.toRadians(90);
            f.scale = scale;
        });
    }

    /** A big fist-shaped item punches forward (Cannon Gauntlet). */
    public static void punch(Player p, ItemStack item) {
        play(p, item, 8, (t, f) -> {
            double k = t < 0.4 ? t / 0.4 : 1 - (t - 0.4) / 0.6;
            f.fwd = 0.5 + 2.1 * k;
            f.up = 1.1;
            f.scale = 1.4 + 1.2 * k;
            f.roll = Math.toRadians(-20);
        });
    }

    /** The item circles the player (spell casts, element switch, blood surge). */
    public static void orbit(Player p, ItemStack item, int ticks, double radius, double scale) {
        play(p, item, ticks, (t, f) -> {
            double a = t * 2 * Math.PI;
            f.right = Math.sin(a) * radius;
            f.fwd = Math.cos(a) * radius;
            f.up = 1.1 + 0.3 * Math.sin(a * 2);
            f.yaw = -a;
            f.roll = a;
            f.scale = scale;
        });
    }

    /** The item floats up above the player while spinning, then vanishes (Mana Crystal, Mana Potion). */
    public static void rise(Player p, ItemStack item) {
        play(p, item, 14, (t, f) -> {
            f.fwd = 0.4 * (1 - t);
            f.up = 1.0 + 1.5 * t;
            f.yaw = t * Math.PI * 6;
            f.scale = t < 0.8 ? 0.8 + 0.7 * t : 1.4 * (1 - (t - 0.8) / 0.2) + 0.05;
        });
    }

    /** The weapon hovers above the player's head and spins (Gravity Hammer charge-up). Returns a stopper. */
    public static Runnable hover(Player p, ItemStack item, int ticks, double scale) {
        return play(p, item, ticks, (t, f) -> {
            f.fwd = 0.2;
            f.up = 2.3 + 0.1 * Math.sin(t * ticks * 0.4);
            f.yaw = t * ticks * 0.3;
            f.pitch = Math.toRadians(-30);
            f.roll = Math.toRadians(-45);
            f.scale = scale + 0.15 * Math.sin(t * ticks * 0.5);
        });
    }

    /** Normal melee swing for every weapon that does not already have its own hit animation. */
    public static void melee(Player p, ItemStack item, Items.Kind k) {
        if (k == null || !ready(p, "melee", 250)) return;
        switch (k) {
            case SWORD, AXE, SCYTHE, TOOL -> arcSlash(p, item, 4, -65, 65, 1.5, 1.0);
            case SPEAR -> thrust(p, item, 5, 1.2);
            case MACE, HAMMER -> overhead(p, item, 6, 1.3);
            case GAUNTLET -> punch(p, item);
            default -> { }
        }
    }

    private static Pose dagger(double phase, int side) {
        return (t, f) -> {
            if (t < 0.7) {
                // spin around the player
                double ang = phase + t / 0.7 * Math.PI * 4;
                f.right = Math.sin(ang) * 1.1;
                f.fwd = Math.cos(ang) * 1.1;
                f.up = 1.0 + 0.2 * Math.sin(ang * 2);
                f.yaw = -ang;
                f.roll = ang;
                f.scale = 0.8;
            } else {
                // X-slash across the front
                double k = (t - 0.7) / 0.3;
                f.right = side * (0.9 - 1.8 * k);
                f.fwd = 1.4 + 0.8 * k;
                f.up = 1.5 - 0.7 * k;
                f.roll = Math.toRadians(side * (-45 + 100 * k));
                f.scale = 1.1;
            }
        };
    }

    /** Shadow Daggers: two blades whirl around you, then cross in an X slash. */
    public static void daggerFlurry(Player p, ItemStack item) {
        play(p, item, 12, dagger(0, 1), dagger(Math.PI, -1));
    }
}
