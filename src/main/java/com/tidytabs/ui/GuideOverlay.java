package com.tidytabs.ui;

import com.tidytabs.TidyTabsConfig;
import com.tidytabs.TidyTabsPlugin;
import com.tidytabs.guide.BankSnapshot;
import com.tidytabs.guide.GuideStep;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayPriority;
import net.runelite.client.util.Text;

/** Highlights the item to drag and where to drop it, plus a one line instruction. */
public class GuideOverlay extends Overlay
{
	private final Client client;
	private final TidyTabsPlugin plugin;
	private final TidyTabsConfig config;

	@Inject
	GuideOverlay(Client client, TidyTabsPlugin plugin, TidyTabsConfig config)
	{
		this.client = client;
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		setPriority(OverlayPriority.HIGH);
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		GuideStep step = plugin.getStep();
		BankSnapshot snap = plugin.getSnapshot();
		if (!plugin.isGuideActive() || step == null || snap == null)
		{
			return null;
		}
		Widget items = client.getWidget(InterfaceID.Bankmain.ITEMS);
		if (items == null || items.isHidden())
		{
			return null;
		}
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		Rectangle view = items.getBounds();
		Color src = config.sourceColor();
		Color dst = config.targetColor();
		String text;

		switch (step.getType())
		{
			case SET_SWAP_MODE:
				highlight(g, client.getWidget(InterfaceID.Bankmain.SWAP_INSERT), dst);
				text = "Set the bank to Swap mode (button at the bottom of the bank).";
				break;
			case SET_INSERT_MODE:
				highlight(g, client.getWidget(InterfaceID.Bankmain.SWAP_INSERT), dst);
				text = "Set the bank to Insert mode (button at the bottom of the bank): the next drag shifts a row "
					+ "of items into place at once.";
				break;
			case NEED_FILLERS:
				text = "You need " + step.getFillersNeeded() + " more bank filler" + (step.getFillersNeeded() == 1 ? "" : "s")
					+ ": open the bank menu and click Fill under bank fillers.";
				break;
			case CREATE_TABS:
				text = "Tab " + step.getTargetTab() + " is planned but the tabs before it don't exist yet. "
					+ "Lower 'First tab' or create the earlier tabs.";
				break;
			case REORDER_TAB:
			{
				Widget from = findTabButton(step.getSourceTab(), snap.tabCount());
				Widget to = findTabButton(step.getTargetTab(), snap.tabCount());
				text = "Drag the button of tab " + step.getSourceTab() + " onto tab " + step.getTargetTab()
					+ " (moves the whole tab, its items already mostly belong in tab " + step.getTargetTab() + ").";
				if (from != null && to != null)
				{
					arrow(g, from.getBounds(), to.getBounds(), dst);
				}
				if (from != null)
				{
					highlight(g, from, src);
				}
				if (to != null)
				{
					highlight(g, to, dst);
				}
				break;
			}
			case DRAG_IN_TAB:
			{
				Widget from = items.getChild(step.getSourceIndex());
				Widget to = items.getChild(step.getTargetIndex());
				String what = plugin.nameOf(step.getItemId());
				String onto = plugin.nameOf(snap.idAt(step.getTargetIndex()));
				// an item for a tab a few rows away goes straight into place, which only works in the main view
				boolean otherTab = snap.tabOf(step.getSourceIndex()) != step.getTargetTab();
				text = "Drag " + what + " onto " + onto + (otherTab ? " (insert: it joins tab " + step.getTargetTab() + " right there)."
					: step.isInsert() ? " (insert: the items in between shift over)." : " (swap).");
				boolean fromVisible = visible(from, view);
				boolean toVisible = visible(to, view);
				if (!fromVisible || !toVisible || otherTab && client.getVarbitValue(VarbitID.BANK_CURRENTTAB) != 0)
				{
					String hint = navigationHint(g, snap, otherTab ? 0 : step.getTargetTab(), fromVisible ? to : from, view);
					text = hint + text;
				}
				if (fromVisible && toVisible)
				{
					arrow(g, from.getBounds(), to.getBounds(), dst);
				}
				if (fromVisible)
				{
					highlight(g, from, src);
				}
				if (toVisible)
				{
					highlight(g, to, dst);
				}
				break;
			}
			case DRAG_TO_TAB:
			{
				Widget from = items.getChild(step.getSourceIndex());
				int tab = step.getTargetTab();
				Widget button = findTabButton(tab, snap.tabCount());
				String what = plugin.nameOf(step.getItemId());
				String where = tab == BankSnapshot.MAIN_TAB ? "the 'all items' tab (takes it out of this tab)"
					: tab > snap.tabCount() ? "the empty tab slot (+) to create tab " + tab
					: "tab " + tab;
				text = "Drag " + what + " onto " + where + ".";
				boolean fromVisible = visible(from, view);
				if (fromVisible)
				{
					highlight(g, from, src);
					if (button != null && !button.isHidden())
					{
						arrow(g, from.getBounds(), button.getBounds(), dst);
					}
				}
				else
				{
					text = navigationHint(g, snap, snap.tabOf(step.getSourceIndex()), from, view) + text;
				}
				if (button != null && !button.isHidden())
				{
					highlight(g, button, dst);
				}
				break;
			}
			default:
				return null;
		}

		drawInstruction(g, text + "  (" + step.getDone() + "/" + step.getTotal() + ")");
		return null;
	}

