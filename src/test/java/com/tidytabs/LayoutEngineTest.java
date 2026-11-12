package com.tidytabs;

import com.tidytabs.data.Facts;
import com.tidytabs.data.ItemDatabase;
import com.tidytabs.guide.BankSnapshot;
import com.tidytabs.guide.GuideStep;
import com.tidytabs.guide.MoveGuide;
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

	public static String nameOf(int id)
	{
		if (id == TabLayout.FILLER || id == FILLER)
		{
			return "·";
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
