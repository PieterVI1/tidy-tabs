package com.tidytabs;

import com.tidytabs.guide.BankSnapshot;
import com.tidytabs.model.ItemFacts;
import java.util.Map;

/**
 * Plain text export of an analysed bank, for reproducing layout problems on a real bank. Holds item ids,
 * amounts, placeholder / owned flags, prices, names and tab sizes only; nothing about the account.
 *
 * <pre>
 * # tidy-tabs bank dump v1
 * tabs     12,40,0,...      (sizes of tabs 1-9)
 * swap     true
 * capacity 1210
 * main     true
 * construction 70   (0 when house storage hints are off for this account)
 * index  id  canonical  qty  placeholder  owned  tradeable  ge  ha  name   (tab separated)
 * </pre>
 */
public final class DebugDump
{
	public static final String HEADER = "# tidy-tabs bank dump v1";

	private DebugDump()
	{
	}

	public static String write(BankSnapshot snap, Map<Integer, ItemFacts> facts, boolean swapMode, int capacity,
		boolean mainAccount)
	{
		return write(snap, facts, swapMode, capacity, mainAccount, 0);
	}

	public static String write(BankSnapshot snap, Map<Integer, ItemFacts> facts, boolean swapMode, int capacity,
		boolean mainAccount, int houseStorageLevel)
	{
		StringBuilder sb = new StringBuilder();
		sb.append(HEADER).append('\n');
		sb.append("tabs\t");
		for (int t = 1; t <= BankSnapshot.MAX_TABS; t++)
		{
			sb.append(t == 1 ? "" : ",").append(snap.tabSize(t));
		}
		sb.append('\n');
		sb.append("swap\t").append(swapMode).append('\n');
		sb.append("capacity\t").append(capacity).append('\n');
		sb.append("main\t").append(mainAccount).append('\n');
		sb.append("construction\t").append(houseStorageLevel).append('\n');
		sb.append("# index\tid\tcanonical\tqty\tplaceholder\towned\ttradeable\tge\tha\tname\n");
		for (int i = 0; i < snap.size(); i++)
		{
			ItemFacts f = facts.get(snap.idAt(i));
			if (f == null)
			{
				continue;
			}
			sb.append(i).append('\t')
				.append(f.getId()).append('\t')
				.append(f.getCanonicalId()).append('\t')
				.append(f.getQuantity()).append('\t')
				.append(f.isPlaceholder() ? 1 : 0).append('\t')
				.append(f.isOwned() ? 1 : 0).append('\t')
				.append(f.isTradeable() ? 1 : 0).append('\t')
				.append(f.getGePrice()).append('\t')
				.append(f.getHighAlch()).append('\t')
				.append(f.getName()).append('\n');
		}
		return sb.toString();
	}
}
