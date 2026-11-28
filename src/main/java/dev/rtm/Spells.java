package dev.rtm;

import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.entity.AbstractSkeleton;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Spider;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** All spells. Weapon spells are cast with F while holding their weapon; every spell can also be cast with the Mana Wand or /rtm:cast. */
public final class Spells {

    public enum Spell {
        PREDATOR("Predator", 20, 10, false),
        GREAT_SAGE("Great Sage", 0, 0, false),
        WATER_BLADE("Water Blade", 15, 3, false),
        STICKY_THREAD("Sticky Steel Thread", 20, 10, false),
        BLACK_LIGHTNING("Black Lightning", 40, 15, false),
        MAGIC_SENSE("Magic Sense", 10, 20, false),
        SLIME_FORM("Slime Form", 50, 60, false),
        BLACK_FLAME("Black Flame", 60, 25, false),
        GRAVITY_COLLAPSE("Gravity Collapse", 100, 120, false),
        MANA_CANNON("Mana Cannon", 45, 20, false),
        // sword-free utility spells
        BLINK("Blink", 25, 8, true),
        MEND("Mend", 35, 15, true),
        MANA_SHIELD("Mana Shield", 30, 20, true),
        ARCANE_BOLT("Arcane Bolt", 15, 2, true);

        public final String label;
        public final int cost;
        public final int cd;
        /** Utility spells are not tied to a weapon and never get the no-weapon surcharge. */
        public final boolean util;

        Spell(String label, int cost, int cd, boolean util) {
            this.label = label;
            this.cost = cost;
            this.cd = cd;
            this.util = util;
        }

        public static Spell byName(String n) {
            String k = n.toUpperCase().replace(' ', '_').replace('-', '_');
            for (Spell s : values()) if (s.name().equals(k)) return s;
            return null;
        }
    }

    /** Spells the Mana Wand and /rtm:cast can use. Weapon spells only work with their own weapon. */
    public static final java.util.List<Spell> WAND = java.util.List.of(Spell.BLINK, Spell.MEND, Spell.MANA_SHIELD, Spell.ARCANE_BOLT);

    /** Kept for the HUD: sword-free spells always cost their listed mana. */

    public static double surcharge(Spell s) {
        return 1.0;
    }

    private record Trait(String type, long until) { }

    private static final class Flame {
        long until;
        Player src;
        long nextDmg;
    }

    private record Spread(LivingEntity e, Player src) { }

    private final RtmSwords pl;
    private final NamespacedKey scaleKey;
    private final Map<UUID, Long> slimeUntil = new HashMap<>();
    private final Map<UUID, Long> senseUntil = new HashMap<>();
    private final Map<UUID, Long> cannonFree = new HashMap<>();
    private final Map<UUID, Long> scytheBonus = new HashMap<>();
    private final Map<UUID, Long> flameArmed = new HashMap<>();
    private final Map<UUID, Trait> traits = new HashMap<>();
    private final Map<UUID, Flame> flames = new HashMap<>();
    private final Map<UUID, Long> creeperIcd = new HashMap<>();

    Spells(RtmSwords pl) {
        this.pl = pl;
        this.scaleKey = new NamespacedKey(pl, "slime_scale");
    }

    // ------------------------------------------------------------------ entry points

    public static Spell forKind(Items.Kind k) {
        if (k == null) return null;
        return switch (k) {
            case HAMMER -> Spell.GRAVITY_COLLAPSE;
            case SCYTHE -> Spell.STICKY_THREAD;
            case BOW -> Spell.MAGIC_SENSE;
            case KATANA -> Spell.WATER_BLADE;
            case AXE -> Spell.BLACK_FLAME;
            case DAGGERS -> Spell.GREAT_SAGE;
            case GAUNTLET -> Spell.MANA_CANNON;
            case VAMPIRE -> Spell.PREDATOR;
            case WHIP -> Spell.BLACK_LIGHTNING;
            default -> null;
        };
    }

