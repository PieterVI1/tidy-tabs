package com.tidytabs;

import com.tidytabs.data.ItemDatabase;
import com.tidytabs.guide.BankSnapshot;
import com.tidytabs.guide.GuideStep;
import com.tidytabs.guide.MoveGuide;
import com.tidytabs.layout.FillerMode;
import com.tidytabs.layout.LayoutEngine;
import com.tidytabs.layout.LayoutSettings;
import com.tidytabs.layout.TabLayout;
import com.tidytabs.model.ItemFacts;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/**
 * Counts how many drags the guide needs on the real bank dumps, in swap mode only versus swap mode
 * plus insert moves (picked whenever an insert puts more slots in place than the swap would).
 * Two scenarios: organising the bank as it is now, and adding one new item to an organised bank.
 * Run with {@code ./gradlew test --tests '*GuideSimulationTest*' -i}. Skipped without dumps.
 */
public class GuideSimulationTest
{
	static final int FILLER = RealBankTest.FILLER;
	static final int MAX_STEPS = 50_000;
	/** Whether dropping a tab button on another inserts it there (true) or swaps the two tabs. */
	static boolean tabsInsert;
	static StringBuilder trace;
	/** Extra slots an insert must put right before switching to insert mode. */
	static int insertGain = MoveGuide.INSERT_SWITCH_GAIN;

	/** A mutable bank: container order plus tab sizes, with the game's drag rules. */
	static final class Bank
	{
		final List<Integer> ids;
		final int[] tabSizes;

		Bank(List<Integer> ids, int[] tabSizes)
		{
			this.ids = new ArrayList<>(ids);
			this.tabSizes = Arrays.copyOf(tabSizes, BankSnapshot.MAX_TABS);
		}

		Bank copy()
		{
			return new Bank(ids, tabSizes);
		}

		BankSnapshot snap()
		{
			return new BankSnapshot(ids.stream().mapToInt(Integer::intValue).toArray(), tabSizes);
		}

		int tabOf(int index)
		{
			int start = 0;
			for (int t = 0; t < tabSizes.length; t++)
			{
				start += tabSizes[t];
				if (index < start)
				{
					return t + 1;
				}
			}
			return BankSnapshot.MAIN_TAB;
		}

		int remove(int index)
		{
			int tab = tabOf(index);
			int id = ids.remove(index);
			if (tab != BankSnapshot.MAIN_TAB && --tabSizes[tab - 1] == 0)
			{
				// an emptied tab disappears and the later ones move down
				for (int t = tab - 1; t < tabSizes.length - 1; t++)
				{
					tabSizes[t] = tabSizes[t + 1];
				}
				tabSizes[tabSizes.length - 1] = 0;
			}
			return id;
		}

		/** Dropping on a tab button: the item goes to the end of that tab (tab 0 = out of any tab). */
		void toTab(int src, int tab)
		{
			int id = remove(src);
			if (tab == BankSnapshot.MAIN_TAB)
			{
				ids.add(id);
				return;
			}
			int end = 0;
			for (int t = 0; t < tab; t++)
			{
				end += tabSizes[t];
			}
			ids.add(end, id);
			tabSizes[tab - 1]++;
		}

		void swap(int a, int b)
		{
			int t = ids.get(a);
			ids.set(a, ids.get(b));
			ids.set(b, t);
		}

		/** Insert mode, inside one tab: the item moves to {@code dst}, everything in between shifts one. */
		void insert(int src, int dst)
		{
			int id = ids.remove(src);
			ids.add(dst, id);
		}

		/** Main view, Insert mode: the item leaves its tab and lands at {@code dst} in another tab. */
		void crossInsert(int src, int dst, int destTab)
		{
			int from = tabOf(src);
			int id = ids.remove(src);
			ids.add(dst, id);
			if (from != BankSnapshot.MAIN_TAB)
			{
				tabSizes[from - 1]--;
			}
			if (destTab != BankSnapshot.MAIN_TAB)
			{
				tabSizes[destTab - 1]++;
			}
			if (tabOf(dst) != destTab)
			{
				throw new IllegalStateException("cross insert landed in tab " + tabOf(dst) + ", not " + destTab);
			}
		}
	}

