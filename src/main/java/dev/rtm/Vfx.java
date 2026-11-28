package dev.rtm;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.concurrent.ThreadLocalRandom;

/** Reusable visual effects shared by all abilities and spells. */
public final class Vfx {
    private Vfx() {}

    private static RtmSwords pl() {
        return RtmSwords.get();
    }

    // ------------------------------------------------------------------ colours

    public static int[] elementRgb(Items.Element e) {
        return switch (e) {
            case FIRE -> new int[]{255, 90, 30};
            case ICE -> new int[]{90, 200, 255};
            case LIGHTNING -> new int[]{255, 235, 60};
            case EARTH -> new int[]{170, 120, 60};
        };
    }

    public static int[] spellRgb(Spells.Spell s) {
        return switch (s) {
            case PREDATOR -> new int[]{60, 255, 160};
            case GREAT_SAGE -> new int[]{255, 220, 90};
            case WATER_BLADE -> new int[]{60, 140, 255};
            case STICKY_THREAD -> new int[]{240, 240, 240};
            case BLACK_LIGHTNING -> new int[]{170, 80, 255};
            case MAGIC_SENSE -> new int[]{120, 255, 255};
            case SLIME_FORM -> new int[]{80, 170, 255};
            case BLACK_FLAME -> new int[]{60, 40, 90};
            case GRAVITY_COLLAPSE -> new int[]{60, 10, 100};
            case MANA_CANNON -> new int[]{90, 170, 255};
            case BLINK -> new int[]{170, 90, 255};
            case MEND -> new int[]{90, 255, 120};
            case MANA_SHIELD -> new int[]{70, 130, 255};
            case ARCANE_BOLT -> new int[]{120, 170, 255};
        };
    }

    // ------------------------------------------------------------------ gravity (dark purple / black, Fujitora style)

    /** Near-black purple cloud with violet flecks. */
    public static void gravityDust(Location l, int n, double spread) {
        l.getWorld().spawnParticle(Particle.DUST, l, n, spread, spread, spread, 0,
                new Particle.DustOptions(Color.fromRGB(18, 0, 28), 1.8f));
        l.getWorld().spawnParticle(Particle.DUST, l, Math.max(1, n / 2), spread, spread, spread, 0,
                new Particle.DustOptions(Color.fromRGB(85, 20, 140), 1.2f));
    }

