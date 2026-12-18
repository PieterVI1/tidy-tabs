package com.tidytabs.layout;

import com.tidytabs.model.ItemFacts;
import com.tidytabs.model.TabKind;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import lombok.Value;

/** Decides which tab and group a (non combat gear) item belongs to. */
public final class Classifier
{
	private Classifier()
	{
	}

	/** Group keys, in display order per tab. */
	public enum Group
	{
		// main tab
		CURRENCY(TabKind.MAIN, "Currency"),
		GRACEFUL(TabKind.MAIN, "Graceful"),
		// drops to be proud of: shown every time you open the bank
		PETS(TabKind.MAIN, "Pets"),
		// last: clues leave no placeholder, so nothing should sit behind them
		CLUES(TabKind.MAIN, "Clue scrolls"),
		// gear tab: the gear planner's best-in-slot blocks (never returned by classify)
		GEAR(TabKind.GEAR, "Combat gear"),
		// always goes with the combat gear (or to misc, see slayerInGearTab)
		SLAYER(TabKind.GEAR, "Slayer"),
		// supplies tab
		AMMO(TabKind.SUPPLIES, "Ammo"),
		RUNES(TabKind.SUPPLIES, "Runes"),
		ELEMENTAL_STAFFS(TabKind.SUPPLIES, "Elemental staffs"),
		POTIONS(TabKind.SUPPLIES, "Potions"),
		FOOD(TabKind.SUPPLIES, "Food"),
		// teleports tab
		TELEPORT_JEWELLERY(TabKind.TELEPORTS, "Teleport jewellery & capes"),
		TELEPORT_TABLETS(TabKind.TELEPORTS, "Teleport tablets"),
		TELEPORT_SCROLLS(TabKind.TELEPORTS, "Teleport scrolls"),
		TELEPORT_OTHER(TabKind.TELEPORTS, "Other teleports"),
		// skilling tab
		// outfits first so tools can fill the space next to the last row of outfit blocks
		SKILLING_OUTFITS(TabKind.SKILLING, "Skilling outfits"),
		TOOLS(TabKind.SKILLING, "Tools"),
		SKILLING_JEWELLERY(TabKind.SKILLING, "Skilling wearables, jewellery & tiaras"),
		// repair kits, cannonballs, salvage, ship parts, paints...
		SAILING(TabKind.SKILLING, "Sailing"),
		// resources tab
		LOGS(TabKind.RESOURCES, "Logs"),
		PLANKS(TabKind.RESOURCES, "Planks"),
		ORES(TabKind.RESOURCES, "Ores"),
		BARS(TabKind.RESOURCES, "Bars"),
		GEMS_UNCUT(TabKind.RESOURCES, "Uncut gems"),
		GEMS_CUT(TabKind.RESOURCES, "Cut gems"),
		RAW_FOOD(TabKind.RESOURCES, "Raw fish & meat"),
		HIDES(TabKind.RESOURCES, "Hides & leather"),
		// meat and furs of hunted creatures (larupia, kyatt, kebbits, antelopes...)
		HUNTER(TabKind.RESOURCES, "Hunter meat & furs"),
		BONES(TabKind.RESOURCES, "Bones & ashes"),
		ESSENCE(TabKind.RESOURCES, "Essence"),
		CRAFTING(TabKind.RESOURCES, "Crafting"),
		// herblore & farming tab
		HERBS_GRIMY(TabKind.HERBLORE, "Grimy herbs"),
		HERBLORE_TOOLS(TabKind.HERBLORE, "Herblore tools"),
		HERBS_CLEAN(TabKind.HERBLORE, "Clean herbs"),
		UNF_POTIONS(TabKind.HERBLORE, "Unfinished potions"),
		SECONDARIES(TabKind.HERBLORE, "Secondaries"),
		SEEDS(TabKind.HERBLORE, "Seeds"),
		SAPLINGS(TabKind.HERBLORE, "Saplings"),
		PRODUCE(TabKind.HERBLORE, "Produce"),
		// capes & cosmetics tab
		SKILL_CAPES(TabKind.COSMETICS, "Skill capes & hoods"),
		OUTFITS(TabKind.COSMETICS, "Outfits & cosmetics"),
		// costumes, toys and clue rewards your costume room furniture can hold
		HOUSE(TabKind.COSMETICS, "Fits in your house"),

		// loot & misc tab
		ALCHABLES(TabKind.LOOT, "Alchables"),
		DROPS(TabKind.LOOT, "Drops"),
		TRASH(TabKind.LOOT, "Trash"),
		CLUE_ITEMS(TabKind.LOOT, "Clue step items"),
		QUEST(TabKind.LOOT, "Quest items"),
		QUEST_DONE(TabKind.LOOT, "Finished quest items"),
		OTHER(TabKind.LOOT, "Other");

		private final TabKind kind;
		private final String label;

		Group(TabKind kind, String label)
		{
			this.kind = kind;
			this.label = label;
		}

		public TabKind getKind()
		{
			return kind;
		}

		public String getLabel()
		{
			return label;
		}
	}

	@Value
	public static class Placement
	{
		Group group;
		/** Sub key used to keep related items together (potion family, herb type...). */
		String key;
	}

