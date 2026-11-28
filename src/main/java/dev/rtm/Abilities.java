package dev.rtm;

import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Right-click abilities and on-hit effects for every weapon. Cooldowns only, no mana. */
public final class Abilities {

    private static final class Souls {
        int n;
        long last;
    }

    private final RtmSwords pl;

    private final Map<UUID, long[]> charge = new HashMap<>();          // {startMs, lastEventMs}
    private final Set<UUID> axeFlying = new HashSet<>();
    private final Map<UUID, Long> surge = new HashMap<>();
    private final Map<UUID, long[]> combo = new HashMap<>();           // {count, lastHitMs}
    private final Map<UUID, Long> lightningIcd = new HashMap<>();
    private final Map<UUID, Souls> souls = new HashMap<>();
    private final Set<UUID> volleyReady = new HashSet<>();
    private final Map<UUID, Long> soulLock = new HashMap<>();
    private final Map<UUID, Long> shadowStrike = new HashMap<>();
    private final Map<UUID, Runnable> hovers = new HashMap<>();

    private static final class Bleed {
        int stacks;
        long until;
        long nextDmg;
        long nextFx;
        Player src;
    }

    private final Map<UUID, Bleed> bleeds = new HashMap<>();

    Abilities(RtmSwords pl) {
        this.pl = pl;
    }

    // ================================================================== Gravity Hammer

    /** Called every time right-click is registered while holding the hammer. Holding builds charge. */
    public void hammerHold(Player p) {
        long now = System.currentTimeMillis();
        long[] c = charge.get(p.getUniqueId());
        if (c == null) {
            if (!pl.cooldowns.check(p, "hammer_slam")) return;
            charge.put(p.getUniqueId(), new long[]{now, now});
            Fx.sound(p.getLocation(), "block.beacon.power_select", 0.6f, 0.6f);
            hovers.put(p.getUniqueId(), Anim.hover(p, p.getInventory().getItemInMainHand(), 60, 1.6));
        } else {
            c[1] = now;
        }
    }

