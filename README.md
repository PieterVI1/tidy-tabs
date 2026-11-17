# Tidy Tabs

A RuneLite plugin that plans a clean layout for your **real** bank tabs (so it also looks right on mobile) and walks you through the moves one at a time, bank fillers included.

## What it plans

| Tab | Layout |
|---|---|
| **Main tab** | Side by side: currencies in columns 1–4 (coins top-left), graceful (2×3 blocks), clue scrolls and scroll boxes. Arranged last, after everything else has moved out. |
| **1 Gear** | One 2-column, 5-row block per combat style (melee / magic / ranged by default): helm, body, legs, boots, weapon on the left; amulet, cape, gloves, ring, shield on the right. Each block holds your best item per slot, at the same position in every block, in every filler mode. Spec weapons and style-neutral gear (void, slayer helm, ring of suffering...) fill the 2 columns on the right. Below that is a slot grid: every row is one slot (helms, bodies, legs...), every set stands as a column (owned or placeholder), and single pieces fill their slot's row. Then a slayer block. |
| **2 Supplies** | Runes in rows of 5 on the right (pouch + elementals, combination, combat, utility runes), with the body rune at the right edge of the last row. Ammo fills the 3 columns left of the runes and the rest of the body rune's row. Then elemental staffs (air, water, earth, fire, then combination staffs; your best magic weapon stays in the gear tab), potions (or herblore recipe rows), food. |
| **3 Teleports** | Teleport jewellery & capes (and the dramen and lunar staffs), tablets, scrolls, other teleports. |
| **4 Skilling** | Skilling outfits as one column each (head, body, legs, feet) in skill order; outfits with more pieces (rogue's gloves) at the right edge with the extra piece underneath. Tools fill the space around them. Sailing supplies are a section of their own after the other skills: repair kits, cannonballs, salvage, ship parts, paints and the rest. |
| **5 Resources** | Logs with planks and nails right behind them, ores, bars, uncut above cut gems, raw fish & meat, hides, bones, essence, crafting. Sorted by tier. |
| **6 Herblore & farming** | Grimy herbs with the herblore tools (pestle and mortar, amulet of chemistry) right behind them, clean herbs, unf potions, secondaries, seeds, saplings, produce. |
| **7 Capes & cosmetics** | Skill capes with each hood under its cape, cosmetic outfits standing as columns, pets. |
| **8 Loot & misc** | Alchables (high alch beats the GE price), drops by value, trash below a gp threshold, clue step items (things emote clues ask for that would otherwise be loot), quest items, other. Tradeable gear that your best item outclasses ends up here too. |

Main, Gear, Supplies and Teleports, the tabs you use all the time, get the tidiest layout by default. The other tabs never spend more fillers than Balanced: small groups share rows, nothing is padded.

Sets are matched on the first word of the name (Justiciar, Ancestral, Karil's, Rune, Dragon...). A set column holds one piece per slot. Other pieces for the same slot (e.g. a dozen dragon weapons) fill their slot's row instead.

**Your own layout:** the table above is the built-in layout. Press **Edit** under *Layout* in the side panel to change it:

- Add, rename, delete and reorder tabs (up to 9). An empty tab is skipped.
- Move any group (Food, Pets, Runes, Logs...) to another tab or to *Not organised*, and change the order of the groups in a tab.
- Per tab: *Tidiest layout* spends fillers freely there.
- Per group: when it starts on a new row (*Never* puts it right behind the group before, like planks behind logs), and for grimy/clean herbs, uncut/cut gems and logs/planks whether their rows line up.
- *Copy* and *Paste* share a layout as text; *Reset* goes back to the built-in one.

Some groups get their special shape only when they share a tab: currency, graceful and pets go in columns; runes and ammo sit side by side; the food row sits above the brews when Food is in the potions' tab.

**Why is it there?** Hover any item in the sidebar preview to see why it was placed there, e.g. *"Outclassed by Osmumten's fang (23% of its melee power, limit 25%); Drop: 15,360 gp each"* or *"Herblore row for prayer potion: secondary"*.

**Outclassed:** every item gets a value per role: stab, slash, crush, ranged, magic, defence and prayer. For armour that's the attack bonus plus strength; for weapons it's attack × strength per tick. Tradeable gear moves to Loot when something you own for that slot matches or beats it in every bonus it offers (penalties don't count), or when even in its best role it has less than the *Outclassed gear %* (default 40%) of your best item for that role. Melee attack types are separate, so a crush weapon is measured against your best crush weapon, not your fang. Armour sets only move when every piece is outclassed. Untradeable outclassed gear stays, and its tooltip says so.

**Boss gear is never outclassed:** the data script reads the wiki's *Recommended equipment* setups on boss and Slayer strategy pages. Gear that is the top pick for its slot in 3+ setups (Justiciar, blowpipe), or a top or second pick in 15+ (fire cape, dragon defender), always stays in the gear tab. The tooltip names the bosses. Strength counts 3× as much as accuracy when ranking armour, and a few weapons with big passives (twisted bow, tumeken's shadow, scythe of vitur, bow of faerdhinen) get a damage multiplier.

**Boss gear section:** right under the best-in-slot block, popular wiki picks that aren't best in slot (dragon defender, blowpipe-level favourites) are grouped by style, most recommended first. Spec weapons are also sorted by how often the wiki recommends them. With **Account type** on Main (Auto reads it from the game), placeholders of popular boss gear you sold stay in that section so you remember to buy them back. Ironmen get them in the placeholder block at the bottom instead.

**Potion layout** setting:
- **Dense:** doses side by side, no gaps.
- **Dose columns:** 4/3/2/1 doses line up, two potions per row.
- **Recipe rows:** one row per potion that reads like its recipe: `grimy herb | clean herb | unf | secondary | (4) | (3) | (2) | (1)`. The herbs and secondaries move in with the potions. Herbs without their potion follow as `grimy | clean | unf | secondary` units, two per row. Built from the wiki's herblore recipes.

**Placeholders:** a gear placeholder whose item isn't in your bank, worn or in your inventory (borrowed gear, for example) never counts as best in slot. It goes to a "Placeholders (not owned)" block at the bottom of the gear tab. You don't need to bank everything first: worn and inventory items are checked automatically.

Everything is configurable: tab order, sharing a tab between kinds, style order, slot order, items that always or never count as best, thresholds.

## Bank fillers vs bank space

The **Bank fillers** setting decides how much space goes into lining things up:

- **Aligned:** every group on its own row, potion doses in columns, grimy herbs above clean ones, gear slots aligned. Uses the most fillers.
- **Balanced:** the best-in-slot gear block stays aligned. Small groups share a row when they fit, and nothing else is padded.
- **Compact:** no fillers, same order.
- **Auto** (default): the tidiest of the three whose extra fillers fit in your free bank space, read from the capacity counter at the bottom of the bank.

In every mode, gear that isn't best-in-slot (situational, utility, spare spec weapons, slayer) goes in full-width rows under the aligned top block, so no column is left half empty.

## The guide

Open the bank, open the Tidy Tabs side panel and press **Analyze bank**. Nothing is planned until you do. The plan then follows your changes until you close the bank. Press **Start guide**. The item to drag is highlighted in yellow and the drop target in green, with a one-line instruction under the bank. The guide uses the bank's default **Swap** rearrange mode. Each swap puts one slot in its final place, so after a new drop you're usually done in a handful of drags. 

The plugin never moves anything itself. Jagex's rules don't allow it.

## Item data

`tools/scrape_wiki.py` builds `src/main/resources/com/tidytabs/item_data.json.gz` from the [OSRS Wiki](https://oldschool.runescape.wiki) (item ids, equipment stats and weapon types, plus category tags such as teleport, potion, logs and herbs). Nothing is fetched at runtime. Refresh it with:

```
python tools/scrape_wiki.py
```

At runtime, live equipment stats, alch values and GE prices come from the RuneLite client.

## Development

```
./gradlew test   # layout + guide tests, incl. a simulated bank that follows the guide to completion
./gradlew run    # starts RuneLite with the plugin loaded (on Windows: double-click run.bat)
```

### Previewing layouts without the game

1. In the plugin panel: **Analyze bank**, then **Copy bank for debugging**.
2. Paste the clipboard into a `.tsv` file in `bankdumps/` (git-ignored), e.g. `bankdumps/main.tsv`.
3. Run `./gradlew preview` and open `build/preview/index.html` in a browser.

The page shows every planned tab as the bank grid, with item icons, section colours, faded placeholders and dashed bank fillers. Hover an item for the same reason and debug details as in the plugin. Switch between filler modes and potion layouts at the top. `./gradlew test --tests '*RealBankTest*' -i` prints the same plans as text.
