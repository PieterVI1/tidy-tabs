package com.tidytabs.ui;

import com.tidytabs.layout.TabLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import javax.swing.JComponent;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/**
 * The planned tabs as a row of buttons, like the bank's own tab bar: each shows the first item of its tab,
 * its number, and a thin bar with how much of it is already in place.
 */
class TabBar extends JComponent
{
	private static final int HEIGHT = 30;
	private static final int MAX_SLOT = 32;
	private static final Color DONE = new Color(0, 160, 70);

	private final ItemIcons icons;
	private final IntConsumer onSelect;
	private final Map<Integer, Image> images = new HashMap<>();
	private List<TabLayout> tabs = Collections.emptyList();
	private Map<Integer, boolean[]> inPlace = Collections.emptyMap();
	private int selected = -1;

	TabBar(ItemIcons icons, IntConsumer onSelect)
	{
		this.icons = icons;
		this.onSelect = onSelect;
		setToolTipText("");
		setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				int i = indexAt(e.getX());
				if (i >= 0)
				{
					select(tabs.get(i).getTab());
					onSelect.accept(selected);
				}
			}
		});
	}

	/** Tabs in bank order (main tab first); keeps the selected tab when it still exists. */
	void setTabs(List<TabLayout> planned, Map<Integer, boolean[]> inPlace)
	{
		tabs = new ArrayList<>(planned);
		tabs.sort((a, b) -> Integer.compare(a.getTab(), b.getTab()));
		this.inPlace = inPlace == null ? Collections.emptyMap() : inPlace;
		if (tab(selected) == null)
		{
			selected = tabs.isEmpty() ? -1 : tabs.get(0).getTab();
		}
		repaint();
	}

	void select(int tab)
	{
		if (tab(tab) != null)
		{
			selected = tab;
			repaint();
		}
	}

	/** The selected tab number, -1 without tabs. */
	int selected()
	{
		return selected;
	}

	TabLayout selectedTab()
	{
		return tab(selected);
	}

	private TabLayout tab(int number)
	{
		for (TabLayout t : tabs)
		{
			if (t.getTab() == number)
			{
				return t;
			}
		}
		return null;
	}

	@Override
	public Dimension getMinimumSize()
	{
		return getPreferredSize();
	}

	@Override
	public Dimension getPreferredSize()
	{
		return new Dimension(10, HEIGHT);
	}

	@Override
	public Dimension getMaximumSize()
	{
		return new Dimension(Integer.MAX_VALUE, HEIGHT);
	}

	private int slotWidth()
	{
		return tabs.isEmpty() ? MAX_SLOT : Math.min(MAX_SLOT, getWidth() / tabs.size());
	}

	private int indexAt(int x)
	{
		int i = x / Math.max(1, slotWidth());
		return i >= 0 && i < tabs.size() ? i : -1;
	}

	/** Planned slots of a tab that already hold the right item, or -1 when unknown. */
	int placed(TabLayout t)
	{
		boolean[] done = inPlace.get(t.getTab());
		if (done == null)
		{
			return -1;
		}
		int n = 0;
		for (boolean b : done)
		{
			n += b ? 1 : 0;
		}
		return n;
	}

	@Override
	protected void paintComponent(Graphics graphics)
	{
		Graphics2D g = (Graphics2D) graphics;
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.setFont(FontManager.getRunescapeSmallFont());
		int w = slotWidth();
		for (int i = 0; i < tabs.size(); i++)
		{
			TabLayout t = tabs.get(i);
			int x = i * w;
			boolean sel = t.getTab() == selected;
			g.setColor(sel ? ColorScheme.MEDIUM_GRAY_COLOR : ColorScheme.DARKER_GRAY_COLOR);
			g.fillRect(x + 1, 0, w - 2, HEIGHT);
			int id = firstItem(t);
			if (id >= 0)
			{
				Image img = images.computeIfAbsent(id, k -> icons.get(k, this::repaint));
				int iw = Math.min(w - 4, 27);
				int ih = iw * 32 / 36;
				if (img != null)
				{
					g.drawImage(img, x + (w - iw) / 2, (HEIGHT - 3 - ih) / 2, iw, ih, null);
				}
			}
			if (t.getTab() > 0)
			{
				String n = String.valueOf(t.getTab());
				g.setColor(Color.BLACK);
				g.drawString(n, x + 3, 10);
				g.setColor(sel ? ColorScheme.BRAND_ORANGE : Color.WHITE);
				g.drawString(n, x + 2, 9);
			}
			int placed = placed(t);
			if (placed >= 0 && !t.getCells().isEmpty())
			{
				int full = w - 4;
				int len = full * placed / t.getCells().size();
				g.setColor(ColorScheme.DARK_GRAY_COLOR);
				g.fillRect(x + 2, HEIGHT - 3, full, 2);
				g.setColor(DONE);
				g.fillRect(x + 2, HEIGHT - 3, len, 2);
			}
			if (sel)
			{
				g.setColor(ColorScheme.BRAND_ORANGE);
				g.drawRect(x + 1, 0, w - 3, HEIGHT - 1);
			}
		}
	}

	private static int firstItem(TabLayout t)
	{
		for (int id : t.getCells())
		{
			if (id != TabLayout.FILLER)
			{
				return id;
			}
		}
		return -1;
	}

	@Override
	public String getToolTipText(MouseEvent e)
	{
		int i = indexAt(e.getX());
		if (i < 0)
		{
			return null;
		}
		TabLayout t = tabs.get(i);
		int placed = placed(t);
		return label(t) + (placed < 0 ? "" : ": " + placed + " of " + t.getCells().size() + " slots in place");
	}

	static String label(TabLayout t)
	{
		return t.getTab() == 0 ? t.getTitle() : "Tab " + t.getTab() + ": " + t.getTitle();
	}
}
