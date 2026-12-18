package com.tidytabs.guide;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import org.junit.Test;

/**
 * Compares the tab sorter with the true fewest drags (breadth-first search over every swap and insert) on small
 * tabs that were messed up the way real tabs are: a few items moved, swapped or dropped at the end.
 */
public class TabSorterOptimalityTest
{
	/**
	 * Fewest drags from every arrangement to {@code want}: every swap and insert is undone by another one, so one
	 * search outwards from the sorted tab covers them all.
	 */
	static Map<String, Integer> distances(int[] want)
	{
		Map<String, Integer> dist = new HashMap<>();
		ArrayDeque<int[]> queue = new ArrayDeque<>();
		dist.put(Arrays.toString(want), 0);
		queue.add(want);
		while (!queue.isEmpty())
		{
			int[] cur = queue.poll();
			int d = dist.get(Arrays.toString(cur));
			int n = cur.length;
			for (int a = 0; a < n; a++)
			{
				for (int b = 0; b < n; b++)
				{
					if (a == b)
					{
						continue;
					}
					for (int[] next : new int[][]{TabSorter.swapped(cur, a, b), TabSorter.inserted(cur, a, b)})
					{
						String k = Arrays.toString(next);
						if (!dist.containsKey(k))
						{
							dist.put(k, d + 1);
							queue.add(next);
						}
					}
				}
			}
		}
		return dist;
	}

	static int sorter(int[] have, int[] want)
	{
		boolean swapMode = true;
		int drags = 0;
		for (int n = 0; n < 100; n++)
		{
			TabSorter.Move m = TabSorter.next(have, want, swapMode, true);
			if (m == null)
			{
				break;
			}
			swapMode = !m.insert;
			have = m.insert ? TabSorter.inserted(have, m.src, m.dst) : TabSorter.swapped(have, m.src, m.dst);
			drags++;
		}
		if (!Arrays.equals(have, want))
		{
			throw new AssertionError("not sorted");
		}
		return drags;
	}

	@Test
	public void sorterAgainstTheOptimum()
	{
		Random rnd = new Random(7);
		int n = 8;
		int[] sorted = new int[n];
		for (int i = 0; i < n; i++)
		{
			sorted[i] = 100 + i;
		}
		Map<String, Integer> dist = distances(sorted);
		int cases = 300;
		int worse = 0;
		int extra = 0;
		int totalOpt = 0;
		int maxExtra = 0;
		StringBuilder examples = new StringBuilder();
		for (int c = 0; c < cases; c++)
		{
			int[] want = new int[n];
			for (int i = 0; i < n; i++)
			{
				want[i] = 100 + i;
			}
			int[] have = want.clone();
			int moves = 2 + rnd.nextInt(4);
			for (int k = 0; k < moves; k++)
			{
				int a = rnd.nextInt(n);
				int b = rnd.nextInt(n);
				have = rnd.nextBoolean() ? TabSorter.swapped(have, a, b) : TabSorter.inserted(have, a, b);
			}
			int opt = dist.get(Arrays.toString(have));
			int got = sorter(have.clone(), want);
			totalOpt += opt;
			if (got > opt)
			{
				worse++;
				extra += got - opt;
				maxExtra = Math.max(maxExtra, got - opt);
				if (examples.length() < 600)
				{
					examples.append("    ").append(Arrays.toString(have)).append(": ").append(got).append(" vs ").append(opt).append('\n');
				}
			}
		}
		System.out.println("OPTIMALITY: " + cases + " tabs of " + n + ", optimum " + totalOpt + " drags in total; the sorter needs "
			+ (totalOpt + extra) + " (" + worse + " tabs worse, at most " + maxExtra + " extra)\n" + examples);
	}
}
