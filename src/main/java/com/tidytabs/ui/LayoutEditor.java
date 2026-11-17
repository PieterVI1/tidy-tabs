package com.tidytabs.ui;

import com.tidytabs.TidyTabsPlugin;
import com.tidytabs.layout.Classifier.Group;
import com.tidytabs.layout.LayoutProfile;
import com.tidytabs.layout.LayoutProfile.GroupSpec;
import com.tidytabs.layout.LayoutProfile.NewRow;
import com.tidytabs.layout.LayoutProfile.TabSpec;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;

/**
 * Side panel editor for the layout profile: tabs, the groups in each and their order, and a few options.
 * Every change is saved straight away; the plan and the preview follow.
 */
class LayoutEditor extends JPanel
{
	private static final int WIDTH = PluginPanel.PANEL_WIDTH - 20;
	private static final String NOT_ORGANISED = "Not organised";

	private final TidyTabsPlugin plugin;

	private final JComboBox<String> tabSelect = new JComboBox<>();
	private final JButton addTab = small("Add", "Add an empty tab after the last one");
	private final JButton renameTab = small("Rename", "Rename this tab");
	private final JButton deleteTab = small("Delete", "Remove this tab; its groups become 'Not organised'");
	private final JButton tabUp = small("▲", "Move this tab one place to the front");
	private final JButton tabDown = small("▼", "Move this tab one place to the back");
	private final JCheckBox tidy = new JCheckBox("Tidiest layout");

	private final DefaultListModel<GroupSpec> groupModel = new DefaultListModel<>();
	private final JList<GroupSpec> groupList = new JList<>(groupModel);
	private final JButton groupUp = small("▲", "Move this group up");
	private final JButton groupDown = small("▼", "Move this group down");
	private final JComboBox<String> moveTarget = new JComboBox<>();
	private final JButton move = small("Move", "Move the selected group to the chosen tab (at the end)");
	private final JComboBox<NewRow> newRow = new JComboBox<>(NewRow.values());
	private final JCheckBox lineUp = new JCheckBox();
	private final JPanel groupOptions = column();

	/** Working copy; replaced whenever the saved profile changes. */
	private LayoutProfile profile;
	private boolean updating;

	LayoutEditor(TidyTabsPlugin plugin)
	{
		this.plugin = plugin;
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setBackground(ColorScheme.DARK_GRAY_COLOR);

		JLabel help = new JLabel("<html><body style='width:" + (WIDTH - 20) + "px'>Choose which groups go in each tab "
			+ "and in what order. Changes apply right away.</body></html>");
		help.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		help.setFont(FontManager.getRunescapeSmallFont());
		add(row(help));
		add(gap(4));

		tabSelect.setPreferredSize(new Dimension(WIDTH, 24));
		tabSelect.addActionListener(e ->
		{
			if (!updating)
			{
				showTab(null);
			}
		});
		add(row(tabSelect));
		add(gap(2));
		add(row(addTab, renameTab, deleteTab, tabUp, tabDown));
		tidy.setToolTipText("Spend bank fillers freely in this tab (groups on their own rows, related rows lined up). "
			+ "Off: never more fillers than Balanced uses. Best for tabs you open all the time.");
		style(tidy);
		add(row(tidy));
		add(gap(4));

		groupList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		groupList.setVisibleRowCount(8);
		groupList.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		groupList.setCellRenderer(new DefaultListCellRenderer()
		{
			@Override
			public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus)
			{
				GroupSpec g = (GroupSpec) value;
				super.getListCellRendererComponent(list, label(g), index, selected, focus);
				setToolTipText(tooltip(g.getGroup()));
				return this;
			}
		});
		groupList.addListSelectionListener(e ->
		{
			if (!e.getValueIsAdjusting() && !updating)
			{
				showGroupOptions();
			}
		});
		JScrollPane scroll = new JScrollPane(groupList);
		scroll.setPreferredSize(new Dimension(WIDTH, 170));
		add(row(scroll));
		add(gap(2));
		moveTarget.setPreferredSize(new Dimension(WIDTH - 125, 24));
		add(row(groupUp, groupDown, moveTarget, move));
		add(gap(4));

