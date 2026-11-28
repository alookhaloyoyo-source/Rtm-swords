package dev.rtm;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Mana: 100 base, +10 per Mana Crystal (cap 300). Saved on the player. */
public final class Mana {
    public static final int BASE_MAX = 100;
    public static final int CAP = 300;
    /** Casting with too little mana drains this much health per missing mana point. */
    public static final double OVERCAST_HP_PER_MANA = 0.25;

    private static final class Data {
        double cur = BASE_MAX;
        int max = BASE_MAX;
        long lastCast;
        Location lastLoc;
        long msgUntil;
        boolean sage;
    }

    private final RtmSwords pl;
    private final Map<UUID, Data> data = new HashMap<>();
    private final NamespacedKey maxKey;
    private final NamespacedKey curKey;

    Mana(RtmSwords pl) {
        this.pl = pl;
        this.maxKey = new NamespacedKey(pl, "max_mana");
        this.curKey = new NamespacedKey(pl, "cur_mana");
    }

    // ------------------------------------------------------------------ storage

    private Data of(Player p) {
        return data.computeIfAbsent(p.getUniqueId(), k -> load(p));
    }

    private Data load(Player p) {
        Data d = new Data();
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        d.max = pdc.getOrDefault(maxKey, PersistentDataType.INTEGER, BASE_MAX);
        d.cur = pdc.getOrDefault(curKey, PersistentDataType.DOUBLE, (double) d.max);
        return d;
    }

    public void save(Player p) {
        Data d = data.get(p.getUniqueId());
        if (d == null) return;
        p.getPersistentDataContainer().set(maxKey, PersistentDataType.INTEGER, d.max);
        p.getPersistentDataContainer().set(curKey, PersistentDataType.DOUBLE, d.cur);
    }

    public void saveAll() {
        for (Player p : Bukkit.getOnlinePlayers()) save(p);
    }

    public void unload(Player p) {
        save(p);
        data.remove(p.getUniqueId());
    }

    // ------------------------------------------------------------------ access

    public double get(Player p) {
        return of(p).cur;
    }

    public int max(Player p) {
        return of(p).max;
    }

    public void set(Player p, double v) {
        Data d = of(p);
        d.cur = Math.max(0, Math.min(d.max, v));
    }

    public void add(Player p, double amt) {
        set(p, of(p).cur + amt);
    }

    public void setMax(Player p, int m) {
        Data d = of(p);
        d.max = Math.max(10, Math.min(CAP, m));
        d.cur = Math.min(d.cur, d.max);
    }

    /** Mana Crystal: +10 max mana. Returns false at the cap. */
    public boolean addMax(Player p, int n) {
        Data d = of(p);
        if (d.max >= CAP) return false;
        d.max = Math.min(CAP, d.max + n);
        d.cur = Math.min(d.max, d.cur + n);
        return true;
    }

    public boolean sage(Player p) {
        return of(p).sage;
    }

    public void setSage(Player p, boolean on) {
        of(p).sage = on;
    }

    // ------------------------------------------------------------------ spending

    /**
     * Pays mana. If there is not enough and overcast is allowed, the missing amount is paid in health.
     * Returns false (and pays nothing) if the cast is not possible.
     */
    public boolean spend(Player p, double cost, boolean allowOvercast) {
        Data d = of(p);
        long now = System.currentTimeMillis();
        if (d.cur >= cost) {
            d.cur -= cost;
            d.lastCast = now;
            return true;
        }
        if (!allowOvercast) {
            flash(p, "Not enough mana (" + (int) Math.ceil(cost) + " needed)");
            return false;
        }
        double missing = cost - d.cur;
        double hp = missing * OVERCAST_HP_PER_MANA;
        if (p.getHealth() - hp <= 1.0) {
            flash(p, "Not enough mana - overcasting would kill you!");
            return false;
        }
        d.cur = 0;
        d.lastCast = now;
        p.setHealth(p.getHealth() - hp);
        Fx.sound(p.getLocation(), "entity.player.hurt", 0.8f, 0.8f);
        flash(p, "Overcast! Paid " + String.format("%.1f", hp / 2) + " hearts");
        return true;
    }

    // ------------------------------------------------------------------ HUD

    /** Shows a short message on the action bar and keeps the mana bar from overwriting it for a moment. */
    public void flash(Player p, String text) {
        of(p).msgUntil = System.currentTimeMillis() + 1500;
        p.sendActionBar(Component.text(text, NamedTextColor.YELLOW));
    }

    /** Runs every 10 ticks (0.5s). */
    public void tick() {
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Data d = of(p);

            if (d.sage) {
                d.cur -= 1.0; // 2 mana per second
                if (d.cur <= 0) {
                    d.cur = 0;
                    d.sage = false;
                    flash(p, "Great Sage ended - out of mana");
                }
            }

            boolean still = d.lastLoc != null && d.lastLoc.getWorld() == p.getWorld()
                    && d.lastLoc.distanceSquared(p.getLocation()) < 0.01;
            d.lastLoc = p.getLocation();
            if (now - d.lastCast >= 2000 && d.cur < d.max) {
                double rate = still ? 2.0 : 1.0;
                if (d.sage) rate *= 1.5;
                d.cur = Math.min(d.max, d.cur + rate * 0.5);
            }
            hud(p, d, now);
            ItemStack heldNow = p.getInventory().getItemInMainHand();
            if (Items.refreshIfStale(heldNow)) p.getInventory().setItemInMainHand(heldNow);
            Vfx.heldAura(p, heldNow);
        }
    }

    private void hud(Player p, Data d, long now) {
        if (d.msgUntil > now) return;
        ItemStack held = p.getInventory().getItemInMainHand();
        Items.Id id = Items.idOf(held);
        if (id == null || !id.weapon()) return;
        Items.Kind k = Items.kindOf(held);

        StringBuilder extra = new StringBuilder();
        if (id == Items.Id.SHAPESHIFTER) extra.append("  \u25C6 ").append(pl.shifter.status(p, held));
        if (id == Items.Id.MANA_WAND) {
            Spells.Spell s = Items.wandSpell(held);
            extra.append("  \u2728 ").append(s.label).append(s.cost > 0 ? " (" + (int) Math.ceil(Spells.surcharge(s) * s.cost) + ")" : "");
        }
        if (k == Items.Kind.BOW || id == Items.Id.SHAPESHIFTER) {
            int s = pl.abilities.souls(p);
            if (s > 0) extra.append("  \u2620 ").append(s).append("/10");
        }
        if (k == Items.Kind.KATANA) extra.append("  ").append(Items.mode(held).label);
        long slime = pl.spells.slimeLeft(p);
        if (slime > 0) extra.append("  \u25CF Slime ").append(slime).append('s');
        if (d.sage) {
            LivingEntity t = Fx.target(p, 20);
            if (t != null) {
                AttributeInstance mh = t.getAttribute(Attribute.MAX_HEALTH);
                extra.append("  ").append(t.getName()).append(" \u2665 ")
                        .append((int) Math.ceil(t.getHealth())).append('/')
                        .append(mh == null ? "?" : String.valueOf((int) mh.getValue()));
            }
        }

        Component line = Component.text("\u2726 " + (int) d.cur + "/" + d.max + " " + bar(d.cur, d.max), NamedTextColor.AQUA)
                .append(Component.text(extra.toString(), NamedTextColor.GRAY));
        p.sendActionBar(line);
    }

    private static String bar(double cur, int max) {
        int filled = (int) Math.round(10.0 * cur / Math.max(1, max));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 10; i++) sb.append(i < filled ? '\u25AE' : '\u25AF');
        return sb.toString();
    }
}
