package com.tidytabs;

import com.google.gson.Gson;
import com.tidytabs.data.Facts;
import com.tidytabs.data.ItemDatabase;
import com.tidytabs.layout.Classifier;
import com.tidytabs.layout.LayoutSettings;
import com.tidytabs.model.ItemFacts;
import java.io.PrintWriter;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

/**
 * Lists where recent items (id 28000 and up) are sorted, to spot new game items that land in the wrong group:
 * {@code AUDIT_OUT=audit.tsv ./gradlew test --tests '*RecentItemsAudit*'}. Columns: id, group (GEAR? = combat
 * gear, planned by the gear planner), key, wiki tags, "equip" for wearables, name. Skipped without AUDIT_OUT.
 */
public class RecentItemsAudit
{
	@Test
	public void audit() throws Exception
	{
		org.junit.Assume.assumeNotNull(System.getenv("AUDIT_OUT"));
		ItemDatabase db = ItemDatabase.load(new Gson());
		LayoutSettings s = LayoutSettings.builder().build();
		Set<String> seen = new HashSet<>();
		try (PrintWriter out = new PrintWriter(System.getenv("AUDIT_OUT"), "UTF-8"))
		{
			for (int id = 28000; id < 40000; id++)
			{
				ItemDatabase.Record rec = db.get(id);
				if (rec == null || !seen.add(rec.n))
				{
					continue;
				}
				ItemFacts f = Facts.fromRecord(id, rec, 1, rec.tr == 1 ? Math.max(1, rec.ha) : 0);
				boolean gear = f.getEquip() != null && f.getEquip().getSlot() != null && f.getEquip().isCombatRelevant();
				Classifier.Placement p = Classifier.classify(f, s);
				out.println(id + "\t" + (gear ? "GEAR?" : p.getGroup()) + "\t" + p.getKey() + "\t" + f.getTags()
					+ "\t" + (f.getEquip() != null ? "equip" : "") + "\t" + rec.n);
			}
		}
	}
}