		newRow.setToolTipText("When this group starts on a fresh row. Default follows the 'Groups on new row' "
			+ "setting; 'If it doesn't fit' lets it share the row the group before it ended on.");
		JLabel newRowLabel = new JLabel("New row:");
		newRowLabel.setForeground(Color.WHITE);
		newRow.setPreferredSize(new Dimension(WIDTH - 60, 24));
		groupOptions.add(row(newRowLabel, newRow));
		style(lineUp);
		lineUp.setToolTipText("Put each item's partner straight below it (grimy above clean, uncut above cut, "
			+ "logs above planks). Needs both groups in the same tab, the tab set to Tidiest layout and Aligned fillers.");
		groupOptions.add(row(lineUp));
		add(groupOptions);
		add(gap(8));

		JButton copy = small("Copy", "Copy this layout as text, to share it or keep a backup");
		JButton paste = small("Paste", "Use a layout copied with Copy");
		JButton reset = small("Reset", "Go back to the built-in layout");
		add(row(copy, paste, reset));

		addTab.addActionListener(e -> addTab());
		renameTab.addActionListener(e -> renameTab());
		deleteTab.addActionListener(e -> deleteTab());
		tabUp.addActionListener(e -> moveTab(-1));
		tabDown.addActionListener(e -> moveTab(1));
		tidy.addActionListener(e -> edit(() -> selectedTab().setTidy(tidy.isSelected())));
		groupUp.addActionListener(e -> moveGroup(-1));
		groupDown.addActionListener(e -> moveGroup(1));
		move.addActionListener(e -> moveGroupToTab());
		newRow.addActionListener(e ->
		{
			GroupSpec g = groupList.getSelectedValue();
			if (!updating && g != null)
			{
				edit(() -> g.setNewRow((NewRow) newRow.getSelectedItem()));
			}
		});
		lineUp.addActionListener(e ->
		{
			GroupSpec g = groupList.getSelectedValue();
			if (g != null)
			{
				edit(() -> g.setLineUp(lineUp.isSelected()));
			}
		});
		copy.addActionListener(e -> Toolkit.getDefaultToolkit().getSystemClipboard()
			.setContents(new StringSelection(plugin.profileJson()), null));
		paste.addActionListener(e -> paste());
		reset.addActionListener(e ->
		{
			if (JOptionPane.showConfirmDialog(this, "Go back to the built-in layout? Your tab and group changes are lost.",
				"Reset layout", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION)
			{
				plugin.resetProfile();
			}
		});

		setProfile(plugin.getProfile());
	}

	/** Shows a (new) saved profile, keeping the selected tab and group where possible. */
	void setProfile(LayoutProfile saved)
	{
		int tabIndex = Math.max(0, tabSelect.getSelectedIndex());
		GroupSpec selected = groupList.getSelectedValue();
		profile = saved;
		updating = true;
		tabSelect.removeAllItems();
		moveTarget.removeAllItems();
		for (String name : tabNames())
		{
			tabSelect.addItem(name);
			moveTarget.addItem(name);
		}
		tabSelect.setSelectedIndex(Math.min(tabIndex, tabSelect.getItemCount() - 1));
		updating = false;
		showTab(selected == null ? null : selected.getGroup());
	}

	private List<String> tabNames()
	{
		List<String> names = new ArrayList<>();
		names.add(profile.getMain().getName() + " (untabbed)");
		for (int i = 0; i < profile.getTabs().size(); i++)
		{
			names.add((i + 1) + ". " + profile.getTabs().get(i).getName());
		}
		names.add(NOT_ORGANISED);
		return names;
	}

	/** Null for "Not organised". */
	private TabSpec selectedTab()
	{
		return tabAt(tabSelect.getSelectedIndex());
	}

	private TabSpec tabAt(int index)
	{
		if (index <= 0)
		{
			return profile.getMain();
		}
		return index <= profile.getTabs().size() ? profile.getTabs().get(index - 1) : null;
	}

	private boolean isRealTab(int index)
	{
		return index >= 1 && index <= profile.getTabs().size();
	}

