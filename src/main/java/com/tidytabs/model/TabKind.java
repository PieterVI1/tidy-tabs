package com.tidytabs.model;

/** The kinds of tab the planner knows how to lay out, in default order. */
public enum TabKind
{
	/** The untabbed "main" area: coins first, other currencies, graceful, clues. */
	MAIN("Main tab"),
	GEAR("Gear"),
	SUPPLIES("Supplies"),
	TELEPORTS("Teleports"),
	SKILLING("Skilling"),
	RESOURCES("Resources"),
	HERBLORE("Herblore & farming"),
	COSMETICS("Capes & cosmetics"),
	LOOT("Loot & misc");

	private final String label;

	TabKind(String label)
	{
		this.label = label;
	}

	public String getLabel()
	{
		return label;
	}
}
