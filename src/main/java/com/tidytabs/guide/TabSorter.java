package com.tidytabs.guide;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Picks the next drag that sorts one tab, once the tab holds exactly what the plan wants there.
 *
 * <p>The two rearrange modes are good at different kinds of mess:
 * <ul>
 * <li>Swap mode: the fewest drags is the number of slots out of place minus the number of cycles in the
 * permutation (each swap puts one item right, two when they belong in each other's slot).</li>
 * <li>Insert mode: the items that already stand in the right order (the longest increasing run of their
 * planned slots) never have to move; every other item needs exactly one drag. A whole row that's one slot
 * off costs one insert instead of a swap per slot.</li>
 * </ul>
 * The sorter estimates the drags left as the cheaper of the two and picks the drag (a swap or an insert, a
 * mode switch counted as {@link #MODE_SWITCH_COST}) that lowers that estimate most. That mixes the modes:
 * one insert to fix a shifted run, then swaps for scattered pairs. Ties go to the earliest slot, so the
 * player still works top to bottom.
 */
final class TabSorter
{
	private TabSorter()
	{
	}

	/** A mode switch is one click on the bank's Swap/Insert button: cheaper than a drag, but not free. */
	static final double MODE_SWITCH_COST = 0.5;
	/** Per row between the drag and the first slot still wrong: keeps the player's hand in one place. */
	static final double TRAVEL_COST = 0.05;
	/** Misplaced slots (from the top) whose fixes are tried each step: keeps the player near the top of the tab. */
	static final int WINDOW = 24;

	/** One drag inside the tab (indexes relative to the tab start). */
	static final class Move
	{
		final int src;
		final int dst;
		final boolean insert;

		Move(int src, int dst, boolean insert)
		{
			this.src = src;
			this.dst = dst;
			this.insert = insert;
		}

		@Override
		public String toString()
		{
			return (insert ? "insert " : "swap ") + src + "->" + dst;
		}
	}

	/** True when {@code have} holds the same items (and as many of each) as {@code want}. */
	static boolean sameItems(int[] have, int[] want)
	{
		if (have.length != want.length)
		{
			return false;
		}
		int[] a = have.clone();
		int[] b = want.clone();
		Arrays.sort(a);
		Arrays.sort(b);
		return Arrays.equals(a, b);
	}

	/**
	 * The next drag for a tab holding {@code have} that should read {@code want} (same items), or null
	 * when it's sorted or no drag lowers the estimate (the caller falls back to plain slot by slot).
	 */
	static Move next(int[] have, int[] want, boolean swapMode, boolean allowInsert)
	{
		int[][] d = dense(have, want);
		have = d[0];
		want = d[1];
		int h = estimate(have, want, allowInsert);
		if (h == 0)
		{
			return null;
		}
		List<Scored> first = scoredMoves(have, want, swapMode, allowInsert, h);
		if (first.isEmpty())
		{
			return null;
		}
		// look one drag further: of the most promising drags, the one that leaves the best next drag. A drag that
		// looks equally good now can put the next items where one insert fixes them, or scatter them
		first.sort((a, b) -> Double.compare(b.score, a.score));
		Scored best = first.get(0);
		double bestTotal = Double.NEGATIVE_INFINITY;
		for (int k = 0; k < Math.min(LOOKAHEAD, first.size()); k++)
		{
			Scored s = first.get(k);
			double total = s.score;
			if (s.left > 0)
			{
				double nextBest = 0;
				for (Scored t : scoredMoves(s.after, want, !s.move.insert, allowInsert, s.left))
				{
					nextBest = Math.max(nextBest, t.score);
				}
				total += nextBest;
			}
			if (total > bestTotal + 1e-9)
			{
				bestTotal = total;
				best = s;
			}
		}
		return best.move;
	}

	/** How many of the best-looking drags get a look one drag further. */
	static final int LOOKAHEAD = 8;

	/** A drag, the tab after it, the drags left after it, and how good it is (drags saved minus extra effort). */
	private static final class Scored
	{
		final Move move;
		final int[] after;
		final int left;
		final double score;

		Scored(Move move, int[] after, int left, double score)
		{
			this.move = move;
			this.after = after;
			this.left = left;
			this.score = score;
		}
	}

	/** Every candidate drag that lowers the estimate {@code h}, scored. */
	private static List<Scored> scoredMoves(int[] have, int[] want, boolean swapMode, boolean allowInsert, int h)
	{
		int first = 0;
		while (first < have.length && have[first] == want[first])
		{
			first++;
		}
		List<Scored> out = new ArrayList<>();
		for (Move m : candidates(have, want, allowInsert))
		{
			if (m.src == m.dst)
			{
				continue;
			}
			// a drag between neighbours does the same in both modes: keep the current mode for it
			Move drag = Math.abs(m.src - m.dst) == 1 ? new Move(m.src, m.dst, !swapMode) : m;
			int[] after = drag.insert ? inserted(have, drag.src, drag.dst) : swapped(have, drag.src, drag.dst);
			int left = estimate(after, want, allowInsert);
			if (left >= h)
			{
				continue; // every drag must lower the estimate, so the guide can't go round in circles
			}
			boolean switches = drag.insert == swapMode;
			int rows = (Math.max(drag.src, drag.dst) - first) / 8;
			out.add(new Scored(drag, after, left, h - left - (switches ? MODE_SWITCH_COST : 0) - TRAVEL_COST * rows));
		}
		return out;
	}

	/** Drags left: swap-only cost, or the cheaper of swap-only and insert-only. */
	static int estimate(int[] have, int[] want, boolean allowInsert)
	{
		int swaps = swapCost(have, want);
		return allowInsert ? Math.min(swaps, insertCost(have, want)) : swaps;
	}

	/** Swaps needed: slots out of place minus cycles, with copies of one item matched to close small cycles. */
	static int swapCost(int[] have, int[] want)
	{
		int[] t = swapTargets(have, want);
		int n = have.length;
		boolean[] seen = new boolean[n];
		int misplaced = 0;
		int cycles = 0;
		for (int i = 0; i < n; i++)
		{
			if (t[i] == i || seen[i])
			{
				continue;
			}
			cycles++;
			for (int j = i; !seen[j]; j = t[j])
			{
				seen[j] = true;
				misplaced++;
			}
		}
		return misplaced - cycles;
	}

	/** Inserts needed: items minus the longest run already in planned order. */
	static int insertCost(int[] have, int[] want)
	{
		int[] t = orderTargets(have, want);
		return have.length - lis(t);
	}

	/**
	 * Planned slot for each current slot. Item ids must be dense (0 to n-1, see {@link #dense}). Copies of one item
	 * (bank fillers, unstackable items) are interchangeable: ones already in place stay, then each goes where it
	 * closes a 2-cycle (it sits in the slot of an item that is in one of its slots), the rest in order.
	 */
	static int[] swapTargets(int[] have, int[] want)
	{
		int n = have.length;
		int[] t = new int[n];
		Arrays.fill(t, -1);
		boolean[] taken = new boolean[n];
		for (int i = 0; i < n; i++)
		{
			if (have[i] == want[i])
			{
				t[i] = i;
				taken[i] = true;
			}
		}
		// where each item sits: -2 nowhere, -1 more than one copy
		int[] pos = new int[n];
		Arrays.fill(pos, -2);
		for (int i = 0; i < n; i++)
		{
			pos[have[i]] = pos[have[i]] == -2 ? i : -1;
		}
		// 2-cycles: the copy in slot i goes to slot j when j holds the item slot i wants
		for (int i = 0; i < n; i++)
		{
			if (t[i] >= 0)
			{
				continue;
			}
			int j = pos[want[i]];
			if (j >= 0 && !taken[j] && want[j] == have[i])
			{
				t[i] = j;
				taken[j] = true;
			}
		}
		int[][] slots = slotsById(want);
		int[] ptr = new int[n];
		for (int i = 0; i < n; i++)
		{
			if (t[i] < 0)
			{
				int[] list = slots[have[i]];
				while (taken[list[ptr[have[i]]]])
				{
					ptr[have[i]]++;
				}
				t[i] = list[ptr[have[i]]];
				taken[t[i]] = true;
			}
		}
		return t;
	}

	/** Planned slot for each current slot (dense ids), copies of one item matched in order (keeps the most in order). */
	static int[] orderTargets(int[] have, int[] want)
	{
		int[][] slots = slotsById(want);
		int[] ptr = new int[want.length];
		int[] t = new int[have.length];
		for (int i = 0; i < have.length; i++)
		{
			t[i] = slots[have[i]][ptr[have[i]]++];
		}
		return t;
	}

	/** For each dense id, the planned slots holding it, in order. */
	private static int[][] slotsById(int[] want)
	{
		int n = want.length;
		int[] count = new int[n];
		for (int id : want)
		{
			count[id]++;
		}
		int[][] slots = new int[n][];
		for (int id = 0; id < n; id++)
		{
			slots[id] = new int[count[id]];
		}
		int[] fill = new int[n];
		for (int i = 0; i < n; i++)
		{
			slots[want[i]][fill[want[i]]++] = i;
		}
		return slots;
	}

	/** The two tabs with item ids renumbered 0, 1, 2... (in order of first planned slot), so lookups are arrays. */
	static int[][] dense(int[] have, int[] want)
	{
		Map<Integer, Integer> index = new HashMap<>();
		int[] w = new int[want.length];
		for (int i = 0; i < want.length; i++)
		{
			Integer k = index.get(want[i]);
			if (k == null)
			{
				k = index.size();
				index.put(want[i], k);
			}
			w[i] = k;
		}
		int[] h = new int[have.length];
		for (int i = 0; i < have.length; i++)
		{
			h[i] = index.get(have[i]);
		}
		return new int[][]{h, w};
	}

	/** Length of the longest strictly increasing subsequence. */
	static int lis(int[] t)
	{
		int[] tails = new int[t.length];
		int len = 0;
		for (int x : t)
		{
			int i = Arrays.binarySearch(tails, 0, len, x);
			if (i < 0)
			{
				i = -i - 1;
			}
			tails[i] = x;
			if (i == len)
			{
				len++;
			}
		}
		return len;
	}

	/** Positions that are part of one longest increasing run of planned slots (the items that never move). */
	static boolean[] anchors(int[] t)
	{
		int n = t.length;
		int[] tailIdx = new int[n];
		int[] prev = new int[n];
		int len = 0;
		for (int i = 0; i < n; i++)
		{
			int lo = 0;
			int hi = len;
			while (lo < hi)
			{
				int mid = (lo + hi) >>> 1;
				if (t[tailIdx[mid]] < t[i])
				{
					lo = mid + 1;
				}
				else
				{
					hi = mid;
				}
			}
			prev[i] = lo > 0 ? tailIdx[lo - 1] : -1;
			tailIdx[lo] = i;
			if (lo == len)
			{
				len++;
			}
		}
		boolean[] in = new boolean[n];
		for (int i = len > 0 ? tailIdx[len - 1] : -1; i >= 0; i = prev[i])
		{
			in[i] = true;
		}
		return in;
	}

	/**
	 * For a tab holding its planned items plus spare copies of {@code spareId} (bank fillers): the spare copy to
	 * take out first, one that isn't part of the longest run already in planned order (taking it out shifts
	 * the rest, but in insert mode that only helps). The last such copy, so less shifts. -1 when none is spare.
	 */
	static int spareToRemove(int[] have, int[] want, int spareId)
	{
		int n = have.length;
		int m = want.length;
		// longest common subsequence: the items that can stay where they are, relative to each other
		int[][] dp = new int[n + 1][m + 1];
		for (int i = n - 1; i >= 0; i--)
		{
			for (int j = m - 1; j >= 0; j--)
			{
				dp[i][j] = have[i] == want[j] ? dp[i + 1][j + 1] + 1 : Math.max(dp[i + 1][j], dp[i][j + 1]);
			}
		}
		boolean[] kept = new boolean[n];
		for (int i = 0, j = 0; i < n && j < m; )
		{
			if (have[i] == want[j] && dp[i][j] == dp[i + 1][j + 1] + 1)
			{
				kept[i] = true;
				i++;
				j++;
			}
			else if (dp[i + 1][j] >= dp[i][j + 1])
			{
				i++;
			}
			else
			{
				j++;
			}
		}
		for (int i = n - 1; i >= 0; i--)
		{
			if (have[i] == spareId && !kept[i])
			{
				return i;
			}
		}
		return -1;
	}

	/** True when {@code have} is {@code want} plus some extra copies of {@code spareId}, in any order. */
	static boolean sameItemsPlusSpare(int[] have, int[] want, int spareId)
	{
		if (have.length <= want.length)
		{
			return false;
		}
		Map<Integer, Integer> count = new HashMap<>();
		for (int id : have)
		{
			count.merge(id, 1, Integer::sum);
		}
		for (int id : want)
		{
			if (count.merge(id, -1, Integer::sum) < 0)
			{
				return false;
			}
		}
		for (Map.Entry<Integer, Integer> e : count.entrySet())
		{
			if (e.getValue() != 0 && e.getKey() != spareId)
			{
				return false;
			}
		}
		return true;
	}

	static List<Move> candidates(int[] have, int[] want, boolean allowInsert)
	{
		int n = have.length;
		List<Move> out = new ArrayList<>();
		int[] t = swapTargets(have, want);
		int[] inverse = new int[n];
		for (int i = 0; i < n; i++)
		{
			inverse[t[i]] = i;
		}
		int tried = 0;
		for (int i = 0; i < n && tried < WINDOW; i++)
		{
			if (have[i] == want[i])
			{
				continue;
			}
			tried++;
			// bring in what belongs here: the copy the matching picked, and the nearest other copy below
			int src = inverse[i];
			out.add(new Move(src, i, false));
			if (allowInsert)
			{
				out.add(new Move(src, i, true));
				// send the item sitting here to its planned slot
				out.add(new Move(i, Math.min(n - 1, t[i]), true));
			}
			for (int j = i + 1; j < n; j++)
			{
				if (j != src && have[j] == want[i] && want[j] != have[j])
				{
					out.add(new Move(j, i, false));
					if (allowInsert)
					{
						out.add(new Move(j, i, true));
					}
					break;
				}
			}
		}
		if (allowInsert)
		{
			// inserts that keep the longest ordered run and add one item to it, so insert-only always progresses
			int[] o = orderTargets(have, want);
			boolean[] in = anchors(o);
			int added = 0;
			for (int j = 0; j < n && added < WINDOW; j++)
			{
				if (in[j])
				{
					continue;
				}
				// right after the anchor with the largest planned slot below this item's
				int anchor = -1;
				for (int a = 0; a < n; a++)
				{
					if (in[a] && o[a] < o[j] && (anchor < 0 || o[a] > o[anchor]))
					{
						anchor = a;
					}
				}
				int dst = anchor < 0 ? 0 : anchor < j ? anchor + 1 : anchor;
				if (dst != j)
				{
					out.add(new Move(j, dst, true));
					added++;
				}
			}
		}
		return out;
	}

	static int[] swapped(int[] a, int i, int j)
	{
		int[] c = a.clone();
		c[i] = a[j];
		c[j] = a[i];
		return c;
	}

	static int[] inserted(int[] a, int src, int dst)
	{
		int[] c = a.clone();
		int id = c[src];
		if (src < dst)
		{
			System.arraycopy(c, src + 1, c, src, dst - src);
		}
		else
		{
			System.arraycopy(c, dst, c, dst + 1, src - dst);
		}
		c[dst] = id;
		return c;
	}
}