	static final class Result
	{
		int drags;
		int swaps;
		int inserts;
		int toTab;
		int modeSwitches;
		int crossInserts;
		int tabSwitches;
		int tabMoves;
		int rowsTravelled;
		boolean finished;

		@Override
		public String toString()
		{
			return drags + " drags (" + tabMoves + " tab moves, " + toTab + " onto a tab, " + swaps + " swaps, " + inserts + " inserts" + (crossInserts > 0 ? ", " + crossInserts + " straight into another tab" : "")
				+ (modeSwitches > 0 ? ", " + modeSwitches + " mode switches" : "") + "), " + tabSwitches + " tab switches, " + rowsTravelled + " rows travelled" + (finished ? "" : " NOT FINISHED");
		}
	}

	static Result run(Bank bank, LayoutEngine.Plan plan, boolean useInsert)
	{
		return run(bank, plan, useInsert, true);
	}

	/** The player works in the bank's main view (all tabs at once): no tab switches, rows counted in that view. */
	static boolean mainView;

	static Result run(Bank bank, LayoutEngine.Plan plan, boolean useInsert, boolean sortFirst)
	{
		Result r = new Result();
		boolean insertMode = false;
		int lastView = mainView ? 0 : -1;
		int lastRow = -1;
		for (int n = 0; n < MAX_STEPS; n++)
		{
			BankSnapshot snap = bank.snap();
			GuideStep step = MoveGuide.next(snap, plan, FILLER, !insertMode, sortFirst, useInsert ? insertGain : 0, MoveGuide.ALL_TABS, lastView);
			// the tab the player has to look at for this drag (the item's tab, or where it's swapped)
			int view = mainView ? 0 : step.getType() == GuideStep.Type.DRAG_TO_TAB ? snap.tabOf(step.getSourceIndex())
				: step.getType() == GuideStep.Type.DRAG_IN_TAB ? step.getTargetTab() : lastView;
			if (step.getSourceIndex() >= 0)
			{
				// rows the player scrolls / moves between this item and the previous one in the same tab
				int row = mainView ? MoveGuide.displayRow(snap, step.getSourceIndex())
					: (step.getSourceIndex() - snap.tabStart(snap.tabOf(step.getSourceIndex()))) / 8;
				if (view == lastView && lastRow >= 0)
				{
					r.rowsTravelled += Math.abs(row - lastRow);
				}
				lastRow = row;
			}
			if (view != lastView)
			{
				if (trace != null)
				{
					trace.append(step.getType() == GuideStep.Type.DRAG_TO_TAB ? "T" : "S").append(view).append(' ');
				}
				r.tabSwitches++;
				lastView = view;
			}
			switch (step.getType())
			{
				case DONE:
					r.finished = true;
					return r;
				case REORDER_TAB:
				{
					int tabs = 0;
					while (tabs < bank.tabSizes.length && bank.tabSizes[tabs] > 0)
					{
						tabs++;
					}
					int[] order = new int[tabs];
					for (int t = 0; t < tabs; t++)
					{
						order[t] = t;
					}
					int from = step.getSourceTab() - 1;
					int to = step.getTargetTab() - 1;
					if (tabsInsert)
					{
						// the dragged tab takes the target's place, the ones in between shift over
						List<Integer> o = new ArrayList<>();
						for (int t = 0; t < tabs; t++)
						{
							if (t != from)
							{
								o.add(t);
							}
						}
						o.add(to, from);
						for (int t = 0; t < tabs; t++)
						{
							order[t] = o.get(t);
						}
					}
					else
					{
						order[from] = to;
						order[to] = from;
					}
					Bank moved = permute(bank, order);
					bank.ids.clear();
					bank.ids.addAll(moved.ids);
					System.arraycopy(moved.tabSizes, 0, bank.tabSizes, 0, bank.tabSizes.length);
					r.tabMoves++;
					break;
				}
				case DRAG_TO_TAB:
					bank.toTab(step.getSourceIndex(), step.getTargetTab());
					r.toTab++;
					break;
				case SET_INSERT_MODE:
				case SET_SWAP_MODE:
					insertMode = step.getType() == GuideStep.Type.SET_INSERT_MODE;
					r.modeSwitches++;
					continue;
				case DRAG_IN_TAB:
					if (step.isInsert() && snap.tabOf(step.getSourceIndex()) != step.getTargetTab())
					{
						bank.crossInsert(step.getSourceIndex(), step.getTargetIndex(), step.getTargetTab());
						r.crossInserts++;
					}
					else if (step.isInsert())
					{
						bank.insert(step.getSourceIndex(), step.getTargetIndex());
						r.inserts++;
					}
					else
					{
						bank.swap(step.getSourceIndex(), step.getTargetIndex());
						r.swaps++;
					}
					break;
				default:
					System.out.println("  stopped at " + step.getType());
					return r;
			}
			r.drags++;
		}
		return r;
	}

