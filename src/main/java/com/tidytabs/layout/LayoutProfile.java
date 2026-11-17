package com.tidytabs.layout;

import com.tidytabs.layout.Classifier.Group;
import com.tidytabs.model.TabKind;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Which bank tabs exist, which item groups go in each and in what order, plus a few options per tab and
 * group. Edited in the panel and saved as JSON in the config. {@link #defaults()} is the built-in layout.
 */
@Data
@NoArgsConstructor
public class LayoutProfile
{
	public static final int MAX_TABS = 9;

	/** Groups that are never listed on their own: slayer equipment always goes with the combat gear. */
	private static final Set<Group> HIDDEN = EnumSet.of(Group.SLAYER);

	/** Tab kinds that got the tidiest layout before tabs were configurable. */
	private static final Set<TabKind> TIDY_KINDS = EnumSet.of(TabKind.MAIN, TabKind.GEAR, TabKind.SUPPLIES, TabKind.TELEPORTS);

	/** Groups whose rows can be lined up with the next group: grimy above clean herbs, logs above planks... */
	static final Map<Group, Group> PAIRS = new EnumMap<>(Group.class);

	static
	{
		PAIRS.put(Group.LOGS, Group.PLANKS);
		PAIRS.put(Group.GEMS_UNCUT, Group.GEMS_CUT);
		PAIRS.put(Group.HERBS_GRIMY, Group.HERBS_CLEAN);
	}

	public enum NewRow
	{
		DEFAULT("Default"),
		ALWAYS("Always"),
		IF_NO_FIT("If it doesn't fit"),
		NEVER("Never: right behind the group before");

		private final String label;

		NewRow(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	@Data
	@NoArgsConstructor
	public static class GroupSpec
	{
		private Group group;
		/** When this group starts on a fresh row. DEFAULT follows the "Groups on new row" setting. */
		private NewRow newRow = NewRow.DEFAULT;
		/** For pairs (logs/planks, uncut/cut gems, grimy/clean herbs): line its rows up with the partner. */
		private boolean lineUp = true;

		public GroupSpec(Group group)
		{
			this.group = group;
		}

		GroupSpec copy()
		{
			GroupSpec g = new GroupSpec(group);
			g.newRow = newRow;
			g.lineUp = lineUp;
			return g;
		}
	}

	@Data
	@NoArgsConstructor
	public static class TabSpec
	{
		private String name;
		/** Spend bank fillers freely here (tidiest layout); otherwise never more than Balanced does. */
		private boolean tidy;
		private List<GroupSpec> groups = new ArrayList<>();

		public TabSpec(String name, boolean tidy)
		{
			this.name = name;
			this.tidy = tidy;
		}

		public boolean contains(Group g)
		{
			return indexOf(g) >= 0;
		}

		public int indexOf(Group g)
		{
			for (int i = 0; i < groups.size(); i++)
			{
				if (groups.get(i).getGroup() == g)
				{
					return i;
				}
			}
			return -1;
		}

		TabSpec copy()
		{
			TabSpec t = new TabSpec(name, tidy);
			for (GroupSpec g : groups)
			{
				t.groups.add(g.copy());
			}
			return t;
		}
	}

	/** The untabbed main area. */
	private TabSpec main;
	/** Real bank tabs, in order. */
	private List<TabSpec> tabs = new ArrayList<>();
	/** Groups that are left where they are. */
	private List<Group> unmanaged = new ArrayList<>();

	/** The built-in layout: one tab per {@link TabKind}, groups in their default order. */
	public static LayoutProfile defaults()
	{
		Map<TabKind, Integer> numbers = new EnumMap<>(TabKind.class);
		int n = 0;
		for (TabKind k : TabKind.values())
		{
			numbers.put(k, k == TabKind.MAIN ? 0 : ++n);
		}
		return fromTabNumbers(numbers, true);
	}

	/**
	 * The profile matching the old "tab number per kind" settings: kinds sharing a number share a tab,
	 * 0 = not organised. {@link TabKind#MAIN} is always the main area.
	 */
	public static LayoutProfile fromTabNumbers(Map<TabKind, Integer> numbers, boolean lineUp)
	{
		LayoutProfile p = new LayoutProfile();
		p.main = new TabSpec(TabKind.MAIN.getLabel(), true);
		addGroups(p.main, TabKind.MAIN, lineUp);
		Map<Integer, List<TabKind>> byNumber = new TreeMap<>();
		for (TabKind k : TabKind.values())
		{
			if (k == TabKind.MAIN)
			{
				continue;
			}
			int number = numbers.getOrDefault(k, 0);
			if (number <= 0)
			{
				for (Group g : Group.values())
				{
					if (g.getKind() == k && !HIDDEN.contains(g))
					{
						p.unmanaged.add(g);
					}
				}
				continue;
			}
			byNumber.computeIfAbsent(number, x -> new ArrayList<>()).add(k);
		}
		for (List<TabKind> kinds : byNumber.values())
		{
			kinds.sort(Comparator.naturalOrder());
			List<String> names = new ArrayList<>();
			boolean tidy = false;
			for (TabKind k : kinds)
			{
				names.add(k.getLabel());
				tidy |= TIDY_KINDS.contains(k);
			}
			TabSpec t = new TabSpec(String.join(" + ", names), tidy);
			for (TabKind k : kinds)
			{
				addGroups(t, k, lineUp);
			}
			p.tabs.add(t);
		}
		return p;
	}

	private static void addGroups(TabSpec tab, TabKind kind, boolean lineUp)
	{
		for (Group g : Group.values())
		{
			if (g.getKind() == kind && !HIDDEN.contains(g))
			{
				GroupSpec spec = defaultSpec(g);
				spec.lineUp = lineUp;
				tab.groups.add(spec);
			}
		}
	}

	/** A group's built-in options: planks right behind the logs, herblore tools right behind the grimy herbs. */
	private static GroupSpec defaultSpec(Group g)
	{
		GroupSpec spec = new GroupSpec(g);
		if (g == Group.PLANKS || g == Group.HERBLORE_TOOLS)
		{
			spec.newRow = NewRow.NEVER;
		}
		return spec;
	}

	public LayoutProfile copy()
	{
		LayoutProfile p = new LayoutProfile();
		p.main = main == null ? null : main.copy();
		for (TabSpec t : tabs)
		{
			p.tabs.add(t.copy());
		}
		p.unmanaged.addAll(unmanaged);
		return p;
	}

	/**
	 * A clean copy: every listed group exactly once (unknown, hidden and duplicate entries dropped), at most
	 * {@link #MAX_TABS} tabs, and groups the profile doesn't know (added in a newer version) placed right
	 * after the group before them in the default order.
	 */
	public LayoutProfile normalized()
	{
		LayoutProfile p = new LayoutProfile();
		Set<Group> seen = EnumSet.noneOf(Group.class);
		p.main = clean(main == null ? new TabSpec(TabKind.MAIN.getLabel(), true) : main, seen);
		for (TabSpec t : tabs)
		{
			if (t == null)
			{
				continue;
			}
			TabSpec c = clean(t, seen);
			if (p.tabs.size() < MAX_TABS)
			{
				p.tabs.add(c);
			}
			else
			{
				// too many tabs: the extra groups go into the last one
				p.tabs.get(MAX_TABS - 1).groups.addAll(c.groups);
			}
		}
		for (Group g : unmanaged)
		{
			if (g != null && !HIDDEN.contains(g) && seen.add(g))
			{
				p.unmanaged.add(g);
			}
		}
		for (Group g : Group.values())
		{
			if (HIDDEN.contains(g) || seen.contains(g))
			{
				continue;
			}
			p.insertAfterPredecessor(g);
			seen.add(g);
		}
		return p;
	}

	private static TabSpec clean(TabSpec t, Set<Group> seen)
	{
		TabSpec c = new TabSpec(t.name == null || t.name.trim().isEmpty() ? "Tab" : t.name.trim(), t.tidy);
		if (t.groups != null)
		{
			for (GroupSpec g : t.groups)
			{
				if (g != null && g.group != null && !HIDDEN.contains(g.group) && seen.add(g.group))
				{
					GroupSpec copy = g.copy();
					if (copy.newRow == null)
					{
						copy.newRow = NewRow.DEFAULT;
					}
					c.groups.add(copy);
				}
			}
		}
		return c;
	}

	private void insertAfterPredecessor(Group g)
	{
		for (int o = g.ordinal() - 1; o >= 0; o--)
		{
			Group before = Group.values()[o];
			int u = unmanaged.indexOf(before);
			if (u >= 0)
			{
				unmanaged.add(u + 1, g);
				return;
			}
			TabSpec t = tabOf(before);
			if (t != null)
			{
				t.groups.add(t.indexOf(before) + 1, defaultSpec(g));
				return;
			}
		}
		TabSpec first = tabs.isEmpty() ? main : tabs.get(0);
		first.groups.add(0, defaultSpec(g));
	}

	/** The tab (or main area) holding this group; null when it isn't organised. */
	public TabSpec tabOf(Group g)
	{
		if (main != null && main.contains(g))
		{
			return main;
		}
		for (TabSpec t : tabs)
		{
			if (t.contains(g))
			{
				return t;
			}
		}
		return null;
	}

	/** Whether this group can line its rows up with a partner group. */
	public static Group pairOf(Group g)
	{
		return PAIRS.get(g);
	}
}
