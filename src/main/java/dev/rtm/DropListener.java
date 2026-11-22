package dev.rtm;

import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.CaveSpider;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Evoker;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Stray;
import org.bukkit.entity.Warden;
import org.bukkit.entity.Witch;
import org.bukkit.entity.Wither;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDispenseLootEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Where the crafting materials come from. */
public final class DropListener implements Listener {

    private static boolean roll(double chance) {
        return ThreadLocalRandom.current().nextDouble() < chance;
    }

    private static void maybe(List<ItemStack> drops, double chance, Items.Id id) {
        if (roll(chance)) drops.add(Items.create(id));
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        LivingEntity v = e.getEntity();
        List<ItemStack> d = e.getDrops();
        if (v instanceof Warden) {
            d.add(Items.create(Items.Id.GRAVITY_CORE));
        } else if (v instanceof Wither) {
            ItemStack s = Items.create(Items.Id.BLACK_EMBER);
            s.setAmount(2);
            d.add(s);
        } else if (v instanceof WitherSkeleton) {
            maybe(d, 0.30, Items.Id.SOUL_FRAGMENT);
        } else if (v instanceof Stray) {
            maybe(d, 0.25, Items.Id.FROST_SHARD);
        } else if (v instanceof Witch) {
            maybe(d, 0.20, Items.Id.MANA_SHARD);
            if (v.getWorld().isThundering()) maybe(d, 0.25, Items.Id.STORM_HEART);
        } else if (v instanceof Enderman) {
            maybe(d, 0.20, Items.Id.SHADOW_ESSENCE);
        } else if (v instanceof Evoker) {
            maybe(d, 0.30, Items.Id.BLOOD_RUBY);
        } else if (v instanceof CaveSpider) {
            maybe(d, 0.30, Items.Id.WEAVER_SILK);
        } else if (v instanceof Creeper c && c.isPowered()) {
            d.add(Items.create(Items.Id.VOLATILE_CORE));
        }
    }

    /** Amethyst clusters: 15% Mana Shard. */
    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (e.getBlock().getType() != Material.AMETHYST_CLUSTER) return;
        if (e.getPlayer().getGameMode() == GameMode.CREATIVE) return;
        if (roll(0.15)) {
            e.getBlock().getWorld().dropItemNaturally(e.getBlock().getLocation().add(0.5, 0.5, 0.5),
                    Items.create(Items.Id.MANA_SHARD));
        }
    }

    /** Ancient City chests: rare Gravity Core. */
    @EventHandler
    public void onLoot(LootGenerateEvent e) {
        String key = e.getLootTable().getKey().getKey();
        if (key.contains("ancient_city") && roll(0.08)) {
            e.getLoot().add(Items.create(Items.Id.GRAVITY_CORE));
        }
    }

    /** Trial Chamber vaults: 15% Earth Heart. */
    @EventHandler
    public void onVault(BlockDispenseLootEvent e) {
        if (e.getBlock().getType() != Material.VAULT) return;
        if (!roll(0.15)) return;
        List<ItemStack> loot = new ArrayList<>(e.getDispensedLoot());
        loot.add(Items.create(Items.Id.EARTH_HEART));
        e.setDispensedLoot(loot);
    }
}
