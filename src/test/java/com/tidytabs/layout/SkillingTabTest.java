package com.tidytabs.layout;

import com.tidytabs.layout.Classifier.Group;
import com.tidytabs.model.ItemFacts;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class SkillingTabTest
{
	/** Tool counts per skill, like a well stocked iron: farming, runecraft and sailing used to straddle two bands. */
	private static final Object[] TOOLS = {
		"mining", 6, "smithing", 3, "fishing", 14, "woodcutting", 9, "firemaking", 3, "fletching", 1, "crafting", 15,
		"farming", 19, "hunter", 10, "construction", 2, "runecraft", 17, "thieving", 6, "agility", 2, "sailing", 20,
	};

	@Test
	public void noSkillStraddlesTwoBands()
	{
		Map<Group, List<ItemFacts>> groups = new EnumMap<>(Group.class);
		Map<ItemFacts, String> keys = new HashMap<>();
		List<ItemFacts> tools = new ArrayList<>();
		int id = 1;
		for (int i = 0; i < TOOLS.length; i += 2)
		{
			for (int n = 0; n < (Integer) TOOLS[i + 1]; n++)
			{
				ItemFacts f = ItemFacts.builder().id(id++).name(TOOLS[i] + " tool " + n).build();
				tools.add(f);
				keys.put(f, (String) TOOLS[i]);
			}
		}
		groups.put(Group.TOOLS, tools);
		for (SkillColumns mode : SkillColumns.values())
		{
			Block b = SkillingTab.build(groups, keys, mode);
			Map<Integer, Set<Integer>> bands = new HashMap<>();
			int items = 0;
			for (int r = 0; r < b.getRows().size(); r++)
			{
				for (int c = 0; c < b.getRows().get(r).size(); c++)
				{
					if (b.getRows().get(r).get(c) != null)
					{
						items++;
						bands.computeIfAbsent(b.getRowSections().get(r).get(c), k -> new HashSet<>())
							.add(r / SkillingTab.HEIGHT);
					}
				}
			}
			assertEquals(mode.toString(), tools.size(), items);
			for (Map.Entry<Integer, Set<Integer>> e : bands.entrySet())
			{
				assertTrue(mode + ": " + b.getCellSections().get(e.getKey()).getName() + " straddles bands " + e.getValue(),
					e.getValue().size() == 1);
			}
			assertTrue(Objects.toString(bands), bands.size() == TOOLS.length / 2);
		}
	}
}
