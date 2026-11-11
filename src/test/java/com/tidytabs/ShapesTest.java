package com.tidytabs;

import com.tidytabs.layout.LayoutEngine;
import com.tidytabs.layout.Grid;
import com.tidytabs.layout.LayoutSettings;
import com.tidytabs.layout.PotionLayout;
import com.tidytabs.layout.TabLayout;
import com.tidytabs.model.ItemFacts;
import java.util.List;
import static com.tidytabs.LayoutEngineTest.db;
import static com.tidytabs.LayoutEngineTest.facts;
import static com.tidytabs.LayoutEngineTest.idOf;
import static com.tidytabs.LayoutEngineTest.print;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import org.junit.BeforeClass;
import org.junit.Test;

/** The layout shapes: recipe rows, set columns, capes over hoods, ammo | runes. */
public class ShapesTest
{
	@BeforeClass
	public static void load() throws Exception
	{
		LayoutEngineTest.load();
	}

	private static LayoutSettings.LayoutSettingsBuilder settings()
	{
		return LayoutSettings.builder().recipes(db.getRecipes());
	}

	private static int cell(TabLayout t, int row, int col)
	{
		int i = row * 8 + col;
		return i < t.getCells().size() ? t.getCells().get(i) : TabLayout.FILLER;
	}

	@Test
	public void recipeRowsReadLikeTheRecipe()
	{
		List<ItemFacts> bank = facts("Grimy ranarr weed", "Ranarr weed", "Ranarr potion (unf)", "Snape grass",
			"Prayer potion(4)", "Prayer potion(2)", "Grimy toadflax", "Saradomin brew(4)", "Saradomin brew(3)",
			"Agility potion(4)", "Crushed nest", "Toadflax potion (unf)", "Amylase crystal", "Stamina potion(4)",
			"Torstol", "Super combat potion(4)");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, settings().potionLayout(PotionLayout.RECIPE_ROWS).build());
		TabLayout t = plan.getTabs().get(0);
		print(t);
		assertEquals(1, plan.getTabs().size()); // herbs + secondaries moved in with the potions

