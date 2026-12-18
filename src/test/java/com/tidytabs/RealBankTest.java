package com.tidytabs;

import com.tidytabs.data.Facts;
import com.tidytabs.data.ItemDatabase;
import com.tidytabs.guide.BankSnapshot;
import com.tidytabs.guide.GuideStep;
import com.tidytabs.guide.MoveGuide;
import com.tidytabs.layout.FillerMode;
import com.tidytabs.layout.LayoutEngine;
import com.tidytabs.layout.LayoutSettings;
import com.tidytabs.layout.TabLayout;
import com.tidytabs.model.ItemFacts;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * Plans real banks exported with the panel's "Copy bank for debugging" button. Put dumps in
 * {@code bankdumps/*.tsv} (git-ignored) and run {@code ./gradlew test --tests '*RealBankTest*' -i}.
 * Skipped when there are no dumps.
 */
public class RealBankTest
{
	static final int FILLER = 20594;

	public static class Dump
	{
		public String name;
		public int[] tabSizes = new int[9];
		boolean swap = true;
		int capacity = -1;
		public boolean main = true;
		/** Construction level for house storage hints, 0 = off; CONSTRUCTION env var for older dumps. */
		int construction = Integer.parseInt(System.getenv().getOrDefault("CONSTRUCTION", "0"));
		public List<Integer> ids = new ArrayList<>();
		public List<ItemFacts> facts = new ArrayList<>();
	}

	public static Dump load(File file, ItemDatabase db) throws IOException
	{
		Dump d = new Dump();
		d.name = file.getName();
		for (String line : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8))
		{
			if (line.isEmpty() || line.startsWith("#"))
			{
				continue;
			}
			String[] p = line.split("\t");
			switch (p[0])
			{
				case "tabs":
					String[] t = p[1].split(",");
					for (int i = 0; i < t.length && i < 9; i++)
					{
						d.tabSizes[i] = Integer.parseInt(t[i].trim());
					}
					continue;
				case "swap":
					d.swap = Boolean.parseBoolean(p[1]);
					continue;
				case "capacity":
					d.capacity = Integer.parseInt(p[1]);
					continue;
				case "main":
					d.main = Boolean.parseBoolean(p[1]);
					continue;
				case "construction":
					d.construction = Math.max(d.construction, Integer.parseInt(p[1]));
					continue;
				default:
					break;
			}
			int id = Integer.parseInt(p[1]);
			int canonical = Integer.parseInt(p[2]);
			int qty = Integer.parseInt(p[3]);
			boolean placeholder = "1".equals(p[4]);
			boolean owned = "1".equals(p[5]);
			boolean tradeable = "1".equals(p[6]);
			long ge = Long.parseLong(p[7]);
			int ha = Integer.parseInt(p[8]);
			String name = p.length > 9 ? p[9] : "item " + id;
			d.ids.add(id);
			LayoutEngineTest.names.put(id, name);
			if (canonical == FILLER)
			{
				d.facts.add(ItemFacts.builder().id(id).canonicalId(canonical).name("Bank filler").filler(true).build());
				continue;
			}
			ItemDatabase.Record rec = db.get(canonical);
			if (rec == null)
			{
				rec = db.getByName(name);
			}
			ItemFacts f = rec != null ? Facts.fromRecord(id, rec, qty, ge)
				: ItemFacts.builder().id(id).name(name).quantity(qty).gePrice(ge).build();
			d.facts.add(f.toBuilder().canonicalId(canonical).name(name).highAlch(ha).tradeable(tradeable)
				.placeholder(placeholder).owned(owned).gePrice(ge).build());
		}
		return d;
	}

	@Test
	public void planRealBanks() throws Exception
	{
		File dir = new File("bankdumps");
		File[] files = dir.listFiles((x, n) -> n.endsWith(".tsv") || n.endsWith(".txt"));
		if (files == null || files.length == 0)
		{
			System.out.println("No bank dumps in " + dir.getAbsolutePath() + ", skipping");
			return;
		}
		ItemDatabase db = ItemDatabase.load(new com.google.gson.Gson());
		LayoutEngineTest.db = db;
		for (File file : files)
		{
			Dump d = load(file, db);
			BankSnapshot snap = new BankSnapshot(d.ids.stream().mapToInt(Integer::intValue).toArray(), d.tabSizes);
			int haveFillers = snap.count(FILLER);

			// same choice as the plugin's Auto mode: tidiest layout whose extra fillers fit in the free space
			LayoutEngine.Plan plan = null;
			FillerMode used = null;
			// FILLER_MODE=BALANCED env var: plan in that mode instead of the Auto choice
			String forced = System.getenv("FILLER_MODE");
			for (FillerMode mode : forced != null ? new FillerMode[]{FillerMode.valueOf(forced)} : FillerMode.values())
			{
				LayoutSettings s = LayoutSettings.builder().recipes(db.getRecipes()).mainAccount(d.main).fillerMode(mode)
					.houseStorageLevel(d.main ? 0 : d.construction).build();
				plan = LayoutEngine.plan(d.facts, s);
				used = mode;
				int planned = plan.getTabs().stream().mapToInt(TabLayout::fillerCount).sum();
				System.out.println(d.name + ": " + mode + " needs " + planned + " fillers");
				if (d.capacity <= 0 ? mode == FillerMode.BALANCED : snap.size() + planned - haveFillers <= d.capacity)
				{
					break;
				}
			}
			System.out.println("=== " + d.name + ": " + d.facts.size() + " slots, capacity " + d.capacity + ", using " + used);
			for (TabLayout t : plan.getTabs())
			{
				LayoutEngineTest.print(t);
			}
			// EXPLAIN=yak-hide;ironman env var: reasons and debug lines for items whose name contains one of these
			String explain = System.getenv().getOrDefault("EXPLAIN", "");
			if (!explain.isEmpty())
			{
				for (ItemFacts f : d.facts)
				{
					for (String q : explain.toLowerCase().split(";"))
					{
						if (f.getName().toLowerCase().contains(q))
						{
							System.out.println("  ? " + f.getName() + " [" + f.getId() + "] tab " + plan.getTabOfItem().get(f.getId())
								+ ": " + plan.getReasons().get(f.getId()) + " | tags " + f.getTags()
								+ (plan.getDebug().containsKey(f.getId()) ? "\n      " + plan.getDebug().get(f.getId()).replace("\n", "\n      ") : ""));
							break;
						}
					}
				}
			}
			GuideStep step = MoveGuide.next(snap, plan, FILLER, d.swap);
			System.out.println("Misplaced now: " + MoveGuide.countMisplaced(snap, plan, FILLER) + ", first step: " + step.getType());
			assertTrue(plan.getTabs().size() > 0);
		}
	}

	private static String name(Dump d, Integer id)
	{
		if (id == null || id < 0)
		{
			return String.valueOf(id);
		}
		for (ItemFacts f : d.facts)
		{
			if (f.getId() == id)
			{
				return f.getName() + " [" + id + "]";
			}
		}
		return String.valueOf(id);
	}

	/** The guide re-plans after every drag: a plan that follows the bank order can send it in circles. */
	@Test
	public void planIgnoresBankOrder() throws Exception
	{
		File[] files = new File("bankdumps").listFiles((x, n) -> n.endsWith(".tsv") || n.endsWith(".txt"));
		if (files == null)
		{
			return;
		}
		ItemDatabase db = ItemDatabase.load(new com.google.gson.Gson());
		LayoutEngineTest.db = db;
		for (File file : files)
		{
			Dump d = load(file, db);
			for (FillerMode mode : FillerMode.values())
			{
				LayoutSettings s = LayoutSettings.builder().recipes(db.getRecipes()).mainAccount(d.main).fillerMode(mode)
					.houseStorageLevel(d.main ? 0 : d.construction).build();
				LayoutEngine.Plan pa = LayoutEngine.plan(d.facts, s);
				List<TabLayout> a = pa.getTabs();
				for (long seed = 1; seed <= 3; seed++)
				{
					List<ItemFacts> shuffled = new java.util.ArrayList<>(d.facts);
					java.util.Collections.shuffle(shuffled, new java.util.Random(seed));
					LayoutEngine.Plan pb = LayoutEngine.plan(shuffled, s);
					List<TabLayout> b = pb.getTabs();
					assertEquals(d.name + " " + mode, a.size(), b.size());
					for (int t = 0; t < a.size(); t++)
					{
						List<Integer> x = a.get(t).getCells();
						List<Integer> y = b.get(t).getCells();
						for (int i = 0; i < Math.min(x.size(), y.size()); i++)
						{
							if (!java.util.Objects.equals(x.get(i), y.get(i)))
							{
								System.out.println("--- in bank order");
								LayoutEngineTest.print(a.get(t));
								System.out.println("--- shuffled");
								LayoutEngineTest.print(b.get(t));
								for (Integer id : new Integer[]{x.get(i), y.get(i)})
								{
									System.out.println(name(d, id) + ": " + pa.getReasons().get(id) + "  /  " + pb.getReasons().get(id));
								}
								throw new AssertionError(d.name + " " + mode + " tab " + a.get(t).getTitle() + " slot " + i
									+ ": " + name(d, x.get(i)) + " vs " + name(d, y.get(i)));
							}
						}
						assertEquals(d.name + " " + mode + " tab " + a.get(t).getTitle() + " size", x.size(), y.size());
					}
				}
			}
		}
	}

	@Test
	public void dumpRoundTrips() throws Exception
	{
		ItemDatabase db = ItemDatabase.load(new com.google.gson.Gson());
		LayoutEngineTest.db = db;
		List<ItemFacts> items = LayoutEngineTest.facts("Abyssal whip", "Coins", "Shark");
		int[] ids = items.stream().mapToInt(ItemFacts::getId).toArray();
		java.util.Map<Integer, ItemFacts> byId = new java.util.HashMap<>();
		items.forEach(f -> byId.put(f.getId(), f));
		BankSnapshot snap = new BankSnapshot(ids, new int[]{1, 0, 0, 0, 0, 0, 0, 0, 0});
		String text = DebugDump.write(snap, byId, true, 800, true);
		File tmp = File.createTempFile("dump", ".tsv");
		tmp.deleteOnExit();
		Files.write(tmp.toPath(), text.getBytes(StandardCharsets.UTF_8));
		Dump d = load(tmp, db);
		org.junit.Assert.assertEquals(3, d.facts.size());
		org.junit.Assert.assertEquals(1, d.tabSizes[0]);
		org.junit.Assert.assertEquals(800, d.capacity);
		org.junit.Assert.assertEquals("Abyssal whip", d.facts.get(0).getName());
		org.junit.Assert.assertNotNull(d.facts.get(0).getEquip());
	}
}
