package com.tidytabs.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Equipment slots, with the index RuneLite uses in {@code ItemEquipmentStats#getSlot()}
 * (same as {@code EquipmentInventorySlot}).
 */
public enum Slot
{
	HEAD(0),
	CAPE(1),
	NECK(2),
	WEAPON(3),
	BODY(4),
	SHIELD(5),
	LEGS(7),
	HANDS(9),
	FEET(10),
	RING(12),
	AMMO(13);

	private final int equipIndex;

	Slot(int equipIndex)
	{
		this.equipIndex = equipIndex;
	}

	public static Slot fromEquipIndex(int idx)
	{
		for (Slot s : values())
		{
			if (s.equipIndex == idx)
			{
				return s;
			}
		}
		return null;
	}

	/** Parses wiki slot names ("head", "2h", "weapon", ...). */
	public static Slot fromWiki(String name)
	{
		if (name == null)
		{
			return null;
		}
		switch (name.toLowerCase(Locale.ROOT))
		{
			case "head":
				return HEAD;
			case "cape":
				return CAPE;
			case "neck":
				return NECK;
			case "weapon":
			case "2h":
				return WEAPON;
			case "body":
				return BODY;
			case "shield":
				return SHIELD;
			case "legs":
				return LEGS;
			case "hands":
				return HANDS;
			case "feet":
				return FEET;
			case "ring":
				return RING;
			case "ammo":
				return AMMO;
			default:
				return null;
		}
	}

	/**
	 * Parses a comma separated slot order such as "HEAD,NECK,BODY". Unknown names are skipped. Slots
	 * left out get no best-in-slot cell; their items go to the situational rows.
	 */
	public static List<Slot> parseOrder(String csv)
	{
		List<Slot> out = new ArrayList<>();
		if (csv != null)
		{
			for (String part : csv.split(","))
			{
				String p = part.trim().toUpperCase(Locale.ROOT);
				for (Slot s : values())
				{
					if (s.name().equals(p) && !out.contains(s))
					{
						out.add(s);
					}
				}
			}
		}
		return out;
	}
}
