package com.tidytabs.ui;

import com.tidytabs.layout.Section;
import com.tidytabs.layout.TabLayout;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntFunction;
import javax.swing.JComponent;
import net.runelite.client.ui.ColorScheme;

/**
 * Draws a planned tab as an 8 wide grid of item icons, coloured by section, fillers greyed out. Slots the bank
 * already holds the right item in are dimmed, so what is left to do stands out.
 */
class TabPreview extends JComponent
{
	private static final int COLS = 8;
	private static final int CELL = 25;

	private static final Color DIM = new Color(30, 30, 30, 170);

	private final ItemIcons icons;
	private final IntFunction<String> names;
	private final IntFunction<String> reasons;
	private final IntFunction<String> debug;
	private final Map<Integer, Image> images = new HashMap<>();
	private TabLayout layout;
	/** Per slot: already in place; null when the bank isn't known. */
	private boolean[] inPlace;

	TabPreview(ItemIcons icons, IntFunction<String> names, IntFunction<String> reasons, IntFunction<String> debug)
	{
		this.debug = debug;
		this.icons = icons;
		this.names = names;
		this.reasons = reasons;
		setToolTipText("");
	}

	void setTab(TabLayout layout, boolean[] inPlace)
	{
		this.layout = layout;
		this.inPlace = inPlace;
		revalidate();
		repaint();
	}

	@Override
	public Dimension getMinimumSize()
	{
		return getPreferredSize();
	}

	@Override
	public Dimension getPreferredSize()
	{
		int rows = layout == null ? 1 : Math.max(1, (layout.getCells().size() + COLS - 1) / COLS);
		return new Dimension(COLS * CELL + 1, rows * CELL + 1);
	}

	private Image image(int id)
	{
		return images.computeIfAbsent(id, i -> icons.get(i, this::repaint));
	}

	private boolean placed(int i)
	{
		return inPlace != null && i < inPlace.length && inPlace[i];
	}

	@Override
	protected void paintComponent(Graphics graphics)
	{
		Graphics2D g = (Graphics2D) graphics;
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.setColor(ColorScheme.DARKER_GRAY_COLOR);
		g.fillRect(0, 0, getWidth(), getHeight());
		if (layout == null)
		{
			return;
		}
		for (int i = 0; i < layout.getCells().size(); i++)
		{
			int x = (i % COLS) * CELL;
			int y = (i / COLS) * CELL;
			int sec = layout.getCellSections().get(i);
			Color col = sec >= 0 ? new Color(layout.getSections().get(sec).getRgb()) : ColorScheme.MEDIUM_GRAY_COLOR;
			int id = layout.getCells().get(i);
			if (id == TabLayout.FILLER)
			{
				g.setColor(new Color(col.getRed(), col.getGreen(), col.getBlue(), 35));
				g.fillRect(x + 1, y + 1, CELL - 2, CELL - 2);
				if (placed(i))
				{
					g.setColor(DIM);
					g.fillRect(x + 1, y + 1, CELL - 2, CELL - 2);
				}
				continue;
			}
			g.setColor(ColorScheme.DARK_GRAY_COLOR);
			g.fillRect(x + 1, y + 1, CELL - 2, CELL - 2);
			g.drawImage(image(id), x + 1, y + 2, CELL - 2, (CELL - 2) * 32 / 36, null);
			g.setColor(col);
			g.setStroke(new BasicStroke(1.5f));
			g.drawRect(x + 1, y + 1, CELL - 2, CELL - 2);
			if (placed(i))
			{
				g.setColor(DIM);
				g.fillRect(x, y, CELL + 1, CELL + 1);
			}
		}
	}

	@Override
	public String getToolTipText(MouseEvent e)
	{
		if (layout == null)
		{
			return null;
		}
		int i = (e.getY() / CELL) * COLS + e.getX() / CELL;
		if (e.getX() >= COLS * CELL || i < 0 || i >= layout.getCells().size())
		{
			return null;
		}
		int sec = layout.getCellSections().get(i);
		String section = sec >= 0 ? layout.getSections().get(sec).getName() : "";
		int id = layout.getCells().get(i);
		if (id == TabLayout.FILLER)
		{
			return "Bank filler" + (section.isEmpty() ? "" : " (" + section + ")") + (placed(i) ? ", in place" : "");
		}
		String why = reasons.apply(id);
		String details = debug.apply(id);
		StringBuilder dbg = new StringBuilder();
		if (details != null)
		{
			for (String line : details.split("\n"))
			{
				dbg.append("<br>").append(escape(line));
			}
		}
		return "<html><body style='width:320px'><b>" + escape(names.apply(id)) + "</b>"
			+ (section.isEmpty() ? "" : "<br>" + escape(section))
			+ (placed(i) ? "<br><font color='#00a046'>In place</font>" : "")
			+ (why == null ? "" : "<br><i>" + escape(why) + "</i>")
			+ (dbg.length() == 0 ? "" : "<br><font color='#a0a0a0'>" + dbg.substring(4) + "</font>")
			+ "</body></html>";
	}

	private static String escape(String s)
	{
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	/** Small legend entries for the sections in this tab. */
	Map<String, Color> legend()
	{
		Map<String, Color> out = new java.util.LinkedHashMap<>();
		if (layout != null)
		{
			for (Section s : layout.getSections())
			{
				if (layout.getCellSections().contains(layout.getSections().indexOf(s)))
				{
					out.putIfAbsent(s.getName().replace(" (situational)", ""), new Color(s.getRgb()));
				}
			}
		}
		return out;
	}
}
