package com.tidytabs.ui;

import com.tidytabs.TidyTabsConfig;
import com.tidytabs.TidyTabsPlugin;
import com.tidytabs.guide.GuideStep;
import com.tidytabs.layout.LayoutEngine;
import com.tidytabs.layout.LayoutProfile;
import com.tidytabs.layout.TabLayout;
import com.tidytabs.model.ItemFacts;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.Map;
import javax.inject.Inject;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.border.EmptyBorder;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;

public class TidyTabsPanel extends PluginPanel
{
	private final TidyTabsPlugin plugin;

	private final JLabel status = new JLabel();
	private final JButton analyzeButton = new JButton("Analyze bank");
	private final JButton guideButton = new JButton("Start guide");
	private final JLabel stepLabel = new JLabel();
	private final JProgressBar progress = new JProgressBar();
	private final JComboBox<String> tabSelect = new JComboBox<>();
	private final TabPreview preview;
	private final JLabel tabInfo = new JLabel();
	private final JPanel legend = new JPanel(new GridLayout(0, 2, 4, 2));
	private final LayoutEditor layoutEditor;

	private LayoutEngine.Plan plan;
	private boolean updatingCombo;

	@Inject
	TidyTabsPanel(TidyTabsPlugin plugin, ItemManager itemManager, TidyTabsConfig config)
	{
		super(); // wrapped in a scroll pane so long tab previews can scroll
		this.plugin = plugin;
		this.layoutEditor = new LayoutEditor(plugin);
		this.preview = new TabPreview(itemManager, plugin::nameOf,
			id -> plan == null ? null : plan.getReasons().get(id),
			id -> plan == null || !config.debugTooltips() ? null : plan.getDebug().get(id));

		setLayout(new BorderLayout());
		setBorder(new EmptyBorder(10, 10, 10, 10));
		setBackground(ColorScheme.DARK_GRAY_COLOR);

		JPanel content = new JPanel();
		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
		content.setBackground(ColorScheme.DARK_GRAY_COLOR);

		JLabel title = new JLabel("Tidy Tabs");
		title.setFont(FontManager.getRunescapeBoldFont());
		title.setForeground(Color.WHITE);
		content.add(left(title));
		content.add(gap(6));

		status.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		content.add(left(status));
		content.add(gap(8));

		analyzeButton.addActionListener(e -> plugin.analyze());
		analyzeButton.setFocusPainted(false);
		analyzeButton.setToolTipText("Plan a layout from your open bank. It then follows your changes until you close the bank.");
		guideButton.addActionListener(e -> plugin.setGuideActive(!plugin.isGuideActive()));
		guideButton.setFocusPainted(false);
		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		buttons.setBackground(ColorScheme.DARK_GRAY_COLOR);
		buttons.add(analyzeButton);
		buttons.add(javax.swing.Box.createHorizontalStrut(6));
		buttons.add(guideButton);
		content.add(buttons);
		content.add(gap(4));
		JButton dumpButton = new JButton("Copy bank for debugging");
		dumpButton.setFocusPainted(false);
		dumpButton.setToolTipText("Copies the analysed bank (item ids, amounts, prices, tab sizes) as text, so a "
			+ "layout problem can be reproduced on your bank");
		dumpButton.addActionListener(e -> plugin.copyDebugDump());
		content.add(left(dumpButton));
		content.add(gap(6));

		progress.setStringPainted(true);
		progress.setForeground(new Color(0, 160, 70));
		progress.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		progress.setPreferredSize(new Dimension(PANEL_WIDTH - 20, 16));
		content.add(left(progress));
		content.add(gap(6));

		stepLabel.setForeground(Color.WHITE);
		content.add(left(stepLabel));
		content.add(gap(12));

		JLabel planned = new JLabel("Planned tabs");
		planned.setFont(FontManager.getRunescapeBoldFont());
		planned.setForeground(Color.WHITE);
		content.add(left(planned));
		content.add(gap(4));
		tabSelect.addActionListener(e ->
		{
			if (!updatingCombo)
			{
				showSelectedTab();
			}
		});
		content.add(left(tabSelect));
		content.add(gap(4));
		tabInfo.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		content.add(left(tabInfo));
		content.add(gap(4));
		content.add(left(preview));
		content.add(gap(6));
		legend.setBackground(ColorScheme.DARK_GRAY_COLOR);
		content.add(left(legend));
		content.add(gap(12));

		JLabel layoutTitle = new JLabel("Layout");
		layoutTitle.setFont(FontManager.getRunescapeBoldFont());
		layoutTitle.setForeground(Color.WHITE);
		JButton editLayout = new JButton("Edit");
		editLayout.setFocusPainted(false);
		editLayout.setToolTipText("Choose which groups go in each tab, their order, and add or rename tabs");
		editLayout.addActionListener(e ->
		{
			layoutEditor.setVisible(!layoutEditor.isVisible());
			editLayout.setText(layoutEditor.isVisible() ? "Close" : "Edit");
			revalidate();
		});
		JPanel layoutHeader = new JPanel(new BorderLayout());
		layoutHeader.setBackground(ColorScheme.DARK_GRAY_COLOR);
		layoutHeader.add(layoutTitle, BorderLayout.WEST);
		layoutHeader.add(editLayout, BorderLayout.EAST);
		layoutHeader.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
		content.add(layoutHeader);
		content.add(gap(4));
		layoutEditor.setVisible(false);
		content.add(layoutEditor);

		add(content, BorderLayout.NORTH);
		update(null, null, 0, false, null, "", false);
	}

