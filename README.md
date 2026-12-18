# Tidy Tabs

A RuneLite plugin that plans a clean layout for your **real** bank tabs (so it also looks right on mobile) and walks you through the moves one at a time, bank fillers included.

## What it plans

| Tab | Layout |
|---|---|
| **Main tab** | Side by side: currencies in columns 1–4 (coins top-left), graceful (2×3 blocks), pets. Scroll boxes and clue scrolls follow right behind the last currency item. Arranged last, after everything else has moved out. |
| **1 Gear** | One 2-column, 5-row block per combat style (melee / magic / ranged by default): helm, body, legs, boots, weapon on the left; amulet, cape, gloves, ring, shield on the right. Each block holds your best item per slot, at the same position in every block, in every filler mode. Spec weapons and style-neutral gear (void, slayer helm, ring of suffering...) fill the 2 columns on the right. Below that is a slot grid: every row is one slot (helms, bodies, legs...), every set stands as a column (owned or placeholder), and single pieces fill their slot's row. Then a slayer block. |
| **2 Supplies** | Runes in rows of 5 on the right (pouch + elementals, combination, combat, utility runes), with the body rune at the right edge of the last row. Ammo fills the 3 columns left of the runes and the rest of the body rune's row. Then elemental staffs (air, water, earth, fire, then combination staffs; your best magic weapon stays in the gear tab), potions (or herblore recipe rows), food. |
| **3 Teleports** | Teleport jewellery & capes (and the dramen and lunar staffs, and achievement diary items of every tier), tablets, scrolls ("Pest control teleport"...), other teleports. Two small groups share a row, one per half. |
| **4 Skilling** | Skilling outfits as one column each (head, body, legs, feet) in skill order; outfits with more pieces (rogue's gloves) at the right edge with the extra piece underneath. Tools fill the space around them. A skill never straddles two bands of 8 columns: when one doesn't fit the end of a band it starts the next one, and a smaller skill that fits fills the gap, so few fillers are needed and skill order mostly holds. Sailing supplies are a section of their own after the other skills: repair kits, cannonballs, salvage, ship parts, paints and the rest. |
| **5 Resources** | Logs with planks and nails right behind them, ores, bars, uncut above cut gems, raw fish & meat, hides, hunter meat, furs and other hunter loot (kebbit spikes, bird feathers, antlers; meat and furs by Hunter level), bones, essence, crafting. Sorted by tier. |
| **6 Herblore & farming** | Grimy herbs with the herblore tools (pestle and mortar, amulet of chemistry) right behind them, clean herbs, unf potions, secondaries, seeds, saplings, produce. |
| **7 Capes & cosmetics** | Skill capes with each hood under its cape, cosmetic outfits standing as columns. |
| **8 Loot & misc** | Alchables (high alch beats the GE price), drops by value, trash below a gp threshold, clue step items (things emote clues ask for that would otherwise be loot), quest items, finished quest items, other. Tradeable gear that your best item outclasses ends up here too. |

Main, Gear, Supplies and Teleports, the tabs you use all the time, get the tidiest layout by default. The other tabs never spend more fillers than Balanced: small groups share rows, nothing is padded.

Sets are matched on the first word of the name (Justiciar, Ancestral, Karil's, Rune, Dragon...). A set column holds one piece per slot. Other pieces for the same slot (e.g. a dozen dragon weapons) fill their slot's row instead.

**Your own layout:** the table above is the built-in layout. Press **Edit** under *Layout* in the side panel to change it. The editor shows every tab with its groups underneath, and after *Analyze bank* how many of your items each group holds (empty groups are greyed out).

- Drag a group to change its place in a tab, or drop it under another tab (or *Not organised*) to move it there. Drag a tab to reorder the tabs. Alt+Up/Down does the same with the keyboard.
- Right-click a tab to rename or delete it, move it, or switch on *Tidiest layout* (spend fillers freely there). Double-click a tab to rename it. *Add tab* adds one (up to 9); an empty tab is skipped.
- Right-click a group to move it to another tab, or to set when it starts on a new row (*Never* puts it right behind the group before, like planks behind logs) and, for grimy/clean herbs, uncut/cut gems and logs/planks, whether their rows line up. Groups with a non-default option show it in grey.
- *Copy* and *Paste* share a layout as text; *Reset* goes back to the built-in one.

Some groups get their special shape only when they share a tab: currency, graceful and pets go in columns; runes and ammo sit side by side; the food row sits above the brews when Food is in the potions' tab.

**Fits in your house:** on ironman accounts (setting *Fits in your house*: Ironman only, Always or Never), costumes, toys and clue rewards that your player-owned house's costume room can store go to a *Fits in your house* section in Capes & cosmetics, so they don't need bank slots. Your Construction level decides which furniture counts: magic wardrobe 42, fancy dress box 44, armour case 46, oak treasure chest 48 (beginner and easy clue rewards), toy box 50, cape rack 54, teak treasure chest 66 (medium), mahogany treasure chest 84 (hard, elite, master). The tooltip names the furniture and how much a first tier holds. Only items that were in Outfits, Trash, Other or Finished quest items move: gear you use, skill capes, clue step items and anything worth selling or alching stay. Which furniture stores what comes from the wiki's costume room pages.

**Where the wiki's categories are fixed up:** the wiki tags clay, seaweed and buckets of water as food (they go to Crafting), potatoes, cabbages and fruit as food (Produce), jangerberries and garlic as food (Secondaries). Storage bags (coal bag, fish barrel, herb sack...), firelighters, impling jars and compost count as tools. Vials and coconut milk sit with the secondaries; unenchanted gold and gem jewellery, plain battlestaffs, dyes and silk with Crafting; bolt tips and crossbow limbs with the fletching materials. Ecto-tokens, ancient shards and frog tokens are currency. Blighted spell sacks and burnt pages go with the runes, the imbued/saturated heart with the potions, dwarf cannon parts with the slayer gear, mounted boss heads with the cosmetics. On free-to-play worlds the " (Members)" suffix is ignored.

**Finished quest items:** when you press *Analyze bank*, the plugin reads which quests you've finished. An untradeable quest item whose quests (from the wiki) are all finished goes to *Finished quest items* in Loot & misc, with a tooltip naming the quests. It's a hint, not an order: check the wiki before you drop or destroy something. Items you still use afterwards (druid pouch) are never flagged.

**Why is it there?** Hover any item in the sidebar preview to see why it was placed there, e.g. *"Outclassed by Osmumten's fang (23% of its melee power, limit 25%); Drop: 15,360 gp each"* or *"Herblore row for prayer potion: secondary"*.

**Outclassed:** every item gets a value per role: stab, slash, crush, ranged, magic, defence and prayer. For armour that's the attack bonus plus strength; for weapons it's attack × strength per tick. Tradeable gear moves to Loot when something you own for that slot matches or beats it in every bonus it offers (penalties don't count), or when even in its best role it has less than the *Outclassed gear %* (default 40%) of your best item for that role. Melee attack types are separate, so a crush weapon is measured against your best crush weapon, not your fang. Armour sets only move when every piece is outclassed. Untradeable outclassed armour and jewellery go to Capes & cosmetics (ironman armour, quest helmets), except gear worn for its effect: void, salve amulets, god capes, Shayzien armour, Ava's devices, ring of recoil. Untradeable outclassed weapons and shields stay (keris, wolfbane...), and their tooltip says so.

**Boss gear is never outclassed:** the data script reads the wiki's *Recommended equipment* setups on boss and Slayer strategy pages. Gear that is the top pick for its slot in 3+ setups (Justiciar, blowpipe), or a top or second pick in 15+ (fire cape, dragon defender), always stays in the gear tab. The tooltip names the bosses. Strength counts 3× as much as accuracy when ranking armour, and a few weapons with big passives (twisted bow, tumeken's shadow, scythe of vitur, bow of faerdhinen) get a damage multiplier.

**Boss gear section:** right under the best-in-slot block, popular wiki picks that aren't best in slot (dragon defender, blowpipe-level favourites) are grouped by style, most recommended first. Spec weapons are also sorted by how often the wiki recommends them. With **Account type** on Main (Auto reads it from the game), placeholders of popular boss gear you sold stay in that section so you remember to buy them back. Ironmen get them in the placeholder block at the bottom instead.

**Potion layout** setting:
- **Dense:** doses side by side, no gaps.
- **Dose columns:** 4/3/2/1 doses line up, two potions per row.
- **Recipe rows:** one row per potion that reads like its recipe: `grimy herb | clean herb | unf | secondary | (4) | (3) | (2) | (1)`. The herbs and secondaries move in with the potions. Herbs without their potion follow as `grimy | clean | unf | secondary` units, two per row. Built from the wiki's herblore recipes.

**Placeholders:** a gear placeholder whose item isn't in your bank, worn or in your inventory (borrowed gear, for example) never counts as best in slot. It goes to a "Placeholders (not owned)" block at the bottom of the gear tab. You don't need to bank everything first: worn and inventory items are checked automatically.

In the settings: combat style order, slot order, items that always or never count as best, thresholds and more.

## Bank fillers vs bank space

The **Bank fillers** setting decides how much space goes into lining things up:

- **Aligned:** every group on its own row, potion doses in columns, grimy herbs above clean ones, gear slots aligned. Uses the most fillers.
- **Balanced:** the best-in-slot gear block stays aligned. Small groups share a row when they fit, and nothing else is padded.
- **Compact:** no fillers, same order.
- **Auto** (default): the tidiest of the three whose extra fillers fit in your free bank space, read from the capacity counter at the bottom of the bank.

In every mode, gear that isn't best-in-slot (situational, utility, spare spec weapons, slayer) goes in full-width rows under the aligned top block, so no column is left half empty.

## The guide

Open the bank, open the Tidy Tabs side panel and press **Analyze bank**. Nothing is planned until you do. The plan then follows your changes until you close the bank.

Under *Plan*, the tab bar shows every planned tab with its first item, like the bank's own tab bar; the green line under each tab shows how much of it is already in place. Click a tab to see its plan. Slots that already hold the right item are dimmed, so what's left stands out. Tick **Guide only this tab** to organise just the tab you're viewing: the guide then only moves items into and out of that tab, then puts it in order. Otherwise it organises the whole bank.

Press **Start guide**. The item to drag (and the tab to open) is highlighted in orange and the drop target in green, with a one-line instruction under the bank. The guide mixes the bank's two rearrange modes and tells you when to flip the Swap/Insert button:

- **Swap** fixes scattered items: each swap puts at least one item in its final slot.
- **Insert** fixes runs: when a whole row is a slot off (one new item near the top of a tab), one insert shifts it all into place.

For every drag the guide works out how many drags each mode would still need, looks one drag ahead, and picks the drag that saves the most. A mode switch counts as half a drag, and it prefers drags near the top of the tab. On small test tabs this finds the true minimum every time.

Items that move to another tab are dropped on its tab button, which puts them at the end of the tab. The guide works out which items can land in their final spot that way and sends those in planned order; the rest need one insert afterwards anyway. It picks items from the tab you have open first. In the main view (all items) you can drop items on any tab button without switching tabs. There, an item that belongs a few rows away in another tab is dragged straight into its spot in Insert mode: one drag instead of two.

On the test banks the guide stays within about 2% of the best an insert-only guide could do, and it uses swaps where they beat that. Turn off **Use insert mode** to swap only.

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
