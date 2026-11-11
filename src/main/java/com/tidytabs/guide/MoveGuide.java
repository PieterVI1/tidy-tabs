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
 * so there's little switching between tabs); then each tab is put in order slot by slot, using the
 * bank's default "swap" rearrange mode: every swap puts one more slot in its final place without
 * shifting the rest of the grid.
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
		if (sortIntoTabsFirst)
		{
			GuideStep reorder = reorderTabs(bank, plan);
			if (reorder != null)
			{
				return reorder;
			}
			GuideStep sort = sortIntoTabs(bank, plan, fillerId);
			if (sort != null)
			{
				return sort;
			}
		}
		return slotBySlot(bank, plan, fillerId, swapMode, insertGain);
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
		Map<Integer, Integer> destTab = new HashMap<>();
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
		// source tabs in bank order, the untabbed items last
		for (int src = 1; src <= tabCount + 1; src++)
		{
			int tab = src > tabCount ? BankSnapshot.MAIN_TAB : src;
			int start = bank.tabStart(tab);
			int size = bank.tabSize(tab);
			int best = -1;
			int bestDest = 0;
			long bestKey = Long.MAX_VALUE;
			// in a tab that's mostly sorted, taking an item out shifts everything after it: only do that
			// behind the last slot that's already right, otherwise sorting the tab swaps it to the end first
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
				if (messy)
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
					// surplus fillers go to the first tab short of fillers (or out of a managed tab)
					if (surplusFillers <= 0)
					{
						continue;
					}
					dest = -1;
					for (Map.Entry<Integer, Integer> e : fillerDeficit.entrySet())
					{
						if (e.getKey() != tab && e.getValue() > 0)
						{
							dest = e.getKey();
							break;
						}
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
					key = i; // top to bottom, left to right: the least mouse travel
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
				}
			}
			if (best >= 0)
			{
				int total = plan.getTabs().stream().mapToInt(t -> t.getCells().size()).sum();
				int done = Math.max(0, total - countMisplaced(bank, plan, fillerId));
				return base(GuideStep.Type.DRAG_TO_TAB, done, total)
					.itemId(bank.idAt(best)).sourceIndex(best).targetTab(bestDest).targetIndex(-1).build();
			}
		}
		return null;
	}

	private static GuideStep slotBySlot(BankSnapshot bank, Plan plan, int fillerId, boolean swapMode, int insertGain)
	{
		int total = 0;
		int plannedFillers = 0;
		for (TabLayout t : plan.getTabs())
		{
			total += t.getCells().size();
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
			List<Integer> cells = layout.getCells();
			int tabCount = bank.tabCount();
			boolean exists = tab <= tabCount;
			if (!exists && tab > tabCount + 1)
			{
				return base(GuideStep.Type.CREATE_TABS, done, total).targetTab(tab).build();
			}
			int start = exists ? bank.tabStart(tab) : -1;
			int size = exists ? bank.tabSize(tab) : 0;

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
					src = bank.indexOf(want);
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
		if (tab <= bank.tabCount())
		{
			int start = bank.tabStart(tab);
			for (int i = start + pos + 1; i < start + bank.tabSize(tab); i++)
			{
				if (bank.idAt(i) == fillerId)
				{
					return i;
				}
			}
		}
		// main tab: only fillers after the slot being filled (the first loop already looked there)
		int mainStart = tab == BankSnapshot.MAIN_TAB ? bank.size() : bank.tabStart(BankSnapshot.MAIN_TAB);
		for (int i = bank.size() - 1; i >= mainStart; i--)
		{
			if (bank.idAt(i) == fillerId)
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
		return -1;
	}
}
