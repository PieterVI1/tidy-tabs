package com.tidytabs.layout;

import com.tidytabs.model.CombatStyle;
import com.tidytabs.model.Recipe;
import com.tidytabs.model.Slot;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import lombok.Builder;
import lombok.Value;

/** User preferences that shape the planned layout. Built from the plugin config. */
@Value
@Builder(toBuilder = true)
public class LayoutSettings
{
	/**
	 * Which tabs exist and which groups go in each, in order. Empty tabs are skipped so the real tabs stay
	 * contiguous from {@link #firstTab}.
	 */
	@Builder.Default
	LayoutProfile profile = LayoutProfile.defaults();

	/** How freely bank fillers may be used to line things up. */
	@Builder.Default
	FillerMode fillerMode = FillerMode.ALIGNED;

	/** Left-to-right order of the combat style blocks in the gear tab. */
	@Builder.Default
	List<CombatStyle> styleOrder = Arrays.asList(CombatStyle.MELEE, CombatStyle.MAGIC, CombatStyle.RANGED);

	/**
	 * Slots in each 2 wide combat style block, read row by row. The default gives an armour column
	 * (head, body, legs, feet, weapon) next to an accessory column (neck, cape, hands, ring, shield).
	 */
	@Builder.Default
	List<Slot> slotOrder = Slot.parseOrder(DEFAULT_SLOT_ORDER);

	public static final String DEFAULT_SLOT_ORDER = "HEAD,NECK,BODY,CAPE,LEGS,HANDS,FEET,RING,WEAPON,SHIELD";

	/** Keep every slot at the same position in every style block, using fillers for slots you have nothing for. */
	@Builder.Default
	boolean alignGearSlots = true;

	/** Lower-case item names that always win "best in slot" for their style. */
	@Builder.Default
	Set<String> preferredItems = Collections.emptySet();

	/** Lower-case item names that never win "best in slot" (they stay situational). */
	@Builder.Default
	Set<String> demotedItems = Collections.emptySet();

	/**
	 * Main account: placeholders of popular boss gear you sold stay near the top of the gear tab so you
	 * remember to buy them back. Ironmen can't, so theirs go to the placeholder block at the bottom.
	 */
	@Builder.Default
	boolean mainAccount = true;

	/**
	 * Lower-case names of the quests you've finished. Untradeable quest items whose quests are all in here
	 * go to "Finished quest items". Empty (unknown) flags nothing.
	 */
	@Builder.Default
	Set<String> finishedQuests = Collections.emptySet();

	/**
	 * Your Construction level when house storage hints are on, 0 when they're off (or the level is unknown).
	 * Costumes, toys and clue rewards that fit in costume room furniture you can build go to "Fits in your house".
	 */
	int houseStorageLevel;

	/** Let placeholders of gear you don't own (not banked, worn or carried) count as best in slot. */
	@Builder.Default
	boolean placeholdersCanBeBest = false;

	/** Put slayer equipment in its own block in the gear tab (otherwise it goes to misc). */
	@Builder.Default
	boolean slayerInGearTab = true;

	/** Start every group (logs, ores, potions...) on a fresh row. */
	@Builder.Default
	boolean groupsOnNewRow = true;

	/** How finished potions (and with RECIPE_ROWS, their herbs and secondaries) are laid out. */
	@Builder.Default
	PotionLayout potionLayout = PotionLayout.DOSE_COLUMNS;

	/** How the skilling tab separates skills. */
	@Builder.Default
	SkillColumns skillColumns = SkillColumns.BIGGER_APART;

	/** Herblore recipes from the wiki, used by {@link PotionLayout#RECIPE_ROWS}. */
	@Builder.Default
	List<Recipe> recipes = Collections.emptyList();

	/** Tradeable gear with less than this % of the offensive power of your best item in that slot goes to drops. 0 = off. */
	@Builder.Default
	int outclassedPercent = 40;

	/** Arrange the untabbed main area too (coins first, currencies, graceful, clues). */
	@Builder.Default
	boolean manageMainTab = true;

	/** Bank tab the first managed tab goes into; managed tabs follow on without gaps. */
	@Builder.Default
	int firstTab = 1;

	/** Stacks worth less than this (GE and high alch) are trash. */
	@Builder.Default
	long trashThreshold = 5_000;

	/** Price of a nature rune, used to decide whether high alching beats selling. */
	@Builder.Default
	long natureRunePrice = 100;

	boolean alignGear()
	{
		return alignGearSlots;
	}

	PotionLayout effectivePotionLayout()
	{
		return fillerMode == FillerMode.COMPACT ? PotionLayout.DENSE : potionLayout;
	}

	/** Sets as columns, capes above hoods, side-by-side blocks: anything that spends fillers on shape. */
	boolean shapedBlocks()
	{
		return fillerMode != FillerMode.COMPACT;
	}

	/** Lined-up pairs (grimy above clean herbs...) cost fillers: only with Aligned, in tidy tabs. */
	boolean pairTiers(LayoutProfile.TabSpec tab)
	{
		return fillerMode == FillerMode.ALIGNED && tab.isTidy();
	}

	FillerMode.RowPolicy rowPolicy()
	{
		return fillerMode.rowPolicy(groupsOnNewRow);
	}

	/** Tidy tabs get the tidiest layout; the rest never spend more than Balanced does. */
	FillerMode.RowPolicy rowPolicy(LayoutProfile.TabSpec tab)
	{
		if (tab.isTidy() || fillerMode != FillerMode.ALIGNED)
		{
			return rowPolicy();
		}
		return FillerMode.BALANCED.rowPolicy(groupsOnNewRow);
	}
}
