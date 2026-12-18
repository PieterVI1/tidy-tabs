package com.tidytabs.layout;

import com.tidytabs.layout.Classifier.Group;
import com.tidytabs.layout.Classifier.Placement;
import com.tidytabs.model.ItemFacts;
import java.util.ArrayList;
import java.util.Set;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lombok.Value;

/** Turns the items in a bank into a planned layout for every managed tab. */
public final class LayoutEngine
{
	private LayoutEngine()
	{
	}

	@Value
	@lombok.AllArgsConstructor
	public static class Plan
	{
		/** Planned tabs, ordered by tab number. */
		List<TabLayout> tabs;
		/** Bank item id -> planned tab number (0 = main tab / not managed). */
		Map<Integer, Integer> tabOfItem;
		/** Bank item id -> why it was put where it is (shown when hovering the preview). */
		Map<Integer, String> reasons;
		/** Bank item id -> debug details (lines separated by \n). */
		Map<Integer, String> debug;
		/** How many bank items each group holds (combat gear and its slayer block count as GEAR). */
		Map<Group, Integer> groupSizes;

		public Plan(List<TabLayout> tabs, Map<Integer, Integer> tabOfItem, Map<Integer, String> reasons,
			Map<Integer, String> debug)
		{
			this(tabs, tabOfItem, reasons, debug, Collections.emptyMap());
		}

		public TabLayout tab(int number)
		{
			for (TabLayout t : tabs)
			{
				if (t.getTab() == number)
				{
					return t;
				}
			}
			return null;
		}
	}

	/** Items the gear tab plans: the combat gear that stays, plus the slayer block. */
	private static int gearItems(List<ItemFacts> gearPool, GearPlanner gear)
	{
		java.util.Set<ItemFacts> gone = new java.util.HashSet<>(gear.getReleased());
		gone.addAll(gear.getOutclassed());
		int n = 0;
		for (ItemFacts i : gearPool)
		{
			n += gone.contains(i) ? 0 : 1;
		}
		return n + gear.getSlayerCount();
	}

	private static final int[] PALETTE = {
		0xE67E22, 0x1ABC9C, 0x3498DB, 0xE74C3C, 0x9B59B6, 0xF1C40F, 0x2ECC71, 0xD35400, 0x16A085, 0x8E44AD,
	};

