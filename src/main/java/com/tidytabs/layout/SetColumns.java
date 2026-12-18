package com.tidytabs.layout;

import com.tidytabs.model.ItemFacts;
import com.tidytabs.model.Slot;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Value;

/**
 * Stands armour sets and outfits up as columns: head above body above legs above boots, one set
 * per column, sets side by side. Pieces are matched on their name stem ("Graceful hood",
 * "Graceful top" -> "graceful"; "Rune platebody (g)" -> "rune (g)").
 */
public final class SetColumns
{
	private SetColumns()
	{
	}

	/** Row order inside a set column. */
	static final List<Slot> ROW_ORDER = Arrays.asList(
		Slot.HEAD, Slot.BODY, Slot.LEGS, Slot.HANDS, Slot.FEET, Slot.CAPE, Slot.NECK, Slot.RING,
		Slot.WEAPON, Slot.SHIELD, Slot.AMMO);

	/** First words that don't name a set ("Amulet of fury", "Ring of suffering", "Book of war"...). */
	private static final java.util.Set<String> GENERIC_FIRST_WORDS = new java.util.HashSet<>(Arrays.asList(
		"amulet", "ring", "necklace", "bracelet", "book", "boots", "gloves", "cape", "cloak", "hat", "the", "a", "an",
		"holy", "unholy", "team", "fancy", "fixed", "gnome", "bob's", "pirate"));

	private static final Pattern SUFFIX = Pattern.compile("^(.*?)\\s*((?:\\([^)]*\\)\\s*)*)(?:\\s+\\d+)?$");

	@Value
	static class Result
	{
		/** Rows of up to 8 cells (null = gap), ready for {@link Block#rows}. */
		List<List<Integer>> rows;
		/** Items that aren't part of a set of 2+ pieces. */
		List<ItemFacts> leftovers;
	}

	/**
	 * The set an item belongs to: its first word plus any bracket suffix. "Dharok's platebody 100" ->
	 * "dharok's", "Justicar faceguard" -> "justicar", "Rune full helm (g)" -> "rune (g)". Null for one-word
	 * names and generic first words ("Amulet of fury").
	 */
	static String stem(String name)
	{
		String n = name.toLowerCase(Locale.ROOT).trim();
		Matcher m = SUFFIX.matcher(n);
		String base = n;
		String suffix = "";
		if (m.matches())
		{
			base = m.group(1).trim();
			suffix = m.group(2) == null ? "" : m.group(2).trim();
		}
		int space = base.indexOf(' ');
		if (space <= 0)
		{
			return null;
		}
		String first = base.substring(0, space);
		if (GENERIC_FIRST_WORDS.contains(first))
		{
			return null;
		}
		return suffix.isEmpty() ? first : first + " " + suffix;
	}

	/** Splits items into set columns (sets of 2+ pieces, ordered by rank) and leftovers. */
	static List<Map<Slot, ItemFacts>> columns(List<ItemFacts> items, Comparator<List<ItemFacts>> rank, List<ItemFacts> leftovers)
	{
		return columns(items, rank, leftovers, 2);
	}

