package com.tidytabs.layout;

import com.tidytabs.model.CombatStyle;
import com.tidytabs.model.Equip;
import com.tidytabs.model.ItemFacts;
import com.tidytabs.model.Slot;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.Getter;

/**
 * Builds the gear tab: per combat style the best item for every slot on top, situational
 * gear below, plus columns for style-neutral gear and spec weapons, and a slayer block.
 */
public class GearPlanner
{
	static final int MELEE_RGB = 0xC0392B;
	static final int RANGED_RGB = 0x27AE60;
	static final int MAGIC_RGB = 0x2E86C1;
	static final int NEUTRAL_RGB = 0x76D7EA;
	static final int SPEC_RGB = 0x9B59B6;
	static final int SLAYER_RGB = 0xF1C40F;
	static final int NOT_OWNED_RGB = 0x707B7C;

	private static final int BLOCK_WIDTH = 2;

	private static final Set<String> RANGED_WEAPON_TYPES = new HashSet<>(Arrays.asList(
		"bow", "crossbow", "thrown", "chinchompas", "gun", "blaster"));
	private static final Set<String> MAGIC_WEAPON_TYPES = new HashSet<>(Arrays.asList(
		"staff", "bladed staff", "powered staff", "powered wand"));

	private final LayoutSettings settings;

	/** Equipment that was considered but should live elsewhere (teleport jewellery that isn't best in slot). */
	@Getter
	private final List<ItemFacts> released = new ArrayList<>();

	/** Armour sets you own 3+ armour pieces of: never thrown out as outclassed. */
	private final Set<String> setStems = new HashSet<>();
	/** Kept for debug details: the outclass check and which piece kept each set in the gear tab. */
	private Outclass lastOutclass;
	private Map<String, ItemFacts> lastKeptSets = new java.util.HashMap<>();
	/** Anything with pieces in 2+ slots: shown as a set column, so kept out of the right-hand columns. */
	private final Set<String> visualSetStems = new HashSet<>();

	/** Bank item id -> debug details for the tooltip. */
	@Getter
	private final Map<Integer, String> debug = new java.util.HashMap<>();

	/** Bank item id -> why it went where it went. */
	@Getter
	private final Map<Integer, String> reasons = new java.util.HashMap<>();

	private void reason(ItemFacts item, String why)
	{
		reasons.put(item.getId(), why);
	}

	/** Placeholders of gear you don't own: kept together at the bottom of the gear tab. */
	private final List<ItemFacts> notOwned = new ArrayList<>();

	/** Tradeable gear much weaker than the best in its slot; goes to the drops tab. */
	@Getter
	private final List<ItemFacts> outclassed = new ArrayList<>();

	private final Map<CombatStyle, Map<Slot, ItemFacts>> best = new EnumMap<>(CombatStyle.class);
	private final Map<CombatStyle, List<ItemFacts>> situational = new EnumMap<>(CombatStyle.class);
	private final List<ItemFacts> neutral = new ArrayList<>();
	private final List<ItemFacts> spec = new ArrayList<>();
	private final List<ItemFacts> slayer = new ArrayList<>();

	public GearPlanner(LayoutSettings settings)
	{
		this.settings = settings;
		for (CombatStyle s : CombatStyle.values())
		{
			best.put(s, new EnumMap<>(Slot.class));
			situational.put(s, new ArrayList<>());
		}
	}

	/** Below this much defence (and no other stats) a wearable is a cosmetic, not combat gear. */
	private static final int COSMETIC_DEFENCE = 25;

	/** Gear that works for every style and should never be pulled into one style block. */
	private static final String[] NEUTRAL_PREFIXES = {
		"slayer helmet", "black mask", "salve amulet", "void knight", "elite void", "void mage helm",
		"void ranger helm", "void melee helm", "ring of suffering", "ring of recoil", "ring of the gods",
		"ring of shadows", "max cape", "lightbearer",
	};

	public static CombatStyle styleOf(ItemFacts item)
	{
		String n = item.getName().toLowerCase(Locale.ROOT);
		for (String p : NEUTRAL_PREFIXES)
		{
			if (n.startsWith(p))
			{
				return CombatStyle.NEUTRAL;
			}
		}
		return styleOf(item.getEquip());
	}

	public static CombatStyle styleOf(Equip e)
	{
		if (e.getSlot() == Slot.WEAPON && e.getWeaponType() != null)
		{
			String type = e.getWeaponType().toLowerCase(Locale.ROOT);
			if (RANGED_WEAPON_TYPES.contains(type))
			{
				return CombatStyle.RANGED;
			}
			if (MAGIC_WEAPON_TYPES.contains(type))
			{
				return CombatStyle.MAGIC;
			}
			return CombatStyle.MELEE;
		}
		double melee = offense(e, CombatStyle.MELEE);
		double ranged = offense(e, CombatStyle.RANGED);
		double magic = offense(e, CombatStyle.MAGIC);
		double top = Math.max(melee, Math.max(ranged, magic));
		if (top < 0)
		{
			return CombatStyle.NEUTRAL;
		}
		// top == 0 still picks a style when the other two are penalised (e.g. rune platebody: -30 magic, -10 range)
		int winners = (melee == top ? 1 : 0) + (ranged == top ? 1 : 0) + (magic == top ? 1 : 0);
		if (winners > 1)
		{
			// no offence either way: real armour against melee only (steel ring: +24 stab/slash/crush) is melee
			// gear; a few points (leather gloves, ham boots) stay neutral, the cosmetics threshold
			boolean meleeTank = melee == top && e.getDstab() + e.getDslash() + e.getDcrush() >= COSMETIC_DEFENCE
				&& e.getDmagic() <= 0 && e.getDrange() <= 0;
			return meleeTank ? CombatStyle.MELEE : CombatStyle.NEUTRAL;
		}
		return melee == top ? CombatStyle.MELEE : ranged == top ? CombatStyle.RANGED : CombatStyle.MAGIC;
	}

	/** Weapons whose passive effect multiplies their damage far beyond what their bonuses show. */
	private static final Map<String, Double> PASSIVES = new java.util.LinkedHashMap<>();