	public static Plan plan(List<ItemFacts> bank, LayoutSettings settings)
	{
		bank = new ArrayList<>(withoutMembersSuffix(bank));
		// the plan must not depend on where items sit now: the guide re-plans after every drag, and a tie broken
		// by bank order (platelegs vs plateskirt, which of two better items outclasses a third) flips as soon as
		// the player moves one of them, so the guide would chase its own tail
		bank.sort(Comparator.comparingInt(ItemFacts::getId).thenComparing(ItemFacts::isPlaceholder));
		GearPlanner gear = new GearPlanner(settings);
		List<ItemFacts> gearPool = new ArrayList<>();
		List<ItemFacts> others = new ArrayList<>();
		for (ItemFacts item : bank)
		{
			if (item.isFiller())
			{
				continue;
			}
			boolean combat = item.getEquip() != null && item.getEquip().getSlot() != null
				&& (item.getEquip().isCombatRelevant() || GearPlanner.isStatlessGear(item));
			String lower = item.getName().toLowerCase(java.util.Locale.ROOT);
			// plain battlestaffs and unenchanted jewellery are crafting materials, even with a few bonuses
			boolean material = Classifier.CRAFTING_SUPPLIES.contains(lower) || Classifier.isUnenchantedJewellery(lower);
			if (combat && !material && !item.hasTag("tool") && !Classifier.isSlayerItem(item) && !Classifier.isSkillCape(item)
				&& !Classifier.isGraceful(item) && Classifier.outfitSkill(item) == null && !Classifier.isSkillingWearable(item))
			{
				gearPool.add(item);
			}
			else
			{
				others.add(item);
			}
		}
		gear.plan(gearPool);
		others.addAll(gear.getReleased());
		Map<Integer, String> reasons = new HashMap<>(gear.getReasons());

		Map<Group, List<ItemFacts>> groups = new EnumMap<>(Group.class);
		Map<ItemFacts, String> keys = new HashMap<>();
		for (ItemFacts item : others)
		{
			Placement p = Classifier.classify(item, settings);
			p = new Placement(Classifier.clueOverride(p.getGroup(), item), p.getKey());
			if (p.getGroup() == Group.SLAYER)
			{
				gear.addSlayer(item);
				continue;
			}
			groups.computeIfAbsent(p.getGroup(), g -> new ArrayList<>()).add(item);
			keys.put(item, p.getKey());
			String why = Classifier.reason(item, p.getGroup(), settings);
			reasons.merge(item.getId(), why, (gearWhy, groupWhy) -> gearWhy + "; " + groupWhy);
		}
		for (ItemFacts item : gear.getOutclassed())
		{
			Group g = Classifier.clueOverride(Classifier.dropGroup(item, settings), item);
			groups.computeIfAbsent(g, x -> new ArrayList<>()).add(item);
			keys.put(item, item.getName());
			reasons.merge(item.getId(), Classifier.reason(item, g, settings), (gearWhy, groupWhy) -> gearWhy + "; " + groupWhy);
		}

		moveToHouse(groups, keys, reasons, settings);
		// counted now: potion recipe rows take herbs and secondaries out of their groups further on
		Map<Group, Integer> groupSizes = new EnumMap<>(Group.class);
		groups.forEach((g, list) -> groupSizes.put(g, list.size()));
		groupSizes.put(Group.GEAR, gearItems(gearPool, gear));

		LayoutProfile profile = settings.getProfile().normalized();
		Grid gearGrid = gear.build();
		// potions first: recipe rows take herbs, unf potions and secondaries out of their groups and the food
		// row takes the best food, so none of those may already sit in another block
		LayoutProfile.TabSpec potionTab = profile.tabOf(Group.POTIONS);
		List<Block> potions = potionTab == null ? Collections.emptyList()
			: potionBlocks(groups, keys, settings, reasons, potionTab.contains(Group.FOOD));

		List<TabLayout> tabs = new ArrayList<>();
		int realTab = Math.max(1, settings.getFirstTab());
		for (LayoutProfile.TabSpec t : profile.getTabs())
		{
			Grid g = buildTab(t, gearGrid, potions, groups, keys, settings);
			if (g.height() == 0)
			{
				continue;
			}
			if (realTab > 9)
			{
				break;
			}
			tabs.add(g.toLayout(realTab++, t.getName()));
		}
		// the main (untabbed) area is arranged last, once everything else has moved out of it
		Grid main = buildTab(profile.getMain(), gearGrid, potions, groups, keys, settings);
		if (settings.isManageMainTab() && main.height() > 0)
		{
			tabs.add(main.toLayout(0, profile.getMain().getName()));
		}

		Map<Integer, Integer> tabOfItem = new HashMap<>();
		for (TabLayout layout : tabs)
		{
			for (int id : layout.getCells())
			{
				if (id != TabLayout.FILLER)
				{
					tabOfItem.put(id, layout.getTab());
				}
			}
		}
		for (ItemFacts item : bank)
		{
			if (!item.isFiller())
			{
				tabOfItem.putIfAbsent(item.getId(), 0);
			}
		}
		Map<Integer, String> debug = new HashMap<>();
		for (ItemFacts item : bank)
		{
			if (item.isFiller())
			{
				continue;
			}
			String general = String.format("Item %d%s, qty %,d, GE %,d gp, alch %,d gp, wiki tags %s", item.getId(),
				item.getCanonicalId() != item.getId() ? " (real " + item.getCanonicalId() + ")" : "",
				item.getQuantity(), item.getGePrice(), item.getHighAlch(), item.getTags().isEmpty() ? "none" : new java.util.TreeSet<>(item.getTags()));
			String gearDebug = gear.getDebug().get(item.getId());
			debug.put(item.getId(), gearDebug == null ? general : general + "\n" + gearDebug);
		}
		return new Plan(tabs, tabOfItem, reasons, debug, groupSizes);
	}

	/**
	 * With house storage hints on: costumes, toys and clue rewards that costume room furniture you can build
	 * holds leave their group for "Fits in your house".
	 */
	private static void moveToHouse(Map<Group, List<ItemFacts>> groups, Map<ItemFacts, String> keys,
		Map<Integer, String> reasons, LayoutSettings settings)
	{
		int level = settings.getHouseStorageLevel();
		if (level < HouseStorage.ROOM_LEVEL)
		{
			return;
		}
		List<ItemFacts> house = new ArrayList<>();
		for (Group g : HouseStorage.FROM)
		{
			List<ItemFacts> items = groups.get(g);
			if (items == null)
			{
				continue;
			}
			for (java.util.Iterator<ItemFacts> it = items.iterator(); it.hasNext(); )
			{
				ItemFacts item = it.next();
				HouseStorage h = HouseStorage.forItem(item, level);
				if (h != null)
				{
					it.remove();
					house.add(item);
					keys.put(item, h.name());
					reasons.put(item.getId(), h.reason());
				}
			}
		}
		if (!house.isEmpty())
		{
			groups.computeIfAbsent(Group.HOUSE, g -> new ArrayList<>()).addAll(house);
		}
	}

