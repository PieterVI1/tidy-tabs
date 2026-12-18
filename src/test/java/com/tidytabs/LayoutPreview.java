package com.tidytabs;

import com.google.gson.Gson;
import com.tidytabs.data.ItemDatabase;
import com.tidytabs.guide.BankSnapshot;
import com.tidytabs.layout.FillerMode;
import com.tidytabs.layout.LayoutEngine;
import com.tidytabs.layout.LayoutSettings;
import com.tidytabs.layout.PotionLayout;
import com.tidytabs.layout.Section;
import com.tidytabs.layout.TabLayout;
import com.tidytabs.model.ItemFacts;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Renders the planned layout of every bank dump in {@code bankdumps/} as one HTML page, for every
 * filler mode and potion layout, so layouts can be checked without logging in. Run {@code ./gradlew preview}.
 */
public class LayoutPreview
{
	public static void main(String[] args) throws Exception
	{
		File dir = new File(args.length > 0 ? args[0] : "bankdumps");
		File out = new File(args.length > 1 ? args[1] : "build/preview/index.html");
		File[] files = dir.listFiles((x, n) -> n.endsWith(".tsv") || n.endsWith(".txt"));
		if (files == null || files.length == 0)
		{
			System.out.println("No bank dumps in " + dir.getAbsolutePath()
				+ ". Use 'Copy bank for debugging' in the plugin panel and save it there as a .tsv file.");
			return;
		}
		ItemDatabase db = ItemDatabase.load(new Gson());
		LayoutEngineTest.db = db;

		Map<String, Object> banks = new LinkedHashMap<>();
		for (File file : files)
		{
			RealBankTest.Dump d = RealBankTest.load(file, db);
			BankSnapshot snap = new BankSnapshot(d.ids.stream().mapToInt(Integer::intValue).toArray(), d.tabSizes);
			int haveFillers = snap.count(RealBankTest.FILLER);
			Map<Integer, ItemFacts> byId = new HashMap<>();
			d.facts.forEach(f -> byId.putIfAbsent(f.getId(), f));

			Map<String, Object> variants = new LinkedHashMap<>();
			String auto = null;
			for (FillerMode mode : FillerMode.values())
			{
				for (PotionLayout potions : PotionLayout.values())
				for (com.tidytabs.layout.SkillColumns skills : com.tidytabs.layout.SkillColumns.values())
				{
					LayoutSettings s = LayoutSettings.builder().recipes(db.getRecipes()).mainAccount(d.main)
						.fillerMode(mode).potionLayout(potions).skillColumns(skills)
						.houseStorageLevel(d.main ? 0 : d.construction).build();
					LayoutEngine.Plan plan = LayoutEngine.plan(d.facts, s);
					int planned = plan.getTabs().stream().mapToInt(TabLayout::fillerCount).sum();
					boolean fits = d.capacity <= 0 || snap.size() + planned - haveFillers <= d.capacity;
					if (auto == null && potions == PotionLayout.DOSE_COLUMNS && skills == com.tidytabs.layout.SkillColumns.BIGGER_APART
						&& (d.capacity <= 0 ? mode == FillerMode.BALANCED : fits))
					{
						auto = mode.name();
					}
					variants.put(mode.name() + "/" + potions.name() + "/" + skills.name(), render(plan, byId, planned, fits));
				}
			}
			Map<String, Object> bank = new LinkedHashMap<>();
			bank.put("slots", d.facts.size());
			bank.put("capacity", d.capacity);
			bank.put("fillersInBank", haveFillers);
			bank.put("auto", auto == null ? FillerMode.COMPACT.name() : auto);
			bank.put("variants", variants);
			banks.put(file.getName(), bank);
		}

		String json = new Gson().toJson(banks);
		String template = new String(LayoutPreview.class.getResourceAsStream("/preview.html").readAllBytes(), StandardCharsets.UTF_8);
		out.getParentFile().mkdirs();
		Files.write(out.toPath(), template.replace("/*DATA*/{}", json).getBytes(StandardCharsets.UTF_8));
		System.out.println("Preview written to " + out.getAbsolutePath());
	}

	private static Map<String, Object> render(LayoutEngine.Plan plan, Map<Integer, ItemFacts> byId, int fillers, boolean fits)
	{
		List<Object> tabs = new ArrayList<>();
		List<TabLayout> ordered = new ArrayList<>(plan.getTabs());
		ordered.sort(java.util.Comparator.comparingInt(TabLayout::getTab));
		for (TabLayout t : ordered)
		{
			List<Object> cells = new ArrayList<>();
			for (int i = 0; i < t.getCells().size(); i++)
			{
				int id = t.getCells().get(i);
				int sec = t.getCellSections().get(i);
				Map<String, Object> c = new HashMap<>();
				c.put("s", sec);
				if (id != TabLayout.FILLER)
				{
					ItemFacts f = byId.get(id);
					c.put("i", f != null ? f.getCanonicalId() : id);
					c.put("n", f != null ? f.getName() : "item " + id);
					c.put("p", f != null && f.isPlaceholder() ? 1 : 0);
					c.put("q", f != null ? f.getQuantity() : 0);
					c.put("r", plan.getReasons().get(id));
					c.put("d", plan.getDebug().get(id));
				}
				cells.add(c);
			}
			List<Object> sections = new ArrayList<>();
			for (Section s : t.getSections())
			{
				Map<String, Object> m = new HashMap<>();
				m.put("name", s.getName());
				m.put("rgb", String.format("#%06x", s.getRgb()));
				sections.add(m);
			}
			Map<String, Object> tab = new LinkedHashMap<>();
			tab.put("tab", t.getTab());
			tab.put("title", t.getTab() == 0 ? t.getTitle() : "Tab " + t.getTab() + ": " + t.getTitle());
			tab.put("items", t.itemCount());
			tab.put("fillers", t.fillerCount());
			tab.put("cells", cells);
			tab.put("sections", sections);
			tabs.add(tab);
		}
		Map<String, Object> v = new LinkedHashMap<>();
		v.put("fillers", fillers);
		v.put("fits", fits);
		v.put("tabs", tabs);
		return v;
	}
}
