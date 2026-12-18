package com.tidytabs.layout;

import com.tidytabs.layout.Classifier.Group;
import com.tidytabs.model.ItemFacts;
import java.util.EnumSet;
import java.util.Set;

/**
 * Costume room furniture in your player-owned house, and the Construction level its first tier needs. The
 * wiki data says which furniture stores an item (its storage code, see {@code tools/scrape_wiki.py}).
 */
public enum HouseStorage
{
	MAGIC_WARDROBE("mw", "magic wardrobe", 42, "an oak one holds 7 sets, more with every upgrade, a marble one (96) all"),
	FANCY_DRESS_BOX("fd", "fancy dress box", 44, "an oak one holds 2 costumes, teak (62) 4, mahogany (80) all"),
	ARMOUR_CASE("ac", "armour case", 46, "an oak one holds 25 sets, teak (64) 50, mahogany (82) all"),
	TREASURE_CHEST_LOW("tc1", "oak treasure chest", 48, "beginner and easy clue rewards"),
	TOY_BOX("tb", "toy box", 50, "holiday event items"),
	CAPE_RACK("cr", "cape rack", 54, "capes (skill capes need a teak rack or better)"),
	TREASURE_CHEST_MEDIUM("tc2", "teak treasure chest", 66, "medium clue rewards"),
	TREASURE_CHEST_HIGH("tc3", "mahogany treasure chest", 84, "hard, elite and master clue rewards");

	/** The costume room itself. */
	public static final int ROOM_LEVEL = 42;

	/**
	 * Groups whose items may be moved to the house: things you keep for the looks or the collection log.
	 * Gear in use, skill capes (perks, teleports), clue step items and anything worth selling or alching stay.
	 */
	static final Set<Group> FROM = EnumSet.of(Group.OUTFITS, Group.TRASH, Group.OTHER, Group.QUEST_DONE);

	private final String code;
	private final String furniture;
	private final int level;
	private final String capacity;

	HouseStorage(String code, String furniture, int level, String capacity)
	{
		this.code = code;
		this.furniture = furniture;
		this.level = level;
		this.capacity = capacity;
	}

	public int getLevel()
	{
		return level;
	}

	/** The furniture for a wiki storage code, null when unknown. */
	public static HouseStorage of(String code)
	{
		if (code == null)
		{
			return null;
		}
		for (HouseStorage h : values())
		{
			if (h.code.equals(code))
			{
				return h;
			}
		}
		return null;
	}

	/** Where the item can go in a house with this Construction level, null when nowhere (or hints are off). */
	static HouseStorage forItem(ItemFacts item, int constructionLevel)
	{
		HouseStorage h = of(item.getHouseStorage());
		return h != null && constructionLevel >= Math.max(ROOM_LEVEL, h.level) ? h : null;
	}

	String reason()
	{
		return "Fits in your house: build a " + furniture + " in the costume room (Construction " + level + "; "
			+ capacity + "), then it doesn't need a bank slot";
	}
}