    /** Dark gravity spheres falling from the sky like meteors. */
    public static void meteors(Location c, double radius, int count) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < count; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            double d = rnd.nextDouble() * radius;
            final Location ground = c.clone().add(Math.cos(a) * d, 0, Math.sin(a) * d);
            final Location pos = ground.clone().add(0, 10 + rnd.nextDouble() * 4, 0);
            new BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    pos.subtract(0, 1.4, 0);
                    sphere(pos, 0.9, 22, 20, 0, 35);
                    sphere(pos, 0.5, 12, 80, 20, 130);
                    gravityDust(pos, 4, 0.3);
                    for (int j = 1; j <= 4; j++) gravityDust(pos.clone().add(0, j * 0.8, 0), 2, 0.2);
                    Fx.puff(pos, Particle.SQUID_INK, 2, 0.2);
                    if (pos.getY() <= ground.getY() || ++t > 20) {
                        cancel();
                        shockwave(ground, 0.2, 2.2, 5, 40, 5, 70);
                        debris(ground, 1.5, 18);
                        cracks(ground, 2.5);
                        Fx.puff(ground, Particle.EXPLOSION, 1, 0.1);
                        Fx.sound(ground, "entity.generic.explode", 0.4f, 0.6f);
                    }
                }
            }.runTaskTimer(pl(), rnd.nextInt(10), 1L);
        }
    }

    /** Impact effect for normal melee hits (weapons that already have their own hit effects are skipped). */
    public static void melee(Player p, org.bukkit.entity.LivingEntity victim, Items.Kind k) {
        if (k == null || !Anim.ready(p, "meleefx", 150)) return;
        Location c = victim.getLocation().add(0, victim.getHeight() * 0.6, 0);
        Location feet = victim.getLocation();
        switch (k) {
            case HAMMER -> {
                gravityDust(c, 24, 0.5);
                Fx.puff(c, Particle.SQUID_INK, 14, 0.4);
                Fx.puff(c, Particle.WITCH, 12, 0.5);
                sphere(c, 1.0, 20, 25, 0, 45);
                shockwave(feet, 0.2, 2.4, 5, 45, 8, 75);
                debris(feet, 1.5, 20);
                Fx.sound(c, "block.anvil.land", 0.6f, 0.6f);
            }
            case SWORD -> {
                slashArc(p, 2.3, 190, 130, 255);
                Fx.puff(c, Particle.END_ROD, 8, 0.3);
                Fx.puff(c, Particle.CRIT, 10, 0.4);
            }
            case SPEAR -> {
                Fx.line(p.getEyeLocation().subtract(0, 0.3, 0), c, 220, 220, 255);
                Fx.puff(c, Particle.CRIT, 15, 0.4);
                Fx.puff(c, Particle.CLOUD, 5, 0.2);
            }
            case MACE -> {
                shockwave(feet, 0.2, 2.0, 5, 210, 210, 220);
                debris(feet, 1.5, 25);
                Fx.puff(c, Particle.CLOUD, 10, 0.4);
            }
            case AXE -> {
                slashArc(p, 2.2, 255, 170, 40);
                Fx.puff(c, Particle.FLAME, 8, 0.3);
                Fx.puff(c, Particle.CRIT, 10, 0.4);
            }
            case SCYTHE -> {
                slashArc(p, 2.6, 200, 205, 220);
                Fx.puff(c, Particle.SOUL_FIRE_FLAME, 10, 0.3);
            }
            case GAUNTLET -> {
                Fx.puff(c, Particle.FLAME, 12, 0.3);
                Fx.puff(c, Particle.LARGE_SMOKE, 6, 0.3);
                shockwave(feet, 0.2, 1.6, 4, 255, 160, 50);
            }
            case TOOL -> Fx.puff(c, Particle.CRIT, 8, 0.3);
            case WAND -> {
                Fx.puff(c, Particle.ENCHANT, 15, 0.5);
                Fx.dust(c, 90, 170, 255, 1.2f, 10, 0.3);
            }
            default -> { }
        }
    }

    /** Jagged cracks spreading across the ground from a point. */
    public static void cracks(Location c, double radius) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        int n = 8;
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n + rnd.nextDouble() * 0.4;
            Location p = c.clone().add(0, 0.08, 0);
            double len = radius * (0.6 + rnd.nextDouble() * 0.4);
            for (double d = 0; d < len; d += 0.4) {
                a += (rnd.nextDouble() - 0.5) * 0.5;
                p.add(Math.cos(a) * 0.4, 0, Math.sin(a) * 0.4);
                Fx.dust(p, 8, 0, 14, 1.4f, 1, 0);
                if (rnd.nextInt(4) == 0) Fx.dust(p, 150, 60, 230, 0.8f, 1, 0);
            }
        }
    }

    /** Dark pillars shooting up in a ring. */
    public static void pillars(Location c, double radius, int count, double height, int r, int g, int b) {
        for (int i = 0; i < count; i++) {
            double a = 2 * Math.PI * i / count;
            Location base = c.clone().add(Math.cos(a) * radius, 0, Math.sin(a) * radius);
            for (double y = 0; y <= height; y += 0.35) {
                Fx.dust(base.clone().add(0, y, 0), r, g, b, 1.8f, 2, 0.12);
            }
            Fx.puff(base.clone().add(0, height, 0), Particle.SQUID_INK, 4, 0.2);
        }
    }

    /** Gravity pressing down: dark streaks falling onto a spot. Call every couple of ticks. */
    public static void pressure(Location base, double h, long now) {
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2 + now / 900.0;
            double y = h - (((now / 40) + i * 5) % 12) / 12.0 * h;
            Fx.dust(base.clone().add(Math.cos(a) * 0.8, y, Math.sin(a) * 0.8), 15, 0, 28, 1.6f, 1, 0.05);
        }
    }

    /** Black hole look: spinning flat and tilted rings, with streams of matter pulled in from each target. */
    public static void accretion(Location c, double radius, int t, java.util.List<? extends Entity> pulled) {
        double a0 = t * 0.35;
        double r = Math.max(1.0, radius * 0.9);
        double tilt = Math.toRadians(35);
        for (int i = 0; i < 36; i++) {
            double a = a0 + i * Math.PI * 2 / 36;
            Fx.dust(c.clone().add(Math.cos(a) * r, 0, Math.sin(a) * r), 60, 10, 110, 1.4f, 1, 0);
            Fx.dust(c.clone().add(Math.cos(a) * r * 0.8, Math.sin(a) * r * 0.8 * Math.sin(tilt), Math.sin(a) * r * 0.8 * Math.cos(tilt)),
                    110, 40, 190, 1.2f, 1, 0);
        }
        int shown = 0;
        for (Entity e : pulled) {
            if (!e.isValid()) continue;
            Fx.line(e.getLocation().add(0, 1, 0), c, 70, 10, 120);
            if (++shown >= 6) break;
        }
        Fx.puff(c, Particle.REVERSE_PORTAL, 10, 0.6);
    }

    /** A crescent of water that travels forward and leaves splashes (Water Blade). */
    public static void wave(Player p, int r, int g, int b, double range) {
        final Location eye = p.getEyeLocation().subtract(0, 0.4, 0);
        final Vector dir = p.getEyeLocation().getDirection().normalize();
        Vector rt = new Vector(-dir.getZ(), 0, dir.getX());
        if (rt.lengthSquared() < 1e-4) rt = new Vector(1, 0, 0);
        final Vector right = rt.normalize();
        new BukkitRunnable() {
            double d = 1;

            @Override
            public void run() {
                for (int s = 0; s < 2; s++) {
                    d += 1.25;
                    Location c = eye.clone().add(dir.clone().multiply(d));
                    if (!c.getBlock().isPassable() || d > range) {
                        cancel();
                        return;
                    }
                    for (double u = -1.8; u <= 1.8; u += 0.3) {
                        Location pt = c.clone().add(right.clone().multiply(u)).subtract(dir.clone().multiply(u * u * 0.22));
                        Fx.dust(pt, r, g, b, 1.6f, 1, 0);
                        if (Math.abs(u) < 0.2) Fx.puff(pt, Particle.SPLASH, 4, 0.2);
                    }
                }
            }
        }.runTaskTimer(pl(), 0L, 1L);
    }

    /** Glowing trail behind an arrow. */
    public static void arrowTrail(AbstractArrow a, int r, int g, int b) {
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!a.isValid() || a.isInBlock() || ++t > 100) {
                    cancel();
                    return;
                }
                Fx.dust(a.getLocation(), r, g, b, 1.2f, 2, 0.05);
                Fx.puff(a.getLocation(), Particle.SOUL, 1, 0.02);
            }
        }.runTaskTimer(pl(), 1L, 1L);
    }

    // ------------------------------------------------------------------ basic shapes

    public static void burst(Location l, Particle p, int n, double speed) {
        l.getWorld().spawnParticle(p, l, n, 0.3, 0.3, 0.3, speed);
    }

    /** Block-crumble particles from the ground under a location. */
    public static void debris(Location c, double radius, int n) {
        Block under = c.clone().subtract(0, 0.3, 0).getBlock();
        BlockData bd = under.getType().isAir() ? Material.STONE.createBlockData() : under.getBlockData();
        c.getWorld().spawnParticle(Particle.BLOCK, c, n, radius / 2, 0.1, radius / 2, 0.1, bd);
    }


    public static void column(Location base, double height, int r, int g, int b) {
        for (double y = 0; y <= height; y += 0.3) {
            double a = y * 4;
            Fx.dust(base.clone().add(Math.cos(a) * 0.35, y, Math.sin(a) * 0.35), r, g, b, 1.5f, 1, 0.05);
            Fx.dust(base.clone().add(Math.cos(a + Math.PI) * 0.35, y, Math.sin(a + Math.PI) * 0.35), r, g, b, 1.5f, 1, 0.05);
            if (y % 0.9 < 0.3) Fx.dust(base.clone().add(0, y, 0), r, g, b, 2.0f, 1, 0.1);
        }
    }

    public static void sphere(Location c, double radius, int points, int r, int g, int b) {
        double golden = Math.PI * (3 - Math.sqrt(5));
        for (int i = 0; i < points; i++) {
            double y = 1 - 2.0 * (i + 0.5) / points;
            double rad = Math.sqrt(1 - y * y);
            double th = golden * i;
            Fx.dust(c.clone().add(Math.cos(th) * rad * radius, y * radius, Math.sin(th) * rad * radius), r, g, b, 1.2f, 1, 0);
        }
    }

    /** Jagged lightning line. */

    public static void bolt(Location a, Location b, int r, int g, int bl) {
        Vector d = b.toVector().subtract(a.toVector());
        double len = d.length();
        if (len < 0.2) return;
        int segs = (int) Math.max(2, len / 0.8);
        Vector step = d.clone().multiply(1.0 / segs);
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        int gr = Math.min(255, r + (255 - r) / 2), gg = Math.min(255, g + (255 - g) / 2), gb = Math.min(255, bl + (255 - bl) / 2);
        Location prev = a.clone();
        for (int i = 1; i <= segs; i++) {
            Location next = a.clone().add(step.clone().multiply(i));
            if (i < segs) {
                next.add((rnd.nextDouble() - 0.5) * 0.8, (rnd.nextDouble() - 0.5) * 0.8, (rnd.nextDouble() - 0.5) * 0.8);
            }
            Fx.line(prev, next, r, g, bl);
            Fx.line(prev.clone().add(0.12, 0, 0.12), next.clone().add(0.12, 0, 0.12), gr, gg, gb);
            if (i < segs && rnd.nextInt(3) == 0) {
                Location end = next.clone().add((rnd.nextDouble() - 0.5) * 3, (rnd.nextDouble() - 0.8) * 1.5, (rnd.nextDouble() - 0.5) * 3);
                Fx.line(next, end, r, g, bl);
            }
            prev = next;
        }
        Fx.puff(b, Particle.ELECTRIC_SPARK, 8, 0.35);
    }

    /** Crescent slash in front of the player. */

    /** A crescent that sweeps across the front of the player over a few ticks, with a bright core and a sharp tip. */
    public static void slashArc(Player p, double radius, int r, int g, int b) {
        Vector f0 = p.getEyeLocation().getDirection().setY(0);
        if (f0.lengthSquared() < 0.01) return;
        final Vector fwd = f0.normalize();
        final Location eye = p.getEyeLocation().subtract(0, 0.4, 0);
        final int cr = Math.min(255, r + (255 - r) / 2), cg = Math.min(255, g + (255 - g) / 2), cb = Math.min(255, b + (255 - b) / 2);
        new BukkitRunnable() {
            int step = 0;

            @Override
            public void run() {
                for (int k = 0; k < 6; k++) {
                    int a = -75 + (step * 6 + k) * 5;
                    if (a > 75) {
                        Fx.puff(eye.clone().add(fwd.clone().multiply(radius)), Particle.SWEEP_ATTACK, 1, 0);
                        cancel();
                        return;
                    }
                    Vector dir = fwd.clone().rotateAroundY(Math.toRadians(a));
                    Location core = eye.clone().add(dir.clone().multiply(radius));
                    Fx.dust(core, cr, cg, cb, 1.7f, 2, 0.03);
                    Fx.dust(eye.clone().add(dir.clone().multiply(radius + 0.22)), r, g, b, 1.5f, 1, 0.03);
                    Fx.dust(eye.clone().add(dir.clone().multiply(radius - 0.22)), r, g, b, 1.3f, 1, 0.03);
                    if (k % 2 == 0) Fx.puff(core, Particle.CRIT, 1, 0.05);
                }
                step++;
            }
        }.runTaskTimer(pl(), 0L, 1L);
    }

    // ------------------------------------------------------------------ animated effects

    /** Ring on the ground that grows from r0 to r1 over the given number of ticks. */

    public static void shockwave(Location c, double r0, double r1, int ticks, int r, int g, int b) {
        final Location center = c.clone();
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                double rad = r0 + (r1 - r0) * (t + 1) / ticks;
                int pts = (int) Math.max(14, rad * 12);
                for (int i = 0; i < pts; i++) {
                    double a = 2 * Math.PI * i / pts;
                    double cx = Math.cos(a), sz = Math.sin(a);
                    Location edge = center.clone().add(cx * rad, 0.15, sz * rad);
                    Fx.dust(edge, r, g, b, 1.8f, 1, 0);
                    Fx.dust(edge.clone().add(cx * -0.35, 0.05, sz * -0.35), r, g, b, 1.2f, 1, 0);
                    if (i % 4 == 0) Fx.dust(edge.clone().add(0, 0.5, 0), r, g, b, 1.4f, 1, 0.05);
                    if (i % 6 == 0) Fx.puff(edge, Particle.CLOUD, 1, 0.05);
                }
                if (++t >= ticks) cancel();
            }
        }.runTaskTimer(pl(), 0L, 1L);
    }

    /** Spinning magic circle with a pentagram on the ground. */

    public static void castCircle(Location c, double radius, int ticks, int r, int g, int b) {
        final Location center = c.clone().add(0, 0.1, 0);
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                double rot = t * 0.12;
                for (int i = 0; i < 28; i++) {
                    double a = 2 * Math.PI * i / 28;
                    Fx.dust(center.clone().add(Math.cos(a) * radius, 0, Math.sin(a) * radius), r, g, b, 1.2f, 1, 0);
                    if (i % 2 == 0) {
                        Fx.dust(center.clone().add(Math.cos(a) * radius * 0.62, 0, Math.sin(a) * radius * 0.62), r, g, b, 0.9f, 1, 0);
                    }
                }
                for (int i = 0; i < 5; i++) { // pentagram
                    double a1 = rot + i * 4 * Math.PI / 5;
                    double a2 = rot + (i + 1) * 4 * Math.PI / 5;
                    Fx.line(center.clone().add(Math.cos(a1) * radius * 0.9, 0, Math.sin(a1) * radius * 0.9),
                            center.clone().add(Math.cos(a2) * radius * 0.9, 0, Math.sin(a2) * radius * 0.9), r, g, b);
                }
                for (int i = 0; i < 6; i++) { // counter-rotating hexagon
                    double a1 = -rot * 1.3 + i * Math.PI / 3;
                    double a2 = a1 + Math.PI / 3;
                    Fx.line(center.clone().add(Math.cos(a1) * radius * 0.62, 0, Math.sin(a1) * radius * 0.62),
                            center.clone().add(Math.cos(a2) * radius * 0.62, 0, Math.sin(a2) * radius * 0.62), r, g, b);
                }
                for (int i = 0; i < 3; i++) { // rising sparks
                    double a = rot * 3 + i * 2.1;
                    Fx.puff(center.clone().add(Math.cos(a) * radius * 0.9, 0.2 + (t % 10) * 0.12, Math.sin(a) * radius * 0.9),
                            Particle.END_ROD, 1, 0.02);
                }
                t += 2;
                if (t >= ticks) cancel();
            }
        }.runTaskTimer(pl(), 0L, 2L);
    }

    /** Rising double helix that follows an entity. */

    public static void helix(Entity follow, double radius, double height, int ticks, int r, int g, int b) {
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!follow.isValid()) {
                    cancel();
                    return;
                }
                Location base = follow.getLocation();
                for (int s = 0; s < 3; s++) {
                    double a = t * 0.45 + s * Math.PI * 2 / 3;
                    double y = (t % 20) / 20.0 * height;
                    Location pt = base.clone().add(Math.cos(a) * radius, y, Math.sin(a) * radius);
                    Fx.dust(pt, r, g, b, 1.3f, 1, 0);
                    Fx.dust(pt.clone().add(0, -0.25, 0), r, g, b, 0.9f, 1, 0);
                    if (s == 0) Fx.puff(pt, Particle.END_ROD, 1, 0.02);
                }
                if (++t >= ticks) cancel();
            }
        }.runTaskTimer(pl(), 0L, 1L);
    }

    /** Orbiting energy dome around a player. */
    public static void shield(Player p, int ticks, int r, int g, int b) {
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!p.isOnline()) {
                    cancel();
                    return;
                }
                Location base = p.getLocation();
                for (int i = 0; i < 8; i++) {
                    double a = t * 0.3 + i * Math.PI / 4;
                    double y = 0.2 + (i % 4) * 0.55;
                    Fx.dust(base.clone().add(Math.cos(a) * 1.1, y, Math.sin(a) * 1.1), r, g, b, 1.1f, 1, 0);
                }
                t++;
                if (t * 3 >= ticks) cancel();
            }
        }.runTaskTimer(pl(), 0L, 3L);
    }

    // ------------------------------------------------------------------ ability specific

    /** Gravity Hammer charge: energy spirals inward and upward as the charge builds. */
    public static void chargeSwirl(Player p, double frac) {
        Location base = p.getLocation();
        double rad = 2.6 - 1.8 * frac;
        double t = System.currentTimeMillis() / 90.0;
        for (int i = 0; i < 4; i++) {
            double a = t + i * Math.PI / 2;
            Fx.dust(base.clone().add(Math.cos(a) * rad, 0.2 + frac * 1.6, Math.sin(a) * rad), 45, 5, 80, 1.6f, 1, 0);
            gravityDust(base.clone().add(Math.cos(a) * rad, 0.2 + frac * 1.6, Math.sin(a) * rad), 1, 0.05);
        }
        if (frac >= 0.99) Fx.puff(base.clone().add(0, 1, 0), Particle.END_ROD, 2, 0.5);
    }

    /** Shapeshifter form change. */
    public static void formChange(Player p) {
        Location l = p.getLocation();
        shockwave(l, 0.3, 2.2, 6, 200, 130, 255);
        helix(p, 0.8, 2.0, 12, 220, 160, 255);
        Fx.puff(l.clone().add(0, 1, 0), Particle.END_ROD, 12, 0.5);
        Fx.puff(l.clone().add(0, 1, 0), Particle.PORTAL, 25, 0.4);
    }

    /** Katana element switch. */
    public static void elementBurst(Player p, Items.Element e) {
        int[] c = elementRgb(e);
        Location l = p.getLocation().add(0, 1, 0);
        switch (e) {
            case FIRE -> Fx.puff(l, Particle.FLAME, 35, 0.6);
            case ICE -> Fx.puff(l, Particle.SNOWFLAKE, 35, 0.6);
            case LIGHTNING -> Fx.puff(l, Particle.ELECTRIC_SPARK, 35, 0.6);
            case EARTH -> debris(p.getLocation(), 1.5, 25);
        }
        shockwave(p.getLocation(), 0.3, 2.0, 6, c[0], c[1], c[2]);
        helix(p, 0.7, 2.0, 14, c[0], c[1], c[2]);
    }

    /** Subtle glow around the weapon you are holding. Called every 0.5s. */
    public static void heldAura(Player p, ItemStack held) {
        Items.Id id = Items.idOf(held);
        if (id == null || !id.weapon()) return;
        Items.Kind k = Items.kindOf(held);
        if (k == null) return;
        Vector d = p.getEyeLocation().getDirection().setY(0);
        if (d.lengthSquared() < 0.01) d = new Vector(0, 0, 1);
        d.normalize();
        Vector right = new Vector(-d.getZ(), 0, d.getX());
        Location hand = p.getLocation().add(0, 1.0, 0).add(d.clone().multiply(0.5)).add(right.multiply(-0.4));
        switch (k) {
            case HAMMER -> gravityDust(hand, 2, 0.2);
            case SCYTHE -> Fx.puff(hand, Particle.SOUL_FIRE_FLAME, 1, 0.15);
            case BOW -> Fx.puff(hand, Particle.SOUL, 1, 0.15);
            case KATANA -> {
                switch (Items.mode(held)) {
                    case FIRE -> Fx.puff(hand, Particle.FLAME, 2, 0.15);
                    case ICE -> Fx.puff(hand, Particle.SNOWFLAKE, 2, 0.2);
                    case LIGHTNING -> Fx.puff(hand, Particle.ELECTRIC_SPARK, 2, 0.2);
                    case EARTH -> Fx.dust(hand, 150, 110, 60, 1.0f, 2, 0.2);
                }
            }
            case AXE -> Fx.dust(hand, 255, 170, 40, 1.0f, 2, 0.2);
            case DAGGERS -> Fx.puff(hand, Particle.LARGE_SMOKE, 1, 0.15);
            case GAUNTLET -> Fx.puff(hand, Particle.SMOKE, 2, 0.15);
            case VAMPIRE -> Fx.dust(hand, 190, 10, 30, 1.0f, 2, 0.2);
            case WHIP -> Fx.dust(hand, 255, 220, 60, 1.0f, 2, 0.2);
            case WAND -> {
                Fx.puff(hand, Particle.ENCHANT, 3, 0.3);
                Fx.dust(hand, 90, 170, 255, 1.0f, 1, 0.15);
            }
            default -> Fx.puff(hand, Particle.PORTAL, 2, 0.3);
        }
    }
}