	/** Slayer-only equipment and supplies, matched on lower-case name prefix. */
	private static final Set<String> SLAYER_NAMES = new HashSet<>(Arrays.asList(
		"enchanted gem", "eternal gem", "nose peg", "earmuffs", "facemask", "spiny helmet", "reinforced goggles",
		"mirror shield", "v's shield", "leaf-bladed spear", "leaf-bladed sword", "leaf-bladed battleaxe",
		"rock hammer", "rock thrownhammer", "granite hammer", "bag of salt", "ice cooler", "fungicide spray",
		"fungicide", "insulated boots", "witchwood icon", "slayer gloves", "boots of stone", "boots of brimstone",
		"granite boots", "unlit bug lantern", "lit bug lantern", "fishing explosive", "super fishing explosive",
		"slayer's staff", "slayer's staff (e)", "slayer bell", "looting bag",
		"brine sabre", "expeditious bracelet", "bracelet of slaughter", "bonecrusher", "bonecrusher necklace",
		"ash sanctifier", "dragonbone necklace", "slayer ring", "slayer ring (eternal)", "dark totem"));

	private static final Set<String> CURRENCY = new HashSet<>(Arrays.asList(
		"coins", "platinum token", "tokkul", "trading sticks", "numulite", "mark of grace", "abyssal pearls",
		"golden nugget", "unidentified minerals", "stardust", "warrior guild token", "castle wars ticket",
		"mermaid's tear", "molch pearl", "hallowed mark", "crystal shard", "termites", "agility arena ticket",
		"ecto-token", "frog token", "ancient shard", "anima-infused bark"));

	/** Keys (and the Skotizo totem) that open a boss lair or reward chest: spent like currency, so in the main tab with it. */
	static final Set<String> ACCESS_KEYS = new HashSet<>(Arrays.asList(
		"brimstone key", "mossy key", "giant key", "crystal key", "enhanced crystal key", "larran's key",
		"ecumenical key", "ecumenical key shard", "muddy key", "dark totem", "dark totem base", "dark totem middle",
		"dark totem top"));

	/** Skill order as in the skills tab, then the other achievement capes. */
	static final List<String> CAPE_ORDER = Arrays.asList(
		"attack", "hitpoints", "mining", "strength", "agility", "smithing", "defence", "herblore", "fishing",
		"ranging", "thieving", "cooking", "prayer", "crafting", "firemaking", "magic", "fletching", "woodcutting",
		"runecraft", "slayer", "farming", "construct.", "hunter", "sailing", "quest point", "music",
		"achievement diary", "max");

	/** "Attack cape(t)" / "Attack hood" -> "attack"; null when not a skill (or achievement) cape or hood. */
	static String capeKey(String name)
	{
		String n = name.toLowerCase(Locale.ROOT).replaceAll("\\s*\\(t\\)$", "").trim();
		String key = null;
		if (n.endsWith(" cape"))
		{
			key = n.substring(0, n.length() - " cape".length());
		}
		else if (n.endsWith(" hood"))
		{
			key = n.substring(0, n.length() - " hood".length());
		}
		if ("woodcut.".equals(key))
		{
			key = "woodcutting"; // "Woodcut. cape(t)" next to "Woodcutting hood"
		}
		return key != null && CAPE_ORDER.contains(key) ? key : null;
	}

	public static boolean isSkillCape(ItemFacts item)
	{
		return capeKey(item.getName()) != null;
	}

	static boolean isHood(ItemFacts item)
	{
		return item.getName().toLowerCase(Locale.ROOT).endsWith(" hood");
	}

	/** Arrows, bolts, darts, knives, javelins, chinchompas: stackable ranged ammo. */
	public static boolean isAmmo(ItemFacts item)
	{
		if (item.getEquip() == null)
		{
			return false;
		}
		String n = item.getName().toLowerCase(Locale.ROOT).replaceAll("\\s*\\(.*\\)$", "");
		if (n.contains("blessing") || n.contains("grapple"))
		{
			return false; // ammo slot, but a prayer item / an agility shortcut item
		}
		if (item.getEquip().getSlot() == com.tidytabs.model.Slot.AMMO)
		{
			return true;
		}
		return n.endsWith(" dart") || n.endsWith(" knife") || n.endsWith(" thrownaxe") || n.endsWith(" javelin")
			|| n.endsWith("chinchompa") || n.equals("toktz-xil-ul");
	}

	/** Skilling outfit name stem -> skill (as in {@link #CAPE_ORDER}). */
	private static final java.util.Map<String, String> OUTFIT_SKILLS = new java.util.HashMap<>();

	static
	{
		OUTFIT_SKILLS.put("angler", "fishing");
		OUTFIT_SKILLS.put("spirit", "fishing");
		OUTFIT_SKILLS.put("prospector", "mining");
		OUTFIT_SKILLS.put("golden", "mining");
		OUTFIT_SKILLS.put("lumberjack", "woodcutting");
		OUTFIT_SKILLS.put("forestry", "woodcutting");
		OUTFIT_SKILLS.put("farmer's", "farming");
		OUTFIT_SKILLS.put("pyromancer", "firemaking");
		OUTFIT_SKILLS.put("rogue", "thieving");
		OUTFIT_SKILLS.put("carpenter's", "construct.");
		OUTFIT_SKILLS.put("smiths", "smithing");
		OUTFIT_SKILLS.put("zealot's", "prayer");
		OUTFIT_SKILLS.put("guild", "hunter");
		OUTFIT_SKILLS.put("larupia", "hunter");
		OUTFIT_SKILLS.put("graahk", "hunter");
		OUTFIT_SKILLS.put("kyatt", "hunter");
	}

	public static boolean isGraceful(ItemFacts item)
	{
		return item.getEquip() != null && item.getName().toLowerCase(Locale.ROOT).startsWith("graceful ");
	}

