package com.tidytabs.model;

import java.util.Collections;
import java.util.Set;
import lombok.Builder;
import lombok.Value;

/**
 * Everything the layout engine knows about one bank slot's item. Plain data so the
 * engine can be unit tested without a game client.
 */
@Value
@Builder(toBuilder = true)
public class ItemFacts
{
	/** Item id exactly as it sits in the bank (may be a placeholder id). */
	int id;
	/** Real item id (placeholder / noted variants resolved). */
	int canonicalId;
	String name;
	/** Wiki page name, groups variants such as potion doses. May equal name. */
	String page;
	@Builder.Default
	Set<String> tags = Collections.emptySet();
	/** Null when the item can't be worn. */
	Equip equip;
	int highAlch;
	/** GE price per item, 0 when unknown / untradeable. */
	long gePrice;
	boolean tradeable;
	int quantity;
	boolean placeholder;
	/**
	 * False for a placeholder whose item isn't in your bank, worn or in your inventory (e.g. gear you
	 * borrowed once). Such items never count as best in slot.
	 */
	@Builder.Default
	boolean owned = true;
	boolean filler;
	/** Wiki boss strategy setups where this item is the top pick for its slot. */
	int bossSetups;
	/** Wiki boss strategy setups where it's the second pick. */
	int bossSecond;
	/** A few of those bosses, for tooltips. */
	@Builder.Default
	java.util.List<String> bosses = Collections.emptyList();
	/** Quests the item is used in, from the wiki (empty when it isn't a quest item). */
	@Builder.Default
	java.util.List<String> quests = Collections.emptyList();
	/** Costume room furniture that can store it ("ac", "tc2"...), null when none. See HouseStorage. */
	String houseStorage;

	public boolean hasTag(String tag)
	{
		return tags.contains(tag);
	}

	public String familyName()
	{
		return page != null && !page.isEmpty() ? page : name;
	}
}
