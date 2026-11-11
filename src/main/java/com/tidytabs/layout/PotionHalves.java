package com.tidytabs.layout;

import com.tidytabs.model.ItemFacts;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Potions in two halves of the bank row, one potion per row of 4 cells with every dose in its own column
 * ((4) | (3) | (2) | (1)). Left: combat potions. Right: saradomin brews and restores first, utility potions
 * under them. When one half runs out, the other carries on over the full width (two potions per row).
 */
final class PotionHalves
{
	private PotionHalves()
	{
	}

	static final int HALF = Grid.COLUMNS / 2;

	/** Combat potions, in this order (the first entry a potion name contains wins). */
	private static final List<String> COMBAT = Arrays.asList(
		"divine super combat", "super combat", "combat potion",
		"divine super attack", "super attack", "divine super strength", "super strength", "divine super defence",
		"super defence", "attack potion", "strength potion", "defence potion",
		"divine ranging", "ranging potion", "divine bastion", "bastion potion",
		"divine magic", "magic potion", "divine battlemage", "battlemage potion", "zamorak brew");

	/** Brews and restores first, then the utility potions. */
	private static final List<String> SUPPORT = Arrays.asList(
		"saradomin brew", "super restore", "blighted super restore", "prayer potion", "prayer regeneration",
		"ancient brew", "restore potion",
		"stamina", "extended super antifire", "super antifire", "extended antifire", "antifire",
		"extended anti-venom", "anti-venom", "superantipoison", "antidote", "antipoison", "sanfew", "relicym",
		"super energy", "energy potion");

	private static int rank(List<String> order, String family)
	{
		// an exact name wins ("blighted super restore" isn't ranked as "super restore")
		int exact = order.indexOf(family);
		if (exact >= 0)
		{
			return exact;
		}
		for (int i = 0; i < order.size(); i++)
		{
			if (family.contains(order.get(i)))
			{
				return i;
			}
		}
		return -1;
	}

	static boolean isCombat(String family)
	{
		return rank(COMBAT, family) >= 0 && rank(SUPPORT, family) < 0;
	}

	/**
	 * @param potions potion items
	 * @param family  potion family per item ("prayer potion")
	 */
	/** Healing fish, best first (no heal amounts in the item data, so a fixed list). */
	static final List<String> FISH = Arrays.asList("anglerfish", "manta ray", "dark crab", "sea turtle", "shark",
		"monkfish", "swordfish", "bass", "lobster", "tuna", "salmon", "trout");

	/**
	 * The food row above the brews: with anglerfish your 2 best other fish, cooked karambwans and anglerfish;
	 * otherwise your 3 best fish and cooked karambwans. Picked items are removed from {@code food}.
	 */
	static List<ItemFacts> foodRow(List<ItemFacts> food)
	{
		List<ItemFacts> fish = new ArrayList<>();
		ItemFacts karambwan = null;
		for (ItemFacts f : food)
		{
			String n = f.getName().toLowerCase(Locale.ROOT);
			if (FISH.contains(n))
			{
				fish.add(f);
			}
			else if (n.equals("cooked karambwan") && karambwan == null)
			{
				karambwan = f;
			}
		}
		// fish you have first (a placeholder only when you don't have enough real ones), then by how much they heal
		fish.sort(Comparator.comparing(ItemFacts::isPlaceholder)
			.thenComparingInt(f -> FISH.indexOf(f.getName().toLowerCase(Locale.ROOT))));
		ItemFacts angler = null;
		for (ItemFacts f : fish)
		{
			if (!f.isPlaceholder() && f.getName().equalsIgnoreCase("anglerfish"))
			{
				angler = f;
			}
		}
		List<ItemFacts> row = new ArrayList<>();
		if (angler != null)
		{
			// 2 best other fish, karambwans, then anglerfish
			fish.remove(angler);
			row.addAll(fish.subList(0, Math.min(2, fish.size())));
			if (karambwan != null)
			{
				row.add(karambwan);
			}
			row.add(angler);
		}
		else
		{
			// no anglerfish: the 3 best fish, then karambwans
			row.addAll(fish.subList(0, Math.min(3, fish.size())));
			if (karambwan != null)
			{
				row.add(karambwan);
			}
		}
		food.removeAll(row);
		return row;
	}

	static Block build(List<ItemFacts> potions, Map<ItemFacts, String> family, int combatRgb, int supportRgb)
	{
		return build(potions, family, combatRgb, supportRgb, java.util.Collections.emptyList(), 0);
	}