		int prayerRow = -1;
		for (int r = 0; r * 8 < t.getCells().size(); r++)
		{
			if (cell(t, r, 4) == idOf("Prayer potion(4)"))
			{
				prayerRow = r;
			}
		}
		assertEquals(idOf("Grimy ranarr weed"), cell(t, prayerRow, 0));
		assertEquals(idOf("Ranarr weed"), cell(t, prayerRow, 1));
		assertEquals(idOf("Ranarr potion (unf)"), cell(t, prayerRow, 2));
		assertEquals(idOf("Snape grass"), cell(t, prayerRow, 3));
		assertEquals(TabLayout.FILLER, cell(t, prayerRow, 5)); // no (3) owned
		assertEquals(idOf("Prayer potion(2)"), cell(t, prayerRow, 6));
	}

	@Test
	public void skillingOutfitsAreColumnsGracefulIsABlock()
	{
		List<ItemFacts> bank = facts("Graceful hood", "Graceful top", "Graceful legs", "Graceful boots",
			"Graceful gloves", "Graceful cape", "Angler hat", "Angler top", "Angler waders", "Angler boots",
			"Lumberjack hat", "Lumberjack top", "Lumberjack legs", "Lumberjack boots", "Rogue mask", "Rogue top",
			"Rogue trousers", "Rogue gloves", "Rogue boots", "Coins", "Bunny ears");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, settings().build());
		plan.getTabs().forEach(LayoutEngineTest::print);

		// skilling tab: one column per outfit in skill order (fishing, woodcutting); rogue has gloves
		// too, so it stands at the right edge with its gloves underneath
		TabLayout skilling = plan.getTabs().stream().filter(t -> t.getTitle().equals("Skilling")).findFirst().get();
		assertEquals(idOf("Angler hat"), cell(skilling, 0, 0));
		assertEquals(idOf("Angler top"), cell(skilling, 1, 0));
		assertEquals(idOf("Angler waders"), cell(skilling, 2, 0));
		assertEquals(idOf("Angler boots"), cell(skilling, 3, 0));
		// one section per skill in skill order: fishing, woodcutting, thieving; rogue's gloves right after its outfit
		assertEquals(idOf("Lumberjack hat"), cell(skilling, 0, 1));
		assertEquals(idOf("Rogue mask"), cell(skilling, 0, 2));
		assertEquals(idOf("Rogue boots"), cell(skilling, 3, 2));
		assertEquals(idOf("Rogue gloves"), cell(skilling, 0, 3));

		// main tab: currencies in columns 1-4 (coins top-left), graceful as a 2x3 block next to them
		TabLayout main = plan.getTabs().get(plan.getTabs().size() - 1);
		assertEquals(0, main.getTab());
		assertEquals(idOf("Coins"), cell(main, 0, 0));
		assertEquals(idOf("Graceful hood"), cell(main, 0, 4));
		assertEquals(idOf("Graceful cape"), cell(main, 0, 5));
		assertEquals(idOf("Graceful top"), cell(main, 1, 4));
		assertEquals(idOf("Graceful gloves"), cell(main, 1, 5));
		assertEquals(idOf("Graceful legs"), cell(main, 2, 4));
		assertEquals(idOf("Graceful boots"), cell(main, 2, 5));
	}

	@Test
	public void hoodsSitUnderTheirCape()
	{
		List<ItemFacts> bank = facts("Attack cape", "Attack hood", "Prayer cape(t)", "Prayer hood", "Cooking cape",
			"Quest point cape", "Quest point hood");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, settings().build());
		TabLayout t = plan.getTabs().get(0);
		print(t);
		for (int c = 0; c < 8; c++)
		{
			int cape = cell(t, 0, c);
			int hood = cell(t, 1, c);
			if (cape != TabLayout.FILLER && hood != TabLayout.FILLER)
			{
				String capeName = LayoutEngineTest.nameOf(cape).replace("(t)", "").replace(" cape", "");
				assertEquals(capeName + " hood", LayoutEngineTest.nameOf(hood));
			}
		}
		assertEquals(idOf("Attack cape"), cell(t, 0, 0));
	}

	@Test
	public void ammoAndRunesShareRows()
	{
		List<ItemFacts> bank = facts("Amethyst arrow", "Rune arrow", "Ruby dragon bolts (e)", "Dragon arrow",
			"Fire rune", "Water rune", "Law rune", "Nature rune", "Death rune", "Blood rune");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, settings().build());
		TabLayout t = plan.getTabs().get(0);
		print(t);
		// ammo best first (dragon arrow), 3 columns left of the runes
		assertEquals(idOf("Dragon arrow"), cell(t, 0, 0));
		// runes: 5 wide on the right, empty pouch spot, then the elemental runes (water, fire)
		assertEquals(TabLayout.FILLER, cell(t, 0, 3));
		assertEquals(idOf("Water rune"), cell(t, 0, 4));
		assertEquals(idOf("Fire rune"), cell(t, 0, 5));
		// mind / chaos / death / blood row: death and blood
		assertEquals(idOf("Death rune"), cell(t, 1, 3));
		// law / nature / ... row
		assertEquals(idOf("Law rune"), cell(t, 2, 3));
	}

	@Test
	public void borrowedPlaceholderIsNotBestInSlot()
	{
		List<ItemFacts> bank = new java.util.ArrayList<>(facts("Abyssal whip", "Rune scimitar", "Fighter torso", "Rune platebody"));
		// a Torva platebody placeholder left over from borrowed gear: not banked, worn or carried
		ItemFacts torva = facts("Torva platebody").get(0).toBuilder().placeholder(true).owned(false).quantity(0).build();
		bank.add(torva);
		// ironman: a borrowed item can't be bought back, so it goes to the placeholder block
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, settings().mainAccount(false).build());
		TabLayout t = plan.tab(1);
		print(t);
		// melee body slot holds the torso you own (no helm owned, so the helm row is dropped: body is row 0)
		assertEquals(idOf("Fighter torso"), cell(t, 0, 0));
		int at = t.getCells().indexOf(torva.getId());
		assertTrue(at / 8 > t.getCells().indexOf(idOf("Abyssal whip")) / 8); // below the best-in-slot block
		assertEquals("Placeholders (not owned)", t.getSections().get(t.getCellSections().get(at)).getName());
	}

	@Test
	public void gearSetsStandAsColumnsInTheSlotGrid()
	{
		List<ItemFacts> bank = new java.util.ArrayList<>(facts("Osmumten's fang", "Neitiznot faceguard", "Bandos chestplate", "Bandos tassets",
			"Dharok's helm", "Dharok's platebody", "Dharok's platelegs", "Dharok's greataxe",
			"Guthan's helm", "Guthan's platebody", "Guthan's chainskirt", "Rune scimitar", "Dragon boots"));
		// a whole Torva set that's only placeholders still stands as a column
		for (String n : new String[]{"Torva full helm", "Torva platebody", "Torva platelegs"})
		{
			bank.add(facts(n).get(0).toBuilder().placeholder(true).owned(false).quantity(0).build());
		}
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, settings().build());
		TabLayout t = plan.tab(1);
		print(t);
		for (String[] set : new String[][]{
			{"Dharok's helm", "Dharok's platebody", "Dharok's platelegs"},
			{"Guthan's helm", "Guthan's platebody", "Guthan's chainskirt"},
			{"Torva full helm", "Torva platebody", "Torva platelegs"}})
		{
			int head = t.getCells().indexOf(idOf(set[0]));
			int body = t.getCells().indexOf(idOf(set[1]));
			int legs = t.getCells().indexOf(idOf(set[2]));
			assertEquals(set[0] + " column", head % 8, body % 8);
			assertEquals(set[0] + " column", body % 8, legs % 8);
			assertEquals(head + 8, body);
			assertEquals(body + 8, legs);
		}
	}

	@Test
	public void outclassedGearSaysWhy()
	{
		List<ItemFacts> bank = facts("Osmumten's fang", "Rune scimitar", "Avernic defender", "Dragon defender",
			"Bandos chestplate", "Rune platebody", "Abyssal whip");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, settings().build());
		java.util.Map<Integer, String> why = plan.getReasons();
		why.forEach((id, r) -> System.out.println(LayoutEngineTest.nameOf(id) + " -> " + r));
		// measured as a slash weapon against the whip, not against the stab-focused fang
		assertTrue(why.get(idOf("Rune scimitar")).startsWith("Severely outclassed: even as slash gear"));
		// the wiki still recommends it a lot, but the avernic is better and recommended more; untradeable so it stays
		assertTrue(why.get(idOf("Dragon defender")), why.get(idOf("Dragon defender")).contains("outclassed by Avernic defender"));
		assertTrue(why.get(idOf("Dragon defender")).endsWith("kept because it's untradeable"));
		assertTrue(why.get(idOf("Rune platebody")).startsWith("Outclassed by Bandos chestplate"));
		assertTrue(why.get(idOf("Rune platebody")).contains("; "));
		assertTrue(why.get(idOf("Osmumten's fang")).startsWith("Best melee weapon"));
		assertTrue(why.get(idOf("Abyssal whip")).startsWith("Spec weapon"));
		assertEquals(5, plan.tab(1).itemCount());
	}

	@Test
	public void setsMatchOnTheirFirstWord()
	{
		List<ItemFacts> bank = facts("Neitiznot faceguard", "Bandos chestplate", "Bandos tassets", "Osmumten's fang",
			"Justiciar faceguard", "Justiciar chestguard", "Justiciar legguards", "Karil's coif", "Karil's leathertop",
			"Karil's leatherskirt", "Ancestral hat", "Ancestral robe top", "Ancestral robe bottom", "Kodai wand",
			"Mystic hat", "Mystic robe top", "Mystic robe bottom");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, settings().build());
		TabLayout t = plan.tab(1);
		print(t);
		for (String[] set : new String[][]{
			{"Justiciar faceguard", "Justiciar chestguard", "Justiciar legguards"},
			{"Karil's coif", "Karil's leathertop", "Karil's leatherskirt"}})
		{
			int head = t.getCells().indexOf(idOf(set[0]));
			int body = t.getCells().indexOf(idOf(set[1]));
			int legs = t.getCells().indexOf(idOf(set[2]));
			assertEquals(set[0], head + 8, body);
			assertEquals(set[0], body + 8, legs);
		}
		// every mystic piece is outclassed by ancestral, so the whole set moves to loot together
		for (String n : new String[]{"Mystic hat", "Mystic robe top", "Mystic robe bottom"})
		{
			assertEquals(n, -1, t.getCells().indexOf(idOf(n)));
			assertTrue(n, plan.getReasons().get(idOf(n)).startsWith("Outclassed by Ancestral"));
		}
	}

	@Test
	public void scrollBoxesGoWithTheClues()
	{
		List<ItemFacts> bank = facts("Coins", "Clue scroll (hard)", "Scroll box (elite)", "Scroll box (beginner)",
			"Challenge scroll (elite)");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, settings().build());
		assertEquals(1, plan.getTabs().size());
		assertEquals(0, plan.getTabs().get(0).getTab());
		print(plan.getTabs().get(0));
	}

	@Test
	public void herbsWithoutPotionsJoinTheRecipeRows()
	{
		List<ItemFacts> bank = facts("Grimy ranarr weed", "Ranarr weed", "Snape grass", "Prayer potion(4)",
			"Grimy irit leaf", "Irit leaf", "Grimy kwuarm", "Kwuarm potion (unf)", "Limpwurt root");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, settings().potionLayout(PotionLayout.RECIPE_ROWS).build());
		plan.getTabs().forEach(LayoutEngineTest::print);
		// everything lands in the supplies tab; nothing left for herblore & farming
		assertEquals(1, plan.getTabs().size());
		TabLayout t = plan.getTabs().get(0);
		assertEquals(idOf("Grimy ranarr weed"), cell(t, 0, 0));
		assertEquals(idOf("Prayer potion(4)"), cell(t, 0, 4));
		// irit and kwuarm (no potions owned) share the next row as two 4 cell units
		assertEquals(idOf("Grimy irit leaf"), cell(t, 1, 0));
		assertEquals(idOf("Grimy kwuarm"), cell(t, 1, 4));
	}

	@Test
	public void nextGroupFillsBesideOutfitBlocks()
	{
		List<ItemFacts> bank = facts("Coins", "Graceful hood", "Graceful top", "Graceful legs", "Graceful boots",
			"Graceful gloves", "Graceful cape", "Clue scroll (hard)", "Scroll box (elite)", "Clue scroll (medium)",
			"Angler hat", "Angler top", "Angler waders", "Angler boots", "Rune axe", "Rune pickaxe", "Hammer", "Chisel",
			"Knife", "Tinderbox", "Small fishing net", "Spade");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, settings().skillColumns(com.tidytabs.layout.SkillColumns.EVERY_SKILL_APART).build());
		plan.getTabs().forEach(LayoutEngineTest::print);
		TabLayout main = plan.getTabs().get(plan.getTabs().size() - 1);
		// currency | graceful | pets side by side, clues as the very last slots (they leave no placeholder)
		assertEquals(idOf("Coins"), cell(main, 0, 0));
		assertEquals(idOf("Graceful hood"), cell(main, 0, 4));
		List<Integer> cells = main.getCells();
		// scroll boxes (they keep a placeholder) first, the actual clue scrolls last
		assertTrue(cells.indexOf(idOf("Scroll box (elite)")) < cells.indexOf(idOf("Clue scroll (hard)")));
		int lastClue = Math.max(cells.indexOf(idOf("Clue scroll (hard)")), cells.indexOf(idOf("Clue scroll (medium)")));
		assertEquals(cells.size() - 1, lastClue);
		assertTrue(cells.indexOf(idOf("Clue scroll (hard)")) >= 3 * 8);

		TabLayout skilling = plan.getTabs().stream().filter(t -> t.getTitle().equals("Skilling")).findFirst().get();
		// per skill, 4 tall columns: mining (pickaxe), smithing (hammer), then fishing: the angler outfit
		// column with its net in the next column, followed by woodcutting, firemaking, fletching...
		// every skill starts in a fresh column
		assertEquals(idOf("Rune pickaxe"), cell(skilling, 0, 0));
		assertEquals(idOf("Hammer"), cell(skilling, 0, 1));
		assertEquals(idOf("Angler hat"), cell(skilling, 0, 2));
		assertEquals(idOf("Angler boots"), cell(skilling, 3, 2));
		assertEquals(idOf("Small fishing net"), cell(skilling, 0, 3));
		assertTrue(skilling.getCells().size() <= 8 * 8); // more columns now: every skill starts a fresh one
	}

	@Test
	public void clueStepItemsGetTheirOwnSection()
	{
		// mithril platebody / green d'hide chaps are emote clue items; the bronze dagger isn't
		List<ItemFacts> bank = facts("Bandos chestplate", "Armadyl chainskirt", "Osmumten's fang", "Mithril platebody",
			"Green d'hide chaps", "Bronze dagger", "Shield left half");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, settings().build());
		TabLayout loot = plan.getTabs().stream().filter(t -> t.getTitle().startsWith("Loot")).findFirst().get();
		print(loot);
		java.util.Map<Integer, String> why = plan.getReasons();
		assertTrue(why.get(idOf("Mithril platebody")).contains("clue steps"));
		String section = loot.getSections().get(loot.getCellSections().get(loot.getCells().indexOf(idOf("Mithril platebody")))).getName();
		assertEquals("Clue step items", section);
		assertTrue(!why.get(idOf("Shield left half")).contains("clue"));
	}

	@Test
	public void oldArmourSetsGoToLootButOtherAttackStylesStay()
	{
		List<ItemFacts> bank = facts("Neitiznot faceguard", "Bandos chestplate", "Bandos tassets", "Primordial boots",
			"Osmumten's fang", "Inquisitor's mace", "Rune full helm", "Rune platebody", "Rune platelegs", "Rune boots",
			"Adamant full helm", "Adamant platebody", "Adamant platelegs", "Dharok's helm", "Dharok's platebody",
			"Dharok's platelegs");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, settings().build());
		java.util.Map<Integer, String> why = plan.getReasons();
		TabLayout gear = plan.tab(1);
		print(gear);
		for (String n : new String[]{"Rune full helm", "Rune platebody", "Rune platelegs", "Adamant full helm",
			"Adamant platebody", "Adamant platelegs"})
		{
			assertEquals(n + ": " + why.get(idOf(n)), -1, gear.getCells().indexOf(idOf(n)));
		}
		// the mace is the best crush weapon you own: not outclassed by the stab focused fang
		assertTrue(why.get(idOf("Inquisitor's mace")), gear.getCells().contains(idOf("Inquisitor's mace")));
		// dharok's helm is still a good helm (more defence than the faceguard), so the whole set stays
		assertTrue(why.get(idOf("Dharok's platebody")), gear.getCells().contains(idOf("Dharok's platebody")));
	}

	@Test
	public void aRuneCrossbowDoesNotKeepRuneArmourInTheGearTab()
	{
		List<ItemFacts> bank = facts("Neitiznot faceguard", "Bandos chestplate", "Bandos tassets", "Primordial boots",
			"Osmumten's fang", "Rune full helm", "Rune platebody", "Rune platelegs", "Rune boots", "Rune crossbow");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, settings().build());
		TabLayout gear = plan.tab(1);
		print(gear);
		for (String n : new String[]{"Rune platebody", "Rune crossbow"})
		{
			System.out.println("--- " + n + ": " + plan.getReasons().get(idOf(n)));
			System.out.println(plan.getDebug().get(idOf(n)));
		}
		assertTrue(gear.getCells().contains(idOf("Rune crossbow")));
		for (String n : new String[]{"Rune full helm", "Rune platebody", "Rune platelegs", "Rune boots"})
		{
			assertEquals(n, -1, gear.getCells().indexOf(idOf(n)));
		}
	}

	@Test
	public void outclassedPlaceholdersGoToLootBorrowedOnesStay()
	{
		List<ItemFacts> bank = new java.util.ArrayList<>(facts("Neitiznot faceguard", "Bandos chestplate",
			"Bandos tassets", "Osmumten's fang"));
		for (String n : new String[]{"Rune platebody", "Rune platelegs", "Torva platebody"})
		{
			bank.add(facts(n).get(0).toBuilder().placeholder(true).owned(false).quantity(0).build());
		}
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, settings().build());
		TabLayout gear = plan.tab(1);
		print(gear);
		System.out.println(plan.getReasons().get(idOf("Rune platebody")));
		assertEquals(-1, gear.getCells().indexOf(idOf("Rune platebody")));
		assertEquals(-1, gear.getCells().indexOf(idOf("Rune platelegs")));
		assertTrue(plan.getReasons().get(idOf("Rune platebody")).startsWith("Placeholder of gear you don't own; outclassed by Bandos"));
		// torva beats your bandos: it stays in the placeholder block
		assertTrue(gear.getCells().contains(idOf("Torva platebody")));
	}

	@Test
	public void strengthBeatsAccuracyAndBossGearStays()
	{
		List<ItemFacts> bank = facts("Fire cape", "Mythical cape", "Torva platebody", "Justiciar chestguard",
			"Twisted bow", "Toxic blowpipe", "Bandos chestplate");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, settings().build());
		java.util.Map<Integer, String> why = plan.getReasons();
		why.forEach((id, r) -> System.out.println(LayoutEngineTest.nameOf(id) + " -> " + r));
		// +4 strength beats +6 crush accuracy
		assertTrue(why.get(idOf("Fire cape")).startsWith("Best melee cape"));
		// wiki boss setups still use these, even next to torva / a twisted bow
		assertTrue(why.get(idOf("Justiciar chestguard")).contains("never outclassed"));
		assertTrue(why.get(idOf("Toxic blowpipe")).contains("never outclassed")
			|| why.get(idOf("Toxic blowpipe")).startsWith("Spec weapon"));
	}

	@Test
	public void bossGearSitsNearTheTop()
	{
		List<ItemFacts> bank = new java.util.ArrayList<>(facts("Osmumten's fang", "Avernic defender",
			"Dragon defender", "Neitiznot faceguard", "Bandos chestplate", "Bandos tassets", "Rune scimitar",
			"Twisted bow", "Toxic blowpipe", "Dragon claws", "Dragon warhammer", "Abyssal whip", "Granite maul",
			"Armadyl godsword", "Saradomin godsword", "Zamorakian hasta", "Dragon dagger", "Dragon scimitar",
			"Dragon longsword", "Barrelchest anchor", "Dragon mace", "Dragon battleaxe", "Dragon halberd"));
		// a scythe you sold: only its placeholder is left
		bank.add(facts("Scythe of vitur").get(0).toBuilder().placeholder(true).owned(false).quantity(0).build());

		LayoutEngine.Plan main = LayoutEngine.plan(bank, settings().build());
		TabLayout gear = main.tab(1);
		print(gear);
		int scythe = gear.getCells().indexOf(idOf("Scythe of vitur"));
		int defender = gear.getCells().indexOf(idOf("Dragon defender"));
		String scytheSection = gear.getSections().get(gear.getCellSections().get(scythe)).getName();
		assertEquals("Boss gear to buy back (placeholders)", scytheSection);
		// boss gear comes right after the 5 row best-in-slot block
		assertTrue(defender >= 5 * 8 && defender < 8 * 8);
		assertTrue(scythe < 8 * 8);
		// the blowpipe is the most used spec weapon: it gets a spot next to the best gear
		assertTrue(gear.getCells().indexOf(idOf("Toxic blowpipe")) < 5 * 8);

		LayoutEngine.Plan iron = LayoutEngine.plan(bank, settings().mainAccount(false).build());
		TabLayout ironGear = iron.tab(1);
		int ironScythe = ironGear.getCells().indexOf(idOf("Scythe of vitur"));
		assertEquals("Placeholders (not owned)",
			ironGear.getSections().get(ironGear.getCellSections().get(ironScythe)).getName());
	}

	@Test
	public void dragonBootsDoNotKeepEveryDragonItem()
	{
		List<ItemFacts> bank = facts("Neitiznot faceguard", "Bandos chestplate", "Bandos tassets", "Primordial boots",
			"Osmumten's fang", "Avernic defender", "Dragon boots", "Dragon med helm", "Dragon platebody",
			"Dragon platelegs", "Dragon gloves", "Toxic blowpipe", "Twisted bow");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, settings().build());
		java.util.Map<Integer, String> why = plan.getReasons();
		TabLayout gear = plan.tab(1);
		print(gear);
		for (String n : new String[]{"Dragon gloves", "Dragon med helm", "Dragon platebody", "Dragon platelegs"})
		{
			System.out.println(n + " -> " + why.get(idOf(n)));
			System.out.println(plan.getDebug().get(idOf(n)));
		}
		for (String n : new String[]{"Dragon boots", "Dragon med helm", "Dragon platebody", "Dragon platelegs"})
		{
			assertEquals(n, -1, gear.getCells().indexOf(idOf(n)));
		}
		assertTrue(why.get(idOf("Dragon boots")).contains("wiki boss pick, but Primordial boots"));
		// nothing you own beats the blowpipe on every stat: still protected
		assertTrue(gear.getCells().contains(idOf("Toxic blowpipe")));
	}

	@Test
	public void voidIsOneTwoByThreeBlock()
	{
		List<ItemFacts> bank = facts("Neitiznot faceguard", "Bandos chestplate", "Osmumten's fang", "Twisted bow",
			"Void melee helm", "Void ranger helm", "Void mage helm", "Void knight gloves", "Elite void top",
			"Elite void robe", "Dragon claws");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, settings().build());
		TabLayout gear = plan.tab(1);
		print(gear);
		int melee = gear.getCells().indexOf(idOf("Void melee helm"));
		assertEquals(melee + 1, gear.getCells().indexOf(idOf("Void ranger helm")));
		assertEquals(melee + 8, gear.getCells().indexOf(idOf("Elite void top")));
		assertEquals(melee + 9, gear.getCells().indexOf(idOf("Void mage helm")));
		assertEquals(melee + 16, gear.getCells().indexOf(idOf("Elite void robe")));
		assertEquals(melee + 17, gear.getCells().indexOf(idOf("Void knight gloves")));
		// right of the best-in-slot block, under the spec weapon
		assertEquals(6, melee % 8);
	}

	@Test
	public void aSetMovesAsAWholeEvenIfOnePieceHoldsUp()
	{
		// you sold your armadyl: chestplate and chainskirt are beaten by masori, the helm still beats your coif
		List<ItemFacts> bank = new java.util.ArrayList<>(facts("Masori body (f)", "Masori chaps (f)", "Bandos coif",
			"Twisted bow", "Neitiznot faceguard"));
		for (String n : new String[]{"Armadyl helmet", "Armadyl chestplate", "Armadyl chainskirt"})
		{
			bank.add(facts(n).get(0).toBuilder().placeholder(true).owned(false).quantity(0).build());
		}
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, settings().build());
		TabLayout gear = plan.tab(1);
		print(gear);
		for (String n : new String[]{"Armadyl helmet", "Armadyl chestplate", "Armadyl chainskirt"})
		{
			System.out.println(n + " -> " + plan.getReasons().get(idOf(n)));
			assertEquals(n, -1, gear.getCells().indexOf(idOf(n)));
		}
		assertTrue(plan.getReasons().get(idOf("Armadyl helmet")).contains("moves with its set: 2 of the 3 armadyl"));
	}

	@Test
	public void goldsmithGauntletsAreSkillingGear()
	{
		List<ItemFacts> bank = facts("Bandos chestplate", "Goldsmith gauntlets", "Cooking gauntlets", "Ice gloves", "Chisel");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, settings().build());
		TabLayout skilling = plan.getTabs().stream().filter(t -> t.getTitle().equals("Skilling")).findFirst().get();
		print(skilling);
		assertTrue(skilling.getCells().contains(idOf("Goldsmith gauntlets")));
		assertTrue(skilling.getCells().contains(idOf("Cooking gauntlets")));
		assertTrue(!plan.tab(1).getCells().contains(idOf("Goldsmith gauntlets")));
	}

	@Test
	public void essencePouchesAreRunecraftTools()
	{
		List<ItemFacts> bank = facts("Small pouch", "Medium pouch", "Large pouch", "Giant pouch", "Pure essence",
			"Nature talisman", "Fire talisman", "Air talisman");
		LayoutEngine.Plan plan = LayoutEngine.plan(bank, settings().build());
		TabLayout skilling = plan.getTabs().stream().filter(t -> t.getTitle().equals("Skilling")).findFirst().get();
		print(skilling);
		// one runecraft section, biggest pouch first
		assertEquals(idOf("Giant pouch"), cell(skilling, 0, 0));
		assertEquals(idOf("Small pouch"), cell(skilling, 3, 0));
		// talismans after the pouches, in altar order
		assertEquals(idOf("Air talisman"), cell(skilling, 0, 1));
		assertEquals(idOf("Fire talisman"), cell(skilling, 1, 1));
		assertEquals(idOf("Nature talisman"), cell(skilling, 2, 1));
	}
}
