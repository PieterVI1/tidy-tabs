package com.tidytabs.layout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * An 8 wide bank grid that blocks of items are packed into. Empty cells become
 * bank fillers when the grid is flattened into a real bank tab.
 */
public class Grid
{
	public static final int COLUMNS = 8;
	static final int EMPTY = Integer.MIN_VALUE;

	private final List<int[]> rows = new ArrayList<>();
	private final List<int[]> sectionRows = new ArrayList<>();
	private final List<Section> sections = new ArrayList<>();

	public int addSection(String name, int rgb)
	{
		sections.add(new Section(name, rgb));
		return sections.size() - 1;
	}

	private void ensureRow(int row)
	{
		while (rows.size() <= row)
		{
			int[] r = new int[COLUMNS];
			Arrays.fill(r, EMPTY);
			rows.add(r);
			int[] s = new int[COLUMNS];
			Arrays.fill(s, -1);
			sectionRows.add(s);
		}
	}

	public void put(int row, int col, int itemId, int section)
	{
		ensureRow(row);
		rows.get(row)[col] = itemId;
		sectionRows.get(row)[col] = section;
	}

	/** Marks a cell as belonging to a section without placing an item (keeps alignment gaps coloured in previews). */
	public void reserve(int row, int col, int section)
	{
		ensureRow(row);
		sectionRows.get(row)[col] = section;
	}

	/**
	 * Packs items row-major into columns [col0, col0 + width) starting at startRow.
	 *
	 * @return the first row below the packed items (startRow when the list is empty)
	 */
	public int packBlock(int col0, int width, int startRow, List<Integer> itemIds, int section)
	{
		if (itemIds.isEmpty())
		{
			return startRow;
		}
		int i = 0;
		for (int id : itemIds)
		{
			put(startRow + i / width, col0 + i % width, id, section);
			i++;
		}
		return startRow + (itemIds.size() + width - 1) / width;
	}

	/** True when a real item (not a gap) sits in the cell. */
	public boolean hasItem(int row, int col)
	{
		return row < rows.size() && rows.get(row)[col] != EMPTY;
	}

	/** Number of rows in use. */
	public int height()
	{
		return rows.size();
	}

	/** Appends another grid below this one (starting on a new row). */
	public void appendBelow(Grid other)
	{
		int offset = height();
		int sectionOffset = sections.size();
		sections.addAll(other.sections);
		for (int r = 0; r < other.rows.size(); r++)
		{
			for (int c = 0; c < COLUMNS; c++)
			{
				int sec = other.sectionRows.get(r)[c];
				int id = other.rows.get(r)[c];
				ensureRow(offset + r);
				rows.get(offset + r)[c] = id;
				sectionRows.get(offset + r)[c] = sec < 0 ? -1 : sec + sectionOffset;
			}
		}
	}

	/** Flattens into a linear bank tab. Gaps become fillers, trailing gaps are dropped. */
	public TabLayout toLayout(int tab, String title)
	{
		List<Integer> cells = new ArrayList<>();
		List<Integer> cellSections = new ArrayList<>();
		for (int r = 0; r < rows.size(); r++)
		{
			for (int c = 0; c < COLUMNS; c++)
			{
				int id = rows.get(r)[c];
				cells.add(id == EMPTY ? TabLayout.FILLER : id);
				cellSections.add(sectionRows.get(r)[c]);
			}
		}
		int end = cells.size();
		while (end > 0 && cells.get(end - 1) == TabLayout.FILLER)
		{
			end--;
		}
		return new TabLayout(tab, title, new ArrayList<>(cells.subList(0, end)),
			new ArrayList<>(cellSections.subList(0, end)), new ArrayList<>(sections));
	}
}