	/** @param minSlots a set needs pieces in at least this many different slots to get a column */
	static List<Map<Slot, ItemFacts>> columns(List<ItemFacts> items, Comparator<List<ItemFacts>> rank, List<ItemFacts> leftovers,
		int minSlots)
	{
		// sorted by stem, never by bank order: a plan that follows the bank order changes as the player moves items
		Map<String, Map<Slot, List<ItemFacts>>> sets = new java.util.TreeMap<>();
		for (ItemFacts i : items)
		{
			String s = i.getEquip() == null || i.getEquip().getSlot() == null ? null : stem(i.getName());
			if (s == null)
			{
				leftovers.add(i);
				continue;
			}
			sets.computeIfAbsent(s, k -> new EnumMap<>(Slot.class))
				.computeIfAbsent(i.getEquip().getSlot(), k -> new ArrayList<>()).add(i);
		}

		// a set needs pieces in 2+ different slots; duplicates of one slot become extra columns
		List<Map<Slot, ItemFacts>> columns = new ArrayList<>();
		List<List<ItemFacts>> setPieces = new ArrayList<>();
		for (Map<Slot, List<ItemFacts>> set : sets.values())
		{
			if (set.size() < minSlots)
			{
				set.values().forEach(leftovers::addAll);
				continue;
			}
			List<ItemFacts> all = new ArrayList<>();
			set.values().forEach(all::addAll);
			setPieces.add(all);
		}
		setPieces.sort(rank);
		for (List<ItemFacts> pieces : setPieces)
		{
			// one piece per slot per column; extra copies with the exact same name (recolours such as
			// graceful) get their own column, other pieces for an already filled slot are singles
			// which piece gets the column (rune platelegs or plateskirt) must not depend on where they sit in the
			// bank, otherwise moving one into place makes the other the planned one and the guide never ends
			List<ItemFacts> ordered = new ArrayList<>(pieces);
			ordered.sort(Comparator.comparing((ItemFacts p) -> p.getName().toLowerCase(java.util.Locale.ROOT))
				.thenComparingInt(ItemFacts::getId));
			Map<Slot, List<ItemFacts>> bySlot = new EnumMap<>(Slot.class);
			for (ItemFacts p : ordered)
			{
				List<ItemFacts> list = bySlot.computeIfAbsent(p.getEquip().getSlot(), k -> new ArrayList<>());
				if (list.isEmpty() || list.get(0).getName().equalsIgnoreCase(p.getName()))
				{
					list.add(p);
				}
				else
				{
					leftovers.add(p);
				}
			}
			int depth = bySlot.values().stream().mapToInt(List::size).max().orElse(0);
			for (int d = 0; d < depth; d++)
			{
				Map<Slot, ItemFacts> col = new EnumMap<>(Slot.class);
				for (Map.Entry<Slot, List<ItemFacts>> e : bySlot.entrySet())
				{
					if (d < e.getValue().size())
					{
						col.put(e.getKey(), e.getValue().get(d));
					}
				}
				columns.add(col);
			}
		}
		return columns;
	}

	/**
	 * @param items  wearable items to arrange
	 * @param rank   orders the sets left to right (lower first), given the set's pieces
	 */
	static Result build(List<ItemFacts> items, Comparator<List<ItemFacts>> rank)
	{
		List<ItemFacts> leftovers = new ArrayList<>();
		List<Map<Slot, ItemFacts>> columns = columns(items, rank, leftovers);
		List<List<Integer>> rows = new ArrayList<>();
		for (int start = 0; start < columns.size(); start += Grid.COLUMNS)
		{
			List<Map<Slot, ItemFacts>> band = columns.subList(start, Math.min(columns.size(), start + Grid.COLUMNS));
			for (Slot slot : ROW_ORDER)
			{
				List<Integer> row = new ArrayList<>();
				boolean any = false;
				for (Map<Slot, ItemFacts> col : band)
				{
					ItemFacts f = col.get(slot);
					row.add(f == null ? null : f.getId());
					any |= f != null;
				}
				if (any)
				{
					rows.add(row);
				}
			}
		}
		return new Result(rows, leftovers);
	}

	@Value
	static class SlotGrid
	{
		Block block;
		/** Items that didn't get a cell (no slot, or out of room when rows don't repeat). */
		List<ItemFacts> overflow;
	}

