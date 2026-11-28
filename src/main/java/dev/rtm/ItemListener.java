package dev.rtm;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;

import java.util.EnumMap;
import java.util.Map;

public final class ItemListener implements Listener {
    private final RtmSwords pl;
    private final String keyspace;

    ItemListener(RtmSwords pl) {
        this.pl = pl;
        this.keyspace = new NamespacedKey(pl, "x").getNamespace();
    }

    /**
     * Crafting guard: our recipes only work with the exact custom items they ask for, and custom items
     * can never be used as ingredients in any other recipe (a Katana is not a "Netherite Sword").
     */
    @EventHandler
    public void onPrepare(PrepareItemCraftEvent e) {
        Recipe r = e.getRecipe();
        if (r == null) return;
        Map<Items.Id, Integer> have = new EnumMap<>(Items.Id.class);
        for (ItemStack s : e.getInventory().getMatrix()) {
            Items.Id id = Items.idOf(s);
            if (id != null) have.merge(id, 1, Integer::sum);
        }
        if (r instanceof Keyed k && k.getKey().getNamespace().equals(keyspace)) {
            Map<Items.Id, Integer> need = Recipes.NEEDS.get(k.getKey().getKey());
            if (need == null || !need.equals(have)) e.getInventory().setResult(null);
        } else if (!have.isEmpty()) {
            e.getInventory().setResult(null);
        }
    }

    @EventHandler
    public void onConsume(PlayerItemConsumeEvent e) {
        if (Items.is(e.getItem(), Items.Id.MANA_POTION)) {
            Player p = e.getPlayer();
            pl.mana.add(p, 50);
            pl.mana.flash(p, "+50 mana");
            ItemStack shown = e.getItem().clone();
            shown.setAmount(1);
            Anim.rise(p, shown);
            Vfx.helix(p, 0.8, 2.2, 24, 70, 130, 255);
            Fx.sound(p.getLocation(), "block.amethyst_block.chime", 1f, 1.4f);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        p.discoverRecipes(Recipes.KEYS);
        Bukkit.getScheduler().runTaskLater(pl, () -> pl.sendPack(p), 40L);
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            int n = Items.refreshAll(p);
            if (n > 0) p.sendMessage(Component.text("Updated the textures of " + n + " RTM item(s).", NamedTextColor.GRAY));
        }, 20L);
        p.sendMessage(Component.text("RTM Swords Mod ", NamedTextColor.AQUA)
                .append(Component.text("by " + RtmSwords.AUTHOR + " - type /rtm:help", NamedTextColor.GRAY)));
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        pl.spells.endSlime(e.getEntity());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        pl.spells.endSlime(p);
        pl.mana.unload(p);
        pl.abilities.clear(p);
    }
}
