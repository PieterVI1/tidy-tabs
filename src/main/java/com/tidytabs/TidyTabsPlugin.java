package com.tidytabs;

import com.tidytabs.data.ItemDatabase;
import com.tidytabs.guide.BankSnapshot;
import com.tidytabs.guide.GuideStep;
import com.tidytabs.guide.MoveGuide;
import com.tidytabs.layout.FillerMode;
import com.tidytabs.layout.LayoutEngine;
import com.tidytabs.layout.LayoutProfile;
import com.tidytabs.layout.LayoutSettings;
import com.tidytabs.model.CombatStyle;
import com.tidytabs.model.ItemFacts;
import com.tidytabs.model.Slot;
import com.tidytabs.model.TabKind;
import com.tidytabs.ui.TidyTabsPanel;
import com.tidytabs.ui.GuideOverlay;
import com.google.gson.Gson;
import com.google.inject.Provides;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.events.WidgetClosed;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.ImageUtil;

@Slf4j
@PluginDescriptor(
	name = "Tidy Tabs",
	description = "Plans tidy bank tabs and walks you through every drag, bank fillers included",
	tags = {"bank", "organizer", "organiser", "layout", "tabs", "filler", "gear", "sort", "tidy"}
)
public class TidyTabsPlugin extends Plugin implements TidyTabsPanel.Host
{
	static final int FILLER = ItemID.BANK_FILLER;

	private static final int[] TAB_VARBITS = {
		VarbitID.BANK_TAB_1, VarbitID.BANK_TAB_2, VarbitID.BANK_TAB_3, VarbitID.BANK_TAB_4, VarbitID.BANK_TAB_5,
		VarbitID.BANK_TAB_6, VarbitID.BANK_TAB_7, VarbitID.BANK_TAB_8, VarbitID.BANK_TAB_9,
	};

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private TidyTabsConfig config;

	@Inject
	private ItemManager itemManager;

	@Inject
	private Gson gson;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private GuideOverlay overlay;

	@Inject
	private RuntimeFacts runtimeFacts;

	@Inject
	private ConfigManager configManager;

	/** Slot order default from before 0.2; RuneLite stores defaults, so move users off it. */
	private static final String OLD_SLOT_ORDER = "HEAD,CAPE,NECK,AMMO,WEAPON,SHIELD,BODY,LEGS,HANDS,FEET,RING";

	/** Old per-kind tab number settings, replaced by the layout profile in config version 4. */
	private static final Map<String, TabKind> OLD_TAB_KEYS = new java.util.LinkedHashMap<>();

	static
	{
		OLD_TAB_KEYS.put("gearTab", TabKind.GEAR);
		OLD_TAB_KEYS.put("suppliesTab", TabKind.SUPPLIES);
		OLD_TAB_KEYS.put("teleportsTab", TabKind.TELEPORTS);
		OLD_TAB_KEYS.put("skillingTab", TabKind.SKILLING);
		OLD_TAB_KEYS.put("resourcesTab", TabKind.RESOURCES);
		OLD_TAB_KEYS.put("herbloreTab", TabKind.HERBLORE);
		OLD_TAB_KEYS.put("cosmeticsTab", TabKind.COSMETICS);
		OLD_TAB_KEYS.put("lootTab", TabKind.LOOT);
	}

	private TidyTabsPanel panel;
	private NavigationButton navButton;
	/** Normalised profile from the config; replaced whole, never changed in place. */
	private volatile LayoutProfile profile = LayoutProfile.defaults();
	private ItemDatabase db;

