package com.tidytabs.layout;

/** How the skilling tab separates skills. */
public enum SkillColumns
{
	/** Skills flow straight into each other's columns: fewest fillers. */
	PACKED,
	/** A skill with an outfit or 3+ items starts its own column; small skills share. */
	BIGGER_APART,
	/** Every skill starts its own column. */
	EVERY_SKILL_APART
}
