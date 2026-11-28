package dev.rtm;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Every custom item in the mod. Items are vanilla items tagged with a persistent "id". */
public final class Items {
    private Items() {}

    /** How a weapon behaves. dmg = attack damage in points (2 = 1 heart), speed = attacks/sec, reach = block reach (0 = vanilla). */
    public enum Kind {
        HAMMER(9, 0.8, 0), SCYTHE(6, 1.9, 0), BOW(0, 0, 0), KATANA(7, 1.8, 0), AXE(6, 1.0, 0),
        DAGGERS(4, 3.0, 0), GAUNTLET(3, 2.0, 0), VAMPIRE(4, 1.6, 0), WHIP(3, 2.5, 5.0),
        SWORD(7, 1.6, 0), SPEAR(6, 1.1, 4.5), MACE(10, 0.7, 0), TOOL(3, 1.2, 0), WAND(2, 1.6, 0);

        public final double dmg, speed, reach;

        Kind(double dmg, double speed, double reach) {
            this.dmg = dmg;
            this.speed = speed;
            this.reach = reach;
        }
    }

    public enum Element {
        FIRE("Fire", NamedTextColor.RED), ICE("Ice", NamedTextColor.AQUA),
        LIGHTNING("Lightning", NamedTextColor.YELLOW), EARTH("Earth", NamedTextColor.GOLD);

        public final String label;
        public final NamedTextColor color;

        Element(String label, NamedTextColor color) {
            this.label = label;
            this.color = color;
        }