	/**
	 * Free-to-play worlds show members items as "Pyromancer garb (Members)". Every name rule (outfits, tools,
	 * levels...) expects the plain name, so the suffix goes before anything looks at the names.
	 */
	static List<ItemFacts> withoutMembersSuffix(List<ItemFacts> bank)
	{
		List<ItemFacts> out = new ArrayList<>(bank.size());
		for (ItemFacts item : bank)
		{
			String n = item.getName();
			out.add(n != null && n.endsWith(" (Members)")
				? item.toBuilder().name(n.substring(0, n.length() - " (Members)".length())).build() : item);
		}
		return out;
	}

	private static final Comparator<ItemFacts> BY_TIER =Comparator.comparingLong((ItemFacts i) -> (long) i.getHighAlch())
		.thenComparing(ItemFacts::getName)
		.thenComparingInt(ItemFacts::getId);

	private static List<ItemFacts> sorted(Map<Group, List<ItemFacts>> groups, Group g, Comparator<ItemFacts> cmp)
	{
		List<ItemFacts> list = new ArrayList<>(groups.getOrDefault(g, Collections.emptyList()));
		list.sort(cmp);
		if (g == Group.SECONDARIES)
		{
			// bird nests right behind the crushed nests they turn into
			List<ItemFacts> nests = new ArrayList<>();
			for (ItemFacts i : list)
			{
				if (i.getName().toLowerCase(java.util.Locale.ROOT).startsWith("bird nest"))
				{
					nests.add(i);
				}
			}
			int crushed = -1;
			for (int i = 0; i < list.size(); i++)
			{
				if (list.get(i).getName().equalsIgnoreCase("crushed nest"))
				{
					crushed = i;
				}
			}
			if (crushed >= 0 && !nests.isEmpty())
			{
				ItemFacts anchor = list.get(crushed);
				list.removeAll(nests);
				list.addAll(list.indexOf(anchor) + 1, nests);
			}
		}
		return list;
	}

	private static Block block(Group g, int rgb, List<ItemFacts> items)
	{
		Block b = new Block(g.getLabel(), rgb);
		for (ItemFacts i : items)
		{
			b.add(i.getId());
		}
		return b;
	}

	/** Sort order inside a group. */
	private static Comparator<ItemFacts> order(Group g, Map<ItemFacts, String> keys)
	{
		switch (g)
		{
			case ALCHABLES:
				return Comparator.comparingLong((ItemFacts i) -> -(long) i.getHighAlch()).thenComparing(ItemFacts::getName);
			case DROPS:
				return Comparator.comparingLong((ItemFacts i) -> -i.getGePrice()).thenComparing(ItemFacts::getName);
			case PLANKS:
				// planks by value, the nails you build them with right behind them (bronze ... rune)
				return Comparator.comparing((ItemFacts i) -> "nails".equals(keys.get(i)))
					.thenComparingInt(i -> "nails".equals(keys.get(i)) ? metalRank(i.getName()) : 0).thenComparing(BY_TIER);
			case HIDES:
				// hides and leather, then bear and wolf fur
				return Comparator.comparing((ItemFacts i) -> Classifier.isFur(i.getName().toLowerCase(java.util.Locale.ROOT)))
					.thenComparing(BY_TIER);
			case HUNTER:
				// the meat, then the furs, each by Hunter level, then spikes, feathers, antlers...
				return Comparator.comparingInt((ItemFacts i) -> Classifier.HUNTER_MATERIAL.equals(keys.get(i)) ? 2
						: Classifier.isFur(i.getName().toLowerCase(java.util.Locale.ROOT)) ? 1 : 0)
					.thenComparingInt(i -> Levels.hunter(i.getName())).thenComparing(BY_TIER);
			case HERBS_GRIMY:
			case HERBS_CLEAN:
				return Comparator.comparingInt((ItemFacts i) -> Levels.herb(i.getName())).thenComparing(BY_TIER);
			case SEEDS:
			case SAPLINGS:
				// by type (herb, allotment, flower, ...), each type by Farming level
				return Comparator.comparingInt((ItemFacts i) -> Levels.seedType(i.getName()))
					.thenComparingInt(i -> Levels.seedLevel(i.getName())).thenComparing(BY_TIER);
			case CRAFTING:
				// fletching materials (bow strings, shafts, unfinished bolts...) together after the other crafting supplies
				// unenchanted jewellery in between
				return Comparator.comparingInt((ItemFacts i) -> Classifier.FLETCHING.equals(keys.get(i)) ? 2
					: Classifier.JEWELLERY.equals(keys.get(i)) ? 1 : 0).thenComparing(BY_TIER);
			case HOUSE:
				// per furniture (wardrobe, fancy dress box, armour case...), one outfit's pieces together
				return Comparator.comparingInt((ItemFacts i) -> HouseStorage.valueOf(keys.get(i)).ordinal())
					.thenComparing(i -> String.valueOf(SetColumns.stem(i.getName())))
					.thenComparingInt(i -> i.getEquip() == null ? 99 : SetColumns.ROW_ORDER.indexOf(i.getEquip().getSlot()))
					.thenComparing(ItemFacts::getName);
			case FOOD:
				// healing fish best first, then the rest by GE price (closer to how much it heals than the alch value)
				return Comparator.comparingInt((ItemFacts i) -> fishRank(i.getName()))
					.thenComparingLong(i -> -i.getGePrice()).thenComparing(ItemFacts::getName);
			case CLUE_ITEMS:
				return Comparator.comparingInt(Classifier::clueTierRank).thenComparing(ItemFacts::getName);
			case ELEMENTAL_STAFFS:
				// air, water, earth, fire, then combination staffs; staff, battlestaff, mystic staff per element
				return Comparator.comparingInt((ItemFacts i) -> Classifier.elementalStaffRank(i.getName()))
					.thenComparing(ItemFacts::getName);
			case SAILING:
				// repair kits, cannonballs, salvage, ship parts, paints, the rest; cheapest (lowest tier) first
				return Comparator.comparingInt((ItemFacts i) -> Classifier.SAILING_KINDS.indexOf(keys.get(i)))
					.thenComparing(BY_TIER);
			case CURRENCY:
				// coins first, then platinum tokens, then the rest by name
				return Comparator.comparingInt((ItemFacts i) -> currencyRank(i.getName())).thenComparing(ItemFacts::getName);
			case AMMO:
				// per kind, best first: highest ranged strength, plain bolts before their enchanted versions
				return Comparator.comparingInt(LayoutEngine::ammoKind)
					.thenComparingInt(i -> i.getEquip() == null ? 0 : -i.getEquip().getRstr())
					.thenComparing(i -> i.getName().toLowerCase(java.util.Locale.ROOT).contains("(e)"))
					.thenComparing(ItemFacts::getName);
			case TELEPORT_JEWELLERY:
				return Comparator.comparing((ItemFacts i) -> keys.get(i)).thenComparing(BY_TIER);
			case CLUES:
				// scroll boxes keep a placeholder, clue scrolls don't: boxes first, the actual clues last
				// a challenge scroll is one step of its clue: it counts as that clue, by tier (beginner ... master)
				return Comparator.comparingInt((ItemFacts i) -> clueRank(i.getName()))
					.thenComparingInt(i -> clueTier(i.getName())).thenComparing(ItemFacts::getName);
			case TELEPORT_TABLETS:
			case TELEPORT_SCROLLS:
			case TELEPORT_OTHER:
			case TRASH:
			case OTHER:
			case QUEST:
			case PETS:
				return Comparator.comparing(ItemFacts::getName).thenComparingInt(ItemFacts::getId);
			default:
				return BY_TIER;
		}
	}

