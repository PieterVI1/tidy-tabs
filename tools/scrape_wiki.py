#!/usr/bin/env python3
"""
Builds the item knowledge file bundled with the Tidy Tabs plugin.

Pulls from the Old School RuneScape Wiki (https://oldschool.runescape.wiki):
  * Bucket "infobox_item"    -> item ids, names, high alch value, tradeable flag
  * Bucket "infobox_bonuses" -> equipment slot, combat stats, attack speed, weapon type
  * A curated list of wiki categories -> our own item tags (see CATEGORY_TAGS)

Output: src/main/resources/com/tidytabs/item_data.json.gz

Run from the repo root:  python tools/scrape_wiki.py
The plugin never talks to the wiki at runtime; re-run this script to refresh data.
"""
import gzip
import re
import json
import os
import sys
import time
import urllib.parse
import urllib.request

API = "https://oldschool.runescape.wiki/api.php"
UA = "tidy-tabs-dev (RuneLite plugin data build)"
OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "com", "tidytabs", "item_data.json.gz")

# wiki category -> tag. Subcategories are followed (depth 2).
CATEGORY_TAGS = {
    "Teleportation items": "teleport",
    "Potions": "potion",
    "Unfinished potions": "potion_unf",
    "Food": "food",
    "Logs": "log",
    "Ores": "ore",
    "Metal bars": "bar",
    "Herbs": "herb",
    "Seeds": "seed",
    "Saplings": "sapling",
    "Produce": "produce",
    "Runes": "rune",
    "Gems": "gem",
    "Bones": "bone",
    "Fish": "fish",
    "Herblore secondaries": "secondary",
    "Weapons with Special attacks": "spec_weapon",
    "Clue scrolls": "clue",
    "Quest items": "quest",
    "Tools": "tool",
    "Farming tools": "tool",
    "Ammunition": "ammo",
    "Arrows": "ammo",
    "Bolts": "ammo",
    "Darts": "ammo",
    "Crafting items": "crafting",
    "Jewellery": "jewellery",
    "Slayer boosting items": "slayer",
    "Pets": "pet",
    "Prayer items": "prayer",
    # boats, ship parts, salvage, paints, sea charting... (logs, planks and bars in it stay resources)
    "Sailing": "sailing",
}


def get(params):
    params = dict(params, format="json")
    url = API + "?" + urllib.parse.urlencode(params)
    for attempt in range(5):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": UA})
            with urllib.request.urlopen(req, timeout=60) as r:
                return json.loads(r.read().decode("utf-8"))
        except Exception as e:  # noqa: BLE001 - retry anything transient
            print(f"  retry {attempt + 1}: {e}", file=sys.stderr)
            time.sleep(2 + attempt * 3)
    raise RuntimeError("wiki request failed: " + url)


def bucket(name, fields, page=5000):
    rows, offset = [], 0
    sel = ",".join(f"'{f}'" for f in fields)
    while True:
        q = f"bucket('{name}').select({sel}).limit({page}).offset({offset}).run()"
        data = get({"action": "bucket", "query": q})
        if "error" in data:
            raise RuntimeError(data["error"])
        batch = data.get("bucket", [])
        rows.extend(batch)
        print(f"  {name}: {len(rows)} rows")
        if len(batch) < page:
            return rows
        offset += page
        time.sleep(0.5)


def category_pages(cat, depth=2, seen=None):
    seen = seen if seen is not None else set()
    if cat in seen:
        return set()
    seen.add(cat)
    pages, cont = set(), {}
    while True:
        data = get(dict({"action": "query", "list": "categorymembers", "cmtitle": "Category:" + cat,
                         "cmlimit": "500", "cmtype": "page|subcat"}, **cont))
        for m in data["query"]["categorymembers"]:
            if m["ns"] == 14 and depth > 0:
                pages |= category_pages(m["title"].split(":", 1)[1], depth - 1, seen)
            elif m["ns"] == 0:
                pages.add(m["title"])
        if "continue" not in data:
            return pages
        cont = data["continue"]
        time.sleep(0.3)


def clue_step_tiers():
    """item page -> sorted clue tiers it's needed for (emote / equipment steps)."""
    tiers = {}
    for r in bucket("clue_info", ["id", "tier"]):
        if r.get("id") is not None and r.get("tier"):
            tiers[r["id"]] = r["tier"].lower()
    out = {}
    for r in bucket("clue_equipment", ["clue_id", "item"]):
        tier = tiers.get(r.get("clue_id"))
        page = r.get("item")
        if tier and page:
            out.setdefault(page, set()).add(tier)
    return {k: sorted(v) for k, v in out.items()}


