package dev.rtm;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Holds entities in place: Gravity Pin, Sticky Steel Thread, Earth hands and Black Lightning stun. */
public final class Roots {

    public enum Style { GRAVITY, WEB, EARTH, STUN }

    private static final class Root {
        LivingEntity e;
        long until;
        Location anchor;
        Style style;
        double dps;
        Player src;
        long nextDmg;
        final List<BlockDisplay> props = new ArrayList<>();
    }

    private final RtmSwords pl;
    private final Map<UUID, Root> map = new HashMap<>();

    Roots(RtmSwords pl) {
        this.pl = pl;
    }

    public boolean isPinned(LivingEntity e, Style s) {
        Root r = map.get(e.getUniqueId());
        return r != null && r.style == s;
    }

    public boolean isRooted(LivingEntity e) {
        return map.containsKey(e.getUniqueId());
    }

    /** Roots an entity. dps = damage per second while held (0 for none). Bosses are held for a shorter time. */
    public void apply(LivingEntity e, double seconds, Style style, double dps, Player src) {
        if (e instanceof EnderDragon) return;
        if (Fx.isBoss(e)) {
            double cap = style == Style.GRAVITY ? 1.5 : style == Style.EARTH ? 2.0 : seconds * 0.5;
            seconds = Math.min(seconds, cap);
        }
        remove(e.getUniqueId());

        Root r = new Root();
        r.e = e;
        r.until = System.currentTimeMillis() + (long) (seconds * 1000);
        r.anchor = e.getLocation().clone();
        r.style = style;
        r.dps = dps;
        r.src = src;
        r.nextDmg = System.currentTimeMillis() + 1000;
        map.put(e.getUniqueId(), r);

        int ticks = (int) (seconds * 20) + 10;
        e.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, ticks, 6, false, false));

        World w = e.getWorld();
        Location base = e.getLocation();
        switch (style) {
            case GRAVITY -> {
                Block under = base.clone().subtract(0, 0.3, 0).getBlock();
                BlockData bd = under.getType().isAir() ? Material.STONE.createBlockData() : under.getBlockData();
                w.spawnParticle(Particle.BLOCK, base.clone().add(0, 0.1, 0), 50, 1.0, 0.05, 1.0, 0.1, bd);
                Fx.sound(base, "block.anvil.land", 1f, 0.5f);
                Fx.sound(base, "entity.warden.sonic_boom", 0.4f, 0.5f);
                Vfx.shockwave(base, 0.5, 2.5, 8, 45, 5, 80);
            }
            case EARTH -> {
                spawnHands(r);
                Fx.sound(base, "block.stone.break", 1f, 0.6f);
                Vfx.shockwave(base, 0.3, 2.2, 6, 140, 110, 70);
                Vfx.debris(base, 1.5, 30);
            }
            case WEB -> {
                Fx.sound(base, "block.cobweb.place", 1f, 1f);
                Fx.puff(base.clone().add(0, 1, 0), Particle.CLOUD, 12, 0.4);
            }
            case STUN -> {
                Fx.sound(base, "entity.lightning_bolt.impact", 0.5f, 1.6f);
                Vfx.bolt(base.clone().add(0, 4, 0), base.clone().add(0, 1, 0), 255, 255, 120);
            }
        }
    }

    private void spawnHands(Root r) {
        World w = r.e.getWorld();
        Location base = r.e.getLocation();
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2;
            double dx = -Math.cos(a), dz = -Math.sin(a); // direction toward the target
            Location l = base.clone().add(Math.cos(a) * 0.8 - 0.15, 0, Math.sin(a) * 0.8 - 0.15);

            BlockDisplay arm = w.spawn(l, BlockDisplay.class);
            arm.setBlock(Material.STONE.createBlockData());
            arm.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(0.5f, (float) dz, 0f, (float) -dx),
                    new Vector3f(0.3f, 1.2f, 0.3f), new AxisAngle4f()));
            r.props.add(arm);

            Location top = l.clone().add(dx * Math.sin(0.5) * 1.2 - 0.1, Math.cos(0.5) * 1.2 - 0.1, dz * Math.sin(0.5) * 1.2 - 0.1);
            BlockDisplay fist = w.spawn(top, BlockDisplay.class);
            fist.setBlock(Material.COBBLESTONE.createBlockData());
            fist.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                    new Vector3f(0.5f, 0.5f, 0.5f), new AxisAngle4f()));
            r.props.add(fist);
        }
    }

    private void remove(UUID id) {
        Root r = map.remove(id);
        if (r == null) return;
        for (BlockDisplay d : r.props) d.remove();
        r.e.removePotionEffect(PotionEffectType.SLOWNESS);
    }

    public void clearAll() {
        for (Root r : map.values()) {
            for (BlockDisplay d : r.props) d.remove();
        }
        map.clear();
    }

    /** Runs every 2 ticks. */
    public void tick() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, Root>> it = map.entrySet().iterator();
        while (it.hasNext()) {
            Root r = it.next().getValue();
            LivingEntity e = r.e;
            if (!e.isValid() || e.isDead() || now >= r.until) {
                for (BlockDisplay d : r.props) d.remove();
                if (e.isValid()) e.removePotionEffect(PotionEffectType.SLOWNESS);
                it.remove();
                continue;
            }

            Vector v = e.getVelocity();
            e.setVelocity(new Vector(0, Math.min(v.getY(), 0), 0));
            Location cur = e.getLocation();
            if (cur.getWorld() == r.anchor.getWorld()
                    && Math.hypot(cur.getX() - r.anchor.getX(), cur.getZ() - r.anchor.getZ()) > 0.4) {
                Location back = cur.clone();
                back.setX(r.anchor.getX());
                back.setZ(r.anchor.getZ());
                e.teleport(back);
            }

            if (r.dps > 0 && now >= r.nextDmg) {
                r.nextDmg += 1000;
                Fx.hurt(e, r.dps, r.src);
            }
            visual(r, now);
        }
    }

    private void visual(Root r, long now) {
        LivingEntity e = r.e;
        Location base = e.getLocation();
        World w = base.getWorld();
        double t = now / 120.0;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        switch (r.style) {
            case GRAVITY -> {
                for (int ring = 0; ring < 2; ring++) {
                    double y = ring == 0 ? 0.15 : e.getHeight() * 0.9;
                    double rad = 0.9 + 0.25 * ring;
                    for (int i = 0; i < 6; i++) {
                        double a = t * (ring == 0 ? 1 : -1) + i * Math.PI / 3;
                        Fx.dust(base.clone().add(Math.cos(a) * rad, y, Math.sin(a) * rad), 35, 0, 60, 1.6f, 1, 0);
                    }
                }
                Block under = base.clone().subtract(0, 0.3, 0).getBlock();
                if (!under.getType().isAir()) {
                    w.spawnParticle(Particle.BLOCK, base.clone().add(0, 0.4, 0), 2, 0.6, 0.3, 0.6, 0.0, under.getBlockData());
                }
                if (rnd.nextInt(3) == 0) Fx.puff(base.clone().add(0, 0.2, 0), Particle.SQUID_INK, 2, 0.5);
                if (rnd.nextInt(4) == 0) Fx.puff(base.clone().add(0, 1, 0), Particle.WITCH, 2, 0.5);
                Vfx.sphere(base.clone().add(0, e.getHeight() / 2, 0), Math.max(0.7, e.getHeight() * 0.65), 12, 22, 0, 38);
                Vfx.gravityDust(base.clone().add(0, e.getHeight() + 0.5, 0), 2, 0.35);
                Vfx.pressure(base, 3.0, now);
            }
            case WEB -> {
                for (int i = 0; i < 3; i++) {
                    double a = t * 1.3 + i * 2.1;
                    double y = (t * 0.4 + i * 0.5) % e.getHeight();
                    Fx.dust(base.clone().add(Math.cos(a) * 0.7, y, Math.sin(a) * 0.7), 240, 240, 240, 1.0f, 1, 0);
                }
            }
            case STUN -> Fx.puff(base.clone().add(0, e.getHeight() + 0.2, 0), Particle.ELECTRIC_SPARK, 4, 0.3);
            case EARTH -> {
                if (rnd.nextInt(5) == 0) Fx.dust(base.clone().add(0, 0.2, 0), 110, 100, 90, 1.2f, 4, 0.6);
            }
        }
    }
}
