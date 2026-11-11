package com.tidytabs.layout;

import com.tidytabs.model.Equip;
import com.tidytabs.model.ItemFacts;
import com.tidytabs.model.Slot;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Decides whether a piece of gear is outclassed by other gear you own for the same slot.
 *
 * <p>Every item gets a value per role: stab, slash, crush, ranged, magic, defence and prayer. For armour
 * that's the attack bonus of that type plus the matching strength bonus; for weapons it's attack x
 * strength per tick, so attack speed counts. Melee attack types are separate roles, so a crush weapon is
 * compared with your best crush weapon, not with your best stab weapon.
 *
 * <p>An item is outclassed when
 * <ol>
 * <li>another item you own for the slot is at least as good in every stat (dominated, armour only), or</li>
 * <li>even in its best role it reaches less than the configured % of your best item for that role.</li>
 * </ol>
 */
final class Outclass
{
	enum Role
	{
		STAB, SLASH, CRUSH, RANGED, MAGIC, DEFENCE, PRAYER;

		String label()
		{
			return name().toLowerCase(Locale.ROOT);
		}
	}

	private final Map<Slot, List<ItemFacts>> bySlot = new EnumMap<>(Slot.class);
	private final Map<Slot, Map<Role, ItemFacts>> best = new EnumMap<>(Slot.class);

	/** @param owned all wearable combat gear you own (placeholders of gear you don't own excluded) */
	Outclass(List<ItemFacts> owned)
	{
		for (ItemFacts i : owned)
		{
			Slot slot = i.getEquip().getSlot();
			bySlot.computeIfAbsent(slot, s -> new ArrayList<>()).add(i);
			Map<Role, ItemFacts> top = best.computeIfAbsent(slot, s -> new EnumMap<>(Role.class));
			for (Role r : Role.values())
			{
				ItemFacts cur = top.get(r);
				if (value(i, r) > 0 && (cur == null || value(i, r) > value(cur, r)))
				{
					top.put(r, i);
				}
			}
		}
	}

	/** Role value including a weapon's passive (twisted bow, scythe...). */
	static double value(ItemFacts item, Role role)
	{
		return value(item.getEquip(), role) * GearPlanner.passive(item);
	}

	static double value(Equip e, Role role)
	{
		boolean weapon = e.getSlot() == Slot.WEAPON;
		int speed = e.getSpeed() > 0 ? e.getSpeed() : 4;
		switch (role)
		{
			case STAB:
				return weapon ? perTick(e.getAstab(), e.getStr(), speed) : e.getAstab() + GearPlanner.STRENGTH_WEIGHT * e.getStr();
			case SLASH:
				return weapon ? perTick(e.getAslash(), e.getStr(), speed) : e.getAslash() + GearPlanner.STRENGTH_WEIGHT * e.getStr();
			case CRUSH:
				return weapon ? perTick(e.getAcrush(), e.getStr(), speed) : e.getAcrush() + GearPlanner.STRENGTH_WEIGHT * e.getStr();
			case RANGED:
				return weapon ? perTick(e.getArange(), e.getRstr(), speed) : e.getArange() + GearPlanner.STRENGTH_WEIGHT * e.getRstr();
			case MAGIC:
				return weapon ? perTick(e.getAmagic(), e.getMdmg() * 4, speed) : e.getAmagic() + e.getMdmg() * 3;
			case DEFENCE:
				return weapon ? 0 : e.defenceTotal();
			case PRAYER:
				return e.getPrayer();
			default:
				return 0;
		}
	}

	/** Attack x strength per tick. Bows and staves without strength use their attack twice. */
	private static double perTick(double atk, double str, int speed)
	{
		if (atk <= 0)
		{
			return 0;
		}
		return atk * (str > 0 ? str : atk) / speed;
	}

	/** "Nearly as good": the share of each bonus another item needs to outclass something that's better overall. */
	static final double NEAR = 0.85;

	/**
	 * True when a outclasses b: a matches or beats every bonus b actually offers (its positive bonuses), or a
	 * has at least 85% of each of them and is better overall. Penalties don't count: an avernic defender's
	 * bigger magic attack penalty doesn't make a dragon defender useful, and a dragon platebody's few extra
	 * points of stab defence don't save it from a bandos chestplate.
	 */
	static boolean dominates(Equip a, Equip b)
	{
		double[] av = bonuses(a);
		double[] bv = bonuses(b);
		boolean offersSomething = false;
		boolean strict = true;
		for (int i = 0; i < bv.length; i++)
		{
			if (bv[i] > 0)
			{
				offersSomething = true;
				if (av[i] < bv[i])
				{
					strict = false;
					if (av[i] < bv[i] * NEAR)
					{
						return false;
					}
				}
			}
		}
		return offersSomething && (strict || total(a) > total(b));
	}

	/** True when a matches or beats every bonus b offers. */
	static boolean strictlyDominates(Equip a, Equip b)
	{
		double[] av = bonuses(a);
		double[] bv = bonuses(b);
		for (int i = 0; i < bv.length; i++)
		{
			if (bv[i] > 0 && av[i] < bv[i])
			{
				return false;
			}
		}
		return true;
	}

	/** Everything an item offers in one number (strength counted 3x, like everywhere else). */
	private static double total(Equip e)
	{
		double sum = 0;
		double[] v = bonuses(e);
		for (int i = 0; i < v.length; i++)
		{
			if (v[i] > 0)
			{
				boolean strength = i >= 10 && i <= 12;
				sum += strength ? v[i] * GearPlanner.STRENGTH_WEIGHT : v[i];
			}
		}
		return sum;
	}