BOSS_PAGE_PREFIXES = ("Slayer task/", "Chambers of Xeric/", "Theatre of Blood/", "Tombs of Amascut/")
BOSS_PAGES = {"Duel of Mokhaiotl", "Xamphur"}
LINK = re.compile(r"\[\[([^\]|#]+)(?:\|[^\]]*)?\]\]")


def boss_gear(top_tiers=2):
    """item page -> (top pick count, second pick count, [bosses where it's the top pick, or any])."""
    counts = {}
    for r in bucket("recommended_equipment", ["page_name", "json"], page=500):
        page = r.get("page_name") or ""
        if not ("/Strategies" in page or page.startswith(BOSS_PAGE_PREFIXES) or page in BOSS_PAGES):
            continue
        try:
            setups = json.loads(r.get("json") or "{}")
        except ValueError:
            continue
        boss = page.replace("/Strategies", "")
        for setup in setups.values():
            if not isinstance(setup, dict):
                continue
            for slot, tiers in setup.items():
                if not isinstance(tiers, list):
                    continue
                for tier, cell in enumerate(tiers[:top_tiers]):
                    for link in set(LINK.findall(str(cell))):
                        if link.startswith(("File:", "Category:")):
                            continue
                        c = counts.setdefault(link, [0, 0, set(), set()])
                        c[tier] += 1
                        c[2 + tier].add(boss)
    return {k: (v[0], v[1], sorted(v[2]) or sorted(v[3])) for k, v in counts.items()}


def item_quests(value):
    """Quest names from an infobox "quest" field ("[[Lost City]],<br>[[Recipe for Disaster]]"); [] for No/Yes.
    Sub-quest pages ("Recipe for Disaster/Freeing Evil Dave") count as the whole quest."""
    out = set()
    for link in LINK.findall(str(value or "")):
        name = link.split("/", 1)[0].strip()
        if name and not name.startswith(("File:", "Category:")):
            out.add(name)
    return sorted(out)


# costume room furniture space page -> storage code (the plugin knows each code's Construction level)
HOUSE_PAGES = {
    "Armour case space": "ac",
    "Cape rack space": "cr",
    "Fancy dress box space": "fd",
    "Magic wardrobe space": "mw",
    "Toy box space": "tb",
    "Treasure chest space": "tc",
}
# treasure chest sections -> code: oak chest (beginner, easy), teak (medium), mahogany (hard, elite, master)
CHEST_TIERS = {"beginner": "tc1", "easy": "tc1", "medium": "tc2", "hard": "tc3", "elite": "tc3", "master": "tc3"}
PLINK = re.compile(r"\{\{\s*[Pp]link[pt]?\s*\|\s*([^|}]+)")


def house_storage():
    """item page / name -> costume room storage code ("ac", "tc2", ...), from the furniture space pages."""
    out = {}
    for page, code in HOUSE_PAGES.items():
        text = get({"action": "parse", "page": page, "prop": "wikitext"})["parse"]["wikitext"]["*"]
        start = text.find("<onlyinclude>")
        end = text.find("</onlyinclude>", start)
        if start >= 0:
            text = text[start:end if end >= 0 else len(text)]
        section = code
        for line in text.split("\n"):
            head = re.match(r"^=+\s*([^=]+?)\s*=+\s*$", line)
            if head and code == "tc":
                section = CHEST_TIERS.get(head.group(1).lower())  # None for "Not storeable"
                continue
            if section is None or section == "tc":
                continue
            for name in PLINK.findall(line):
                out.setdefault(name.strip(), section)
        print(f"  {page}: {sum(1 for v in out.values() if v.startswith(code))} items")
        time.sleep(0.3)
    return out


def herblore_recipes():
    """[{"o": output item name, "m": [material names], "l": level}], one per output, bulk variants skipped."""
    rows = []
    offset = 0
    while True:
        q = ("bucket('recipe').select('page_name','production_json').where('uses_skill','Herblore')"
             f".limit(500).offset({offset}).run()")
        data = get({"action": "bucket", "query": q})
        batch = data.get("bucket", [])
        rows.extend(batch)
        if len(batch) < 500:
            break
        offset += 500
    out = {}
    for r in rows:
        try:
            prod = json.loads(r.get("production_json") or "{}")
        except ValueError:
            continue
        output = (prod.get("output") or {}).get("name")
        mats = prod.get("materials") or []
        if not output or not mats or prod.get("ticks") == "":
            continue  # bulk / instant variants (e.g. cleaning 27 herbs at once)
        level = 0
        for sk in prod.get("skills") or []:
            if sk.get("name") == "Herblore":
                try:
                    level = int(float(sk.get("level") or 0))
                except ValueError:
                    pass
        out.setdefault(output, {"o": output, "m": [m["name"] for m in mats if m.get("name")], "l": level})
    return sorted(out.values(), key=lambda r: (r["l"], r["o"]))