	static
	{
		PASSIVES.put("twisted bow", 3.0);
		PASSIVES.put("tumeken's shadow", 3.0);
		PASSIVES.put("scythe of vitur", 2.5);
		PASSIVES.put("holy scythe of vitur", 2.5);
		PASSIVES.put("sanguine scythe of vitur", 2.5);
		PASSIVES.put("bow of faerdhinen", 1.5);
	}

	/** Damage multiplier from a weapon's passive (1 for everything else). */
	static double passive(ItemFacts item)
	{
		if (item.getEquip() == null || item.getEquip().getSlot() != Slot.WEAPON)
		{
			return 1;
		}
		String n = item.getName().toLowerCase(Locale.ROOT).replaceAll("\\s*\\(.*\\)$", "");
		return PASSIVES.getOrDefault(n, 1.0);
	}

	/** One point of (ranged) strength is worth this many points of attack bonus on armour. */
	static final int STRENGTH_WEIGHT = 3;

	static double offense(Equip e, CombatStyle style)
	{
		switch (style)
		{
			case MELEE:
				return e.meleeAttack() + STRENGTH_WEIGHT * e.getStr();
			case RANGED:
				return e.getArange() + STRENGTH_WEIGHT * e.getRstr();
			case MAGIC:
				return e.getAmagic() + e.getMdmg() * 3;
			default:
				return 0;
		}
	}

	/** Rough "how good is this for that style" number. Only used to rank items against each other. */
	double score(ItemFacts item, CombatStyle style)
	{
		Equip e = item.getEquip();
		String name = item.getName().toLowerCase(Locale.ROOT);
		double bonus = settings.getPreferredItems().contains(name) ? 1_000_000 : 0;
		if (settings.getDemotedItems().contains(name))
		{
			bonus -= 1_000_000;
		}
		if (e.getSlot() == Slot.WEAPON && style != CombatStyle.NEUTRAL)
		{
			int speed = e.getSpeed() > 0 ? e.getSpeed() : 4;
			double atk;
			double str;
			switch (style)
			{
				case MELEE:
					atk = e.meleeAttack();
					str = e.getStr();
					break;
				case RANGED:
					atk = e.getArange();
					str = e.getRstr();
					break;
				default:
					atk = e.getAmagic();
					str = e.getMdmg() * 4;
					break;
			}
			// accuracy and max hit both scale roughly with (bonus + 64); divide by attack speed for "per tick"
			return bonus + (atk + 64) * (str + 64) / speed / 10.0 * passive(item);
		}
		double off = style == CombatStyle.NEUTRAL ? 0 : offense(e, style);
		// offence first: a pure tank piece (justiciar) only wins a slot when nothing adds damage
		return bonus + off * 10 + e.defenceTotal() / 10.0 + e.getPrayer() * 1.5;
	}

	private boolean isSlowSpec(ItemFacts item)
	{
		Equip e = item.getEquip();
		return item.hasTag("spec_weapon") && e.getSlot() == Slot.WEAPON && e.getSpeed() >= 6
			&& !settings.getPreferredItems().contains(item.getName().toLowerCase(Locale.ROOT));
	}

	public void addSlayer(ItemFacts item)
	{
		reason(item, "Slayer equipment");
		slayer.add(item);
	}

	int getSlayerCount()
	{
		return slayer.size();
	}

