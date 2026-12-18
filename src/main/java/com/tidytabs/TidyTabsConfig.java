package com.tidytabs;

import com.tidytabs.layout.LayoutSettings;
import com.tidytabs.layout.PotionLayout;
import com.tidytabs.layout.SkillColumns;
import java.awt.Color;
import net.runelite.client.config.Alpha;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;

@ConfigGroup(TidyTabsConfig.GROUP)
public interface TidyTabsConfig extends Config
{
	String GROUP = "tidytabs";
	/** The layout profile as JSON (edited in the side panel, not shown here). */
	String PROFILE_KEY = "layoutProfile";

	@ConfigSection(name = "Tabs", description = "Which tabs are organised. Which groups go in which tab is set in the Layout part of the side panel", position = 0)
	String tabsSection = "tabs";

	@ConfigSection(name = "Gear tab", description = "How the gear tab is laid out", position = 1)
	String gearSection = "gear";

	@ConfigSection(name = "Other tabs", description = "How the other tabs are laid out", position = 2)
	String layoutSection = "layout";

	@ConfigSection(name = "Guide", description = "The step by step move guide", position = 3)
	String guideSection = "guide";

	// ---------------------------------------------------------------- tabs

	enum FillerUse
	{
		/** Tidiest layout that fits in your free bank space. */
		AUTO,
		ALIGNED,
		BALANCED,
		COMPACT,
	}

	@ConfigItem(keyName = "fillerUse", name = "Bank fillers", position = -1, section = tabsSection,
		description = "Aligned: every group on its own row, potion doses and herbs lined up (most fillers). "
			+ "Balanced: gear slots aligned, small groups share rows (few fillers). Compact: no fillers. "
			+ "Auto: the tidiest one that fits in your free bank space.")
	default FillerUse fillerUse()
	{
		return FillerUse.AUTO;
	}

	@ConfigItem(keyName = "firstTab", name = "First tab", position = 1, section = tabsSection,
		description = "Bank tab the first managed tab goes into. Raise this to keep your own tabs in front.")
	@Range(min = 1, max = 9)
	default int firstTab()
	{
		return 1;
	}

	@ConfigItem(keyName = "manageMainTab", name = "Organise main tab", position = 0, section = tabsSection,
		description = "Arrange the untabbed main area too: coins first, other currencies, graceful, clue scrolls")
	default boolean manageMainTab()
	{
		return true;
	}

	// ---------------------------------------------------------------- gear

	enum AccountType
	{
		/** Read it from the game. */
		AUTO,
		MAIN,
		IRONMAN,
	}

	@ConfigItem(keyName = "accountType", name = "Account type", position = -1, section = gearSection,
		description = "Main: placeholders of popular boss gear you sold stay in the Boss gear section so you can buy "
			+ "them back. Ironman: they go to the placeholder block at the bottom. Auto reads it from the game.")
	default AccountType accountType()
	{
		return AccountType.AUTO;
	}

	enum StyleOrder
	{
		MELEE_MAGIC_RANGED,
		MELEE_RANGED_MAGIC,
		RANGED_MELEE_MAGIC,
		RANGED_MAGIC_MELEE,
		MAGIC_MELEE_RANGED,
		MAGIC_RANGED_MELEE,
	}

	@ConfigItem(keyName = "styleOrder", name = "Style order", position = 0, section = gearSection,
		description = "Left to right order of the 2 column combat style blocks")
	default StyleOrder styleOrder()
	{
		return StyleOrder.MELEE_MAGIC_RANGED;
	}

	@ConfigItem(keyName = "slotOrder", name = "Slot order", position = 1, section = gearSection,
		description = "Slots in each best-in-slot block, read 2 per row. Slots you leave out (default: AMMO) "
			+ "go to the situational rows. Slots: HEAD, CAPE, NECK, AMMO, WEAPON, SHIELD, BODY, LEGS, HANDS, FEET, RING")
	default String slotOrder()
	{
		return LayoutSettings.DEFAULT_SLOT_ORDER;
	}

	@ConfigItem(keyName = "alignGearSlots", name = "Align slots", position = 2, section = gearSection,
		description = "Keep each slot at the same spot in every style block, using bank fillers for slots you have nothing for")
	default boolean alignGearSlots()
	{
		return true;
	}

	@ConfigItem(keyName = "preferredItems", name = "Always best", position = 3, section = gearSection,
		description = "Comma separated item names that always count as best in their slot (e.g. Twisted bow, Scythe of vitur)")
	default String preferredItems()
	{
		return "";
	}

	@ConfigItem(keyName = "demotedItems", name = "Never best", position = 4, section = gearSection,
		description = "Comma separated item names that never count as best in their slot")
	default String demotedItems()
	{
		return "";
	}

