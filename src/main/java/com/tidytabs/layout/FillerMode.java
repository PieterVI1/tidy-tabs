package com.tidytabs.layout;

/** How many bank fillers the layout may spend on looking tidy. */
public enum FillerMode
{
	/** Every group on its own row, potion doses in columns, grimy above clean herbs, gear slots aligned. */
	ALIGNED,
	/** Gear slots aligned; small groups share a row when they fit, nothing else is padded. */
	BALANCED,
	/** No fillers at all: everything packed tight, still in the same order. */
	COMPACT;

	/** When a new group (block) starts on a fresh row. */
	enum RowPolicy
	{
		ALWAYS,
		IF_NO_FIT,
		NEVER
	}

	RowPolicy rowPolicy(boolean groupsOnNewRow)
	{
		switch (this)
		{
			case ALIGNED:
				return groupsOnNewRow ? RowPolicy.ALWAYS : RowPolicy.IF_NO_FIT;
			case BALANCED:
				return RowPolicy.IF_NO_FIT;
			default:
				return RowPolicy.NEVER;
		}
	}
}
