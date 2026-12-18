package com.tidytabs.ui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.util.Collections;
import java.util.Map;
import javax.swing.JComponent;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;

/** The sections of the shown tab as small coloured chips that wrap onto as many lines as needed. */
class Legend extends JComponent
{
	private static final int WIDTH = PluginPanel.PANEL_WIDTH - 20;
	private static final int SWATCH = 7;
	private static final int GAP = 10;
	private static final int LINE = 14;

	private Map<String, Color> entries = Collections.emptyMap();

	void setEntries(Map<String, Color> entries)
	{
		this.entries = entries;
		revalidate();
		repaint();
	}

	private Font font()
	{
		return FontManager.getRunescapeSmallFont();
	}

	/** Lays the chips out; draws them when g isn't null. Returns the number of lines. */
	private int layout(Graphics g, int width)
	{
		FontMetrics fm = getFontMetrics(font());
		int x = 0;
		int line = 0;
		for (Map.Entry<String, Color> e : entries.entrySet())
		{
			int w = SWATCH + 4 + fm.stringWidth(e.getKey());
			if (x > 0 && x + w > width)
			{
				x = 0;
				line++;
			}
			if (g != null)
			{
				int y = line * LINE;
				g.setColor(e.getValue());
				g.fillRect(x, y + 3, SWATCH, SWATCH);
				g.setColor(Color.WHITE);
				g.drawString(e.getKey(), x + SWATCH + 4, y + 10);
			}
			x += w + GAP;
		}
		return entries.isEmpty() ? 0 : line + 1;
	}

	@Override
	public Dimension getMinimumSize()
	{
		return getPreferredSize();
	}

	@Override
	public Dimension getPreferredSize()
	{
		return new Dimension(WIDTH, layout(null, WIDTH) * LINE);
	}

	@Override
	protected void paintComponent(Graphics g)
	{
		g.setFont(font());
		layout(g, getWidth() > 0 ? getWidth() : WIDTH);
	}
}