    /** Every 2 ticks: releases slams, fades soul stacks. */
    public void tickCharges() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, long[]>> it = charge.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, long[]> en = it.next();
            Player p = Bukkit.getPlayer(en.getKey());
            long[] c = en.getValue();
            if (p == null || Items.kindOf(p.getInventory().getItemInMainHand()) != Items.Kind.HAMMER) {
                stopHover(en.getKey());
                it.remove();
                continue;
            }
            double held = Math.min(2.0, (c[1] - c[0]) / 1000.0);
            if (now - c[1] > 350) {
                stopHover(en.getKey());
                it.remove();
                slam(p, held / 2.0);
            } else {
                pl.mana.flash(p, "Slam charge " + (int) (held / 2.0 * 100) + "%");
                Vfx.chargeSwirl(p, held / 2.0);
                if (held >= 2.0 && (now / 300) % 2 == 0) Fx.sound(p.getLocation(), "block.beacon.power_select", 0.5f, 2f);
            }
        }
        for (Souls s : souls.values()) {
            if (s.n > 0 && s.n < 10 && now - s.last > 45000) s.n = 0;
        }
        tickBleeds(now);
    }


    private void stopHover(UUID id) {
        Runnable h = hovers.remove(id);
        if (h != null) h.run();
    }

    private void slam(Player p, double frac) {
        pl.cooldowns.start(p, "hammer_slam", 8);
        Anim.overhead(p, p.getInventory().getItemInMainHand(), 8, 1.4 + frac);
        Location c = p.getLocation();
        double radius = 3 + 4 * frac;
        double dmg = 4 + 4 * frac;
        double up = 0.9 + 0.35 * frac;
        for (LivingEntity t : Fx.near(c, radius, p)) {
            Fx.hurt(t, dmg, p);
            t.setVelocity(new Vector(0, up, 0));
            Vfx.column(t.getLocation(), 2.5, 40, 5, 70);
        }
        Vfx.debris(c, radius, 80);
        Vfx.shockwave(c, 1, radius, 8, 45, 8, 75);
        Vfx.shockwave(c, 0.5, radius * 0.6, 6, 15, 0, 25);
        Vfx.column(c, 3 + 2 * frac, 25, 0, 40);
        Vfx.gravityDust(c.clone().add(0, 1, 0), 60, radius / 2);
        Fx.puff(c, Particle.SQUID_INK, 40, radius / 3);
        Fx.puff(c.clone().add(0, 1, 0), Particle.WITCH, 40, radius / 3);
        Fx.puff(c.clone().add(0, 1, 0), Particle.REVERSE_PORTAL, 40, radius / 3);
        Vfx.meteors(c, radius, 4 + (int) (frac * 6));
        Vfx.cracks(c, radius);
        Vfx.pillars(c, radius, 10, 4.0, 20, 0, 35);
        c.getWorld().spawnParticle(Particle.EXPLOSION_EMITTER, c, 1);
        Fx.puff(c.clone().add(0, 0.3, 0), Particle.CLOUD, 25, radius / 3);
        Fx.sound(c, "block.anvil.land", 1.2f, 0.6f);
        Fx.sound(c, "entity.generic.explode", 0.8f, 0.7f);
    }

    public void gravityPin(Player p) {
        if (!pl.cooldowns.check(p, "hammer_pin")) return;
        java.util.List<LivingEntity> targets = Fx.near(p.getLocation(), 5, p);
        if (targets.isEmpty()) {
            pl.mana.flash(p, "Gravity Pin: nothing within 5 blocks");
            return;
        }
        pl.cooldowns.start(p, "hammer_pin", 15);
        Anim.overhead(p, p.getInventory().getItemInMainHand(), 8, 1.2);
        for (LivingEntity t : targets) {
            pl.roots.apply(t, 4.0, Roots.Style.GRAVITY, 2.0, p);
            Vfx.column(t.getLocation(), 3, 40, 5, 70);
            Vfx.sphere(t.getLocation().add(0, t.getHeight() / 2, 0), Math.max(0.8, t.getHeight() * 0.7), 24, 20, 0, 35);
            Vfx.cracks(t.getLocation(), 1.8);
        }
        Vfx.castCircle(p.getLocation(), 5, 24, 45, 5, 80);
        Vfx.shockwave(p.getLocation(), 0.5, 5, 10, 45, 5, 80);
        Vfx.gravityDust(p.getLocation().add(0, 1, 0), 40, 2.5);
        Fx.puff(p.getLocation().add(0, 1, 0), Particle.SQUID_INK, 30, 2.5);
        Fx.puff(p.getLocation().add(0, 1, 0), Particle.WITCH, 30, 2.5);
        Fx.sound(p.getLocation(), "entity.warden.sonic_boom", 0.8f, 0.5f);
    }

    // ================================================================== Chain Scythe

    public void hookPull(Player p) {
        if (!pl.cooldowns.check(p, "scythe_hook")) return;
        LivingEntity t = Fx.target(p, 15);
        if (t == null) {
            pl.mana.flash(p, "Hook Pull: no target within 15 blocks");
            return;
        }
        pl.cooldowns.start(p, "scythe_hook", 6);
        Anim.arcSlash(p, p.getInventory().getItemInMainHand(), 6, 80, -80, 2.2, 1.3);
        Fx.line(p.getEyeLocation().subtract(0, 0.3, 0), t.getLocation().add(0, 1, 0), 150, 150, 150);
        Vfx.slashArc(p, 2.5, 200, 205, 220);
        Fx.puff(t.getLocation().add(0, 1, 0), Particle.CRIT, 15, 0.4);
        Fx.puff(t.getLocation().add(0, 1, 0), Particle.SOUL_FIRE_FLAME, 10, 0.3);
        Vector v = p.getLocation().toVector().subtract(t.getLocation().toVector());
        double d = v.length();
        if (d > 0.1) t.setVelocity(v.normalize().multiply(Math.min(2.2, 0.5 + d * 0.12)).setY(0.25));
        Fx.sound(p.getLocation(), "entity.fishing_bobber.retrieve", 1f, 0.8f);
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            if (!t.isValid() || t.getWorld() != p.getWorld() || t.getLocation().distance(p.getLocation()) > 5) return;
            Fx.hurt(t, 4, p);
            Fx.puff(t.getLocation().add(0, 1, 0), Particle.SWEEP_ATTACK, 1, 0.1);
            Vfx.shockwave(t.getLocation(), 0.3, 2, 5, 190, 200, 230);
            Fx.puff(t.getLocation().add(0, 1, 0), Particle.CRIT, 20, 0.5);
            Fx.sound(t.getLocation(), "entity.player.attack.sweep", 1f, 0.8f);
        }, 10L);
    }

    // ================================================================== Boomerang Axe

    public void throwAxe(Player p, ItemStack held) {
        final UUID id = p.getUniqueId();
        if (axeFlying.contains(id)) {
            pl.mana.flash(p, "Your axe hasn't returned yet");
            return;
        }
        if (!pl.cooldowns.check(p, "axe_throw")) return;
        pl.cooldowns.start(p, "axe_throw", 4);

        final double range = 12 + 4 * held.getEnchantmentLevel(Enchantment.EFFICIENCY);
        final boolean flame = pl.spells.consumeFlame(p);
        final World w = p.getWorld();
        final Location pos = p.getEyeLocation().subtract(0, 0.4, 0);
        final Vector dir = p.getEyeLocation().getDirection().normalize();

        final ItemDisplay disp = w.spawn(pos, ItemDisplay.class);
        disp.setItemStack(held.clone());
        disp.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
        disp.setTeleportDuration(1);
        disp.setInterpolationDelay(0);
        disp.setInterpolationDuration(2);
        axeFlying.add(id);
        Fx.sound(pos, "item.trident.throw", 1f, 0.8f);
        Vfx.slashArc(p, 2.2, 255, 190, 60);
        Anim.arcSlash(p, held, 5, 70, -70, 1.6, 1.2);

        new BukkitRunnable() {
            final Location at = pos.clone();
            double travelled = 0;
            double angle = 0;
            boolean back = false;
            int ticks = 0;
            final Set<UUID> hitOut = new HashSet<>();
            final Set<UUID> hitBack = new HashSet<>();

            @Override
            public void run() {
                ticks++;
                if (!p.isOnline() || p.isDead() || ticks > 160 || !disp.isValid()) {
                    finish();
                    return;
                }
                double speed = 0.9;
                if (!back) {
                    Location next = at.clone().add(dir.clone().multiply(speed));
                    if (!next.getBlock().isPassable() || travelled + speed >= range) {
                        back = true;
                    } else {
                        at.add(dir.clone().multiply(speed));
                        travelled += speed;
                    }
                } else {
                    Vector to = p.getEyeLocation().subtract(0, 0.4, 0).toVector().subtract(at.toVector());
                    if (to.length() < 1.3) {
                        Fx.sound(p.getLocation(), "item.trident.return", 1f, 1f);
                        Fx.puff(p.getEyeLocation(), Particle.CRIT, 15, 0.5);
                        Vfx.shockwave(p.getLocation(), 0.3, 1.8, 5, 255, 200, 80);
                        finish();
                        return;
                    }
                    at.add(to.normalize().multiply(speed * 1.1));
                }
                disp.teleport(at);
                angle += 0.9;
                disp.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f((float) angle, 0f, 1f, 0f),
                        new Vector3f(1.2f, 1.2f, 1.2f), new AxisAngle4f()));
                if (flame) {
                    Fx.puff(at, Particle.SOUL_FIRE_FLAME, 3, 0.15);
                    Fx.dust(at, 10, 10, 10, 1.5f, 3, 0.2);
                } else {
                    Fx.dust(at, 255, 170, 40, 1.3f, 2, 0.12);
                    Fx.puff(at, Particle.CRIT, 1, 0.1);
                }
                if (ticks % 3 == 0) Fx.puff(at, Particle.SWEEP_ATTACK, 1, 0);

                Set<UUID> hit = back ? hitBack : hitOut;
                for (LivingEntity t : Fx.near(at, 1.4, p)) {
                    if (hit.size() >= 5) break;
                    if (hit.add(t.getUniqueId())) {
                        Fx.hurt(t, 8, p);
                        if (flame) pl.spells.ignite(t, p);
                        Fx.puff(t.getLocation().add(0, 1, 0), Particle.CRIT, 12, 0.4);
                        Vfx.shockwave(t.getLocation(), 0.2, 1.6, 4, 255, 190, 60);
                    }
                }
            }

            private void finish() {
                disp.remove();
                axeFlying.remove(id);
                cancel();
            }
        }.runTaskTimer(pl, 1L, 1L);
    }

    // ================================================================== Elemental Katana

    public void katanaSwitch(Player p, ItemStack item) {
        if (!pl.cooldowns.use(p, "katana_switch", 1.5)) return;
        Anim.orbit(p, item, 8, 0.9, 0.9);
        Items.Element next = Items.mode(item).next();
        Items.setMode(item, next);
        p.getInventory().setItemInMainHand(item);
        pl.mana.flash(p, "Katana element: " + next.label);
        Fx.sound(p.getLocation(), "block.amethyst_block.chime", 1f, 1.2f);
        Vfx.elementBurst(p, next);
    }

    public void earthHands(Player p) {
        if (!pl.cooldowns.check(p, "katana_earth")) return;
        LivingEntity t = Fx.target(p, 8);
        if (t == null) {
            pl.mana.flash(p, "Earth hands: no target within 8 blocks");
            return;
        }
        pl.cooldowns.start(p, "katana_earth", 12);
        Anim.thrust(p, p.getInventory().getItemInMainHand(), 8, 1.3);
        Fx.hurt(t, 3, p);
        Vfx.shockwave(t.getLocation(), 0.3, 2.5, 6, 140, 110, 70);
        Vfx.debris(t.getLocation(), 1.5, 30);
        pl.roots.apply(t, 5.0, Roots.Style.EARTH, 0, p);
    }

    /** On-hit element effect. fromSpell = true forces lightning to chain and lets earth grab. */

    public void applyElement(Player p, LivingEntity t, Items.Element e, boolean fromSpell) {
        Location c = t.getLocation().add(0, 1, 0);
        switch (e) {
            case FIRE -> {
                t.setFireTicks(80);
                Fx.puff(c, Particle.FLAME, 25, 0.4);
                Fx.puff(c, Particle.LARGE_SMOKE, 6, 0.3);
                Fx.sound(c, "item.firecharge.use", 0.8f, 1.2f);
            }
            case ICE -> {
                t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 1));
                Fx.puff(c, Particle.SNOWFLAKE, 30, 0.5);
                c.getWorld().spawnParticle(Particle.BLOCK, c, 20, 0.4, 0.6, 0.4, 0.1, Material.ICE.createBlockData());
                Fx.sound(c, "block.glass.break", 0.8f, 1.5f);
            }
            case LIGHTNING -> {
                Fx.puff(c, Particle.ELECTRIC_SPARK, 15, 0.4);
                chain(p, t, fromSpell);
            }
            case EARTH -> {
                Vfx.debris(t.getLocation(), 1.2, 15);
                if (fromSpell) pl.roots.apply(t, 5.0, Roots.Style.EARTH, 0, p);
            }
        }
    }

    private void chain(Player p, LivingEntity t, boolean force) {
        long now = System.currentTimeMillis();
        if (!force) {
            if (lightningIcd.getOrDefault(p.getUniqueId(), 0L) > now) return;
            double chance = pl.storm.isRitualStorm(p.getWorld()) ? 0.30 : 0.20;
            if (ThreadLocalRandom.current().nextDouble() >= chance) return;
        }
        LivingEntity next = null;
        double best = 36;
        for (LivingEntity o : Fx.near(t.getLocation(), 6, p)) {
            if (o.equals(t)) continue;
            double d = o.getLocation().distanceSquared(t.getLocation());
            if (d < best) {
                best = d;
                next = o;
            }
        }
        if (next == null) return;
        if (!force) lightningIcd.put(p.getUniqueId(), now + 5000);
        Vfx.bolt(t.getEyeLocation(), next.getEyeLocation(), 255, 240, 80);
        Fx.hurt(next, 4, p);
        Fx.sound(next.getLocation(), "entity.lightning_bolt.impact", 0.5f, 2f);
    }

    // ================================================================== Shadow Daggers


    /** Shadow Dash: 10 blocks, slashes everything on the way, 3s invisibility + Speed II, next hit is a guaranteed backstab. */
    public void dash(Player p) {
        final double range = 10;
        if (!pl.cooldowns.check(p, "dagger_dash")) return;
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        RayTraceResult r = p.getWorld().rayTraceBlocks(eye, dir, range, FluidCollisionMode.NEVER, true);
        double dist = r == null ? range : Math.max(0, r.getHitPosition().distance(eye.toVector()) - 0.8);
        Location dest = eye.clone().add(dir.clone().multiply(dist)).subtract(0, 1.62, 0);
        for (int i = 0; i < 3 && !(dest.getBlock().isPassable() && dest.clone().add(0, 1, 0).getBlock().isPassable()); i++) {
            dest.add(0, 1, 0);
        }
        if (dist < 1 || !(dest.getBlock().isPassable() && dest.clone().add(0, 1, 0).getBlock().isPassable())) {
            pl.mana.flash(p, "Shadow Dash: no room");
            return;
        }
        pl.cooldowns.start(p, "dagger_dash", 6);
        Anim.daggerFlurry(p, p.getInventory().getItemInMainHand());

        // find everything along the path, and leave an afterimage trail
        Location start = p.getLocation().clone();
        Vector path = dest.toVector().subtract(start.toVector());
        double len = path.length();
        Vector step = path.clone().normalize();
        Set<UUID> seen = new HashSet<>();
        java.util.List<LivingEntity> victims = new java.util.ArrayList<>();
        for (double d = 0; d <= len; d += 0.7) {
            Location pt = start.clone().add(step.clone().multiply(d)).add(0, 1, 0);
            Fx.dust(pt, 40, 10, 70, 1.8f, 4, 0.25);
            Fx.puff(pt, Particle.LARGE_SMOKE, 1, 0.15);
            if ((int) (d / 0.7) % 2 == 0) Fx.puff(pt, Particle.PORTAL, 3, 0.3);
            for (LivingEntity t : Fx.near(pt, 1.6, p)) {
                if (seen.add(t.getUniqueId())) victims.add(t);
            }
        }

        Vfx.shockwave(start, 0.3, 2.2, 6, 110, 50, 170);
        Fx.puff(start.clone().add(0, 1, 0), Particle.LARGE_SMOKE, 30, 0.5);
        Fx.sound(start, "entity.enderman.teleport", 0.8f, 1.5f);

        dest.setYaw(p.getLocation().getYaw());
        dest.setPitch(p.getLocation().getPitch());
        p.teleport(dest);
        p.setFallDistance(0);
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 60, 0, false, false));
        p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 60, 1, false, true));
        shadowStrike.put(p.getUniqueId(), System.currentTimeMillis() + 4000);

        for (LivingEntity t : victims) {
            Fx.hurt(t, 6, p);
            t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1, false, true));
            Fx.puff(t.getEyeLocation(), Particle.SWEEP_ATTACK, 1, 0);
            Fx.puff(t.getEyeLocation(), Particle.CRIT, 20, 0.4);
            Vfx.shockwave(t.getLocation(), 0.2, 1.8, 4, 150, 90, 220);
        }

        Location end = dest.clone().add(0, 1, 0);
        Fx.puff(end, Particle.LARGE_SMOKE, 30, 0.5);
        Fx.puff(end, Particle.REVERSE_PORTAL, 30, 0.4);
        Vfx.shockwave(dest, 0.3, 2.0, 6, 110, 50, 170);
        Fx.sound(dest, "entity.player.attack.sweep", 1f, 0.7f);
        pl.mana.flash(p, "Shadow Dash!" + (victims.isEmpty() ? "" : " Slashed " + victims.size()) + "  Next hit = guaranteed backstab");
    }

    // ================================================================== Cannon Gauntlet

    public boolean blockDamage(Player p) {
        return p.getPersistentDataContainer().getOrDefault(Items.key("blockdmg"), PersistentDataType.BYTE, (byte) 0) == 1;
    }

    public void setBlockDamage(Player p, boolean on) {
        p.getPersistentDataContainer().set(Items.key("blockdmg"), PersistentDataType.BYTE, (byte) (on ? 1 : 0));
    }

    public void blastPunch(Player p) {
        if (!pl.cooldowns.check(p, "gauntlet_blast")) return;
        boolean free = pl.spells.cannonFree(p) || p.getGameMode() == GameMode.CREATIVE;
        if (!free && !takeOne(p, Material.GUNPOWDER)) {
            pl.mana.flash(p, "Blast Punch needs 1 gunpowder");
            return;
        }
        pl.cooldowns.start(p, "gauntlet_blast", 5);
        Anim.punch(p, p.getInventory().getItemInMainHand());
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        RayTraceResult r = p.getWorld().rayTrace(eye, dir, 4.5, FluidCollisionMode.NEVER, true, 0.5,
                en -> en instanceof LivingEntity && !en.equals(p) && !(en instanceof ArmorStand));
        Location at = r != null ? r.getHitPosition().toLocation(p.getWorld()) : eye.clone().add(dir.clone().multiply(3));
        Fx.line(eye.clone().subtract(0, 0.3, 0), at, 255, 140, 30);
        Fx.puff(eye.clone().add(dir.clone().multiply(1.2)), Particle.FLAME, 20, 0.3);
        explode(p, at, 3, 10, 5);
        if (blockDamage(p)) breakBlocks(at, 2);
    }

    /** Explosion that hurts and knocks back entities but never breaks blocks by itself. */

    public void explode(Player src, Location at, double radius, double dmg, double knockBlocks) {
        World w = at.getWorld();
        w.spawnParticle(Particle.EXPLOSION, at, 1);
        w.spawnParticle(Particle.EXPLOSION_EMITTER, at, 1);
        Fx.puff(at, Particle.LARGE_SMOKE, 20, 0.7);
        Fx.puff(at, Particle.FLAME, 30, radius / 3);
        Vfx.column(at, 3.5, 255, 140, 40);
        Vfx.cracks(at, radius);
        Fx.puff(at.clone().add(0, 1, 0), Particle.CLOUD, 20, 0.8);
        Vfx.shockwave(at, 0.5, radius + 1, 6, 255, 160, 50);
        Vfx.shockwave(at, 0.3, radius, 5, 255, 240, 160);
        Vfx.debris(at, radius, 40);
        Fx.sound(at, "entity.generic.explode", 1.2f, 1f);
        for (LivingEntity t : Fx.near(at, radius, src)) {
            Fx.hurt(t, dmg, src);
            Vector h = t.getLocation().toVector().subtract(at.toVector()).setY(0);
            if (h.lengthSquared() < 0.01) h = src.getLocation().getDirection().setY(0);
            if (h.lengthSquared() < 0.01) h = new Vector(1, 0, 0);
            h.normalize().multiply(knockBlocks * 0.28).setY(0.4);
            t.setVelocity(h);
        }
    }

    private void breakBlocks(Location at, int r) {
        for (int x = -r; x <= r; x++) {
            for (int y = -r; y <= r; y++) {
                for (int z = -r; z <= r; z++) {
                    if (x * x + y * y + z * z > r * r) continue;
                    Block b = at.clone().add(x, y, z).getBlock();
                    Material m = b.getType();
                    if (m.isAir() || b.isLiquid() || m.getHardness() < 0 || m.getBlastResistance() > 6.0) continue;
                    b.breakNaturally();
                }
            }
        }
    }

    /** Removes one plain (non-custom) item of the given type from the player's inventory. */
    private boolean takeOne(Player p, Material m) {
        ItemStack[] inv = p.getInventory().getStorageContents();
        for (int i = 0; i < inv.length; i++) {
            ItemStack s = inv[i];
            if (s == null || s.getType() != m || Items.idOf(s) != null) continue;
            if (s.getAmount() <= 1) inv[i] = null;
            else s.setAmount(s.getAmount() - 1);
            p.getInventory().setStorageContents(inv);
            return true;
        }
        return false;
    }

    // ================================================================== Vampire Blade

    public void bloodSurge(Player p) {
        if (!Fx.isNight(p.getWorld())) {
            pl.mana.flash(p, "Blood Surge only works at night");
            return;
        }
        if (!pl.cooldowns.use(p, "vampire_surge", 20)) return;
        Anim.orbit(p, p.getInventory().getItemInMainHand(), 20, 1.0, 1.0);
        surge.put(p.getUniqueId(), System.currentTimeMillis() + 6000);
        p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 120, 1, false, true));
        Vfx.helix(p, 1.0, 2.2, 120, 190, 10, 30);
        Vfx.shockwave(p.getLocation(), 0.3, 3, 8, 190, 10, 30);
        Fx.dust(p.getLocation().add(0, 1, 0), 180, 0, 0, 1.6f, 30, 0.6);
        Fx.sound(p.getLocation(), "entity.ravager.roar", 0.7f, 1.4f);
        pl.mana.flash(p, "Blood Surge! Speed II and double lifesteal (6s)");
    }

    // ================================================================== Shapeshifter extras

    public void lunge(Player p) {
        if (!pl.cooldowns.use(p, "spear_lunge", 6)) return;
        Anim.thrust(p, p.getInventory().getItemInMainHand(), 8, 1.6);
        Vector dir = p.getLocation().getDirection().setY(0.12).normalize().multiply(1.9);
        p.setVelocity(dir);
        Fx.sound(p.getLocation(), "item.trident.riptide_1", 1f, 1.2f);
        Vfx.shockwave(p.getLocation(), 0.3, 2, 5, 220, 220, 255);
        new BukkitRunnable() {
            int t = 0;
            final Set<UUID> hit = new HashSet<>();

            @Override
            public void run() {
                for (LivingEntity e : Fx.near(p.getLocation().add(0, 1, 0), 1.7, p)) {
                    if (hit.add(e.getUniqueId())) Fx.hurt(e, 6, p);
                }
                Fx.puff(p.getLocation().add(0, 1, 0), Particle.CRIT, 4, 0.3);
                Fx.puff(p.getLocation().add(0, 0.8, 0), Particle.CLOUD, 3, 0.3);
                Fx.dust(p.getLocation().add(0, 1, 0), 220, 220, 255, 1.4f, 4, 0.3);
                if (++t >= 6) cancel();
            }
        }.runTaskTimer(pl, 0L, 1L);
    }

    public void smash(Player p) {
        if (!pl.cooldowns.use(p, "mace_smash", 10)) return;
        Anim.overhead(p, p.getInventory().getItemInMainHand(), 8, 1.6);
        Location c = p.getLocation();
        for (LivingEntity t : Fx.near(c, 4, p)) {
            Fx.hurt(t, 8, p);
            Vector h = t.getLocation().toVector().subtract(c.toVector()).setY(0);
            if (h.lengthSquared() < 0.01) h = new Vector(1, 0, 0);
            h.normalize().multiply(0.8).setY(0.7);
            t.setVelocity(h);
        }
        Vfx.shockwave(c, 0.5, 4, 7, 210, 210, 220);
        Vfx.debris(c, 4, 60);
        c.getWorld().spawnParticle(Particle.EXPLOSION, c, 1);
        Fx.puff(c.clone().add(0, 0.3, 0), Particle.CLOUD, 20, 1.2);
        Fx.sound(c, "item.mace.smash_ground_heavy", 1f, 1f);
    }

    /** Shapeshifter in Soul Bow form: instant arrow shot (it is a sword, so there is no draw). */
    public void shifterShot(Player p) {
        UUID id = p.getUniqueId();
        if (soulLock.getOrDefault(id, 0L) > System.currentTimeMillis()) {
            pl.mana.flash(p, "Soul Bow is recovering");
            return;
        }
        if (!pl.cooldowns.check(p, "shifter_bow")) return;
        if (volleyReady.contains(id)) {
            pl.cooldowns.start(p, "shifter_bow", 0.5);
            volley(p);
            return;
        }
        boolean creative = p.getGameMode() == GameMode.CREATIVE;
        if (!creative && !takeOne(p, Material.ARROW)) {
            pl.mana.flash(p, "No arrows");
            return;
        }
        pl.cooldowns.start(p, "shifter_bow", 0.5);
        Arrow a = p.launchProjectile(Arrow.class, p.getEyeLocation().getDirection().multiply(3.0));
        a.setDamage(2.0 * (1 + 0.05 * souls(p)));
        a.setCritical(true);
        Vfx.arrowTrail(a, 120, 255, 255);
        Anim.thrust(p, p.getInventory().getItemInMainHand(), 5, 1.0);
        a.setPickupStatus(creative ? AbstractArrow.PickupStatus.CREATIVE_ONLY : AbstractArrow.PickupStatus.ALLOWED);
        Fx.sound(p.getLocation(), "entity.arrow.shoot", 1f, 1f);
        Fx.puff(p.getEyeLocation().add(p.getEyeLocation().getDirection()), Particle.SOUL, 4, 0.2);
    }

    // ================================================================== Soul Bow

    public int souls(Player p) {
        Souls s = souls.get(p.getUniqueId());
        return s == null ? 0 : s.n;
    }

    /** Each kill (while holding the Soul Bow or Shapeshifter) fills the meter. */
    public void onKill(Player p, Location at) {
        Items.Id held = Items.idOf(p.getInventory().getItemInMainHand());
        if (held != Items.Id.SOUL_BOW && held != Items.Id.SHAPESHIFTER) return;
        Souls s = souls.computeIfAbsent(p.getUniqueId(), k -> new Souls());
        if (s.n >= 10) return;
        s.n++;
        s.last = System.currentTimeMillis();
        Fx.line(at.clone().add(0, 1, 0), p.getEyeLocation(), 120, 255, 255);
        Fx.puff(at.clone().add(0, 1, 0), Particle.SOUL, 8, 0.3);
        Fx.puff(p.getEyeLocation(), Particle.SOUL, 6, 0.4);
        if (s.n >= 10) {
            volleyReady.add(p.getUniqueId());
            p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 240, 1, false, true));
            p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 240, 1, false, true));
            pl.mana.flash(p, "Soul meter full! Speed II + Strength II (12s) - your next shot is a Ghost Volley");
            Fx.sound(p.getLocation(), "entity.wither.spawn", 0.5f, 1.8f);
            Vfx.helix(p, 1.0, 2.2, 40, 120, 255, 255);
            Vfx.shockwave(p.getLocation(), 0.3, 3, 8, 120, 255, 255);
        }
    }

    /** Real bow shots (Soul Bow, or any bow while you carry the skeleton trait). */
    public void onBowShoot(EntityShootBowEvent e, Player p, boolean soul, boolean skeleton) {
        UUID id = p.getUniqueId();
        if (soul) {
            if (soulLock.getOrDefault(id, 0L) > System.currentTimeMillis()) {
                e.setCancelled(true);
                pl.mana.flash(p, "Soul Bow is recovering");
                return;
            }
            if (volleyReady.contains(id)) {
                e.setCancelled(true);
                volley(p);
                return;
            }
        }
        int n = soul ? souls(p) : 0;
        double boost = 1 + 0.08 * n + (skeleton ? 0.3 : 0);
        if (e.getProjectile() instanceof AbstractArrow a) {
            if (soul) Vfx.arrowTrail(a, 120, 255, 255);
            double force = e.getForce();
            double eff = Math.min(1.0, force * boost);
            if (force > 0.05) a.setVelocity(a.getVelocity().multiply(eff / force));
            if (eff >= 1.0) a.setCritical(true);
            if (n > 0) a.setDamage(a.getDamage() * (1 + 0.05 * n));
        }
    }


    /** Ghost Volley: 7 piercing homing arrows (6 damage each) that burst on impact. */
    private void volley(Player p) {
        UUID id = p.getUniqueId();
        volleyReady.remove(id);
        Souls s = souls.get(id);
        if (s != null) s.n = 3; // keep a few souls after the volley
        soulLock.put(id, System.currentTimeMillis() + 1500);
        double range = pl.spells.senseActive(p) ? 32 : 16;
        Vector base = p.getEyeLocation().getDirection().normalize();
        for (int i = -3; i <= 3; i++) {
            Vector dir = base.clone().rotateAroundY(Math.toRadians(i * 8));
            Arrow a = p.launchProjectile(Arrow.class, dir.clone().multiply(3.0));
            a.setDamage(2.0); // 2.0 base x 3.0 speed = 6 damage
            a.setCritical(false);
            a.setPierceLevel(2);
            a.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            a.getPersistentDataContainer().set(Items.key("ghost"), PersistentDataType.BYTE, (byte) 1);
            homing(a, pickTarget(p, dir, range), 3.0);
        }
        Fx.sound(p.getLocation(), "entity.phantom.swoop", 1.2f, 1.4f);
        Vfx.castCircle(p.getLocation(), 2.0, 16, 120, 255, 255);
        Anim.orbit(p, p.getInventory().getItemInMainHand(), 12, 1.2, 1.0);
        Vfx.shockwave(p.getLocation(), 0.5, 4, 8, 120, 255, 255);
        Fx.puff(p.getEyeLocation(), Particle.SOUL, 25, 0.8);
        pl.mana.flash(p, "Ghost Volley!");
    }

    /** Ghost arrows burst into soul fire on impact, hurting other enemies nearby. */
    public void ghostBurst(Location at, Player p, Entity hit) {
        for (LivingEntity t : Fx.near(at, 2.5, p)) {
            if (hit != null && t.equals(hit)) continue;
            Fx.hurt(t, 3, p);
        }
        Fx.puff(at, Particle.SOUL, 10, 0.4);
        Fx.puff(at, Particle.END_ROD, 8, 0.3);
        Vfx.shockwave(at, 0.2, 2.2, 4, 120, 255, 255);
    }

    private LivingEntity pickTarget(Player p, Vector dir, double range) {
        LivingEntity best = null;
        double bestDot = 0.6;
        Vector d = dir.clone().normalize();
        for (LivingEntity t : Fx.near(p.getLocation(), range, p)) {
            if (!(t instanceof Enemy)) continue;
            Vector to = t.getEyeLocation().toVector().subtract(p.getEyeLocation().toVector());
            if (to.length() < 0.5) continue;
            double dot = to.normalize().dot(d);
            if (dot > bestDot) {
                bestDot = dot;
                best = t;
            }
        }
        return best;
    }

    private void homing(Arrow a, LivingEntity target, double speed) {
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!a.isValid() || a.isInBlock() || ++t > 100) {
                    if (a.isValid() && t > 100) a.remove();
                    cancel();
                    return;
                }
                if (target != null && target.isValid()) {
                    Vector want = target.getEyeLocation().toVector().subtract(a.getLocation().toVector());
                    if (want.lengthSquared() > 0.01) {
                        Vector v = a.getVelocity().multiply(0.6).add(want.normalize().multiply(speed * 0.4));
                        if (v.lengthSquared() > 0.01) a.setVelocity(v.normalize().multiply(speed));
                    }
                }
                Fx.dust(a.getLocation(), 170, 255, 255, 1.0f, 2, 0.05);
            }
        }.runTaskTimer(pl, 1L, 1L);
    }

    // ================================================================== Combo Whip

    public boolean comboFull(Player p) {
        long[] c = combo.get(p.getUniqueId());
        return c != null && System.currentTimeMillis() - c[1] <= 2000 && c[0] >= 5;
    }

    // ================================================================== melee on-hit effects

    private void heal(Player p, double amount) {
        AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
        double max = mh == null ? 20 : mh.getValue();
        p.setHealth(Math.min(max, p.getHealth() + amount));
    }

    /** Vampire Blade bleeding: up to 3 stacks, 1 damage per second per stack for 5s, refreshed on every hit. */
    private void applyBleed(LivingEntity victim, Player src) {
        long now = System.currentTimeMillis();
        Bleed b = bleeds.get(victim.getUniqueId());
        if (b == null) {
            b = new Bleed();
            b.nextDmg = now + 1000;
            bleeds.put(victim.getUniqueId(), b);
        }
        b.stacks = Math.min(3, b.stacks + 1);
        b.until = now + 5000;
        b.src = src;
        Location c = victim.getLocation().add(0, victim.getHeight() * 0.6, 0);
        Fx.dust(c, 160, 0, 10, 1.5f, 25, 0.35);
        victim.getWorld().spawnParticle(Particle.BLOCK, c, 18, 0.3, 0.4, 0.3, 0.1, Material.REDSTONE_BLOCK.createBlockData());
        pl.mana.flash(src, "Bleeding x" + b.stacks);
    }

    private void tickBleeds(long now) {
        Iterator<Map.Entry<UUID, Bleed>> it = bleeds.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Bleed> en = it.next();
            Bleed b = en.getValue();
            Entity ent = Bukkit.getEntity(en.getKey());
            if (!(ent instanceof LivingEntity le) || !le.isValid() || now >= b.until) {
                it.remove();
                continue;
            }
            if (now >= b.nextFx) {
                b.nextFx = now + 250;
                Location c = le.getLocation().add(0, le.getHeight() * 0.6, 0);
                Fx.dust(c, 150, 0, 10, 1.3f, 3 + b.stacks * 2, 0.3);
                le.getWorld().spawnParticle(Particle.BLOCK, c, 3, 0.25, 0.3, 0.25, 0.0, Material.REDSTONE_BLOCK.createBlockData());
                Fx.dust(le.getLocation().add(0, 0.1, 0), 120, 0, 0, 1.2f, 2, 0.2);
            }
            if (now >= b.nextDmg) {
                b.nextDmg = now + 1000;
                Vector keep = le.getVelocity();
                Fx.hurt(le, b.stacks, b.src);
                le.setVelocity(keep); // no knockback from bleed ticks
                if (b.src != null && b.src.isOnline()) heal(b.src, 0.5 * b.stacks);
            }
        }
    }

    /** Applies weapon-specific effects to a normal melee hit by a player. Changes e's damage. */
    public void meleeHit(EntityDamageByEntityEvent e, Player p, LivingEntity victim, Items.Kind k) {
        UUID id = p.getUniqueId();
        long now = System.currentTimeMillis();
        boolean attack = e.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK;
        double dmg = e.getDamage();

        if (k != null) {
            switch (k) {
                case VAMPIRE -> {
                    boolean night = Fx.isNight(p.getWorld());
                    if (night) dmg += 4;
                    if (attack) {
                        double h = night ? 3.0 : 1.0; // 1.5 hearts at night, 0.5 by day
                        if (surge.getOrDefault(id, 0L) > now) h *= 2;
                        heal(p, h);
                        Fx.dust(victim.getEyeLocation(), 180, 0, 0, 1.2f, 14, 0.4);
                        Fx.puff(p.getEyeLocation().add(0, 0.3, 0), Particle.HEART, 2, 0.3);
                        applyBleed(victim, p);
                        if (Anim.ready(p, "vampire", 250)) Anim.arcSlash(p, p.getInventory().getItemInMainHand(), 4, 70, -70, 1.6, 1.1);
                        Vfx.slashArc(p, 2.2, 200, 20, 40);
                    }
                }
                case DAGGERS -> {
                    Vector a = p.getLocation().getDirection().setY(0);
                    Vector v = victim.getLocation().getDirection().setY(0);
                    boolean behind = a.lengthSquared() > 0.01 && v.lengthSquared() > 0.01 && a.normalize().dot(v.normalize()) > 0.35;
                    boolean strike = shadowStrike.getOrDefault(id, 0L) > now;
                    if (behind || strike) {
                        dmg += pl.mana.sage(p) ? 6 : 4;
                        if (strike && attack) shadowStrike.remove(id);
                        Fx.puff(victim.getEyeLocation(), Particle.CRIT, 25, 0.4);
                        Fx.puff(victim.getEyeLocation(), Particle.LARGE_SMOKE, 8, 0.3);
                        Vfx.slashArc(p, 2.0, 140, 80, 200);
                        if (Anim.ready(p, "dagger", 250)) Anim.arcSlash(p, p.getInventory().getItemInMainHand(), 4, 60, -60, 1.5, 0.9);
                        Fx.sound(victim.getLocation(), "entity.player.attack.crit", 1f, 1.3f);
                    }
                }
                case WHIP -> {
                    long[] c = combo.computeIfAbsent(id, x -> new long[]{0, 0});
                    if (now - c[1] > 2000) c[0] = 0;
                    int bonus = (int) Math.min(5, c[0]);
                    dmg += bonus;
                    c[0]++;
                    c[1] = now;
                    Fx.puff(victim.getEyeLocation(), Particle.CRIT, 8 + bonus * 4, 0.4);
                    Fx.puff(victim.getEyeLocation(), Particle.SWEEP_ATTACK, 1, 0);
                    Vfx.slashArc(p, 3.0, 255, 220, 60);
                    if (Anim.ready(p, "whip", 250)) Anim.arcSlash(p, p.getInventory().getItemInMainHand(), 5, 90, -90, 2.2, 1.3);
                    if (bonus >= 5 && attack && pl.cooldowns.ready(p, "whip_finisher")) {
                        pl.cooldowns.start(p, "whip_finisher", 8);
                        c[0] = 0;
                        lash(p, victim);
                    }
                }
                case KATANA -> {
                    if (attack) {
                        ItemStack held = p.getInventory().getItemInMainHand();
                        Items.Element el = Items.mode(held);
                        int[] rgb = Vfx.elementRgb(el);
                        Vfx.slashArc(p, 2.4, rgb[0], rgb[1], rgb[2]);
                        if (Anim.ready(p, "katana", 250)) Anim.arcSlash(p, held, 4, -70, 70, 1.6, 1.1);
                        applyElement(p, victim, el, false);
                    }
                }
                case SCYTHE -> {
                    if (attack && pl.spells.consumeScytheBonus(p)) dmg += 4;
                }
                default -> { }
            }
        }

        // Great Sage: +15% on weak points (critical hits)
        if (pl.mana.sage(p) && !p.isOnGround() && p.getFallDistance() > 0) dmg *= 1.15;
        // Predator creeper trait
        if (attack && pl.spells.hasTrait(p, "CREEPER")) pl.spells.creeperBlast(p, victim);
        if (attack && k != null) {
            Anim.melee(p, p.getInventory().getItemInMainHand(), k);
            Vfx.melee(p, victim, k);
        }

        e.setDamage(dmg);
    }

    private void lash(Player p, LivingEntity center) {
        Location c = center.getLocation().add(0, 1, 0);
        for (LivingEntity t : Fx.near(c, 3, p)) {
            if (t.equals(center)) continue;
            Fx.hurt(t, 6, p);
        }
        Fx.puff(c, Particle.SWEEP_ATTACK, 6, 1.2);
        Vfx.shockwave(c.clone().subtract(0, 0.8, 0), 0.5, 3, 6, 255, 220, 60);
        Vfx.bolt(p.getEyeLocation(), c, 255, 230, 90);
        Anim.arcSlash(p, p.getInventory().getItemInMainHand(), 8, 100, -100, 2.6, 1.8);
        Fx.sound(c, "entity.player.attack.knockback", 1f, 1.5f);
        pl.mana.flash(p, "Whip finisher!");
    }

    /** Great Sage arrow headshot bonus. */
    public void arrowHit(EntityDamageByEntityEvent e, Player p, LivingEntity victim, AbstractArrow a) {
        if (pl.mana.sage(p) && a.getLocation().getY() > victim.getEyeLocation().getY() - 0.25) {
            e.setDamage(e.getDamage() * 1.15);
        }
    }

    public void clear(Player p) {
        UUID id = p.getUniqueId();
        charge.remove(id);
        axeFlying.remove(id);
        surge.remove(id);
        combo.remove(id);
        volleyReady.remove(id);
        soulLock.remove(id);
        shadowStrike.remove(id);
        stopHover(id);
    }
}