        public Element next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    public enum Id {
        // ---- weapons ----
        GRAVITY_HAMMER("Gravity Hammer", NamedTextColor.DARK_PURPLE, Material.NETHERITE_AXE, Kind.HAMMER,
                "Hold right-click: Slam", "Sneak + right-click: Gravity Pin", "F: Gravity Collapse (100 mana)", "3D model - toggle with /rtm:3d"),
        CHAIN_SCYTHE("Chain Scythe", NamedTextColor.GRAY, Material.NETHERITE_HOE, Kind.SCYTHE,
                "Right-click: Hook Pull", "F: Sticky Steel Thread (20 mana)"),
        SOUL_BOW("Soul Bow", NamedTextColor.AQUA, Material.BOW, Kind.BOW,
                "Kills fill the soul meter (10 max)", "Full meter: Ghost Volley (7 homing arrows)", "F: Magic Sense (10 mana)"),
        ELEMENTAL_KATANA("Elemental Katana (Fire)", NamedTextColor.RED, Material.NETHERITE_SWORD, Kind.KATANA,
                "Sneak + right-click: change element", "Earth mode: right-click grabs a target", "F: Water Blade (15 mana)"),
        BOOMERANG_AXE("Boomerang Axe", NamedTextColor.GOLD, Material.DIAMOND_AXE, Kind.AXE,
                "Right-click: throw (Efficiency = range)", "F: Black Flame (60 mana)"),
        SHADOW_DAGGERS("Shadow Daggers", NamedTextColor.DARK_GRAY, Material.IRON_SWORD, Kind.DAGGERS,
                "Bonus damage from behind", "Right-click: Shadow Dash (10 blocks, slashes enemies)", "Next hit after a dash is a guaranteed backstab", "F: Great Sage (toggle)"),
        CANNON_GAUNTLET("Cannon Gauntlet", NamedTextColor.DARK_RED, Material.NETHERITE_SCRAP, Kind.GAUNTLET,
                "Right-click: Blast Punch (1 gunpowder)", "F: Mana Cannon (45 mana)"),
        VAMPIRE_BLADE("Vampire Blade", NamedTextColor.RED, Material.DIAMOND_SWORD, Kind.VAMPIRE,
                "Lifesteal, stronger at night", "Hits cause bleeding (3 stacks)", "Right-click: Blood Surge (night)", "F: Predator (20 mana)"),
        COMBO_WHIP("Combo Whip", NamedTextColor.YELLOW, Material.LEAD, Kind.WHIP,
                "Reach 5, consecutive hits build a combo", "F: Black Lightning (40 mana)"),
        SHAPESHIFTER("Shapeshifter", NamedTextColor.LIGHT_PURPLE, Material.NETHERITE_SWORD, Kind.SWORD,
                "Sneak + scroll: change form"),
        MANA_WAND("Mana Wand", NamedTextColor.BLUE, Material.GOLDEN_SHOVEL, Kind.WAND,
                "Sword-free spells: Blink, Mend, Mana Shield, Arcane Bolt", "Right-click: cast  |  Sneak + right-click: next spell",
                "Sneak + F: previous spell"),

        // ---- materials ----
        MANA_SHARD("Mana Shard", NamedTextColor.LIGHT_PURPLE, Material.AMETHYST_SHARD, null,
                "Drops from amethyst clusters and Witches"),
        MANA_CRYSTAL("Mana Crystal", NamedTextColor.BLUE, Material.NAUTILUS_SHELL, null,
                "Right-click: +10 max mana (cap 300)"),
        MANA_POTION("Mana Potion", NamedTextColor.BLUE, Material.POTION, null,
                "Restores 50 mana", "Brew an Awkward Potion with a Mana Shard"),
        GRAVITY_CORE("Gravity Core", NamedTextColor.DARK_PURPLE, Material.DISC_FRAGMENT_5, null,
                "Dropped by the Warden"),
        SOUL_FRAGMENT("Soul Fragment", NamedTextColor.AQUA, Material.PRISMARINE_SHARD, null,
                "Dropped by Wither Skeletons"),
        BLACK_EMBER("Black Ember", NamedTextColor.DARK_GRAY, Material.NETHER_BRICK, null,
                "Dropped by the Wither"),
        FROST_SHARD("Frost Shard", NamedTextColor.AQUA, Material.QUARTZ, null,
                "Dropped by Strays"),
        STORM_HEART("Storm Heart", NamedTextColor.YELLOW, Material.HEART_OF_THE_SEA, null,
                "Dropped by Witches killed in a thunderstorm"),
        EARTH_HEART("Earth Heart", NamedTextColor.GOLD, Material.BRICK, null,
                "Found in Trial Chamber vaults"),
        VOLATILE_CORE("Volatile Core", NamedTextColor.RED, Material.SLIME_BALL, null,
                "Dropped by charged Creepers"),
        SHADOW_ESSENCE("Shadow Essence", NamedTextColor.DARK_GRAY, Material.FLINT, null,
                "Dropped by Endermen"),
        BLOOD_RUBY("Blood Ruby", NamedTextColor.DARK_RED, Material.EMERALD, null,
                "Dropped by Evokers"),
        WEAVER_SILK("Weaver Silk", NamedTextColor.WHITE, Material.FEATHER, null,
                "Dropped by Cave Spiders"),
        SHAPESHIFTER_CORE("Shapeshifter Core", NamedTextColor.LIGHT_PURPLE, Material.ECHO_SHARD, null,
                "Crafting ingredient for the Shapeshifter"),
        STORM_CATALYST("Storm Catalyst", NamedTextColor.YELLOW, Material.GOLD_NUGGET, null,
                "Right-click a Storm Altar's Lightning Rod");

        public final String display;
        public final NamedTextColor color;
        public final Material base;
        public final Kind kind;
        public final List<String> lore;

        Id(String display, NamedTextColor color, Material base, Kind kind, String... lore) {
            this.display = display;
            this.color = color;
            this.base = base;
            this.kind = kind;
            this.lore = List.of(lore);
        }

        /** Weapons (and the wand) have a Kind. Materials do not. */
        public boolean weapon() {
            return kind != null;
        }
    }

    // ------------------------------------------------------------------ keys

    private static final Map<String, NamespacedKey> KEYS = new HashMap<>();

    public static NamespacedKey key(String k) {
        return KEYS.computeIfAbsent(k, x -> new NamespacedKey(RtmSwords.get(), x));
    }

    // ------------------------------------------------------------------ text

    public static Component name(String s, NamedTextColor c) {
        return Component.text(s, c).decoration(TextDecoration.ITALIC, false);
    }

    public static Component loreLine(String s) {
        return Component.text(s, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false);
    }