	private static double[] bonuses(Equip e)
	{
		return new double[]{e.getAstab(), e.getAslash(), e.getAcrush(), e.getAmagic(), e.getArange(),
			e.getDstab(), e.getDslash(), e.getDcrush(), e.getDmagic(), e.getDrange(),
			e.getStr(), e.getRstr(), e.getMdmg(), e.getPrayer()};
	}

	/** Something you own for the same slot that's at least as good in every bonus the item offers (armour only). */
	ItemFacts dominatedBy(ItemFacts item)
	{
		Equip e = item.getEquip();
		if (e.getSlot() == Slot.WEAPON)
		{
			return null;
		}
		for (ItemFacts other : bySlot.getOrDefault(e.getSlot(), new ArrayList<>()))
		{
			if (other.getId() != item.getId() && dominates(other.getEquip(), e) && !dominates(e, other.getEquip()))
			{
				return other;
			}
		}
		return null;
	}

	/** Lines for the debug tooltip: value per role vs your best, and the closest item that could outclass it. */
	List<String> debug(ItemFacts item)
	{
		List<String> out = new ArrayList<>();
		Equip e = item.getEquip();
		Slot slot = e.getSlot();
		Map<Role, ItemFacts> top = best.getOrDefault(slot, new EnumMap<>(Role.class));
		StringBuilder roles = new StringBuilder();
		for (Role r : Role.values())
		{
			double v = value(item, r);
			ItemFacts t = top.get(r);
			if (v <= 0 || t == null)
			{
				continue;
			}
			roles.append(roles.length() == 0 ? "" : ", ").append(r.label()).append(' ')
				.append(Math.round(v)).append(" = ").append(Math.round(v / value(t, r) * 100))
				.append("% of ").append(t.getName());
		}
		out.add("Roles: " + (roles.length() == 0 ? "none (no positive bonuses)" : roles));

		if (slot == Slot.WEAPON)
		{
			out.add("Weapons are only compared per role (attack x strength per tick)");
			return out;
		}
		double[] mine = bonuses(e);
		ItemFacts closest = null;
		List<String> closestMisses = null;
		for (ItemFacts other : bySlot.getOrDefault(slot, new ArrayList<>()))
		{
			if (other.getId() == item.getId())
			{
				continue;
			}
			double[] theirs = bonuses(other.getEquip());
			List<String> misses = new ArrayList<>();
			for (int i = 0; i < mine.length; i++)
			{
				if (mine[i] > 0 && theirs[i] < mine[i])
				{
					misses.add(BONUS_NAMES[i] + " " + fmt(theirs[i]) + " < " + fmt(mine[i]));
				}
			}
			if (closestMisses == null || misses.size() < closestMisses.size())
			{
				closest = other;
				closestMisses = misses;
			}
		}
		if (closest == null)
		{
			out.add("Nothing else you own for this slot");
		}
		else if (closestMisses.isEmpty() || dominates(closest.getEquip(), e))
		{
			out.add("Outclassed by " + closest.getName() + (closestMisses.isEmpty() ? "" : ", despite being short on "
				+ String.join(", ", closestMisses)));
		}
		else
		{
			out.add("Closest to outclassing it: " + closest.getName() + ", short on " + String.join(", ", closestMisses));
		}
		return out;
	}

	private static final String[] BONUS_NAMES = {"stab att", "slash att", "crush att", "magic att", "ranged att",
		"stab def", "slash def", "crush def", "magic def", "ranged def", "str", "ranged str", "magic dmg", "prayer"};

	private static String fmt(double d)
	{
		return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
	}

	/**
	 * @param percent the "severely outclassed" limit (0 = off)
	 * @return why the item is outclassed, or null when it's still worth keeping as gear
	 */
	String reason(ItemFacts item, int percent)
	{
		if (percent <= 0)
		{
			return null;
		}
		Equip e = item.getEquip();
		Slot slot = e.getSlot();
		if (slot != Slot.WEAPON)
		{
			for (ItemFacts other : bySlot.getOrDefault(slot, new ArrayList<>()))
			{
				if (other != item && other.getId() != item.getId() && dominates(other.getEquip(), e)
					&& !dominates(e, other.getEquip()))
				{
					return "Outclassed by " + other.getName() + (strictlyDominates(other.getEquip(), e)
						? " (equal or better in every stat)" : " (at least 85% of every stat and better overall)");
				}
			}
		}

		// how good is it in the role it's best at, compared with your best item for that role?
		double bestRatio = -1;
		Role bestRole = null;
		ItemFacts reference = null;
		Map<Role, ItemFacts> top = best.getOrDefault(slot, new EnumMap<>(Role.class));
		for (Role r : Role.values())
		{
			double v = value(item, r);
			ItemFacts t = top.get(r);
			if (v <= 0 || t == null)
			{
				continue;
			}
			double ratio = v / value(t, r);
			if (ratio > bestRatio)
			{
				bestRatio = ratio;
				bestRole = r;
				reference = t;
			}
		}
		if (bestRole == null)
		{
			return null;
		}
		long pct = Math.round(bestRatio * 100);
		if (pct < percent)
		{
			return "Severely outclassed: even as " + bestRole.label() + " gear it has " + pct + "% of your best "
				+ bestRole.label() + " " + GearPlanner.slotName(slot) + " (" + reference.getName() + "), limit " + percent + "%";
		}
		return null;
	}
}
