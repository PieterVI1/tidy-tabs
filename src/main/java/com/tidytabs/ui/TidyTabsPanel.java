package com.tidytabs.ui;

import com.tidytabs.TidyTabsConfig;
import com.tidytabs.guide.GuideStep;
import com.tidytabs.guide.MoveGuide;
import com.tidytabs.layout.LayoutEngine;
import com.tidytabs.layout.LayoutProfile;
import com.tidytabs.layout.TabLayout;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.Collections;
import java.util.Map;
import java.util.function.BooleanSupplier;
import javax.inject.Inject;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.border.EmptyBorder;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.util.AsyncBufferedImage;

/**
 * The side panel, in three sections: Guide (status, Analyze / Start guide, progress, next step), Plan (a tab
 * bar of the planned tabs, the selected tab's preview and legend, and "guide only this tab") and Layout (the
 * layout editor). "Copy bank for debugging" sits at the bottom.
 */
public class TidyTabsPanel extends PluginPanel
{
	/** What the panel needs from the plugin. */
	public interface Host
	{
		void analyze();

		boolean isGuideActive();

		void setGuideActive(boolean active);

		/** The tab the guide is limited to, or {@link MoveGuide#ALL_TABS}. */
		int getGuideTab();

		void setGuideTab(int tab);

		void copyDebugDump();

		String nameOf(int bankId);

		LayoutProfile getProfile();

		void saveProfile(LayoutProfile edited);

		void resetProfile();

		String profileJson();

		LayoutProfile parseProfile(String text);
	}

	private static final int WIDTH = PANEL_WIDTH - 20;
	private static final int TEXT_WIDTH = 150;

	private final Host host;

	private final JLabel status = new JLabel();
	private final JButton analyzeButton = new JButton("Analyze bank");
	private final JButton guideButton = new JButton("Start guide");
	private final JProgressBar progress = new JProgressBar();
	private final JLabel stepLabel = new JLabel();

	private final JLabel noPlan = new JLabel();
	private final JPanel planBody = column();
	private final TabBar tabBar;
	private final JLabel tabTitle = new JLabel();
	private final JLabel tabInfo = new JLabel();
	private final JCheckBox onlyThisTab = new JCheckBox("Guide only this tab");
	private final TabPreview preview;
	private final Legend legend = new Legend();
	private final LayoutEditor layoutEditor;

	private LayoutEngine.Plan plan;
	private Map<Integer, boolean[]> inPlace = Collections.emptyMap();

	@Inject
	TidyTabsPanel(com.tidytabs.TidyTabsPlugin plugin, ItemManager itemManager, TidyTabsConfig config)
	{
		this(plugin, (id, onLoaded) ->
		{
			AsyncBufferedImage img = itemManager.getImage(id);
			img.onLoaded(onLoaded);
			return img;
		}, config::debugTooltips);
	}

