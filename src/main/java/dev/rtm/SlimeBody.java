package dev.rtm;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Slime Form body: the player turns invisible and a bouncing blue jelly cube with a darker core and a face
 * follows them around. Built from block displays, so it needs no resource pack.
 */
public final class SlimeBody {

    private static final class Body {
        BlockDisplay outer, core, eyeL, eyeR, mouth;
        BukkitTask task;

        List<BlockDisplay> all() {
            List<BlockDisplay> l = new ArrayList<>();
            l.add(outer);
            l.add(core);
            l.add(eyeL);
            l.add(eyeR);
            l.add(mouth);
            return l;
        }
    }

    private final RtmSwords pl;
    private final Map<UUID, Body> bodies = new HashMap<>();

    SlimeBody(RtmSwords pl) {
        this.pl = pl;
    }

    private BlockDisplay part(World w, Location l, Material m) {
        BlockDisplay d = w.spawn(l, BlockDisplay.class);
        d.setBlock(m.createBlockData());
        d.setPersistent(false);
        d.setTeleportDuration(1);
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(2);
        d.setBrightness(new Display.Brightness(13, 13));
        return d;
    }

    private static void set(BlockDisplay d, double cx, double cy, double cz, double sx, double sy, double sz) {
        // block displays are anchored at a corner, so shift by half the size to centre them on (cx, cz)
        d.setTransformation(new Transformation(
                new Vector3f((float) (cx - sx / 2), (float) cy, (float) (cz - sz / 2)),
                new AxisAngle4f(), new Vector3f((float) sx, (float) sy, (float) sz), new AxisAngle4f()));
    }

    public void start(Player p) {
        stop(p);
        Location l = flat(p);
        World w = p.getWorld();
        Body b = new Body();
        b.outer = part(w, l, Material.LIGHT_BLUE_STAINED_GLASS);
        b.core = part(w, l, Material.LIGHT_BLUE_CONCRETE);
        b.eyeL = part(w, l, Material.BLACK_CONCRETE);
        b.eyeR = part(w, l, Material.BLACK_CONCRETE);
        b.mouth = part(w, l, Material.BLACK_CONCRETE);
        bodies.put(p.getUniqueId(), b);

        b.task = new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!p.isOnline() || p.isDead()) {
                    stop(p);
                    return;
                }
                Location at = flat(p);
                for (BlockDisplay d : b.all()) d.teleport(at);
                if (t % 2 == 0) shape(b, p, t);
                t++;
            }
        }.runTaskTimer(pl, 0L, 1L);
        shape(b, p, 0);
    }

    /** Squash and stretch like a bouncing slime; bounces faster while moving. */
    private void shape(Body b, Player p, int t) {
        Vector v = p.getVelocity();
        double moving = Math.min(1.0, Math.hypot(v.getX(), v.getZ()) * 6);
        double bounce = Math.sin(t * (0.25 + 0.2 * moving));
        double amp = 0.5 + 0.5 * moving;
        double sx = 0.8 - 0.06 * bounce * amp;
        double sy = 0.62 + 0.08 * bounce * amp; // stays under eye height so the owner can still see out

        set(b.outer, 0, 0, 0, sx, sy, sx);
        double c = sx * 0.55;
        set(b.core, 0, sy * 0.18, 0, c, sy * 0.55, c);
        double front = c / 2 + 0.005;
        set(b.eyeL, -0.14, sy * 0.52, front, 0.1, 0.12, 0.04);
        set(b.eyeR, 0.14, sy * 0.52, front, 0.1, 0.12, 0.04);
        set(b.mouth, 0, sy * 0.32, front, 0.16, 0.04, 0.04);
    }

    private static Location flat(Player p) {
        Location l = p.getLocation().clone();
        l.setPitch(0);
        return l;
    }

    public void stop(Player p) {
        Body b = bodies.remove(p.getUniqueId());
        if (b == null) return;
        if (b.task != null) b.task.cancel();
        for (BlockDisplay d : b.all()) d.remove();
    }

    public void stopAll() {
        for (Body b : bodies.values()) {
            if (b.task != null) b.task.cancel();
            for (BlockDisplay d : b.all()) d.remove();
        }
        bodies.clear();
    }
}
