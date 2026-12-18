package com.tidytabs;

import com.tidytabs.data.Facts;
import com.tidytabs.data.ItemDatabase;
import com.tidytabs.guide.BankSnapshot;
import com.tidytabs.guide.GuideStep;
import com.tidytabs.guide.MoveGuide;
import com.tidytabs.layout.Classifier;
import com.tidytabs.layout.FillerMode;
import com.tidytabs.layout.LayoutEngine;
import com.tidytabs.layout.LayoutSettings;
import com.tidytabs.layout.TabLayout;
import com.tidytabs.model.ItemFacts;
import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import org.junit.BeforeClass;
import org.junit.Test;

public class LayoutEngineTest
{
	static final int FILLER = 20594;
	static ItemDatabase db;

	// a mid/late game bank, roughly like the screenshot
	static final String[] BANK = {
		// melee
		"Abyssal whip", "Osmumten's fang", "Neitiznot faceguard", "Bandos chestplate", "Bandos tassets",
		"Infernal cape", "Fire cape", "Amulet of torture", "Amulet of glory(4)", "Ferocious gloves", "Primordial boots",
		"Berserker ring (i)", "Avernic defender", "Dragon defender", "Rune scimitar",
		// ranged
		"Toxic blowpipe", "Armadyl helmet", "Armadyl chestplate", "Armadyl chainskirt", "Ava's assembler",
		"Necklace of anguish", "Barrows gloves", "Pegasian boots", "Archers ring (i)", "Rune crossbow",
		"Amethyst arrow", "Ruby dragon bolts (e)", "Dragon dart",
		// magic
		"Trident of the swamp", "Ancestral hat", "Ancestral robe top", "Ancestral robe bottom", "Occult necklace",
		"Imbued saradomin cape", "Tormented bracelet", "Eternal boots", "Seers ring (i)", "Book of the dead",
		"Mystic hat", "Mystic robe top",
		// neutral / spec / slayer
		"Elite void top", "Void knight gloves", "Ring of suffering (i)", "Dragonfire shield", "Slayer helmet (i)",
		"Dragon claws", "Armadyl godsword", "Dragon warhammer", "Enchanted gem", "Bag of salt", "Insulated boots",
		"Nose peg", "Spiny helmet",
		// utility
		"Prayer potion(4)", "Prayer potion(3)", "Super combat potion(4)", "Ranging potion(4)", "Ranging potion(2)",
		"Saradomin brew(4)", "Super restore(4)", "Shark", "Manta ray", "Cooked karambwan", "Ring of dueling(8)",
		"Games necklace(8)", "Teleport to house", "Varrock teleport", "Ectophial", "Law rune", "Nature rune", "Fire rune",
		// skilling
		"Logs", "Oak logs", "Yew logs", "Magic logs", "Oak plank", "Mahogany plank", "Iron ore", "Coal", "Runite ore",
		"Steel bar", "Runite bar", "Grimy ranarr weed", "Ranarr weed", "Grimy snapdragon", "Snapdragon", "Toadflax",
		"Uncut ruby", "Ruby", "Uncut diamond", "Dragon pickaxe", "Rune axe", "Ranarr seed", "Snape grass",
		"Raw shark", "Green dragonhide", "Dragon bones", "Pure essence",
		// drops / misc
		"Rune platebody", "Dragon med helm", "Battlestaff", "Bronze dagger", "Coins", "Clue scroll (hard)",
		"Graceful hood", "Ghostly robe",
	};

	@BeforeClass
	public static void load() throws Exception
	{
		db = ItemDatabase.load(new Gson());
	}

	public static List<ItemFacts> facts(String... names)
	{
		List<ItemFacts> out = new ArrayList<>();
		for (String name : names)
		{
			ItemDatabase.Record rec = db.getByName(name);
			assertNotNull("not in wiki data: " + name, rec);
			int id = idOf(name);
			long ge = rec.tr == 1 ? Math.max(1, rec.ha) : 0;
			out.add(Facts.fromRecord(id, rec, 1, ge));
		}
		return out;
	}

	public static int idOf(String name)
	{
		ItemDatabase.Record rec = db.getByName(name);
		for (int id = 0; id < 40000; id++)
		{
			if (db.get(id) == rec)
			{
				return id;
			}
		}
		throw new AssertionError(name);
	}

	/** Names from bank dumps (placeholder ids aren't in the item database). */
	public static final java.util.Map<Integer, String> names = new java.util.HashMap<>();

	public static String nameOf(int id)
	{
		if (id == TabLayout.FILLER || id == FILLER)
		{
			return "·";
		}
		String dumped = names.get(id);
		if (dumped != null)
		{
			return dumped;
		}
		ItemDatabase.Record r = db.get(id);
		return r == null ? "#" + id : r.n;
	}