	TidyTabsPanel(Host host, ItemIcons icons, BooleanSupplier debugTooltips)
	{
		super(); // wrapped in a scroll pane so long tab previews can scroll
		this.host = host;
		this.layoutEditor = new LayoutEditor(new LayoutEditor.Host()
		{
			@Override
			public LayoutProfile getProfile()
			{
				return host.getProfile();
			}

			@Override
			public void saveProfile(LayoutProfile edited)
			{
				host.saveProfile(edited);
			}

			@Override
			public void resetProfile()
			{
				host.resetProfile();
			}

			@Override
			public String profileJson()
			{
				return host.profileJson();
			}

			@Override
			public LayoutProfile parseProfile(String text)
			{
				return host.parseProfile(text);
			}
		});
		this.preview = new TabPreview(icons, host::nameOf,
			id -> plan == null ? null : plan.getReasons().get(id),
			id -> plan == null || !debugTooltips.getAsBoolean() ? null : plan.getDebug().get(id));
		this.tabBar = new TabBar(icons, tab ->
		{
			if (onlyThisTab.isSelected())
			{
				host.setGuideTab(tab);
			}
			showSelectedTab();
		});

		setLayout(new BorderLayout());
		setBorder(new EmptyBorder(10, 10, 10, 10));
		setBackground(ColorScheme.DARK_GRAY_COLOR);
		JPanel content = column();

		JLabel title = new JLabel("Tidy Tabs");
		title.setFont(FontManager.getRunescapeBoldFont());
		title.setForeground(Color.WHITE);
		add(content, title, 6);

		// ---- Guide
		add(content, header("Guide"), 6);
		status.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		add(content, status, 6);
		analyzeButton.addActionListener(e -> host.analyze());
		analyzeButton.setFocusPainted(false);
		analyzeButton.setMargin(new Insets(2, 2, 2, 2));
		guideButton.setMargin(new Insets(2, 2, 2, 2));
		analyzeButton.setToolTipText("Plan a layout from your open bank. It then follows your changes until you close the bank.");
		guideButton.addActionListener(e -> host.setGuideActive(!host.isGuideActive()));
		guideButton.setFocusPainted(false);
		guideButton.setToolTipText("Highlight the next item to drag in the bank, one step at a time");
		JPanel buttons = new JPanel(new GridLayout(1, 2, 6, 0));
		buttons.setBackground(ColorScheme.DARK_GRAY_COLOR);
		buttons.add(analyzeButton);
		buttons.add(guideButton);
		add(content, buttons, 6);
		progress.setStringPainted(true);
		progress.setForeground(new Color(0, 160, 70));
		progress.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		progress.setPreferredSize(new Dimension(WIDTH, 16));
		add(content, progress, 4);
		stepLabel.setForeground(Color.WHITE);
		add(content, stepLabel, 12);

		// ---- Plan
		add(content, header("Plan"), 6);
		noPlan.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		noPlan.setText(html("Press Analyze bank to see your planned tabs here."));
		add(content, noPlan, 0);
		add(planBody, tabBar, 6);
		tabTitle.setFont(FontManager.getRunescapeBoldFont());
		tabTitle.setForeground(Color.WHITE);
		add(planBody, tabTitle, 0);
		tabInfo.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		tabInfo.setFont(FontManager.getRunescapeSmallFont());
		add(planBody, tabInfo, 2);
		onlyThisTab.setToolTipText("Let the guide only move items into and out of this tab and put it in order. "
			+ "Off: the guide organises the whole bank.");
		onlyThisTab.setBackground(ColorScheme.DARK_GRAY_COLOR);
		onlyThisTab.setForeground(Color.WHITE);
		onlyThisTab.setFocusPainted(false);
		onlyThisTab.addActionListener(e -> host.setGuideTab(onlyThisTab.isSelected() && tabBar.selected() >= 0
			? tabBar.selected() : MoveGuide.ALL_TABS));
		add(planBody, onlyThisTab, 4);
		add(planBody, preview, 6);
		add(planBody, legend, 0);
		add(content, planBody, 12);

		// ---- Layout
		JButton editLayout = new JButton("Edit");
		editLayout.setFocusPainted(false);
		editLayout.setToolTipText("Choose which groups go in each tab, their order, and add or rename tabs");
		editLayout.addActionListener(e ->
		{
			layoutEditor.setVisible(!layoutEditor.isVisible());
			editLayout.setText(layoutEditor.isVisible() ? "Close" : "Edit");
			revalidate();
		});
		JPanel layoutHeader = header("Layout");
		layoutHeader.add(editLayout, BorderLayout.EAST);
		add(content, layoutHeader, 6);
		JLabel layoutHelp = new JLabel(html("Which groups go in which tab, and in what order."));
		layoutHelp.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		layoutHelp.setFont(FontManager.getRunescapeSmallFont());
		add(content, layoutHelp, 6);
		layoutEditor.setVisible(false);
		add(content, layoutEditor, 16);

		// ---- debugging, out of the way
		JButton dumpButton = new JButton("Copy bank for debugging");
		dumpButton.setFocusPainted(false);
		dumpButton.setFont(FontManager.getRunescapeSmallFont());
		dumpButton.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		dumpButton.setContentAreaFilled(false);
		dumpButton.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
		dumpButton.setToolTipText("Copies the analysed bank (item ids, amounts, prices, tab sizes) as text, so a "
			+ "layout problem can be reproduced on your bank");
		dumpButton.addActionListener(e -> host.copyDebugDump());
		GridBagConstraints c = constraints(0);
		c.fill = GridBagConstraints.NONE;
		c.anchor = GridBagConstraints.WEST;
		content.add(dumpButton, c);

		add(content, BorderLayout.NORTH);
		update(null, null, 0, false, null, "", false);
	}

	private static JPanel column()
	{
		JPanel p = new JPanel(new GridBagLayout());
		p.setBackground(ColorScheme.DARK_GRAY_COLOR);
		return p;
	}