def main():
    print("Fetching infobox_item ...")
    items = bucket("infobox_item", ["page_name", "item_name", "item_id", "high_alchemy_value", "tradeable", "quest"])
    print("Fetching infobox_bonuses ...")
    bonus_fields = ["page_name", "page_name_sub", "equipment_slot", "combat_style", "weapon_attack_speed",
                    "stab_attack_bonus", "slash_attack_bonus", "crush_attack_bonus", "magic_attack_bonus",
                    "range_attack_bonus", "stab_defence_bonus", "slash_defence_bonus", "crush_defence_bonus",
                    "magic_defence_bonus", "range_defence_bonus", "strength_bonus", "ranged_strength_bonus",
                    "magic_damage_bonus", "prayer_bonus"]
    try:
        bonuses = bucket("infobox_bonuses", bonus_fields)
    except RuntimeError:
        bonus_fields.remove("page_name_sub")
        bonuses = bucket("infobox_bonuses", bonus_fields)

    print("Fetching categories ...")
    page_tags = {}
    for cat, tag in CATEGORY_TAGS.items():
        pages = category_pages(cat)
        print(f"  {cat}: {len(pages)} pages -> {tag}")
        for p in pages:
            page_tags.setdefault(p, set()).add(tag)

    print("Fetching clue step items ...")
    clue_pages = clue_step_tiers()
    print(f"  {len(clue_pages)} items are needed for clue steps")
    for page, tiers in clue_pages.items():
        page_tags.setdefault(page, set()).update(["clue_step"] + ["clue_" + t for t in tiers])

    print("Fetching boss setups ...")
    boss_pages = boss_gear()
    print(f"  {len(boss_pages)} items are a top or second pick in wiki boss setups")

    print("Fetching house (costume room) storage ...")
    house = house_storage()

    # equipment per page (first version wins when no sub-page match)
    equip_by_page = {}
    for b in bonuses:
        slot = b.get("equipment_slot")
        if not slot:
            continue
        key = b["page_name"]
        e = {
            "slot": slot.lower(),
            "style": (b.get("combat_style") or "").lower() or None,
            "speed": b.get("weapon_attack_speed"),
            "a": [b.get(k) or 0 for k in ("stab_attack_bonus", "slash_attack_bonus", "crush_attack_bonus",
                                         "magic_attack_bonus", "range_attack_bonus")],
            "d": [b.get(k) or 0 for k in ("stab_defence_bonus", "slash_defence_bonus", "crush_defence_bonus",
                                         "magic_defence_bonus", "range_defence_bonus")],
            "str": b.get("strength_bonus") or 0,
            "rstr": b.get("ranged_strength_bonus") or 0,
            "mdmg": b.get("magic_damage_bonus") or 0,
            "pray": b.get("prayer_bonus") or 0,
        }
        equip_by_page.setdefault(key, e)

    out = {}
    for it in items:
        ids = it.get("item_id") or []
        if isinstance(ids, str):
            ids = [ids]
        page = it.get("page_name")
        for raw in ids:
            for part in str(raw).split(","):
                part = part.strip()
                if not part.isdigit():
                    continue
                entry = {"n": it.get("item_name") or page}
                if page and page != entry["n"]:
                    entry["p"] = page
                ha = it.get("high_alchemy_value")
                if ha:
                    entry["ha"] = ha
                # Bucket BOOLEAN fields: key present (value "") = true, key absent = false
                if "tradeable" in it:
                    entry["tr"] = 1
                quests = item_quests(it.get("quest"))
                if quests:
                    entry["q"] = quests        # quests the item is used in (wiki "quest" field)
                store = house.get(entry["n"]) or house.get(page)
                if store:
                    entry["h"] = store             # costume room furniture that stores it
                tags = sorted(page_tags.get(page, ()))
                if tags:
                    entry["t"] = tags
                bg = boss_pages.get(page) or boss_pages.get(entry["n"])
                if bg:
                    entry["bc"] = bg[0]          # setups where it's the top pick for its slot
                    entry["b2"] = bg[1]          # setups where it's the second pick
                    entry["bb"] = bg[2][:4]      # example bosses
                eq = equip_by_page.get(page)
                if eq:
                    entry["eq"] = {k: v for k, v in eq.items() if v not in (None, 0, [0, 0, 0, 0, 0])}
                out.setdefault(part, entry)

    print("Fetching herblore recipes ...")
    recipes = herblore_recipes()
    print(f"  {len(recipes)} recipes")

    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    payload = json.dumps({"generated": time.strftime("%Y-%m-%d"), "items": out, "recipes": recipes},
                         separators=(",", ":"))
    with gzip.open(OUT, "wt", encoding="utf-8") as f:
        f.write(payload)
    print(f"Wrote {len(out)} item ids ({len(payload) // 1024} KiB raw) -> {os.path.normpath(OUT)}")


if __name__ == "__main__":
    main()
