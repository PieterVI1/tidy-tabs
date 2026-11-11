package com.tidytabs.layout;

import java.util.List;
import lombok.Value;

/** The planned contents of one real bank tab, in bank order (8 per row). */
@Value
public class TabLayout
{
	/** Marker for a cell that must hold a bank filler. */
	public static final int FILLER = -1;

	/** Bank tab number, 1-9. */
	int tab;
	String title;
	/** Item ids (as stored in the bank) or {@link #FILLER}. */
	List<Integer> cells;
	/** Index into {@link #sections} per cell, -1 when none. */
	List<Integer> cellSections;
	List<Section> sections;

	public int fillerCount()
	{
		int n = 0;
		for (int c : cells)
		{
			if (c == FILLER)
			{
				n++;
			}
		}
		return n;
	}

	public int itemCount()
	{
		return cells.size() - fillerCount();
	}
}
