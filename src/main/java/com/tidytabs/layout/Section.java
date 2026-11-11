package com.tidytabs.layout;

import lombok.Value;

/** A coloured, named block inside a planned tab (e.g. "Melee", "Spec weapons", "Logs"). */
@Value
public class Section
{
	String name;
	int rgb;
}
