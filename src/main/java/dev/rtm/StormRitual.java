package dev.rtm;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Witch;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Storm Altar: Lightning Rod on a Block of Copper, a Candle on each side, open sky above.
 * Right-click the rod with a Storm Catalyst to call a 5 minute thunderstorm.
 */
public final class StormRitual {
    private static final long COOLDOWN_MS = 10 * 60 * 1000L;
    private static final long STORM_MS = 5 * 60 * 1000L;
    private static final long WITCH_EVERY_MS = 20 * 1000L;

    private static final class Altar {
        Location rod;
        long until;
        long nextSpawn;
    }

    private final RtmSwords pl;
    private final NamespacedKey witchKey;
    private final Map<String, Long> cooldown = new HashMap<>();
    private final Map<UUID, Long> stormUntil = new HashMap<>();
    private final List<Altar> altars = new ArrayList<>();

    StormRitual(RtmSwords pl) {
        this.pl = pl;
        this.witchKey = new NamespacedKey(pl, "ritual_witch");
    }

    /** True while a ritual storm is active in this world. */
    public boolean isRitualStorm(World w) {
        Long u = stormUntil.get(w.getUID());
        return u != null && System.currentTimeMillis() < u && w.isThundering();
    }

    private static boolean isCopper(org.bukkit.Material m) {
        return m.name().matches("(WAXED_)?(COPPER_BLOCK|EXPOSED_COPPER|WEATHERED_COPPER|OXIDIZED_COPPER)");
    }

    /** Returns null if the altar is valid, otherwise a message saying what is missing. */
    private String validate(Block rod) {
        if (rod.getWorld().getEnvironment() != World.Environment.NORMAL) return "The Storm Ritual only works in the Overworld.";
        if (!rod.getType().name().endsWith("LIGHTNING_ROD")) return "Right-click the Lightning Rod of a Storm Altar.";
        Block base = rod.getRelative(BlockFace.DOWN);
        if (!isCopper(base.getType())) return "The Lightning Rod must stand on a Block of Copper.";
        BlockFace[] sides = {BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};
        for (BlockFace f : sides) {
            if (!Tag.CANDLES.isTagged(base.getRelative(f).getType())) return "Place a Candle on each side of the copper block.";
        }
        if (rod.getWorld().getHighestBlockYAt(rod.getLocation()) > rod.getY()) return "The altar needs open sky above it.";
        return null;
    }

