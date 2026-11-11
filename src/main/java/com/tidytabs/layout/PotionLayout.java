package com.tidytabs.layout;

/** How finished potions are laid out. */
public enum PotionLayout
{
	/** Doses of a potion next to each other, no gaps. */
	DENSE,
	/** Every potion gets 4 cells so 4/3/2/1 doses line up in columns, two potions per row. */
	DOSE_COLUMNS,
	/**
	 * One row per potion that reads like its recipe: grimy herb, clean herb, unfinished potion,
	 * secondary, then the 4/3/2/1 doses. Herbs, unf potions and secondaries move in with the potions.
	 */
	RECIPE_ROWS
}