	/**
	 * A grid where every row is one equipment slot (helms, bodies, legs...). Sets stand as columns on
	 * the left; single pieces fill the free cells of their own slot's row.
	 *
	 * @param repeatRows true: a row for every slot, repeated until all its singles fit (tidy, costs
	 *                   fillers). false: only the rows the sets need; singles fill their gaps and the
	 *                   rest is returned as overflow
	 */
	static SlotGrid slotGrid(String name, int rgb, List<ItemFacts> items, Comparator<List<ItemFacts>> rank,
		Comparator<ItemFacts> singlesOrder, java.util.function.ToIntFunction<ItemFacts> sectionOf,
		List<Section> sections, boolean repeatRows)
	{
		List<ItemFacts> loose = new ArrayList<>();
		// a column needs 3+ pieces: "dragon dagger + dragon defender" is not worth a mostly empty column
		List<Map<Slot, ItemFacts>> columns = columns(items, rank, loose, 3);
		List<ItemFacts> overflow = new ArrayList<>();
		Map<Slot, java.util.Deque<ItemFacts>> singles = new EnumMap<>(Slot.class);
		loose.sort(singlesOrder);
		for (ItemFacts i : loose)
		{
			if (i.getEquip() == null || i.getEquip().getSlot() == null)
			{
				overflow.add(i);
			}
			else
			{
				singles.computeIfAbsent(i.getEquip().getSlot(), k -> new java.util.ArrayDeque<>()).add(i);
			}
		}

		List<List<Integer>> rows = new ArrayList<>();
		List<List<Integer>> secs = new ArrayList<>();
		int bands = Math.max(1, (columns.size() + Grid.COLUMNS - 1) / Grid.COLUMNS);
		for (int b = 0; b < bands; b++)
		{
			boolean last = b == bands - 1;
			List<Map<Slot, ItemFacts>> band = columns.subList(Math.min(columns.size(), b * Grid.COLUMNS),
				Math.min(columns.size(), (b + 1) * Grid.COLUMNS));
			for (Slot slot : ROW_ORDER)
			{
				boolean setRow = band.stream().anyMatch(col -> col.containsKey(slot));
				if (!repeatRows && !setRow)
				{
					continue; // compact: only the rows sets need; other singles are packed after the grid
				}
				java.util.Deque<ItemFacts> todo = singles.getOrDefault(slot, new java.util.ArrayDeque<>());
				ItemFacts[] row = new ItemFacts[Grid.COLUMNS];
				for (int c = 0; c < band.size(); c++)
				{
					row[c] = band.get(c).get(slot);
				}
				for (int c = 0; c < Grid.COLUMNS && !todo.isEmpty(); c++)
				{
					if (row[c] == null)
					{
						row[c] = todo.poll();
					}
				}
				emit(row, rows, secs, sectionOf);
				while (last && repeatRows && !todo.isEmpty())
				{
					ItemFacts[] more = new ItemFacts[Grid.COLUMNS];
					for (int c = 0; c < Grid.COLUMNS && !todo.isEmpty(); c++)
					{
						more[c] = todo.poll();
					}
					emit(more, rows, secs, sectionOf);
				}
			}
		}
		for (java.util.Deque<ItemFacts> rest : singles.values())
		{
			overflow.addAll(rest);
		}
		return new SlotGrid(Block.rows(name, rgb, rows, secs, sections), overflow);
	}

	private static void emit(ItemFacts[] row, List<List<Integer>> rows, List<List<Integer>> secs,
		java.util.function.ToIntFunction<ItemFacts> sectionOf)
	{
		List<Integer> ids = new ArrayList<>();
		List<Integer> sec = new ArrayList<>();
		boolean any = false;
		for (ItemFacts f : row)
		{
			ids.add(f == null ? null : f.getId());
			sec.add(f == null ? -1 : sectionOf.applyAsInt(f));
			any |= f != null;
		}
		if (any)
		{
			rows.add(ids);
			secs.add(sec);
		}
	}

	/** Slots of a 2x3 outfit block, row by row: head | cape, body | hands, legs | feet. */
	private static final Slot[] OUTFIT_CELLS = {Slot.HEAD, Slot.CAPE, Slot.BODY, Slot.HANDS, Slot.LEGS, Slot.FEET};

