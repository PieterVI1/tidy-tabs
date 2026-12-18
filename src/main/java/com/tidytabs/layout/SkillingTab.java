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
 * 4 rows tall, in bands 8 columns wide. A skill never straddles two bands: {@link #pack} picks the order.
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
		if (n.contains("amulet of chemistry") || n.contains("alchemist's amulet"))
		{
			return "herblore";
		}
		if (n.contains("amulet of bounty"))
		{
			return "farming"; // extra seeds from allotments
		}
		if (n.contains("ring of pursuit"))
		{
			return "hunter"; // tracks the creatures of hunter rumours
		}
		if (n.contains("medallion of the deep"))
		{
			return "sailing"; // breathe underwater while diving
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
			|| n.contains("grapple") || n.equals("hallowed ring")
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

		// one unit per skill: its outfit columns, then the rest flowing column by column (4 tall)
		List<Section> sections = new ArrayList<>();
		List<Unit> units = new ArrayList<>();
		Unit other = null;
		for (String skill : SKILLS)
		{
			List<ItemFacts> loose = new ArrayList<>();
			List<Map<Slot, ItemFacts>> sets = SetColumns.columns(outfits.get(skill),
				Comparator.comparing((List<ItemFacts> set) -> String.valueOf(SetColumns.stem(set.get(0).getName()))), loose, 3);
			if (sets.isEmpty() && items.get(skill).isEmpty() && loose.isEmpty())
			{
				continue;
			}
			// a skill may start in a fresh column so it reads as its own block; "other" never does: it just
			// carries on top to bottom after the last skill
			int size = outfits.get(skill).size() + items.get(skill).size();
			boolean apart = !"other".equals(skill) && mode == SkillColumns.EVERY_SKILL_APART
				|| !"other".equals(skill) && mode == SkillColumns.BIGGER_APART && (!sets.isEmpty() || size >= 3);
			Unit u = new Unit(sections.size(), apart);
			sections.add(new Section(Character.toUpperCase(skill.charAt(0)) + skill.substring(1),
				COLORS[SKILLS.indexOf(skill) % COLORS.length]));
			List<ItemFacts> rest = new ArrayList<>();
			for (Map<Slot, ItemFacts> outfit : sets)
			{
				ItemFacts[] col = new ItemFacts[HEIGHT];
				for (int r = 0; r < HEIGHT; r++)
				{
					col[r] = outfit.remove(OUTFIT_COLUMN[r]);
				}
				u.outfitColumns.add(col);
				rest.addAll(outfit.values()); // gloves, cape...: next to the outfit
			}
			rest.addAll(loose);
			rest.addAll(items.get(skill));
			u.rest.addAll(rest);
			if ("other".equals(skill))
			{
				other = u;
			}
			else
			{
				units.add(u);
			}
		}

		Flow flow = pack(units);
		List<ItemFacts[]> columns = flow.columns;
		List<int[]> columnSections = flow.sections;
		int[] fill = {flow.fill};
		List<ItemFacts> tail = new ArrayList<>();
		int[] tailSec = {-1};
		if (other != null)
		{
			for (ItemFacts i : other.rest)
			{
				if (fill[0] == HEIGHT && columns.size() % Grid.COLUMNS == 0)
				{
					// the band is full: a fresh 4 tall band for a few leftovers would be mostly fillers,
					// so the rest of "other" goes row by row underneath instead
					tail.add(i);
					tailSec[0] = other.section;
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
				columnSections.get(columnSections.size() - 1)[fill[0]] = other.section;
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

	/** One skill's section: outfit columns first, then its other items flowing down the columns. */
	private static final class Unit
	{
		final int section;
		final boolean apart;
		final List<ItemFacts[]> outfitColumns = new ArrayList<>();
		final List<ItemFacts> rest = new ArrayList<>();

		Unit(int section, boolean apart)
		{
			this.section = section;
			this.apart = apart;
		}
	}

	/** Columns laid out so far, 4 tall; every {@link Grid#COLUMNS} columns make a band. */
	private static final class Flow
	{
		final List<ItemFacts[]> columns = new ArrayList<>();
		final List<int[]> sections = new ArrayList<>();
		/** Cells used in the last column; HEIGHT = full, the next item starts a new one. */
		int fill = HEIGHT;

		/** Lays out a unit: outfit columns first, then the rest flowing down from where the flow stands. */
		void place(Unit u)
		{
			if (u.apart)
			{
				fill = HEIGHT;
			}
			for (ItemFacts[] col : u.outfitColumns)
			{
				int[] secs = new int[HEIGHT];
				Arrays.fill(secs, u.section);
				columns.add(col.clone());
				sections.add(secs);
				fill = HEIGHT;
			}
			for (ItemFacts i : u.rest)
			{
				if (fill == HEIGHT)
				{
					int[] secs = new int[HEIGHT];
					Arrays.fill(secs, -1);
					columns.add(new ItemFacts[HEIGHT]);
					sections.add(secs);
					fill = 0;
				}
				columns.get(columns.size() - 1)[fill] = i;
				sections.get(sections.size() - 1)[fill] = u.section;
				fill++;
			}
		}

		/** Leaves the rest of the band empty, so the next unit starts a fresh band. */
		void endBand(int bandEnd)
		{
			while (columns.size() < bandEnd)
			{
				int[] secs = new int[HEIGHT];
				Arrays.fill(secs, -1);
				columns.add(new ItemFacts[HEIGHT]);
				sections.add(secs);
			}
			fill = HEIGHT;
		}
	}

	/** A filler cell costs 1; taking a skill ahead of one that comes before it in skill order costs this much. */
	static final double SKIP_COST = 2.0;

	/** How many partial layouts the packing search keeps per step. */
	private static final int BEAM = 400;

	/** A partial packing: which units are placed, in which order, and where the flow stands. */
	private static final class Packing
	{
		final long placed;
		final int[] order;
		final int columns;
		final int fill;
		final double cost;

		Packing(long placed, int[] order, int columns, int fill, double cost)
		{
			this.placed = placed;
			this.order = order;
			this.columns = columns;
			this.fill = fill;
			this.cost = cost;
		}
	}

	/** Columns used and the fill of the last one after placing a unit at (columns, fill); index 2 = first column. */
	private static int[] advance(Unit u, int columns, int fill)
	{
		int n = columns;
		int f = u.apart ? HEIGHT : fill;
		int first = -1;
		for (int c = 0; c < u.outfitColumns.size(); c++)
		{
			n++;
			f = HEIGHT;
			first = first < 0 ? n - 1 : first;
		}
		int r = u.rest.size();
		if (r > 0)
		{
			if (f == HEIGHT)
			{
				n++;
				f = 0;
			}
			first = first < 0 ? n - 1 : first;
			int room = HEIGHT - f;
			if (r <= room)
			{
				f += r;
			}
			else
			{
				r -= room;
				n += (r + HEIGHT - 1) / HEIGHT;
				f = r % HEIGHT == 0 ? HEIGHT : r % HEIGHT;
			}
		}
		return new int[]{n, f, first};
	}

	/** True when the unit can't fit in one band at all: it may be split. */
	private static boolean tooWide(Unit u)
	{
		return advance(u, 0, HEIGHT)[0] > Grid.COLUMNS;
	}

	/**
	 * Where a unit lands from (columns, fill): never split over two bands (unless it's wider than a band), so a
	 * unit that would cross the band edge starts the next band. Returns {columns, fill} after it.
	 */
	private static int[] land(Unit u, int columns, int fill)
	{
		int[] a = advance(u, columns, fill);
		if (!tooWide(u) && a[2] / Grid.COLUMNS != (a[0] - 1) / Grid.COLUMNS)
		{
			int bandEnd = (a[2] / Grid.COLUMNS + 1) * Grid.COLUMNS;
			a = advance(u, bandEnd, HEIGHT);
		}
		return a;
	}

	private static int itemCount(Unit u)
	{
		int n = u.rest.size();
		for (ItemFacts[] col : u.outfitColumns)
		{
			for (ItemFacts i : col)
			{
				n += i == null ? 0 : 1;
			}
		}
		return n;
	}

	/**
	 * Lays the skills out so none is split over two bands (unless it's wider than a band) with as few fillers
	 * as possible, staying close to skill order: a search over the order of the sections, where every filler
	 * cell costs 1 and taking a skill ahead of k others costs k * {@link #SKIP_COST}. Small sections (cooking,
	 * fletching, construction) end up plugging the gaps a bigger one leaves when it moves to the next band.
	 */
	private static Flow pack(List<Unit> units)
	{
		int count = units.size();
		int[] items = new int[count];
		for (int i = 0; i < count; i++)
		{
			items[i] = itemCount(units.get(i));
		}
		List<Packing> beam = new ArrayList<>();
		beam.add(new Packing(0, new int[0], 0, HEIGHT, 0));
		for (int step = 0; step < count; step++)
		{
			Map<String, Packing> next = new java.util.HashMap<>();
			for (Packing p : beam)
			{
				int skipped = 0;
				for (int i = 0; i < count; i++)
				{
					if ((p.placed & 1L << i) != 0)
					{
						continue;
					}
					int[] a = land(units.get(i), p.columns, p.fill);
					int before = p.columns * HEIGHT - (HEIGHT - p.fill);
					int after = a[0] * HEIGHT - (HEIGHT - a[1]);
					double cost = p.cost + (after - before - items[i]) + SKIP_COST * skipped;
					skipped++;
					int[] order = Arrays.copyOf(p.order, p.order.length + 1);
					order[p.order.length] = i;
					Packing q = new Packing(p.placed | 1L << i, order, a[0], a[1], cost);
					String key = q.placed + ":" + q.columns + ":" + q.fill;
					Packing old = next.get(key);
					if (old == null || q.cost < old.cost || q.cost == old.cost && earlier(q.order, old.order))
					{
						next.put(key, q);
					}
				}
			}
			beam = new ArrayList<>(next.values());
			beam.sort((x, y) -> x.cost != y.cost ? Double.compare(x.cost, y.cost) : earlier(x.order, y.order) ? -1 : 1);
			if (beam.size() > BEAM)
			{
				beam = new ArrayList<>(beam.subList(0, BEAM));
			}
		}
		// costs only count cells up to the last item: the end of the last band holds nothing, it costs nothing
		Packing best = beam.get(0);
		Flow flow = new Flow();
		for (int i : best.order)
		{
			Unit u = units.get(i);
			int[] a = advance(u, flow.columns.size(), flow.fill);
			if (!tooWide(u) && a[2] / Grid.COLUMNS != (a[0] - 1) / Grid.COLUMNS)
			{
				flow.endBand((a[2] / Grid.COLUMNS + 1) * Grid.COLUMNS);
			}
			flow.place(u);
		}
		return flow;
	}

	/** Lexicographic order on unit indexes: the layout closer to skill order wins a tie. */
	private static boolean earlier(int[] x, int[] y)
	{
		for (int i = 0; i < Math.min(x.length, y.length); i++)
		{
			if (x[i] != y[i])
			{
				return x[i] < y[i];
			}
		}
		return x.length < y.length;
	}

	private static final List<String> POUCHES =Arrays.asList("colossal", "giant", "large", "medium", "small");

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