    /** F pressed while holding a weapon. */
    public void castFromItem(Player p, ItemStack held, boolean sneak) {
        Items.Id id = Items.idOf(held);
        if (id == null) return;
        if (id == Items.Id.MANA_WAND) {
            wandCast(p, held, sneak);
            return;
        }
        Items.Kind k = Items.kindOf(held);
        Spell s = forKind(k);
        if (id == Items.Id.SHAPESHIFTER && (sneak || s == null)) s = Spell.SLIME_FORM;
        if (s == null) return;
        cast(p, s, held, k, false);
    }

    /** Mana Wand: right-click casts the selected spell, sneak + right-click selects the next one. */
    public void wandCast(Player p, ItemStack wand, boolean selectNext) {
        int n = WAND.size();
        if (selectNext) {
            int i = Math.floorMod(Items.wandIndex(wand) + 1, n);
            Items.setWandIndex(wand, i);
            p.getInventory().setItemInMainHand(wand);
            pl.mana.flash(p, "Wand spell: " + WAND.get(i).label);
            Fx.sound(p.getLocation(), "block.amethyst_block.chime", 1f, 1.5f);
            Anim.orbit(p, wand, 6, 0.6, 0.8);
            return;
        }
        cast(p, Items.wandSpell(wand), wand, Items.Kind.WAND, true);
    }

    public void wandPrevious(Player p, ItemStack wand) {
        int n = WAND.size();
        int i = Math.floorMod(Items.wandIndex(wand) - 1, n);
        Items.setWandIndex(wand, i);
        p.getInventory().setItemInMainHand(wand);
        pl.mana.flash(p, "Wand spell: " + WAND.get(i).label);
        Fx.sound(p.getLocation(), "block.amethyst_block.chime", 1f, 1.2f);
        Anim.orbit(p, wand, 6, 0.6, 0.8);
    }

    /**
     * Core cast routine. "free" means the spell is not coming from its own weapon (wand or command),
     * so weapon spells cost 25% more and skip weapon-only bonuses.
     */
    public boolean cast(Player p, Spell s, ItemStack held, Items.Kind k, boolean free) {
        Mana mana = pl.mana;
        Cooldowns cd = pl.cooldowns;

        if (free && !s.util) {
            mana.flash(p, s.label + " can only be cast with its own weapon");
            return false;
        }

        if (s == Spell.GREAT_SAGE) {
            boolean on = !mana.sage(p);
            if (on && mana.get(p) < 4) {
                mana.flash(p, "Not enough mana for Great Sage");
                return false;
            }
            mana.setSage(p, on);
            mana.flash(p, "Great Sage " + (on ? "ON  (2 mana/s)" : "OFF"));
            Fx.sound(p.getLocation(), "block.beacon.activate", 0.7f, on ? 1.6f : 0.8f);
            Fx.puff(p.getEyeLocation(), Particle.ENCHANT, 25, 0.5);
            Vfx.castCircle(p.getLocation(), 1.6, 16, 255, 220, 90);
            return true;
        }

        String key = "spell_" + s.name().toLowerCase();
        if (!cd.check(p, key)) return false;

        boolean full = s == Spell.GRAVITY_COLLAPSE;
        if (full && mana.get(p) < mana.max(p) - 0.5) {
            mana.flash(p, "Gravity Collapse needs full mana");
            return false;
        }
        double cost = full ? mana.max(p) : s.cost * (free ? surcharge(s) : 1.0);

        double manaBefore = mana.get(p);
        double hpBefore = p.getHealth();
        if (!mana.spend(p, Math.ceil(cost), !full)) return false;

        boolean ok = switch (s) {
            case PREDATOR -> predator(p, k == Items.Kind.VAMPIRE);
            case WATER_BLADE -> waterBlade(p, k == Items.Kind.KATANA ? Items.mode(held) : null);
            case STICKY_THREAD -> stickyThread(p, k == Items.Kind.SCYTHE);
            case BLACK_LIGHTNING -> blackLightning(p);
            case MAGIC_SENSE -> magicSense(p);
            case SLIME_FORM -> slimeForm(p);
            case BLACK_FLAME -> blackFlame(p, k == Items.Kind.AXE);
            case GRAVITY_COLLAPSE -> gravityCollapse(p);
            case MANA_CANNON -> manaCannon(p);
            case BLINK -> blink(p);
            case MEND -> mend(p);
            case MANA_SHIELD -> manaShield(p);
            case ARCANE_BOLT -> arcaneBolt(p);
            default -> false;
        };

        if (!ok) { // refund
            mana.set(p, manaBefore);
            AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
            double cap = mh == null ? 20 : mh.getValue();
            p.setHealth(Math.max(1.0, Math.min(hpBefore, cap)));
            return false;
        }
        if (held != null && !held.getType().isAir()) Anim.orbit(p, held, 10, 1.0, 0.9);
        int[] col = Vfx.spellRgb(s);
        Vfx.castCircle(p.getLocation(), 1.6, 16, col[0], col[1], col[2]);
        cd.start(p, key, s.cd);
        return true;
    }