	/** Splits combat gear into best / situational / neutral / spec. */
	public void plan(List<ItemFacts> gear)
	{
		Map<CombatStyle, List<ItemFacts>> byStyle = new EnumMap<>(CombatStyle.class);
		for (CombatStyle s : CombatStyle.values())
		{
			byStyle.put(s, new ArrayList<>());
		}
		for (ItemFacts item : gear)
		{
			if (Classifier.isAmmo(item))
			{
				// ammo, placeholders included, always goes to the ammo block (it's never best in slot)
				reason(item, "Ammo (kept next to the runes)");
				released.add(item);
				continue;
			}
			if (!item.isOwned() && !settings.isPlaceholdersCanBeBest())
			{
				reason(item, "Placeholder of gear you don't own (not in your bank, worn or inventory)");
				notOwned.add(item);
				continue;
			}
			byStyle.get(styleOf(item)).add(item);
		}

		// name stems with pieces in 2+ slots: those are sets and are never thrown out as outclassed
		Map<String, Set<Slot>> stemSlots = new java.util.HashMap<>();
		for (ItemFacts item : gear)
		{
			String stem = SetColumns.stem(item.getName());
			if (stem != null)
			{
				stemSlots.computeIfAbsent(stem, x -> EnumSet.noneOf(Slot.class)).add(item.getEquip().getSlot());
			}
		}
		setStems.clear();
		visualSetStems.clear();
		Set<Slot> armour = EnumSet.of(Slot.HEAD, Slot.BODY, Slot.LEGS, Slot.HANDS, Slot.FEET);
		stemSlots.forEach((stem, slots) ->
		{
			if (slots.size() >= 2)
			{
				visualSetStems.add(stem);
			}
			Set<Slot> armourSlots = EnumSet.noneOf(Slot.class);
			armourSlots.addAll(slots);
			armourSlots.retainAll(armour);
			if (armourSlots.size() >= 3)
			{
				setStems.add(stem);
			}
		});

		Set<ItemFacts> used = new HashSet<>();
		for (CombatStyle style : new CombatStyle[]{CombatStyle.MELEE, CombatStyle.RANGED, CombatStyle.MAGIC})
		{
			for (Slot slot : settings.getSlotOrder())
			{
				ItemFacts top = null;
				double topScore = Double.NEGATIVE_INFINITY;
				for (ItemFacts item : byStyle.get(style))
				{
					if (item.getEquip().getSlot() != slot || isSlowSpec(item))
					{
						continue;
					}
					double sc = score(item, style);
					if (sc > topScore || (sc == topScore && top != null && item.getId() < top.getId()))
					{
						top = item;
						topScore = sc;
					}
				}
				if (top != null && topScore > -500_000)
				{
					best.get(style).put(slot, top);
					used.add(top);
					reason(top, "Best " + styleName(style) + " " + slotName(slot) + " you own"
						+ (settings.getPreferredItems().contains(top.getName().toLowerCase(Locale.ROOT)) ? " (in your 'Always best' list)" : ""));
				}
			}
		}

		// outclassed check against everything you own for the slot, per role (stab/slash/crush/...)
		List<ItemFacts> owned = new ArrayList<>();
		byStyle.values().forEach(owned::addAll);
		Outclass outclass = new Outclass(owned);
		lastOutclass = outclass;
		Map<ItemFacts, String> outReason = new java.util.HashMap<>();
		// outclassed on stats alone, before any wiki protection: this decides whether a set stays
		Set<ItemFacts> statOutclassed = new HashSet<>();
		for (ItemFacts item : owned)
		{
			if (used.contains(item) || Classifier.isTeleport(item) || Classifier.isAmmo(item) || Classifier.isElementalStaff(item)
				|| item.hasTag("spec_weapon") && item.getEquip().getSlot() == Slot.WEAPON
				|| settings.getPreferredItems().contains(item.getName().toLowerCase(Locale.ROOT))
				|| effectOf(item) != null)
			{
				continue;
			}
			String why = outclass.reason(item, settings.getOutclassedPercent());
			if (why != null)
			{
				statOutclassed.add(item);
			}
			if (why != null && isProtected(item))
			{
				continue; // the wiki says it's still worth having; the reason says so below
			}
			if (why != null)
			{
				ItemFacts better = isBossGear(item) ? outclass.dominatedBy(item) : null;
				outReason.put(item, why + (better == null ? "" : "; it's a wiki boss pick, but " + better.getName()
					+ " is better and recommended more"));
			}
		}
		// armour sets move as a whole: only when every armour piece you own is outclassed. Weapons, ammo and
		// jewellery that share the name ("Rune crossbow" next to rune armour) don't keep a set in the gear tab.
		Set<Slot> armourSlots = EnumSet.of(Slot.HEAD, Slot.BODY, Slot.LEGS, Slot.HANDS, Slot.FEET);
		Map<String, ItemFacts> keptSets = new java.util.HashMap<>();
		Map<String, int[]> setCounts = new java.util.HashMap<>(); // {pieces that hold up, armour pieces}
		List<ItemFacts> ownedAndPlaceholders = new ArrayList<>(owned);
		ownedAndPlaceholders.addAll(notOwned);
		for (ItemFacts item : ownedAndPlaceholders)
		{
			String stem = SetColumns.stem(item.getName());
			if (stem == null || !setStems.contains(stem) || !armourSlots.contains(item.getEquip().getSlot()))
			{
				continue;
			}
			int[] c = setCounts.computeIfAbsent(stem, x -> new int[2]);
			c[1]++;
			// only a piece that holds up on its own stats counts: a piece the wiki merely still recommends
			// (dragon boots) stays itself but doesn't drag every other dragon item along
			boolean outclassedOnStats = item.isOwned() ? statOutclassed.contains(item)
				: outclass.reason(item, settings.getOutclassedPercent()) != null;
			if (used.contains(item) || !outclassedOnStats)
			{
				c[0]++;
				keptSets.putIfAbsent(stem, item);
			}
		}
		// a set stays together when at least half of its armour pieces hold up (justiciar, dharok's);
		// one best-in-slot pair of dragon gloves doesn't keep the dragon platebody around
		Map<String, String> movingSets = new java.util.HashMap<>();
		setCounts.forEach((stem, c) ->
		{
			if (c[0] * 2 < c[1])
			{
				keptSets.remove(stem);
				movingSets.put(stem, "Moves with its set: " + (c[1] - c[0]) + " of the " + c[1] + " " + stem
					+ " armour pieces are outclassed");
			}
		});
		lastKeptSets = keptSets;
		// ...and when a set moves, its remaining armour pieces go with it (unless best in slot or wiki boss gear)
		for (ItemFacts item : owned)
		{
			String stem = SetColumns.stem(item.getName());
			if (stem != null && movingSets.containsKey(stem) && armourSlots.contains(item.getEquip().getSlot())
				&& !used.contains(item) && !isProtected(item) && !outReason.containsKey(item))
			{
				outReason.put(item, movingSets.get(stem));
			}
		}

		// placeholders of gear you don't own: outclassed ones go to loot like any other outclassed gear;
		// the ones better than what you own (borrowed high end gear) stay in the placeholder block
		for (java.util.Iterator<ItemFacts> it = notOwned.iterator(); it.hasNext(); )
		{
			ItemFacts item = it.next();
			if (Classifier.isElementalStaff(item))
			{
				reason(item, "Placeholder of an elemental staff");
				released.add(item);
				it.remove();
				continue;
			}
			if (Classifier.isTeleport(item))
			{
				reason(item, "Placeholder of a teleport item");
				released.add(item);
				it.remove();
				continue;
			}
			if (settings.getPreferredItems().contains(item.getName().toLowerCase(Locale.ROOT)) || effectOf(item) != null)
			{
				continue;
			}
			String why = isProtected(item) ? null : outclass.reason(item, settings.getOutclassedPercent());
			String stem = SetColumns.stem(item.getName());
			if (why == null && !isProtected(item) && stem != null && movingSets.containsKey(stem)
				&& armourSlots.contains(item.getEquip().getSlot()))
			{
				why = movingSets.get(stem);
			}
			if (why != null && item.isTradeable())
			{
				reason(item, "Placeholder of gear you don't own; " + why.substring(0, 1).toLowerCase(Locale.ROOT) + why.substring(1));
				outclassed.add(item);
				it.remove();
			}
			else if (why != null && onlyForLooks(item))
			{
				reason(item, "Placeholder of gear you don't own; " + why.substring(0, 1).toLowerCase(Locale.ROOT)
					+ why.substring(1) + "; untradeable, so it's kept with the cosmetics");
				released.add(item);
				it.remove();
			}
		}
		for (ItemFacts item : gear)
		{
			debug.put(item.getId(), debugFor(item));
		}

		for (CombatStyle style : CombatStyle.values())
		{
			for (ItemFacts item : byStyle.get(style))
			{
				if (used.contains(item))
				{
					continue;
				}
				ItemFacts top = style == CombatStyle.NEUTRAL ? null : best.get(style).get(item.getEquip().getSlot());
				String stem = SetColumns.stem(item.getName());
				boolean keptWithSet = stem != null && keptSets.containsKey(stem);
				String outclassedBy = outReason.get(item);
				if (Classifier.isTeleport(item))
				{
					reason(item, "Teleport item that isn't your best " + slotName(item.getEquip().getSlot()));
					released.add(item);
				}
				else if (Classifier.isElementalStaff(item))
				{
					reason(item, "Elemental staff that isn't your best " + styleName(style) + " weapon (kept with the other staffs)");
					released.add(item);
				}
				else if (Classifier.isAmmo(item))
				{
					reason(item, "Ammo (kept next to the runes)");
					released.add(item);
				}
				else if (item.hasTag("spec_weapon") && item.getEquip().getSlot() == Slot.WEAPON)
				{
					reason(item, "Spec weapon" + (top != null ? "; your main " + styleName(style) + " weapon is " + top.getName() : ""));
					spec.add(item);
				}
				else if (style == CombatStyle.NEUTRAL && isCosmetic(item))
				{
					// a couple of defence points and nothing else: outfits / cosmetics, not gear
					reason(item, "Wearable with hardly any combat stats");
					released.add(item);
				}
				else if (!hasAnyBonus(item.getEquip()) && effectOf(item) == null && !isStatlessGear(item) && !isProtected(item))
				{
					// clueless scroll, rubber chicken...: wielded for fun
					reason(item, "Wearable without a single combat bonus");
					released.add(item);
				}
				else if (outclassedBy != null && item.isTradeable() && !keptWithSet)
				{
					reason(item, outclassedBy);
					outclassed.add(item);
				}
				else if (outclassedBy != null && !keptWithSet && onlyForLooks(item))
				{
					// untradeable armour you've outgrown (ironman armour, quest helmets): you can't sell it and
					// you'll only wear it for the looks, so it goes with the cosmetics instead of cluttering the gear
					reason(item, outclassedBy + "; untradeable, so it's kept with the cosmetics");
					released.add(item);
				}
				else
				{
					String why = style == CombatStyle.NEUTRAL ? "Utility gear: no stat favours melee, ranged or magic"
						: "Situational " + styleName(style) + " " + slotName(item.getEquip().getSlot());
					if (outclassedBy != null)
					{
						why += "; " + outclassedBy.substring(0, 1).toLowerCase(Locale.ROOT) + outclassedBy.substring(1)
							+ (keptWithSet ? ", kept with the rest of its set" : ", kept because it's untradeable");
					}
					else if (top != null)
					{
						why += "; best is " + top.getName();
					}
					if (outclassedBy == null && effectOf(item) != null)
					{
						why += "; never outclassed: " + effectOf(item);
					}
					else if (outclassedBy == null && isProtected(item))
					{
						why += "; never outclassed: " + bossNote(item);
					}
					reason(item, why);
					(style == CombatStyle.NEUTRAL ? neutral : situational.get(style)).add(item);
				}
			}
		}
	}

