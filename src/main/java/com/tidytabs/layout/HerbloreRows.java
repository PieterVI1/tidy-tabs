package com.tidytabs.layout;

import com.tidytabs.layout.Classifier.Group;
import com.tidytabs.model.ItemFacts;
import com.tidytabs.model.Recipe;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * One row per potion that reads like its recipe:
 * <pre>grimy herb | clean herb | unf potion | secondary | (4) | (3) | (2) | (1)</pre>
 * Built from the wiki's herblore recipes. Full rows are made when you own the potion and at least one
 * ingredient. Herbs / unf potions / secondaries without their potion follow as compact 4 cell units
 * (grimy | clean | unf | secondary), two per row. Potions without ingredients stay in the potions block. A second potion made from the same herb leaves the herb
 * cells empty, so every column always means the same thing.
 */
final class HerbloreRows
{
	private HerbloreRows()
	{
	}

	/** Groups a recipe ingredient may be pulled out of. */
	private static final Set<Group> SOURCES = EnumSet.of(Group.POTIONS, Group.UNF_POTIONS, Group.HERBS_GRIMY,
		Group.HERBS_CLEAN, Group.SECONDARIES, Group.OTHER, Group.DROPS, Group.TRASH, Group.ALCHABLES,
		Group.CRAFTING, Group.PRODUCE);

	private static final Set<String> BASES = new HashSet<>(Arrays.asList(
		"vial of water", "vial", "coconut milk", "vial of blood", "water-filled gourd vial"));

	static String family(String name)
	{
		return name.toLowerCase(Locale.ROOT).replaceAll("\\s*\\(\\d\\)$", "").trim();
	}

	private static boolean isDosed(String name)
	{
		return name.matches(".*\\(\\d\\)$");
	}

	static Block build(Map<Group, List<ItemFacts>> groups, List<Recipe> recipes, int rgb, Map<Integer, String> reasons)
	{
		// what the player owns, by lower-case name
		Map<String, ItemFacts> owned = new HashMap<>();
		Map<ItemFacts, Group> groupOf = new HashMap<>();
		for (Group g : SOURCES)
		{
			for (ItemFacts i : groups.getOrDefault(g, Collections.emptyList()))
			{
				owned.putIfAbsent(i.getName().toLowerCase(Locale.ROOT), i);
				groupOf.put(i, g);
			}
		}

		Map<String, String> grimyOf = new HashMap<>();   // clean herb -> grimy herb
		Map<String, String> herbOfUnf = new HashMap<>(); // unf potion -> clean herb
		Map<String, Recipe> potionRecipe = new HashMap<>(); // potion family -> recipe
		Map<String, Integer> unfLevel = new HashMap<>();
		for (Recipe r : recipes)
		{
			String out = r.getOutput().toLowerCase(Locale.ROOT);
			List<String> mats = lower(r.getMaterials());
			if (mats.size() == 1 && mats.get(0).startsWith("grimy "))
			{
				grimyOf.put(out, mats.get(0));
			}
		}
		for (Recipe r : recipes)
		{
			String out = r.getOutput().toLowerCase(Locale.ROOT);
			List<String> mats = lower(r.getMaterials());
			if (out.endsWith("(unf)"))
			{
				for (String m : mats)
				{
					if (grimyOf.containsKey(m))
					{
						herbOfUnf.putIfAbsent(out, m);
						unfLevel.putIfAbsent(out, r.getLevel());
					}
				}
			}
			else if (isDosed(r.getOutput()))
			{
				potionRecipe.putIfAbsent(family(r.getOutput()), r);
			}
		}

		// families to lay out: every potion the player owns, plus potions their loose herbs / unfs make
		Set<String> families = new HashSet<>();
		for (ItemFacts p : groups.getOrDefault(Group.POTIONS, Collections.emptyList()))
		{
			if (potionRecipe.containsKey(family(p.getName())))
			{
				families.add(family(p.getName()));
			}
		}
		for (Map.Entry<String, Recipe> e : potionRecipe.entrySet())
		{
			Chain c = chain(e.getValue(), herbOfUnf, grimyOf);
			if (owned.containsKey(c.unf) || owned.containsKey(c.herb) || owned.containsKey(c.grimy))
			{
				families.add(e.getKey());
			}
		}

		List<String> order = new ArrayList<>(families);
		order.sort(Comparator.comparingInt((String f) -> sortLevel(potionRecipe.get(f), herbOfUnf, unfLevel))
			.thenComparingInt(f -> potionRecipe.get(f).getLevel())
			.thenComparing(f -> f));

		// potions you own claim their herb, unf and secondary first; rows are still shown in tier order
		Set<String> ownedFamilies = new HashSet<>();
		for (ItemFacts p : groups.getOrDefault(Group.POTIONS, Collections.emptyList()))
		{
			ownedFamilies.add(family(p.getName()));
		}
		List<String> claimOrder = new ArrayList<>(order);
		claimOrder.sort(Comparator.comparing((String f) -> !ownedFamilies.contains(f)));

		Set<ItemFacts> used = new HashSet<>();
		Map<String, List<Integer>> rowOf = new HashMap<>();
		Map<String, List<Integer>> herbUnits = new HashMap<>();
		for (String fam : claimOrder)
		{
			Recipe r = potionRecipe.get(fam);
			Chain c = chain(r, herbOfUnf, grimyOf);
			Integer[] row = new Integer[Grid.COLUMNS];
			row[0] = take(owned, c.grimy, used);
			row[1] = take(owned, c.herb, used);
			row[2] = take(owned, c.unf, used);
			for (String m : lower(r.getMaterials()))
			{
				if (row[3] == null && !m.equals(c.unf) && !m.equals(c.herb) && !BASES.contains(m) && !isDosed(m))
				{
					row[3] = take(owned, m, used);
				}
			}
			for (int dose = 4; dose >= 1; dose--)
			{
				row[Grid.COLUMNS - dose] = take(owned, fam + "(" + dose + ")", used);
			}
			boolean ingredients = row[0] != null || row[1] != null || row[2] != null || row[3] != null;
			boolean doses = row[4] != null || row[5] != null || row[6] != null || row[7] != null;
			if (ingredients && doses)
			{
				rowOf.put(fam, new ArrayList<>(Arrays.asList(row)));
				String[] roles = {"grimy herb", "herb", "unfinished potion", "secondary"};
				for (int col = 0; col < Grid.COLUMNS; col++)
				{
					if (row[col] != null)
					{
						reasons.put(row[col], "Herblore row for " + fam + ": "
							+ (col < roles.length ? roles[col] : (Grid.COLUMNS - col) + "-dose potion"));
					}
				}
			}
			else if (ingredients)
			{
				// herbs / unf / secondary without the potion: a compact 4 cell unit, two per row below
				// the complete rows. Any doses on their own go back to the potions block.
				herbUnits.put(fam, new ArrayList<>(Arrays.asList(row).subList(0, 4)));
				String[] roles = {"grimy herb", "herb", "unfinished potion", "secondary"};
				for (int col = 0; col < 4; col++)
				{
					if (row[col] != null)
					{
						reasons.put(row[col], "Herblore: " + roles[col] + " for " + fam + " (you have none of the potion)");
					}
				}
				release(row, 4, used);
			}
			else
			{
				// doses without any ingredient: they stay in the potions block
				release(row, 0, used);
			}
		}
		List<List<Integer>> rows = new ArrayList<>();
		for (String fam : order)
		{
			if (rowOf.containsKey(fam))
			{
				rows.add(rowOf.get(fam));
			}
		}

		List<Integer> pending = null;
		for (String fam : order)
		{
			List<Integer> unit = herbUnits.get(fam);
			if (unit == null)
			{
				continue;
			}
			if (pending == null)
			{
				pending = new ArrayList<>(unit);
			}
			else
			{
				pending.addAll(unit);
				rows.add(pending);
				pending = null;
			}
		}
		if (pending != null)
		{
			rows.add(pending);
		}

		for (ItemFacts i : used)
		{
			groups.get(groupOf.get(i)).remove(i);
		}
		return Block.rows("Herblore (herb, unf, secondary, doses)", rgb, rows);
	}