	/** The skill a skilling outfit piece belongs to (e.g. "fishing" for an angler top), or null. */
	public static String outfitSkill(ItemFacts item)
	{
		if (item.getEquip() == null)
		{
			return null;
		}
		// "Hat of the Eye (red)": colour suffix doesn't matter
		String n = item.getName().toLowerCase(Locale.ROOT).replaceAll("\\s*\\(.*\\)$", "");
		if (n.endsWith(" of the eye"))
		{
			return "runecraft";
		}
		String stem = SetColumns.stem(item.getName());
		return stem == null ? null : OUTFIT_SKILLS.get(stem);
	}

	/** Skills tools are grouped by in the skilling tab, in this order. */
	static final List<String> TOOL_SKILLS = Arrays.asList("mining", "woodcutting", "fishing", "farming", "hunter",
		"crafting", "smithing", "fletching", "firemaking", "construction", "herblore", "runecraft", "other");

	/** Elements in rune order: the four elemental runes, then the combination runes. */
	static final List<String> STAFF_ELEMENTS = Arrays.asList("air", "water", "earth", "fire", "mist", "dust", "mud",
		"smoke", "steam", "lava");

	/**
	 * Elemental staffs (infinite runes) by element, then tier: staff of air, air battlestaff, mystic air staff,
	 * staff of water... -1 for anything else.
	 */
	public static int elementalStaffRank(String name)
	{
		// "(or)" ornament kits, "(Members)" on free worlds
		String n = name.toLowerCase(Locale.ROOT).replaceAll("\\s*\\(.*\\)$", "");
		String[][] tiers = {{"staff of ", ""}, {"", " battlestaff"}, {"mystic ", " staff"}};
		for (int t = 0; t < tiers.length; t++)
		{
			if (n.startsWith(tiers[t][0]) && n.endsWith(tiers[t][1]))
			{
				int e = STAFF_ELEMENTS.indexOf(n.substring(tiers[t][0].length(), n.length() - tiers[t][1].length()));
				if (e >= 0)
				{
					return e * tiers.length + t;
				}
			}
		}
		return -1;
	}

	public static boolean isElementalStaff(ItemFacts item)
	{
		return elementalStaffRank(item.getName()) >= 0;
	}

	/** Wearables that are mostly used to get around: fairy ring staffs. */
	static final Set<String> TELEPORT_GEAR = new HashSet<>(Arrays.asList("dramen staff", "lunar staff"));

	/**
	 * Achievement diary rewards that teleport from some tier on. All tiers go together with the teleports, so
	 * a Kandarin headgear 1 doesn't end up in the gear tab while its tier 4 sits with the teleports.
	 */
	static final List<String> DIARY_ITEMS = Arrays.asList("ardougne cloak", "desert amulet", "explorer's ring",
		"fremennik sea boots", "kandarin headgear", "karamja gloves", "morytania legs", "rada's blessing",
		"western banner", "wilderness sword");

	static boolean isDiaryItem(String name)
	{
		String n = name.toLowerCase(Locale.ROOT);
		for (String d : DIARY_ITEMS)
		{
			if (n.startsWith(d + " "))
			{
				return true;
			}
		}
		return false;
	}

	/** Teleport items: the wiki's teleport category plus {@link #TELEPORT_GEAR} and the diary rewards. */
	public static boolean isTeleport(ItemFacts item)
	{
		return item.hasTag("teleport") || TELEPORT_GEAR.contains(item.getName().toLowerCase(Locale.ROOT))
			|| isDiaryItem(item.getName());
	}

	/** Skilling items the wiki doesn't list as tools: storage bags, firelighters, hunter jars, compost... */
	static final Set<String> EXTRA_TOOLS = new HashSet<>(Arrays.asList("clockwork", "coal bag", "open coal bag",
		"gem bag", "open gem bag", "fish barrel", "open fish barrel", "log basket", "open log basket", "herb sack",
		"open herb sack", "seed box", "open seed box", "tackle box", "plank sack", "impling jar", "butterfly jar",
		"red firelighter", "green firelighter", "blue firelighter", "purple firelighter", "white firelighter",
		"compost", "supercompost", "ultracompost", "bow string spool", "hunter kit", "huntsman's kit",
		// gem storage, bait, mixology and other newer skilling kit the wiki doesn't tag as tools
		"gem pouch", "open gem pouch", "gem satchel", "open gem satchel", "gem tote", "open gem tote", "gem sack",
		"open gem sack", "diabolic worms", "shark lure", "fine fish offcuts", "makeshift spear", "bottomless milk bucket",
		"bottomless milk bucket (empty)", "chugging barrel", "reagent pouch", "open reagent pouch", "silklined herb sack",
		"open silklined herb sack"));

	/**
	 * Crafting supplies the wiki doesn't list as crafting items (glassmaking ingredients, silk, dyes), or
	 * lists as food (clay, seaweed, buckets of water for soft clay).
	 */
	static final Set<String> CRAFTING_SUPPLIES = new HashSet<>(Arrays.asList("bucket of sand", "soda ash", "clay",
		"soft clay", "seaweed", "giant seaweed", "bucket of water", "silk", "battlestaff", "red dye", "yellow dye",
		"blue dye", "orange dye", "green dye", "purple dye", "pink dye", "ball of cotton", "bolt of cotton", "bolt of canvas",
		"bale of flax", "pheasant tail feathers"));