	private String debugFor(ItemFacts item)
	{
		List<String> lines = new ArrayList<>();
		Equip e = item.getEquip();
		lines.add("Style " + styleName(styleOf(item)) + ", slot " + slotName(e.getSlot())
			+ (e.getSlot() == Slot.WEAPON ? ", speed " + e.getSpeed() + ", type " + e.getWeaponType() : "")
			+ ", tradeable " + (item.isTradeable() ? "yes" : "no") + ", owned " + (item.isOwned() ? "yes" : "no (placeholder)"));
		String stem = SetColumns.stem(item.getName());
		if (stem != null && setStems.contains(stem))
		{
			ItemFacts keeper = lastKeptSets.get(stem);
			lines.add("Set '" + stem + "': " + (keeper == null ? "most armour pieces are outclassed, so the set moves to loot"
				: "stays in the gear tab because " + keeper.getName() + " isn't outclassed"));
		}
		else if (stem != null && visualSetStems.contains(stem))
		{
			lines.add("Set '" + stem + "': shown as a column, but fewer than 3 armour pieces so it moves piece by piece");
		}
		if (item.getBossSetups() + item.getBossSecond() > 0)
		{
			lines.add("Wiki boss setups: top pick in " + item.getBossSetups() + ", second pick in " + item.getBossSecond()
				+ (isProtected(item) ? ", so never outclassed"
				: isBossGear(item) ? ", but you own something better that the wiki recommends more"
				: ", not enough to protect it (needs 3 top / 15 top+second)"));
		}
		if (lastOutclass != null)
		{
			lines.addAll(lastOutclass.debug(item));
		}
		return String.join("\n", lines);
	}

	/**
	 * Gear the wiki's boss strategy pages still recommend is never outclassed: the top pick for its slot in
	 * 3+ setups (justiciar, blowpipe), or a top or second pick in 15+ (fire cape, dragon defender).
	 */
	static boolean isBossGear(ItemFacts item)
	{
		return item.getBossSetups() >= 3 || item.getBossSetups() + item.getBossSecond() >= 15;
	}

	static final int VOID_RGB = 0x5D6D7E;

	/**
	 * Cells of the void block, row by row (2 wide). Elite void replaces the normal top and robe, so both
	 * share a cell; the elite piece wins when you somehow have both.
	 */
	private static final String[][] VOID_CELLS = {
		{"void melee helm"}, {"void ranger helm"},
		{"elite void top", "void knight top"}, {"void mage helm"},
		{"elite void robe", "void knight robe"}, {"void knight gloves"},
	};