	/** Position in {@link PotionHalves#FISH} (blighted fish as their normal kind), after them when not listed. */
	private static int fishRank(String name)
	{
		String n = name.toLowerCase(java.util.Locale.ROOT).replaceFirst("^blighted ", "");
		int i = PotionHalves.FISH.indexOf(n);
		return i >= 0 ? i : PotionHalves.FISH.size();
	}

	private static final List<String> CLUE_TIER_NAMES =Arrays.asList("beginner", "easy", "medium", "hard", "elite", "master");

	/** Tier from the name, "(elite)" -> 4; no tier after all of them. */
	private static int clueTier(String name)
	{
		String n = name.toLowerCase(java.util.Locale.ROOT);
		for (int t = 0; t < CLUE_TIER_NAMES.size(); t++)
		{
			if (n.contains("(" + CLUE_TIER_NAMES.get(t) + ")"))
			{
				return t;
			}
		}
		return CLUE_TIER_NAMES.size();
	}

	private static int clueRank(String name)
	{
		String n = name.toLowerCase(java.util.Locale.ROOT);
		if (n.startsWith("scroll box"))
		{
			return 0;
		}
		if (n.startsWith("clue scroll") || n.startsWith("torn clue scroll") || n.startsWith("challenge scroll"))
		{
			return 2;
		}
		return 1;
	}

	private static final List<String> METALS = Arrays.asList("bronze", "iron", "steel", "black", "mithril", "adamant", "rune");

	/** Bronze 0 ... rune 6 by the name's first word; anything else after them. */
	private static int metalRank(String name)
	{
		String n = name.toLowerCase(java.util.Locale.ROOT);
		for (int m = 0; m < METALS.size(); m++)
		{
			if (n.startsWith(METALS.get(m)))
			{
				return m;
			}
		}
		return METALS.size();
	}

	private static int currencyRank(String name)
	{
		String n = name.toLowerCase(java.util.Locale.ROOT);
		// boss and chest keys together after the other currencies
		return n.equals("coins") ? 0 : n.equals("platinum token") ? 1 : Classifier.ACCESS_KEYS.contains(n) ? 3 : 2;
	}