    // ------------------------------------------------------------------ factory

    public static ItemStack create(Id id) {
        ItemStack stack = new ItemStack(id.base);
        ItemMeta m = stack.getItemMeta();
        m.displayName(name(id.display, id.color));
        List<Component> lore = new ArrayList<>();
        for (String s : id.lore) lore.add(loreLine(s));
        m.lore(lore);

        PersistentDataContainer pdc = m.getPersistentDataContainer();
        pdc.set(key("id"), PersistentDataType.STRING, id.name());

        if (id.kind != null && id != Id.SHAPESHIFTER) applyStats(m, id.kind);
        if (id == Id.ELEMENTAL_KATANA || id == Id.SHAPESHIFTER) pdc.set(key("mode"), PersistentDataType.INTEGER, 0);
        if (id == Id.MANA_WAND) pdc.set(key("wand"), PersistentDataType.INTEGER, 0);
        if (id == Id.SHAPESHIFTER) Shifter.applyForm(m, Shifter.Form.SWORD);
        if (m instanceof PotionMeta pm) {
            pm.setBasePotionType(PotionType.WATER);
            pm.setColor(Color.fromRGB(70, 130, 255));
        }
        refreshModel(m, id);
        stack.setItemMeta(m);
        return stack;
    }

    /** Sets attack damage / speed / reach modifiers on a meta (replaces the base item's defaults). */
    public static void applyStats(ItemMeta m, Kind k) {
        m.removeAttributeModifier(Attribute.ATTACK_DAMAGE);
        m.removeAttributeModifier(Attribute.ATTACK_SPEED);
        m.removeAttributeModifier(Attribute.ENTITY_INTERACTION_RANGE);
        if (k.dmg > 0) {
            m.addAttributeModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(key("dmg"),
                    k.dmg - 1.0, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
            m.addAttributeModifier(Attribute.ATTACK_SPEED, new AttributeModifier(key("spd"),
                    k.speed - 4.0, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        }
        if (k.reach > 0) {
            m.addAttributeModifier(Attribute.ENTITY_INTERACTION_RANGE, new AttributeModifier(key("reach"),
                    k.reach - 3.0, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        }
    }

    // ------------------------------------------------------------------ lookups

    public static Id idOf(ItemStack s) {
        if (s == null || s.getType().isAir() || !s.hasItemMeta()) return null;
        String v = s.getItemMeta().getPersistentDataContainer().get(key("id"), PersistentDataType.STRING);
        if (v == null) return null;
        try {
            return Id.valueOf(v);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public static boolean is(ItemStack s, Id id) {
        return idOf(s) == id;
    }

    /** The behaviour of the held item. For the Shapeshifter this is its current form. */
    public static Kind kindOf(ItemStack s) {
        Id id = idOf(s);
        if (id == null) return null;
        if (id == Id.SHAPESHIFTER) return Shifter.formOf(s).kind;
        return id.kind;
    }

    // ------------------------------------------------------------------ katana element

    public static Element mode(ItemStack s) {
        if (s == null || !s.hasItemMeta()) return Element.FIRE;
        int i = s.getItemMeta().getPersistentDataContainer().getOrDefault(key("mode"), PersistentDataType.INTEGER, 0);
        return Element.values()[Math.floorMod(i, Element.values().length)];
    }

    public static void setMode(ItemStack s, Element e) {
        ItemMeta m = s.getItemMeta();
        m.getPersistentDataContainer().set(key("mode"), PersistentDataType.INTEGER, e.ordinal());
        Id id = idOf(s);
        if (id == Id.ELEMENTAL_KATANA) m.displayName(name("Elemental Katana (" + e.label + ")", e.color));
        if (id != null) refreshModel(m, id);
        s.setItemMeta(m);
    }

    // ------------------------------------------------------------------ resource pack model tag

    public static Element elementOf(ItemMeta m) {
        int i = m.getPersistentDataContainer().getOrDefault(key("mode"), PersistentDataType.INTEGER, 0);
        return Element.values()[Math.floorMod(i, Element.values().length)];
    }

    /**
     * Tags the item with a model name (custom_model_data string). The RTM resource pack picks its texture from
     * this tag. Without the pack the tag does nothing and the item looks like its vanilla base item.
     */

    /** The texture name this item should have right now. */
    public static String expectedModel(ItemMeta m, Id id) {
        if (id == Id.SHAPESHIFTER) return Shifter.modelFor(Shifter.formOf(m), m);
        if (id == Id.ELEMENTAL_KATANA) return "elemental_katana_" + elementOf(m).name().toLowerCase();
        if (id == Id.GRAVITY_HAMMER) return is3d(m) ? "gravity_hammer_3d" : "gravity_hammer";
        return id.name().toLowerCase();
    }

    /** The Gravity Hammer (and the Shapeshifter in hammer form) use the 3D model unless switched off with /rtm:3d. */
    public static boolean is3d(ItemMeta m) {
        return m.getPersistentDataContainer().getOrDefault(key("model3d"), PersistentDataType.BYTE, (byte) 1) == 1;
    }

    public static void set3d(ItemStack s, boolean on) {
        Id id = idOf(s);
        if (id == null) return;
        ItemMeta m = s.getItemMeta();
        m.getPersistentDataContainer().set(key("model3d"), PersistentDataType.BYTE, (byte) (on ? 1 : 0));
        refreshModel(m, id);
        s.setItemMeta(m);
    }

    /** texture-mode in config.yml: "item_model" (default, most reliable) or "custom_model_data". */
    public static boolean useItemModel() {
        return !"custom_model_data".equalsIgnoreCase(RtmSwords.get().getConfig().getString("texture-mode", "item_model"));
    }

    public static void refreshModel(ItemMeta m, Id id) {
        String model = expectedModel(m, id);
        CustomModelDataComponent c = m.getCustomModelDataComponent();
        c.setStrings(List.of(model));
        m.setCustomModelDataComponent(c);
        if (useItemModel()) m.setItemModel(NamespacedKey.fromString("rtm:" + model));
        else m.setItemModel(null);
    }

    /** Fixes an RTM item whose texture tag is missing or out of date. Returns true if it changed the item. */
    public static boolean refreshIfStale(ItemStack s) {
        Id id = idOf(s);
        if (id == null) return false;
        ItemMeta m = s.getItemMeta();
        String want = expectedModel(m, id);
        boolean ok = false;
        if (m.hasCustomModelDataComponent()) {
            List<String> st = m.getCustomModelDataComponent().getStrings();
            ok = !st.isEmpty() && st.get(0).equals(want);
        }
        if (ok) {
            if (useItemModel()) {
                NamespacedKey k = NamespacedKey.fromString("rtm:" + want);
                ok = m.hasItemModel() && k != null && k.equals(m.getItemModel());
            } else if (m.hasItemModel()) {
                ok = false;
            }
        }
        if (ok) return false;
        refreshModel(m, id);
        s.setItemMeta(m);
        return true;
    }

    /** Repairs every RTM item in a player's inventory. Returns how many were changed. */
    public static int refreshAll(Player p) {
        int n = 0;
        ItemStack[] c = p.getInventory().getContents();
        for (int i = 0; i < c.length; i++) {
            if (c[i] != null && refreshIfStale(c[i])) {
                p.getInventory().setItem(i, c[i]);
                n++;
            }
        }
        return n;
    }

    // ------------------------------------------------------------------ wand

    public static int wandIndex(ItemStack s) {
        if (s == null || !s.hasItemMeta()) return 0;
        return s.getItemMeta().getPersistentDataContainer().getOrDefault(key("wand"), PersistentDataType.INTEGER, 0);
    }


    public static Spells.Spell wandSpell(ItemStack s) {
        java.util.List<Spells.Spell> w = Spells.WAND;
        return w.get(Math.floorMod(wandIndex(s), w.size()));
    }

    public static void setWandIndex(ItemStack s, int i) {
        ItemMeta m = s.getItemMeta();
        m.getPersistentDataContainer().set(key("wand"), PersistentDataType.INTEGER, i);
        s.setItemMeta(m);
    }
}