	/** Index into {@link #VOID_CELLS}, -1 when the item isn't void. Ignores (or) / (l) suffixes. */
	static int voidCell(ItemFacts item)
	{
		String n = item.getName().toLowerCase(Locale.ROOT).replaceAll("\\s*\\(.*\\)$", "").trim();
		for (int i = 0; i < VOID_CELLS.length; i++)
		{
			if (java.util.Arrays.asList(VOID_CELLS[i]).contains(n))
			{
				return i;
			}
		}
		return -1;
	}

	/** Lower is preferred within a void cell: elite before normal. */
	private static int voidPreference(ItemFacts item)
	{
		String n = item.getName().toLowerCase(Locale.ROOT);
		return n.startsWith("elite") ? 0 : 1;
	}

	/** How much the wiki's boss setups use an item: top picks count 3x. */
	static int popularity(ItemFacts item)
	{
		return item.getBossSetups() * 3 + item.getBossSecond();
	}

	/**
	 * Boss gear the wiki still recommends, unless you own something for the slot that's better in every stat
	 * and recommended more (primordial boots over dragon boots).
	 */
	private boolean isProtected(ItemFacts item)
	{
		if (!isBossGear(item))
		{
			return false;
		}
		ItemFacts better = lastOutclass == null ? null : lastOutclass.dominatedBy(item);
		return better == null || popularity(better) < popularity(item);
	}

	static String bossNote(ItemFacts item)
	{
		return "the wiki's top pick in " + item.getBossSetups() + " boss setups, second pick in " + item.getBossSecond()
			+ " (e.g. " + String.join(", ", item.getBosses()) + ")";
	}

	/** Gear worn for its effect rather than its bonuses: never outclassed, whatever its stats. */
	private static final Map<String, String> EFFECT_GEAR = new java.util.HashMap<>();

	static
	{
		EFFECT_GEAR.put("anti-dragon shield", "it blocks dragonfire");
		EFFECT_GEAR.put("ring of recoil", "it hits back at whatever hits you");
	}

	/**
	 * Slots where outgrown untradeable gear only has looks left. Weapons and shields stay: quest weapons
	 * (keris, wolfbane, silver sickle) keep a use against specific monsters.
	 */
	private static final Set<Slot> WORN_FOR_LOOKS = EnumSet.of(Slot.HEAD, Slot.CAPE, Slot.NECK, Slot.BODY, Slot.LEGS,
		Slot.HANDS, Slot.FEET, Slot.RING);

	/**
	 * Outgrown untradeable gear that's still worn for what it does, not its stats: void, salve amulets,
	 * god capes (god wars protection), Shayzien armour (lizardman shamans), Ava's devices, Varrock armour.
	 */
	private static final String[] STILL_USED_PREFIXES = {"shayzien ", "varrock armour", "ava's ", "chaos gauntlets",
		"saradomin cape", "zamorak cape", "guthix cape", "saradomin cloak", "zamorak cloak", "guthix cloak",
		"bandos cloak", "armadyl cloak", "ancient cloak"};

	/** Untradeable outgrown gear you'd only wear for the looks (see {@link #WORN_FOR_LOOKS}). */
	private static boolean onlyForLooks(ItemFacts item)
	{
		if (!WORN_FOR_LOOKS.contains(item.getEquip().getSlot()) || voidCell(item) >= 0 || effectOf(item) != null
			|| isStatlessGear(item))
		{
			return false;
		}
		String n = item.getName().toLowerCase(Locale.ROOT);
		for (String p : NEUTRAL_PREFIXES)
		{
			if (n.startsWith(p))
			{
				return false;
			}
		}
		for (String p : STILL_USED_PREFIXES)
		{
			if (n.startsWith(p))
			{
				return false;
			}
		}
		return true;
	}

	/** True when the item has at least one positive attack, defence, strength or prayer bonus. */
	static boolean hasAnyBonus(Equip e)
	{
		return e.getAstab() > 0 || e.getAslash() > 0 || e.getAcrush() > 0 || e.getAmagic() > 0 || e.getArange() > 0
			|| e.getDstab() > 0 || e.getDslash() > 0 || e.getDcrush() > 0 || e.getDmagic() > 0 || e.getDrange() > 0
			|| e.getStr() > 0 || e.getRstr() > 0 || e.getMdmg() > 0 || e.getPrayer() > 0;
	}

	/** Why this gear is worn despite its stats, or null for ordinary gear. */
	static String effectOf(ItemFacts item)
	{
		return EFFECT_GEAR.get(item.getName().toLowerCase(Locale.ROOT).replaceAll("\\s*\\(.*\\)$", ""));
	}

	/** Gear without combat bonuses that's still worn for combat (its effect is the point). */
	private static final java.util.Set<String> STATLESS_GEAR = new java.util.HashSet<>(java.util.Arrays.asList(
		"lightbearer", "ring of recoil"));

	static boolean isStatlessGear(ItemFacts item)
	{
		return STATLESS_GEAR.contains(item.getName().toLowerCase(Locale.ROOT));
	}

	/** Style-neutral wearables too weak to matter in combat (team capes, god cloaks, holiday items...). */
	private static boolean isCosmetic(ItemFacts item)
	{
		Equip e = item.getEquip();
		String n = item.getName().toLowerCase(Locale.ROOT);
		for (String p : NEUTRAL_PREFIXES)
		{
			if (n.startsWith(p))
			{
				return false;
			}
		}
		if (n.contains("blessing"))
		{
			return false; // god / Rada's blessings: prayer bonus in the ammo slot
		}
		return e.defenceTotal() < COSMETIC_DEFENCE && e.getPrayer() < 2 && e.getStr() <= 0 && e.getRstr() <= 0 && e.getMdmg() <= 0;
	}

	/** Offensive power only (no defence / prayer / preference bonus). */
	private static double power(ItemFacts item, CombatStyle style)
	{
		Equip e = item.getEquip();
		if (e.getSlot() == Slot.WEAPON)
		{
			// attack bonus x strength bonus per tick; bows get their strength from ammo, so use attack twice
			int speed = e.getSpeed() > 0 ? e.getSpeed() : 4;
			double atk = Math.max(0, attack(e, style));
			double str = style == CombatStyle.MAGIC ? e.getMdmg() * 4 : strength(e, style);
			return atk * (str > 0 ? str : atk) / speed * passive(item);
		}
		return offense(e, style);
	}

