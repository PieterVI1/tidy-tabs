package com.tidytabs.guide;

import com.tidytabs.layout.LayoutEngine.Plan;
import com.tidytabs.layout.TabLayout;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Works out the single next move that brings the real bank closer to the plan. Re-run after
 * every bank change. First every item goes into its planned tab (one source tab after the other,
 * so there's little switching between tabs); then each tab is put in order. A tab that holds exactly its
 * planned items is sorted by {@link TabSorter}, which mixes swaps (scattered items) and inserts (runs that
 * are a slot or more off); otherwise slot by slot.
 *
 * <p>With insert mode allowed, items for one tab are sent there in planned order, so they land behind each
 * other already in order, and items may leave the middle of a sorted tab (the shift is free with inserts).
 */
public final class MoveGuide
{
	private MoveGuide()
	{
	}

	/** Slots an insert has to put right on top of what a swap would before the guide asks to switch to insert mode. */
	public static final int INSERT_SWITCH_GAIN = 2;

	/** Swaps only. */
	public static GuideStep next(BankSnapshot bank, Plan plan, int fillerId, boolean swapMode)
	{
		return next(bank, plan, fillerId, swapMode, false);
	}

	public static GuideStep next(BankSnapshot bank, Plan plan, int fillerId, boolean swapMode, boolean useInsert)
	{
		return next(bank, plan, fillerId, swapMode, true, useInsert ? INSERT_SWITCH_GAIN : 0);
	}

	/**
	 * @param swapMode          whether the bank is in swap mode now (else insert mode)
	 * @param sortIntoTabsFirst first get every item into its planned tab (one tab you're looking at
	 *                          after the other), then put each tab in order; otherwise slot by slot
	 * @param insertGain        0: swaps only. Otherwise in-tab drags use insert mode when that puts more
	 *                          slots right than a swap: at least this many more to switch to insert mode,
	 *                          and back to swap mode as soon as an insert isn't at least as good
	 */
	public static GuideStep next(BankSnapshot bank, Plan plan, int fillerId, boolean swapMode, boolean sortIntoTabsFirst,
		int insertGain)
	{
		return next(bank, plan, fillerId, swapMode, sortIntoTabsFirst, insertGain, ALL_TABS);
	}

	/** {@code onlyTab} value for guiding the whole bank. */
	public static final int ALL_TABS = -1;

	/**
	 * @param onlyTab a planned tab number to guide just that tab (items and fillers into and out of it, then
	 *                its order; whole tabs are never moved), or {@link #ALL_TABS}
	 */
	public static GuideStep next(BankSnapshot bank, Plan plan, int fillerId, boolean swapMode, boolean sortIntoTabsFirst,
		int insertGain, int onlyTab)
	{
		return next(bank, plan, fillerId, swapMode, sortIntoTabsFirst, insertGain, onlyTab, -1);
	}

	/**
	 * @param viewTab the bank tab the player has open (1-9, 0 = the main view), -1 when unknown: while moving
	 *                items to their tabs, the guide stays there as long as that tab has something useful to move
	 */
	public static GuideStep next(BankSnapshot bank, Plan plan, int fillerId, boolean swapMode, boolean sortIntoTabsFirst,
		int insertGain, int onlyTab, int viewTab)
	{
		if (onlyTab != ALL_TABS && plan.tab(onlyTab) == null)
		{
			onlyTab = ALL_TABS;
		}
		if (sortIntoTabsFirst)
		{
			if (onlyTab == ALL_TABS)
			{
				GuideStep reorder = reorderTabs(bank, plan);
				if (reorder != null)
				{
					return reorder;
				}
			}
			GuideStep sort = sortIntoTabs(bank, plan, fillerId, onlyTab, insertGain > 0, viewTab, swapMode);
			if (sort != null)
			{
				return sort;
			}
		}
		return slotBySlot(bank, plan, fillerId, swapMode, insertGain, onlyTab);
	}

	/** The plan cut down to one tab (for progress counts), or the plan itself for {@link #ALL_TABS}. */
	static Plan scoped(Plan plan, int onlyTab)
	{
		if (onlyTab == ALL_TABS)
		{
			return plan;
		}
		return new Plan(java.util.Collections.singletonList(plan.tab(onlyTab)), plan.getTabOfItem(), plan.getReasons(),
			plan.getDebug());
	}

	/** A tab drag only pays off when it saves more item drags than this. */
	static final int TAB_MOVE_COST = 5;

	/**
	 * Phase 0: when a current tab already holds much of what another planned tab needs (your skilling
	 * items in tab 7 while the plan has them in tab 4), moving the whole tab beats dragging each item.
	 * Picks the order of the planned tabs that keeps the most items in their tab, each moved tab costing
	 * {@link #TAB_MOVE_COST}, and returns the first tab move towards it (null when the order is fine).
	 * Re-run after every move, so it works whether the game swaps or inserts the dragged tab.
	 */
	static GuideStep reorderTabs(BankSnapshot bank, Plan plan)
	{
		int tabCount = bank.tabCount();
		List<Integer> positions = new java.util.ArrayList<>();
		for (TabLayout t : plan.getTabs())
		{
			if (t.getTab() >= 1 && t.getTab() <= tabCount)
			{
				positions.add(t.getTab());
			}
		}
		int m = positions.size();
		if (m < 2)
		{
			return null;
		}
		Map<Integer, Integer> plannedTab = new HashMap<>();
		for (TabLayout t : plan.getTabs())
		{
			for (int id : t.getCells())
			{
				if (id != TabLayout.FILLER)
				{
					plannedTab.putIfAbsent(id, t.getTab());
				}
			}
		}
		// gain[c][p]: items in current tab positions[c] that the plan puts in tab positions[p]
		int[][] gain = new int[m][m];
		for (int c = 0; c < m; c++)
		{
			int tab = positions.get(c);
			int s = bank.tabStart(tab);
			for (int i = s; i < s + bank.tabSize(tab); i++)
			{
				int p = positions.indexOf(plannedTab.getOrDefault(bank.idAt(i), -1));
				if (p >= 0)
				{
					gain[c][p]++;
				}
			}
			for (int p = 0; p < m; p++)
			{
				if (p != c)
				{
					gain[c][p] -= TAB_MOVE_COST;
				}
			}
		}
		// best assignment of current tabs to positions: dp over the set of current tabs used so far
		int full = (1 << m) - 1;
		int[] best = new int[1 << m];
		int[] choice = new int[1 << m];
		java.util.Arrays.fill(best, Integer.MIN_VALUE);
		best[0] = 0;
		for (int mask = 0; mask < full; mask++)
		{
			if (best[mask] == Integer.MIN_VALUE)
			{
				continue;
			}
			int p = Integer.bitCount(mask);
			for (int c = 0; c < m; c++)
			{
				if ((mask & 1 << c) == 0)
				{
					int next = mask | 1 << c;
					int v = best[mask] + gain[c][p];
					// ties keep the tab where it is
					if (v > best[next] || v == best[next] && c == p)
					{
						best[next] = v;
						choice[next] = c;
					}
				}
			}
		}
		int[] assigned = new int[m];
		for (int mask = full, p = m - 1; p >= 0; p--)
		{
			assigned[p] = choice[mask];
			mask &= ~(1 << choice[mask]);
		}
		for (int p = 0; p < m; p++)
		{
			if (assigned[p] != p)
			{
				int total = plan.getTabs().stream().mapToInt(t -> t.getCells().size()).sum();
				return base(GuideStep.Type.REORDER_TAB, 0, total)
					.sourceTab(positions.get(assigned[p])).targetTab(positions.get(p)).build();
			}
		}
		return null;
	}

	/**
	 * Phase 1: an item (or filler) that sits in the wrong tab goes onto its planned tab's button.
	 * Works through the bank one source tab at a time, so the player stays in one tab until it only
	 * holds what belongs there. Within a tab, items go top to bottom, left to right, for the least mouse travel.
	 * Returns null when every item is in its tab.
	 */
	static GuideStep sortIntoTabs(BankSnapshot bank, Plan plan, int fillerId)
	{
		return sortIntoTabs(bank, plan, fillerId, ALL_TABS, false, -1, true);
	}

	/** Rows apart (in the main view) an item may be dragged straight into another tab: no scrolling while holding it. */
	static final int NEAR_ROWS = 5;

	/** The row an item shows on in the bank's main view, where every tab starts on a new row. */
	public static int displayRow(BankSnapshot bank, int index)
	{
		int row = 0;
		int tab = bank.tabOf(index);
		for (int t = 1; t <= bank.tabCount() && (tab == BankSnapshot.MAIN_TAB || t < tab); t++)
		{
			row += (bank.tabSize(t) + 7) / 8;
		}
		return row + (index - bank.tabStart(tab)) / 8;
	}

	/**
	 * Where to drop an item (from another tab, in the main view, Insert mode) so it lands in order with the items
	 * of its planned tab that stay put: right behind the one planned closest before it. The container index of the
	 * item to drop it onto, or -1 when that's the end of the tab (a drop on the tab button does it) or can't be done.
	 */
	static int crossInsertTarget(BankSnapshot bank, TabLayout layout, int fillerId, int threshold, int src, int slot)
	{
		int tab = layout.getTab();
		if (tab > bank.tabCount())
		{
			return -1;
		}
		int start = bank.tabStart(tab);
		int size = bank.tabSize(tab);
		int[] kept = keptSlots(bank, layout, fillerId, threshold);
		int after = -1; // tab position of the kept item planned closest before the item
		for (int p = 0; p < size; p++)
		{
			if (kept[p] >= 0 && kept[p] < slot)
			{
				after = p;
			}
		}
		if (after == size - 1)
		{
			return -1; // the end of the tab
		}
		if (after < 0)
		{
			// in front of the tab: only from below (from above it would land behind the first item)
			return src > start ? start : -1;
		}
		// the dragged item takes the slot it's dropped on, the items in between shift towards where it came from
		return src < start + after ? start + after : start + after + 1;
	}

	/**
	 * Per position in the tab: the planned slot of the item there if it stays put (part of the longest run of
	 * items in planned order that ends before {@code threshold}), else -1.
	 */
	static int[] keptSlots(BankSnapshot bank, TabLayout layout, int fillerId, int threshold)
	{
		int tab = layout.getTab();
		int start = bank.tabStart(tab);
		int n = bank.tabSize(tab);
		int m = Math.min(threshold, layout.getCells().size());
		int[] want = new int[m];
		for (int j = 0; j < m; j++)
		{
			int c = layout.getCells().get(j);
			want[j] = c == TabLayout.FILLER ? fillerId : c;
		}
		int[][] dp = new int[n + 1][m + 1];
		for (int a = n - 1; a >= 0; a--)
		{
			for (int j = m - 1; j >= 0; j--)
			{
				dp[a][j] = bank.idAt(start + a) == want[j] ? dp[a + 1][j + 1] + 1 : Math.max(dp[a + 1][j], dp[a][j + 1]);
			}
		}
		int[] kept = new int[n];
		java.util.Arrays.fill(kept, -1);
		for (int a = 0, j = 0; a < n && j < m; )
		{
			if (bank.idAt(start + a) == want[j] && dp[a][j] == dp[a + 1][j + 1] + 1)
			{
				kept[a] = j;
				a++;
				j++;
			}
			else if (dp[a + 1][j] >= dp[a][j + 1])
			{
				a++;
			}
			else
			{
				j++;
			}
		}
		return kept;
	}

	static GuideStep sortIntoTabs(BankSnapshot bank, Plan plan, int fillerId, int onlyTab, boolean inserts, int viewTab,
		boolean swapMode)
	{
		Map<Integer, Integer> destTab = new HashMap<>();
		Map<Integer, Integer> destSlot = new HashMap<>();
		Map<Integer, Integer> fillerDeficit = new TreeMap<>();
		Set<Integer> managed = new HashSet<>();
		for (TabLayout t : plan.getTabs())
		{
			managed.add(t.getTab());
			List<Integer> cells = t.getCells();
			for (int i = 0; i < cells.size(); i++)
			{
				if (cells.get(i) != TabLayout.FILLER)
				{
					destTab.putIfAbsent(cells.get(i), t.getTab());
					destSlot.putIfAbsent(cells.get(i), i);
				}
			}
			int have = 0;
			if (t.getTab() <= bank.tabCount())
			{
				int s = bank.tabStart(t.getTab());
				for (int i = s; i < s + bank.tabSize(t.getTab()); i++)
				{
					have += bank.idAt(i) == fillerId ? 1 : 0;
				}
			}
			fillerDeficit.put(t.getTab(), t.fillerCount() - have);
		}

		int tabCount = bank.tabCount();
		// with inserts: per planned tab, the first planned slot from which arrivals can land in place (dropped in
		// planned order behind the items already there); those wait their turn, the others need an insert anyway
		Map<Integer, Integer> freeFrom = new HashMap<>();
		Map<Integer, Integer> nextFree = new HashMap<>();
		// tabs that may get a filler now: their next free arrival is a filler slot, or they're short of more
		// fillers than their free slots take (those extra ones need an insert anyway)
		Set<Integer> fillerWelcome = new HashSet<>();
		if (inserts)
		{
			int spareFillers = bank.count(fillerId);
			for (TabLayout t : plan.getTabs())
			{
				spareFillers -= t.fillerCount();
			}
			for (TabLayout t : plan.getTabs())
			{
				int from = landingThreshold(bank, t, fillerId);
				freeFrom.put(t.getTab(), from);
				List<Integer> cells = t.getCells();
				int deficit = fillerDeficit.getOrDefault(t.getTab(), 0);
				int freeFillerSlots = 0;
				for (int i = from; i < cells.size(); i++)
				{
					freeFillerSlots += cells.get(i) == TabLayout.FILLER ? 1 : 0;
				}
				// fillers only join the queue when the bank has enough of them, else the queue would wait forever
				int queuedFillers = spareFillers >= 0 ? Math.max(0, Math.min(deficit, freeFillerSlots)) : 0;
				if (deficit > queuedFillers)
				{
					fillerWelcome.add(t.getTab());
				}
				int fillersSeen = 0;
				for (int i = from; i < cells.size(); i++)
				{
					int id = cells.get(i);
					if (id == TabLayout.FILLER)
					{
						if (fillersSeen++ < queuedFillers)
						{
							nextFree.put(t.getTab(), i);
							fillerWelcome.add(t.getTab());
							break;
						}
					}
					else if (bank.indexOf(id) >= 0 && !inTab(bank, id, t.getTab()))
					{
						nextFree.put(t.getTab(), i);
						break;
					}
				}
			}
		}
		// source tabs in bank order, the untabbed items last
		boolean viewFirst = viewTab >= 1 && viewTab <= tabCount;
		for (int src = viewFirst ? 0 : 1; src <= tabCount + 1; src++)
		{
			if (viewFirst && src == viewTab)
			{
				continue; // already tried first
			}
			int tab = src == 0 ? viewTab : src > tabCount ? BankSnapshot.MAIN_TAB : src;
			int start = bank.tabStart(tab);
			int size = bank.tabSize(tab);
			int best = -1;
			int bestDest = 0;
			int bestCross = -1;
			long bestKey = Long.MAX_VALUE;
			// swaps only: in a tab that's mostly sorted, taking an item out shifts everything after it, so only do
			// that behind the last slot that's already right (sorting the tab swaps it to the end first). With
			// inserts the shift costs nothing: the items keep their order and one insert closes the gap.
			int lastCorrect = -1;
			boolean messy = false;
			TabLayout layout = tab == BankSnapshot.MAIN_TAB && !managed.contains(tab) ? null : plan.tab(tab);
			if (layout != null)
			{
				List<Integer> cells = layout.getCells();
				int correct = 0;
				for (int i = 0; i < Math.min(size, cells.size()); i++)
				{
					int want = cells.get(i);
					int have = bank.idAt(start + i);
					if (want == TabLayout.FILLER ? have == fillerId : have == want)
					{
						lastCorrect = start + i;
						correct++;
					}
				}
				messy = correct * 2 < cells.size();
				if (messy || inserts)
				{
					lastCorrect = -1; // a messy tab: just empty it out, it gets sorted afterwards anyway
				}
			}
			int surplusFillers = -fillerDeficit.getOrDefault(tab, managed.contains(tab) ? 0 : Integer.MIN_VALUE / 2);
			for (int i = start; i < start + size; i++)
			{
				int id = bank.idAt(i);
				int dest;
				long key;
				if (id == fillerId)
				{
					// surplus fillers go to the first tab short of fillers (or out of a managed tab), but
					// never one that already sits on a planned filler slot: it would only come back later
					if (surplusFillers <= 0 || fillerInPlace(bank, plan, i, fillerId))
					{
						continue;
					}
					dest = -1;
					for (Map.Entry<Integer, Integer> e : fillerDeficit.entrySet())
					{
						if (e.getKey() != tab && e.getValue() > 0
							&& (onlyTab == ALL_TABS || tab == onlyTab || e.getKey() == onlyTab)
							&& (!inserts || fillerWelcome.contains(e.getKey())))
						{
							dest = e.getKey();
							break;
						}
					}
					if (onlyTab != ALL_TABS && tab != onlyTab && dest < 0)
					{
						continue; // guiding one tab: other tabs only give it the fillers it's short of
					}
					if (dest < 0 || managed.contains(tab) && tab != BankSnapshot.MAIN_TAB && !messy)
					{
						// a filler too many in a sorted tab stays: taking it out of the middle would shift
						// everything after it; sorting the tab later swaps it to the end or uses it
						continue;
					}
					key = i;
				}
				else
				{
					Integer planned = destTab.get(id);
					if (planned == null)
					{
						// unplanned: only cleared out of tabs we manage
						if (tab == BankSnapshot.MAIN_TAB || !managed.contains(tab))
						{
							continue;
						}
						dest = BankSnapshot.MAIN_TAB;
					}
					else
					{
						dest = planned;
					}
					if (dest == tab)
					{
						continue;
					}
					if (onlyTab != ALL_TABS && tab != onlyTab && dest != onlyTab)
					{
						continue; // guiding one tab: only what goes into it or comes out of it
					}
					key = i; // top to bottom, left to right: the least mouse travel
					if (inserts && dest != BankSnapshot.MAIN_TAB)
					{
						int slot = destSlot.getOrDefault(id, 0);
						int from = freeFrom.getOrDefault(dest, Integer.MAX_VALUE);
						if (slot >= from && slot != nextFree.getOrDefault(dest, -1))
						{
							continue; // it can land in place, but only after the free arrivals planned before it
						}
						if (viewTab != BankSnapshot.MAIN_TAB)
						{
							// a tab view: items for one tab arrive in planned order, so they land behind each other
							key = (long) dest * 100_000 + slot * 1000L + i;
						}
						if (slot < from && plan.tab(dest) != null)
						{
							// it needs an insert anyway: straight into place from the main view when that's close by
							int dst = crossInsertTarget(bank, plan.tab(dest), fillerId, from, i, slot);
							if (dst >= 0 && Math.abs(displayRow(bank, dst) - displayRow(bank, i)) <= NEAR_ROWS)
							{
								if (tab != BankSnapshot.MAIN_TAB && size == 1)
								{
									continue;
								}
								if (key < bestKey)
								{
									bestKey = key;
									best = i;
									bestDest = dest;
									bestCross = dst;
								}
								continue;
							}
						}
					}
				}
				if (dest != BankSnapshot.MAIN_TAB && dest > tabCount + 1)
				{
					continue; // tabs are created in order: the tabs before it come first
				}
				if (i < lastCorrect)
				{
					continue;
				}
				if (tab != BankSnapshot.MAIN_TAB && size == 1)
				{
					continue; // taking the last item out would delete the tab and renumber the others
				}
				if (key < bestKey)
				{
					bestKey = key;
					best = i;
					bestDest = dest;
					bestCross = -1;
				}
			}
			if (best >= 0)
			{
				Plan counted = scoped(plan, onlyTab);
				int total = counted.getTabs().stream().mapToInt(t -> t.getCells().size()).sum();
				int done = Math.max(0, total - countMisplaced(bank, counted, fillerId));
				if (bestCross >= 0)
				{
					if (swapMode)
					{
						return base(GuideStep.Type.SET_INSERT_MODE, done, total).build();
					}
					return base(GuideStep.Type.DRAG_IN_TAB, done, total).insert(true).itemId(bank.idAt(best))
						.sourceIndex(best).targetTab(bestDest).targetIndex(bestCross).build();
				}
				return base(GuideStep.Type.DRAG_TO_TAB, done, total)
					.itemId(bank.idAt(best)).sourceIndex(best).targetTab(bestDest).targetIndex(-1).build();
			}
		}
		return null;
	}

	private static boolean inTab(BankSnapshot bank, int id, int tab)
	{
		if (tab > bank.tabCount() && tab != BankSnapshot.MAIN_TAB)
		{
			return false;
		}
		int s = bank.tabStart(tab);
		for (int i = s; i < s + bank.tabSize(tab); i++)
		{
			if (bank.idAt(i) == id)
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * The planned slot from which items arriving in this tab can be dropped in place. An insert-only sort keeps
	 * the longest run of the items already there that is in planned order and ends before slot {@code j}, and moves
	 * every arrival planned before {@code j}; arrivals from {@code j} on just get dropped in order. Picks the
	 * {@code j} with the fewest moves (the latest one on a tie).
	 */
	static int landingThreshold(BankSnapshot bank, TabLayout layout, int fillerId)
	{
		int tab = layout.getTab();
		List<Integer> cells = layout.getCells();
		int m = cells.size();
		int[] want = new int[m];
		Set<Integer> wanted = new HashSet<>();
		for (int i = 0; i < m; i++)
		{
			want[i] = cells.get(i) == TabLayout.FILLER ? fillerId : cells.get(i);
			wanted.add(want[i]);
		}
		List<Integer> here = new java.util.ArrayList<>();
		Set<Integer> present = new HashSet<>();
		if (tab <= bank.tabCount() || tab == BankSnapshot.MAIN_TAB)
		{
			int s = bank.tabStart(tab);
			for (int i = s; i < s + bank.tabSize(tab); i++)
			{
				if (wanted.contains(bank.idAt(i)))
				{
					here.add(bank.idAt(i));
					present.add(bank.idAt(i));
				}
			}
		}
		int n = here.size();
		int[] prev = new int[m + 1];
		int[] cur = new int[m + 1];
		// lcs[j] = longest run of the items here matching want[0..j) in order, row by row
		for (int a = 1; a <= n; a++)
		{
			int id = here.get(a - 1);
			for (int j = 1; j <= m; j++)
			{
				cur[j] = id == want[j - 1] ? prev[j - 1] + 1 : Math.max(prev[j], cur[j - 1]);
			}
			int[] t = prev;
			prev = cur;
			cur = t;
		}
		int fillersHere = 0;
		for (int id : here)
		{
			fillersHere += id == fillerId ? 1 : 0;
		}
		int best = 0;
		int bestCost = Integer.MAX_VALUE;
		int arrivalsBefore = 0;
		int fillerSlots = 0;
		for (int j = 0; j <= m; j++)
		{
			if (j > 0 && (want[j - 1] == fillerId ? ++fillerSlots > fillersHere : !present.contains(want[j - 1])))
			{
				arrivalsBefore++; // planned here, not here yet (fillers beyond the ones the tab has count too)
			}
			int cost = n - prev[j] + arrivalsBefore;
			if (cost <= bestCost)
			{
				bestCost = cost;
				best = j;
			}
		}
		return best;
	}

	private static GuideStep slotBySlot(BankSnapshot bank, Plan plan, int fillerId, boolean swapMode, int insertGain,
		int onlyTab)
	{
		int total = 0;
		int plannedFillers = 0;
		for (TabLayout t : plan.getTabs())
		{
			if (onlyTab == ALL_TABS || t.getTab() == onlyTab)
			{
				total += t.getCells().size();
			}
			plannedFillers += t.fillerCount();
		}
		int done = 0;
		Set<Integer> managedTabs = new HashSet<>();
		for (TabLayout t : plan.getTabs())
		{
			managedTabs.add(t.getTab());
		}

		for (TabLayout layout : plan.getTabs())
		{
			int tab = layout.getTab();
			if (onlyTab != ALL_TABS && tab != onlyTab)
			{
				continue;
			}
			List<Integer> cells = layout.getCells();
			int tabCount = bank.tabCount();
			boolean exists = tab <= tabCount;
			if (!exists && tab > tabCount + 1)
			{
				return base(GuideStep.Type.CREATE_TABS, done, total).targetTab(tab).build();
			}
			int start = exists ? bank.tabStart(tab) : -1;
			int size = exists ? bank.tabSize(tab) : 0;

			if (exists)
			{
				// the tab holds exactly its planned items: let the sorter mix swaps and inserts
				int[] have = new int[size];
				int[] want = new int[cells.size()];
				for (int i = 0; i < size; i++)
				{
					have[i] = bank.idAt(start + i);
				}
				for (int i = 0; i < want.length; i++)
				{
					want[i] = cells.get(i) == TabLayout.FILLER ? fillerId : cells.get(i);
				}
				if (insertGain > 0 && tab != BankSnapshot.MAIN_TAB && TabSorter.sameItemsPlusSpare(have, want, fillerId))
				{
					// spare fillers out first, ones that don't sit in the ordered run (the old way swapped them to the end)
					int spare = TabSorter.spareToRemove(have, want, fillerId);
					if (spare >= 0)
					{
						int doneNow = Math.max(0, total - countMisplaced(bank, scoped(plan, onlyTab), fillerId));
						Integer dest = plan.getTabOfItem().get(fillerId);
						return base(GuideStep.Type.DRAG_TO_TAB, doneNow, total).itemId(fillerId).sourceIndex(start + spare)
							.targetTab(dest == null || dest == tab ? BankSnapshot.MAIN_TAB : dest).targetIndex(-1).build();
					}
				}
				if (!java.util.Arrays.equals(have, want) && TabSorter.sameItems(have, want))
				{
					TabSorter.Move m = TabSorter.next(have, want, swapMode, insertGain > 0);
					if (m != null)
					{
						int doneNow = Math.max(0, total - countMisplaced(bank, scoped(plan, onlyTab), fillerId));
						if (m.insert == swapMode)
						{
							return base(m.insert ? GuideStep.Type.SET_INSERT_MODE : GuideStep.Type.SET_SWAP_MODE, doneNow, total).build();
						}
						return base(GuideStep.Type.DRAG_IN_TAB, doneNow, total).insert(m.insert)
							.itemId(have[m.src]).sourceIndex(start + m.src).targetTab(tab).targetIndex(start + m.dst).build();
					}
				}
			}

			for (int i = 0; i < cells.size(); i++)
			{
				int want = cells.get(i);
				int have = i < size ? bank.idAt(start + i) : Integer.MIN_VALUE;
				boolean ok = want == TabLayout.FILLER ? have == fillerId : have == want;
				if (ok)
				{
					done++;
					continue;
				}
				int src;
				if (want == TabLayout.FILLER)
				{
					src = findFiller(bank, plan, managedTabs, fillerId, tab, i);
					if (src < 0)
					{
						int missing = Math.max(1, plannedFillers - bank.count(fillerId));
						return base(GuideStep.Type.NEED_FILLERS, done, total).itemId(fillerId).fillersNeeded(missing).build();
					}
				}
				else
				{
					src = findItem(bank, plan, want, exists ? start + i : -1);
					if (src < 0)
					{
						// item left the bank since the plan was made; caller will re-plan
						continue;
					}
				}

				int id = bank.idAt(src);
				if (exists && bank.tabOf(src) == tab)
				{
					int dst = start + i;
					boolean insert = false;
					if (insertGain > 0)
					{
						// an insert shifts everything in between one slot: worth it when that shift puts
						// more slots right (a row that's one slot off) than the swap does
						int gain = countMisplaced(bank.swapped(src, dst), plan, fillerId)
							- countMisplaced(bank.inserted(src, dst), plan, fillerId);
						insert = swapMode ? gain >= insertGain : gain >= 0;
					}
					if (insert == swapMode)
					{
						return base(insert ? GuideStep.Type.SET_INSERT_MODE : GuideStep.Type.SET_SWAP_MODE, done, total).build();
					}
					return base(GuideStep.Type.DRAG_IN_TAB, done, total).insert(insert)
						.itemId(id).sourceIndex(src).targetTab(tab).targetIndex(dst).build();
				}
				// get it into the tab first (dropping on the tab button appends it); a follow-up swap moves it into place
				return base(GuideStep.Type.DRAG_TO_TAB, done, total)
					.itemId(id).sourceIndex(src).targetTab(tab).targetIndex(-1).build();
			}

			if (size > cells.size() && tab != BankSnapshot.MAIN_TAB)
			{
				// leftovers that belong elsewhere (the main tab may keep unplanned items after its layout)
				int src = start + cells.size();
				int id = bank.idAt(src);
				Integer dest = plan.getTabOfItem().get(id);
				int destTab = dest == null || dest == tab ? BankSnapshot.MAIN_TAB : dest;
				return base(GuideStep.Type.DRAG_TO_TAB, done, total)
					.itemId(id).sourceIndex(src).targetTab(destTab).targetIndex(-1).build();
			}
		}
		return base(GuideStep.Type.DONE, done, total).build();
	}

	/** Planned slots (items and fillers) that don't currently hold what the plan wants. */
	/** Per planned slot of this tab: does the bank already hold the planned item (or a filler) there? */
	public static boolean[] inPlace(BankSnapshot bank, TabLayout layout, int fillerId)
	{
		int tab = layout.getTab();
		boolean exists = tab <= bank.tabCount();
		int start = exists ? bank.tabStart(tab) : 0;
		int size = exists ? bank.tabSize(tab) : 0;
		List<Integer> cells = layout.getCells();
		boolean[] out = new boolean[cells.size()];
		for (int i = 0; i < cells.size() && i < size; i++)
		{
			int want = cells.get(i);
			int have = bank.idAt(start + i);
			out[i] = want == TabLayout.FILLER ? have == fillerId : have == want;
		}
		return out;
	}

	public static int countMisplaced(BankSnapshot bank, Plan plan, int fillerId)
	{
		int wrong = 0;
		for (TabLayout layout : plan.getTabs())
		{
			int tab = layout.getTab();
			boolean exists = tab <= bank.tabCount();
			int start = exists ? bank.tabStart(tab) : 0;
			int size = exists ? bank.tabSize(tab) : 0;
			List<Integer> cells = layout.getCells();
			for (int i = 0; i < cells.size(); i++)
			{
				int want = cells.get(i);
				int have = i < size ? bank.idAt(start + i) : Integer.MIN_VALUE;
				if (want == TabLayout.FILLER ? have != fillerId : have != want)
				{
					wrong++;
				}
			}
			if (tab != BankSnapshot.MAIN_TAB)
			{
				wrong += Math.max(0, size - cells.size());
			}
		}
		return wrong;
	}

	private static GuideStep.GuideStepBuilder base(GuideStep.Type type, int done, int total)
	{
		return GuideStep.builder().type(type).done(done).total(total).sourceIndex(-1).targetIndex(-1);
	}

	/**
	 * Picks a filler that can be moved without undoing finished work. Preference: later in the
	 * same tab, the main tab, unmanaged tabs, then misplaced fillers in managed tabs still to do.
	 */
	static int findFiller(BankSnapshot bank, Plan plan, Set<Integer> managedTabs, int fillerId, int tab, int pos)
	{
		// fillers that already sit on a planned filler slot are taken last: moving one only makes more work
		int inPlaceLater = -1;
		if (tab <= bank.tabCount())
		{
			int start = bank.tabStart(tab);
			for (int i = start + pos + 1; i < start + bank.tabSize(tab); i++)
			{
				if (bank.idAt(i) == fillerId)
				{
					if (!fillerInPlace(bank, plan, i, fillerId))
					{
						return i;
					}
					if (inPlaceLater < 0)
					{
						inPlaceLater = i;
					}
				}
			}
		}
		// main tab: only fillers after the slot being filled (the first loop already looked there)
		int mainStart = tab == BankSnapshot.MAIN_TAB ? bank.size() : bank.tabStart(BankSnapshot.MAIN_TAB);
		for (int i = bank.size() - 1; i >= mainStart; i--)
		{
			if (bank.idAt(i) == fillerId && !fillerInPlace(bank, plan, i, fillerId))
			{
				return i;
			}
		}
		for (int t = 1; t <= bank.tabCount(); t++)
		{
			if (t == tab || managedTabs.contains(t))
			{
				continue;
			}
			int s = bank.tabStart(t);
			for (int i = s + bank.tabSize(t) - 1; i >= s; i--)
			{
				if (bank.idAt(i) == fillerId)
				{
					return i;
				}
			}
		}
		for (TabLayout later : plan.getTabs())
		{
			int t = later.getTab();
			if (t <= tab || t > bank.tabCount())
			{
				continue;
			}
			int s = bank.tabStart(t);
			for (int p = bank.tabSize(t) - 1; p >= 0; p--)
			{
				boolean plannedFiller = p < later.getCells().size() && later.getCells().get(p) == TabLayout.FILLER;
				if (bank.idAt(s + p) == fillerId && !plannedFiller)
				{
					return s + p;
				}
			}
		}
		return inPlaceLater;
	}

	/**
	 * Where to take an item from for slot {@code dst}. Some items don't stack (two charged whistles share an id), so
	 * a copy that already sits on a slot planned for it stays put: later in the same tab first, then anywhere else.
	 */
	static int findItem(BankSnapshot bank, Plan plan, int id, int dst)
	{
		int dstTab = dst >= 0 ? bank.tabOf(dst) : -1;
		int other = -1;
		int fallback = -1;
		for (int i = 0; i < bank.size(); i++)
		{
			if (bank.idAt(i) != id || i == dst)
			{
				continue;
			}
			if (fallback < 0)
			{
				fallback = i;
			}
			if (itemInPlace(bank, plan, i))
			{
				continue;
			}
			if (dst >= 0 && i > dst && bank.tabOf(i) == dstTab)
			{
				return i;
			}
			if (other < 0)
			{
				other = i;
			}
		}
		return other >= 0 ? other : fallback;
	}

	/** True when the slot holds what the plan wants right there. */
	static boolean itemInPlace(BankSnapshot bank, Plan plan, int index)
	{
		int tab = bank.tabOf(index);
		TabLayout layout = plan.tab(tab);
		if (layout == null)
		{
			return false;
		}
		int pos = index - bank.tabStart(tab);
		return pos < layout.getCells().size() && layout.getCells().get(pos) == bank.idAt(index);
	}

	/** True when the slot holds a filler and the plan wants a filler right there. */
	static boolean fillerInPlace(BankSnapshot bank, Plan plan, int index, int fillerId)
	{
		if (bank.idAt(index) != fillerId)
		{
			return false;
		}
		int tab = bank.tabOf(index);
		TabLayout layout = plan.tab(tab);
		if (layout == null)
		{
			return false;
		}
		int pos = index - bank.tabStart(tab);
		return pos < layout.getCells().size() && layout.getCells().get(pos) == TabLayout.FILLER;
	}
}