	private static GridBagConstraints constraints(int gapBelow)
	{
		GridBagConstraints c = new GridBagConstraints();
		c.gridx = 0;
		c.weightx = 1;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.insets = new Insets(0, 0, gapBelow, 0);
		return c;
	}

	/** Adds a full-width row to a column. */
	private static void add(JPanel column, Component c, int gapBelow)
	{
		column.add(c, constraints(gapBelow));
	}

	/** A section title with a line under it. */
	private static JPanel header(String text)
	{
		JLabel label = new JLabel(text);
		label.setFont(FontManager.getRunescapeBoldFont());
		label.setForeground(ColorScheme.BRAND_ORANGE);
		JPanel p = new JPanel(new BorderLayout());
		p.setBackground(ColorScheme.DARK_GRAY_COLOR);
		p.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createMatteBorder(0, 0, 1, 0, ColorScheme.MEDIUM_GRAY_COLOR),
			new EmptyBorder(0, 0, 2, 0)));
		p.add(label, BorderLayout.WEST);
		return p;
	}

	private static String html(String s)
	{
		return "<html><body style='width:" + TEXT_WIDTH + "px'>" + s + "</body></html>";
	}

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

	/**
	 * Called on the EDT whenever the plugin re-plans.
	 *
	 * @param inPlace per planned tab number, which of its slots already hold the planned item (null: unknown)
	 */
	public void update(LayoutEngine.Plan plan, GuideStep step, int misplaced, boolean active,
		Map<Integer, boolean[]> inPlace, String spaceInfo, boolean live)
	{
		this.plan = plan;
		this.inPlace = inPlace == null ? Collections.emptyMap() : inPlace;
		layoutEditor.setGroupSizes(plan == null ? null : plan.getGroupSizes());
		analyzeButton.setText(live ? "Re-analyze" : "Analyze bank");
		noPlan.setVisible(plan == null);
		planBody.setVisible(plan != null);
		if (plan == null)
		{
			status.setText(html("Open your bank, then press Analyze bank."));
			guideButton.setEnabled(false);
			guideButton.setText("Start guide");
			progress.setVisible(false);
			stepLabel.setText("");
			tabBar.setTabs(Collections.emptyList(), null);
			preview.setTab(null, null);
			legend.setEntries(Collections.emptyMap());
			revalidate();
			return;
		}

		boolean done = step != null && step.getType() == GuideStep.Type.DONE;
		if (!live)
		{
			status.setText(html("Last analysis shown. Open your bank and press Analyze bank to update it."));
		}
		else
		{
			status.setText(html((misplaced == 0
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

		tabBar.setTabs(plan.getTabs(), this.inPlace);
		// "guide only this tab" follows the guide's scope; the bar shows that tab while it's on
		int scope = host.getGuideTab();
		boolean limited = scope != MoveGuide.ALL_TABS && plan.tab(scope) != null;
		onlyThisTab.setSelected(limited);
		if (limited)
		{
			tabBar.select(scope);
		}
		showSelectedTab();
		revalidate();
		repaint();
	}

	private void showSelectedTab()
	{
		TabLayout chosen = tabBar.selectedTab();
		boolean[] placed = chosen == null ? null : inPlace.get(chosen.getTab());
		preview.setTab(chosen, placed);
		if (chosen == null)
		{
			tabTitle.setText("");
			tabInfo.setText("");
		}
		else
		{
			tabTitle.setText(TabBar.label(chosen));
			int n = tabBar.placed(chosen);
			tabInfo.setText(chosen.itemCount() + " items, " + chosen.fillerCount() + " fillers"
				+ (n < 0 ? "" : n == chosen.getCells().size() ? ", all in place" : ", " + n + " in place (dimmed)"));
		}
		legend.setEntries(preview.legend());
		revalidate();
		repaint();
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
				return "drag " + host.nameOf(step.getItemId()) + " to its highlighted spot in "
					+ (step.getTargetTab() == 0 ? "the main tab." : "tab " + step.getTargetTab() + ".");
			case DRAG_TO_TAB:
				return "drag " + host.nameOf(step.getItemId()) + " onto "
					+ (step.getTargetTab() == 0 ? "the 'all items' tab." : "tab " + step.getTargetTab() + ".");
			case DONE:
			default:
				return "done!";
		}
	}
}