	static LayoutEngine.Plan plan(List<ItemFacts> facts, RealBankTest.Dump d, FillerMode mode, ItemDatabase db)
	{
		List<ItemFacts> real = new ArrayList<>();
		for (ItemFacts f : facts)
		{
			if (!f.isFiller())
			{
				real.add(f);
			}
		}
		return LayoutEngine.plan(real, LayoutSettings.builder().recipes(db.getRecipes()).mainAccount(d.main).fillerMode(mode).build());
	}

	/**
	 * How far any guide could get with these moves (tab drops that append, swaps and inserts inside a tab), after
	 * the guide's own tab moves. Per tab: drops = items (and missing fillers) that have to come in. Inside the tab,
	 * {@code x} = the fewest items that have to move with inserts: the items already there minus the longest run
	 * in planned order, plus arrivals that belong before the end of that run (later ones can be dropped in order).
	 * A swap moves two items, so no guide needs fewer than {@code ceil(x / 2)} drags inside the tab; {@code x}
	 * itself is what a perfect insert-only guide needs. Returns {tab moves, drops, sum of ceil(x/2), sum of x}.
	 */
	static int[] lowerBound(Bank start, LayoutEngine.Plan plan, StringBuilder perTab)
	{
		Bank bank = start.copy();
		int tabMoves = 0;
		while (true)
		{
			GuideStep step = MoveGuide.next(bank.snap(), plan, FILLER, true, true, insertGain);
			if (step.getType() != GuideStep.Type.REORDER_TAB)
			{
				break;
			}
			// the guide's tab moves, as a swap of the two tabs
			int tabs = 0;
			while (tabs < bank.tabSizes.length && bank.tabSizes[tabs] > 0)
			{
				tabs++;
			}
			int[] order = new int[tabs];
			for (int t = 0; t < tabs; t++)
			{
				order[t] = t;
			}
			order[step.getSourceTab() - 1] = step.getTargetTab() - 1;
			order[step.getTargetTab() - 1] = step.getSourceTab() - 1;
			Bank moved = permute(bank, order);
			bank.ids.clear();
			bank.ids.addAll(moved.ids);
			System.arraycopy(moved.tabSizes, 0, bank.tabSizes, 0, bank.tabSizes.length);
			tabMoves++;
		}
		BankSnapshot snap = bank.snap();
		int drops = 0;
		int half = 0;
		int full = 0;
		int anywhere = 0;
		for (TabLayout layout : plan.getTabs())
		{
			int tab = layout.getTab();
			int[] want = layout.getCells().stream().mapToInt(c -> c == TabLayout.FILLER ? FILLER : c).toArray();
			java.util.Map<Integer, Integer> slotOf = new java.util.HashMap<>();
			for (int i = 0; i < want.length; i++)
			{
				slotOf.putIfAbsent(want[i], i);
			}
			List<Integer> here = new ArrayList<>();
			java.util.Set<Integer> present = new java.util.HashSet<>();
			if (tab <= snap.tabCount() || tab == BankSnapshot.MAIN_TAB)
			{
				int s = snap.tabStart(tab);
				for (int i = s; i < s + snap.tabSize(tab); i++)
				{
					int id = snap.idAt(i);
					if (slotOf.containsKey(id))
					{
						here.add(id);
						present.add(id);
					}
					else if (tab != BankSnapshot.MAIN_TAB && !plannedAnywhere(plan, id))
					{
						drops++; // planned nowhere: it leaves for the main tab
					}
				}
			}
			int fillersHere = (int) here.stream().filter(i -> i == FILLER).count();
			int fillersWanted = (int) Arrays.stream(want).filter(i -> i == FILLER).count();
			drops += Math.max(0, fillersWanted - fillersHere);
			// arrivals: planned here, not here yet (fillers that arrive are left out: they could go anywhere)
			int[] arrivalsBefore = new int[want.length + 1];
			for (int i = 0; i < want.length; i++)
			{
				if (want[i] != FILLER && !present.contains(want[i]))
				{
					drops++;
					arrivalsBefore[i + 1]++;
				}
			}
			for (int i = 0; i < want.length; i++)
			{
				arrivalsBefore[i + 1] += arrivalsBefore[i];
			}
			// lcs[j]: longest run of the items here that matches want[0..j) in order
			int n = here.size();
			int[][] dp = new int[n + 1][want.length + 1];
			for (int a = 1; a <= n; a++)
			{
				for (int j = 1; j <= want.length; j++)
				{
					dp[a][j] = here.get(a - 1) == want[j - 1] ? dp[a - 1][j - 1] + 1 : Math.max(dp[a - 1][j], dp[a][j - 1]);
				}
			}
			int x = Integer.MAX_VALUE;
			for (int j = 0; j <= want.length; j++)
			{
				x = Math.min(x, n - dp[n][j] + arrivalsBefore[j]);
			}
			half += (x + 1) / 2;
			full += x;
			// with inserts straight into another tab (main view), every arrival can land in place in one drag
			anywhere += n - dp[n][want.length];
			if (perTab != null)
			{
				perTab.append(" t").append(tab).append(": in ").append(n).append(" arrive ").append(arrivalsBefore[want.length]).append(" x ").append(x).append(';');
			}
		}
		return new int[]{tabMoves, drops, half, full, anywhere};
	}