	/** Built together when they share a tab: currency | graceful | pets columns. */
	private static final Set<Group> MAIN_COLUMNS = EnumSet.of(Group.CURRENCY, Group.GRACEFUL, Group.PETS);
	private static final int CLUES_RGB = 0xD4AC0D;
	/** Built together as one section per skill (sailing supplies as the sailing section). */
	private static final Set<Group> SKILLING = EnumSet.of(Group.SKILLING_OUTFITS, Group.TOOLS, Group.SKILLING_JEWELLERY,
		Group.SAILING);

	/** One tab of the profile: its groups in order, the gear planner's grid where the combat gear goes. */
	private static Grid buildTab(LayoutProfile.TabSpec tab, Grid gearGrid, List<Block> potions,
		Map<Group, List<ItemFacts>> groups, Map<ItemFacts, String> keys, LayoutSettings s)
	{
		FillerMode.RowPolicy policy = s.rowPolicy(tab);
		Grid out = new Grid();
		List<Block> pending = new ArrayList<>();
		Set<Group> done = EnumSet.noneOf(Group.class);
		int color = 0;
		for (LayoutProfile.GroupSpec spec : tab.getGroups())
		{
			Group g = spec.getGroup();
			if (g == Group.GEAR)
			{
				out = stack(out, Block.layout(pending, policy));
				pending.clear();
				out = stack(out, gearGrid);
				continue;
			}
			int rgb = PALETTE[color++ % PALETTE.length];
			if (done.contains(g))
			{
				continue;
			}
			List<Block> made = blocksFor(spec, tab, rgb, done, potions, groups, keys, s);
			if (s.shapedBlocks() && spec.getNewRow() == LayoutProfile.NewRow.NEVER && !made.isEmpty())
			{
				made.get(0).continueRow();
			}
			else if (s.shapedBlocks() && spec.getNewRow() != LayoutProfile.NewRow.DEFAULT && !made.isEmpty())
			{
				made.get(0).newRow(spec.getNewRow() == LayoutProfile.NewRow.ALWAYS);
			}
			pending.addAll(made);
		}
		return stack(out, Block.layout(pending, policy));
	}

	/** {@code below} under {@code top}; either may be empty. */
	private static Grid stack(Grid top, Grid below)
	{
		if (below.height() == 0)
		{
			return top;
		}
		if (top.height() == 0)
		{
			return below;
		}
		top.appendBelow(below);
		return top;
	}

	/** Only the given groups, and only those the tab holds. */
	private static Map<Group, List<ItemFacts>> only(Map<Group, List<ItemFacts>> groups, LayoutProfile.TabSpec tab,
		Set<Group> wanted)
	{
		Map<Group, List<ItemFacts>> out = new EnumMap<>(Group.class);
		for (Group g : wanted)
		{
			if (tab.contains(g) && groups.containsKey(g))
			{
				out.put(g, groups.get(g));
			}
		}
		return out;
	}

	/** The pair a group belongs to as {upper, lower}, or null. */
	private static Group[] pair(Group g)
	{
		for (Map.Entry<Group, Group> e : LayoutProfile.PAIRS.entrySet())
		{
			if (e.getKey() == g || e.getValue() == g)
			{
				return new Group[]{e.getKey(), e.getValue()};
			}
		}
		return null;
	}