    // ------------------------------------------------------------------ the spells

    private boolean predator(Player p, boolean vampire) {
        LivingEntity t = Fx.target(p, 6);
        if (t == null || t instanceof Player) {
            pl.mana.flash(p, "Predator: no mob in reach");
            return false;
        }
        AttributeInstance mh = t.getAttribute(Attribute.MAX_HEALTH);
        double max = mh == null ? 20 : mh.getValue();
        if (Fx.isBoss(t) || t.getHealth() > max * 0.3) {
            pl.mana.flash(p, "Predator: target must be under 30% health");
            return false;
        }
        String type = null;
        if (t instanceof Spider) type = "SPIDER";
        else if (t instanceof Creeper) type = "CREEPER";
        else if (t instanceof AbstractSkeleton) type = "SKELETON";

        Location tl = t.getLocation().add(0, 1, 0);
        Fx.hurt(t, 10000, p);
        pl.mana.add(p, 15);
        Fx.line(tl, p.getEyeLocation(), 60, 255, 160);
        Vfx.helix(p, 0.9, 2.0, 20, 60, 255, 160);
        Fx.puff(tl, Particle.SOUL, 20, 0.5);
        Fx.sound(p.getLocation(), "entity.generic.eat", 1f, 0.6f);

        if (type != null) {
            traits.put(p.getUniqueId(), new Trait(type, System.currentTimeMillis() + 60000));
            pl.mana.flash(p, "Predator: gained " + type.toLowerCase() + " trait (60s)");
        }
        if (vampire) {
            double heal = Fx.isNight(p.getWorld()) ? 12 : 6;
            AttributeInstance pm = p.getAttribute(Attribute.MAX_HEALTH);
            p.setHealth(Math.min(pm == null ? 20 : pm.getValue(), p.getHealth() + heal));
        }
        return true;
    }

