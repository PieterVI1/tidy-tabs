package com.tidytabs.model;

import lombok.Builder;
import lombok.Value;

/** Combat-relevant equipment stats of an item. */
@Value
@Builder
public class Equip
{
	Slot slot;
	boolean twoHanded;
	int astab;
	int aslash;
	int acrush;
	int amagic;
	int arange;
	int dstab;
	int dslash;
	int dcrush;
	int dmagic;
	int drange;
	int str;
	int rstr;
	double mdmg;
	int prayer;
	/** Attack speed in ticks, 0 when unknown / not a weapon. */
	int speed;
	/** Wiki weapon type, e.g. "whip", "bow", "powered staff". Null when unknown. */
	String weaponType;

	public int meleeAttack()
	{
		return Math.max(astab, Math.max(aslash, acrush));
	}

	public int defenceTotal()
	{
		return dstab + dslash + dcrush + dmagic + drange;
	}

	/** True when the item has any stat at all that matters for combat. */
	public boolean isCombatRelevant()
	{
		return astab != 0 || aslash != 0 || acrush != 0 || amagic != 0 || arange != 0
			|| defenceTotal() != 0 || str != 0 || rstr != 0 || mdmg != 0 || prayer != 0;
	}
}
