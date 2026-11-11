package com.tidytabs.guide;

import java.util.Arrays;

/**
 * The bank as the server orders it: tab 1 items, tab 2 items, ... tab 9 items, then the
 * untabbed ("main") items. Container index == bank item widget child index.
 */
public class BankSnapshot
{
	public static final int MAIN_TAB = 0;
	public static final int MAX_TABS = 9;

	private final int[] ids;
	private final int[] tabSizes;

	/**
	 * @param ids      bank container item ids in container order
	 * @param tabSizes sizes of tabs 1..9 (index 0 = tab 1)
	 */
	public BankSnapshot(int[] ids, int[] tabSizes)
	{
		int n = ids.length;
		while (n > 0 && ids[n - 1] <= 0)
		{
			n--;
		}
		this.ids = Arrays.copyOf(ids, n);
		this.tabSizes = Arrays.copyOf(tabSizes, MAX_TABS);
	}

	/** This bank after dragging {@code a} onto {@code b} in swap mode. */
	public BankSnapshot swapped(int a, int b)
	{
		int[] copy = ids.clone();
		copy[a] = ids[b];
		copy[b] = ids[a];
		return new BankSnapshot(copy, tabSizes);
	}

	/**
	 * This bank after dragging {@code src} onto {@code dst} (same tab) in insert mode: the item takes
	 * {@code dst}'s slot and everything in between shifts one slot towards where it came from.
	 */
	public BankSnapshot inserted(int src, int dst)
	{
		int[] copy = ids.clone();
		int id = copy[src];
		if (src < dst)
		{
			System.arraycopy(copy, src + 1, copy, src, dst - src);
		}
		else
		{
			System.arraycopy(copy, dst, copy, dst + 1, src - dst);
		}
		copy[dst] = id;
		return new BankSnapshot(copy, tabSizes);
	}

	public int size()
	{
		return ids.length;
	}

	public int idAt(int index)
	{
		return ids[index];
	}

	/** Number of tabs that currently exist (tabs are contiguous; an empty tab disappears). */
	public int tabCount()
	{
		int n = 0;
		while (n < MAX_TABS && tabSizes[n] > 0)
		{
			n++;
		}
		return n;
	}

	public int tabSize(int tab)
	{
		if (tab == MAIN_TAB)
		{
			return ids.length - tabStart(MAIN_TAB);
		}
		return tab <= MAX_TABS ? tabSizes[tab - 1] : 0;
	}

	/** Container index of the first slot of a tab (tab 0 = main area after all tabs). */
	public int tabStart(int tab)
	{
		int end = tab == MAIN_TAB ? MAX_TABS : Math.min(tab - 1, MAX_TABS);
		int start = 0;
		for (int i = 0; i < end; i++)
		{
			start += tabSizes[i];
		}
		return start;
	}

	/** Tab number (1-9, or 0 for main) that a container index belongs to. */
	public int tabOf(int index)
	{
		int start = 0;
		for (int t = 1; t <= MAX_TABS; t++)
		{
			start += tabSizes[t - 1];
			if (index < start)
			{
				return t;
			}
		}
		return MAIN_TAB;
	}

	public int indexOf(int itemId)
	{
		for (int i = 0; i < ids.length; i++)
		{
			if (ids[i] == itemId)
			{
				return i;
			}
		}
		return -1;
	}

	public int count(int itemId)
	{
		int n = 0;
		for (int id : ids)
		{
			if (id == itemId)
			{
				n++;
			}
		}
		return n;
	}
}
