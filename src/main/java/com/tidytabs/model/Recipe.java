package com.tidytabs.model;

import java.util.List;
import lombok.Value;

/** A herblore recipe from the wiki: materials (by item name) that make the output item. */
@Value
public class Recipe
{
	String output;
	List<String> materials;
	int level;
}
