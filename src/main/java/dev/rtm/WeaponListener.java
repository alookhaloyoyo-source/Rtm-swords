package dev.rtm;

import org.bukkit.Axis;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Orientable;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

public final class WeaponListener implements Listener {
    private final RtmSwords pl;

    WeaponListener(RtmSwords pl) {
        this.pl = pl;
    }

    // ------------------------------------------------------------------ right click

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Action a = e.getAction();
        if (a != Action.RIGHT_CLICK_AIR && a != Action.RIGHT_CLICK_BLOCK) return;

        Player p = e.getPlayer();
        ItemStack item = p.getInventory().getItemInMainHand();
        Items.Id id = Items.idOf(item);
        if (id == null) return;
        Block cb = e.getClickedBlock();

        // non-weapon custom items
        if (id == Items.Id.STORM_CATALYST) {
            if (cb != null) {
                e.setCancelled(true);
                pl.storm.tryRitual(p, cb, item);
            }
            return;
        }
        if (id == Items.Id.MANA_CRYSTAL) {
            e.setCancelled(true);
            eatCrystal(p, item);
            return;
        }
        if (!id.weapon()) return;

        // let doors, chests etc. work normally unless sneaking
        if (cb != null && !p.isSneaking() && cb.getType().isInteractable()) return;

        Items.Kind k = Items.kindOf(item);
        if (k == null) return;
        boolean realBow = id == Items.Id.SOUL_BOW;
        if (!realBow) e.setCancelled(true);