	public static void print(TabLayout t)
	{
		System.out.println("=== Tab " + t.getTab() + ": " + t.getTitle() + " (" + t.itemCount() + " items, " + t.fillerCount() + " fillers)");
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < t.getCells().size(); i++)
		{
			String n = nameOf(t.getCells().get(i));
			int sec = t.getCellSections().get(i);
			String tag = sec >= 0 ? t.getSections().get(sec).getName().substring(0, 3) : "   ";
			sb.append(String.format("%-3s:%-20.20s", tag, n));
			sb.append((i + 1) % 8 == 0 ? "\n" : " ");
		}
		System.out.println(sb);
	}

	@Test
	public void plansAndGuideConverges()
	{
		List<ItemFacts> bank = facts(BANK);
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, LayoutSettings.builder().build());
		for (TabLayout t : plan.getTabs())
		{
			print(t);
		}
		// main tab (coins, graceful, clues) is arranged last
		assertEquals(0, plan.getTabs().get(plan.getTabs().size() - 1).getTab());

		TabLayout gear = plan.tab(1);
		// whip/fang style: best melee head is the faceguard and sits top-left of the melee block
		assertEquals(idOf("Neitiznot faceguard"), (int) gear.getCells().get(0));
		// magic block starts at column 2
		assertEquals(idOf("Ancestral hat"), (int) gear.getCells().get(2));
		assertEquals(idOf("Armadyl helmet"), (int) gear.getCells().get(4));

		// simulate: everything starts untabbed + 10 fillers, follow the guide until done
		int fillersNeeded = 0;
		for (TabLayout t : plan.getTabs())
		{
			fillersNeeded += t.fillerCount();
		}
		SimBank sim = new SimBank();
		for (ItemFacts f : bank)
		{
			sim.main.add(f.getId());
		}
		for (int i = 0; i < 10; i++)
		{
			sim.main.add(FILLER);
		}

		int steps = 0;
		boolean askedForFillers = false;
		while (true)
		{
			GuideStep step = MoveGuide.next(sim.snapshot(), plan, FILLER, true);
			if (step.getType() == GuideStep.Type.DONE)
			{
				break;
			}
			if (step.getType() == GuideStep.Type.NEED_FILLERS)
			{
				askedForFillers = true;
				for (int i = 0; i < step.getFillersNeeded(); i++)
				{
					sim.main.add(FILLER);
				}
				continue;
			}
			sim.apply(step);
			assertTrue("guide does not converge", ++steps < 5000);
		}
		assertTrue(askedForFillers || fillersNeeded <= 10);
		System.out.println("Guide finished in " + steps + " drags (" + fillersNeeded + " fillers in plan)");

		// bank now matches plan exactly
		BankSnapshot snap = sim.snapshot();
		for (TabLayout t : plan.getTabs())
		{
			int start = snap.tabStart(t.getTab());
			assertEquals(t.getCells().size(), snap.tabSize(t.getTab()));
			for (int i = 0; i < t.getCells().size(); i++)
			{
				int want = t.getCells().get(i);
				assertEquals(want == TabLayout.FILLER ? FILLER : want, snap.idAt(start + i));
			}
		}

		// a new item arrives: guide should ask for just a couple of moves
		ItemFacts newItem = facts("Ghrazi rapier").get(0);
		List<ItemFacts> bank2 = new ArrayList<>(bank);
		bank2.add(newItem);
		sim.main.add(newItem.getId());
		LayoutEngine.Plan plan2 = LayoutEngine.plan(bank2, LayoutSettings.builder().build());
		int steps2 = 0;
		while (true)
		{
			GuideStep step = MoveGuide.next(sim.snapshot(), plan2, FILLER, true);
			if (step.getType() == GuideStep.Type.DONE)
			{
				break;
			}
			if (step.getType() == GuideStep.Type.NEED_FILLERS)
			{
				sim.main.add(FILLER);
				continue;
			}
			sim.apply(step);
			steps2++;
			assertTrue(steps2 < 500);
		}
		System.out.println("New item 'Ghrazi rapier' handled in " + steps2 + " drags");
	}

	@Test
	public void guideCanDoOneTabAtATime()
	{
		List<ItemFacts> bank = facts(BANK);
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, LayoutSettings.builder().build());
		SimBank sim = new SimBank();
		for (ItemFacts f : bank)
		{
			sim.main.add(f.getId());
		}
		for (int tab = 1; tab <= 2; tab++)
		{
			int steps = 0;
			while (true)
			{
				GuideStep step = MoveGuide.next(sim.snapshot(), plan, FILLER, true, true, 0, tab);
				if (step.getType() == GuideStep.Type.DONE)
				{
					break;
				}
				if (step.getType() == GuideStep.Type.NEED_FILLERS)
				{
					sim.main.add(FILLER);
					continue;
				}
				assertTrue(step.getType() != GuideStep.Type.REORDER_TAB);
				sim.apply(step);
				assertTrue("guide does not converge", ++steps < 3000);
			}
			System.out.println("Tab " + tab + " alone: " + steps + " drags");
		}
		// both tabs match the plan; tab 1 wasn't disturbed while doing tab 2
		BankSnapshot snap = sim.snapshot();
		for (int tab = 1; tab <= 2; tab++)
		{
			TabLayout t = plan.tab(tab);
			int start = snap.tabStart(tab);
			assertEquals(t.getCells().size(), snap.tabSize(tab));
			for (int i = 0; i < t.getCells().size(); i++)
			{
				int want = t.getCells().get(i);
				assertEquals(want == TabLayout.FILLER ? FILLER : want, snap.idAt(start + i));
			}
		}
	}

	/** Minimal bank model with OSRS swap-mode drag semantics. */
	static class SimBank
	{
		final List<List<Integer>> tabs = new ArrayList<>();
		final List<Integer> main = new ArrayList<>();

		BankSnapshot snapshot()
		{
			List<Integer> all = new ArrayList<>();
			int[] sizes = new int[9];
			for (int t = 0; t < tabs.size(); t++)
			{
				all.addAll(tabs.get(t));
				sizes[t] = tabs.get(t).size();
			}
			all.addAll(main);
			return new BankSnapshot(all.stream().mapToInt(Integer::intValue).toArray(), sizes);
		}

		List<Integer> listOf(int tab)
		{
			return tab == 0 ? main : tabs.get(tab - 1);
		}

		void apply(GuideStep step)
		{
			BankSnapshot snap = snapshot();
			int srcTab = snap.tabOf(step.getSourceIndex());
			int srcPos = step.getSourceIndex() - snap.tabStart(srcTab);
			assertEquals(step.getItemId(), (int) listOf(srcTab).get(srcPos));
			if (step.getType() == GuideStep.Type.DRAG_IN_TAB)
			{
				int destPos = step.getTargetIndex() - snap.tabStart(step.getTargetTab());
				assertEquals("swap stays inside one tab", srcTab, step.getTargetTab());
				java.util.Collections.swap(listOf(srcTab), srcPos, destPos);
			}
			else
			{
				int id = listOf(srcTab).remove(srcPos);
				int t = step.getTargetTab();
				if (t > tabs.size())
				{
					assertEquals("can only create the next tab", tabs.size() + 1, t);
					tabs.add(new ArrayList<>());
				}
				listOf(t).add(id);
			}
			// empty tabs disappear
			tabs.removeIf(List::isEmpty);
		}
	}

	@Test
	public void potionsInTwoHalvesWithDoseColumns()
	{
		List<ItemFacts> bank = facts("Prayer potion(4)", "Prayer potion(3)", "Prayer potion(2)", "Prayer potion(1)",
			"Super restore(4)", "Super restore(1)", "Saradomin brew(4)", "Super combat potion(4)",
			"Super combat potion(2)", "Ranging potion(4)", "Stamina potion(4)", "Anti-venom+(4)", "Antidote++(3)");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, LayoutSettings.builder().build());
		TabLayout t = plan.getTabs().get(0);
		print(t);
		List<Integer> c = t.getCells();
		// left half: combat potions; incomplete ones packed without gaps, highest dose first
		assertEquals(idOf("Super combat potion(4)"), (int) c.get(0));
		assertEquals(idOf("Super combat potion(2)"), (int) c.get(1));
		assertEquals(idOf("Ranging potion(4)"), (int) c.get(2));
		// right half: saradomin brew first, then super restore, then the complete prayer potion on its own row
		assertEquals(idOf("Saradomin brew(4)"), (int) c.get(4));
		assertEquals(idOf("Super restore(4)"), (int) c.get(5));
		assertEquals(idOf("Super restore(1)"), (int) c.get(6));
		assertEquals(idOf("Prayer potion(4)"), (int) c.get(8)); // combat ran out: the right half carries on over both halves
		assertEquals(idOf("Prayer potion(1)"), (int) c.get(11));
		// utility potions packed in the right half of that row
		assertEquals(idOf("Stamina potion(4)"), (int) c.get(12));
		assertEquals(idOf("Anti-venom+(4)"), (int) c.get(13));
	}

	@Test
	public void lessUsedTabsPackTight()
	{
		List<ItemFacts> bank = facts("Grimy ranarr weed", "Ranarr weed", "Snapdragon", "Grimy guam leaf", "Guam leaf",
			"Grimy snapdragon");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, LayoutSettings.builder().build());
		TabLayout t = plan.getTabs().get(0);
		print(t);
		// herblore & farming isn't a main tab: grimy and clean herbs share a row, no fillers
		assertEquals(0, t.fillerCount());
		assertEquals(6, t.getCells().size());
	}

	private static com.tidytabs.layout.LayoutProfile.GroupSpec take(com.tidytabs.layout.LayoutProfile p,
		com.tidytabs.layout.Classifier.Group g)
	{
		com.tidytabs.layout.LayoutProfile.TabSpec from = p.tabOf(g);
		com.tidytabs.layout.LayoutProfile.GroupSpec spec = from.getGroups().remove(from.indexOf(g));
		return spec;
	}

	@Test
	public void profileSurvivesJson()
	{
		com.tidytabs.layout.LayoutProfile p = com.tidytabs.layout.LayoutProfile.defaults();
		take(p, com.tidytabs.layout.Classifier.Group.PETS);
		p.getUnmanaged().add(com.tidytabs.layout.Classifier.Group.PETS);
		p.getTabs().get(0).setName("Bossing");
		Gson gson = new Gson();
		com.tidytabs.layout.LayoutProfile back = gson.fromJson(gson.toJson(p), com.tidytabs.layout.LayoutProfile.class);
		assertEquals(p.normalized(), back.normalized());
	}

	@Test
	public void normalizedPlacesEveryGroupOnce()
	{
		com.tidytabs.layout.LayoutProfile p = com.tidytabs.layout.LayoutProfile.defaults();
		// an old profile that doesn't know Food yet, with a duplicate entry
		take(p, com.tidytabs.layout.Classifier.Group.FOOD);
		p.getMain().getGroups().add(new com.tidytabs.layout.LayoutProfile.GroupSpec(com.tidytabs.layout.Classifier.Group.LOGS));
		com.tidytabs.layout.LayoutProfile n = p.normalized();
		java.util.List<com.tidytabs.layout.Classifier.Group> seen = new ArrayList<>(n.getUnmanaged());
		n.getMain().getGroups().forEach(g -> seen.add(g.getGroup()));
		n.getTabs().forEach(t -> t.getGroups().forEach(g -> seen.add(g.getGroup())));
		assertEquals(new java.util.HashSet<>(seen).size(), seen.size());
		assertEquals(com.tidytabs.layout.Classifier.Group.values().length - 1, seen.size()); // all but slayer
		// food comes back after potions, where it was; logs stay in the main tab
		com.tidytabs.layout.LayoutProfile.TabSpec supplies = n.tabOf(com.tidytabs.layout.Classifier.Group.POTIONS);
		assertEquals(supplies.indexOf(com.tidytabs.layout.Classifier.Group.POTIONS) + 1,
			supplies.indexOf(com.tidytabs.layout.Classifier.Group.FOOD));
		assertTrue(n.getMain().contains(com.tidytabs.layout.Classifier.Group.LOGS));
	}

	@Test
	public void movedGroupsFollowTheProfile()
	{
		List<ItemFacts> bank = facts("Shark", "Coins", "Yew logs");
		com.tidytabs.layout.LayoutProfile p = com.tidytabs.layout.LayoutProfile.defaults();
		p.getMain().getGroups().add(take(p, com.tidytabs.layout.Classifier.Group.FOOD));
		p.getUnmanaged().add(take(p, com.tidytabs.layout.Classifier.Group.LOGS).getGroup());
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, LayoutSettings.builder().profile(p).build());
		TabLayout main = plan.tab(0);
		assertNotNull(main);
		assertTrue(main.getCells().contains(bank.get(0).getId()));
		// unmanaged: in no planned tab
		for (TabLayout t : plan.getTabs())
		{
			assertTrue(!t.getCells().contains(bank.get(2).getId()));
		}
		assertEquals(1, plan.getTabs().size());
	}

	@Test
	public void groupCanForceANewRow()
	{
		List<ItemFacts> bank = facts("Grimy ranarr weed", "Ranarr weed", "Snapdragon", "Grimy guam leaf", "Guam leaf",
			"Grimy snapdragon");
		com.tidytabs.layout.LayoutProfile p = com.tidytabs.layout.LayoutProfile.defaults();
		com.tidytabs.layout.LayoutProfile.TabSpec herb = p.tabOf(com.tidytabs.layout.Classifier.Group.HERBS_CLEAN);
		herb.getGroups().get(herb.indexOf(com.tidytabs.layout.Classifier.Group.HERBS_CLEAN))
			.setNewRow(com.tidytabs.layout.LayoutProfile.NewRow.ALWAYS);
		TabLayout t = LayoutEngine.plan(bank, LayoutSettings.builder().profile(p).build()).getTabs().get(0);
		print(t);
		assertEquals(5, t.fillerCount());
		assertEquals(11, t.getCells().size());
	}

	@Test
	public void tidyTabLinesUpPairs()
	{
		List<ItemFacts> bank = facts("Grimy ranarr weed", "Ranarr weed", "Grimy guam leaf", "Guam leaf", "Grimy snapdragon");
		com.tidytabs.layout.LayoutProfile p = com.tidytabs.layout.LayoutProfile.defaults();
		p.tabOf(com.tidytabs.layout.Classifier.Group.HERBS_CLEAN).setTidy(true);
		TabLayout t = LayoutEngine.plan(bank, LayoutSettings.builder().profile(p).build()).getTabs().get(0);
		print(t);
		// grimy row above the clean row, snapdragon's clean spot left as a filler
		assertEquals(t.getCells().get(0) + 0, (int) bank.get(2).getId()); // guam first (lowest level)
		assertEquals(t.getCells().get(8) + 0, (int) bank.get(3).getId());
	}

	@Test
	public void sailingSuppliesGetTheirOwnGroup()
	{
		List<ItemFacts> bank = facts("Teak repair kit", "Steel cannonball", "Dragon cannonball", "Shark paint",
			"Boat bottle (empty)", "Small salvage", "Bronze keel parts", "Camphor plank", "Camphor logs", "Lead bar");
		LayoutSettings s = LayoutSettings.builder().build();
		for (ItemFacts i : bank)
		{
			com.tidytabs.layout.Classifier.Group g = com.tidytabs.layout.Classifier.classify(i, s).getGroup();
			boolean material = i.getName().startsWith("Camphor") || i.getName().equals("Lead bar");
			assertEquals(i.getName(), !material, g == com.tidytabs.layout.Classifier.Group.SAILING);
		}
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, s);
		print(plan.getTabs().get(0));
	}

	@Test
	public void planksCarryOnBehindLogs()
	{
		List<ItemFacts> bank = facts("Logs", "Oak logs", "Willow logs", "Plank", "Oak plank", "Bronze nails", "Coal");
		TabLayout t = LayoutEngine.plan(bank, LayoutSettings.builder().build()).getTabs().get(0);
		print(t);
		assertEquals(t.getCells().get(3) + 0, idOf("Plank"));
		assertEquals(t.getCells().get(5) + 0, idOf("Bronze nails"));
	}

	@Test
	public void elementalStaffsStayTogether()
	{
		List<ItemFacts> bank = facts("Staff of water", "Fire battlestaff", "Mystic mud staff", "Air battlestaff",
			"Staff of earth", "Abyssal whip", "Air rune");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, LayoutSettings.builder().build());
		TabLayout supplies = plan.tab(2);
		assertNotNull(supplies);
		print(supplies);
		// air, water, earth, fire: one row in element order, right under the runes
		List<Integer> cells = supplies.getCells();
		int first = cells.indexOf(idOf("Air battlestaff"));
		assertTrue(first > 0);
		String[] order = {"Air battlestaff", "Staff of water", "Staff of earth", "Fire battlestaff"};
		for (int i = 0; i < order.length; i++)
		{
			assertEquals(order[i], first + i, cells.indexOf(idOf(order[i])));
		}
		// the best magic weapon stays in the gear tab, even when it's an elemental staff
		assertTrue(plan.getReasons().get(idOf("Mystic mud staff")).startsWith("Best magic weapon"));
	}

	@Test
	public void finishedQuestItemsAreFlagged()
	{
		List<ItemFacts> bank = facts("Dramen branch", "Druid pouch", "Rat pole");
		com.tidytabs.layout.Classifier.Group done = com.tidytabs.layout.Classifier.Group.QUEST_DONE;
		java.util.Set<String> finished = new java.util.HashSet<>(Arrays.asList("lost city", "recipe for disaster",
			"nature spirit", "in search of the myreque", "while guthix sleeps"));
		LayoutSettings s = LayoutSettings.builder().finishedQuests(finished).build();
		assertEquals(done, com.tidytabs.layout.Classifier.classify(bank.get(0), s).getGroup());
		// still used after its quests (ghasts)
		assertTrue(done != com.tidytabs.layout.Classifier.classify(bank.get(1), s).getGroup());
		// Ratcatchers not finished
		assertTrue(done != com.tidytabs.layout.Classifier.classify(bank.get(2), s).getGroup());
		// only one of the dramen branch's two quests done: still a quest item
		LayoutSettings partly = LayoutSettings.builder().finishedQuests(java.util.Collections.singleton("lost city")).build();
		assertTrue(done != com.tidytabs.layout.Classifier.classify(bank.get(0), partly).getGroup());
		// unknown quest progress (preview, tests): nothing is flagged
		assertTrue(done != com.tidytabs.layout.Classifier.classify(bank.get(0), LayoutSettings.builder().build()).getGroup());
		String why = LayoutEngine.plan(bank, s).getReasons().get(idOf("Dramen branch"));
		assertTrue(why, why.contains("Lost City, Recipe for Disaster"));
	}

	/** Title of the planned tab that holds the item, null when it isn't placed. */
	private static String tabTitleOf(LayoutEngine.Plan plan, String name)
	{
		int id = idOf(name);
		for (TabLayout t : plan.getTabs())
		{
			if (t.getCells().contains(id))
			{
				return t.getTitle();
			}
		}
		return null;
	}

	@Test
	public void itemsTheWikiFilesOddlyGoWhereTheyAreUsed()
	{
		String[][] expected = {
			// the wiki's food tag: crafting materials, farming produce, herblore secondaries
			{"Clay", "Resources"}, {"Seaweed", "Resources"}, {"Bucket of water", "Resources"},
			{"Potato", "Herblore & farming"}, {"Jangerberries", "Herblore & farming"},
			{"Vial of water", "Herblore & farming"}, {"Coconut milk", "Herblore & farming"},
			// tools without the wiki's tool tag
			{"Coal bag", "Skilling"}, {"Fish barrel", "Skilling"}, {"Herb sack", "Herblore & farming"},
			{"Supercompost", "Skilling"}, {"Compost potion(4)", "Skilling"},
			// diary items of every tier, and teleport scrolls
			{"Kandarin headgear 1", "Teleports"}, {"Karamja gloves 2", "Teleports"}, {"Pest control teleport", "Teleports"},
			// spent like currency
			{"Ecto-token", "Main tab"},
			// unenchanted jewellery is a crafting product, ring of recoil is combat gear
			{"Gold ring", "Resources"}, {"Ring of recoil", "Gear"},
			// the yellow spice is a quest item like the other spices, not slayer gear
			{"Yellow spice (4)", "Loot & misc"},
			{"Saturated heart", "Supplies"}, {"Bones to peaches", "Supplies"},
			// better gear for those slots, so the diary items aren't best in slot
			{"Helm of Neitiznot", "Gear"}, {"Barrows gloves", "Gear"},
		};
		String[] names = new String[expected.length];
		for (int i = 0; i < expected.length; i++)
		{
			names[i] = expected[i][0];
		}
		LayoutEngine.Plan plan = LayoutEngine.plan(facts(names), LayoutSettings.builder().build());
		for (String[] e : expected)
		{
			String tab = tabTitleOf(plan, e[0]);
			assertTrue(e[0] + " is in " + tab + ": " + plan.getReasons().get(idOf(e[0])), tab != null && tab.startsWith(e[1]));
		}
	}

	@Test
	public void costumesThatFitInTheHouseAreFlagged()
	{
		List<ItemFacts> bank = facts("Zombie shirt", "Bunny ears", "Bob's black shirt", "Abyssal whip", "Coins");
		java.util.function.Function<Integer, LayoutEngine.Plan> planAt = level ->
			LayoutEngine.plan(bank, LayoutSettings.builder().houseStorageLevel(level).build());
		java.util.function.BiFunction<LayoutEngine.Plan, String, Boolean> inHouse = (plan, name) ->
			plan.getReasons().get(idOf(name)).startsWith("Fits in your house");

		// no costume room yet (or hints off): nothing moves
		assertTrue(!inHouse.apply(planAt.apply(0), "Zombie shirt"));
		assertTrue(!inHouse.apply(planAt.apply(41), "Zombie shirt"));
		// fancy dress box at 44, toy box at 50, oak treasure chest (easy clue rewards) at 48
		LayoutEngine.Plan at45 = planAt.apply(45);
		assertTrue(inHouse.apply(at45, "Zombie shirt"));
		assertTrue(!inHouse.apply(at45, "Bunny ears"));
		assertTrue(!inHouse.apply(at45, "Bob's black shirt"));
		LayoutEngine.Plan at50 = planAt.apply(50);
		assertTrue(inHouse.apply(at50, "Bunny ears"));
		assertTrue(inHouse.apply(at50, "Bob's black shirt"));
		assertTrue(at50.getReasons().get(idOf("Zombie shirt")).contains("fancy dress box"));
		// gear in use never goes
		assertTrue(!inHouse.apply(at50, "Abyssal whip"));
	}

	@Test
	public void outgrownUntradeableArmourIsCosmetic()
	{
		List<ItemFacts> bank = facts("Helm of Neitiznot", "Ironman helm", "Amulet of power", "Salve amulet",
			"Clueless scroll", "Abyssal whip");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, LayoutSettings.builder().build());
		assertTrue(tabTitleOf(plan, "Ironman helm").startsWith("Capes"));
		assertTrue(tabTitleOf(plan, "Clueless scroll").startsWith("Capes"));
		// worn for its effect, whatever its stats
		assertTrue(tabTitleOf(plan, "Salve amulet").startsWith("Gear"));
	}

	@Test
	public void membersSuffixIsIgnored()
	{
		List<ItemFacts> bank = new ArrayList<>();
		for (ItemFacts f : facts("Pyromancer garb", "Grimy guam leaf"))
		{
			bank.add(f.toBuilder().name(f.getName() + " (Members)").build());
		}
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, LayoutSettings.builder().build());
		assertTrue(tabTitleOf(plan, "Pyromancer garb").startsWith("Skilling"));
	}

	@Test
	public void guideHandlesTwoStacksOfTheSameItem()
	{
		// charged items like quetzal whistles don't stack: two bank slots with the same id
		int w = 29271;
		int x = 995;
		TabLayout tab = new TabLayout(1, "Teleports", Arrays.asList(w, w, x), Arrays.asList(-1, -1, -1),
			new ArrayList<>());
		LayoutEngine.Plan plan = new LayoutEngine.Plan(Arrays.asList(tab), new java.util.HashMap<>(),
			new java.util.HashMap<>(), new java.util.HashMap<>());
		BankSnapshot bank = new BankSnapshot(new int[]{x, w, w}, new int[]{3});
		for (int n = 0; ; n++)
		{
			assertTrue("guide does not converge", n < 10);
			GuideStep step = MoveGuide.next(bank, plan, FILLER, true);
			if (step.getType() == GuideStep.Type.DONE)
			{
				break;
			}
			assertEquals(GuideStep.Type.DRAG_IN_TAB, step.getType());
			bank = bank.swapped(step.getSourceIndex(), step.getTargetIndex());
		}
	}

	@Test
	public void hunterLootAndFletchingSpool()
	{
		LayoutSettings s = LayoutSettings.builder().build();
		List<ItemFacts> items = facts("Wyrmscraig goat fur", "Wyrmscraig goat hoof", "Kyatt fur", "Bear fur",
			"Bow string spool");
		Classifier.Group[] want = {Classifier.Group.HUNTER, Classifier.Group.HUNTER, Classifier.Group.HUNTER,
			Classifier.Group.HIDES, Classifier.Group.TOOLS};
		for (int i = 0; i < want.length; i++)
		{
			assertEquals(items.get(i).getName(), want[i], Classifier.classify(items.get(i), s).getGroup());
		}
		assertEquals("fletching", Classifier.classify(items.get(4), s).getKey());
		for (ItemFacts kit : facts("Hunter kit", "Huntsman's kit", "Insect net"))
		{
			assertEquals(kit.getName(), Classifier.Group.TOOLS, Classifier.classify(kit, s).getGroup());
			assertEquals(kit.getName(), "hunter", Classifier.classify(kit, s).getKey());
		}
		for (ItemFacts tool : facts("Jeweller's chisel", "Chisel"))
		{
			assertEquals(tool.getName(), Classifier.Group.TOOLS, Classifier.classify(tool, s).getGroup());
			assertEquals(tool.getName(), "crafting", Classifier.classify(tool, s).getKey());
		}
		Object[][] recent = {
			{"Gem tote", Classifier.Group.TOOLS, "mining"}, {"Shark lure", Classifier.Group.TOOLS, "fishing"},
			{"Makeshift spear", Classifier.Group.TOOLS, "hunter"}, {"Bottomless milk bucket", Classifier.Group.TOOLS, "cooking"},
			{"Reagent pouch", Classifier.Group.HERBLORE_TOOLS, "herblore"}, {"Mox paste", Classifier.Group.SECONDARIES, null},
			{"Kebbity tuft", Classifier.Group.HUNTER, null}, {"Atlatl dart tips", Classifier.Group.CRAFTING, "fletching"},
			{"Bolt of canvas", Classifier.Group.CRAFTING, null}, {"Camphor seedling (w)", Classifier.Group.SAPLINGS, null},
			{"Bottle of headless unicornman's heady beer", Classifier.Group.FOOD, null},
		};
		for (Object[] r : recent)
		{
			Classifier.Placement p = Classifier.classify(facts((String) r[0]).get(0), s);
			assertEquals((String) r[0], r[1], p.getGroup());
			if (r[2] != null)
			{
				assertEquals((String) r[0], r[2], p.getKey());
			}
		}
		for (ItemFacts bag : facts("Gem bag", "Open gem bag"))
		{
			assertEquals(bag.getName(), "mining", Classifier.classify(bag, s).getKey()); // you fill it while mining
		}
	}

	@Test
	public void planDoesNotDependOnBankOrder()
	{
		// platelegs and plateskirt compete for the rune set's legs cell: moving one must not hand the cell to the other
		List<ItemFacts> bank = facts("Rune full helm", "Rune platebody", "Rune platelegs", "Rune plateskirt",
			"Rune boots", "Rune kiteshield", "Adamant platebody", "Adamant platelegs", "Adamant full helm");
		List<ItemFacts> reversed = new ArrayList<>(bank);
		java.util.Collections.reverse(reversed);
		for (FillerMode mode : FillerMode.values())
		{
			LayoutSettings s = LayoutSettings.builder().fillerMode(mode).build();
			List<TabLayout> a = LayoutEngine.plan(bank, s).getTabs();
			List<TabLayout> b = LayoutEngine.plan(reversed, s).getTabs();
			assertEquals(a.size(), b.size());
			for (int t = 0; t < a.size(); t++)
			{
				assertEquals(mode + " tab " + a.get(t).getTitle(), a.get(t).getCells(), b.get(t).getCells());
			}
		}
	}

	@Test
	public void smallGroupsShareARow()
	{
		// two tablets and two teleport scrolls: one row, the scrolls in the right half
		List<ItemFacts> bank = facts("Varrock teleport", "Teleport to house", "Pest control teleport", "Zul-andra teleport");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, LayoutSettings.builder().fillerMode(FillerMode.ALIGNED).build());
		TabLayout tele = plan.getTabs().get(0);
		assertEquals(idOf("Pest control teleport"), (int) tele.getCells().get(4));
		assertTrue(tele.getCells().size() <= 8); // one row
	}

	@Test
	public void dramenStaffIsATeleport()
	{
		List<ItemFacts> bank = facts("Dramen staff", "Abyssal whip", "Ectophial");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, LayoutSettings.builder().build());
		TabLayout teleports = null;
		for (TabLayout t : plan.getTabs())
		{
			if (t.getTitle().startsWith("Teleports"))
			{
				teleports = t;
			}
		}
		assertNotNull(teleports);
		assertTrue(teleports.getCells().contains(idOf("Dramen staff")));
	}

	@Test
	public void sandIsCraftingAndClockworkIsHunter()
	{
		LayoutSettings s = LayoutSettings.builder().build();
		List<ItemFacts> bank = facts("Bucket of sand", "Soda ash", "Clockwork");
		assertEquals(com.tidytabs.layout.Classifier.Group.CRAFTING, com.tidytabs.layout.Classifier.classify(bank.get(0), s).getGroup());
		assertEquals(com.tidytabs.layout.Classifier.Group.CRAFTING, com.tidytabs.layout.Classifier.classify(bank.get(1), s).getGroup());
		com.tidytabs.layout.Classifier.Placement clockwork = com.tidytabs.layout.Classifier.classify(bank.get(2), s);
		assertEquals(com.tidytabs.layout.Classifier.Group.TOOLS, clockwork.getGroup());
		assertEquals("hunter", clockwork.getKey());
	}

	@Test
	public void antiDragonShieldStaysGear()
	{
		List<ItemFacts> bank = facts("Anti-dragon shield", "Rune kiteshield", "Abyssal whip");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, LayoutSettings.builder().build());
		String why = plan.getReasons().get(idOf("Anti-dragon shield"));
		assertTrue(why, why.contains("never outclassed: it blocks dragonfire"));
	}

	@Test
	public void herbloreToolsFollowGrimyHerbs()
	{
		List<ItemFacts> bank = facts("Grimy guam leaf", "Grimy ranarr weed", "Guam leaf", "Pestle and mortar",
			"Amulet of chemistry");
		TabLayout t = LayoutEngine.plan(bank, LayoutSettings.builder().build()).getTabs().get(0);
		print(t);
		assertTrue(t.getTitle(), t.getTitle().startsWith("Herblore"));
		java.util.Set<Integer> tools = new java.util.HashSet<>(Arrays.asList(t.getCells().get(2), t.getCells().get(3)));
		assertEquals(new java.util.HashSet<>(Arrays.asList(idOf("Pestle and mortar"), idOf("Amulet of chemistry"))), tools);
	}

	@Test
	public void bodyRuneSitsRightWithAmmoBeside()
	{
		List<ItemFacts> bank = facts("Air rune", "Water rune", "Earth rune", "Fire rune", "Law rune", "Body rune",
			"Bronze arrow", "Iron arrow", "Steel arrow", "Mithril arrow", "Adamant arrow", "Rune arrow", "Bronze dart",
			"Iron dart");
		TabLayout t = LayoutEngine.plan(bank, LayoutSettings.builder().build()).getTabs().get(0);
		print(t);
		// rows: elementals, law, body; 6 ammo fill the left 3 columns, the other 2 go beside the body rune
		assertEquals(t.getCells().get(23) + 0, idOf("Body rune"));
		assertTrue(t.getCells().get(16) != null && t.getCells().get(17) != null);
	}

	@Test
	public void meleeOnlyDefenceIsMeleeGear()
	{
		List<ItemFacts> bank = facts("Steel ring", "Beacon ring", "Ring of recoil", "Abyssal whip");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, LayoutSettings.builder().build());
		String why = plan.getReasons().get(idOf("Steel ring"));
		assertTrue(why, why.startsWith("Best melee ring"));
		assertEquals(com.tidytabs.model.CombatStyle.MAGIC, com.tidytabs.layout.GearPlanner.styleOf(bank.get(1)));
		assertEquals(com.tidytabs.model.CombatStyle.NEUTRAL, com.tidytabs.layout.GearPlanner.styleOf(bank.get(2)));
	}

	@Test
	public void sharedTabMergesKinds()
	{
		java.util.Map<com.tidytabs.model.TabKind, Integer> numbers = new java.util.EnumMap<>(com.tidytabs.model.TabKind.class);
		int n = 0;
		for (com.tidytabs.model.TabKind k : com.tidytabs.model.TabKind.values())
		{
			numbers.put(k, k == com.tidytabs.model.TabKind.MAIN ? 0 : ++n);
		}
		numbers.put(com.tidytabs.model.TabKind.COSMETICS, 8);
		LayoutSettings s = LayoutSettings.builder()
			.profile(com.tidytabs.layout.LayoutProfile.fromTabNumbers(numbers, true)).build();
		LayoutEngine.Plan plan = LayoutEngine.plan(facts("Shield left half", "Coins", "Attack cape"), s);
		// cosmetics + loot share one tab (compacted to tab 1); coins go to the main tab
		assertEquals(2, plan.getTabs().size());
		assertEquals(1, plan.getTabs().get(0).getTab());
		assertEquals(0, plan.getTabs().get(1).getTab());
		print(plan.getTabs().get(0));
		assertTrue(Arrays.asList(plan.getTabs().get(0).getTitle().split(" \\+ ")).size() == 2);
	}

	@Test
	public void fillerModesSpendLessSpace()
	{
		List<ItemFacts> bank = facts(BANK);
		int[] used = new int[3];
		com.tidytabs.layout.FillerMode[] modes = com.tidytabs.layout.FillerMode.values();
		for (int m = 0; m < modes.length; m++)
		{
			LayoutEngine.Plan plan = LayoutEngine.plan(bank, LayoutSettings.builder().fillerMode(modes[m]).build());
			for (TabLayout t : plan.getTabs())
			{
				used[m] += t.fillerCount();
			}
			System.out.println(modes[m] + ": " + used[m] + " fillers");
			if (modes[m] == com.tidytabs.layout.FillerMode.BALANCED)
			{
				print(plan.tab(1));
			}
		}
		assertTrue(used[1] < used[0]);
		// compact only spends fillers on keeping the best-in-slot block aligned
		assertTrue(used[2] < used[1] && used[2] <= 10);
	}
}