	@ConfigItem(keyName = "outclassedPercent", name = "Outclassed gear %", position = 5, section = gearSection,
		description = "Tradeable gear moves to the loot tab when something you own for that slot is equal or better "
			+ "in every stat, or when even in its best role (stab, slash, crush, ranged, magic, defence, prayer) it has "
			+ "less than this % of your best item for that role. Armour sets only move when every piece is outclassed. 0 = off.")
	@Range(max = 100)
	default int outclassedPercent()
	{
		return 40;
	}

	@ConfigItem(keyName = "placeholdersCanBeBest", name = "Unowned placeholders as best", position = 7, section = gearSection,
		description = "Let placeholders of gear that isn't in your bank, worn or in your inventory count as best in slot. "
			+ "Off: they go to a 'Placeholders (not owned)' block at the bottom of the gear tab.")
	default boolean placeholdersCanBeBest()
	{
		return false;
	}

	@ConfigItem(keyName = "slayerInGearTab", name = "Slayer block", position = 6, section = gearSection,
		description = "Put slayer equipment in its own block at the bottom of the gear tab")
	default boolean slayerInGearTab()
	{
		return true;
	}

	// ---------------------------------------------------------------- other tabs

	@ConfigItem(keyName = "groupsOnNewRow", name = "Groups on new row", position = 0, section = layoutSection,
		description = "Start every group (logs, ores, potions, food...) on a new row, padded with bank fillers")
	default boolean groupsOnNewRow()
	{
		return true;
	}

	@ConfigItem(keyName = "potionLayout", name = "Potion layout", position = 1, section = layoutSection,
		description = "Dense: doses side by side, no gaps. Dose columns: 4 slots per potion so 4/3/2/1 doses line up. "
			+ "Recipe rows: one row per potion reading grimy herb, clean herb, unf, secondary, then the doses "
			+ "(herbs and secondaries move in with the potions).")
	default PotionLayout potionLayout()
	{
		return PotionLayout.DOSE_COLUMNS;
	}

	@ConfigItem(keyName = "skillColumns", name = "Skilling columns", position = 2, section = layoutSection,
		description = "Skilling tab: Packed = skills flow into each other's columns (fewest fillers). Bigger skills apart "
			+ "= a skill with an outfit or 3+ items starts its own column. Every skill apart = every skill its own column.")
	default SkillColumns skillColumns()
	{
		return SkillColumns.BIGGER_APART;
	}

	@ConfigItem(keyName = "trashThreshold", name = "Trash below (gp)", position = 3, section = layoutSection,
		description = "Tradeable stacks worth less than this go into the trash group")
	default int trashThreshold()
	{
		return 5000;
	}

	enum HouseHints
	{
		/** Only on ironman accounts (they can't sell costumes and event items). */
		IRONMAN,
		ALWAYS,
		NEVER;

		@Override
		public String toString()
		{
			return this == IRONMAN ? "Ironman only" : this == ALWAYS ? "Always" : "Never";
		}
	}

	@ConfigItem(keyName = "houseStorageHints", name = "Fits in your house", position = 4, section = layoutSection,
		description = "Costumes, toys and clue rewards that costume room furniture can hold (with your Construction "
			+ "level, read when you press Analyze bank) go to a 'Fits in your house' section in Capes & cosmetics")
	default HouseHints houseStorageHints()
	{
		return HouseHints.IRONMAN;
	}

	// ---------------------------------------------------------------- guide

	@ConfigItem(keyName = "debugTooltips", name = "Debug details in tooltips", position = 0, section = guideSection,
		description = "Show extra details when hovering the preview: prices, wiki tags, value per role compared with "
			+ "your best item, and what keeps a set in the gear tab")
	default boolean debugTooltips()
	{
		return true;
	}

	@ConfigItem(keyName = "insertMoves", name = "Use insert mode", position = 3, section = guideSection,
		description = "Let the guide switch the bank to Insert mode for a drag that shifts a run of items into place "
			+ "at once (handy when a new item has to go in the middle of a sorted tab). Off: swaps only")
	default boolean insertMoves()
	{
		return true;
	}

	@Alpha
	@ConfigItem(keyName = "sourceColor", name = "Item to drag", position = 1, section = guideSection,
		description = "Highlight colour of the item to pick up")
	default Color sourceColor()
	{
		return new Color(255, 200, 0, 220);
	}

	@Alpha
	@ConfigItem(keyName = "targetColor", name = "Drop here", position = 2, section = guideSection,
		description = "Highlight colour of where to drop it")
	default Color targetColor()
	{
		return new Color(0, 230, 90, 220);
	}
}