	/** Raw furs (bear, kebbit, larupia, antelope...), with the hides. Sailing cargo crates of fur stay out. */
	static boolean isFur(String n)
	{
		return (n.equals("fur") || n.endsWith(" fur")) && !n.startsWith("crate of ");
	}

	/** Other loot from hunted creatures (spikes, bird feathers, antlers, jerboa tails...): with the hunter meat and furs. */
	static final Set<String> HUNTER_MATERIALS = new HashSet<>(Arrays.asList("kebbit spike", "long kebbit spike",
		"kebbit claws", "stripy feather", "red feather", "yellow feather", "orange feather", "blue feather",
		"hunter spear tips", "sunlight antelope antler", "moonlight antelope antler", "antelope hoof shard",
		"jerboa tail", "large jerboa tail", "wyrmscraig goat hoof",
		// rare creature parts and reward sacks from hunter rumours
		"chinchompa tuft", "red chinchompa tuft", "kebbity tuft", "herby tuft", "tailfeathers", "blue butterfly wing",
		"white butterfly wing", "black butterfly wing", "sunlight moth wing", "moonlight moth wing", "swamp lizard claw",
		"salamander claw", "orange salamander claw", "red salamander claw", "larupia ear", "graahk horn spur",
		"kyatt tooth chip", "fox fluff", "hunters' loot sack (basic)", "hunters' loot sack (adept)",
		"hunters' loot sack (expert)", "hunters' loot sack (master)", "hunters' loot sack (supplies)"));

	/** Key of the {@link #HUNTER_MATERIALS} inside the hunter group: after the meat and furs. */
	static final String HUNTER_MATERIAL = "hunter material";

	/** Hunter's fur and meat pouches (open or closed): hunter tools. */
	static boolean isHunterPouch(String n)
	{
		return n.matches("(small|medium|large) (fur|meat) pouch( \\(open\\))?");
	}

	/** Eaten for the healing (or to lower your hitpoints) though the wiki doesn't list them as food. */
	static final Set<String> EXTRA_FOOD = new HashSet<>(Arrays.asList("purple sweets", "bones to peaches",
		"dwarven rock cake", "locator orb", "waterskin(4)", "waterskin(3)", "waterskin(2)", "waterskin(1)",
		"waterskin(0)"));

	/** Herblore secondaries the wiki lists as potions or not at all: vials and coconut milk. */
	static final Set<String> EXTRA_SECONDARIES = new HashSet<>(Arrays.asList("vial", "vial of water", "coconut milk",
		"mox paste", "aga paste", "lye paste"));

	/** Rune-like supplies: blighted spell sacks and the pages that charge the tomes. */
	static boolean isRuneSupply(String n)
	{
		return n.startsWith("blighted ") && n.endsWith(" sack") || n.equals("burnt page") || n.equals("soaked page");
	}

	/** Combat boosts that aren't potions: with the potions. */
	static final Set<String> BOOSTS = new HashSet<>(Arrays.asList("imbued heart", "saturated heart"));

	/** Dwarf multicannon parts: one cannon, kept together with the slayer gear. */
	static final Set<String> CANNON_PARTS = new HashSet<>(Arrays.asList("cannon base", "cannon stand",
		"cannon barrels", "cannon furnace"));

	/** Gold and gem jewellery straight from the furnace, waiting to be enchanted: a crafting product, not a tool. */
	static boolean isUnenchantedJewellery(String n)
	{
		return n.matches("(gold|opal|jade|topaz|sapphire|emerald|ruby|diamond|dragonstone|onyx|zenyte) "
			+ "(ring|necklace|amulet|bracelet|amulet \\(u\\))");
	}

	/** Key of the unenchanted jewellery inside the crafting group. */
	static final String JEWELLERY = "jewellery";

	/** The skill a tool is for, by name ("Dragon pickaxe" -> mining). "other" when unknown. */
	static String toolSkill(String name)
	{
		String full = name.toLowerCase(Locale.ROOT);
		String n = full.replaceAll("\\s*\\(.*\\)$", "");
		if (n.contains("pickaxe") || n.equals("coal bag") || n.matches("(open )?gem (bag|pouch|satchel|tote|sack)"))
		{
			return "mining";
		}
		if (n.equals("axe") || n.endsWith(" axe") || n.contains("machete") || n.contains("log basket"))
		{
			return "woodcutting";
		}
		if (n.contains("fishing") || n.contains("harpoon") || n.contains("lobster pot") || n.endsWith(" net")
			|| n.contains("bait") || n.equals("feather") || n.contains("fish barrel") || n.contains("karambwan vessel")
			|| n.contains("barbarian rod") || n.equals("sandworms") || n.equals("spirit flakes") || n.contains("tackle box")
			|| n.equals("diabolic worms") || n.equals("shark lure") || n.equals("fine fish offcuts"))
		{
			// butterfly and insect nets catch butterflies and moths: hunter, not fishing
			return n.contains("butterfly") || n.contains("insect net") ? "hunter" : "fishing";
		}
		if (n.equals("spade") || n.equals("rake") || n.contains("dibber") || n.contains("secateurs") || n.contains("trowel")
			|| n.contains("watering can") || n.contains("compost bucket") || n.contains("plant pot") || n.contains("plant cure")
			|| n.equals("basket") || n.endsWith("sack") && !n.contains("herb sack") && !n.contains("plank sack")
			|| n.contains("compost") || n.contains("seed box")
			|| full.matches("(apples|bananas|oranges|strawberries|tomatoes)\\(\\d\\)"))
		{
			return "farming";
		}
		if (n.contains("snare") || n.contains("box trap") || n.contains("net trap") || n.equals("hunter kit") || n.equals("huntsman's kit") || n.equals("makeshift spear") || n.contains("butterfly") || n.contains("noose wand")
			|| n.contains("teasing stick") || n.contains("impling jar") || n.equals("clockwork") || isHunterPouch(full))
		{
			return "hunter";
		}
		if (n.endsWith("chisel") || n.equals("needle") || n.equals("costume needle") || n.equals("thread") || n.contains("glassblowing") || n.contains("mould")
			|| n.equals("shears"))
		{
			return "crafting";
		}
		if (n.equals("hammer") || n.contains("imcando hammer"))
		{
			return "smithing";
		}
		if (n.equals("knife") || n.equals("bow string spool"))
		{
			return "fletching";
		}
		if (n.equals("tinderbox") || n.contains("firelighter") || n.startsWith("bruma torch"))
		{
			return "firemaking";
		}
		if (n.endsWith("saw"))
		{
			return "construction";
		}
		if (n.endsWith("plank sack"))
		{
			return "construction";
		}
		if (n.startsWith("bottomless milk bucket"))
		{
			return "cooking";
		}
		if (n.contains("pestle and mortar") || n.endsWith("herb sack") || n.endsWith("reagent pouch") || n.equals("chugging barrel"))
		{
			return "herblore";
		}
		return "other";
	}