	/**
	 * The blocks of one group, with its special shape. Groups that are built together with another one
	 * (runes with ammo, skilling sections, the main tab columns, lined-up pairs) are added to {@code done}.
	 */
	private static List<Block> blocksFor(LayoutProfile.GroupSpec spec, LayoutProfile.TabSpec tab, int rgb, Set<Group> done,
		List<Block> potions, Map<Group, List<ItemFacts>> groups, Map<ItemFacts, String> keys, LayoutSettings s)
	{
		Group g = spec.getGroup();
		boolean shaped = s.shapedBlocks();
		if (shaped && MAIN_COLUMNS.contains(g) && tab.contains(Group.CURRENCY))
		{
			List<Block> main = mainTab(only(groups, tab, MAIN_COLUMNS), keys);
			if (main != null)
			{
				done.addAll(MAIN_COLUMNS);
				if (tab.contains(Group.CLUES) && !done.contains(Group.CLUES))
				{
					// clues carry on right behind the last currency item
					done.add(Group.CLUES);
					main = new ArrayList<>(main);
					main.get(0).flowAfterFirst();
					main.add(1, block(Group.CLUES, CLUES_RGB, sorted(groups, Group.CLUES, order(Group.CLUES, keys))));
				}
				return main;
			}
		}
		if (shaped && SKILLING.contains(g))
		{
			// one section per skill: outfit, tools and skilling wearables together
			done.addAll(SKILLING);
			Map<Group, List<ItemFacts>> skilling = only(groups, tab, SKILLING);
			if (skilling.containsKey(Group.SAILING))
			{
				skilling.put(Group.SAILING, sorted(groups, Group.SAILING, order(Group.SAILING, keys)));
			}
			return Collections.singletonList(SkillingTab.build(skilling, keys, s.getSkillColumns()));
		}
		Group[] pair = pair(g);
		if (pair != null && tab.contains(pair[0]) && tab.contains(pair[1]) && s.pairTiers(tab)
			&& tab.getGroups().get(tab.indexOf(pair[0])).isLineUp())
		{
			done.add(pair[0]);
			done.add(pair[1]);
			return Collections.singletonList(pairedBlock(pair[0].getLabel() + " / " + pair[1].getLabel().toLowerCase(), rgb,
				groups.getOrDefault(pair[0], Collections.emptyList()),
				groups.getOrDefault(pair[1], Collections.emptyList()), keys));
		}
		switch (g)
		{
			case AMMO:
			case RUNES:
				if (!shaped)
				{
					return Collections.singletonList(block(g, g == Group.AMMO ? 0xCA6F1E : 0x5DADE2, sorted(groups, g, order(g, keys))));
				}
				done.add(Group.AMMO);
				done.add(Group.RUNES);
				return ammoAndRunes(groups, keys, tab.contains(Group.AMMO), tab.contains(Group.RUNES));
			case TOOLS:
			{
				// one run per skill (pickaxes, axes, fishing gear, farming tools...), best tool first
				Block tools = new Block(g.getLabel(), rgb);
				Map<String, List<ItemFacts>> bySkill = new TreeMap<>(Comparator.comparingInt(Classifier.TOOL_SKILLS::indexOf));
				for (ItemFacts i : groups.getOrDefault(g, Collections.emptyList()))
				{
					bySkill.computeIfAbsent(keys.get(i), k -> new ArrayList<>()).add(i);
				}
				for (List<ItemFacts> run : bySkill.values())
				{
					run.sort(BY_TIER.reversed()); // best tool first
					List<Integer> ids = new ArrayList<>();
					run.forEach(i -> ids.add(i.getId()));
					tools.addUnit(ids);
				}
				return Collections.singletonList(tools);
			}
			case POTIONS:
				return new ArrayList<>(potions);
			case SKILL_CAPES:
				return Collections.singletonList(shaped ? capeBlock(groups.getOrDefault(g, Collections.emptyList()), keys)
					: block(g, rgb, sorted(groups, g, Comparator.comparing(ItemFacts::getName))));
			case OUTFITS:
			{
				// a less used tab: no 2x3 blocks (mostly half empty for hat/top/legs costumes); just keep the
				// pieces of one outfit next to each other, head to feet
				List<ItemFacts> items = new ArrayList<>(groups.getOrDefault(g, Collections.emptyList()));
				// mounted heads (trophies) after the wearables
				items.sort(Comparator.comparing((ItemFacts i) -> "trophy".equals(keys.get(i)))
					.thenComparing(i -> String.valueOf(SetColumns.stem(i.getName())))
					.thenComparingInt(i -> i.getEquip() == null ? 99 : SetColumns.ROW_ORDER.indexOf(i.getEquip().getSlot()))
					.thenComparing(ItemFacts::getName));
				return Collections.singletonList(block(g, rgb, items));
			}
			case GRACEFUL:
				if (shaped)
				{
					// 2 wide x 3 tall per outfit (head | cape, body | hands, legs | feet)
					SetColumns.SlotGrid outfits = SetColumns.outfitBlocks(g.getLabel(), rgb,
						groups.getOrDefault(g, Collections.emptyList()),
						Comparator.comparingInt((List<ItemFacts> set) -> Classifier.CAPE_ORDER.indexOf(keys.get(set.get(0))))
							.thenComparing(set -> SetColumns.stem(set.get(0).getName())));
					List<ItemFacts> rest = new ArrayList<>(outfits.getOverflow());
					rest.sort(Comparator.comparing(ItemFacts::getName));
					return Arrays.asList(outfits.getBlock(), block(g, rgb, rest));
				}
				break;
			default:
				break;
		}
		return Collections.singletonList(block(g, rgb, sorted(groups, g, order(g, keys))));
	}

