package dev.rtm;

import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Boss;
import org.bukkit.entity.ElderGuardian;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Warden;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;

/** Small helpers: sounds, particles, targeting, damage. */
public final class Fx {
    private Fx() {}

    /** True while the plugin itself is dealing damage, so listeners ignore it (prevents loops). */
    public static boolean internal = false;

    /** Plays a sound by key (e.g. "entity.generic.explode"). Using keys avoids enum renames between versions. */
    public static void sound(Location l, String key, float vol, float pitch) {
        l.getWorld().playSound(l, "minecraft:" + key, SoundCategory.PLAYERS, vol, pitch);
    }

    public static void puff(Location l, Particle p, int n, double spread) {
        l.getWorld().spawnParticle(p, l, n, spread, spread, spread, 0.02);
    }

    public static void dust(Location l, int r, int g, int b, float size, int n, double spread) {
        l.getWorld().spawnParticle(Particle.DUST, l, n, spread, spread, spread, 0,
                new Particle.DustOptions(Color.fromRGB(r, g, b), size));
    }

    public static void line(Location a, Location b, int r, int g, int bl) {
        Vector d = b.toVector().subtract(a.toVector());
        double len = d.length();
        if (len < 0.1) return;
        d.normalize().multiply(0.5);
        Location c = a.clone();
        for (double t = 0; t < len; t += 0.5) {
            dust(c, r, g, bl, 1.0f, 1, 0);
            c.add(d);
        }
    }

    public static void ring(Location c, double radius, int points, int r, int g, int b) {
        for (int i = 0; i < points; i++) {
            double a = 2 * Math.PI * i / points;
            dust(c.clone().add(Math.cos(a) * radius, 0, Math.sin(a) * radius), r, g, b, 1.3f, 1, 0);
        }
    }

    /** Damage that credits the source player and ignores invulnerability frames. */
    public static void hurt(LivingEntity t, double dmg, Player src) {
        internal = true;
        try {
            t.setNoDamageTicks(0);
            if (src != null) t.damage(dmg, src); else t.damage(dmg);
        } finally {
            internal = false;
        }
    }

    public static List<LivingEntity> near(Location c, double r, Entity exclude) {
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity le : c.getWorld().getNearbyLivingEntities(c, r)) {
            if (le.equals(exclude) || le instanceof ArmorStand) continue;
            if (le instanceof Tameable t && t.isTamed()) continue;
            if (le instanceof Player pl && pl.getGameMode() == GameMode.SPECTATOR) continue;
            if (le.getLocation().distanceSquared(c) > r * r) continue;
            out.add(le);
        }
        return out;
    }

    /** The living entity the player is looking at, or null. */
    public static LivingEntity target(Player p, double range) {
        Location eye = p.getEyeLocation();
        RayTraceResult r = p.getWorld().rayTraceEntities(eye, eye.getDirection(), range, 0.6,
                e -> e instanceof LivingEntity && !e.equals(p) && !(e instanceof ArmorStand));
        if (r != null && r.getHitEntity() instanceof LivingEntity le) return le;
        return null;
    }

    public static boolean isBoss(Entity e) {
        return e instanceof Boss || e instanceof Warden || e instanceof ElderGuardian;
    }

    public static boolean isNight(World w) {
        return w.getEnvironment() == World.Environment.NORMAL && w.getTime() >= 13000 && w.getTime() < 23000;
    }

    public static void give(Player p, ItemStack s) {
        for (ItemStack left : p.getInventory().addItem(s).values()) {
            p.getWorld().dropItemNaturally(p.getLocation(), left);
        }
    }
}
