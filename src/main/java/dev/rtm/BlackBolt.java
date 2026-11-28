package dev.rtm;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * A real black lightning bolt: a jagged trunk with branches made of thin black blocks wrapped in a violet glow,
 * dropped from high in the sky, with a dark shockwave, cracks and debris where it lands.
 */
public final class BlackBolt {
    private BlackBolt() {}

    private static final class Part {
        final BlockDisplay d;
        final Quaternionf q;
        final float len;
        final double w;

        Part(BlockDisplay d, Quaternionf q, float len, double w) {
            this.d = d;
            this.q = q;
            this.len = len;
            this.w = w;
        }
    }

    /** Drops one bolt onto the ground point. scale 1.0 is the full-size bolt. */
    public static void strike(Location ground, double scale) {
        World w = ground.getWorld();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        Location top = ground.clone().add((rnd.nextDouble() - 0.5) * 4, 32, (rnd.nextDouble() - 0.5) * 4);

        final List<Part> parts = new ArrayList<>();
        List<Location> trunk = path(top, ground, 16, 2.0 * scale, rnd);
        addPath(parts, trunk, 0.24 * scale, 0.7 * scale);

        // branches
        for (int i = 3; i < trunk.size() - 2; i += 2) {
            if (rnd.nextInt(3) != 0) continue;
            Location s = trunk.get(i);
            Location e = s.clone().add((rnd.nextDouble() - 0.5) * 9, -(2 + rnd.nextDouble() * 6), (rnd.nextDouble() - 0.5) * 9);
            addPath(parts, path(s, e, 4, 1.0 * scale, rnd), 0.1 * scale, 0.3 * scale);
        }

        // impact
        Vfx.shockwave(ground, 0.3, 4.5 * scale, 8, 25, 0, 45);
        Vfx.shockwave(ground, 0.2, 2.8 * scale, 6, 130, 50, 210);
        Vfx.cracks(ground, 5 * scale);
        Vfx.debris(ground, 3, 60);
        Vfx.pillars(ground, 2.2 * scale, 6, 3.5, 20, 0, 35);
        Fx.puff(ground.clone().add(0, 0.3, 0), Particle.SQUID_INK, 40, 1.2);
        Fx.puff(ground.clone().add(0, 0.5, 0), Particle.ELECTRIC_SPARK, 40, 1.5);
        Fx.puff(ground.clone().add(0, 0.5, 0), Particle.WITCH, 25, 1.0);
        Vfx.gravityDust(ground.clone().add(0, 1, 0), 40, 1.2);
        w.spawnParticle(Particle.EXPLOSION, ground, 2, 0.5, 0.2, 0.5, 0);
        Fx.sound(ground, "entity.lightning_bolt.thunder", 3f, 0.5f);
        Fx.sound(ground, "entity.lightning_bolt.impact", 2f, 0.6f);

        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                t++;
                if (t == 3) { // thin out like a fading flash
                    for (Part p : parts) {
                        if (p.d.isValid()) apply(p.d, p.q, p.len, p.w * 0.45);
                    }
                }
                if (t >= 7) {
                    for (Part p : parts) p.d.remove();
                    cancel();
                }
            }
        }.runTaskTimer(RtmSwords.get(), 0L, 1L);
    }

    private static List<Location> path(Location from, Location to, int segs, double jitter, ThreadLocalRandom rnd) {
        List<Location> pts = new ArrayList<>();
        pts.add(from.clone());
        for (int i = 1; i < segs; i++) {
            double k = (double) i / segs;
            Location l = from.clone().add(to.clone().subtract(from).toVector().multiply(k));
            double j = jitter * (1 - k * 0.6);
            l.add((rnd.nextDouble() - 0.5) * 2 * j, (rnd.nextDouble() - 0.5) * 0.6, (rnd.nextDouble() - 0.5) * 2 * j);
            pts.add(l);
        }
        pts.add(to.clone());
        return pts;
    }

    private static void addPath(List<Part> out, List<Location> pts, double core, double glow) {
        for (int i = 0; i + 1 < pts.size(); i++) {
            segment(out, pts.get(i), pts.get(i + 1), core, glow);
        }
    }

    private static void segment(List<Part> out, Location a, Location b, double core, double glow) {
        Vector3f dir = new Vector3f((float) (b.getX() - a.getX()), (float) (b.getY() - a.getY()), (float) (b.getZ() - a.getZ()));
        float len = dir.length();
        if (len < 0.01f) return;
        Quaternionf q = new Quaternionf().rotationTo(new Vector3f(0, 1, 0), dir.normalize());
        out.add(box(a, q, len, core, Material.BLACK_CONCRETE, false));
        out.add(box(a, q, len, glow, Material.PURPLE_STAINED_GLASS, true));
    }

    private static Part box(Location a, Quaternionf q, float len, double w, Material m, boolean bright) {
        BlockDisplay d = a.getWorld().spawn(a, BlockDisplay.class);
        d.setBlock(m.createBlockData());
        d.setPersistent(false);
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(2);
        if (bright) d.setBrightness(new Display.Brightness(15, 15));
        apply(d, q, len, w);
        return new Part(d, q, len, w);
    }

    /** Boxes are anchored at a corner, so shift by half the width (rotated) to centre the bolt on its line. */
    private static void apply(BlockDisplay d, Quaternionf q, float len, double w) {
        Vector3f off = new Vector3f((float) (-w / 2), 0f, (float) (-w / 2));
        q.transform(off);
        d.setTransformation(new Transformation(off, new Quaternionf(q),
                new Vector3f((float) w, len, (float) w), new Quaternionf()));
    }
}