	static boolean plannedAnywhere(LayoutEngine.Plan plan, int id)
	{
		for (TabLayout t : plan.getTabs())
		{
			if (t.getCells().contains(id))
			{
				return true;
			}
		}
		return false;
	}

	static int fillers(LayoutEngine.Plan plan)
	{
		return plan.getTabs().stream().mapToInt(TabLayout::fillerCount).sum();
	}

	/** Enough fillers in the bank for the plan (the player buys the missing ones first). */
	static void topUpFillers(Bank bank, LayoutEngine.Plan plan)
	{
		int have = (int) bank.ids.stream().filter(i -> i == FILLER).count();
		for (int i = have; i < fillers(plan); i++)
		{
			bank.ids.add(FILLER);
		}
	}

	/** Bank tabs reordered so tab k becomes position perm[k] (0-based tab indexes). */
	static Bank permute(Bank b, int[] order)
	{
		List<List<Integer>> tabs = new ArrayList<>();
		int idx = 0;
		int n = 0;
		while (n < b.tabSizes.length && b.tabSizes[n] > 0)
		{
			n++;
		}
		for (int t = 0; t < n; t++)
		{
			tabs.add(new ArrayList<>(b.ids.subList(idx, idx + b.tabSizes[t])));
			idx += b.tabSizes[t];
		}
		List<Integer> rest = new ArrayList<>(b.ids.subList(idx, b.ids.size()));
		List<Integer> ids = new ArrayList<>();
		int[] sizes = new int[b.tabSizes.length];
		for (int pos = 0; pos < n; pos++)
		{
			ids.addAll(tabs.get(order[pos]));
			sizes[pos] = tabs.get(order[pos]).size();
		}
		ids.addAll(rest);
		return new Bank(ids, sizes);
	}

	/** How many drags the player needs to put the tab buttons in this order (each drag moves one tab). */
	static int tabDrags(int[] order)
	{
		// tabs that keep their relative order don't move: n minus the longest increasing run
		int n = order.length;
		int[] lis = new int[n];
		int best = 0;
		for (int i = 0; i < n; i++)
		{
			lis[i] = 1;
			for (int j = 0; j < i; j++)
			{
				if (order[j] < order[i])
				{
					lis[i] = Math.max(lis[i], lis[j] + 1);
				}
			}
			best = Math.max(best, lis[i]);
		}
		return n - best;
	}

