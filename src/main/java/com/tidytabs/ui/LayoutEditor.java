package com.tidytabs.ui;

import com.tidytabs.layout.Classifier.Group;
import com.tidytabs.layout.LayoutProfile;
import com.tidytabs.layout.LayoutProfile.GroupSpec;
import com.tidytabs.layout.LayoutProfile.NewRow;
import com.tidytabs.layout.LayoutProfile.TabSpec;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.DropMode;
import javax.swing.JButton;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/**
 * Side panel editor for the layout profile, as one outline: every tab is a header row with its groups indented
 * under it, "Not organised" last. Drag a group to reorder it or to move it under another tab; drag a tab header
 * to reorder the tabs. Right-click a row for the rest (rename, tidiest layout, new row, line up, move to...).
 * Every change is saved straight away; the plan and the preview follow.
 */
class LayoutEditor extends JPanel
{
	/** What the editor needs from the plugin. */
	interface Host
	{
		/** A copy of the saved profile, free to edit. */
		LayoutProfile getProfile();

		void saveProfile(LayoutProfile edited);

		void resetProfile();

		String profileJson();

		/** Null when the text isn't a layout. */
		LayoutProfile parseProfile(String text);
	}

	private static final String NOT_ORGANISED = "Not organised";
	/** Wrap width of the help text: narrower than the panel's content area, whatever its insets. */
	private static final int HELP_WIDTH = 150;
	private static final Color HEADER_BG = new Color(0x2A2A2A);
	private static final Color GROUP_BG = ColorScheme.DARKER_GRAY_COLOR;
	private static final Color SELECTED_BG = ColorScheme.MEDIUM_GRAY_COLOR;
	private static final Color MUTED = new Color(0x8A8A8A);

	/** One line of the outline: a tab header (group == null) or a group under the tab. */
	private static final class Row
	{
		/** 0 = main tab, 1..n = tabs, n + 1 = not organised. */
		final int tab;
		final GroupSpec group;

		Row(int tab, GroupSpec group)
		{
			this.tab = tab;
			this.group = group;
		}

		boolean isHeader()
		{
			return group == null;
		}
	}

	private final Host host;
	private final DefaultListModel<Row> rows = new DefaultListModel<>();
	private final JList<Row> outline = new JList<>(rows);
	private final JButton addTab = button("Add tab", "Add an empty tab after the last one");

	/** Working copy; replaced whenever the saved profile changes. */
	private LayoutProfile profile;
	/** Bank items per group from the last analysis; empty before one. */
	private Map<Group, Integer> sizes = Collections.emptyMap();
	/** Row being dragged. */
	private int dragging = -1;
	/** What to select once the saved profile comes back: a group, or a tab number when null. */
	private Group selectGroup;
	private int selectTab = -1;

	LayoutEditor(Host host)
	{
		this.host = host;
		setLayout(new GridBagLayout());
		setBackground(ColorScheme.DARK_GRAY_COLOR);
		GridBagConstraints c = new GridBagConstraints();
		c.gridx = 0;
		c.weightx = 1;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.insets = new Insets(0, 0, 6, 0);

		JLabel help = new JLabel("<html><body style='width:" + HELP_WIDTH + "px'>Drag a group to reorder it, or onto "
			+ "another tab to move it there. Drag a tab to reorder the tabs. Right-click for more options. The numbers "
			+ "count your items (after Analyze bank).</body></html>");
		help.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		help.setFont(FontManager.getRunescapeSmallFont());
		add(help, c);

		outline.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		outline.setBackground(GROUP_BG);
		outline.setFixedCellWidth(10); // the layout stretches it to the panel width
		outline.setCellRenderer(new RowRenderer());
		outline.setDragEnabled(true);
		outline.setDropMode(DropMode.INSERT);
		outline.setTransferHandler(new Mover());
		outline.setBorder(BorderFactory.createLineBorder(ColorScheme.MEDIUM_GRAY_COLOR));
		outline.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				popup(e);
			}

			@Override
			public void mouseReleased(MouseEvent e)
			{
				popup(e);
			}