	/** Tells the player to open the right tab, or which way to scroll. */
	private String navigationHint(Graphics2D g, BankSnapshot snap, int neededTab, Widget offscreen, Rectangle view)
	{
		int current = client.getVarbitValue(VarbitID.BANK_CURRENTTAB);
		if (current != 0 && current != neededTab)
		{
			Widget button = findTabButton(neededTab, snap.tabCount());
			if (button != null)
			{
				// the tab to open holds the item to grab: same colour as that item, not the drop target's
				highlight(g, button, config.sourceColor());
			}
			return "Open " + (neededTab == 0 ? "the 'all items' tab" : "tab " + neededTab) + ". ";
		}
		if (offscreen != null)
		{
			Rectangle b = offscreen.getBounds();
			return b.y < view.y ? "Scroll up. " : "Scroll down. ";
		}
		return "";
	}

	private Widget findTabButton(int tab, int tabCount)
	{
		Widget container = client.getWidget(InterfaceID.Bankmain.TABS);
		if (container == null)
		{
			return null;
		}
		List<Widget> viewTabs = new ArrayList<>();
		Widget all = null;
		Widget newTab = null;
		List<Widget> candidates = new ArrayList<>();
		addAll(candidates, container.getStaticChildren());
		addAll(candidates, container.getDynamicChildren());
		for (Widget w : candidates)
		{
			String[] actions = w.getActions();
			if (actions == null)
			{
				continue;
			}
			for (String a : actions)
			{
				if (a == null)
				{
					continue;
				}
				String s = Text.removeTags(a);
				if (s.equals("View all items"))
				{
					all = w;
				}
				else if (s.startsWith("View tab"))
				{
					viewTabs.add(w);
				}
				else if (s.toLowerCase().contains("new tab"))
				{
					newTab = w;
				}
			}
		}
		if (tab == 0)
		{
			return all;
		}
		viewTabs.sort(Comparator.comparingInt(w -> w.getBounds().x));
		if (tab <= viewTabs.size())
		{
			return viewTabs.get(tab - 1);
		}
		return tab == tabCount + 1 ? newTab : null;
	}

	private static void addAll(List<Widget> out, Widget[] ws)
	{
		if (ws != null)
		{
			for (Widget w : ws)
			{
				if (w != null && !w.isHidden())
				{
					out.add(w);
				}
			}
		}
	}

	private static boolean visible(Widget w, Rectangle view)
	{
		if (w == null || w.isHidden())
		{
			return false;
		}
		Rectangle b = w.getBounds();
		return b.width > 0 && view.contains(b.x + b.width / 2, b.y + b.height / 2);
	}

	private static void highlight(Graphics2D g, Widget w, Color c)
	{
		if (w == null)
		{
			return;
		}
		Rectangle b = w.getBounds();
		g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.min(60, c.getAlpha())));
		g.fill(b);
		g.setColor(c);
		g.setStroke(new BasicStroke(2));
		g.draw(b);
	}

	private static void arrow(Graphics2D g, Rectangle from, Rectangle to, Color c)
	{
		Point a = new Point((int) from.getCenterX(), (int) from.getCenterY());
		Point b = new Point((int) to.getCenterX(), (int) to.getCenterY());
		g.setColor(c);
		g.setStroke(new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 0, new float[]{6, 4}, 0));
		g.drawLine(a.x, a.y, b.x, b.y);
		double angle = Math.atan2(b.y - a.y, b.x - a.x);
		int len = 9;
		int[] xs = {b.x, (int) (b.x - len * Math.cos(angle - 0.5)), (int) (b.x - len * Math.cos(angle + 0.5))};
		int[] ys = {b.y, (int) (b.y - len * Math.sin(angle - 0.5)), (int) (b.y - len * Math.sin(angle + 0.5))};
		g.setStroke(new BasicStroke(1));
		g.fillPolygon(xs, ys, 3);
	}

	private void drawInstruction(Graphics2D g, String text)
	{
		Widget frame = client.getWidget(InterfaceID.Bankmain.UNIVERSE);
		if (frame == null)
		{
			return;
		}
		Rectangle f = frame.getBounds();
		g.setFont(FontManager.getRunescapeSmallFont());
		FontMetrics fm = g.getFontMetrics();
		List<String> lines = wrap(text, fm, Math.max(200, f.width - 16));
		int lineH = fm.getHeight();
		int h = lines.size() * lineH + 8;
		int x = f.x;
		int y = f.y + f.height + 2;
		if (y + h > client.getCanvasHeight())
		{
			y = Math.max(0, f.y - h - 2);
		}
		g.setColor(new Color(0, 0, 0, 190));
		g.fillRect(x, y, f.width, h);
		g.setColor(config.targetColor());
		g.setStroke(new BasicStroke(1));
		g.drawRect(x, y, f.width, h);
		g.setColor(Color.WHITE);
		for (int i = 0; i < lines.size(); i++)
		{
			g.drawString(lines.get(i), x + 8, y + 4 + fm.getAscent() + i * lineH);
		}
	}

	private static List<String> wrap(String text, FontMetrics fm, int width)
	{
		List<String> out = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" "))
		{
			String candidate = line.length() == 0 ? word : line + " " + word;
			if (fm.stringWidth(candidate) > width && line.length() > 0)
			{
				out.add(line.toString());
				line = new StringBuilder(word);
			}
			else
			{
				line = new StringBuilder(candidate);
			}
		}
		if (line.length() > 0)
		{
			out.add(line.toString());
		}
		return out;
	}
}