	@Getter
	private volatile LayoutEngine.Plan plan;
	@Getter
	private volatile BankSnapshot snapshot;
	@Getter
	private volatile GuideStep step;
	@Getter
	private volatile int misplaced;
	@Getter
	private volatile boolean guideActive;
	/** Planned tab the guide works on, or {@link MoveGuide#ALL_TABS}. */
	@Getter
	private volatile int guideTab = MoveGuide.ALL_TABS;
	/** Bank item id -> facts from the last refresh (for names in the panel/overlay). */
	@Getter
	private volatile Map<Integer, ItemFacts> facts = new HashMap<>();
	/** Per planned tab: which slots already hold the planned item (for the panel). */
	private volatile Map<Integer, boolean[]> inPlace = new HashMap<>();

	private boolean refreshQueued;
	/** Lower-case names of finished quests, read when you press Analyze bank. */
	private volatile Set<String> finishedQuests = Collections.emptySet();
	private int bankCapacity = -1;
	private FillerMode usedMode = FillerMode.ALIGNED;
	/**
	 * True after "Analyze bank" was pressed while the bank is open. From then on the plan follows every
	 * bank change (needed for the guide) until the bank closes.
	 */
	@Getter
	private volatile boolean analyzed;

	@Override
	protected void startUp() throws Exception
	{
		migrateConfig();
		loadProfile();
		db = ItemDatabase.load(gson);
		log.debug("Tidy Tabs loaded {} wiki items (data from {})", db.size(), db.getGenerated());

		panel = injector.getInstance(TidyTabsPanel.class);
		BufferedImage icon = ImageUtil.loadImageResource(TidyTabsPlugin.class, "icon.png");
		navButton = NavigationButton.builder()
			.tooltip("Tidy Tabs")
			.icon(icon)
			.priority(7)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);
		overlayManager.add(overlay);
		pushToPanel();
	}

	@Override
	protected void shutDown()
	{
		overlayManager.remove(overlay);
		clientToolbar.removeNavigation(navButton);
		navButton = null;
		panel = null;
		plan = null;
		snapshot = null;
		step = null;
		guideActive = false;
		analyzed = false;
		facts = new HashMap<>();
	}

	private void migrateConfig()
	{
		if (OLD_SLOT_ORDER.equals(configManager.getConfiguration(TidyTabsConfig.GROUP, "slotOrder")))
		{
			configManager.setConfiguration(TidyTabsConfig.GROUP, "slotOrder", LayoutSettings.DEFAULT_SLOT_ORDER);
		}
		// replaced by "potionLayout"
		configManager.unsetConfiguration(TidyTabsConfig.GROUP, "alignPotionDoses");

		// version 2: 5 tabs became main tab + 8 tabs; old tab numbers don't mean the same thing any more
		String stored = configManager.getConfiguration(TidyTabsConfig.GROUP, "configVersion");
		int version = stored == null ? 1 : Integer.parseInt(stored);
		if (version < 2)
		{
			for (String key : new String[]{"utilityTab", "skillingTab", "dropsTab", "miscTab"})
			{
				configManager.unsetConfiguration(TidyTabsConfig.GROUP, key);
			}
		}
		// version 3: the outclassed check got stricter roles; 25% was the old default, 40% the new one
		if (version < 3 && "25".equals(configManager.getConfiguration(TidyTabsConfig.GROUP, "outclassedPercent")))
		{
			configManager.setConfiguration(TidyTabsConfig.GROUP, "outclassedPercent", 40);
		}
		// version 4: tab numbers per kind and "Line up related rows" became the layout profile
		if (version < 4)
		{
			Map<TabKind, Integer> numbers = new EnumMap<>(TabKind.class);
			int n = 0;
			boolean changed = false;
			for (Map.Entry<String, TabKind> e : OLD_TAB_KEYS.entrySet())
			{
				numbers.put(e.getValue(), ++n);
				String v = configManager.getConfiguration(TidyTabsConfig.GROUP, e.getKey());
				if (v != null)
				{
					try
					{
						numbers.put(e.getValue(), Integer.parseInt(v.trim()));
						changed = true;
					}
					catch (NumberFormatException ex)
					{
						log.debug("Ignoring old tab setting {}={}", e.getKey(), v);
					}
				}
				configManager.unsetConfiguration(TidyTabsConfig.GROUP, e.getKey());
			}
			boolean lineUp = !"false".equals(configManager.getConfiguration(TidyTabsConfig.GROUP, "alignTiers"));
			configManager.unsetConfiguration(TidyTabsConfig.GROUP, "alignTiers");
			if (changed || !lineUp)
			{
				saveProfile(LayoutProfile.fromTabNumbers(numbers, lineUp));
			}
			configManager.setConfiguration(TidyTabsConfig.GROUP, "configVersion", "4");
		}
	}

	@Provides
	TidyTabsConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(TidyTabsConfig.class);
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		int id = event.getContainerId();
		if (id == InventoryID.BANK
			|| (id == InventoryID.WORN || id == InventoryID.INV) && client.getWidget(InterfaceID.Bankmain.ITEMS) != null)
		{
			// worn / inventory items decide whether a gear placeholder is something you still own
			queueRefresh();
		}
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged event)
	{
		int id = event.getVarbitId();
		// the open tab too: while items go to their tabs, the guide picks them from the tab you're looking at
		if (id == VarbitID.BANK_INSERTMODE || id == VarbitID.BANK_CURRENTTAB || Arrays.stream(TAB_VARBITS).anyMatch(v -> v == id))
		{
			queueRefresh();
		}
	}

	@Subscribe
	public void onWidgetClosed(WidgetClosed event)
	{
		if (event.getGroupId() == InterfaceID.BANKMAIN)
		{
			// the plan stays visible in the panel, but stops following the bank until the next analysis
			analyzed = false;
			guideActive = false;
			pushToPanel();
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (TidyTabsConfig.GROUP.equals(event.getGroup()))
		{
			if (TidyTabsConfig.PROFILE_KEY.equals(event.getKey()))
			{
				loadProfile();
			}
			queueRefresh();
		}
	}

	public void setGuideActive(boolean active)
	{
		guideActive = active && analyzed;
		queueRefresh();
	}

	/** Guide just this planned tab, or {@link MoveGuide#ALL_TABS}. */
	public void setGuideTab(int tab)
	{
		if (tab != guideTab)
		{
			guideTab = tab;
			queueRefresh();
		}
	}

	/** "Copy bank for debugging": the analysed bank as text on the clipboard (see {@link DebugDump}). */
	public void copyDebugDump()
	{
		clientThread.invokeLater(() ->
		{
			BankSnapshot snap = snapshot;
			TidyTabsPanel p = panel;
			if (snap == null || !analyzed)
			{
				if (p != null)
				{
					SwingUtilities.invokeLater(() -> p.showMessage("Press Analyze bank first (with the bank open)."));
				}
				return;
			}
			String text = DebugDump.write(snap, facts, client.getVarbitValue(VarbitID.BANK_INSERTMODE) == 0,
				bankCapacity, isMainAccount(), houseStorageLevel());
			int slots = snap.size();
			SwingUtilities.invokeLater(() ->
			{
				java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
					.setContents(new java.awt.datatransfer.StringSelection(text), null);
				if (p != null)
				{
					p.showMessage("Copied " + slots + " bank slots to the clipboard. Paste them to the developer.");
				}
			});
		});
	}

	/** "Analyze bank" button: plan from the open bank and keep following it while it stays open. */
	public void analyze()
	{
		clientThread.invokeLater(() ->
		{
			if (client.getWidget(InterfaceID.Bankmain.ITEMS) == null)
			{
				analyzed = false;
				if (panel != null)
				{
					TidyTabsPanel p = panel;
					SwingUtilities.invokeLater(() -> p.showMessage("Open your bank first, then press Analyze bank."));
				}
				return;
			}
			analyzed = true;
			finishedQuests = readFinishedQuests();
			queueRefresh();
		});
	}

	/** Lower-case names of the quests (and miniquests) you've finished. Client thread only: it runs a script per quest. */
	private Set<String> readFinishedQuests()
	{
		Set<String> done = new HashSet<>();
		for (Quest q : Quest.values())
		{
			if (q.getState(client) == QuestState.FINISHED)
			{
				done.add(q.getName().toLowerCase(Locale.ROOT));
			}
		}
		log.debug("{} finished quests", done.size());
		return done;
	}

	/** Re-plan from the bank as it was last seen (call from any thread). */
	public void queueRefresh()
	{
		clientThread.invokeLater(() ->
		{
			if (refreshQueued)
			{
				return;
			}
			refreshQueued = true;
			// run after the remaining events of this frame so tab varbits and the container agree
			clientThread.invokeLater(this::refresh);
		});
	}

	private void refresh()
	{
		refreshQueued = false;
		if (db == null || !analyzed)
		{
			pushToPanel();
			return;
		}
		ItemContainer bank = client.getItemContainer(InventoryID.BANK);
		if (bank == null)
		{
			pushToPanel();
			return;
		}

		Set<Integer> carried = carriedItems();
		Item[] items = bank.getItems();
		int[] ids = new int[items.length];
		List<ItemFacts> bankFacts = new ArrayList<>();
		Map<Integer, ItemFacts> byId = new HashMap<>();
		for (int i = 0; i < items.length; i++)
		{
			ids[i] = items[i].getId();
			if (ids[i] <= 0)
			{
				continue;
			}
			ItemFacts f = runtimeFacts.build(db, ids[i], items[i].getQuantity());
			if (f.isPlaceholder() && !carried.contains(f.getCanonicalId()))
			{
				f = f.toBuilder().owned(false).build();
			}
			bankFacts.add(f);
			byId.putIfAbsent(ids[i], f);
		}
		int[] tabSizes = new int[BankSnapshot.MAX_TABS];
		for (int t = 0; t < TAB_VARBITS.length; t++)
		{
			tabSizes[t] = client.getVarbitValue(TAB_VARBITS[t]);
		}

		BankSnapshot snap = new BankSnapshot(ids, tabSizes);
		int capacity = readCapacity();
		if (capacity > 0)
		{
			bankCapacity = capacity;
		}
		LayoutEngine.Plan newPlan = choosePlan(bankFacts, snap);
		boolean swapMode = client.getVarbitValue(VarbitID.BANK_INSERTMODE) == 0;

		facts = byId;
		snapshot = snap;
		plan = newPlan;
		int onlyTab = newPlan.tab(guideTab) != null ? guideTab : MoveGuide.ALL_TABS;
		step = MoveGuide.next(snap, newPlan, FILLER, swapMode, true,
			config.insertMoves() ? MoveGuide.INSERT_SWITCH_GAIN : 0, onlyTab, client.getVarbitValue(VarbitID.BANK_CURRENTTAB));
		misplaced = MoveGuide.countMisplaced(snap, newPlan, FILLER);
		Map<Integer, boolean[]> placed = new HashMap<>();
		for (com.tidytabs.layout.TabLayout t : newPlan.getTabs())
		{
			placed.put(t.getTab(), MoveGuide.inPlace(snap, t, FILLER));
		}
		inPlace = placed;

		if (step.getType() == GuideStep.Type.DONE && guideActive)
		{
			guideActive = false;
			String what = onlyTab == MoveGuide.ALL_TABS ? "your bank matches the plan."
				: (onlyTab == 0 ? "the main tab" : "tab " + onlyTab) + " matches the plan.";
			client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "Tidy Tabs: " + what, null);
		}
		pushToPanel();
	}

	/** Real item ids you're wearing or carrying (so their bank placeholders still count as owned). */
	private Set<Integer> carriedItems()
	{
		Set<Integer> out = new HashSet<>();
		for (int container : new int[]{InventoryID.WORN, InventoryID.INV})
		{
			ItemContainer c = client.getItemContainer(container);
			if (c == null)
			{
				continue;
			}
			for (Item it : c.getItems())
			{
				if (it.getId() > 0)
				{
					out.add(itemManager.canonicalize(it.getId()));
				}
			}
		}
		return out;
	}

	/**
	 * Plans with the configured filler mode, or for AUTO the tidiest mode whose extra fillers
	 * fit in the free bank space.
	 */
	private LayoutEngine.Plan choosePlan(List<ItemFacts> bankFacts, BankSnapshot snap)
	{
		LayoutSettings base = settings();
		TidyTabsConfig.FillerUse use = config.fillerUse();
		if (use != TidyTabsConfig.FillerUse.AUTO)
		{
			usedMode = FillerMode.valueOf(use.name());
			return LayoutEngine.plan(bankFacts, base.toBuilder().fillerMode(usedMode).build());
		}
		int have = snap.count(FILLER);
		LayoutEngine.Plan plan = null;
		for (FillerMode mode : FillerMode.values())
		{
			usedMode = mode;
			plan = LayoutEngine.plan(bankFacts, base.toBuilder().fillerMode(mode).build());
			int extra = plannedFillers(plan) - have;
			if (bankCapacity <= 0 ? mode == FillerMode.BALANCED : snap.size() + extra <= bankCapacity)
			{
				break;
			}
		}
		return plan;
	}

	private static int plannedFillers(LayoutEngine.Plan plan)
	{
		int n = 0;
		for (com.tidytabs.layout.TabLayout t : plan.getTabs())
		{
			n += t.fillerCount();
		}
		return n;
	}

	/** Bank capacity as shown at the bottom of the bank ("used / capacity"), -1 when unknown. */
	private int readCapacity()
	{
		Widget w = client.getWidget(InterfaceID.Bankmain.CAPACITY);
		if (w == null || w.getText() == null)
		{
			return -1;
		}
		String digits = w.getText().replaceAll("[^0-9]", "");
		try
		{
			return digits.isEmpty() ? -1 : Integer.parseInt(digits);
		}
		catch (NumberFormatException e)
		{
			return -1;
		}
	}

	/** One line for the panel about bank space. */
	private String spaceInfo()
	{
		LayoutEngine.Plan pl = plan;
		BankSnapshot snap = snapshot;
		if (pl == null || snap == null)
		{
			return "";
		}
		int extra = Math.max(0, plannedFillers(pl) - snap.count(FILLER));
		String mode = usedMode.name().charAt(0) + usedMode.name().substring(1).toLowerCase(Locale.ROOT);
		String s = mode + " layout: " + plannedFillers(pl) + " fillers";
		if (bankCapacity > 0)
		{
			int free = bankCapacity - snap.size();
			s += ", " + extra + " more needed, " + free + " free slots";
			if (extra > free)
			{
				s += " (does not fit!)";
			}
		}
		return s + ".";
	}

	private void pushToPanel()
	{
		TidyTabsPanel p = panel;
		if (p == null)
		{
			return;
		}
		LayoutEngine.Plan pl = plan;
		GuideStep st = step;
		int mis = misplaced;
		boolean active = guideActive;
		boolean live = analyzed;
		Map<Integer, boolean[]> placed = inPlace;
		String space = spaceInfo();
		SwingUtilities.invokeLater(() -> p.update(pl, st, mis, active, placed, space, live));
	}

	public String nameOf(int bankId)
	{
		if (bankId == FILLER)
		{
			return "Bank filler";
		}
		ItemFacts f = facts.get(bankId);
		return f != null ? f.getName() : "item " + bankId;
	}

	private void loadProfile()
	{
		String json = configManager.getConfiguration(TidyTabsConfig.GROUP, TidyTabsConfig.PROFILE_KEY);
		LayoutProfile loaded = null;
		if (json != null && !json.trim().isEmpty())
		{
			try
			{
				loaded = gson.fromJson(json, LayoutProfile.class);
			}
			catch (RuntimeException e)
			{
				log.debug("Unreadable layout profile, using the default", e);
			}
		}
		profile = (loaded == null ? LayoutProfile.defaults() : loaded).normalized();
		TidyTabsPanel p = panel;
		if (p != null)
		{
			LayoutProfile copy = profile.copy();
			SwingUtilities.invokeLater(() -> p.showProfile(copy));
		}
	}

	/** A copy of the current layout profile, free to edit. */
	public LayoutProfile getProfile()
	{
		return profile.copy();
	}

	/** Saves an edited profile; the plan follows through the config change. */
	public void saveProfile(LayoutProfile edited)
	{
		configManager.setConfiguration(TidyTabsConfig.GROUP, TidyTabsConfig.PROFILE_KEY, gson.toJson(edited.normalized()));
	}

	/** Back to the built-in layout. */
	public void resetProfile()
	{
		configManager.unsetConfiguration(TidyTabsConfig.GROUP, TidyTabsConfig.PROFILE_KEY);
	}

	/** The profile as JSON, for sharing. */
	public String profileJson()
	{
		return gson.newBuilder().setPrettyPrinting().create().toJson(profile);
	}

	/** Reads a shared profile; null when the text isn't one. */
	public LayoutProfile parseProfile(String json)
	{
		try
		{
			LayoutProfile p = gson.fromJson(json, LayoutProfile.class);
			return p == null || p.getMain() == null && p.getTabs().isEmpty() ? null : p.normalized();
		}
		catch (RuntimeException e)
		{
			log.debug("Not a layout profile", e);
			return null;
		}
	}

	LayoutSettings settings()
	{
		List<CombatStyle> order = new ArrayList<>();
		for (String s : config.styleOrder().name().split("_"))
		{
			order.add(CombatStyle.valueOf(s));
		}

		long nature = itemManager.getItemPrice(ItemID.NATURERUNE);
		return LayoutSettings.builder()
			.profile(profile)
			.firstTab(config.firstTab())
			.manageMainTab(config.manageMainTab())
			.styleOrder(order)
			.slotOrder(Slot.parseOrder(config.slotOrder()))
			.alignGearSlots(config.alignGearSlots())
			.preferredItems(names(config.preferredItems()))
			.demotedItems(names(config.demotedItems()))
			.outclassedPercent(config.outclassedPercent())
			.slayerInGearTab(config.slayerInGearTab())
			.mainAccount(isMainAccount())
			.houseStorageLevel(houseStorageLevel())
			.placeholdersCanBeBest(config.placeholdersCanBeBest())
			.groupsOnNewRow(config.groupsOnNewRow())
			.potionLayout(config.potionLayout())
			.skillColumns(config.skillColumns())
			.recipes(db.getRecipes())
			.trashThreshold(config.trashThreshold())
			.natureRunePrice(nature > 0 ? nature : 100)
			.finishedQuests(finishedQuests)
			.build();
	}

	/** Client thread: main account unless the setting or the game says ironman. */
	private boolean isMainAccount()
	{
		switch (config.accountType())
		{
			case MAIN:
				return true;
			case IRONMAN:
				return false;
			default:
				return client.getVarbitValue(VarbitID.IRONMAN) == 0;
		}
	}

	/** Client thread: your Construction level when house storage hints apply to this account, else 0. */
	private int houseStorageLevel()
	{
		switch (config.houseStorageHints())
		{
			case NEVER:
				return 0;
			case IRONMAN:
				if (isMainAccount())
				{
					return 0;
				}
				break;
			default:
				break;
		}
		return client.getRealSkillLevel(Skill.CONSTRUCTION);
	}

	private static Set<String> names(String csv)
	{
		Set<String> out = new HashSet<>();
		for (String s : csv.split(","))
		{
			String t = s.trim().toLowerCase(Locale.ROOT);
			if (!t.isEmpty())
			{
				out.add(t);
			}
		}
		return out;
	}
}