	static void reorderTabs(Bank start, LayoutEngine.Plan plan)
	{
		int n = 0;
		while (n < start.tabSizes.length && start.tabSizes[n] > 0)
		{
			n++;
		}
		// overlap[current tab][planned position]: items already in that tab that the plan puts there
		int[][] overlap = new int[n][n];
		int idx = 0;
		for (int t = 0; t < n; t++)
		{
			for (int i = idx; i < idx + start.tabSizes[t]; i++)
			{
				Integer dest = plan.getTabOfItem().get(start.ids.get(i));
				TabLayout tl = dest == null ? null : plan.tab(dest);
				if (dest != null && dest >= 1 && dest <= n && tl != null && tl.getCells().contains(start.ids.get(i)))
				{
					overlap[t][dest - 1]++;
				}
			}
			idx += start.tabSizes[t];
		}
		StringBuilder m = new StringBuilder("  overlap (current tab -> planned tab):\n");
		for (int t = 0; t < n; t++)
		{
			m.append("    tab ").append(t + 1).append(" (").append(start.tabSizes[t]).append(" items):");
			for (int p = 0; p < n; p++)
			{
				m.append(String.format(" %3d", overlap[t][p]));
			}
			m.append("\n");
		}
		System.out.print(m);
		// best order by brute force (n <= 9)
		int[] order = new int[n];
		for (int i = 0; i < n; i++)
		{
			order[i] = i;
		}
		int[] best = order.clone();
		int bestScore = Integer.MIN_VALUE;
		int identity = 0;
		for (int i = 0; i < n; i++)
		{
			identity += overlap[i][i];
		}
		do
		{
			int score = 0;
			for (int pos = 0; pos < n; pos++)
			{
				score += overlap[order[pos]][pos];
			}
			score -= tabDrags(order); // a tab drag costs one drag too
			if (score > bestScore)
			{
				bestScore = score;
				best = order.clone();
			}
		}
		while (nextPermutation(order));
		Bank moved = permute(start, best);
		Result r = run(moved, plan, false, true);
		System.out.println("  items already in their tab: " + identity + " now, " + (bestScore + tabDrags(best))
			+ " after reordering tabs to " + Arrays.toString(Arrays.stream(best).map(i -> i + 1).toArray()) + " (" + tabDrags(best) + " tab drags)");
		System.out.println("  organise after reordering tabs: " + tabDrags(best) + " tab drags + " + r);
	}

	static boolean nextPermutation(int[] a)
	{
		int i = a.length - 2;
		while (i >= 0 && a[i] >= a[i + 1])
		{
			i--;
		}
		if (i < 0)
		{
			return false;
		}
		int j = a.length - 1;
		while (a[j] <= a[i])
		{
			j--;
		}
		int t = a[i];
		a[i] = a[j];
		a[j] = t;
		for (int l = i + 1, r = a.length - 1; l < r; l++, r--)
		{
			t = a[l];
			a[l] = a[r];
			a[r] = t;
		}
		return true;
	}