	private static JPanel left(javax.swing.JComponent c)
	{
		JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		p.setBackground(ColorScheme.DARK_GRAY_COLOR);
		p.add(c);
		return p;
	}

	private static JPanel gap(int h)
	{
		JPanel p = new JPanel();
		p.setBackground(ColorScheme.DARK_GRAY_COLOR);
		p.setPreferredSize(new Dimension(1, h));
		p.setMaximumSize(new Dimension(Integer.MAX_VALUE, h));
		return p;
	}

	private static String html(String s)
	{
		return "<html><body style='width:180px'>" + s + "</body></html>";
	}

	/** Called on the EDT whenever the plugin re-plans. */
	/** Shows a one-off message in the status line (e.g. "open your bank first"). */
	public void showMessage(String message)
	{
		status.setText(html(message));
	}

	/** Called on the EDT when the saved layout profile changes. */
	public void showProfile(LayoutProfile profile)
	{
		layoutEditor.setProfile(profile);
	}

	public void update(LayoutEngine.Plan plan, GuideStep step, int misplaced, boolean active, Map<Integer, ItemFacts> facts,
		String spaceInfo, boolean live)
	{
		this.plan = plan;
		analyzeButton.setText(live ? "Re-analyze" : "Analyze bank");
		if (plan == null)
		{
			status.setText(html("Open your bank, then press Analyze bank."));
			guideButton.setEnabled(false);
			progress.setVisible(false);
			stepLabel.setText("");
			tabSelect.removeAllItems();
			preview.setTab(null);
			legend.removeAll();
			return;
		}

		boolean done = step != null && step.getType() == GuideStep.Type.DONE;
		if (!live)
		{
			status.setText(html("Last analysis shown. Open your bank and press Analyze bank to update it."));
		}
		else
		{
			status.setText(html((done
				? "Your bank matches the plan."
				: misplaced + " slot" + (misplaced == 1 ? "" : "s") + " out of place across " + plan.getTabs().size() + " tabs.")
				+ "<br>" + spaceInfo));
		}
		guideButton.setEnabled(live && (!done || active));
		guideButton.setText(active ? "Stop guide" : "Start guide");

		progress.setVisible(step != null && step.getTotal() > 0);
		if (step != null && step.getTotal() > 0)
		{
			progress.setMaximum(step.getTotal());
			progress.setValue(step.getDone());
			progress.setString(step.getDone() + " / " + step.getTotal() + " slots in place");
		}
		stepLabel.setText(active && step != null ? html("<b>Next:</b> " + describe(step)) : "");

		updatingCombo = true;
		Object selected = tabSelect.getSelectedItem();
		tabSelect.removeAllItems();
		// main tab (tab 0) first, like in the bank; the guide still arranges it last
		plan.getTabs().stream()
			.sorted(java.util.Comparator.comparingInt(TabLayout::getTab))
			.forEach(t -> tabSelect.addItem(label(t)));
		if (selected != null)
		{
			tabSelect.setSelectedItem(selected);
		}
		updatingCombo = false;
		showSelectedTab();
		revalidate();
		repaint();
	}

	private static String label(TabLayout t)
	{
		return t.getTab() == 0 ? t.getTitle() : "Tab " + t.getTab() + ": " + t.getTitle();
	}

	private void showSelectedTab()
	{
		TabLayout chosen = null;
		if (plan != null)
		{
			Object sel = tabSelect.getSelectedItem();
			for (TabLayout t : plan.getTabs())
			{
				if (label(t).equals(sel))
				{
					chosen = t;
				}
			}
		}
		preview.setTab(chosen);
		tabInfo.setText(chosen == null ? "" : chosen.itemCount() + " items, " + chosen.fillerCount() + " fillers");
		legend.removeAll();
		preview.legend().forEach((name, color) ->
		{
			JLabel l = new JLabel(name);
			l.setFont(FontManager.getRunescapeSmallFont());
			l.setForeground(Color.WHITE);
			l.setBorder(BorderFactory.createCompoundBorder(
				BorderFactory.createMatteBorder(0, 4, 0, 0, color), new EmptyBorder(0, 4, 0, 0)));
			legend.add(l);
		});
		legend.revalidate();
		legend.repaint();
	}

	private String describe(GuideStep step)
	{
		switch (step.getType())
		{
			case SET_SWAP_MODE:
				return "switch the bank's rearrange mode to Swap.";
			case NEED_FILLERS:
				return "get " + step.getFillersNeeded() + " more bank fillers (bank menu, Fill).";
			case CREATE_TABS:
				return "tab " + step.getTargetTab() + " can't be made yet; lower 'First tab' or add tabs before it.";
			case DRAG_IN_TAB:
				return "drag " + plugin.nameOf(step.getItemId()) + " to its highlighted spot in "
					+ (step.getTargetTab() == 0 ? "the main tab." : "tab " + step.getTargetTab() + ".");
			case DRAG_TO_TAB:
				return "drag " + plugin.nameOf(step.getItemId()) + " onto "
					+ (step.getTargetTab() == 0 ? "the 'all items' tab." : "tab " + step.getTargetTab() + ".");
			case DONE:
			default:
				return "done!";
		}
	}
}