	/**
	 * Outfits as 2 wide, 3 tall blocks (like a combat style block), four outfits side by side.
	 * Recolours that share names (graceful) each get their own block.
	 *
	 * @return the block and the pieces that don't fit an outfit block (other slots, lone pieces)
	 */
	static SlotGrid outfitBlocks(String name, int rgb, List<ItemFacts> items, Comparator<List<ItemFacts>> rank)
	{
		List<ItemFacts> sorted = new ArrayList<>(items);
		sorted.sort(Comparator.comparingInt(ItemFacts::getCanonicalId));
		List<ItemFacts> leftovers = new ArrayList<>();
		List<Map<Slot, ItemFacts>> outfits = new ArrayList<>();
		for (Map<Slot, ItemFacts> outfit : columns(sorted, rank, leftovers))
		{
			long cells = outfit.keySet().stream().filter(sl -> Arrays.asList(OUTFIT_CELLS).contains(sl)).count();
			if (cells >= 3)
			{
				outfits.add(outfit);
			}
			else
			{
				leftovers.addAll(outfit.values()); // a hat and boots aren't worth a 2x3 block
			}
		}
		List<List<Integer>> rows = new ArrayList<>();
		int perRow = Grid.COLUMNS / 2;
		int lastBandRows = 0;
		int lastBandWidth = 0;
		for (int start = 0; start < outfits.size(); start += perRow)
		{
			List<Map<Slot, ItemFacts>> band = outfits.subList(start, Math.min(outfits.size(), start + perRow));
			lastBandRows = 0;
			lastBandWidth = band.size() * 2;
			for (int r = 0; r < 3; r++)
			{
				List<Integer> row = new ArrayList<>();
				for (Map<Slot, ItemFacts> outfit : band)
				{
					for (int c = 0; c < 2; c++)
					{
						ItemFacts f = outfit.get(OUTFIT_CELLS[r * 2 + c]);
						row.add(f == null ? null : f.getId());
					}
				}
				if (row.stream().anyMatch(java.util.Objects::nonNull))
				{
					rows.add(row);
					lastBandRows++;
				}
			}
			for (Map<Slot, ItemFacts> outfit : band)
			{
				for (Map.Entry<Slot, ItemFacts> e : outfit.entrySet())
				{
					if (!Arrays.asList(OUTFIT_CELLS).contains(e.getKey()))
					{
						leftovers.add(e.getValue());
					}
				}
			}
		}
		Block block = Block.rows(name, rgb, rows).fillRight(lastBandRows, lastBandWidth);
		return new SlotGrid(block, leftovers);
	}

	/**
	 * Sets as compressed columns: every set (3+ pieces) stands vertically, head to feet, with no holes for
	 * pieces it doesn't have. Columns sit side by side in bands of 8; the cells under shorter columns are
	 * filled with single pieces, so a band has (almost) no gaps.
	 *
	 * @return the block, plus the singles that didn't fit under the columns (to pack after it)
	 */
	static SlotGrid compactSets(String name, int rgb, List<ItemFacts> items, Comparator<List<ItemFacts>> rank,
		Comparator<ItemFacts> singlesOrder, java.util.function.ToIntFunction<ItemFacts> sectionOf, List<Section> sections)
	{
		List<ItemFacts> loose = new ArrayList<>();
		List<Map<Slot, ItemFacts>> sets = columns(items, rank, loose, 3);
		loose.sort(singlesOrder);
		java.util.Deque<ItemFacts> singles = new java.util.ArrayDeque<>(loose);

		List<List<Integer>> rows = new ArrayList<>();
		List<List<Integer>> secs = new ArrayList<>();
		for (int start = 0; start < sets.size(); start += Grid.COLUMNS)
		{
			List<Map<Slot, ItemFacts>> band = sets.subList(start, Math.min(sets.size(), start + Grid.COLUMNS));
			List<List<ItemFacts>> cols = new ArrayList<>();
			int height = 0;
			for (Map<Slot, ItemFacts> set : band)
			{
				List<ItemFacts> col = new ArrayList<>();
				for (Slot slot : ROW_ORDER)
				{
					if (set.containsKey(slot))
					{
						col.add(set.get(slot));
					}
				}
				cols.add(col);
				height = Math.max(height, col.size());
			}
			ItemFacts[][] cells = new ItemFacts[height][Grid.COLUMNS];
			for (int c = 0; c < cols.size(); c++)
			{
				for (int r = 0; r < cols.get(c).size(); r++)
				{
					cells[r][c] = cols.get(c).get(r);
				}
			}
			// singles fill the cells under shorter sets (and right of the last set)
			for (int r = 0; r < height; r++)
			{
				for (int c = 0; c < Grid.COLUMNS && !singles.isEmpty(); c++)
				{
					if (cells[r][c] == null)
					{
						cells[r][c] = singles.poll();
					}
				}
			}
			for (ItemFacts[] r : cells)
			{
				emit(r, rows, secs, sectionOf);
			}
		}
		return new SlotGrid(Block.rows(name, rgb, rows, secs, sections), new ArrayList<>(singles));
	}
}