	/** Worn for a skilling effect, not for combat, even though some have a few defence points. */
	private static final java.util.Set<String> SKILLING_WEARABLES = new java.util.HashSet<>(Arrays.asList(
		"goldsmith gauntlets", "cooking gauntlets", "ice gloves", "boots of lightness", "spottier cape",
		"spotted cape", "gloves of silence", "mith grapple", "hallowed grapple"));

	public static boolean isSkillingWearable(ItemFacts item)
	{
		return SKILLING_WEARABLES.contains(item.getName().toLowerCase(Locale.ROOT));
	}

	/** Clue scrolls and the things a clue step hands you (challenge scrolls, puzzle / light boxes, keys...). */
	static boolean isClueItem(String n)
	{
		return n.startsWith("clue scroll") || n.startsWith("scroll box") || n.startsWith("reward casket")
			|| n.startsWith("clue bottle") || n.startsWith("clue geode") || n.startsWith("clue nest")
			|| n.startsWith("challenge scroll") || n.startsWith("puzzle box") || n.startsWith("light box")
			|| n.startsWith("torn clue scroll") || n.matches("key \\((beginner|easy|medium|hard|elite|master)\\)");
	}

	public static boolean isSlayerItem(ItemFacts item)
	{
		String n = item.getName().toLowerCase(Locale.ROOT);
		if (n.matches("(red|orange|brown|yellow) spice.*"))
		{
			return false; // hell-rat spices: the wiki files the yellow one under slayer, they're quest items
		}
		return SLAYER_NAMES.contains(n) || n.startsWith("slayer ring") || n.startsWith("enchanted gem")
			|| item.hasTag("slayer");
	}

	/**
	 * Classifies an item that is NOT handled as combat gear.
	 */
	/** Key of the fletching materials inside the crafting group, which keeps them together. */
	static final String FLETCHING = "fletching";

	static boolean isFletchingMaterial(String n)
	{
		return n.endsWith(" bolts (unf)") || n.equals("arrow shaft") || n.equals("headless arrow") || n.equals("bow string")
			|| n.endsWith(" arrowtips") || n.endsWith(" dart tip") || n.endsWith(" javelin heads")
			|| n.endsWith(" bow (u)") || n.endsWith("shortbow (u)") || n.endsWith("longbow (u)")
			|| n.endsWith(" bolt tips") || n.endsWith(" limbs") || n.endsWith(" stock")
			// atlatl darts and seeking arrows, and the feathers that stand in for normal ones
			|| n.endsWith(" dart tips") || n.endsWith(" dart shaft") || n.endsWith(" arrow shaft") || n.matches("(seeking )?headless (arrow|atlatl dart)")
			|| n.equals("gryphon feather") || n.equals("stymphike feather");
	}

	/** Sailing kinds in the order they sit in the group. */
	static final List<String> SAILING_KINDS = Arrays.asList("repair kit", "cannonball", "salvage", "ship part", "paint",
		"other");

	/** Tags that win over the wiki's Sailing category: these items belong with the rest of their kind. */
	private static final List<String> NOT_SAILING_TAGS = Arrays.asList("log", "ore", "bar", "food", "fish", "potion",
		"potion_unf", "teleport", "rune", "secondary", "seed", "herb", "gem", "bone", "clue", "pet", "tool", "jewellery");

	/**
	 * The Sailing kind (see {@link #SAILING_KINDS}) of a Sailing supply, or null. Wiki Sailing items count
	 * unless they're materials or supplies of another kind (camphor logs, planks, lead bars, fish...) or keys
	 * (the stormy key stays in misc with the other keys);
	 * repair kits, cannonballs and boat bottles count by name.
	 */
	static String sailingKind(ItemFacts item, String n)
	{
		if (n.contains("cannonball"))
		{
			return "cannonball";
		}
		boolean byName = n.endsWith("repair kit") || n.startsWith("boat bottle");
		if (!byName)
		{
			if (!item.hasTag("sailing") || item.getEquip() != null || n.endsWith(" plank") || n.endsWith(" logs")
				|| n.endsWith(" ore") || n.endsWith(" nails") || n.endsWith(" key"))
			{
				return null;
			}
			for (String tag : NOT_SAILING_TAGS)
			{
				if (item.hasTag(tag))
				{
					return null;
				}
			}
		}
		if (n.endsWith("repair kit"))
		{
			return "repair kit";
		}
		if (n.contains("salvage"))
		{
			return "salvage";
		}
		if (n.endsWith(" parts") || n.contains("keel") || n.contains("hull") || n.contains("sail"))
		{
			return "ship part";
		}
		if (n.endsWith(" paint"))
		{
			return "paint";
		}
		return "other";
	}

