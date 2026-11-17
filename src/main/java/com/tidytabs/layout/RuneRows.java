package com.tidytabs.layout;

import com.tidytabs.model.ItemFacts;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Runes in one row per type:
 * <ol>
 * <li>rune pouch (an empty spot when you have none), then air, water, earth, fire</li>
 * <li>combination: mist, dust, mud, smoke, steam, lava</li>
 * <li>mind, chaos, death, blood, wrath</li>
 * <li>law, nature, cosmic, soul, astral</li>
 * <li>body, a second rune pouch, anything else</li>
 * </ol>
 * The block is 5 columns wide; ammo takes the 3 columns left of it. The last row (body, ...) sits at the
 * right edge, so the ammo can carry on to the left of it.
 */
final class RuneRows
{
	private RuneRows()
	{
	}

	private static final List<List<String>> ROWS = Arrays.asList(
		Arrays.asList("divine rune pouch", "rune pouch", "air rune", "water rune", "earth rune", "fire rune"),
		Arrays.asList("mist rune", "dust rune", "mud rune", "smoke rune", "steam rune", "lava rune"),
		Arrays.asList("mind rune", "chaos rune", "death rune", "blood rune", "wrath rune"),
		Arrays.asList("law rune", "nature rune", "cosmic rune", "soul rune", "astral rune"),
		Arrays.asList("body rune"));

	static final int WIDTH = 5;

	static int rowOf(String name)
	{
		String n = name.toLowerCase(Locale.ROOT);
		for (int r = 0; r < ROWS.size(); r++)
		{
			if (ROWS.get(r).contains(n))
			{
				return r;
			}
		}
		return ROWS.size() - 1; // other runes and pouch variants with the pouches
	}

	private static boolean isPouch(String name)
	{
		return name.toLowerCase(Locale.ROOT).endsWith("rune pouch");
	}

	private static int posOf(String name)
	{
		String n = name.toLowerCase(Locale.ROOT);
		int i = ROWS.get(rowOf(name)).indexOf(n);
		return i >= 0 ? i : 99;
	}

	/** The rune rows (each at most {@code width} long), by type. */
	static List<List<Integer>> rows(List<ItemFacts> runes, int width)
	{
		List<List<Integer>> out = new ArrayList<>();
		rows(runes, width, out);
		return out;
	}

	/**
	 * Fills {@code out} with the rune rows and returns the index of the first loose row (body rune, a second
	 * pouch, other runes), or {@code out.size()} when there is none.
	 */
	static int rows(List<ItemFacts> runes, int width, List<List<Integer>> out)
	{
		List<List<ItemFacts>> byRow = new ArrayList<>();
		for (int r = 0; r < ROWS.size(); r++)
		{
			byRow.add(new ArrayList<>());
		}
		boolean pouchPlaced = false;
		List<ItemFacts> sorted = new ArrayList<>(runes);
		sorted.sort(Comparator.comparingInt((ItemFacts i) -> posOf(i.getName())));
		for (ItemFacts i : sorted)
		{
			int row = rowOf(i.getName());
			if (isPouch(i.getName()))
			{
				// one pouch leads the elemental row; a second one goes with the leftovers
				row = pouchPlaced ? ROWS.size() - 1 : 0;
				pouchPlaced = true;
			}
			byRow.get(row).add(i);
		}
		int firstLoose = 0;
		for (int r = 0; r < byRow.size(); r++)
		{
			if (r == ROWS.size() - 1)
			{
				firstLoose = out.size();
			}
			List<ItemFacts> row = byRow.get(r);
			row.sort(Comparator.comparingInt((ItemFacts i) -> posOf(i.getName())).thenComparing(ItemFacts::getName));
			List<Integer> ids = new ArrayList<>();
			if (r == 0 && (row.isEmpty() || !isPouch(row.get(0).getName())))
			{
				ids.add(null); // the rune pouch's spot stays free, so the elemental runes always line up
			}
			for (ItemFacts i : row)
			{
				ids.add(i.getId());
			}
			for (int start = 0; start < ids.size(); start += width)
			{
				out.add(new ArrayList<>(ids.subList(start, Math.min(ids.size(), start + width))));
			}
		}
		return firstLoose;
	}
}
