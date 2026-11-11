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
	}

	static final class Result
	{
		int drags;
		int swaps;
		int inserts;
		int toTab;
		int modeSwitches;
		int tabSwitches;
		int tabMoves;
		int rowsTravelled;
		boolean finished;

		@Override
		public String toString()
		{
			return drags + " drags (" + tabMoves + " tab moves, " + toTab + " onto a tab, " + swaps + " swaps, " + inserts + " inserts"
				+ (modeSwitches > 0 ? ", " + modeSwitches + " mode switches" : "") + "), " + tabSwitches + " tab switches, " + rowsTravelled + " rows travelled" + (finished ? "" : " NOT FINISHED");
		}
	}

	static Result run(Bank bank, LayoutEngine.Plan plan, boolean useInsert)
	{
		return run(bank, plan, useInsert, true);
	}

	static Result run(Bank bank, LayoutEngine.Plan plan, boolean useInsert, boolean sortFirst)
	{
		Result r = new Result();
		boolean insertMode = false;
		int lastView = -1;
		int lastRow = -1;
		for (int n = 0; n < MAX_STEPS; n++)
		{
			BankSnapshot snap = bank.snap();
			GuideStep step = MoveGuide.next(snap, plan, FILLER, !insertMode, sortFirst, useInsert ? insertGain : 0);
			// the tab the player has to look at for this drag (the item's tab, or where it's swapped)
			int view = step.getType() == GuideStep.Type.DRAG_TO_TAB ? snap.tabOf(step.getSourceIndex())
				: step.getType() == GuideStep.Type.DRAG_IN_TAB ? step.getTargetTab() : lastView;
			if (step.getSourceIndex() >= 0)
			{
				// rows the player scrolls / moves between this item and the previous one in the same tab
				int row = (step.getSourceIndex() - snap.tabStart(snap.tabOf(step.getSourceIndex()))) / 8;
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
					if (step.isInsert())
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
			for (int g = 1; g <= 4; g++)
			{
				insertGain = g;
				System.out.println("  organise, tabs first + insert (switch at " + g + "): " + run(start.copy(), full, true, true));
			}
			insertGain = MoveGuide.INSERT_SWITCH_GAIN;

			reorderTabs(start, full);

			// one new item: organise without it, then add it to the bank and follow the guide again
			int sumSwap = 0;
			int sumOld = 0;
			int sumOldSwitches = 0;
			int sumNewSwitches = 0;
			int sumInsert = 0;
			int sumSwitches = 0;
			int[] byGainDrags = new int[5];
			int[] byGainSwitches = new int[5];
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
				for (int g = 1; g <= 4; g++)
				{
					insertGain = g;
					Result rg = run(b.copy(), full, true);
					byGainDrags[g] += rg.drags;
					byGainSwitches[g] += rg.modeSwitches;
				}
				insertGain = MoveGuide.INSERT_SWITCH_GAIN;
				cases++;
				sumSwap += s.drags;
				sumInsert += i.drags;
				sumSwitches += i.modeSwitches;
				worst.add(String.format("%4d vs %4d  %s", s.drags, i.drags, newItem.getName()));
			}
			worst.sort((a, b) -> b.compareTo(a));
			System.out.println("  one new item, slot by slot: " + sumOld + " drags, " + sumOldSwitches + " tab switches; tabs first: "
				+ sumSwap + " drags, " + sumNewSwitches + " tab switches");
			System.out.println("  one new item, " + cases + " cases: swap only " + sumSwap + " drags in total, with insert "
				+ sumInsert + " (+" + sumSwitches + " mode switches)");
			for (int g = 1; g <= 4; g++)
			{
				System.out.println("  one new item, insert (switch at " + g + "): " + byGainDrags[g] + " drags + " + byGainSwitches[g] + " mode switches");
			}
			System.out.println("  biggest (swap vs insert):");
			worst.stream().limit(8).forEach(w -> System.out.println("    " + w));
		}
	}
}
