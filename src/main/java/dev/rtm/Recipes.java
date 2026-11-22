package dev.rtm;

import io.papermc.paper.potion.PotionMix;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** All recipes are shapeless (any arrangement) on a crafting table. */
public final class Recipes {
    private Recipes() {}

    /** recipe name -> the custom items it must contain (used by the crafting guard). */
    public static final Map<String, Map<Items.Id, Integer>> NEEDS = new HashMap<>();
    public static final List<NamespacedKey> KEYS = new ArrayList<>();
    /** Plain text list for /rtm:help recipes. */
    public static final List<String> TEXT = new ArrayList<>();

    private record Ing(Material mat, Items.Id id, int n) { }

    private static Ing v(Material m, int n) {
        return new Ing(m, null, n);
    }

    private static Ing c(Items.Id id, int n) {
        return new Ing(null, id, n);
    }

    public static void register(RtmSwords pl) {
        Material chain = Material.matchMaterial("IRON_CHAIN"); // renamed from CHAIN in 1.21.9
        if (chain == null) chain = Material.matchMaterial("CHAIN");
        if (chain == null) chain = Material.IRON_BARS;

        // ---- magic materials
        add(pl, "mana_crystal", Items.Id.MANA_CRYSTAL, c(Items.Id.MANA_SHARD, 4), v(Material.DIAMOND, 1));
        add(pl, "shapeshifter_core", Items.Id.SHAPESHIFTER_CORE, v(Material.NETHER_STAR, 1),
                v(Material.HEART_OF_THE_SEA, 1), v(Material.ECHO_SHARD, 2), c(Items.Id.MANA_CRYSTAL, 1));
        add(pl, "storm_catalyst", Items.Id.STORM_CATALYST, c(Items.Id.MANA_SHARD, 2),
                v(Material.COPPER_INGOT, 1), v(Material.PRISMARINE_CRYSTALS, 1));

        // ---- the mana wand (cast spells without a sword)
        add(pl, "mana_wand", Items.Id.MANA_WAND, v(Material.BLAZE_ROD, 1),
                c(Items.Id.MANA_SHARD, 3), c(Items.Id.MANA_CRYSTAL, 1));

        // ---- weapons
        add(pl, "gravity_hammer", Items.Id.GRAVITY_HAMMER, c(Items.Id.GRAVITY_CORE, 1),
                v(Material.NETHERITE_INGOT, 2), v(Material.OBSIDIAN, 3), v(Material.BLAZE_ROD, 1));
        add(pl, "chain_scythe", Items.Id.CHAIN_SCYTHE, v(Material.NETHERITE_HOE, 1), v(chain, 3),
                c(Items.Id.SOUL_FRAGMENT, 2));
        add(pl, "soul_bow", Items.Id.SOUL_BOW, v(Material.BOW, 1), c(Items.Id.SOUL_FRAGMENT, 4),
                c(Items.Id.MANA_SHARD, 2));
        add(pl, "elemental_katana", Items.Id.ELEMENTAL_KATANA, v(Material.NETHERITE_SWORD, 1),
                v(Material.BLAZE_ROD, 1), c(Items.Id.FROST_SHARD, 1), c(Items.Id.STORM_HEART, 1),
                c(Items.Id.EARTH_HEART, 1));
        add(pl, "boomerang_axe", Items.Id.BOOMERANG_AXE, v(Material.NETHERITE_AXE, 1),
                v(Material.BREEZE_ROD, 2), v(Material.PHANTOM_MEMBRANE, 1), c(Items.Id.BLACK_EMBER, 1));
        add(pl, "shadow_daggers", Items.Id.SHADOW_DAGGERS, c(Items.Id.SHADOW_ESSENCE, 3),
                v(Material.NETHERITE_INGOT, 2), v(Material.ENDER_PEARL, 1), v(Material.STICK, 2));
        add(pl, "cannon_gauntlet", Items.Id.CANNON_GAUNTLET, c(Items.Id.VOLATILE_CORE, 2),
                v(Material.NETHERITE_INGOT, 2), v(Material.PISTON, 1), v(Material.TNT, 1));
        add(pl, "vampire_blade", Items.Id.VAMPIRE_BLADE, v(Material.NETHERITE_SWORD, 1),
                c(Items.Id.BLOOD_RUBY, 3), v(Material.FERMENTED_SPIDER_EYE, 1));
        add(pl, "combo_whip", Items.Id.COMBO_WHIP, c(Items.Id.WEAVER_SILK, 4),
                v(Material.LEATHER, 2), v(Material.DIAMOND, 1));
        add(pl, "shapeshifter", Items.Id.SHAPESHIFTER, c(Items.Id.SHAPESHIFTER_CORE, 1),
                v(Material.NETHERITE_SWORD, 1), v(Material.MACE, 1), v(Material.TRIDENT, 1),
                v(Material.NETHERITE_PICKAXE, 1));

        registerPotion(pl);
        TEXT.add("Mana Potion: brew an Awkward Potion with a Mana Shard");
    }

    private static void add(RtmSwords pl, String name, Items.Id result, Ing... ings) {
        NamespacedKey key = new NamespacedKey(pl, name);
        Bukkit.removeRecipe(key);
        ShapelessRecipe r = new ShapelessRecipe(key, Items.create(result));
        Map<Items.Id, Integer> need = new EnumMap<>(Items.Id.class);
        StringBuilder text = new StringBuilder(result.display).append(": ");
        boolean first = true;
        for (Ing i : ings) {
            RecipeChoice choice = i.id() != null
                    ? new RecipeChoice.ExactChoice(Items.create(i.id()))
                    : new RecipeChoice.MaterialChoice(i.mat());
            for (int k = 0; k < i.n(); k++) r.addIngredient(choice);
            if (i.id() != null) need.merge(i.id(), i.n(), Integer::sum);
            if (!first) text.append(", ");
            first = false;
            String label = i.id() != null ? i.id().display : pretty(i.mat());
            text.append(i.n() > 1 ? i.n() + " " : "").append(label);
        }
        Bukkit.addRecipe(r);
        NEEDS.put(name, need);
        KEYS.add(key);
        TEXT.add(text.toString());
    }

    private static String pretty(Material m) {
        String[] parts = m.name().toLowerCase().split("_");
        StringBuilder sb = new StringBuilder();
        for (String s : parts) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(s.charAt(0))).append(s.substring(1));
        }
        return sb.toString();
    }

    /** Mana Potion: Awkward Potion + Mana Shard in a brewing stand. */
    private static void registerPotion(RtmSwords pl) {
        RecipeChoice awkward = PotionMix.createPredicateChoice(s ->
                s.getType() == Material.POTION && Items.idOf(s) == null
                        && s.getItemMeta() instanceof PotionMeta pm && pm.getBasePotionType() == PotionType.AWKWARD);
        RecipeChoice shard = PotionMix.createPredicateChoice(s -> Items.idOf(s) == Items.Id.MANA_SHARD);
        ItemStack result = Items.create(Items.Id.MANA_POTION);
        Bukkit.getPotionBrewer().removePotionMix(new NamespacedKey(pl, "mana_potion"));
        Bukkit.getPotionBrewer().addPotionMix(new PotionMix(new NamespacedKey(pl, "mana_potion"), result, awkward, shard));
    }
}
