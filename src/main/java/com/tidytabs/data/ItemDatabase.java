package com.tidytabs.data;

import com.google.gson.Gson;
import com.tidytabs.model.Recipe;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * Item knowledge scraped from the OSRS wiki at build time (tools/scrape_wiki.py).
 * Bundled as a gzipped JSON resource; nothing is fetched at runtime.
 */
public class ItemDatabase
{
	public static final String RESOURCE = "/com/tidytabs/item_data.json.gz";

	/** One wiki item record. Field names match the compact JSON written by the scraper. */
	public static class Record
	{
		/** item name */
		public String n;
		/** wiki page (only present when different from the name) */
		public String p;
		/** high alch value */
		public int ha;
		/** tradeable (1) */
		public int tr;
		/** tags */
		public List<String> t;
		/** equipment */
		public Equipment eq;
		/** wiki boss setups where it's the top pick for its slot */
		public int bc;
		/** wiki boss setups where it's the second pick */
		public int b2;
		/** a few of those bosses */
		public List<String> bb;
		/** quests the item is used in (wiki "quest" field) */
		public List<String> q;
		/** costume room furniture that stores it ("ac", "tc2"...), see HouseStorage */
		public String h;

		public List<String> quests()
		{
			return q == null ? Collections.emptyList() : q;
		}

		public List<String> bosses()
		{
			return bb == null ? Collections.emptyList() : bb;
		}

		public List<String> tags()
		{
			return t == null ? Collections.emptyList() : t;
		}

		public String page()
		{
			return p != null ? p : n;
		}
	}

	public static class Equipment
	{
		public String slot;
		/** wiki weapon type ("whip", "bow", "powered staff" ...) */
		public String style;
		public int speed;
		/** attack: stab, slash, crush, magic, range */
		public int[] a;
		/** defence: stab, slash, crush, magic, range */
		public int[] d;
		public int str;
		public int rstr;
		public double mdmg;
		public int pray;
	}

	/** Herblore recipe: output name, material names, level. */
	private static class RecipeRecord
	{
		String o;
		List<String> m;
		int l;
	}

	private static class Root
	{
		String generated;
		Map<String, Record> items;
		List<RecipeRecord> recipes;
	}

	private final Map<Integer, Record> byId = new HashMap<>();
	private final Map<String, Record> byName = new HashMap<>();
	private String generated = "?";
	private final List<Recipe> recipes = new ArrayList<>();

	public static ItemDatabase load(Gson gson) throws IOException
	{
		ItemDatabase db = new ItemDatabase();
		try (InputStream in = ItemDatabase.class.getResourceAsStream(RESOURCE))
		{
			if (in == null)
			{
				throw new IOException("missing " + RESOURCE);
			}
			try (Reader r = new InputStreamReader(new GZIPInputStream(in), StandardCharsets.UTF_8))
			{
				Root root = gson.fromJson(r, Root.class);
				db.generated = root.generated;
				if (root.recipes != null)
				{
					for (RecipeRecord rr : root.recipes)
					{
						if (rr.o != null && rr.m != null)
						{
							db.recipes.add(new Recipe(rr.o, Collections.unmodifiableList(rr.m), rr.l));
						}
					}
				}
				for (Map.Entry<String, Record> e : root.items.entrySet())
				{
					Record rec = e.getValue();
					db.byId.put(Integer.parseInt(e.getKey()), rec);
					if (rec.n != null)
					{
						db.byName.putIfAbsent(rec.n.toLowerCase(Locale.ROOT), rec);
					}
				}
			}
		}
		return db;
	}

	public Record get(int itemId)
	{
		return byId.get(itemId);
	}

	/** Fallback for items whose id is newer than the scraped data. */
	public Record getByName(String name)
	{
		return name == null ? null : byName.get(name.toLowerCase(Locale.ROOT));
	}

	public List<Recipe> getRecipes()
	{
		return Collections.unmodifiableList(recipes);
	}

	public int size()
	{
		return byId.size();
	}

	public String getGenerated()
	{
		return generated;
	}
}
