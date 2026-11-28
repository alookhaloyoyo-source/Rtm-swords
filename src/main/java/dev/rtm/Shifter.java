package dev.rtm;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Tag;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.ToolComponent;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The Shapeshifter: one item that holds every weapon and tool as a "form". */
public final class Shifter {

    public enum Form {
        // unlimited forms
        SWORD("Sword", Items.Kind.SWORD, 0),
        SPEAR("Spear", Items.Kind.SPEAR, 0),
        BOOMERANG_AXE("Boomerang Axe", Items.Kind.AXE, 0),
        SOUL_BOW("Soul Bow", Items.Kind.BOW, 0),
        // timed forms (seconds of use before lockout)
        MACE("Mace", Items.Kind.MACE, 15),
        GRAVITY_HAMMER("Gravity Hammer", Items.Kind.HAMMER, 15),
        CANNON_GAUNTLET("Cannon Gauntlet", Items.Kind.GAUNTLET, 15),
        SHADOW_DAGGERS("Shadow Daggers", Items.Kind.DAGGERS, 20),
        ELEMENTAL_KATANA("Elemental Katana", Items.Kind.KATANA, 25),
        CHAIN_SCYTHE("Chain Scythe", Items.Kind.SCYTHE, 25),
        COMBO_WHIP("Combo Whip", Items.Kind.WHIP, 25),
        VAMPIRE_BLADE("Vampire Blade", Items.Kind.VAMPIRE, 30),
        // tools (unlimited)
        PICKAXE("Pickaxe", Items.Kind.TOOL, 0),
        AXE("Axe", Items.Kind.TOOL, 0),
        SHOVEL("Shovel", Items.Kind.TOOL, 0),
        HOE("Hoe", Items.Kind.TOOL, 0);

        public final String label;
        public final Items.Kind kind;
        public final int seconds;

        Form(String label, Items.Kind kind, int seconds) {
            this.label = label;
            this.kind = kind;
            this.seconds = seconds;
        }

        public boolean timed() {
            return seconds > 0;
        }
    }

    public static final int LOCKOUT_SECONDS = 60;

    private final RtmSwords pl;
    private final Map<UUID, EnumMap<Form, Double>> left = new HashMap<>();
    private final Map<UUID, EnumMap<Form, Long>> locked = new HashMap<>();

    Shifter(RtmSwords pl) {
        this.pl = pl;
    }

    // ------------------------------------------------------------------ item helpers

    public static Form formOf(ItemStack s) {
        if (s == null || !s.hasItemMeta()) return Form.SWORD;
        return formOf(s.getItemMeta());
    }

    public static Form formOf(ItemMeta m) {
        String v = m.getPersistentDataContainer().get(Items.key("form"), PersistentDataType.STRING);
        if (v == null) return Form.SWORD;
        try {
            return Form.valueOf(v);
        } catch (IllegalArgumentException e) {
            return Form.SWORD;
        }
    }

    /** Resource pack model name for a form. */
    public static String modelFor(Form f, ItemMeta m) {
        return switch (f) {
            case SWORD -> "shapeshifter_sword";
            case SPEAR -> "shapeshifter_spear";
            case MACE -> "shapeshifter_mace";
            case SOUL_BOW -> "shapeshifter_bow";
            case BOOMERANG_AXE -> "boomerang_axe";
            case GRAVITY_HAMMER -> Items.is3d(m) ? "gravity_hammer_3d" : "gravity_hammer";
            case CANNON_GAUNTLET -> "cannon_gauntlet";
            case SHADOW_DAGGERS -> "shadow_daggers";
            case ELEMENTAL_KATANA -> "elemental_katana_" + Items.elementOf(m).name().toLowerCase();
            case CHAIN_SCYTHE -> "chain_scythe";
            case COMBO_WHIP -> "combo_whip";
            case VAMPIRE_BLADE -> "vampire_blade";
            case PICKAXE -> "shapeshifter_pickaxe";
            case AXE -> "shapeshifter_axe";
            case SHOVEL -> "shapeshifter_shovel";
            case HOE -> "shapeshifter_hoe";
        };
    }

    /** Rewrites name, stats, mining behaviour and lore on a meta for the given form. */
    public static void applyForm(ItemMeta m, Form f) {
        m.getPersistentDataContainer().set(Items.key("form"), PersistentDataType.STRING, f.name());
        Items.applyStats(m, f.kind == Items.Kind.BOW ? Items.Kind.TOOL : f.kind);
        m.displayName(Items.name("Shapeshifter \u00BB " + f.label, NamedTextColor.LIGHT_PURPLE));

        ToolComponent t = m.getTool();
        t.setRules(new ArrayList<>());
        t.setDefaultMiningSpeed(1.0f);
        t.setDamagePerBlock(f.kind == Items.Kind.TOOL ? 1 : 2);
        switch (f) {
            case PICKAXE -> t.addRule(Tag.MINEABLE_PICKAXE, 9.0f, true);
            case AXE -> t.addRule(Tag.MINEABLE_AXE, 9.0f, true);
            case SHOVEL -> t.addRule(Tag.MINEABLE_SHOVEL, 9.0f, true);
            case HOE -> t.addRule(Tag.MINEABLE_HOE, 9.0f, true);
            default -> { }
        }
        m.setTool(t);
        Items.refreshModel(m, Items.Id.SHAPESHIFTER);

        List<Component> lore = new ArrayList<>();
        lore.add(Items.loreLine("Form: " + f.label + (f.timed() ? " (timed " + f.seconds + "s)" : "")));
        lore.add(Items.loreLine("Sneak + scroll: change form"));
        lore.add(Items.loreLine("F: form spell  |  Sneak + F: Slime Form (50 mana)"));
        m.lore(lore);
    }