	/** Gives cells from index {@code from} on back to their own groups. */
	private static void release(Integer[] row, int from, Set<ItemFacts> used)
	{
		for (int c = from; c < row.length; c++)
		{
			Integer id = row[c];
			if (id != null)
			{
				used.removeIf(f -> f.getId() == id);
			}
		}
	}

	private static class Chain
	{
		String grimy;
		String herb;
		String unf;
	}

	private static Chain chain(Recipe r, Map<String, String> herbOfUnf, Map<String, String> grimyOf)
	{
		Chain c = new Chain();
		for (String m : lower(r.getMaterials()))
		{
			if (m.endsWith("(unf)"))
			{
				c.unf = m;
				c.herb = herbOfUnf.get(m);
			}
			else if (c.herb == null && grimyOf.containsKey(m))
			{
				c.herb = m; // e.g. super combat: torstol is added directly
			}
		}
		c.grimy = c.herb == null ? null : grimyOf.get(c.herb);
		return c;
	}

	/** Herb tier first (so potions from the same herb sit together), potion level second. */
	private static int sortLevel(Recipe r, Map<String, String> herbOfUnf, Map<String, Integer> unfLevel)
	{
		for (String m : lower(r.getMaterials()))
		{
			if (unfLevel.containsKey(m))
			{
				return unfLevel.get(m);
			}
		}
		return r.getLevel();
	}

	private static Integer take(Map<String, ItemFacts> owned, String name, Set<ItemFacts> used)
	{
		if (name == null)
		{
			return null;
		}
		ItemFacts f = owned.get(name);
		if (f == null || used.contains(f))
		{
			return null;
		}
		used.add(f);
		return f.getId();
	}

	private static List<String> lower(List<String> names)
	{
		List<String> out = new ArrayList<>();
		for (String n : names)
		{
			out.add(n.toLowerCase(Locale.ROOT));
		}
		return out;
	}
}
