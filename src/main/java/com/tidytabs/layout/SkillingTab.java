package com.tidytabs.layout;

import com.tidytabs.layout.Classifier.Group;
import com.tidytabs.model.ItemFacts;
import com.tidytabs.model.Slot;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The skilling tab, one coloured section per skill holding everything for that skill: its outfit (a column:
 * head, body, legs, feet), its tools and its skilling wearables / jewellery. Sailing supplies in the same tab
 * get a section of their own after the other skills. Items flow column by column,
 * 4 rows tall, so a skill's things sit together and skills follow each other without gaps.
 */
final class SkillingTab
{
	private SkillingTab()
	{
	}

	static final int HEIGHT = 4;

	/** Skill order of the sections. */
	static final List<String> SKILLS = Arrays.asList("mining", "smithing", "fishing", "cooking", "woodcutting",
		"firemaking", "fletching", "crafting", "farming", "hunter", "construction", "herblore", "runecraft", "thieving",
		"agility", "prayer", "sailing", "other");

	private static final int[] COLORS = {
		0x95A5A6, 0xE67E22, 0x3498DB, 0xE74C3C, 0x27AE60, 0xF39C12, 0x16A085, 0x9B59B6, 0x2ECC71, 0xD35400,
		0xA0522D, 0x1ABC9C, 0x5DADE2, 0x8E44AD, 0x48C9B0, 0xF7DC6F, 0x2471A3, 0x7F8C8D,
	};

	private static final Slot[] OUTFIT_COLUMN = {Slot.HEAD, Slot.BODY, Slot.LEGS, Slot.FEET};

	/** Skill of a skilling wearable or piece of jewellery, by name. */
	static String wearableSkill(String name)
	{
		String n = name.toLowerCase(Locale.ROOT).replaceAll("\\s*\\(.*\\)$", "");
		if (n.contains("dodgy necklace") || n.contains("gloves of silence"))
		{
			return "thieving";
		}
		if (n.contains("amulet of chemistry"))
		{
			return "herblore";
		}
		if (n.contains("binding necklace") || n.endsWith("tiara"))
		{
			return "runecraft";
		}
		if (n.contains("ring of forging") || n.contains("goldsmith"))
		{
			return "smithing";
		}
		if (n.contains("celestial") || n.contains("ice gloves"))
		{
			return "mining";
		}
		if (n.contains("cooking gauntlets"))
		{
			return "cooking";
		}
		if (n.contains("boots of lightness") || n.contains("ring of endurance") || n.contains("spotted cape")
			|| n.contains("grapple")
			|| n.contains("spottier cape"))
		{
			return "agility";
		}
		if (n.contains("bracelet of clay") || n.matches("(gold|sapphire|emerald|ruby|diamond|dragonstone|onyx|zenyte|opal|jade|topaz)"
			+ " (ring|necklace|amulet|bracelet)"))
		{
			return "crafting";
		}
		return "other";
	}

	/** Outfit skills are stored with the skill cape names ("construct."). */
	private static String normalize(String skill)
	{
		if (skill == null)
		{
			return "other";
		}
		return "construct.".equals(skill) ? "construction" : skill;
	}