	private static double attack(Equip e, CombatStyle style)
	{
		return style == CombatStyle.MELEE ? e.meleeAttack() : style == CombatStyle.RANGED ? e.getArange() : e.getAmagic();
	}

	private static double strength(Equip e, CombatStyle style)
	{
		return style == CombatStyle.MELEE ? e.getStr() : style == CombatStyle.RANGED ? e.getRstr() : e.getMdmg();
	}

	static String styleName(CombatStyle style)
	{
		return style.name().toLowerCase(Locale.ROOT);
	}

	static String slotName(Slot slot)
	{
		return slot == null ? "?" : slot.name().toLowerCase(Locale.ROOT);
	}

	private Comparator<ItemFacts> bySlotThenScore(CombatStyle style)
	{
		List<Slot> order = settings.getSlotOrder();
		return Comparator.<ItemFacts>comparingInt(i -> slotRank(order, i))
			.thenComparing(i -> -score(i, style))
			.thenComparing(ItemFacts::getName)
			.thenComparingInt(ItemFacts::getId);
	}

	/** Position of the item's slot in the block order; slots outside the block sort after it. */
	private static int slotRank(List<Slot> order, ItemFacts item)
	{
		int i = order.indexOf(item.getEquip().getSlot());
		return i >= 0 ? i : order.size() + item.getEquip().getSlot().ordinal();
	}

	private static List<Integer> ids(List<ItemFacts> items)
	{
		List<Integer> out = new ArrayList<>();
		for (ItemFacts i : items)
		{
			out.add(i.getId());
		}
		return out;
	}

	public boolean isEmpty()
	{
		for (CombatStyle s : CombatStyle.values())
		{
			if (!best.get(s).isEmpty() || !situational.get(s).isEmpty())
			{
				return false;
			}
		}
		return neutral.isEmpty() && spec.isEmpty() && slayer.isEmpty() && notOwned.isEmpty();
	}

