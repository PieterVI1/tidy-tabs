package com.tidytabs.guide;

import lombok.Builder;
import lombok.Value;

/** One thing the player should do next. */
@Value
@Builder
public class GuideStep
{
	public enum Type
	{
		/** Bank must be in "swap" rearrange mode. */
		SET_SWAP_MODE,
		/** Bank must be in "insert" rearrange mode (the next drag shifts a run of items one slot). */
		SET_INSERT_MODE,
		/** Not enough bank fillers in the bank. */
		NEED_FILLERS,
		/** Drag an item onto a bank tab button (tab 0 = "all items" button, which takes it out of its tab). */
		DRAG_TO_TAB,
		/** Drag a whole tab's button onto another tab button, so its items end up at the planned tab number. */
		REORDER_TAB,
		/** Drag an item onto another item inside the same tab (swaps the two, or inserts it there: {@link #insert}). */
		DRAG_IN_TAB,
		/** A tab beyond the next free one is planned; earlier tabs need to exist first. */
		CREATE_TABS,
		DONE
	}

	Type type;
	/** Bank item id being moved (the filler id for filler moves). */
	int itemId;
	/** Container index of the item to drag, -1 if none. */
	int sourceIndex;
	/** REORDER_TAB: the tab whose button to drag. */
	int sourceTab;
	/** Tab the item is going to (REORDER_TAB: the tab button to drop it on). */
	int targetTab;
	/** Container index of the item to drop onto (DRAG_IN_TAB), -1 when dropping on a tab button. */
	int targetIndex;
	/** DRAG_IN_TAB in insert mode: the item takes the target slot and the ones in between shift over. */
	boolean insert;
	/** Number of fillers still needed (NEED_FILLERS). */
	int fillersNeeded;
	/** Planned cells already in place. */
	int done;
	/** Total planned cells across all managed tabs. */
	int total;
}