			@Override
			public void mouseClicked(MouseEvent e)
			{
				Row r = rowAt(e);
				if (r != null && r.isHeader() && e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e))
				{
					renameTab(r.tab);
				}
			}
		});
		// alt + up / down moves the selected row without the mouse
		outline.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_UP, KeyEvent.ALT_DOWN_MASK), "rowUp");
		outline.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, KeyEvent.ALT_DOWN_MASK), "rowDown");
		outline.getActionMap().put("rowUp", action(() -> nudge(outline.getSelectedIndex(), -1)));
		outline.getActionMap().put("rowDown", action(() -> nudge(outline.getSelectedIndex(), 1)));
		add(outline, c);

		JButton copy = button("Copy", "Copy this layout as text, to share it or keep a backup");
		JButton paste = button("Paste", "Use a layout copied with Copy");
		JButton reset = button("Reset", "Go back to the built-in layout");
		JPanel buttons = new JPanel(new GridLayout(1, 4, 3, 0));
		buttons.setBackground(ColorScheme.DARK_GRAY_COLOR);
		buttons.add(addTab);
		buttons.add(copy);
		buttons.add(paste);
		buttons.add(reset);
		c.insets = new Insets(0, 0, 0, 0);
		add(buttons, c);

		addTab.addActionListener(e -> addTab());
		copy.addActionListener(e -> Toolkit.getDefaultToolkit().getSystemClipboard()
			.setContents(new StringSelection(host.profileJson()), null));
		paste.addActionListener(e -> paste());
		reset.addActionListener(e ->
		{
			if (JOptionPane.showConfirmDialog(this, "Go back to the built-in layout? Your tab and group changes are lost.",
				"Reset layout", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION)
			{
				host.resetProfile();
			}
		});

		setProfile(host.getProfile());
	}

	/** Shows a (new) saved profile, keeping the selection where possible. */
	void setProfile(LayoutProfile saved)
	{
		Row old = outline.getSelectedValue();
		if (selectGroup == null && selectTab < 0 && old != null)
		{
			selectGroup = old.isHeader() ? null : old.group.getGroup();
			selectTab = old.isHeader() ? old.tab : -1;
		}
		profile = saved;
		rows.clear();
		rows.addElement(new Row(0, null));
		profile.getMain().getGroups().forEach(g -> rows.addElement(new Row(0, g)));
		for (int t = 0; t < profile.getTabs().size(); t++)
		{
			int tab = t + 1;
			rows.addElement(new Row(tab, null));
			profile.getTabs().get(t).getGroups().forEach(g -> rows.addElement(new Row(tab, g)));
		}
		int unmanaged = profile.getTabs().size() + 1;
		rows.addElement(new Row(unmanaged, null));
		profile.getUnmanaged().forEach(g -> rows.addElement(new Row(unmanaged, new GroupSpec(g))));
		addTab.setEnabled(profile.getTabs().size() < LayoutProfile.MAX_TABS);

		for (int i = 0; i < rows.size(); i++)
		{
			Row r = rows.get(i);
			if (selectGroup != null ? !r.isHeader() && r.group.getGroup() == selectGroup : r.isHeader() && r.tab == selectTab)
			{
				outline.setSelectedIndex(i);
				outline.ensureIndexIsVisible(i);
				break;
			}
		}
		selectGroup = null;
		selectTab = -1;
		revalidate();
		repaint();
	}

	/** Item counts per group from the latest plan (null: no analysis yet). */
	void setGroupSizes(Map<Group, Integer> groupSizes)
	{
		sizes = groupSizes == null ? Collections.emptyMap() : groupSizes;
		outline.repaint();
	}

	// ---- the profile -------------------------------------------------------------------------------------

	private boolean isRealTab(int tab)
	{
		return tab >= 1 && tab <= profile.getTabs().size();
	}

	/** Null for "Not organised". */
	private TabSpec tabSpec(int tab)
	{
		return tab == 0 ? profile.getMain() : isRealTab(tab) ? profile.getTabs().get(tab - 1) : null;
	}

	private String tabName(int tab)
	{
		return tab == 0 ? profile.getMain().getName() + " (untabbed)"
			: isRealTab(tab) ? tab + ". " + profile.getTabs().get(tab - 1).getName() : NOT_ORGANISED;
	}

	/** Applies a change to the working copy and saves it. */
	private void edit(Runnable change)
	{
		if (profile == null)
		{
			return;
		}
		change.run();
		host.saveProfile(profile);
	}

	private void selectLater(Group group, int tab)
	{
		selectGroup = group;
		selectTab = group == null ? tab : -1;
	}

	/** Takes a group out of its tab (or out of "Not organised"). */
	private void take(int tab, GroupSpec g)
	{
		TabSpec from = tabSpec(tab);
		if (from == null)
		{
			profile.getUnmanaged().remove(g.getGroup());
		}
		else
		{
			from.getGroups().remove(g);
		}
	}

	private void put(int tab, int position, GroupSpec g)
	{
		TabSpec to = tabSpec(tab);
		List<?> list = to == null ? profile.getUnmanaged() : to.getGroups();
		int at = Math.max(0, Math.min(position, list.size()));
		if (to == null)
		{
			profile.getUnmanaged().add(at, g.getGroup());
		}
		else
		{
			to.getGroups().add(at, g);
		}
	}

	private void moveGroup(Row r, int tab, int position)
	{
		selectLater(r.group.getGroup(), -1);
		edit(() ->
		{
			take(r.tab, r.group);
			put(tab, position, r.group);
		});
	}

	/** Moves a real tab so it ends up as tab number {@code to} (1-based). */
	private void moveTab(int tab, int to)
	{
		if (!isRealTab(tab) || !isRealTab(to) || tab == to)
		{
			return;
		}
		selectLater(null, to);
		edit(() -> profile.getTabs().add(to - 1, profile.getTabs().remove(tab - 1)));
	}

	/** Alt + up / down: a group one place up or down (into the next tab at its edge), a tab one place. */
	private void nudge(int index, int delta)
	{
		if (index < 0)
		{
			return;
		}
		Row r = rows.get(index);
		if (r.isHeader())
		{
			moveTab(r.tab, r.tab + delta);
			return;
		}
		int position = positionOf(r);
		int size = groupCount(r.tab);
		if (position + delta >= 0 && position + delta < size)
		{
			moveGroup(r, r.tab, position + delta);
		}
		else if (delta < 0 && r.tab > 0)
		{
			moveGroup(r, r.tab - 1, Integer.MAX_VALUE); // end of the tab above
		}
		else if (delta > 0 && r.tab <= profile.getTabs().size())
		{
			moveGroup(r, r.tab + 1, 0); // start of the tab below
		}
	}

	private int positionOf(Row r)
	{
		TabSpec t = tabSpec(r.tab);
		return t == null ? profile.getUnmanaged().indexOf(r.group.getGroup()) : t.getGroups().indexOf(r.group);
	}

	private int groupCount(int tab)
	{
		TabSpec t = tabSpec(tab);
		return t == null ? profile.getUnmanaged().size() : t.getGroups().size();
	}

	private void addTab()
	{
		String name = JOptionPane.showInputDialog(this, "Name of the new tab:", "New tab");
		if (name == null || name.trim().isEmpty())
		{
			return;
		}
		selectLater(null, profile.getTabs().size() + 1);
		edit(() -> profile.getTabs().add(new TabSpec(name.trim(), false)));
	}

	private void renameTab(int tab)
	{
		TabSpec t = tabSpec(tab);
		if (t == null)
		{
			return;
		}
		String name = (String) JOptionPane.showInputDialog(this, "Tab name:", "Rename tab", JOptionPane.PLAIN_MESSAGE,
			null, null, t.getName());
		if (name != null && !name.trim().isEmpty())
		{
			selectLater(null, tab);
			edit(() -> t.setName(name.trim()));
		}
	}

	private void deleteTab(int tab)
	{
		if (!isRealTab(tab))
		{
			return;
		}
		TabSpec t = profile.getTabs().get(tab - 1);
		if (!t.getGroups().isEmpty() && JOptionPane.showConfirmDialog(this, "Remove '" + t.getName() + "'? Its "
			+ t.getGroups().size() + " groups become 'Not organised'.", "Delete tab", JOptionPane.OK_CANCEL_OPTION)
			!= JOptionPane.OK_OPTION)
		{
			return;
		}
		selectLater(null, Math.max(0, tab - 1));
		edit(() ->
		{
			profile.getTabs().remove(t);
			t.getGroups().forEach(g -> profile.getUnmanaged().add(g.getGroup()));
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
		LayoutProfile pasted = text == null ? null : host.parseProfile(text);
		if (pasted == null)
		{
			JOptionPane.showMessageDialog(this, "The clipboard doesn't hold a layout copied with Copy.");
			return;
		}
		host.saveProfile(pasted);
	}

	// ---- right-click menus ------------------------------------------------------------------------------

	private Row rowAt(MouseEvent e)
	{
		int i = outline.locationToIndex(e.getPoint());
		return i >= 0 && outline.getCellBounds(i, i).contains(e.getPoint()) ? rows.get(i) : null;
	}

	private void popup(MouseEvent e)
	{
		if (!e.isPopupTrigger())
		{
			return;
		}
		int i = outline.locationToIndex(e.getPoint());
		if (i < 0 || !outline.getCellBounds(i, i).contains(e.getPoint()))
		{
			return;
		}
		outline.setSelectedIndex(i);
		JPopupMenu menu = rows.get(i).isHeader() ? tabMenu(rows.get(i)) : groupMenu(rows.get(i));
		if (menu.getComponentCount() > 0)
		{
			menu.show(outline, e.getX(), e.getY());
		}
	}

	private JPopupMenu tabMenu(Row r)
	{
		JPopupMenu menu = new JPopupMenu();
		TabSpec t = tabSpec(r.tab);
		if (t == null)
		{
			return menu; // "Not organised" has nothing to set
		}
		menu.add(item("Rename...", () -> renameTab(r.tab)));
		JCheckBoxMenuItem tidy = new JCheckBoxMenuItem("Tidiest layout", t.isTidy());
		tidy.setToolTipText("Spend bank fillers freely in this tab (groups on their own rows, related rows lined up). "
			+ "Off: never more fillers than Balanced uses. Best for tabs you open all the time.");
		tidy.addActionListener(e ->
		{
			selectLater(null, r.tab);
			edit(() -> t.setTidy(tidy.isSelected()));
		});
		menu.add(tidy);
		if (isRealTab(r.tab))
		{
			menu.addSeparator();
			JMenuItem up = item("Move tab left", () -> moveTab(r.tab, r.tab - 1));
			up.setEnabled(r.tab > 1);
			menu.add(up);
			JMenuItem down = item("Move tab right", () -> moveTab(r.tab, r.tab + 1));
			down.setEnabled(r.tab < profile.getTabs().size());
			menu.add(down);
			menu.addSeparator();
			menu.add(item("Delete tab...", () -> deleteTab(r.tab)));
		}
		return menu;
	}

	private JPopupMenu groupMenu(Row r)
	{
		JPopupMenu menu = new JPopupMenu();
		JMenu moveTo = new JMenu("Move to");
		for (int tab = 0; tab <= profile.getTabs().size() + 1; tab++)
		{
			if (tab != r.tab)
			{
				int target = tab;
				moveTo.add(item(tabName(tab), () -> moveGroup(r, target, Integer.MAX_VALUE)));
			}
		}
		menu.add(moveTo);
		int position = positionOf(r);
		JMenuItem up = item("Move up", () -> nudge(rows.indexOf(r), -1));
		up.setEnabled(position > 0 || r.tab > 0);
		menu.add(up);
		JMenuItem down = item("Move down", () -> nudge(rows.indexOf(r), 1));
		down.setEnabled(position < groupCount(r.tab) - 1 || r.tab <= profile.getTabs().size());
		menu.add(down);

		if (tabSpec(r.tab) != null && r.group.getGroup() != Group.GEAR)
		{
			menu.addSeparator();
			JMenu newRow = new JMenu("New row");
			newRow.setToolTipText("When this group starts on a fresh row. Default follows the 'Groups on new row' "
				+ "setting; 'If it doesn't fit' lets it share the row the group before it ended on.");
			for (NewRow option : NewRow.values())
			{
				JRadioButtonMenuItem choice = new JRadioButtonMenuItem(option.toString(), r.group.getNewRow() == option);
				choice.addActionListener(e ->
				{
					selectLater(r.group.getGroup(), -1);
					edit(() -> r.group.setNewRow(option));
				});
				newRow.add(choice);
			}
			menu.add(newRow);
			Group partner = LayoutProfile.pairOf(r.group.getGroup());
			if (partner != null)
			{
				JCheckBoxMenuItem lineUp = new JCheckBoxMenuItem("Line up with " + partner.getLabel().toLowerCase(),
					r.group.isLineUp());
				lineUp.setToolTipText("Put each item's partner straight below it (grimy above clean, uncut above cut, "
					+ "logs above planks). Needs both groups in the same tab, the tab set to Tidiest layout and Aligned fillers.");
				lineUp.addActionListener(e ->
				{
					selectLater(r.group.getGroup(), -1);
					edit(() -> r.group.setLineUp(lineUp.isSelected()));
				});
				menu.add(lineUp);
			}
		}
		return menu;
	}

	// ---- drag and drop ----------------------------------------------------------------------------------

	/** Moves the dragged row to where it's dropped: a group into the tab above the drop line, a tab between tabs. */
	private class Mover extends TransferHandler
	{
		@Override
		public int getSourceActions(JComponent c)
		{
			return MOVE;
		}

		@Override
		protected Transferable createTransferable(JComponent c)
		{
			dragging = outline.getSelectedIndex();
			Row r = dragging < 0 ? null : rows.get(dragging);
			if (r == null || r.isHeader() && !isRealTab(r.tab))
			{
				dragging = -1;
				return null; // the main tab and "Not organised" stay where they are
			}
			return new StringSelection(String.valueOf(dragging));
		}

		@Override
		public boolean canImport(TransferSupport support)
		{
			if (!support.isDrop() || dragging < 0)
			{
				return false;
			}
			int drop = ((JList.DropLocation) support.getDropLocation()).getIndex();
			// nothing goes above the main tab's header
			return drop > 0;
		}

		@Override
		public boolean importData(TransferSupport support)
		{
			if (!canImport(support))
			{
				return false;
			}
			drop(dragging, ((JList.DropLocation) support.getDropLocation()).getIndex());
			return true;
		}

		@Override
		protected void exportDone(JComponent source, Transferable data, int action)
		{
			dragging = -1;
		}
	}

	/**
	 * Drops row {@code from} on the line before row {@code drop}: a group joins the tab that line is in, at that
	 * spot; a tab goes after the tab that line is in (first when it's in the main tab, last in "Not organised").
	 */
	void drop(int from, int drop)
	{
		if (from < 0 || from >= rows.size() || drop < 1 || drop > rows.size())
		{
			return;
		}
		Row r = rows.get(from);
		Row above = rows.get(drop - 1);
		if (r.isHeader())
		{
			int after = Math.min(above.tab, profile.getTabs().size());
			moveTab(r.tab, Math.max(1, after >= r.tab ? after : after + 1));
			return;
		}
		int position = 0;
		for (int i = drop - 1; i >= 0 && !rows.get(i).isHeader(); i--)
		{
			if (rows.get(i) != r)
			{
				position++;
			}
		}
		moveGroup(r, above.tab, position);
	}

	/** Index of the header of a tab (0 = main) or of a group's row; -1 when not shown. */
	int indexOf(int tab, Group group)
	{
		for (int i = 0; i < rows.size(); i++)
		{
			Row r = rows.get(i);
			if (group == null ? r.isHeader() && r.tab == tab : !r.isHeader() && r.group.getGroup() == group)
			{
				return i;
			}
		}
		return -1;
	}

	// ---- looks ------------------------------------------------------------------------------------------

	/** A renderer panel: the list paints it without validating it first, so it lays itself out when sized. */
	private static class LaidOut extends JPanel
	{
		LaidOut()
		{
			super(new BorderLayout(4, 0));
		}

		@Override
		public void setBounds(int x, int y, int width, int height)
		{
			super.setBounds(x, y, width, height);
			doLayout();
		}
	}

	private class RowRenderer implements ListCellRenderer<Row>
	{
		private final JPanel panel = new LaidOut();
		private final JLabel name = new JLabel();
		private final JLabel note = new JLabel();
		private final JLabel count = new JLabel();

		RowRenderer()
		{
			// a long name is cut off with "..." rather than running into the note and the count
			JPanel right = new LaidOut();
			right.setOpaque(false);
			right.add(note, BorderLayout.CENTER);
			right.add(count, BorderLayout.EAST);
			panel.add(name, BorderLayout.CENTER);
			panel.add(right, BorderLayout.EAST);
			note.setFont(FontManager.getRunescapeSmallFont());
			note.setForeground(MUTED);
			count.setFont(FontManager.getRunescapeSmallFont());
		}

		@Override
		public Component getListCellRendererComponent(JList<? extends Row> list, Row r, int index, boolean selected,
			boolean focus)
		{
			if (r.isHeader())
			{
				TabSpec t = tabSpec(r.tab);
				name.setText(tabName(r.tab));
				name.setFont(FontManager.getRunescapeBoldFont());
				name.setForeground(t == null ? MUTED : Color.WHITE);
				note.setText(t != null && t.isTidy() ? "tidiest" : "");
				note.setForeground(ColorScheme.BRAND_ORANGE);
				int items = 0;
				List<Group> groups = new ArrayList<>();
				if (t == null)
				{
					groups.addAll(profile.getUnmanaged());
				}
				else
				{
					t.getGroups().forEach(g -> groups.add(g.getGroup()));
				}
				for (Group g : groups)
				{
					items += sizes.getOrDefault(g, 0);
				}
				count.setText(sizes.isEmpty() ? "" : String.valueOf(items));
				count.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
				panel.setBorder(BorderFactory.createEmptyBorder(r.tab == 0 ? 2 : 6, 4, 2, 4));
				panel.setBackground(selected ? SELECTED_BG : HEADER_BG);
				panel.setToolTipText(t == null ? "Groups here keep their place in the bank"
					: "Double-click to rename. Right-click for options. Drag to reorder the tabs.");
			}
			else
			{
				Integer n = sizes.get(r.group.getGroup());
				boolean empty = !sizes.isEmpty() && (n == null || n == 0);
				name.setText(r.group.getGroup().getLabel());
				name.setFont(FontManager.getRunescapeFont());
				name.setForeground(empty ? MUTED : Color.WHITE);
				note.setText(options(r));
				note.setForeground(MUTED);
				count.setText(sizes.isEmpty() ? "" : n == null ? "0" : String.valueOf(n));
				count.setForeground(empty ? MUTED : ColorScheme.LIGHT_GRAY_COLOR);
				panel.setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 4));
				panel.setBackground(selected ? SELECTED_BG : GROUP_BG);
				panel.setToolTipText(r.group.getGroup().getLabel() + ". " + tooltip(r.group.getGroup()));
			}
			return panel;
		}
	}

	/** Short note for options that differ from the default. */
	private String options(Row r)
	{
		if (tabSpec(r.tab) == null)
		{
			return "";
		}
		List<String> notes = new ArrayList<>();
		switch (r.group.getNewRow())
		{
			case ALWAYS:
				notes.add("new row");
				break;
			case IF_NO_FIT:
				notes.add("shares row");
				break;
			case NEVER:
				notes.add("right behind");
				break;
			default:
				break;
		}
		if (r.group.isLineUp() && LayoutProfile.pairOf(r.group.getGroup()) != null)
		{
			notes.add("lined up");
		}
		return String.join(", ", notes);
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
				return "Right-click for options; drag to move";
		}
	}

	private static JButton button(String text, String tip)
	{
		JButton b = new JButton(text);
		b.setFocusPainted(false);
		b.setMargin(new Insets(2, 2, 2, 2));
		b.setFont(FontManager.getRunescapeSmallFont());
		b.setToolTipText(tip);
		b.setPreferredSize(new Dimension(10, 24)); // the grid gives every button the same share of the width
		return b;
	}

	private static JMenuItem item(String text, Runnable run)
	{
		JMenuItem item = new JMenuItem(text);
		item.addActionListener(e -> run.run());
		return item;
	}

	private static AbstractAction action(Runnable run)
	{
		return new AbstractAction()
		{
			@Override
			public void actionPerformed(java.awt.event.ActionEvent e)
			{
				run.run();
			}
		};
	}
}