	public static Placement classify(ItemFacts item, LayoutSettings settings)
	{
		// free-to-play worlds show members items as "Headless arrow (Members)"
		String n = item.getName().toLowerCase(Locale.ROOT).replaceFirst(" \\(members\\)$", "");
		String fam = item.familyName();

		if (elementalStaffRank(n) >= 0)
		{
			return new Placement(Group.ELEMENTAL_STAFFS, n);
		}
		if (CURRENCY.contains(n) || ACCESS_KEYS.contains(n))
		{
			return new Placement(Group.CURRENCY, n);
		}
		if (CANNON_PARTS.contains(n))
		{
			return new Placement(settings.isSlayerInGearTab() ? Group.SLAYER : Group.OTHER, "cannon");
		}
		if (EXTRA_SECONDARIES.contains(n))
		{
			return new Placement(Group.SECONDARIES, n); // vials get filled with water for unfinished potions
		}
		if (n.matches("compost potion\\(\\d\\)"))
		{
			return new Placement(Group.TOOLS, "farming"); // only ever used on compost bins
		}
		if (EXTRA_TOOLS.contains(n))
		{
			String skill = toolSkill(item.getName());
			return new Placement("herblore".equals(skill) ? Group.HERBLORE_TOOLS : Group.TOOLS, skill);
		}
		if (CRAFTING_SUPPLIES.contains(n))
		{
			return new Placement(Group.CRAFTING, n);
		}
		if ((isFur(n) || n.startsWith("raw ")) && Levels.hunter(n) >= 0)
		{
			return new Placement(Group.HUNTER, n); // hunted meat and fur together, apart from fish and hides
		}
		if (HUNTER_MATERIALS.contains(n))
		{
			return new Placement(Group.HUNTER, HUNTER_MATERIAL);
		}
		if (isFur(n))
		{
			return new Placement(Group.HIDES, n); // bear and wolf fur
		}
		if (isHunterPouch(n))
		{
			return new Placement(Group.TOOLS, "hunter");
		}
		if (EXTRA_FOOD.contains(n))
		{
			return new Placement(Group.FOOD, n);
		}
		if (BOOSTS.contains(n))
		{
			return new Placement(Group.POTIONS, n);
		}
		if (isRuneSupply(n))
		{
			return new Placement(Group.RUNES, n);
		}
		if (n.equals("clue box"))
		{
			return new Placement(Group.CLUES, n); // holds your clue scrolls
		}
		if (n.startsWith("bird nest"))
		{
			// every nest (empty, seeds, ring, egg) ends up crushed for saradomin brews: beside the crushed nests
			return new Placement(Group.SECONDARIES, "crushed nest");
		}
		if (n.endsWith(" nails"))
		{
			return new Placement(Group.PLANKS, "nails"); // construction: used with the planks
		}
		if (n.startsWith("bruma torch"))
		{
			return new Placement(Group.TOOLS, "firemaking"); // lights the Wintertodt braziers, wearable but a tool
		}
		if (isSkillCape(item))
		{
			return new Placement(Group.SKILL_CAPES, capeKey(item.getName()));
		}
		if (n.matches("(small|medium|large|giant|colossal) pouch.*"))
		{
			return new Placement(Group.TOOLS, "runecraft"); // essence pouches
		}
		if (n.endsWith(" talisman") && !item.hasTag("teleport") && !n.startsWith("xeric"))
		{
			return new Placement(Group.TOOLS, "runecraft"); // runecrafting talismans
		}
		if (isSlayerItem(item))
		{
			return new Placement(settings.isSlayerInGearTab() ? Group.SLAYER : Group.OTHER, n);
		}
		String sailing = sailingKind(item, n);
		if (sailing != null)
		{
			return new Placement(Group.SAILING, sailing);
		}
		if (isAmmo(item))
		{
			return new Placement(Group.AMMO, n);
		}
		if (isFletchingMaterial(n))
		{
			// unfinished bolts, arrow shafts, unstrung bows...: with the bow strings, not the unf potions
			return new Placement(Group.CRAFTING, FLETCHING);
		}
		if (item.hasTag("potion_unf") || n.endsWith("(unf)"))
		{
			return new Placement(Group.UNF_POTIONS, n);
		}
		if (isTeleport(item))
		{
			if (item.getEquip() != null)
			{
				return new Placement(Group.TELEPORT_JEWELLERY, fam);
			}
			if (n.contains("tablet") || fam.toLowerCase(Locale.ROOT).contains("(tablet)"))
			{
				return new Placement(Group.TELEPORT_TABLETS, n);
			}
			if (n.contains("scroll") || n.endsWith(" teleport"))
			{
				// "Pest control teleport", "Zul-andra teleport": scrolls (tablets were caught above)
				return new Placement(Group.TELEPORT_SCROLLS, n);
			}
			return new Placement(Group.TELEPORT_OTHER, n);
		}
		if (item.hasTag("rune") || n.endsWith("rune pouch"))
		{
			return new Placement(Group.RUNES, n);
		}
		if (item.hasTag("secondary") && item.hasTag("food") && !n.startsWith("raw "))
		{
			return new Placement(Group.SECONDARIES, n); // jangerberries, garlic, chocolate bars
		}
		if (item.hasTag("produce") && item.hasTag("food"))
		{
			return new Placement(Group.PRODUCE, n); // potatoes, cabbages, bananas...: farming produce, not food
		}
		if (item.hasTag("potion") || item.hasTag("food") && n.matches(".*\\(\\d\\)$") && !n.startsWith("raw "))
		{
			return new Placement(Group.POTIONS, potionFamily(item));
		}
		if (n.startsWith("raw "))
		{
			return new Placement(Group.RAW_FOOD, n);
		}
		if (item.hasTag("food"))
		{
			return new Placement(Group.FOOD, n);
		}
		if (item.hasTag("tool") || EXTRA_TOOLS.contains(n))
		{
			String skill = toolSkill(item.getName());
			// pestle and mortar: with the herbs, not in the skilling tab
			return new Placement("herblore".equals(skill) ? Group.HERBLORE_TOOLS : Group.TOOLS, skill);
		}
		if (item.hasTag("log") || n.equals("logs") || n.endsWith(" logs"))
		{
			return new Placement(Group.LOGS, woodKey(n));
		}
		if (n.equals("plank") || n.endsWith(" plank"))
		{
			return new Placement(Group.PLANKS, woodKey(n));
		}
		if (item.hasTag("ore") || n.endsWith(" ore"))
		{
			return new Placement(Group.ORES, n);
		}
		if (item.hasTag("bar"))
		{
			return new Placement(Group.BARS, n);
		}
		if (n.startsWith("grimy "))
		{
			return new Placement(Group.HERBS_GRIMY, n.substring("grimy ".length()));
		}
		if (item.hasTag("herb"))
		{
			return new Placement(Group.HERBS_CLEAN, n);
		}
		if (n.startsWith("uncut "))
		{
			return new Placement(Group.GEMS_UNCUT, n.substring("uncut ".length()));
		}
		if (item.hasTag("gem") && item.getEquip() == null)
		{
			return new Placement(Group.GEMS_CUT, n);
		}
		if (item.hasTag("secondary"))
		{
			return new Placement(Group.SECONDARIES, n);
		}
		if (item.hasTag("sapling") || n.endsWith(" sapling") || n.matches(".* seedling( \\(w\\))?"))
		{
			return new Placement(Group.SAPLINGS, n);
		}
		if (item.hasTag("seed") || n.endsWith(" seed") || n.endsWith(" seeds") || n.endsWith(" spore"))
		{
			return new Placement(Group.SEEDS, n);
		}
		if (item.hasTag("produce"))
		{
			return new Placement(Group.PRODUCE, n);
		}
		if (item.hasTag("fish"))
		{
			return new Placement(Group.RAW_FOOD, n);
		}
		if (item.getEquip() == null && (n.contains("hide") || n.endsWith("leather") || n.endsWith("scales")))
		{
			return new Placement(Group.HIDES, n);
		}
		if (item.hasTag("bone") || n.equals("bones") || n.endsWith(" bones") || n.endsWith(" ashes")
			|| n.endsWith(" remains") || n.startsWith("ensouled ") && n.contains(" head"))
		{
			return new Placement(Group.BONES, n);
		}
		if (n.contains("essence"))
		{
			return new Placement(Group.ESSENCE, n);
		}
		if (item.hasTag("clue") || isClueItem(n))
		{
			return new Placement(Group.CLUES, n);
		}
		if (item.hasTag("pet"))
		{
			return new Placement(Group.PETS, n);
		}
		if (isGraceful(item))
		{
			return new Placement(Group.GRACEFUL, n);
		}
		String skill = outfitSkill(item);
		if (skill != null)
		{
			return new Placement(Group.SKILLING_OUTFITS, skill);
		}
		if (item.getEquip() != null && isUnenchantedJewellery(n))
		{
			return new Placement(Group.CRAFTING, JEWELLERY);
		}
		if (item.getEquip() != null && item.hasTag("jewellery") && item.isTradeable() && item.getEquip().isCombatRelevant()
			&& !isSkillingWearable(item) && "other".equals(SkillingTab.wearableSkill(n)) && !n.endsWith(" tiara"))
		{
			// outclassed combat jewellery (amulet of accuracy...): loot, not a skilling item
			return new Placement(dropGroup(item, settings), n);
		}
		if (item.getEquip() != null && (isSkillingWearable(item) || item.hasTag("jewellery") || n.endsWith(" tiara")
			|| n.endsWith(" signet")))
		{
			// dodgy necklaces, amulets of chemistry, binding necklaces, rings of forging, runecrafting tiaras...
			// herblore ones (amulet of chemistry) go with the herbs
			return new Placement("herblore".equals(SkillingTab.wearableSkill(n)) ? Group.HERBLORE_TOOLS
				: Group.SKILLING_JEWELLERY, n);
		}
		if (item.getEquip() != null)
		{
			// wearable but no combat stats: cosmetics, holiday items, non-skilling outfits
			return new Placement(Group.OUTFITS, fam);
		}
		if (item.hasTag("crafting") || CRAFTING_SUPPLIES.contains(n))
		{
			return new Placement(Group.CRAFTING, n);
		}
		if (isTrophyHead(n))
		{
			return new Placement(Group.OUTFITS, "trophy"); // mounted in your house: with the cosmetics
		}
		if (!item.isTradeable() && questsFinished(item, n, settings))
		{
			return new Placement(Group.QUEST_DONE, n);
		}
		if (item.hasTag("quest") && !item.isTradeable())
		{
			return new Placement(Group.QUEST, n);
		}
		if (item.isTradeable())
		{
			return new Placement(dropGroup(item, settings), n);
		}
		return new Placement(item.hasTag("quest") ? Group.QUEST : Group.OTHER, n);
	}

