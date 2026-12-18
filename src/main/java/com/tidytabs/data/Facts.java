package com.tidytabs.data;

import com.tidytabs.model.Equip;
import com.tidytabs.model.ItemFacts;
import com.tidytabs.model.Slot;
import java.util.HashSet;

/** Helpers to turn wiki records into {@link ItemFacts}. */
public final class Facts
{
	private Facts()
	{
	}

	public static Equip equipFrom(ItemDatabase.Equipment eq)
	{
		if (eq == null)
		{
			return null;
		}
		int[] a = eq.a != null ? eq.a : new int[5];
		int[] d = eq.d != null ? eq.d : new int[5];
		return Equip.builder()
			.slot(Slot.fromWiki(eq.slot))
			.twoHanded("2h".equalsIgnoreCase(eq.slot))
			.astab(a[0]).aslash(a[1]).acrush(a[2]).amagic(a[3]).arange(a[4])
			.dstab(d[0]).dslash(d[1]).dcrush(d[2]).dmagic(d[3]).drange(d[4])
			.str(eq.str).rstr(eq.rstr).mdmg(eq.mdmg).prayer(eq.pray)
			.speed(eq.speed).weaponType(eq.style)
			.build();
	}

	/** Facts purely from the wiki record (used by tests and as a fallback). */
	public static ItemFacts fromRecord(int id, ItemDatabase.Record rec, int quantity, long gePrice)
	{
		return ItemFacts.builder()
			.id(id)
			.canonicalId(id)
			.name(rec.n)
			.page(rec.page())
			.tags(new HashSet<>(rec.tags()))
			.equip(equipFrom(rec.eq))
			.highAlch(rec.ha)
			.gePrice(gePrice)
			.tradeable(rec.tr == 1)
			.quantity(quantity)
			.bossSetups(rec.bc)
			.bossSecond(rec.b2)
			.bosses(rec.bosses())
			.quests(rec.quests())
			.houseStorage(rec.h)
			.build();
	}
}
