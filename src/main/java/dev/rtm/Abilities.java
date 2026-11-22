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
                it.remove();
                continue;
            }
            double held = Math.min(2.0, (c[1] - c[0]) / 1000.0);
            if (now - c[1] > 350) {
                it.remove();
                slam(p, held / 2.0);
            } else {
                pl.mana.flash(p, "Slam charge " + (int) (held / 2.0 * 100) + "%");
                Fx.dust(p.getLocation().add(0, 0.1, 0), 150, 60, 220, 1.2f, 4, 0.5 + held * 0.4);
            }
        }
        for (Souls s : souls.values()) {
            if (s.n > 0 && s.n < 10 && now - s.last > 30000) s.n = 0;
        }
    }

    private void slam(Player p, double frac) {
        pl.cooldowns.start(p, "hammer_slam", 8);
        Location c = p.getLocation();
        double radius = 3 + 4 * frac;
        double dmg = 4 + 4 * frac;
        double up = 0.9 + 0.35 * frac;
        for (LivingEntity t : Fx.near(c, radius, p)) {
            Fx.hurt(t, dmg, p);
            t.setVelocity(new Vector(0, up, 0));
        }
        Block under = c.clone().subtract(0, 0.3, 0).getBlock();
        if (!under.getType().isAir()) {
            c.getWorld().spawnParticle(Particle.BLOCK, c, 60, radius / 2, 0.1, radius / 2, 0.1, under.getBlockData());
        }
        for (double r = 1; r <= radius; r += 1.0) Fx.ring(c.clone().add(0, 0.2, 0), r, (int) (r * 8), 150, 60, 220);
        Fx.puff(c, Particle.EXPLOSION, 1, 0.1);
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
        for (LivingEntity t : targets) pl.roots.apply(t, 4.0, Roots.Style.GRAVITY, 2.0, p);
        Fx.ring(p.getLocation().add(0, 0.2, 0), 5, 40, 130, 40, 220);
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
        Fx.line(p.getEyeLocation().subtract(0, 0.3, 0), t.getLocation().add(0, 1, 0), 150, 150, 150);
        Vector v = p.getLocation().toVector().subtract(t.getLocation().toVector());
        double d = v.length();
        if (d > 0.1) t.setVelocity(v.normalize().multiply(Math.min(2.2, 0.5 + d * 0.12)).setY(0.25));
        Fx.sound(p.getLocation(), "entity.fishing_bobber.retrieve", 1f, 0.8f);
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            if (!t.isValid() || t.getWorld() != p.getWorld() || t.getLocation().distance(p.getLocation()) > 5) return;
            Fx.hurt(t, 4, p);
            Fx.puff(t.getLocation().add(0, 1, 0), Particle.SWEEP_ATTACK, 1, 0.1);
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
                        finish();
                        return;
                    }
                    at.add(to.normalize().multiply(speed * 1.1));
                }
                disp.teleport(at);
                angle += 0.9;
                disp.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f((float) angle, 0f, 1f, 0f),
                        new Vector3f(1.2f, 1.2f, 1.2f), new AxisAngle4f()));
                if (flame) Fx.puff(at, Particle.SOUL_FIRE_FLAME, 2, 0.15);

                Set<UUID> hit = back ? hitBack : hitOut;
                for (LivingEntity t : Fx.near(at, 1.4, p)) {
                    if (hit.size() >= 5) break;
                    if (hit.add(t.getUniqueId())) {
                        Fx.hurt(t, 8, p);
                        if (flame) pl.spells.ignite(t, p);
                        Fx.puff(t.getLocation().add(0, 1, 0), Particle.CRIT, 8, 0.3);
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
        Items.Element next = Items.mode(item).next();
        Items.setMode(item, next);
        p.getInventory().setItemInMainHand(item);
        pl.mana.flash(p, "Katana element: " + next.label);
        Fx.sound(p.getLocation(), "block.amethyst_block.chime", 1f, 1.2f);
        Fx.puff(p.getEyeLocation(), Particle.ENCHANT, 20, 0.4);
    }

    public void earthHands(Player p) {
        if (!pl.cooldowns.check(p, "katana_earth")) return;
        LivingEntity t = Fx.target(p, 8);
        if (t == null) {
            pl.mana.flash(p, "Earth hands: no target within 8 blocks");
            return;
        }
        pl.cooldowns.start(p, "katana_earth", 12);
        Fx.hurt(t, 3, p);
        pl.roots.apply(t, 5.0, Roots.Style.EARTH, 0, p);
    }

    /** On-hit element effect. fromSpell = true forces lightning to chain and lets earth grab. */
    public void applyElement(Player p, LivingEntity t, Items.Element e, boolean fromSpell) {
        switch (e) {
            case FIRE -> {
                t.setFireTicks(80);
                Fx.puff(t.getLocation().add(0, 1, 0), Particle.FLAME, 12, 0.3);
            }
            case ICE -> {
                t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 1));
                Fx.puff(t.getLocation().add(0, 1, 0), Particle.SNOWFLAKE, 15, 0.4);
            }
            case LIGHTNING -> chain(p, t, fromSpell);
            case EARTH -> {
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
        Fx.line(t.getEyeLocation(), next.getEyeLocation(), 255, 240, 80);
        Fx.hurt(next, 4, p);
        Fx.sound(next.getLocation(), "entity.lightning_bolt.impact", 0.5f, 2f);
    }

    // ================================================================== Shadow Daggers

    public void dash(Player p) {
        if (!pl.cooldowns.check(p, "dagger_dash")) return;
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        RayTraceResult r = p.getWorld().rayTraceBlocks(eye, dir, 6, FluidCollisionMode.NEVER, true);
        double dist = r == null ? 6 : Math.max(0, r.getHitPosition().distance(eye.toVector()) - 0.8);
        Location dest = eye.clone().add(dir.clone().multiply(dist)).subtract(0, 1.62, 0);
        for (int i = 0; i < 3 && !(dest.getBlock().isPassable() && dest.clone().add(0, 1, 0).getBlock().isPassable()); i++) {
            dest.add(0, 1, 0);
        }
        if (dist < 1 || !(dest.getBlock().isPassable() && dest.clone().add(0, 1, 0).getBlock().isPassable())) {
            pl.mana.flash(p, "Shadow Dash: no room");
            return;
        }
        pl.cooldowns.start(p, "dagger_dash", 10);
        Fx.puff(p.getLocation().add(0, 1, 0), Particle.LARGE_SMOKE, 25, 0.4);
        dest.setYaw(p.getLocation().getYaw());
        dest.setPitch(p.getLocation().getPitch());
        p.teleport(dest);
        p.setFallDistance(0);
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 20, 0, false, false));
        Fx.puff(dest.clone().add(0, 1, 0), Particle.LARGE_SMOKE, 25, 0.4);
        Fx.sound(dest, "entity.enderman.teleport", 0.8f, 1.5f);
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
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        RayTraceResult r = p.getWorld().rayTrace(eye, dir, 4.5, FluidCollisionMode.NEVER, true, 0.5,
                en -> en instanceof LivingEntity && !en.equals(p) && !(en instanceof ArmorStand));
        Location at = r != null ? r.getHitPosition().toLocation(p.getWorld()) : eye.clone().add(dir.clone().multiply(3));
        explode(p, at, 3, 10, 5);
        if (blockDamage(p)) breakBlocks(at, 2);
    }

    /** Explosion that hurts and knocks back entities but never breaks blocks by itself. */
    public void explode(Player src, Location at, double radius, double dmg, double knockBlocks) {
        World w = at.getWorld();
        w.spawnParticle(Particle.EXPLOSION, at, 1);
        Fx.puff(at, Particle.LARGE_SMOKE, 12, 0.6);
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
        surge.put(p.getUniqueId(), System.currentTimeMillis() + 6000);
        p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 120, 1, false, true));
        Fx.dust(p.getLocation().add(0, 1, 0), 180, 0, 0, 1.6f, 30, 0.6);
        Fx.sound(p.getLocation(), "entity.ravager.roar", 0.7f, 1.4f);
        pl.mana.flash(p, "Blood Surge! Speed II and double lifesteal (6s)");
    }

    // ================================================================== Shapeshifter extras

    public void lunge(Player p) {
        if (!pl.cooldowns.use(p, "spear_lunge", 6)) return;
        Vector dir = p.getLocation().getDirection().setY(0.12).normalize().multiply(1.9);
        p.setVelocity(dir);
        Fx.sound(p.getLocation(), "item.trident.riptide_1", 1f, 1.2f);
        new BukkitRunnable() {
            int t = 0;
            final Set<UUID> hit = new HashSet<>();

            @Override
            public void run() {
                for (LivingEntity e : Fx.near(p.getLocation().add(0, 1, 0), 1.7, p)) {
                    if (hit.add(e.getUniqueId())) Fx.hurt(e, 6, p);
                }
                Fx.puff(p.getLocation().add(0, 1, 0), Particle.CRIT, 4, 0.3);
                if (++t >= 6) cancel();
            }
        }.runTaskTimer(pl, 0L, 1L);
    }

    public void smash(Player p) {
        if (!pl.cooldowns.use(p, "mace_smash", 10)) return;
        Location c = p.getLocation();
        for (LivingEntity t : Fx.near(c, 4, p)) {
            Fx.hurt(t, 8, p);
            Vector h = t.getLocation().toVector().subtract(c.toVector()).setY(0);
            if (h.lengthSquared() < 0.01) h = new Vector(1, 0, 0);
            h.normalize().multiply(0.8).setY(0.7);
            t.setVelocity(h);
        }
        for (double r = 1; r <= 4; r += 1) Fx.ring(c.clone().add(0, 0.2, 0), r, (int) (r * 8), 200, 200, 200);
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
        a.setDamage(2.0 * (1 + 0.03 * souls(p)));
        a.setCritical(true);
        a.setPickupStatus(creative ? AbstractArrow.PickupStatus.CREATIVE_ONLY : AbstractArrow.PickupStatus.ALLOWED);
        Fx.sound(p.getLocation(), "entity.arrow.shoot", 1f, 1f);
    }

    // ================================================================== Soul Bow

    public int souls(Player p) {
        Souls s = souls.get(p.getUniqueId());
        return s == null ? 0 : s.n;
    }

    /** Each kill (while holding the Soul Bow or Shapeshifter) fills the meter. */
    public void onKill(Player p) {
        Items.Id held = Items.idOf(p.getInventory().getItemInMainHand());
        if (held != Items.Id.SOUL_BOW && held != Items.Id.SHAPESHIFTER) return;
        Souls s = souls.computeIfAbsent(p.getUniqueId(), k -> new Souls());
        if (s.n >= 10) return;
        s.n++;
        s.last = System.currentTimeMillis();
        Fx.puff(p.getEyeLocation(), Particle.SOUL, 6, 0.4);
        if (s.n >= 10) {
            volleyReady.add(p.getUniqueId());
            p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 200, 1, false, true));
            p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 200, 0, false, true));
            pl.mana.flash(p, "Soul meter full! Speed II + Strength I - your next shot is a Ghost Volley");
            Fx.sound(p.getLocation(), "entity.wither.spawn", 0.5f, 1.8f);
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
        double boost = 1 + 0.05 * n + (skeleton ? 0.3 : 0);
        if (e.getProjectile() instanceof AbstractArrow a) {
            double force = e.getForce();
            double eff = Math.min(1.0, force * boost);
            if (force > 0.05) a.setVelocity(a.getVelocity().multiply(eff / force));
            if (eff >= 1.0) a.setCritical(true);
            if (n > 0) a.setDamage(a.getDamage() * (1 + 0.03 * n));
        }
    }

    private void volley(Player p) {
        UUID id = p.getUniqueId();
        volleyReady.remove(id);
        Souls s = souls.get(id);
        if (s != null) s.n = 0;
        soulLock.put(id, System.currentTimeMillis() + 3000);
        double range = pl.spells.senseActive(p) ? 24 : 12;
        Vector base = p.getEyeLocation().getDirection().normalize();
        for (int i = -2; i <= 2; i++) {
            Vector dir = base.clone().rotateAroundY(Math.toRadians(i * 9));
            Arrow a = p.launchProjectile(Arrow.class, dir.clone().multiply(2.5));
            a.setDamage(2.0); // 2.0 base x 2.5 speed = 5 damage
            a.setCritical(false);
            a.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            homing(a, pickTarget(p, dir, range), 2.5);
        }
        Fx.sound(p.getLocation(), "entity.phantom.swoop", 1.2f, 1.4f);
        pl.mana.flash(p, "Ghost Volley!");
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
                        Fx.dust(victim.getEyeLocation(), 180, 0, 0, 1.2f, 6, 0.3);
                    }
                }
                case DAGGERS -> {
                    Vector a = p.getLocation().getDirection().setY(0);
                    Vector v = victim.getLocation().getDirection().setY(0);
                    if (a.lengthSquared() > 0.01 && v.lengthSquared() > 0.01 && a.normalize().dot(v.normalize()) > 0.35) {
                        dmg += pl.mana.sage(p) ? 6 : 4;
                        Fx.puff(victim.getEyeLocation(), Particle.CRIT, 12, 0.3);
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
                    if (bonus >= 5 && attack && pl.cooldowns.ready(p, "whip_finisher")) {
                        pl.cooldowns.start(p, "whip_finisher", 8);
                        c[0] = 0;
                        lash(p, victim);
                    }
                }
                case KATANA -> {
                    if (attack) {
                        ItemStack held = p.getInventory().getItemInMainHand();
                        applyElement(p, victim, Items.mode(held), false);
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

        e.setDamage(dmg);
    }

    private void lash(Player p, LivingEntity center) {
        Location c = center.getLocation().add(0, 1, 0);
        for (LivingEntity t : Fx.near(c, 3, p)) {
            if (t.equals(center)) continue;
            Fx.hurt(t, 6, p);
        }
        Fx.puff(c, Particle.SWEEP_ATTACK, 6, 1.2);
        Fx.ring(c.clone().subtract(0, 0.8, 0), 3, 24, 255, 220, 60);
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
    }
}
