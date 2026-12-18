package com.tidytabs.ui;

import com.tidytabs.layout.Classifier.Group;
import com.tidytabs.layout.LayoutProfile;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.EnumMap;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.JPanel;
import javax.swing.UIManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.laf.RuneLiteLAF;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class LayoutEditorTest
{
	/** Saves like the plugin does: normalized, then handed back to the editor. */
	private static class FakeHost implements LayoutEditor.Host
	{
		LayoutProfile saved = LayoutProfile.defaults().normalized();
		LayoutEditor editor;

		@Override
		public LayoutProfile getProfile()
		{
			return saved.copy();
		}

		@Override
		public void saveProfile(LayoutProfile edited)
		{
			saved = edited.normalized();
			if (editor != null)
			{
				editor.setProfile(saved.copy());
			}
		}

		@Override
		public void resetProfile()
		{
			saveProfile(LayoutProfile.defaults());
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

	private static FakeHost editor()
	{
		FakeHost host = new FakeHost();
		host.editor = new LayoutEditor(host);
		return host;
	}

	@Test
	public void dragGroupToAnotherTab()
	{
		FakeHost h = editor();
		LayoutEditor e = h.editor;
		Group g = h.saved.getTabs().get(0).getGroups().get(0).getGroup();
		int from = e.indexOf(0, g);
		// drop right below the header of tab 2, so it becomes the first group there
		e.drop(from, e.indexOf(2, null) + 1);
		assertEquals(2, tabOf(h.saved, g));
		assertEquals(g, h.saved.getTabs().get(1).getGroups().get(0).getGroup());
	}

	@Test
	public void dragGroupWithinTab()
	{
		FakeHost h = editor();
		LayoutEditor e = h.editor;
		Group first = h.saved.getMain().getGroups().get(0).getGroup();
		Group second = h.saved.getMain().getGroups().get(1).getGroup();
		// drop the first group below the second
		e.drop(e.indexOf(0, first), e.indexOf(0, second) + 1);
		assertEquals(second, h.saved.getMain().getGroups().get(0).getGroup());
		assertEquals(first, h.saved.getMain().getGroups().get(1).getGroup());
	}

	@Test
	public void dragGroupToNotOrganisedAndBack()
	{
		FakeHost h = editor();
		LayoutEditor e = h.editor;
		Group g = h.saved.getTabs().get(2).getGroups().get(0).getGroup();
		int notOrganised = h.saved.getTabs().size() + 1;
		e.drop(e.indexOf(3, g), e.indexOf(notOrganised, null) + 1);
		assertTrue(h.saved.getUnmanaged().contains(g));
		assertEquals(-1, tabOf(h.saved, g));
		e.drop(e.indexOf(0, g), e.indexOf(1, null) + 1);
		assertEquals(1, tabOf(h.saved, g));
	}

	@Test
	public void dragTabs()
	{
		FakeHost h = editor();
		LayoutEditor e = h.editor;
		String one = h.saved.getTabs().get(0).getName();
		String three = h.saved.getTabs().get(2).getName();
		// tab 1 dropped at the end of tab 3's groups -> after tab 3
		e.drop(e.indexOf(1, null), e.indexOf(4, null));
		assertEquals(one, h.saved.getTabs().get(2).getName());
		assertEquals(three, h.saved.getTabs().get(1).getName());
		// and dropped inside the main tab's part -> first again
		e.drop(e.indexOf(3, null), 1);
		assertEquals(one, h.saved.getTabs().get(0).getName());
	}

	/** Renders the editor at the side panel's width: {@code EDITOR_PNG=out.png ./gradlew test --tests '*LayoutEditorTest*'}. */
	@Test
	public void render() throws Exception
	{
		String out = System.getenv("EDITOR_PNG");
		org.junit.Assume.assumeNotNull(out);
		UIManager.setLookAndFeel(new RuneLiteLAF());
		FakeHost h = editor();
		Map<Group, Integer> sizes = new EnumMap<>(Group.class);
		int n = 3;
		for (Group g : Group.values())
		{
			sizes.put(g, (n = n * 7 % 31) > 4 ? n : 0);
		}
		h.editor.setGroupSizes(sizes);
		// the side panel: PANEL_WIDTH wide, the plugin's 10 px border on each side
		JPanel panel = new JPanel(new java.awt.BorderLayout());
		panel.setBorder(new javax.swing.border.EmptyBorder(10, 10, 10, 10));
		panel.add(h.editor);
		Dimension pref = panel.getPreferredSize();
		panel.setSize(PluginPanel.PANEL_WIDTH, pref.height);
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

	private static void layout(java.awt.Container c)
	{
		c.doLayout();
		for (java.awt.Component child : c.getComponents())
		{
			if (child instanceof java.awt.Container)
			{
				layout((java.awt.Container) child);
			}
		}
	}

	private static int tabOf(LayoutProfile p, Group g)
	{
		if (p.getMain().contains(g))
		{
			return 0;
		}
		for (int i = 0; i < p.getTabs().size(); i++)
		{
			if (p.getTabs().get(i).contains(g))
			{
				return i + 1;
			}
		}
		return -1;
	}
}