    /** Switches the held Shapeshifter to a form. */
    public void set(Player p, ItemStack item, Form f) {
        ItemMeta m = item.getItemMeta();
        applyForm(m, f);
        item.setItemMeta(m);
        p.getInventory().setItemInMainHand(item);
        Fx.sound(p.getLocation(), "entity.enderman.teleport", 0.5f, 1.6f);
        Vfx.formChange(p);
        Anim.orbit(p, item, 10, 0.9, 1.0);
        String time = f.timed() ? " (" + (int) Math.ceil(remaining(p, f)) + "s)" : "";
        pl.mana.flash(p, "Form: " + f.label + time);
    }

    // ------------------------------------------------------------------ cycling

    public boolean available(Player p, Form f) {
        if (isLocked(p, f)) return false;
        if (f == Form.VAMPIRE_BLADE && !Fx.isNight(p.getWorld())) return false;
        return true;
    }

    public boolean cycle(Player p, ItemStack item, int dir) {
        if (!pl.cooldowns.check(p, "form_switch")) return false;
        Form cur = formOf(item);
        Form[] all = Form.values();
        for (int i = 1; i < all.length; i++) {
            Form f = all[Math.floorMod(cur.ordinal() + dir * i, all.length)];
            if (!available(p, f)) continue;
            set(p, item, f);
            pl.cooldowns.start(p, "form_switch", 1.0);
            return true;
        }
        pl.mana.flash(p, "No other form is available right now");
        return false;
    }

    // ------------------------------------------------------------------ time bars

    public double remaining(Player p, Form f) {
        EnumMap<Form, Double> m = left.get(p.getUniqueId());
        if (m == null) return f.seconds;
        return m.getOrDefault(f, (double) f.seconds);
    }

    public boolean isLocked(Player p, Form f) {
        EnumMap<Form, Long> k = locked.get(p.getUniqueId());
        return k != null && k.getOrDefault(f, 0L) > System.currentTimeMillis();
    }

    private void lock(Player p, Form f, long now) {
        locked.computeIfAbsent(p.getUniqueId(), x -> new EnumMap<>(Form.class)).put(f, now + LOCKOUT_SECONDS * 1000L);
    }

    /** Runs every 5 ticks: drains the active timed form, refills the others, ends lockouts. */
    public void tick() {
        long now = System.currentTimeMillis();
        final double dt = 0.25;
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            ItemStack held = p.getInventory().getItemInMainHand();
            Form cur = Items.is(held, Items.Id.SHAPESHIFTER) ? formOf(held) : null;

            EnumMap<Form, Long> k = locked.get(id);
            EnumMap<Form, Double> l = left.get(id);

            // end lockouts -> form comes back with a full bar
            if (k != null) {
                for (Form f : Form.values()) {
                    Long until = k.get(f);
                    if (until != null && now >= until) {
                        k.remove(f);
                        if (l != null) l.put(f, (double) f.seconds);
                    }
                }
            }

            // vampire form is night-only
            if (cur == Form.VAMPIRE_BLADE && !Fx.isNight(p.getWorld())) {
                set(p, held, Form.SWORD);
                cur = Form.SWORD;
            }

            // drain active timed form
            if (cur != null && cur.timed()) {
                if (l == null) {
                    l = new EnumMap<>(Form.class);
                    left.put(id, l);
                }
                double slow = pl.spells.slimeActive(p) ? 0.5 : 1.0;
                double r = l.getOrDefault(cur, (double) cur.seconds) - dt * slow;
                if (r <= 0) {
                    l.put(cur, 0.0);
                    lock(p, cur, now);
                    set(p, held, Form.SWORD);
                    pl.mana.flash(p, cur.label + " form exhausted - locked for " + LOCKOUT_SECONDS + "s");
                    cur = Form.SWORD;
                } else {
                    l.put(cur, r);
                }
            }

            // refill the rest at 1s per 2s
            if (l != null) {
                for (Form f : Form.values()) {
                    if (!f.timed() || f == cur) continue;
                    if (isLocked(p, f)) continue;
                    double v = l.getOrDefault(f, (double) f.seconds);
                    if (v < f.seconds) l.put(f, Math.min(f.seconds, v + dt * 0.5));
                }
            }
        }
    }

    /** Text for the HUD, e.g. "Mace 12s". */
    public String status(Player p, ItemStack held) {
        Form f = formOf(held);
        if (f.timed()) return f.label + " " + (int) Math.ceil(remaining(p, f)) + "s";
        return f.label;
    }

    public void clear(Player p) {
        left.remove(p.getUniqueId());
        locked.remove(p.getUniqueId());
    }
}