	/**
	 * Top: the best item per slot for each style in 2 column blocks (slots aligned across styles),
	 * with spec weapons in the 2 columns to the right. Below that, everything else goes in full width
	 * rows grouped by style, so no column is left half empty.
	 */
	public Grid build()
	{
		List<Slot> order = settings.getSlotOrder();
		List<CombatStyle> styles = new ArrayList<>(settings.getStyleOrder());
		styles.removeIf(s -> s == CombatStyle.NEUTRAL);
		// most used in the wiki's boss setups first, so e.g. the blowpipe gets a spot next to the best gear
		spec.sort(Comparator.comparingInt((ItemFacts i) -> -popularity(i))
			.thenComparing(i -> styleOf(i.getEquip()))
			.thenComparing(i -> -score(i, styleOf(i.getEquip())))
			.thenComparing(ItemFacts::getName));
		neutral.sort(bySlotThenScore(CombatStyle.NEUTRAL));

		// boss gear: popular wiki picks that aren't best in slot get their own section near the top.
		// Armour sets stay together in the slot grid instead.
		List<ItemFacts> bossPicks = new ArrayList<>();
		java.util.function.Predicate<ItemFacts> isPick = i ->
		{
			String stem = SetColumns.stem(i.getName());
			return isProtected(i) && (stem == null || !setStems.contains(stem));
		};
		for (CombatStyle style : CombatStyle.values())
		{
			List<ItemFacts> sit = situational.get(style);
			sit.stream().filter(isPick).forEach(bossPicks::add);
			sit.removeIf(isPick);
		}
		neutral.stream().filter(isPick).forEach(bossPicks::add);
		neutral.removeIf(isPick);
		if (settings.isMainAccount())
		{
			for (ItemFacts i : notOwned)
			{
				if (isPick.test(i))
				{
					reason(i, "Placeholder of boss gear you sold; " + bossNote(i) + ". Kept near the top so you can buy it back");
					bossPicks.add(i);
				}
			}
			notOwned.removeIf(isPick);
		}

		// void: its own 2 wide block (3 helms, gloves, top, robe, elite top and robe)
		List<ItemFacts> voidPool = new ArrayList<>();
		java.util.function.Predicate<ItemFacts> isVoid = i -> voidCell(i) >= 0;
		voidPool.addAll(neutral.stream().filter(isVoid).collect(java.util.stream.Collectors.toList()));
		voidPool.addAll(bossPicks.stream().filter(isVoid).collect(java.util.stream.Collectors.toList()));
		for (CombatStyle style : CombatStyle.values())
		{
			voidPool.addAll(situational.get(style).stream().filter(isVoid).collect(java.util.stream.Collectors.toList()));
		}
		Integer[] voidCells = new Integer[VOID_CELLS.length];
		List<ItemFacts> voidPlaced = new ArrayList<>();
		voidPool.sort(Comparator.comparingInt(GearPlanner::voidPreference).thenComparingInt(ItemFacts::getCanonicalId));
		for (ItemFacts i : voidPool)
		{
			int c = voidCell(i);
			if (voidCells[c] == null)
			{
				voidCells[c] = i.getId();
				voidPlaced.add(i);
				reason(i, "Void: kept together as one 2x3 block (3 helms, gloves, top and robe)");
			}
		}
		List<List<Integer>> voidRows = new ArrayList<>();
		if (voidPlaced.size() >= 2)
		{
			neutral.removeAll(voidPlaced);
			bossPicks.removeAll(voidPlaced);
			for (CombatStyle style : CombatStyle.values())
			{
				situational.get(style).removeAll(voidPlaced);
			}
			for (int r = 0; r < VOID_CELLS.length / 2; r++)
			{
				if (voidCells[r * 2] != null || voidCells[r * 2 + 1] != null)
				{
					voidRows.add(java.util.Arrays.asList(voidCells[r * 2], voidCells[r * 2 + 1]));
				}
			}
		}

		List<Block> below = new ArrayList<>();
		Grid grid = new Grid();
		// block rows (pairs of slots) that no style has anything for are dropped, so a small bank doesn't get
		// five mostly empty rows; the rows that stay still line up across the styles
		int fullRows = (order.size() + BLOCK_WIDTH - 1) / BLOCK_WIDTH;
		int[] rowAt = new int[fullRows];
		int bestRows = 0;
		for (int r = 0; r < fullRows; r++)
		{
			boolean used = false;
			for (int i = r * BLOCK_WIDTH; i < Math.min(order.size(), (r + 1) * BLOCK_WIDTH); i++)
			{
				for (CombatStyle style : styles)
				{
					used |= best.get(style).containsKey(order.get(i));
				}
			}
			rowAt[r] = used ? bestRows++ : -1;
		}
		int k = 0;
		for (CombatStyle style : styles)
		{
			if (k >= 3)
			{
				break;
			}
			int col0 = (k++) * BLOCK_WIDTH;
			int section = grid.addSection(label(style), rgb(style));
			Map<Slot, ItemFacts> top = best.get(style);
			if (settings.alignGear())
			{
				// every slot at the same spot in every style block, whatever the filler mode
				for (int i = 0; i < order.size(); i++)
				{
					int row = rowAt[i / BLOCK_WIDTH];
					if (row < 0)
					{
						continue;
					}
					ItemFacts item = top.get(order.get(i));
					if (item != null)
					{
						grid.put(row, col0 + i % BLOCK_WIDTH, item.getId(), section);
					}
					else if (!top.isEmpty())
					{
						grid.reserve(row, col0 + i % BLOCK_WIDTH, section);
					}
				}
			}
			else
			{
				List<Integer> bestIds = new ArrayList<>();
				for (Slot sl : order)
				{
					if (top.containsKey(sl))
					{
						bestIds.add(top.get(sl).getId());
					}
				}
				grid.packBlock(col0, BLOCK_WIDTH, 0, bestIds, section);
			}
		}

		// spec weapons, then utility gear, fill the spare columns next to the best gear; the rest go below
		int extraCol = k * BLOCK_WIDTH;
		int extraWidth = Grid.COLUMNS - extraCol;
		int room = extraWidth > 0 ? extraWidth * Math.max(bestRows, grid.height()) : 0;
		int next = 0;
		List<ItemFacts> specTop = spec.subList(0, Math.min(room, spec.size()));
		if (!specTop.isEmpty())
		{
			next = grid.packBlock(extraCol, extraWidth, 0, ids(specTop), grid.addSection("Spec weapons", SPEC_RGB));
		}
		// void next to the best gear when it fits under the spec weapons, otherwise at the start of the area below
		boolean voidOnTop = !voidRows.isEmpty() && extraWidth == 2
			&& next + voidRows.size() <= Math.max(bestRows, grid.height());
		if (voidOnTop)
		{
			int sec = grid.addSection("Void", VOID_RGB);
			for (int r = 0; r < voidRows.size(); r++)
			{
				for (int c = 0; c < 2; c++)
				{
					Integer id = voidRows.get(r).get(c);
					if (id != null)
					{
						grid.put(next + r, extraCol + c, id, sec);
					}
					else
					{
						grid.reserve(next + r, extraCol + c, sec);
					}
				}
			}
			next += voidRows.size();
		}
		int roomLeft = extraWidth > 0 ? extraWidth * (Math.max(bestRows, grid.height()) - next) : 0;
		// set pieces stay with their set in the slot grid below
		List<ItemFacts> neutralLoose = new ArrayList<>();
		List<ItemFacts> neutralSets = new ArrayList<>();
		for (ItemFacts i : neutral)
		{
			String stem = SetColumns.stem(i.getName());
			(stem != null && visualSetStems.contains(stem) ? neutralSets : neutralLoose).add(i);
		}
		List<ItemFacts> neutralTop = neutralLoose.subList(0, Math.max(0, Math.min(roomLeft, neutralLoose.size())));
		if (!neutralTop.isEmpty())
		{
			grid.packBlock(extraCol, extraWidth, next, ids(neutralTop), grid.addSection("Utility gear", NEUTRAL_RGB));
		}
		if (!voidOnTop && !voidRows.isEmpty())
		{
			// boss gear in 6 columns with the 2 wide void block at its right edge
			Block boss = bossGearBlock(bossPicks, styles, Grid.COLUMNS - 2);
			Block voidBlock = Block.rows("Void", VOID_RGB, voidRows);
			below.add(Block.columns("Boss gear & void", java.util.Arrays.asList(boss, voidBlock),
				new int[]{Grid.COLUMNS - 2, 2}));
		}
		else
		{
			below.add(bossGearBlock(bossPicks, styles, Grid.COLUMNS));
		}
		below.add(itemsBlock("Spec weapons", SPEC_RGB, spec.subList(specTop.size(), spec.size())));
		List<ItemFacts> neutralBelow = new ArrayList<>(neutralLoose.subList(neutralTop.size(), neutralLoose.size()));
		neutralBelow.addAll(neutralSets);

		// everything else: situational gear of every style, leftover utility gear, unowned placeholders
		List<ItemFacts> rest = new ArrayList<>();
		for (CombatStyle style : styles)
		{
			rest.addAll(situational.get(style));
		}
		rest.addAll(neutralBelow);
		rest.addAll(notOwned);
		List<Section> sections = new ArrayList<>();
		for (CombatStyle style : styles)
		{
			sections.add(new Section(label(style) + " (situational)", rgb(style)));
		}
		sections.add(new Section("Utility gear", NEUTRAL_RGB));
		sections.add(new Section("Placeholders (not owned)", NOT_OWNED_RGB));
		java.util.Set<ItemFacts> unowned = new java.util.HashSet<>(notOwned);
		java.util.function.ToIntFunction<ItemFacts> sectionOf = i ->
		{
			if (unowned.contains(i))
			{
				return sections.size() - 1;
			}
			int idx = styles.indexOf(styleOf(i));
			return idx >= 0 ? idx : sections.size() - 2;
		};
		// sets left to right: by section (style order, then utility, then not owned), strongest first
		Comparator<ItemFacts> singles = Comparator.<ItemFacts>comparingInt(sectionOf)
			.thenComparing(i -> -score(i, styleOf(i) == CombatStyle.NEUTRAL ? CombatStyle.NEUTRAL : styleOf(i)))
			.thenComparing(ItemFacts::getName);

		if (settings.shapedBlocks())
		{
			// one grid where every row is a slot: sets stand as columns, single pieces fill their slot's row
			// sets stand as columns (head to feet, no holes); single pieces fill the space under shorter sets
			SetColumns.SlotGrid slotGrid = SetColumns.compactSets("Sets", NEUTRAL_RGB, rest,
				Comparator.comparingInt((List<ItemFacts> set) -> sectionOf.applyAsInt(set.get(0)))
					.thenComparingDouble(set -> -set.stream().mapToDouble(i -> score(i, styleOf(i))).sum()),
				Comparator.comparingInt((ItemFacts i) -> SetColumns.ROW_ORDER.indexOf(i.getEquip().getSlot()))
					.thenComparing(singles),
				sectionOf, sections);
			below.add(slotGrid.getBlock());
			List<ItemFacts> overflow = new ArrayList<>(slotGrid.getOverflow());
			// pieces that didn't fit a set row: packed tight, by slot so helms, bodies... still sit together,
			// each keeping its own colour (melee / ranged / magic / utility / placeholder)
			overflow.sort(Comparator.comparingInt((ItemFacts i) -> SetColumns.ROW_ORDER.indexOf(i.getEquip().getSlot()))
				.thenComparing(singles));
			below.add(sectionedRows("Other gear", NEUTRAL_RGB, overflow, sectionOf, sections));
		}
		else
		{
			for (CombatStyle style : styles)
			{
				List<ItemFacts> sit = new ArrayList<>(situational.get(style));
				sit.sort(bySlotThenScore(style));
				below.add(itemsBlock(label(style) + " (situational)", rgb(style), sit));
			}
			below.add(itemsBlock("Utility gear", NEUTRAL_RGB, neutralBelow));
			notOwned.sort(Comparator.comparing((ItemFacts i) -> styleOf(i)).thenComparing(bySlotThenScore(CombatStyle.NEUTRAL)));
			below.add(itemsBlock("Placeholders (not owned)", NOT_OWNED_RGB, notOwned));
		}

		List<Slot> slotOrder = settings.getSlotOrder();
		slayer.sort(Comparator.<ItemFacts>comparingInt(i -> i.getEquip() == null ? 99 : slotRank(slotOrder, i))
			.thenComparing(ItemFacts::getName));
		below.add(itemsBlock("Slayer", SLAYER_RGB, slayer));

		Grid lower = Block.layout(below, settings.rowPolicy());
		if (grid.height() == 0)
		{
			return lower;
		}
		grid.appendBelow(lower);
		return grid;
	}