    private boolean waterBlade(Player p, Items.Element element) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        Set<UUID> hit = new HashSet<>();
        Location pt = eye.clone();
        for (int i = 0; i < 30; i++) {
            pt.add(dir.clone().multiply(0.5));
            if (!pt.getBlock().isPassable()) break;
            if (i % 6 == 0) Fx.puff(pt, Particle.SPLASH, 2, 0.1);
            if (hit.size() >= 3) continue;
            for (LivingEntity t : Fx.near(pt, 1.0, p)) {
                if (hit.size() >= 3) break;
                if (hit.add(t.getUniqueId())) {
                    Fx.hurt(t, 6, p);
                    if (element != null) pl.abilities.applyElement(p, t, element, true);
                }
            }
        }
        Fx.sound(eye, "entity.player.attack.sweep", 1f, 1.4f);
        Vfx.wave(p, 60, 140, 255, 15);
        Vfx.slashArc(p, 3.5, 60, 140, 255);
        Vfx.slashArc(p, 2.5, 150, 210, 255);
        Fx.puff(eye.clone().add(dir.clone().multiply(2)), Particle.SPLASH, 30, 0.6);
        return true;
    }

    private boolean stickyThread(Player p, boolean scythe) {
        LivingEntity t = Fx.target(p, 12);
        if (t == null) {
            pl.mana.flash(p, "No target within 12 blocks");
            return false;
        }
        Fx.line(p.getEyeLocation().subtract(0, 0.3, 0), t.getEyeLocation(), 255, 255, 255);
        Location tl = t.getLocation();
        Vector toP = p.getLocation().toVector().subtract(tl.toVector());
        double dist = toP.length();
        if (dist > 4) {
            Location dest = tl.clone().add(toP.normalize().multiply(3));
            if (dest.getBlock().isPassable() && dest.clone().add(0, 1, 0).getBlock().isPassable()) t.teleport(dest);
        }
        pl.roots.apply(t, 3.0, Roots.Style.WEB, 0, p);
        Fx.puff(t.getLocation().add(0, 1, 0), Particle.CLOUD, 25, 0.5);
        Vfx.shockwave(t.getLocation(), 0.3, 2, 6, 240, 240, 240);
        if (scythe) scytheBonus.put(p.getUniqueId(), System.currentTimeMillis() + 8000);
        return true;
    }


    private boolean blackLightning(Player p) {
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        RayTraceResult r = w.rayTrace(eye, eye.getDirection(), 25, FluidCollisionMode.NEVER, true, 0.6,
                en -> en instanceof LivingEntity && !en.equals(p));
        Location hit;
        if (r != null) {
            hit = r.getHitPosition().toLocation(w);
        } else {
            hit = eye.clone().add(eye.getDirection().multiply(20));
            RayTraceResult g = w.rayTraceBlocks(hit, new Vector(0, -1, 0), 30, FluidCollisionMode.NEVER, true);
            if (g != null) hit = g.getHitPosition().toLocation(w);
        }
        final Location at = hit;
        final double radius = pl.abilities.comboFull(p) ? 5 : 3;

        // the main bolt: a real black lightning bolt dropped from the sky
        BlackBolt.strike(at, 1.0);
        for (LivingEntity t : Fx.near(at, radius, p)) {
            Fx.hurt(t, 10, p);
            pl.roots.apply(t, 2.0, Roots.Style.STUN, 0, p);
        }

        // two follow-up bolts land nearby
        java.util.concurrent.ThreadLocalRandom rnd = java.util.concurrent.ThreadLocalRandom.current();
        for (int i = 1; i <= 2; i++) {
            final double ox = (rnd.nextDouble() - 0.5) * radius * 2.4;
            final double oz = (rnd.nextDouble() - 0.5) * radius * 2.4;
            Bukkit.getScheduler().runTaskLater(pl, () -> {
                Location l2 = at.clone().add(ox, 0, oz);
                BlackBolt.strike(l2, 0.8);
                for (LivingEntity t : Fx.near(l2, 2.5, p)) Fx.hurt(t, 4, p);
            }, 4L * i);
        }
        return true;
    }

    private boolean magicSense(Player p) {
        int n = 0;
        for (LivingEntity t : Fx.near(p.getLocation(), 30, p)) {
            if (t instanceof Player) continue;
            t.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 200, 0, false, false));
            n++;
        }
        senseUntil.put(p.getUniqueId(), System.currentTimeMillis() + 10000);
        pl.mana.flash(p, "Magic Sense: " + n + " creatures revealed");
        Fx.sound(p.getLocation(), "block.beacon.ambient", 1f, 1.8f);
        Vfx.shockwave(p.getLocation(), 1, 30, 24, 120, 255, 255);
        Vfx.shockwave(p.getLocation(), 0.5, 15, 14, 200, 255, 255);
        Fx.puff(p.getEyeLocation(), Particle.ENCHANT, 40, 0.8);
        return true;
    }

    private boolean slimeForm(Player p) {
        slimeUntil.put(p.getUniqueId(), System.currentTimeMillis() + 15000);
        AttributeInstance sc = p.getAttribute(Attribute.SCALE);
        if (sc != null) {
            removeScale(p);
            sc.addTransientModifier(new AttributeModifier(scaleKey, -0.5, AttributeModifier.Operation.ADD_SCALAR));
        }
        Fx.sound(p.getLocation(), "entity.slime.squish", 1f, 1f);
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 15 * 20 + 10, 0, false, false));
        pl.slimeBody.start(p);
        Fx.puff(p.getLocation().add(0, 0.5, 0), Particle.HAPPY_VILLAGER, 25, 0.5);
        Vfx.shockwave(p.getLocation(), 0.3, 3, 8, 70, 160, 255);
        Vfx.helix(p, 0.7, 1.2, 20, 110, 190, 255);
        pl.mana.flash(p, "You are a slime! Half damage, no fall damage, tiny (15s)");
        return true;
    }

    private boolean blackFlame(Player p, boolean axe) {
        if (axe) {
            flameArmed.put(p.getUniqueId(), System.currentTimeMillis() + 15000);
            pl.mana.flash(p, "Your axe is wreathed in black flame - throw it!");
            Fx.sound(p.getLocation(), "entity.blaze.shoot", 1f, 0.5f);
            Fx.puff(p.getEyeLocation(), Particle.SOUL_FIRE_FLAME, 20, 0.4);
            Vfx.helix(p, 0.9, 2.2, 30, 15, 15, 20);
            return true;
        }
        LivingEntity t = Fx.target(p, 20);
        if (t == null) {
            pl.mana.flash(p, "Black Flame: no target within 20 blocks");
            return false;
        }
        ignite(t, p);
        Fx.line(p.getEyeLocation().subtract(0, 0.3, 0), t.getEyeLocation(), 20, 20, 20);
        Fx.sound(t.getLocation(), "entity.blaze.shoot", 1f, 0.5f);
        Vfx.column(t.getLocation(), 2.5, 10, 10, 15);
        Fx.puff(t.getLocation().add(0, 1, 0), Particle.SOUL_FIRE_FLAME, 30, 0.5);
        return true;
    }

    private boolean gravityCollapse(Player p) {
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        RayTraceResult r = w.rayTraceBlocks(eye, dir, 12, FluidCollisionMode.NEVER, true);
        final Location center = (r != null ? r.getHitPosition().toLocation(w) : eye.clone().add(dir.clone().multiply(8))).add(0, 1, 0);

        List<LivingEntity> targets = Fx.near(center, 10, p);
        pl.mana.set(p, 0);
        p.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 100, 0, false, true));
        Fx.sound(center, "entity.warden.sonic_charge", 1.5f, 0.6f);
        Vfx.meteors(center, 7, 12);

        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                t++;
                double rad = Math.max(0.5, 10.0 - t * 0.8);
                Vfx.sphere(center, rad, 40, 25, 0, 45);
                Vfx.sphere(center, rad * 0.7, 24, 70, 15, 120);
                Vfx.accretion(center, rad, t, targets);
                Fx.dust(center, 10, 0, 20, 2.5f, 8, 0.3);
                for (LivingEntity e : targets) {
                    if (!e.isValid() || e.getWorld() != center.getWorld()) continue;
                    Vector v = center.toVector().subtract(e.getLocation().toVector());
                    double d = v.length();
                    if (d > 0.5) e.setVelocity(v.normalize().multiply(Math.min(1.2, d * 0.35)));
                }
                if (t >= 12) {
                    cancel();
                    Fx.puff(center, Particle.EXPLOSION, 3, 1.0);
                    center.getWorld().spawnParticle(Particle.EXPLOSION_EMITTER, center, 2, 0.5, 0.5, 0.5, 0);
                    Vfx.shockwave(center, 1, 10, 10, 60, 10, 100);
                    Fx.sound(center, "entity.generic.explode", 1.5f, 0.6f);
                    for (LivingEntity e : targets) {
                        if (!e.isValid() || e.getWorld() != center.getWorld()) continue;
                        if (e.getLocation().distance(center) > 4.5) continue;
                        double dmg = 20 + (pl.roots.isPinned(e, Roots.Style.GRAVITY) ? 10 : 0);
                        Fx.hurt(e, dmg, p);
                    }
                }
            }
        }.runTaskTimer(pl, 0L, 1L);
        return true;
    }

    private boolean manaCannon(Player p) {
        Location start = p.getEyeLocation();
        Vector dir = start.getDirection().normalize();
        Fx.sound(start, "entity.blaze.shoot", 1f, 0.6f);
        Fx.puff(start.clone().add(dir), Particle.END_ROD, 15, 0.3);
        new BukkitRunnable() {
            final Location at = start.clone().add(dir.clone().multiply(1.0));
            int steps = 0;

            @Override
            public void run() {
                for (int i = 0; i < 2; i++) {
                    at.add(dir.clone().multiply(0.5));
                    boolean hitEntity = !Fx.near(at, 1.0, p).isEmpty();
                    if (!at.getBlock().isPassable() || hitEntity || ++steps >= 40) {
                        detonate();
                        return;
                    }
                    Fx.dust(at, 90, 170, 255, 2.0f, 3, 0.1);
                    Fx.puff(at, Particle.END_ROD, 1, 0.05);
                    double ang = steps * 0.9;
                    Fx.dust(at.clone().add(Math.cos(ang) * 0.5, Math.sin(ang) * 0.5, 0), 140, 210, 255, 1.2f, 1, 0);
                }
            }

            private void detonate() {
                cancel();
                pl.abilities.explode(p, at, 3, 14, 8);
                cannonFree.put(p.getUniqueId(), System.currentTimeMillis() + 10000L);
            }
        }.runTaskTimer(pl, 0L, 1L);
        return true;
    }

    // ---- sword-free utility spells

    private boolean blink(Player p) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        RayTraceResult r = p.getWorld().rayTraceBlocks(eye, dir, 12, FluidCollisionMode.NEVER, true);
        double dist = r == null ? 12 : Math.max(0, r.getHitPosition().distance(eye.toVector()) - 0.8);
        if (dist < 1.5) {
            pl.mana.flash(p, "Blink: something is in the way");
            return false;
        }
        Location dest = eye.clone().add(dir.multiply(dist)).subtract(0, 1.62, 0);
        for (int i = 0; i < 3 && !(dest.getBlock().isPassable() && dest.clone().add(0, 1, 0).getBlock().isPassable()); i++) {
            dest.add(0, 1, 0);
        }
        if (!(dest.getBlock().isPassable() && dest.clone().add(0, 1, 0).getBlock().isPassable())) {
            pl.mana.flash(p, "Blink: no room to land");
            return false;
        }
        Fx.line(p.getLocation().add(0, 1, 0), dest.clone().add(0, 1, 0), 170, 90, 255);
        Fx.puff(p.getLocation().add(0, 1, 0), Particle.PORTAL, 40, 0.5);
        dest.setYaw(p.getLocation().getYaw());
        dest.setPitch(p.getLocation().getPitch());
        p.teleport(dest);
        p.setFallDistance(0);
        Fx.puff(dest.clone().add(0, 1, 0), Particle.REVERSE_PORTAL, 40, 0.5);
        Fx.sound(dest, "entity.enderman.teleport", 1f, 1.2f);
        return true;
    }

    private boolean arcaneBolt(Player p) {
        Location start = p.getEyeLocation();
        Vector dir = start.getDirection().normalize();
        Fx.sound(start, "entity.evoker.cast_spell", 1f, 1.6f);
        Fx.puff(start.clone().add(dir), Particle.END_ROD, 12, 0.25);
        new BukkitRunnable() {
            final Location at = start.clone().add(dir.clone().multiply(0.8));
            int steps = 0;

            @Override
            public void run() {
                for (int i = 0; i < 3; i++) {
                    at.add(dir.clone().multiply(0.5));
                    Fx.dust(at, 120, 170, 255, 1.6f, 2, 0.05);
                    Fx.puff(at, Particle.END_ROD, 1, 0.02);
                    List<LivingEntity> hit = Fx.near(at, 0.9, p);
                    if (!hit.isEmpty()) {
                        Fx.hurt(hit.get(0), 7, p);
                        impact();
                        return;
                    }
                    if (!at.getBlock().isPassable() || ++steps >= 50) {
                        impact();
                        return;
                    }
                }
            }

            private void impact() {
                cancel();
                Fx.puff(at, Particle.END_ROD, 25, 0.5);
                Fx.puff(at, Particle.CRIT, 15, 0.4);
                Vfx.shockwave(at, 0.2, 1.6, 4, 120, 170, 255);
                Fx.sound(at, "entity.generic.explode", 0.5f, 1.8f);
            }
        }.runTaskTimer(pl, 0L, 1L);
        return true;
    }

    private boolean mend(Player p) {
        AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
        double max = mh == null ? 20 : mh.getValue();
        if (p.getHealth() >= max) {
            pl.mana.flash(p, "Mend: you are already at full health");
            return false;
        }
        p.setHealth(Math.min(max, p.getHealth() + 12));
        Fx.puff(p.getLocation().add(0, 1, 0), Particle.HAPPY_VILLAGER, 30, 0.5);
        Vfx.helix(p, 0.8, 2.2, 30, 90, 255, 120);
        Fx.puff(p.getEyeLocation(), Particle.HEART, 8, 0.6);
        Fx.sound(p.getLocation(), "entity.player.levelup", 0.8f, 1.4f);
        return true;
    }

    private boolean manaShield(Player p) {
        p.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 200, 2, false, true));
        p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 200, 0, false, false));
        Vfx.shield(p, 200, 70, 130, 255);
        Vfx.shockwave(p.getLocation(), 0.3, 2.5, 6, 70, 130, 255);
        Fx.sound(p.getLocation(), "block.beacon.activate", 1f, 1.5f);
        pl.mana.flash(p, "Mana Shield: +6 hearts of absorption for 10s");
        return true;
    }

    // ------------------------------------------------------------------ black flame

    public void ignite(LivingEntity t, Player src) {
        Flame f = flames.get(t.getUniqueId());
        if (f == null) {
            f = new Flame();
            f.nextDmg = System.currentTimeMillis() + 1000;
            flames.put(t.getUniqueId(), f);
        }
        f.until = System.currentTimeMillis() + 6000;
        f.src = src;
    }

    /** True (and consumed) if the player's axe was armed with Black Flame. */
    public boolean consumeFlame(Player p) {
        Long u = flameArmed.remove(p.getUniqueId());
        return u != null && u > System.currentTimeMillis();
    }

    // ------------------------------------------------------------------ state queries

    public boolean slimeActive(Player p) {
        return slimeUntil.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis();
    }

    public long slimeLeft(Player p) {
        long l = slimeUntil.getOrDefault(p.getUniqueId(), 0L) - System.currentTimeMillis();
        return l > 0 ? (l + 999) / 1000 : 0;
    }

    public boolean senseActive(Player p) {
        return senseUntil.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis();
    }

    public boolean cannonFree(Player p) {
        return cannonFree.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis();
    }

    /** True once if the Sticky Steel Thread bonus is active. */
    public boolean consumeScytheBonus(Player p) {
        Long u = scytheBonus.remove(p.getUniqueId());
        return u != null && u > System.currentTimeMillis();
    }

    public boolean hasTrait(Player p, String type) {
        Trait t = traits.get(p.getUniqueId());
        return t != null && t.type().equals(type) && t.until() > System.currentTimeMillis();
    }

    /** Creeper trait: small blast on hit, with a 1.5s internal cooldown. */
    public void creeperBlast(Player p, LivingEntity victim) {
        long now = System.currentTimeMillis();
        if (creeperIcd.getOrDefault(p.getUniqueId(), 0L) > now) return;
        creeperIcd.put(p.getUniqueId(), now + 1500);
        Location at = victim.getLocation().add(0, 1, 0);
        Fx.puff(at, Particle.EXPLOSION, 1, 0.1);
        Fx.sound(at, "entity.generic.explode", 0.6f, 1.4f);
        for (LivingEntity t : Fx.near(at, 2.0, p)) {
            if (t.equals(victim)) continue;
            Fx.hurt(t, 3, p);
        }
    }

    // ------------------------------------------------------------------ ticking

    private void removeScale(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.SCALE);
        if (a == null) return;
        for (AttributeModifier m : new ArrayList<>(a.getModifiers())) {
            if (m.getKey().equals(scaleKey)) a.removeModifier(m);
        }
    }

    public void endSlime(Player p) {
        slimeUntil.remove(p.getUniqueId());
        removeScale(p);
        pl.slimeBody.stop(p);
        p.removePotionEffect(PotionEffectType.INVISIBILITY);
    }

    /** Every 10 ticks: slime form, traits, black flames. */
    public void tick() {
        long now = System.currentTimeMillis();

        Iterator<Map.Entry<UUID, Long>> it = slimeUntil.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Long> en = it.next();
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null) {
                it.remove();
                continue;
            }
            if (now >= en.getValue()) {
                it.remove();
                removeScale(p);
                pl.slimeBody.stop(p);
                p.removePotionEffect(PotionEffectType.INVISIBILITY);
                pl.mana.flash(p, "Slime Form ended");
            } else {
                p.setFallDistance(0);
                Fx.dust(p.getLocation().add(0, 0.3, 0), 80, 170, 255, 1.2f, 2, 0.3);
            }
        }

        traits.values().removeIf(t -> now >= t.until());

        List<Spread> spread = new ArrayList<>();
        Iterator<Map.Entry<UUID, Flame>> fi = flames.entrySet().iterator();
        while (fi.hasNext()) {
            Map.Entry<UUID, Flame> en = fi.next();
            Flame f = en.getValue();
            Entity ent = Bukkit.getEntity(en.getKey());
            if (!(ent instanceof LivingEntity le) || !le.isValid() || now >= f.until) {
                fi.remove();
                continue;
            }
            Location c = le.getLocation().add(0, le.getHeight() / 2, 0);
            Fx.puff(c, Particle.SOUL_FIRE_FLAME, 6, 0.3);
            Fx.dust(c, 10, 10, 10, 1.6f, 6, 0.35);
            if (now >= f.nextDmg) {
                f.nextDmg = now + 1000;
                Fx.hurt(le, 4, f.src); // generic damage: ignores fire resistance
                int added = 0;
                for (LivingEntity o : Fx.near(le.getLocation(), 3, f.src)) {
                    if (o.equals(le) || flames.containsKey(o.getUniqueId())) continue;
                    spread.add(new Spread(o, f.src));
                    if (++added >= 2) break;
                }
            }
        }
        for (Spread s : spread) ignite(s.e(), s.src());
    }

    /** Every 2 ticks: spider trait lets you climb walls by sneaking against them. */
    public void tickFast() {
        if (traits.isEmpty()) return;
        for (Map.Entry<UUID, Trait> en : traits.entrySet()) {
            if (!"SPIDER".equals(en.getValue().type())) continue;
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null || !p.isSneaking()) continue;
            Vector d = p.getLocation().getDirection().setY(0);
            if (d.lengthSquared() < 0.01) continue;
            d.normalize();
            Block ahead = p.getLocation().add(d.multiply(0.6)).add(0, 0.5, 0).getBlock();
            if (!ahead.isPassable()) {
                Vector v = p.getVelocity();
                p.setVelocity(new Vector(v.getX(), 0.22, v.getZ()));
                p.setFallDistance(0);
            }
        }
    }

    public void clearAll() {
        pl.slimeBody.stopAll();
        for (UUID id : new ArrayList<>(slimeUntil.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) removeScale(p);
        }
        slimeUntil.clear();
        flames.clear();
    }
}