	/** Boss and slayer monster heads you mount in your house (KQ head, Vorkath's head...). */
	static boolean isTrophyHead(String n)
	{
		return n.matches("(abyssal|araxyte|basilisk|kq|kbd|vorkath's|kurask|cockatrice|crawling hand|kalphite) heads?");
	}

	/** Quest items you still use after their quests (ghasts in Mort Myre...): never flagged as finished. */
	static final Set<String> KEPT_AFTER_QUEST = new HashSet<>(Arrays.asList("druid pouch"));

	/** True when every quest the wiki lists for the item is finished, so it has no quest use left. */
	static boolean questsFinished(ItemFacts item, String n, LayoutSettings settings)
	{
		if (item.getQuests().isEmpty() || settings.getFinishedQuests().isEmpty() || KEPT_AFTER_QUEST.contains(n))
		{
			return false;
		}
		for (String q : item.getQuests())
		{
			if (!settings.getFinishedQuests().contains(q.toLowerCase(Locale.ROOT)))
			{
				return false;
			}
		}
		return true;
	}

	/** Human readable reason for putting an item in a group (shown in the preview tooltip). */
	public static String reason(ItemFacts item, Group group, LayoutSettings settings)
	{
		long ge = item.getGePrice();
		long ha = item.getHighAlch();
		long qty = Math.max(1, item.getQuantity());
		switch (group)
		{
			case ALCHABLES:
				return String.format("Alchable: high alch %,d gp beats GE %,d gp + nature rune %,d gp",
					ha, ge, settings.getNatureRunePrice());
			case TRASH:
				return String.format("Trash: stack worth %,d gp, under your %,d gp limit",
					Math.max(ge, ha) * qty, settings.getTrashThreshold());
			case DROPS:
				return String.format("Drop: %,d gp each on the GE (high alch %,d gp)", ge, ha);
			case SLAYER:
				return "Slayer equipment";
			case CLUE_ITEMS:
				return "Needed for " + clueTiers(item) + " clue steps; kept apart so it isn't sold or alched";
			case QUEST_DONE:
				return "Only used in " + String.join(", ", item.getQuests()) + ", which you've finished. Probably safe to "
					+ "drop or destroy; check the wiki first";
			case OTHER:
				return item.isTradeable() ? "Other" : "Other (untradeable, no known category)";
			default:
				return group.getLabel();
		}
	}

