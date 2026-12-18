package com.tidytabs.guide;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class TabSorterTest
{
	private static final int F = 20594;

	/** Follows the sorter until the tab is sorted; returns {drags, inserts, mode switches}. */
	private static int[] sort(int[] have, int[] want, boolean allowInsert)
	{
		boolean swapMode = true;
		int drags = 0;
		int inserts = 0;
		int switches = 0;
		for (int n = 0; ; n++)
		{
			assertTrue("sorter does not converge", n < 500);
			TabSorter.Move m = TabSorter.next(have, want, swapMode, allowInsert);
			if (m == null)
			{
				break;
			}
			if (m.insert == swapMode)
			{
				swapMode = !swapMode;
				switches++;
			}
			have = m.insert ? TabSorter.inserted(have, m.src, m.dst) : TabSorter.swapped(have, m.src, m.dst);
			drags++;
			inserts += m.insert ? 1 : 0;
		}
		assertArrayEquals(want, have);
		return new int[]{drags, inserts, switches};
	}

	private static int[] range(int from, int to)
	{
		int[] a = new int[to - from];
		for (int i = 0; i < a.length; i++)
		{
			a[i] = from + i;
		}
		return a;
	}

	@Test
	public void aRowThatIsOneSlotOffTakesOneInsert()
	{
		// item 30 belongs first but sits last: every other item is one slot too early
		int[] want = range(30, 54);
		int[] have = new int[want.length];
		System.arraycopy(want, 1, have, 0, want.length - 1);
		have[want.length - 1] = 30;
		assertEquals(want.length - 1, sort(have.clone(), want, false)[0]);
		int[] r = sort(have, want, true);
		assertEquals(1, r[0]);
		assertEquals(1, r[1]);
	}

	@Test
	public void twoItemsFarApartTakeOneSwap()
	{
		int[] want = range(30, 54);
		int[] have = TabSorter.swapped(want, 1, 20);
		int[] r = sort(have, want, true);
		assertEquals(1, r[0]);
		assertEquals(0, r[1]);
	}

	@Test
	public void mixesInsertsAndSwaps()
	{
		// a shifted run at the top and two swapped pairs further down
		int[] want = range(30, 70);
		int[] have = want.clone();
		have = TabSorter.inserted(have, 15, 0);
		have = TabSorter.swapped(have, 20, 35);
		have = TabSorter.swapped(have, 22, 38);
		int[] swapsOnly = sort(have.clone(), want, false);
		int[] mixed = sort(have, want, true);
		assertTrue(mixed[0] + " drags with inserts, " + swapsOnly[0] + " without", mixed[0] <= 3);
		assertTrue(mixed[1] >= 1 && mixed[1] < mixed[0]);
	}

	@Test
	public void fillersCloseTheirOwnSwap()
	{
		// a filler sits where item 31 belongs, and 31 sits on a filler slot: one swap fixes both
		int[] want = {30, 31, F, F, 32, F, 33};
		int[] have = {30, F, F, 31, 32, F, 33};
		assertEquals(1, sort(have, want, false)[0]);
	}

	@Test
	public void spareFillerOutsideTheOrderedRunGoesFirst()
	{
		int[] want = {30, 31, 32, 33};
		int[] have = {30, F, 31, 32, 33, F};
		assertTrue(TabSorter.sameItemsPlusSpare(have, want, F));
		int spare = TabSorter.spareToRemove(have, want, F);
		assertTrue(spare == 1 || spare == 5);
	}
}