	private void showTab(Group select)
	{
		updating = true;
		int index = tabSelect.getSelectedIndex();
		TabSpec tab = selectedTab();
		groupModel.clear();
		if (tab != null)
		{
			tab.getGroups().forEach(groupModel::addElement);
		}
		else
		{
			profile.getUnmanaged().forEach(g -> groupModel.addElement(new GroupSpec(g)));
		}
		tidy.setEnabled(tab != null);
		tidy.setSelected(tab != null && tab.isTidy());
		renameTab.setEnabled(tab != null);
		deleteTab.setEnabled(isRealTab(index));
		tabUp.setEnabled(isRealTab(index) && index > 1);
		tabDown.setEnabled(isRealTab(index) && index < profile.getTabs().size());
		addTab.setEnabled(profile.getTabs().size() < LayoutProfile.MAX_TABS);
		int row = 0;
		for (int i = 0; i < groupModel.size(); i++)
		{
			if (groupModel.get(i).getGroup() == select)
			{
				row = i;
			}
		}
		if (!groupModel.isEmpty())
		{
			groupList.setSelectedIndex(row);
			groupList.ensureIndexIsVisible(row);
		}
		updating = false;
		showGroupOptions();
	}

	private void showGroupOptions()
	{
		updating = true;
		GroupSpec g = groupList.getSelectedValue();
		boolean managed = selectedTab() != null;
		boolean has = g != null;
		int index = groupList.getSelectedIndex();
		groupUp.setEnabled(has && managed && index > 0);
		groupDown.setEnabled(has && managed && index < groupModel.size() - 1);
		move.setEnabled(has);
		moveTarget.setEnabled(has);
		groupOptions.setVisible(has && managed && g.getGroup() != Group.GEAR);
		if (has)
		{
			newRow.setSelectedItem(g.getNewRow());
			Group partner = LayoutProfile.pairOf(g.getGroup());
			lineUp.setVisible(partner != null);
			if (partner != null)
			{
				lineUp.setText("Line up with " + partner.getLabel().toLowerCase());
				lineUp.setSelected(g.isLineUp());
			}
		}
		updating = false;
		revalidate();
	}

	/** Applies a change to the working copy and saves it. */
	private void edit(Runnable change)
	{
		if (updating || profile == null)
		{
			return;
		}
		change.run();
		plugin.saveProfile(profile);
	}

	private void addTab()
	{
		String name = JOptionPane.showInputDialog(this, "Name of the new tab:", "New tab");
		if (name == null || name.trim().isEmpty())
		{
			return;
		}
		edit(() -> profile.getTabs().add(new TabSpec(name.trim(), false)));
		// select it once the saved profile comes back
		selectIndexLater(profile.getTabs().size());
	}

	private void renameTab()
	{
		TabSpec tab = selectedTab();
		if (tab == null)
		{
			return;
		}
		String name = (String) JOptionPane.showInputDialog(this, "Tab name:", "Rename tab", JOptionPane.PLAIN_MESSAGE,
			null, null, tab.getName());
		if (name != null && !name.trim().isEmpty())
		{
			edit(() -> tab.setName(name.trim()));
		}
	}

	private void deleteTab()
	{
		int index = tabSelect.getSelectedIndex();
		if (!isRealTab(index))
		{
			return;
		}
		TabSpec tab = profile.getTabs().get(index - 1);
		if (!tab.getGroups().isEmpty() && JOptionPane.showConfirmDialog(this, "Remove '" + tab.getName() + "'? Its "
			+ tab.getGroups().size() + " groups become 'Not organised'.", "Delete tab", JOptionPane.OK_CANCEL_OPTION)
			!= JOptionPane.OK_OPTION)
		{
			return;
		}
		edit(() ->
		{
			profile.getTabs().remove(tab);
			tab.getGroups().forEach(g -> profile.getUnmanaged().add(g.getGroup()));
		});
		selectIndexLater(Math.max(0, index - 1));
	}

	private void moveTab(int delta)
	{
		int index = tabSelect.getSelectedIndex();
		int to = index + delta;
		if (!isRealTab(index) || !isRealTab(to))
		{
			return;
		}
		edit(() -> profile.getTabs().add(to - 1, profile.getTabs().remove(index - 1)));
		selectIndexLater(to);
	}

