# RTM Swords Mod  (Paper 1.21.11 plugin)
Made by **AkEditorzz**.

## Build
Needs JDK 21 and Maven:

    mvn package

Copy `target/RTM_Swords_Mod.jar` into your server's `plugins/` folder and restart.
(In IntelliJ: open this folder as a Maven project, then Maven > Lifecycle > package.)

## Seeing it in /plugins
`/plugins` lists **RTM_Swords_Mod** (plugin names cannot contain spaces). Click the name, or run
`/version RTM_Swords_Mod`, to see the author (AkEditorzz) and description. The console also prints a banner on startup.

## Help
`/rtm:help` (also `/rtm:help controls|weapons|spells|mana|items|recipes|ritual|commands`).
All commands work as `/rtm:<name>`: help, mana, cast, blockdamage, list, give*, setmana*, resetcd*  (*admin, permission `rtm.admin`).

## Controls
- Right-click: weapon ability. Sneak + right-click: alternate (Gravity Pin, Katana element, wand next spell).
- Hold right-click with the Gravity Hammer to charge the Slam.
- **F** (swap hands): cast the weapon's spell. Sneak + F: Slime Form (Shapeshifter) / previous spell (wand).
- Sneak + scroll: change Shapeshifter form.

## Casting without a sword
- **Mana Wand**: Blaze Rod + 3 Mana Shards + 1 Mana Crystal. Right-click casts the selected spell.
- `/rtm:cast <spell>` works with empty hands.
- Weapon spells cost 25% more without their weapon. Blink, Mend and Mana Shield are sword-free spells at normal cost.

## Notes
- Items are vanilla items with custom data, so they look like their base item (no resource pack).
- Mana is shown on the action bar while you hold an RTM item.
