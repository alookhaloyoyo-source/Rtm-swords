package dev.rtm;

import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Per-player named cooldowns. Cooldowns are keyed by ability, so they carry over between item forms. */
public final class Cooldowns {
    private final Map<UUID, Map<String, Long>> map = new HashMap<>();

    public double left(Player p, String key) {
        Map<String, Long> m = map.get(p.getUniqueId());
        if (m == null) return 0;
        long until = m.getOrDefault(key, 0L);
        return Math.max(0, (until - System.currentTimeMillis()) / 1000.0);
    }

    public boolean ready(Player p, String key) {
        return left(p, key) <= 0;
    }

    /** Returns true if ready; otherwise shows the remaining time and returns false. Does not start the cooldown. */
    public boolean check(Player p, String key) {
        double l = left(p, key);
        if (l > 0) {
            RtmSwords.get().mana.flash(p, "\u23F3 " + key.replace('_', ' ') + " " + String.format("%.1fs", l));
            return false;
        }
        return true;
    }

    public void start(Player p, String key, double seconds) {
        map.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>())
                .put(key, System.currentTimeMillis() + (long) (seconds * 1000));
    }

    public boolean use(Player p, String key, double seconds) {
        if (!check(p, key)) return false;
        start(p, key, seconds);
        return true;
    }

    public void clear(Player p) {
        map.remove(p.getUniqueId());
    }
}
