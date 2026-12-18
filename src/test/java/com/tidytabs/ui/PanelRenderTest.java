package com.tidytabs.ui;

import com.google.gson.Gson;
import com.tidytabs.RealBankTest;
import com.tidytabs.data.ItemDatabase;
import com.tidytabs.guide.BankSnapshot;
import com.tidytabs.guide.GuideStep;
import com.tidytabs.guide.MoveGuide;
import com.tidytabs.layout.FillerMode;
import com.tidytabs.layout.LayoutEngine;
import com.tidytabs.layout.LayoutProfile;
import com.tidytabs.layout.LayoutSettings;
import com.tidytabs.layout.TabLayout;
import java.awt.Color;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.UIManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.laf.RuneLiteLAF;
import org.junit.Test;

/**
 * Renders the side panel at its real width with a bank dump:
 * {@code PANEL_PNG=out.png ./gradlew test --tests '*PanelRenderTest*'} (uses bankdumps/iron.tsv; item icons are
 * coloured squares).
 */
public class PanelRenderTest
{
	private int guideTab = MoveGuide.ALL_TABS;

	@Test
	public void render() throws Exception
	{
		String out = System.getenv("PANEL_PNG");
		org.junit.Assume.assumeNotNull(out);
		File dump = new File("bankdumps/iron.tsv");
		org.junit.Assume.assumeTrue(dump.exists());
		UIManager.setLookAndFeel(new RuneLiteLAF());

		ItemDatabase db = ItemDatabase.load(new Gson());
		RealBankTest.Dump d = RealBankTest.load(dump, db);
		BankSnapshot snap = new BankSnapshot(d.ids.stream().mapToInt(Integer::intValue).toArray(), d.tabSizes);
		LayoutEngine.Plan plan = LayoutEngine.plan(d.facts, LayoutSettings.builder().recipes(db.getRecipes())
			.mainAccount(d.main).fillerMode(FillerMode.BALANCED).build());
		Map<Integer, boolean[]> inPlace = new HashMap<>();
		for (TabLayout t : plan.getTabs())
		{
			inPlace.put(t.getTab(), MoveGuide.inPlace(snap, t, net.runelite.api.gameval.ItemID.BANK_FILLER));
		}
		GuideStep step = MoveGuide.next(snap, plan, net.runelite.api.gameval.ItemID.BANK_FILLER, true, true, 0, MoveGuide.ALL_TABS, 0);

		Map<Integer, String> names = new HashMap<>();
		d.facts.forEach(f -> names.putIfAbsent(f.getId(), f.getName()));
		TidyTabsPanel panel = new TidyTabsPanel(new FakeHost(names), (id, onLoaded) ->
		{
			BufferedImage img = new BufferedImage(36, 32, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = img.createGraphics();
			g.setColor(Color.getHSBColor((id * 0.618f) % 1, 0.5f, 0.8f));
			g.fillOval(6, 4, 24, 24);
			g.dispose();
			return img;
		}, () -> false);
		guideTab = 4;
		panel.update(plan, step, MoveGuide.countMisplaced(snap, plan, net.runelite.api.gameval.ItemID.BANK_FILLER), true, inPlace,
			"Balanced layout: 120 fillers.", true);

		panel.setSize(PluginPanel.PANEL_WIDTH, 2000);
		layout(panel);
		panel.setSize(PluginPanel.PANEL_WIDTH, panel.getPreferredSize().height);
		layout(panel);
		BufferedImage img = new BufferedImage(panel.getWidth() * 2, panel.getHeight() * 2, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.scale(2, 2);
		panel.printAll(g);
		g.dispose();
		ImageIO.write(img, "png", new File(out));
	}

	private static void layout(Container c)
	{
		c.doLayout();
		for (java.awt.Component child : c.getComponents())
		{
			if (child instanceof Container)
			{
				layout((Container) child);
			}
		}
	}

	private class FakeHost implements TidyTabsPanel.Host
	{
		private final Map<Integer, String> names;

		FakeHost(Map<Integer, String> names)
		{
			this.names = names;
		}

		@Override
		public void analyze()
		{
		}

		@Override
		public boolean isGuideActive()
		{
			return true;
		}

		@Override
		public void setGuideActive(boolean active)
		{
		}

		@Override
		public int getGuideTab()
		{
			return guideTab;
		}

		@Override
		public void setGuideTab(int tab)
		{
			guideTab = tab;
		}

		@Override
		public void copyDebugDump()
		{
		}

		@Override
		public String nameOf(int bankId)
		{
			return names.getOrDefault(bankId, "item " + bankId);
		}

		@Override
		public LayoutProfile getProfile()
		{
			return LayoutProfile.defaults().normalized();
		}

		@Override
		public void saveProfile(LayoutProfile edited)
		{
		}

		@Override
		public void resetProfile()
		{
		}

		@Override
		public String profileJson()
		{
			return "";
		}

		@Override
		public LayoutProfile parseProfile(String text)
		{
			return null;
		}
	}
}
