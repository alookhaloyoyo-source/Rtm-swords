package dev.rtm;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandMap;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;

/** RTM Swords Mod - made by AkEditorzz. */
public final class RtmSwords extends JavaPlugin {
    public static final String AUTHOR = "AkEditorzz";
    public static final String TITLE = "RTM Swords Mod";

    private static RtmSwords instance;

    public static RtmSwords get() {
        return instance;
    }

    public Cooldowns cooldowns;
    public Mana mana;
    public Roots roots;
    public Shifter shifter;
    public Spells spells;
    public Abilities abilities;
    public StormRitual storm;

    @Override
    public void onEnable() {
        instance = this;
        cooldowns = new Cooldowns();
        mana = new Mana(this);
        roots = new Roots(this);
        shifter = new Shifter(this);
        spells = new Spells(this);
        abilities = new Abilities(this);
        storm = new StormRitual(this);

        Recipes.register(this);

        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(new WeaponListener(this), this);
        pm.registerEvents(new ItemListener(this), this);
        pm.registerEvents(new DropListener(), this);

        // Commands use the fallback prefix "rtm", so /rtm:help always works.
        // Names that already exist (help, give, list) stay with vanilla and are only reachable as /rtm:<name>.
        RtmCommands rc = new RtmCommands(this);
        CommandMap map = Bukkit.getCommandMap();
        map.register("rtm", new RtmCommands.Cmd(rc, "rtm", "RTM Swords Mod main command", false));
        map.register("rtm", new RtmCommands.Cmd(rc, "help", "RTM Swords Mod help", false));
        map.register("rtm", new RtmCommands.Cmd(rc, "mana", "Show your mana", false));
        map.register("rtm", new RtmCommands.Cmd(rc, "cast", "Cast a spell without a sword", false));
        map.register("rtm", new RtmCommands.Cmd(rc, "blockdamage", "Toggle Blast Punch block damage", false));
        map.register("rtm", new RtmCommands.Cmd(rc, "list", "List RTM item ids", false));
        map.register("rtm", new RtmCommands.Cmd(rc, "give", "Give an RTM item", true));
        map.register("rtm", new RtmCommands.Cmd(rc, "setmana", "Set max mana", true));
        map.register("rtm", new RtmCommands.Cmd(rc, "resetcd", "Reset cooldowns", true));

        BukkitScheduler s = Bukkit.getScheduler();
        s.runTaskTimer(this, mana::tick, 10L, 10L);
        s.runTaskTimer(this, roots::tick, 2L, 2L);
        s.runTaskTimer(this, abilities::tickCharges, 2L, 2L);
        s.runTaskTimer(this, shifter::tick, 5L, 5L);
        s.runTaskTimer(this, spells::tick, 10L, 10L);
        s.runTaskTimer(this, spells::tickFast, 2L, 2L);
        s.runTaskTimer(this, storm::tick, 100L, 100L);

        getLogger().info("==============================================");
        getLogger().info(" " + TITLE + " v" + getPluginMeta().getVersion() + " enabled");
        getLogger().info(" Made by " + AUTHOR + "  -  type /rtm:help");
        getLogger().info("==============================================");
    }

    @Override
    public void onDisable() {
        if (roots != null) roots.clearAll();
        if (mana != null) mana.saveAll();
        if (spells != null) spells.clearAll();
    }
}