	static Block build(List<ItemFacts> potions, Map<ItemFacts, String> family, int combatRgb, int supportRgb,
		List<ItemFacts> foodRow, int foodRgb)
	{
		Map<String, Integer[]> byFamily = new TreeMap<>();
		for (ItemFacts p : potions)
		{
			String fam = family.get(p);
			Integer[] doses = byFamily.computeIfAbsent(fam, f -> new Integer[HALF]);
			int dose = Classifier.dose(p.getName());
			int cell = dose >= 1 && dose <= HALF ? HALF - dose : -1;
			if (cell >= 0 && doses[cell] == null)
			{
				doses[cell] = p.getId();
			}
			else
			{
				// no dose number (or a second copy): first free cell
				for (int c = 0; c < HALF; c++)
				{
					if (doses[c] == null)
					{
						doses[c] = p.getId();
						break;
					}
				}
			}
		}

		List<String> left = new ArrayList<>();
		List<String> right = new ArrayList<>();
		for (String fam : byFamily.keySet())
		{
			(isCombat(fam) ? left : right).add(fam);
		}
		left.sort(Comparator.comparingInt((String f) -> rank(COMBAT, f)).thenComparing(f -> f));
		right.sort(Comparator.comparingInt((String f) -> rank(SUPPORT, f) < 0 ? 999 : rank(SUPPORT, f)).thenComparing(f -> f));

		// each half becomes rows of 4: a complete potion (4 doses) keeps its own row with the doses in their
		// columns; incomplete potions are packed after each other (highest dose first) without gaps, a potion
		// only moving to the next row when its doses don't fit in what's left of the current one
		List<Integer[]> leftRows = packHalf(left, byFamily);
		List<Integer[]> rightRows = packHalf(right, byFamily);
		java.util.Set<Integer> foodIds = new java.util.HashSet<>();
		if (!foodRow.isEmpty())
		{
			// the right half drops a row: best fish and karambwans sit above the brews
			Integer[] top = new Integer[HALF];
			for (int i = 0; i < foodRow.size() && i < HALF; i++)
			{
				top[i] = foodRow.get(i).getId();
				foodIds.add(top[i]);
			}
			rightRows.add(0, top);
		}

		// side by side while both halves have rows; then the longer half carries on over the full width
		List<Integer[][]> pairs = new ArrayList<>();
		int both = Math.min(leftRows.size(), rightRows.size());
		for (int r = 0; r < both; r++)
		{
			pairs.add(new Integer[][]{leftRows.get(r), rightRows.get(r)});
		}
		List<Integer[]> rest = leftRows.size() > both ? leftRows.subList(both, leftRows.size()) : rightRows.subList(both, rightRows.size());
		for (int i = 0; i < rest.size(); i += 2)
		{
			pairs.add(new Integer[][]{rest.get(i), i + 1 < rest.size() ? rest.get(i + 1) : new Integer[HALF]});
		}

		java.util.Set<Integer> combatIds = new java.util.HashSet<>();
		for (String fam : left)
		{
			for (Integer id : byFamily.get(fam))
			{
				if (id != null)
				{
					combatIds.add(id);
				}
			}
		}
		List<List<Integer>> rows = new ArrayList<>();
		List<List<Integer>> secs = new ArrayList<>();
		for (Integer[][] pair : pairs)
		{
			List<Integer> row = new ArrayList<>();
			List<Integer> sec = new ArrayList<>();
			for (Integer[] half : pair)
			{
				for (Integer id : half)
				{
					row.add(id);
					sec.add(id == null ? -1 : combatIds.contains(id) ? 0 : foodIds.contains(id) ? 2 : 1);
				}
			}
			rows.add(row);
			secs.add(sec);
		}
		List<Section> sections = Arrays.asList(new Section("Combat potions", combatRgb),
			new Section("Brews, restores & utility potions", supportRgb), new Section("Food", foodRgb));
		return Block.rows("Potions", supportRgb, rows, secs, sections);
	}

	static String familyOf(ItemFacts p)
	{
		return p.getName().toLowerCase(Locale.ROOT).replaceAll("\\s*\\(\\d\\)$", "").trim();
	}

	private static List<Integer[]> packHalf(List<String> families, Map<String, Integer[]> byFamily)
	{
		List<Integer[]> rows = new ArrayList<>();
		Integer[] current = null;
		int col = HALF;
		for (String fam : families)
		{
			Integer[] doses = byFamily.get(fam);
			List<Integer> owned = new ArrayList<>();
			for (Integer id : doses)
			{
				if (id != null)
				{
					owned.add(id);
				}
			}
			if (owned.size() == HALF)
			{
				rows.add(doses.clone()); // complete: its own row, doses in their columns
				col = HALF;
				continue;
			}
			if (col + owned.size() > HALF)
			{
				current = new Integer[HALF];
				rows.add(current);
				col = 0;
			}
			for (Integer id : owned)
			{
				current[col++] = id;
			}
		}
		return rows;
	}
}
