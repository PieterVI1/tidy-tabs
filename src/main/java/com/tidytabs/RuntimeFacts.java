package com.tidytabs;

import com.tidytabs.data.Facts;
import com.tidytabs.data.ItemDatabase;
import com.tidytabs.model.Equip;
import com.tidytabs.model.ItemFacts;
import com.tidytabs.model.Slot;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.ItemComposition;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.game.ItemEquipmentStats;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStats;

/**
 * Builds {@link ItemFacts} for bank items by combining the bundled wiki data with what the
 * client knows (names, live equipment stats, alch values, GE prices). Client thread only.
 */
@Singleton
public class RuntimeFacts
{
	private static final java.util.Map<String, String> BOSS_ALIASES = new java.util.HashMap<>();

	static
	{
		BOSS_ALIASES.put("blazing blowpipe", "toxic blowpipe");
	}

	private final ItemManager itemManager;

	@Inject
	RuntimeFacts(ItemManager itemManager)
	{
		this.itemManager = itemManager;
	}

	public ItemFacts build(ItemDatabase db, int bankId, int quantity)
	{
		ItemComposition raw = itemManager.getItemComposition(bankId);
		boolean placeholder = raw.getPlaceholderTemplateId() != -1;
		int canonical = itemManager.canonicalize(bankId);
		if (canonical == ItemID.BANK_FILLER)
		{
			return ItemFacts.builder().id(bankId).canonicalId(canonical).name("Bank filler").filler(true).build();
		}
		ItemComposition comp = itemManager.getItemComposition(canonical);
		ItemDatabase.Record rec = db.get(canonical);
		if (rec == null)
		{
			rec = db.getByName(comp.getName());
		}

		// variants without their own wiki setups borrow them from the item they're based on
		ItemDatabase.Record boss = rec;
		String alias = BOSS_ALIASES.get(comp.getName().toLowerCase(java.util.Locale.ROOT));
		if ((boss == null || boss.bc + boss.b2 == 0) && alias != null)
		{
			boss = db.getByName(alias);
		}

		Set<String> tags = rec != null ? new HashSet<>(rec.tags()) : Collections.emptySet();
		Equip wikiEquip = rec != null ? Facts.equipFrom(rec.eq) : null;
		Equip equip = wikiEquip;
		ItemStats stats = itemManager.getItemStats(canonical);
		if (stats != null && stats.isEquipable() && stats.getEquipment() != null)
		{
			ItemEquipmentStats e = stats.getEquipment();
			Slot slot = Slot.fromEquipIndex(e.getSlot());
			if (slot != null)
			{
				equip = Equip.builder()
					.slot(slot)
					.twoHanded(e.isTwoHanded())
					.astab(e.getAstab()).aslash(e.getAslash()).acrush(e.getAcrush()).amagic(e.getAmagic()).arange(e.getArange())
					.dstab(e.getDstab()).dslash(e.getDslash()).dcrush(e.getDcrush()).dmagic(e.getDmagic()).drange(e.getDrange())
					.str(e.getStr()).rstr(e.getRstr()).mdmg(e.getMdmg()).prayer(e.getPrayer())
					.speed(e.getAspeed())
					.weaponType(wikiEquip != null ? wikiEquip.getWeaponType() : null)
					.build();
			}
		}

		return ItemFacts.builder()
			.id(bankId)
			.canonicalId(canonical)
			.name(comp.getName())
			.page(rec != null ? rec.page() : comp.getName())
			.tags(tags)
			.equip(equip)
			.highAlch(comp.getHaPrice())
			.gePrice(comp.isTradeable() ? itemManager.getItemPrice(canonical) : 0)
			.tradeable(comp.isTradeable())
			.quantity(quantity)
			.placeholder(placeholder)
			.bossSetups(boss != null ? boss.bc : 0)
			.bossSecond(boss != null ? boss.b2 : 0)
			.bosses(boss != null ? boss.bosses() : java.util.Collections.emptyList())
			.quests(rec != null ? rec.quests() : java.util.Collections.emptyList())
			.houseStorage(rec != null ? rec.h : null)
			.build();
	}
}