	private void moveGroup(int delta)
	{
		TabSpec tab = selectedTab();
		int index = groupList.getSelectedIndex();
		if (tab == null || index < 0 || index + delta < 0 || index + delta >= tab.getGroups().size())
		{
			return;
		}
		edit(() -> tab.getGroups().add(index + delta, tab.getGroups().remove(index)));
	}

	private void moveGroupToTab()
	{
		GroupSpec g = groupList.getSelectedValue();
		int target = moveTarget.getSelectedIndex();
		if (g == null || target < 0 || target == tabSelect.getSelectedIndex())
		{
			return;
		}
		TabSpec from = selectedTab();
		TabSpec to = tabAt(target);
		edit(() ->
		{
			if (from == null)
			{
				profile.getUnmanaged().remove(g.getGroup());
			}
			else
			{
				from.getGroups().remove(g);
			}
			if (to == null)
			{
				profile.getUnmanaged().add(g.getGroup());
			}
			else
			{
				to.getGroups().add(g);
			}
		});
	}

	private void paste()
	{
		String text;
		try
		{
			text = (String) Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
		}
		catch (Exception e)
		{
			text = null;
		}
		LayoutProfile pasted = text == null ? null : plugin.parseProfile(text);
		if (pasted == null)
		{
			JOptionPane.showMessageDialog(this, "The clipboard doesn't hold a layout copied with Copy.");
			return;
		}
		plugin.saveProfile(pasted);
	}

	/** The saved profile comes back through the config; select this tab index when it does. */
	private void selectIndexLater(int index)
	{
		javax.swing.SwingUtilities.invokeLater(() ->
		{
			if (index < tabSelect.getItemCount())
			{
				tabSelect.setSelectedIndex(index);
			}
		});
	}

	private static String label(GroupSpec g)
	{
		String extra = g.getNewRow() == NewRow.DEFAULT ? "" : g.getNewRow() == NewRow.ALWAYS ? "  [new row]"
			: g.getNewRow() == NewRow.NEVER ? "  [right behind]" : "  [shares row]";
		return g.getGroup().getLabel() + extra;
	}

	private static String tooltip(Group g)
	{
		switch (g)
		{
			case GEAR:
				return "Best-in-slot blocks per combat style, sets, boss gear and the slayer block";
			case CURRENCY:
			case GRACEFUL:
			case PETS:
				return "Currency, graceful and pets go side by side in columns when they share a tab with the currency";
			case AMMO:
			case RUNES:
				return "Runes in fixed rows on the right with ammo in the columns beside them when both share a tab";
			case SKILLING_OUTFITS:
			case TOOLS:
			case SKILLING_JEWELLERY:
				return "Skilling outfits, tools and wearables share one section per skill";
			case POTIONS:
				return "Potions take the best food into a row above the brews when Food is in the same tab";
			default:
				return null;
		}
	}

	private static JButton small(String text, String tip)
	{
		JButton b = new JButton(text);
		b.setFocusPainted(false);
		b.setMargin(new java.awt.Insets(2, 4, 2, 4));
		b.setToolTipText(tip);
		return b;
	}

	private static void style(JCheckBox box)
	{
		box.setBackground(ColorScheme.DARK_GRAY_COLOR);
		box.setForeground(Color.WHITE);
		box.setFocusPainted(false);
	}

	private static JPanel row(JComponent... parts)
	{
		JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 0));
		p.setBackground(ColorScheme.DARK_GRAY_COLOR);
		for (JComponent c : parts)
		{
			p.add(c);
		}
		p.setAlignmentX(LEFT_ALIGNMENT);
		return p;
	}

	private static JPanel column()
	{
		JPanel p = new JPanel();
		p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
		p.setBackground(ColorScheme.DARK_GRAY_COLOR);
		p.setAlignmentX(LEFT_ALIGNMENT);
		return p;
	}

	private static JPanel gap(int h)
	{
		JPanel p = new JPanel();
		p.setBackground(ColorScheme.DARK_GRAY_COLOR);
		p.setPreferredSize(new Dimension(1, h));
		p.setMaximumSize(new Dimension(Integer.MAX_VALUE, h));
		p.setAlignmentX(LEFT_ALIGNMENT);
		return p;
	}
}