	/** Runes on the right (5 wide), one row per type with the rune pouch first; ammo in the 3 columns left. */
	private static List<Block> ammoAndRunes(Map<Group, List<ItemFacts>> groups, Map<ItemFacts, String> keys,
		boolean withAmmo, boolean withRunes)
	{
		Block ammo = withAmmo ? block(Group.AMMO, 0xCA6F1E, sorted(groups, Group.AMMO, order(Group.AMMO, keys)))
			: new Block(Group.AMMO.getLabel(), 0xCA6F1E);
		List<ItemFacts> runeItems = withRunes ? groups.getOrDefault(Group.RUNES, Collections.emptyList())
			: Collections.emptyList();
		if (runeItems.isEmpty())
		{
			return Collections.singletonList(ammo);
		}
		int width = RuneRows.WIDTH;
		List<List<Integer>> runeRows = new ArrayList<>();
		int firstLoose = RuneRows.rows(runeItems, width, runeRows);
		if (ammo.isEmpty())
		{
			return Collections.singletonList(Block.rows(Group.RUNES.getLabel(), 0x5DADE2, runeRows));
		}
		// runes on the right; ammo fills the columns left of them, then carries on full width below.
		// The loose row (body rune, second pouch) sits at the right edge, so the ammo also gets the cells beside it.
		List<List<Integer>> padded = new ArrayList<>();
		List<int[]> free = new ArrayList<>();
		for (int r = 0; r < runeRows.size(); r++)
		{
			int left = Grid.COLUMNS - (r >= firstLoose ? runeRows.get(r).size() : width);
			List<Integer> row = new ArrayList<>(Collections.nCopies(left, (Integer) null));
			row.addAll(runeRows.get(r));
			padded.add(row);
			for (int c = 0; c < left; c++)
			{
				free.add(new int[]{r, c});
			}
		}
		return Arrays.asList(Block.rows(Group.RUNES.getLabel(), 0x5DADE2, padded).freeCells(free), ammo);
	}

	/**
	 * Main tab as blocks next to each other instead of full width rows: currencies (coins top-left) in
	 * 4 columns, graceful 2x3 blocks, pets in the columns left. Null when it doesn't fit that way.
	 */
	private static List<Block> mainTab(Map<Group, List<ItemFacts>> groups, Map<ItemFacts, String> keys)
	{
		Block currency = block(Group.CURRENCY, PALETTE[0], sorted(groups, Group.CURRENCY, order(Group.CURRENCY, keys)));
		SetColumns.SlotGrid graceful = SetColumns.outfitBlocks(Group.GRACEFUL.getLabel(), PALETTE[1],
			groups.getOrDefault(Group.GRACEFUL, Collections.emptyList()), Comparator.comparingInt(set -> 0));
		List<ItemFacts> petItems = sorted(groups, Group.PETS, order(Group.PETS, keys));
		List<ItemFacts> loose = new ArrayList<>(graceful.getOverflow());
		Block gracefulBlock = graceful.getBlock();
		int gracefulWidth = gracefulBlock.isEmpty() ? 0 : gracefulBlock.getRows().get(0).size();
		boolean oneBand = gracefulBlock.isEmpty() || gracefulBlock.getRows().size() <= 3;
		int currencyWidth = currency.isEmpty() ? 0 : 4;
		int petWidth = Grid.COLUMNS - currencyWidth - gracefulWidth;
		if (!oneBand || petWidth < 2 && !petItems.isEmpty())
		{
			return null;
		}
		Block pets = block(Group.PETS, 0xE91E63, petItems);
		Block columns = Block.columns("Main tab", Arrays.asList(currency, gracefulBlock, pets),
			new int[]{currencyWidth, gracefulWidth, petWidth});
		// odd graceful pieces (no full outfit) go in a row underneath
		loose.sort(Comparator.comparing(ItemFacts::getName));
		return Arrays.asList(columns, block(Group.GRACEFUL, PALETTE[1], loose));
	}

	private static List<Block> potionBlocks(Map<Group, List<ItemFacts>> groups, Map<ItemFacts, String> keys, LayoutSettings s,
		Map<Integer, String> reasons, boolean withFood)
	{
		List<Block> blocks = new ArrayList<>();
		PotionLayout potionLayout = s.effectivePotionLayout();
		if (potionLayout == PotionLayout.RECIPE_ROWS)
		{
			// pulls herbs, unf potions and secondaries out of the herblore groups, so built before them
			blocks.add(HerbloreRows.build(groups, s.getRecipes(), 0xAF7AC5, reasons));
		}

		List<ItemFacts> potions = groups.getOrDefault(Group.POTIONS, Collections.emptyList());
		boolean columns = potionLayout == PotionLayout.DOSE_COLUMNS || potionLayout == PotionLayout.RECIPE_ROWS;
		if (columns)
		{
			// combat potions on the left half, brews / restores and utility potions on the right half;
			// every potion one row of 4 with each dose in its own column
			// the food row only when the food goes in the same tab
			List<ItemFacts> food = withFood ? groups.getOrDefault(Group.FOOD, new ArrayList<>()) : new ArrayList<>();
			List<ItemFacts> foodRow = PotionHalves.foodRow(food);
			blocks.add(PotionHalves.build(potions, keys, 0xC0392B, 0xAF7AC5, foodRow, 0xE59866));
			return blocks;
		}

		// dense: doses of a potion next to each other, no gaps
		Map<String, List<ItemFacts>> families = new TreeMap<>();
		for (ItemFacts i : potions)
		{
			families.computeIfAbsent(keys.get(i), k -> new ArrayList<>()).add(i);
		}
		Block dense = new Block(Group.POTIONS.getLabel(), 0xAF7AC5);
		for (List<ItemFacts> fam : families.values())
		{
			fam.sort(Comparator.comparingInt((ItemFacts i) -> -Classifier.dose(i.getName())).thenComparing(ItemFacts::getName));
			List<Integer> ids = new ArrayList<>();
			fam.forEach(i -> ids.add(i.getId()));
			dense.addUnit(ids);
		}
		blocks.add(dense);
		return blocks;
	}

