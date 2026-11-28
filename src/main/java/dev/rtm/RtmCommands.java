package dev.rtm;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Commands. They are registered with the fallback prefix "rtm", so they always work as
 * /rtm:help, /rtm:mana, /rtm:cast and so on, even when another plugin owns the plain name.
 */
public final class RtmCommands {
    private static final List<String> TOPICS = List.of("controls", "weapons", "spells", "mana", "items", "recipes", "ritual", "commands");
    private static final List<String> SUBS = List.of("help", "mana", "cast", "give", "list", "blockdamage", "setmana", "resetcd", "pack", "debug", "fix", "3d");

    private final RtmSwords pl;

    RtmCommands(RtmSwords pl) {
        this.pl = pl;
    }

    /** One registered command label. */
    public static final class Cmd extends Command {
        private final RtmCommands rc;
        private final boolean root;

        public Cmd(RtmCommands rc, String name, String description, boolean admin) {
            super(name);
            this.rc = rc;
            this.root = name.equals("rtm");
            setDescription(description);
            setUsage("/" + name);
            if (admin) setPermission("rtm.admin");
        }

        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!testPermission(sender)) return true;
            if (root) {
                String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "help";
                String[] rest = args.length > 0 ? Arrays.copyOfRange(args, 1, args.length) : args;
                rc.run(sender, sub, rest);
            } else {
                rc.run(sender, getName(), args);
            }
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String alias, String[] args) {
            if (root) {
                if (args.length <= 1) return filter(SUBS, args.length == 0 ? "" : args[0]);
                return rc.complete(args[0].toLowerCase(Locale.ROOT), Arrays.copyOfRange(args, 1, args.length));
            }
            return rc.complete(getName(), args);
        }
    }

    private static List<String> filter(List<String> options, String prefix) {
        List<String> out = new ArrayList<>();
        for (String s : options) if (s.startsWith(prefix.toLowerCase(Locale.ROOT))) out.add(s);
        return out;
    }

    List<String> complete(String sub, String[] args) {
        String last = args.length == 0 ? "" : args[args.length - 1];
        switch (sub) {
            case "help":
                return args.length <= 1 ? filter(TOPICS, last) : List.of();
            case "cast": {
                List<String> names = new ArrayList<>();
                for (Spells.Spell s : Spells.WAND) names.add(s.name().toLowerCase(Locale.ROOT));
                return args.length <= 1 ? filter(names, last) : List.of();
            }
            case "give": {
                if (args.length <= 1) {
                    List<String> names = new ArrayList<>();
                    for (Items.Id id : Items.Id.values()) names.add(id.name().toLowerCase(Locale.ROOT));
                    return filter(names, last);
                }
                if (args.length == 3) return playerNames(last);
                return List.of();
            }
            case "setmana":
                return args.length == 2 ? playerNames(last) : List.of();
            case "resetcd":
                return args.length == 1 ? playerNames(last) : List.of();
            case "blockdamage":
                return args.length <= 1 ? filter(List.of("on", "off"), last) : List.of();
            default:
                return List.of();
        }
    }

    private static List<String> playerNames(String prefix) {
        List<String> out = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getName().toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT))) out.add(p.getName());
        }
        return out;
    }

    // ------------------------------------------------------------------ dispatch

    void run(CommandSender s, String sub, String[] args) {
        boolean admin = sub.equals("give") || sub.equals("setmana") || sub.equals("resetcd");
        if (admin && !s.hasPermission("rtm.admin")) {
            msg(s, "You need the rtm.admin permission for that.", NamedTextColor.RED);
            return;
        }
        switch (sub) {
            case "help" -> help(s, args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "");
            case "mana" -> showMana(s);
            case "cast" -> cast(s, args);
            case "give" -> give(s, args);
            case "list" -> list(s);
            case "blockdamage" -> blockDamage(s, args);
            case "setmana" -> setMana(s, args);
            case "resetcd" -> resetCd(s, args);
            case "pack" -> pack(s);
            case "debug" -> debug(s);
            case "fix" -> fix(s);
            case "3d" -> toggle3d(s);
            default -> {
                msg(s, "Unknown subcommand '" + sub + "'. Try /rtm:help", NamedTextColor.RED);
            }
        }
    }

    private static void msg(CommandSender s, String text, NamedTextColor c) {
        s.sendMessage(Component.text(text, c));
    }

    private static void line(CommandSender s, String text) {
        s.sendMessage(Component.text(text, NamedTextColor.GRAY));
    }

    private static void head(CommandSender s, String title) {
        s.sendMessage(Component.text("\u2550\u2550 " + title + " \u2550\u2550", NamedTextColor.AQUA));
    }

    // ------------------------------------------------------------------ help

    private void help(CommandSender s, String topic) {
        switch (topic) {
            case "controls" -> {
                head(s, "Controls");
                line(s, "Right-click: the weapon's main ability");
                line(s, "Sneak + right-click: alternate ability (Gravity Pin, Katana element, wand: next spell)");
                line(s, "Hold right-click (Gravity Hammer): charge the Slam, release to smash");
                line(s, "F (swap hands): cast the weapon's spell (costs mana)");
                line(s, "Sneak + F: Slime Form on the Shapeshifter, previous spell on the Mana Wand");
                line(s, "Sneak + scroll wheel: change Shapeshifter form");
                line(s, "Soul Bow: draw and shoot like a normal bow");
            }
            case "weapons" -> {
                head(s, "Weapons (damage in points, 2 = 1 heart)");
                line(s, "Gravity Hammer 9 dmg (3D model, toggle /rtm:3d): Slam (8s), Gravity Pin (15s). Spell: Gravity Collapse");
                line(s, "Chain Scythe 6 dmg, speed 1.9: Hook Pull (6s). Spell: Sticky Steel Thread");
                line(s, "Soul Bow: each kill = +8% draw speed, +5% damage (max 10). At 10: Speed II + Strength II and a Ghost Volley (7 homing piercing arrows, 6 dmg, burst on impact). Spell: Magic Sense (lock-on 16 / 32 blocks)");
                line(s, "Elemental Katana 7 dmg: Fire, Ice, Lightning, Earth (sneak + right-click to switch). Spell: Water Blade");
                line(s, "Boomerang Axe 8 thrown / 6 melee: throw (4s). Spell: Black Flame");
                line(s, "Shadow Daggers 4 dmg, speed 3.0: Backstab +4. Shadow Dash (6s): 10 blocks, slashes enemies, next hit is a guaranteed backstab. Spell: Great Sage");
                line(s, "Cannon Gauntlet 3 dmg: Blast Punch 10 dmg (5s, 1 gunpowder). Spell: Mana Cannon");
                line(s, "Vampire Blade 4 dmg (8 at night): lifesteal, hits cause bleeding (up to 3 stacks, 1 dmg/s each, 5s), Blood Surge (20s). Spell: Predator");
                line(s, "Combo Whip 3 dmg, reach 5: combo up to +5, finisher lash (8s). Spell: Black Lightning (real black lightning bolts)");
                line(s, "Shapeshifter: every weapon and 4 tools in one item. Spell: Slime Form (you turn into a blue slime)");
                line(s, "Mana Wand: casts the sword-free spells only (Blink, Mend, Mana Shield, Arcane Bolt)");
            }
            case "spells" -> {
                head(s, "Spells (mana cost, cooldown)");
                for (Spells.Spell sp : Spells.Spell.values()) {
                    String cost = sp == Spells.Spell.GREAT_SAGE ? "toggle, 2 mana/s"
                            : sp == Spells.Spell.GRAVITY_COLLAPSE ? "full mana, " + sp.cd + "s"
                            : sp.cost + " mana, " + sp.cd + "s";
                    line(s, sp.label + ": " + cost + (sp.util ? "  [no sword needed]" : ""));
                }
                line(s, "Weapon spells only work with their own weapon. The Mana Wand and /rtm:cast use the [no sword needed] spells.");
            }
            case "mana" -> {
                head(s, "Mana");
                line(s, "Pool: 100 base. Each Mana Crystal you use adds +10 (cap 300).");
                line(s, "Regen: 1 per second, 2 per second while standing still. It pauses for 2s after casting.");
                line(s, "Mana Potion: restores 50.");
                line(s, "Overcast: casting without enough mana drains your health for the missing amount.");
                line(s, "No sword? Craft a Mana Wand, or use /rtm:cast <spell> for the sword-free spells.");
                line(s, "Sword-free spells: Blink (teleport), Mend (heal 6 hearts), Mana Shield (absorption), Arcane Bolt (ranged 7 dmg).");
            }
            case "items" -> {
                head(s, "Where materials come from");
                for (Items.Id id : Items.Id.values()) {
                    if (id.weapon() || id.lore.isEmpty()) continue;
                    line(s, id.display + ": " + id.lore.get(0));
                }
            }
            case "recipes" -> {
                head(s, "Recipes (shapeless, any arrangement)");
                for (String r : Recipes.TEXT) line(s, r);
            }
            case "ritual" -> {
                head(s, "Storm Ritual");
                line(s, "1. Put a Lightning Rod on top of a Block of Copper, outdoors with open sky above.");
                line(s, "2. Place a Candle on each of the 4 sides of the copper block.");
                line(s, "3. Right-click the Lightning Rod with a Storm Catalyst (2 Mana Shards + Copper Ingot + Prismarine Crystals).");
                line(s, "4. After 5 seconds lightning strikes and a 5 minute thunderstorm begins.");
                line(s, "During the storm up to 3 Witches spawn near the altar, and they can drop Storm Hearts.");
                line(s, "Lightning mode on the Katana chains at 30% during the ritual storm. Each altar recharges for 10 minutes.");
            }
            case "commands" -> {
                head(s, "Commands (all work as /rtm:<name> too)");
                line(s, "/rtm:help [topic]   this help");
                line(s, "/rtm:mana   show your mana");
                line(s, "/rtm:cast <spell>   cast a spell without a sword");
                line(s, "/rtm:blockdamage <on|off>   let Blast Punch break weak blocks");
                line(s, "/rtm:list   list item ids");
                line(s, "/rtm:pack   re-send the resource pack (textures)");
                line(s, "/rtm:debug   show the held item's texture tag");
                line(s, "/rtm:fix   repair the textures of all RTM items in your inventory");
                line(s, "/rtm:3d   toggle the Gravity Hammer's 3D model (hold the hammer or Shapeshifter)");
                line(s, "/rtm:give <item> [amount] [player]   (admin)");
                line(s, "/rtm:setmana <max mana> [player]   (admin)");
                line(s, "/rtm:resetcd [player]   (admin)");
            }
            default -> {
                s.sendMessage(Component.text("\u2550\u2550 RTM Swords Mod \u2550\u2550", NamedTextColor.AQUA));
                s.sendMessage(Component.text("Made by " + RtmSwords.AUTHOR + "  -  v" + pl.getPluginMeta().getVersion(), NamedTextColor.GOLD));
                line(s, "Custom weapons, mana and spells. Pick a topic:");
                Component row = Component.empty();
                for (String t : TOPICS) {
                    row = row.append(Component.text("[" + t + "] ", NamedTextColor.GREEN)
                            .clickEvent(ClickEvent.runCommand("/rtm:help " + t)));
                }
                s.sendMessage(row);
                line(s, "Or type /rtm:help <topic>");
            }
        }
    }

    // ------------------------------------------------------------------ player commands

    private Player player(CommandSender s) {
        if (s instanceof Player p) return p;
        msg(s, "Only players can use that.", NamedTextColor.RED);
        return null;
    }

    private void showMana(CommandSender s) {
        Player p = player(s);
        if (p == null) return;
        msg(p, "Mana: " + (int) pl.mana.get(p) + "/" + pl.mana.max(p), NamedTextColor.AQUA);
    }

    private void cast(CommandSender s, String[] args) {
        Player p = player(s);
        if (p == null) return;
        if (args.length == 0) {
            StringBuilder sb = new StringBuilder("Usage: /rtm:cast <spell>. Spells: ");
            for (Spells.Spell sp : Spells.WAND) sb.append(sp.name().toLowerCase(Locale.ROOT)).append(' ');
            msg(p, sb.toString().trim(), NamedTextColor.YELLOW);
            return;
        }
        Spells.Spell sp = Spells.Spell.byName(String.join(" ", args));
        if (sp == null) {
            msg(p, "Unknown spell. Use /rtm:help spells", NamedTextColor.RED);
            return;
        }
        pl.spells.cast(p, sp, null, null, true);
    }

    private void blockDamage(CommandSender s, String[] args) {
        Player p = player(s);
        if (p == null) return;
        boolean on = args.length > 0 ? args[0].equalsIgnoreCase("on") : !pl.abilities.blockDamage(p);
        pl.abilities.setBlockDamage(p, on);
        msg(p, "Blast Punch block damage: " + (on ? "ON" : "OFF"), NamedTextColor.YELLOW);
    }

    private void list(CommandSender s) {
        head(s, "Item ids");
        StringBuilder sb = new StringBuilder();
        for (Items.Id id : Items.Id.values()) sb.append(id.name().toLowerCase(Locale.ROOT)).append(", ");
        line(s, sb.substring(0, sb.length() - 2));
    }

    private void pack(CommandSender s) {
        Player p = player(s);
        if (p == null) return;
        if (pl.sendPack(p)) msg(p, "Sending the RTM resource pack...", NamedTextColor.GREEN);
        else msg(p, "No resource pack URL is set. An admin must set resource-pack.url in plugins/RTM_Swords_Mod/config.yml", NamedTextColor.YELLOW);
    }


    private void debug(CommandSender s) {
        Player p = player(s);
        if (p == null) return;
        ItemStack it = p.getInventory().getItemInMainHand();
        Items.Id id = Items.idOf(it);
        if (id == null) {
            msg(p, "Hold an RTM item in your main hand.", NamedTextColor.YELLOW);
            return;
        }
        String have = "none";
        if (it.getItemMeta().hasCustomModelDataComponent()) {
            List<String> strings = it.getItemMeta().getCustomModelDataComponent().getStrings();
            if (!strings.isEmpty()) have = strings.get(0);
        }
        String want = Items.expectedModel(it.getItemMeta(), id);
        msg(p, "Item: " + id.name().toLowerCase(Locale.ROOT) + "   tag: " + have + "   expected: " + want
                + "   mode: " + (Items.useItemModel() ? "item_model" : "custom_model_data")
                + (have.equals(want) ? "   (OK)" : "   (STALE - run /rtm:fix)"), NamedTextColor.AQUA);
    }

    private void toggle3d(CommandSender s) {
        Player p = player(s);
        if (p == null) return;
        ItemStack it = p.getInventory().getItemInMainHand();
        Items.Id id = Items.idOf(it);
        if (id != Items.Id.GRAVITY_HAMMER && id != Items.Id.SHAPESHIFTER) {
            msg(p, "Hold the Gravity Hammer (or the Shapeshifter) to toggle its 3D model.", NamedTextColor.YELLOW);
            return;
        }
        boolean on = !Items.is3d(it.getItemMeta());
        Items.set3d(it, on);
        p.getInventory().setItemInMainHand(it);
        msg(p, "Gravity Hammer 3D model: " + (on ? "ON" : "OFF"), NamedTextColor.LIGHT_PURPLE);
    }

    private void fix(CommandSender s) {
        Player p = player(s);
        if (p == null) return;
        int n = Items.refreshAll(p);
        msg(p, n == 0 ? "All your RTM items are already up to date." : "Updated " + n + " RTM item(s). Re-equip them if the texture does not change.", NamedTextColor.GREEN);
    }

    // ------------------------------------------------------------------ admin

    private void give(CommandSender s, String[] args) {
        if (args.length == 0) {
            msg(s, "Usage: /rtm:give <item> [amount] [player]", NamedTextColor.YELLOW);
            return;
        }
        Items.Id id;
        try {
            id = Items.Id.valueOf(args[0].toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            msg(s, "Unknown item. Use /rtm:list", NamedTextColor.RED);
            return;
        }
        int amount = 1;
        if (args.length > 1) {
            try {
                amount = Math.max(1, Math.min(64, Integer.parseInt(args[1])));
            } catch (NumberFormatException e) {
                msg(s, "Amount must be a number.", NamedTextColor.RED);
                return;
            }
        }
        Player target = args.length > 2 ? Bukkit.getPlayerExact(args[2]) : (s instanceof Player pp ? pp : null);
        if (target == null) {
            msg(s, "Player not found.", NamedTextColor.RED);
            return;
        }
        int n = id.weapon() ? 1 : amount;
        for (int i = 0; i < (id.weapon() ? amount : 1); i++) {
            ItemStack stack = Items.create(id);
            stack.setAmount(id.weapon() ? 1 : n);
            Fx.give(target, stack);
        }
        msg(s, "Gave " + amount + " x " + id.display + " to " + target.getName(), NamedTextColor.GREEN);
    }

    private void setMana(CommandSender s, String[] args) {
        if (args.length == 0) {
            msg(s, "Usage: /rtm:setmana <max mana " + 10 + "-" + Mana.CAP + "> [player]", NamedTextColor.YELLOW);
            return;
        }
        Player target = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : (s instanceof Player pp ? pp : null);
        if (target == null) {
            msg(s, "Player not found.", NamedTextColor.RED);
            return;
        }
        try {
            pl.mana.setMax(target, Integer.parseInt(args[0]));
            pl.mana.set(target, pl.mana.max(target));
            msg(s, target.getName() + " now has " + pl.mana.max(target) + " max mana.", NamedTextColor.GREEN);
        } catch (NumberFormatException e) {
            msg(s, "Amount must be a number.", NamedTextColor.RED);
        }
    }

    private void resetCd(CommandSender s, String[] args) {
        Player target = args.length > 0 ? Bukkit.getPlayerExact(args[0]) : (s instanceof Player pp ? pp : null);
        if (target == null) {
            msg(s, "Player not found.", NamedTextColor.RED);
            return;
        }
        pl.cooldowns.clear(target);
        pl.shifter.clear(target);
        msg(s, "Cooldowns and form timers reset for " + target.getName(), NamedTextColor.GREEN);
    }
}