        switch (k) {
            case HAMMER -> {
                if (p.isSneaking()) pl.abilities.gravityPin(p);
                else pl.abilities.hammerHold(p);
            }
            case SCYTHE -> pl.abilities.hookPull(p);
            case BOW -> {
                if (!realBow) pl.abilities.shifterShot(p);
            }
            case KATANA -> {
                if (p.isSneaking()) pl.abilities.katanaSwitch(p, item);
                else if (Items.mode(item) == Items.Element.EARTH) pl.abilities.earthHands(p);
                else pl.mana.flash(p, "Element: " + Items.mode(item).label + " (sneak + right-click to change)");
            }
            case AXE -> pl.abilities.throwAxe(p, item);
            case DAGGERS -> pl.abilities.dash(p);
            case GAUNTLET -> pl.abilities.blastPunch(p);
            case VAMPIRE -> pl.abilities.bloodSurge(p);
            case SPEAR -> pl.abilities.lunge(p);
            case MACE -> pl.abilities.smash(p);
            case WAND -> pl.spells.wandCast(p, item, p.isSneaking());
            case TOOL -> toolUse(item, cb);
            default -> { }
        }
    }

    private void eatCrystal(Player p, ItemStack item) {
        if (!pl.mana.addMax(p, 10)) {
            pl.mana.flash(p, "Your mana is already at the maximum (" + Mana.CAP + ")");
            return;
        }
        ItemStack shown = item.clone();
        shown.setAmount(1);
        Anim.rise(p, shown);
        Vfx.helix(p, 0.8, 2.2, 24, 70, 130, 255);
        if (p.getGameMode() != GameMode.CREATIVE) {
            item.setAmount(item.getAmount() - 1);
            p.getInventory().setItemInMainHand(item);
        }
        pl.mana.flash(p, "Max mana is now " + pl.mana.max(p));
        Fx.sound(p.getLocation(), "entity.player.levelup", 0.8f, 1.6f);
        Fx.puff(p.getEyeLocation(), org.bukkit.Particle.ENCHANT, 30, 0.5);
    }

    // ------------------------------------------------------------------ shapeshifter tools

    private void toolUse(ItemStack item, Block b) {
        if (b == null) return;
        switch (Shifter.formOf(item)) {
            case HOE -> till(b);
            case AXE -> strip(b);
            case SHOVEL -> path(b);
            default -> { }
        }
    }

    /** Hoe form tills a 3x3 area. */
    private void till(Block center) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Block t = center.getRelative(dx, 0, dz);
                Material m = t.getType();
                boolean airAbove = t.getRelative(BlockFace.UP).getType().isAir();
                if ((m == Material.GRASS_BLOCK || m == Material.DIRT || m == Material.DIRT_PATH) && airAbove) {
                    t.setType(Material.FARMLAND);
                } else if (m == Material.COARSE_DIRT) {
                    t.setType(Material.DIRT);
                }
            }
        }
        Fx.sound(center.getLocation(), "item.hoe.till", 1f, 1f);
    }

    /** Axe form strips logs. */
    private void strip(Block b) {
        Material m = b.getType();
        if (m.name().startsWith("STRIPPED_")) return;
        if (!Tag.LOGS.isTagged(m)) return;
        Material stripped = Material.matchMaterial("STRIPPED_" + m.name());
        if (stripped == null) return;
        Axis axis = b.getBlockData() instanceof Orientable o ? o.getAxis() : Axis.Y;
        b.setType(stripped);
        BlockData nd = b.getBlockData();
        if (nd instanceof Orientable no) {
            no.setAxis(axis);
            b.setBlockData(no);
        }
        Fx.sound(b.getLocation(), "item.axe.strip", 1f, 1f);
    }

    /** Shovel form makes paths. */
    private void path(Block b) {
        Material m = b.getType();
        boolean ok = m == Material.GRASS_BLOCK || m == Material.DIRT || m == Material.COARSE_DIRT
                || m == Material.PODZOL || m == Material.MYCELIUM || m == Material.ROOTED_DIRT;
        if (ok && b.getRelative(BlockFace.UP).getType().isAir()) {
            b.setType(Material.DIRT_PATH);
            Fx.sound(b.getLocation(), "item.shovel.flatten", 1f, 1f);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        ItemStack item = p.getInventory().getItemInMainHand();
        if (!Items.is(item, Items.Id.SHAPESHIFTER)) return;
        Shifter.Form f = Shifter.formOf(item);
        Block b = e.getBlock();
        if (f == Shifter.Form.AXE && p.isSneaking() && Tag.LOGS.isTagged(b.getType())) {
            fell(b, item);
        } else if (f == Shifter.Form.HOE && b.getBlockData() instanceof Ageable ag && ag.getAge() >= ag.getMaximumAge()) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    Block nb = b.getRelative(dx, 0, dz);
                    if (nb.getType() == Material.FIRE) continue;
                    if (nb.getBlockData() instanceof Ageable na && na.getAge() >= na.getMaximumAge()) {
                        nb.breakNaturally(item);
                    }
                }
            }
        }
    }

    /** Axe form + sneak fells the whole connected tree (up to 128 logs). */
    private void fell(Block start, ItemStack tool) {
        Deque<Block> queue = new ArrayDeque<>();
        Set<Block> seen = new HashSet<>();
        queue.add(start);
        seen.add(start);
        int broken = 0;
        while (!queue.isEmpty() && broken < 128) {
            Block cur = queue.poll();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        Block n = cur.getRelative(dx, dy, dz);
                        if (seen.contains(n) || !Tag.LOGS.isTagged(n.getType())) continue;
                        seen.add(n);
                        queue.add(n);
                    }
                }
            }
            if (cur != start) {
                cur.breakNaturally(tool);
                broken++;
            }
        }
    }

    // ------------------------------------------------------------------ F key (swap hands) = cast spell

    @EventHandler(priority = EventPriority.HIGH)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        ItemStack held = e.getOffHandItem(); // the item that is currently in the main hand
        Items.Id id = Items.idOf(held);
        if (id == null || !id.weapon()) return;
        e.setCancelled(true);
        if (id == Items.Id.MANA_WAND) {
            if (p.isSneaking()) pl.spells.wandPrevious(p, held);
            else pl.spells.wandCast(p, held, false);
            return;
        }
        pl.spells.castFromItem(p, held, p.isSneaking());
    }

    // ------------------------------------------------------------------ sneak + scroll = change Shapeshifter form

    @EventHandler
    public void onHeld(PlayerItemHeldEvent e) {
        Player p = e.getPlayer();
        if (!p.isSneaking()) return;
        ItemStack prev = p.getInventory().getItem(e.getPreviousSlot());
        if (!Items.is(prev, Items.Id.SHAPESHIFTER)) return;
        int diff = Math.floorMod(e.getNewSlot() - e.getPreviousSlot(), 9);
        int dir = diff == 1 ? 1 : diff == 8 ? -1 : 0;
        if (dir == 0) return; // number-key jump: allow normal switching
        e.setCancelled(true);
        pl.shifter.cycle(p, prev, dir);
    }

    // ------------------------------------------------------------------ combat

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (Fx.internal) return;
        if (!(e.getEntity() instanceof LivingEntity victim)) return;
        if (e.getDamager() instanceof Player p) {
            Items.Kind k = Items.kindOf(p.getInventory().getItemInMainHand());
            pl.abilities.meleeHit(e, p, victim, k);
        } else if (e.getDamager() instanceof AbstractArrow a && a.getShooter() instanceof Player shooter) {
            pl.abilities.arrowHit(e, shooter, victim, a);
        }
    }

    /** Slime Form: half damage, no fall damage. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (!pl.spells.slimeActive(p)) return;
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL) {
            e.setCancelled(true);
            return;
        }
        e.setDamage(e.getDamage() * 0.5);
    }

    @EventHandler
    public void onShoot(EntityShootBowEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        boolean soul = Items.is(e.getBow(), Items.Id.SOUL_BOW);
        boolean skeleton = pl.spells.hasTrait(p, "SKELETON");
        if (soul || skeleton) pl.abilities.onBowShoot(e, p, soul, skeleton);
    }

    @EventHandler
    public void onKill(EntityDeathEvent e) {
        Player killer = e.getEntity().getKiller();
        if (killer != null) pl.abilities.onKill(killer, e.getEntity().getLocation());
    }

    /** Ghost Volley arrows burst on impact. */
    @EventHandler
    public void onProjectileHit(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof AbstractArrow a)) return;
        if (!a.getPersistentDataContainer().has(Items.key("ghost"), PersistentDataType.BYTE)) return;
        if (!(a.getShooter() instanceof Player p)) return;
        pl.abilities.ghostBurst(a.getLocation(), p, e.getHitEntity());
    }

    /** The whip is a Lead: stop it from leashing animals. */
    @EventHandler
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        if (Items.is(e.getPlayer().getInventory().getItemInMainHand(), Items.Id.COMBO_WHIP)) e.setCancelled(true);
    }
}
