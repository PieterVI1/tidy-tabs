package com.tidytabs.layout;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Skill levels the item data doesn't have: herbs by Herblore level, seeds by type and Farming level. */
final class Levels
{
	private Levels()
	{
	}

	/** Herblore level to clean each herb (the clean herb's name). */
	private static final Map<String, Integer> HERBS = new HashMap<>();

	static
	{
		Object[] herbs = {
			"guam leaf", 3, "marrentill", 5, "tarromin", 11, "harralander", 20, "ranarr weed", 25, "toadflax", 30,
			"irit leaf", 40, "avantoe", 48, "kwuarm", 54, "huasca", 58, "snapdragon", 59, "cadantine", 65,
			"lantadyme", 67, "dwarf weed", 70, "torstol", 75,
		};
		for (int i = 0; i < herbs.length; i += 2)
		{
			HERBS.put((String) herbs[i], (Integer) herbs[i + 1]);
		}
	}

	/** Hunter level to catch each creature whose meat or fur ends up in the bank. */
	private static final Map<String, Integer> HUNTER = new HashMap<>();

	static
	{
		Object[] creatures = {
			"polar kebbit", 1, "common kebbit", 3, "feldip weasel", 7, "desert devil", 13, "wild kebbit", 23,
			"larupia", 31, "barb-tailed kebbit", 33, "graahk", 41, "spotted kebbit", 43, "kyatt", 55, "pyre fox", 57,
			"fox", 57, "dark kebbit", 57, "wyrmscraig goat", 60, "dashing kebbit", 69, "sunlight antelope", 72, "moonlight antelope", 91,
		};
		for (int i = 0; i < creatures.length; i += 2)
		{
			HUNTER.put((String) creatures[i], (Integer) creatures[i + 1]);
		}
	}

	/** Hunter level of a creature's meat or fur ("Raw kyatt", "Tatty kyatt fur"); -1 when it isn't hunted. */
	static int hunter(String name)
	{
		String n = plain(name).replaceFirst("^raw ", "").replaceFirst("^tatty ", "").replaceFirst(" fur$", "");
		return HUNTER.getOrDefault(n, -1);
	}

	/** Lower case, without the " (Members)" free-to-play worlds add. */
	private static String plain(String name)
	{
		return name.toLowerCase(Locale.ROOT).trim().replaceFirst(" \\(members\\)$", "");
	}

	/** Herblore level of a herb ("guam leaf", "grimy guam leaf"); herbs without one (goutweed, jungle herbs) after them. */
	static int herb(String name)
	{
		String n = plain(name);
		if (n.startsWith("grimy "))
		{
			n = n.substring("grimy ".length());
		}
		return HERBS.getOrDefault(n, 100);
	}

	/** Seed types in the order they're laid out. */
	static final List<String> SEED_TYPES = Arrays.asList(
		"herb", "allotment", "flower", "hops", "bush", "tree", "hardwood", "fruit tree", "special");

	private static final Map<String, Integer> SEED_TYPE = new HashMap<>();
	private static final Map<String, Integer> SEED_LEVEL = new HashMap<>();

	private static void seeds(String type, Object... nameLevel)
	{
		for (int i = 0; i < nameLevel.length; i += 2)
		{
			SEED_TYPE.put((String) nameLevel[i], SEED_TYPES.indexOf(type));
			SEED_LEVEL.put((String) nameLevel[i], (Integer) nameLevel[i + 1]);
		}
	}

	static
	{
		seeds("herb", "guam", 9, "marrentill", 14, "tarromin", 19, "harralander", 26, "goutweed", 29, "ranarr", 32,
			"toadflax", 38, "irit", 44, "avantoe", 50, "kwuarm", 56, "snapdragon", 62, "huasca", 65, "cadantine", 67,
			"lantadyme", 73, "dwarf weed", 79, "torstol", 85);
		seeds("allotment", "potato", 1, "onion", 5, "cabbage", 7, "tomato", 12, "sweetcorn", 20, "strawberry", 31,
			"watermelon", 47, "snape grass", 61);
		seeds("flower", "marigold", 2, "rosemary", 11, "nasturtium", 24, "woad", 25, "limpwurt", 26, "white lily", 58);
		seeds("hops", "barley", 3, "hammerstone", 4, "asgarnian", 8, "jute", 13, "yanillian", 16, "krandorian", 21,
			"wildblood", 28);
		seeds("bush", "redberry", 10, "cadavaberry", 22, "dwellberry", 36, "jangerberry", 48, "whiteberry", 59,
			"poison ivy", 70);
		seeds("tree", "acorn", 15, "oak", 15, "willow", 30, "maple", 45, "yew", 60, "magic", 75, "redwood", 90);
		seeds("hardwood", "teak", 35, "mahogany", 55);
		seeds("fruit tree", "apple", 27, "banana", 33, "orange", 39, "curry", 42, "pineapple", 51, "papaya", 57,
			"palm", 68, "dragonfruit", 81);
		seeds("special", "seaweed", 23, "grape", 36, "mushroom", 53, "cactus", 55, "belladonna", 63, "potato cactus", 64,
			"hespori", 65, "calquat", 72, "crystal acorn", 74, "attas", 76, "iasor", 76, "kronos", 76, "spirit", 83,
			"celastrus", 85);
	}

	/** "Maple seed", "Apple tree seed", "Seaweed spore", "Maple sapling" -> "maple", "apple", "seaweed". */
	private static String seedKey(String name)
	{
		String n = plain(name);
		for (String suffix : new String[]{" tree seed", " seeds", " seed", " spore", " sapling", " seedling"})
		{
			if (n.endsWith(suffix))
			{
				return n.substring(0, n.length() - suffix.length());
			}
		}
		return n;
	}

	/** Seed type index into {@link #SEED_TYPES}; unknown seeds after all types. */
	static int seedType(String name)
	{
		return SEED_TYPE.getOrDefault(seedKey(name), SEED_TYPES.size());
	}

	/** Farming level to plant the seed (or sapling); unknown seeds last within their type. */
	static int seedLevel(String name)
	{
		return SEED_LEVEL.getOrDefault(seedKey(name), 100);
	}
}