	/** Lines up two groups by key (e.g. "ranarr" grimy above "ranarr" clean), ordered by tier. */
	static Block pairedBlock(String name, int rgb, List<ItemFacts> upper, List<ItemFacts> lower, Map<ItemFacts, String> keys)
	{
		Map<String, Long> tier = new HashMap<>();
		Map<String, List<ItemFacts>> up = new LinkedHashMap<>();
		Map<String, List<ItemFacts>> down = new LinkedHashMap<>();
		for (ItemFacts i : upper)
		{
			String k = normalizeKey(keys.get(i));
			up.computeIfAbsent(k, x -> new ArrayList<>()).add(i);
			tier.merge(k, (long) i.getHighAlch(), Math::min);
		}
		for (ItemFacts i : lower)
		{
			String k = normalizeKey(keys.get(i));
			down.computeIfAbsent(k, x -> new ArrayList<>()).add(i);
			tier.merge(k, (long) i.getHighAlch(), Math::min);
		}
		List<String> order = new ArrayList<>(tier.keySet());
		// herbs by Herblore level (other pairs have no level table: all 100, so by value)
		order.sort(Comparator.comparingInt(Levels::herb).thenComparingLong((String k) -> tier.get(k)).thenComparing(k -> k));
		List<Integer> top = new ArrayList<>();
		List<Integer> bottom = new ArrayList<>();
		for (String k : order)
		{
			List<ItemFacts> a = up.getOrDefault(k, Collections.emptyList());
			List<ItemFacts> b = down.getOrDefault(k, Collections.emptyList());
			int n = Math.max(1, Math.max(a.size(), b.size()));
			for (int i = 0; i < n; i++)
			{
				top.add(i < a.size() ? a.get(i).getId() : null);
				bottom.add(i < b.size() ? b.get(i).getId() : null);
			}
		}
		return Block.paired(name, rgb, top, bottom);
	}

	private static String normalizeKey(String key)
	{
		return key == null ? "" : key.trim();
	}

	/** Arrows, then bolts, then thrown weapons, then the rest. */
	private static int ammoKind(ItemFacts i)
	{
		String n = i.getName().toLowerCase(java.util.Locale.ROOT);
		if (n.contains("arrow"))
		{
			return 0;
		}
		if (n.contains("bolt"))
		{
			return 1;
		}
		if (n.contains("javelin"))
		{
			return 2;
		}
		if (n.contains("dart"))
		{
			return 3;
		}
		if (n.contains("knife"))
		{
			return 4;
		}
		if (n.contains("thrownaxe"))
		{
			return 5;
		}
		if (n.contains("chinchompa"))
		{
			return 6;
		}
		return 7;
	}

	/** Skill capes in skill order with each hood directly below its cape. */
	private static Block capeBlock(List<ItemFacts> items, Map<ItemFacts, String> keys)
	{
		List<ItemFacts> capes = new ArrayList<>();
		List<ItemFacts> hoods = new ArrayList<>();
		for (ItemFacts i : items)
		{
			(Classifier.isHood(i) ? hoods : capes).add(i);
		}
		Map<String, List<ItemFacts>> up = new LinkedHashMap<>();
		Map<String, List<ItemFacts>> down = new LinkedHashMap<>();
		for (String k : Classifier.CAPE_ORDER)
		{
			up.put(k, new ArrayList<>());
			down.put(k, new ArrayList<>());
		}
		capes.sort(Comparator.comparing(ItemFacts::getName));
		for (ItemFacts c : capes)
		{
			up.get(keys.get(c)).add(c);
		}
		for (ItemFacts h : hoods)
		{
			down.get(keys.get(h)).add(h);
		}
		List<Integer> top = new ArrayList<>();
		List<Integer> bottom = new ArrayList<>();
		for (String k : Classifier.CAPE_ORDER)
		{
			int n = Math.max(up.get(k).size(), down.get(k).size());
			for (int i = 0; i < n; i++)
			{
				top.add(i < up.get(k).size() ? up.get(k).get(i).getId() : null);
				bottom.add(i < down.get(k).size() ? down.get(k).get(i).getId() : null);
			}
		}
		return Block.paired(Group.SKILL_CAPES.getLabel(), 0xD4AC0D, top, bottom);
	}
}