	private static final List<String> CLUE_TIERS = Arrays.asList("beginner", "easy", "medium", "hard", "elite", "master");

	/**
	 * Items needed for clue steps (emote / equipment steps) that would otherwise be loot get their own
	 * group, so they aren't sold, alched or binned by accident.
	 */
	public static Group clueOverride(Group group, ItemFacts item)
	{
		boolean loot = group == Group.ALCHABLES || group == Group.DROPS || group == Group.TRASH || group == Group.OTHER;
		return loot && item.hasTag("clue_step") ? Group.CLUE_ITEMS : group;
	}

	/** Easiest clue tier the item is needed for (0 = beginner ... 5 = master), 9 when unknown. */
	static int clueTierRank(ItemFacts item)
	{
		for (int i = 0; i < CLUE_TIERS.size(); i++)
		{
			if (item.hasTag("clue_" + CLUE_TIERS.get(i)))
			{
				return i;
			}
		}
		return 9;
	}

	private static String clueTiers(ItemFacts item)
	{
		StringBuilder sb = new StringBuilder();
		for (String t : CLUE_TIERS)
		{
			if (item.hasTag("clue_" + t))
			{
				sb.append(sb.length() == 0 ? "" : ", ").append(t);
			}
		}
		return sb.toString();
	}

	static Group dropGroup(ItemFacts item, LayoutSettings settings)
	{
		long ge = item.getGePrice();
		long ha = item.getHighAlch();
		long qty = Math.max(1, item.getQuantity());
		if (ha - settings.getNatureRunePrice() > ge && ha >= 500)
		{
			return Group.ALCHABLES;
		}
		if (!item.isPlaceholder() && Math.max(ge, ha) * qty < settings.getTrashThreshold())
		{
			return Group.TRASH;
		}
		return Group.DROPS;
	}

	/** "Prayer potion(4)" -> "prayer potion". */
	static String potionFamily(ItemFacts item)
	{
		String n = item.getName().toLowerCase(Locale.ROOT);
		return n.replaceAll("\\s*\\(\\d\\)$", "");
	}

	/** Dose number from "(4)" suffix, 0 when none. */
	static int dose(String name)
	{
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\((\\d)\\)$").matcher(name);
		return m.find() ? Integer.parseInt(m.group(1)) : 0;
	}

	/** "oak logs" / "oak plank" -> "oak", "logs" / "plank" -> "normal". */
	static String woodKey(String n)
	{
		String k = n.replaceAll("\\s*(logs|plank)$", "").trim();
		return k.isEmpty() ? "normal" : k;
	}
}