	/** Items packed 8 per row, each cell coloured by its own section. */
	private static Block sectionedRows(String name, int rgb, List<ItemFacts> items,
		java.util.function.ToIntFunction<ItemFacts> sectionOf, List<Section> sections)
	{
		return sectionedRows(name, rgb, items, sectionOf, sections, Grid.COLUMNS);
	}

	private static Block sectionedRows(String name, int rgb, List<ItemFacts> items,
		java.util.function.ToIntFunction<ItemFacts> sectionOf, List<Section> sections, int width)
	{
		List<List<Integer>> rows = new ArrayList<>();
		List<List<Integer>> secs = new ArrayList<>();
		for (int start = 0; start < items.size(); start += width)
		{
			List<Integer> row = new ArrayList<>();
			List<Integer> sec = new ArrayList<>();
			for (ItemFacts i : items.subList(start, Math.min(items.size(), start + width)))
			{
				row.add(i.getId());
				sec.add(sectionOf.applyAsInt(i));
			}
			rows.add(row);
			secs.add(sec);
		}
		return Block.rows(name, rgb, rows, secs, sections);
	}

	/** Boss gear grouped by style (owned first, then placeholders to buy back), most recommended first. */
	private Block bossGearBlock(List<ItemFacts> picks, List<CombatStyle> styles, int width)
	{
		List<Section> sections = new ArrayList<>();
		for (CombatStyle style : styles)
		{
			sections.add(new Section(label(style) + " boss gear", rgb(style)));
		}
		sections.add(new Section("Utility boss gear", NEUTRAL_RGB));
		sections.add(new Section("Boss gear to buy back (placeholders)", NOT_OWNED_RGB));
		java.util.function.ToIntFunction<ItemFacts> sectionOf = i ->
		{
			if (!i.isOwned())
			{
				return sections.size() - 1;
			}
			int idx = styles.indexOf(styleOf(i));
			return idx >= 0 ? idx : sections.size() - 2;
		};
		List<ItemFacts> sorted = new ArrayList<>(picks);
		sorted.sort(Comparator.comparingInt(sectionOf).thenComparingInt(i -> -popularity(i)).thenComparing(ItemFacts::getName));
		return sectionedRows("Boss gear", NEUTRAL_RGB, sorted, sectionOf, sections, width);
	}

	private static Block itemsBlock(String name, int rgb, List<ItemFacts> items)
	{
		Block b = new Block(name, rgb);
		for (ItemFacts i : items)
		{
			b.add(i.getId());
		}
		return b;
	}

	private static String label(CombatStyle s)
	{
		switch (s)
		{
			case MELEE:
				return "Melee";
			case RANGED:
				return "Ranged";
			case MAGIC:
				return "Magic";
			default:
				return "Utility gear";
		}
	}

	private static int rgb(CombatStyle s)
	{
		switch (s)
		{
			case MELEE:
				return MELEE_RGB;
			case RANGED:
				return RANGED_RGB;
			case MAGIC:
				return MAGIC_RGB;
			default:
				return NEUTRAL_RGB;
		}
	}
}