	@Test
	public void swapVersusInsert() throws Exception
	{
		File[] files = new File("bankdumps").listFiles((x, n) -> n.endsWith(".tsv"));
		if (files == null || files.length == 0)
		{
			System.out.println("No bank dumps, skipping");
			return;
		}
		ItemDatabase db = ItemDatabase.load(new com.google.gson.Gson());
		LayoutEngineTest.db = db;
		for (File file : files)
		{
			RealBankTest.Dump d = RealBankTest.load(file, db);
			FillerMode mode = FillerMode.COMPACT;
			for (FillerMode m : FillerMode.values())
			{
				int extra = fillers(plan(d.facts, d, m, db)) - (int) d.ids.stream().filter(i -> i == FILLER).count();
				if (d.capacity <= 0 ? m == FillerMode.BALANCED : d.ids.size() + extra <= d.capacity)
				{
					mode = m;
					break;
				}
			}
			LayoutEngine.Plan full = plan(d.facts, d, mode, db);
			Bank start = new Bank(d.ids, d.tabSizes);
			topUpFillers(start, full);
			int misplaced = MoveGuide.countMisplaced(start.snap(), full, FILLER);
			System.out.println("=== " + d.name + " (" + mode + ", " + misplaced + " slots out of place)");
			System.out.println("  organise, slot by slot:  " + run(start.copy(), full, false, false));
			tabsInsert = false;
			trace = new StringBuilder();
			System.out.println("  organise, tabs first (tab drag swaps):   " + run(start.copy(), full, false, true));
			System.out.println("  TRACE " + trace);
			trace = null;
			tabsInsert = true;
			System.out.println("  organise, tabs first (tab drag inserts): " + run(start.copy(), full, false, true));
			tabsInsert = false;
			long t0 = System.nanoTime();
			System.out.println("  organise, tabs first + insert: " + run(start.copy(), full, true, true) + " ("
				+ (System.nanoTime() - t0) / 1_000_000 + " ms)");
			StringBuilder perTab = new StringBuilder();
			int[] lb = lowerBound(start, full, perTab);
			mainView = true;
			Result inMain = run(start.copy(), full, true, true);
			mainView = false;
			System.out.println("  MAIN VIEW: " + inMain + "; with inserts straight into any tab, a perfect insert-only guide: "
				+ (lb[0] + lb[1] + lb[4]) + ", no guide below " + (lb[0] + lb[1] + (lb[4] + 1) / 2));
			Result guided = run(start.copy(), full, true, true);
			System.out.println("  LOWER BOUND: " + lb[0] + " tab moves + " + lb[1] + " drops onto a tab + at least " + lb[2]
				+ " drags inside tabs = " + (lb[0] + lb[1] + lb[2]) + "; a perfect insert-only guide: " + (lb[0] + lb[1] + lb[3])
				+ "; this guide: " + guided.drags + " (" + (guided.tabMoves + guided.toTab) + " tab moves and drops, "
				+ (guided.swaps + guided.inserts) + " inside tabs)");
			System.out.println("   " + perTab);

			reorderTabs(start, full);

			// one new item: organise without it, then add it to the bank and follow the guide again
			int sumSwap = 0;
			int sumBound = 0;
			int sumIdeal = 0;
			int sumOld = 0;
			int sumOldSwitches = 0;
			int sumNewSwitches = 0;
			int sumInsert = 0;
			int sumSwitches = 0;
			int cases = 0;
			List<String> worst = new ArrayList<>();
			for (int k = 0; k < d.facts.size(); k += Math.max(1, d.facts.size() / 40))
			{
				ItemFacts newItem = d.facts.get(k);
				if (newItem.isFiller() || newItem.isPlaceholder())
				{
					continue;
				}
				List<ItemFacts> without = new ArrayList<>(d.facts);
				without.remove(k);
				LayoutEngine.Plan before = plan(without, d, mode, db);
				List<Integer> ids = new ArrayList<>(d.ids);
				ids.remove(k);
				int[] tabs = Arrays.copyOf(d.tabSizes, 9);
				Bank b = new Bank(ids, tabs);
				// the item's old tab may shrink; recompute the tab it was in
				int tabOfK = new Bank(d.ids, d.tabSizes).tabOf(k);
				if (tabOfK != BankSnapshot.MAIN_TAB)
				{
					b.tabSizes[tabOfK - 1]--;
				}
				topUpFillers(b, fillers(before) > fillers(full) ? before : full);
				if (!run(b, before, false).finished)
				{
					continue;
				}
				b.ids.add(newItem.getId()); // a new item lands at the end of the bank
				Result s = run(b.copy(), full, false);
				Result old = run(b.copy(), full, false, false);
				sumOld += old.drags;
				sumOldSwitches += old.tabSwitches;
				sumNewSwitches += s.tabSwitches;
				Result i = run(b.copy(), full, true);
				if (!s.finished || !i.finished)
				{
					continue;
				}
				cases++;
				sumSwap += s.drags;
				int[] nb = lowerBound(b, full, null);
				sumBound += nb[0] + nb[1] + nb[2];
				sumIdeal += nb[0] + nb[1] + nb[3];
				sumInsert += i.drags;
				sumSwitches += i.modeSwitches;
				worst.add(String.format("%4d vs %4d  %s", s.drags, i.drags, newItem.getName()));
			}
			worst.sort((a, b) -> b.compareTo(a));
			System.out.println("  one new item, slot by slot: " + sumOld + " drags, " + sumOldSwitches + " tab switches; tabs first: "
				+ sumSwap + " drags, " + sumNewSwitches + " tab switches");
			System.out.println("  one new item: no guide below " + sumBound + ", perfect insert-only " + sumIdeal);
			System.out.println("  one new item, " + cases + " cases: swap only " + sumSwap + " drags in total, with insert "
				+ sumInsert + " (+" + sumSwitches + " mode switches)");
			System.out.println("  biggest (swap vs insert):");
			worst.stream().limit(8).forEach(w -> System.out.println("    " + w));
		}
	}
}