    public void tryRitual(Player p, Block rod, ItemStack catalyst) {
        String err = validate(rod);
        if (err != null) {
            pl.mana.flash(p, err);
            return;
        }
        String key = rod.getWorld().getName() + ":" + rod.getX() + "," + rod.getY() + "," + rod.getZ();
        long now = System.currentTimeMillis();
        long until = cooldown.getOrDefault(key, 0L);
        if (until > now) {
            pl.mana.flash(p, "This altar is recharging: " + (until - now) / 1000 + "s");
            return;
        }
        if (p.getGameMode() != GameMode.CREATIVE) {
            catalyst.setAmount(catalyst.getAmount() - 1);
            p.getInventory().setItemInMainHand(catalyst);
        }
        cooldown.put(key, now + COOLDOWN_MS);

        final World w = rod.getWorld();
        final Location top = rod.getLocation().add(0.5, 1.0, 0.5);
        if (!w.hasStorm()) w.setStorm(true); // sky darkens while the altar charges
        Fx.sound(top, "block.beacon.activate", 2f, 0.6f);
        pl.mana.flash(p, "The altar hums... stand back!");

        // the Storm Catalyst floats up from the rod, spinning faster as the charge builds
        final ItemStack shown = catalyst.clone();
        shown.setAmount(1);
        final ItemDisplay disp = w.spawn(top.clone().add(0, 0.3, 0), ItemDisplay.class);
        disp.setItemStack(shown);
        disp.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
        disp.setPersistent(false);
        disp.setTeleportDuration(1);
        disp.setInterpolationDelay(0);
        disp.setInterpolationDuration(1);
        disp.setBrightness(new Display.Brightness(15, 15));

        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                t += 2;
                if (disp.isValid()) {
                    disp.teleport(top.clone().add(0, 0.3 + t * 0.012, 0));
                    float sc = 0.6f + t * 0.006f;
                    disp.setTransformation(new Transformation(new Vector3f(),
                            new Quaternionf().rotateY((float) (t * t * 0.004 + t * 0.15)),
                            new Vector3f(sc, sc, sc), new Quaternionf()));
                }
                for (int k = 0; k < 3; k++) {
                    double a = t * 0.35 + k * 2.1;
                    double h = (t % 40) / 10.0;
                    Fx.dust(top.clone().add(Math.cos(a) * 0.5, h, Math.sin(a) * 0.5), 90, 160, 255, 1.2f, 1, 0);
                }
                Fx.puff(top, Particle.ELECTRIC_SPARK, 3, 0.4);
                if (t >= 100) {
                    cancel();
                    disp.remove();
                    finish(w, top, rod.getLocation());
                }
            }
        }.runTaskTimer(pl, 0L, 2L);
    }

    private void finish(World w, Location top, Location rodLoc) {
        w.strikeLightningEffect(top); // visual and sound only: no fire, no damage to the altar
        w.setStorm(true);
        w.setThundering(true);
        w.setWeatherDuration(6000);
        w.setThunderDuration(6000);
        long now = System.currentTimeMillis();
        stormUntil.put(w.getUID(), now + STORM_MS);

        Altar a = new Altar();
        a.rod = rodLoc;
        a.until = now + STORM_MS;
        a.nextSpawn = now + 5000;
        altars.add(a);

        for (Player pl2 : w.getPlayers()) {
            if (pl2.getLocation().distanceSquared(top) < 64 * 64) {
                pl2.sendMessage("\u00A7e\u26A1 The Storm Ritual calls a thunderstorm! Witches gather near the altar...");
            }
        }
    }

    /** Every 5 seconds: summon witches near active altars, and clean up when the storm ends. */
    public void tick() {
        long now = System.currentTimeMillis();
        Iterator<Altar> it = altars.iterator();
        while (it.hasNext()) {
            Altar a = it.next();
            if (now >= a.until) {
                for (Entity e : a.rod.getWorld().getNearbyEntities(a.rod, 50, 50, 50)) {
                    if (e instanceof Witch && e.getPersistentDataContainer().has(witchKey, PersistentDataType.BYTE)) e.remove();
                }
                it.remove();
                continue;
            }
            if (now >= a.nextSpawn) {
                a.nextSpawn = now + WITCH_EVERY_MS;
                spawnWitch(a);
            }
        }
        stormUntil.values().removeIf(u -> now >= u);
    }

    private void spawnWitch(Altar a) {
        World w = a.rod.getWorld();
        int count = 0;
        for (Entity e : w.getNearbyEntities(a.rod, 45, 45, 45)) {
            if (e instanceof Witch && e.getPersistentDataContainer().has(witchKey, PersistentDataType.BYTE)) count++;
        }
        if (count >= 3) return;

        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int tries = 0; tries < 12; tries++) {
            double ang = r.nextDouble() * Math.PI * 2;
            double dist = 10 + r.nextDouble() * 20;
            int x = a.rod.getBlockX() + (int) (Math.cos(ang) * dist);
            int z = a.rod.getBlockZ() + (int) (Math.sin(ang) * dist);
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            int y = w.getHighestBlockYAt(x, z) + 1;
            Location l = new Location(w, x + 0.5, y, z + 0.5);
            if (l.getBlock().isPassable() && l.clone().add(0, 1, 0).getBlock().isPassable()
                    && !l.clone().subtract(0, 1, 0).getBlock().isLiquid()) {
                Witch wi = w.spawn(l, Witch.class);
                wi.getPersistentDataContainer().set(witchKey, PersistentDataType.BYTE, (byte) 1);
                Fx.puff(l.clone().add(0, 1, 0), Particle.WITCH, 25, 0.5);
                return;
            }
        }
    }
}