	static Block build(Map<Group, List<ItemFacts>> groups, Map<ItemFacts, String> keys, SkillColumns mode)
	{
		Map<String, List<ItemFacts>> outfits = new LinkedHashMap<>();
		Map<String, List<ItemFacts>> items = new LinkedHashMap<>();
		for (String s : SKILLS)
		{
			outfits.put(s, new ArrayList<>());
			items.put(s, new ArrayList<>());
		}
		for (ItemFacts i : groups.getOrDefault(Group.SKILLING_OUTFITS, Collections.emptyList()))
		{
			outfits.get(skillOrOther(normalize(keys.get(i)))).add(i);
		}
		List<ItemFacts> tools = new ArrayList<>(groups.getOrDefault(Group.TOOLS, Collections.emptyList()));
		// best tool first (crystal, dragon / infernal, then rune down to bronze): alch value tracks the tier
		tools.sort(Comparator.comparingInt((ItemFacts i) -> pouchRank(i.getName()))
			.thenComparingInt(i -> talismanRank(i.getName()))
			.thenComparingLong(i -> -(long) i.getHighAlch()).thenComparing(ItemFacts::getName));
		for (ItemFacts i : tools)
		{
			items.get(skillOrOther(keys.get(i))).add(i);
		}
		List<ItemFacts> wearables = new ArrayList<>(groups.getOrDefault(Group.SKILLING_JEWELLERY, Collections.emptyList()));
		// tiaras by runecrafting level (mind before death, elemental / catalytic after), the rest by name
		wearables.sort(Comparator.comparingInt((ItemFacts i) -> altarRank(i.getName(), " tiara"))
			.thenComparing(ItemFacts::getName));
		for (ItemFacts i : wearables)
		{
			items.get(wearableSkill(i.getName())).add(i);
		}
		// sailing supplies when they share the tab, already in their own order (repair kits, cannonballs...)
		items.get("sailing").addAll(groups.getOrDefault(Group.SAILING, Collections.emptyList()));

		// flow everything column by column (4 tall): an outfit always starts a fresh column
		List<ItemFacts[]> columns = new ArrayList<>();
		List<int[]> columnSections = new ArrayList<>();
		List<Section> sections = new ArrayList<>();
		int[] fill = {HEIGHT}; // cells used in the current column; HEIGHT = full, start a new one
		List<ItemFacts> tail = new ArrayList<>();
		int[] tailSec = {-1};
		for (String skill : SKILLS)
		{
			List<ItemFacts> loose = new ArrayList<>();
			List<Map<Slot, ItemFacts>> sets = SetColumns.columns(outfits.get(skill),
				Comparator.comparing((List<ItemFacts> set) -> String.valueOf(SetColumns.stem(set.get(0).getName()))), loose, 3);
			List<ItemFacts> rest = new ArrayList<>();
			if (sets.isEmpty() && items.get(skill).isEmpty() && loose.isEmpty())
			{
				continue;
			}
			// a skill may start in a fresh column so it reads as its own block; "other" never does: it just
			// carries on top to bottom after the last skill
			int size = outfits.get(skill).size() + items.get(skill).size();
			boolean apart = !"other".equals(skill) && mode == SkillColumns.EVERY_SKILL_APART
				|| !"other".equals(skill) && mode == SkillColumns.BIGGER_APART && (!sets.isEmpty() || size >= 3);
			if (apart)
			{
				fill[0] = HEIGHT;
			}
			int sec = sections.size();
			sections.add(new Section(Character.toUpperCase(skill.charAt(0)) + skill.substring(1),
				COLORS[SKILLS.indexOf(skill) % COLORS.length]));
			for (Map<Slot, ItemFacts> outfit : sets)
			{
				ItemFacts[] col = new ItemFacts[HEIGHT];
				int[] secs = new int[HEIGHT];
				Arrays.fill(secs, sec);
				for (int r = 0; r < HEIGHT; r++)
				{
					col[r] = outfit.remove(OUTFIT_COLUMN[r]);
				}
				columns.add(col);
				columnSections.add(secs);
				fill[0] = HEIGHT;
				rest.addAll(outfit.values()); // gloves, cape...: next to the outfit
			}
			rest.addAll(loose);
			rest.addAll(items.get(skill));
			for (ItemFacts i : rest)
			{
				if ("other".equals(skill) && fill[0] == HEIGHT && columns.size() % Grid.COLUMNS == 0)
				{
					// the band is full: a fresh 4 tall band for a few leftovers would be mostly fillers,
					// so the rest of "other" goes row by row underneath instead
					tail.add(i);
					tailSec[0] = sec;
					continue;
				}
				if (fill[0] == HEIGHT)
				{
					ItemFacts[] col = new ItemFacts[HEIGHT];
					int[] secs = new int[HEIGHT];
					Arrays.fill(secs, -1);
					columns.add(col);
					columnSections.add(secs);
					fill[0] = 0;
				}
				columns.get(columns.size() - 1)[fill[0]] = i;
				columnSections.get(columnSections.size() - 1)[fill[0]] = sec;
				fill[0]++;
			}
		}

		List<List<Integer>> rows = new ArrayList<>();
		List<List<Integer>> rowSecs = new ArrayList<>();
		for (int start = 0; start < columns.size(); start += Grid.COLUMNS)
		{
			int end = Math.min(columns.size(), start + Grid.COLUMNS);
			for (int r = 0; r < HEIGHT; r++)
			{
				List<Integer> row = new ArrayList<>();
				List<Integer> sec = new ArrayList<>();
				for (int c = start; c < end; c++)
				{
					ItemFacts f = columns.get(c)[r];
					row.add(f == null ? null : f.getId());
					sec.add(f == null ? -1 : columnSections.get(c)[r]);
				}
				rows.add(row);
				rowSecs.add(sec);
			}
		}
		for (int start = 0; start < tail.size(); start += Grid.COLUMNS)
		{
			List<Integer> row = new ArrayList<>();
			List<Integer> sec = new ArrayList<>();
			for (ItemFacts f : tail.subList(start, Math.min(tail.size(), start + Grid.COLUMNS)))
			{
				row.add(f.getId());
				sec.add(tailSec[0]);
			}
			rows.add(row);
			rowSecs.add(sec);
		}
		return Block.rows("Skilling", 0x95A5A6, rows, rowSecs, sections);
	}

	private static final List<String> POUCHES = Arrays.asList("colossal", "giant", "large", "medium", "small");

	/** Essence pouches biggest first (their alch values don't follow their size); everything else after. */
	private static int pouchRank(String name)
	{
		String n = name.toLowerCase(Locale.ROOT);
		for (int i = 0; i < POUCHES.size(); i++)
		{
			if (n.startsWith(POUCHES.get(i) + " pouch"))
			{
				return i;
			}
		}
		return POUCHES.size();
	}

	/**
	 * Runecrafting altars by the level they need: air 1, mind 2, water 5, earth 9, fire 14, body 20, cosmic 27,
	 * chaos 35, astral 40, nature 44, law 54, death 65, blood 77, soul 90, wrath 95.
	 */
	private static final List<String> ALTARS = Arrays.asList("air", "mind", "water", "earth", "fire", "body", "cosmic",
		"chaos", "astral", "nature", "law", "death", "blood", "soul", "wrath");

	/** Talismans by runecrafting level, combination talismans after; 0 for anything that isn't a talisman. */
	private static int talismanRank(String name)
	{
		return altarRank(name, " talisman");
	}

	/** Items named "&lt;altar&gt;&lt;suffix&gt;" by runecrafting level (1 = air), others of that kind after; 0 if not that kind. */
	private static int altarRank(String name, String suffix)
	{
		String n = name.toLowerCase(Locale.ROOT).replaceAll("\\s*\\(.*\\)$", "");
		if (!n.endsWith(suffix))
		{
			return 0;
		}
		int i = ALTARS.indexOf(n.substring(0, n.length() - suffix.length()));
		return 1 + (i >= 0 ? i : ALTARS.size());
	}

	private static String skillOrOther(String skill)
	{
		return SKILLS.contains(skill) ? skill : "other";
	}
}
