package com.tidytabs.layout;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.Getter;

/**
 * A named group of items inside a tab. Three shapes:
 * <ul>
 * <li>plain: a list of "units" (runs of items that belong together, like the doses of one potion),
 * packed row by row, optionally padded to a fixed unit width;</li>
 * <li>rows: explicit rows of up to 8 cells where null is a gap (sets as columns, recipe rows,
 * capes above hoods);</li>
 * <li>side by side: two plain blocks sharing rows, 4 columns each (ammo | runes).</li>
 * </ul>
 */
@Getter
public class Block
{
	private static final int HALF = Grid.COLUMNS / 2;

	private final String name;
	private final int rgb;
	private final List<List<Integer>> units = new ArrayList<>();
	private int unitWidth;
	private List<List<Integer>> rows;
	/** Optional per-cell section (index into {@link #cellSections}) for rows mode, same shape as rows. */
	private List<List<Integer>> rowSections;
	private List<Section> cellSections;
	/**
	 * Rows mode: cells {row (relative to this block), col} the next plain block may fill (e.g. the space
	 * next to a lone graceful block, or under outfit columns that have no gloves).
	 */
	private List<int[]> freeCells = new ArrayList<>();
	/** Plain mode: carry on in the row the previous block ended in instead of starting a new one. */
	private boolean continueRow;
	private boolean flowAfterFirst;
	/** From the layout profile: TRUE always starts a new row, FALSE only when it doesn't fit; null = the policy. */
	private Boolean newRow;

	Block newRow(Boolean newRow)
	{
		this.newRow = newRow;
		return this;
	}

	/** The last {@code rows} rows may be filled from column {@code fromCol} on. */
	Block fillRight(int rows, int fromCol)
	{
		for (int r = this.rows.size() - rows; r < this.rows.size(); r++)
		{
			for (int c = fromCol; c < Grid.COLUMNS; c++)
			{
				freeCells.add(new int[]{r, c});
			}
		}
		return this;
	}

	Block freeCells(List<int[]> cells)
	{
		this.freeCells = cells;
		return this;
	}

	/**
	 * Columns block: the next plain block starts right behind the last item of the first column (clues behind
	 * the currency), inside that column while the other columns are beside it, full width below them.
	 */
	Block flowAfterFirst()
	{
		this.flowAfterFirst = true;
		return this;
	}

	Block continueRow()
	{
		this.continueRow = true;
		return this;
	}

	public Block(String name, int rgb)
	{
		this.name = name;
		this.rgb = rgb;
	}

	public Block unitWidth(int w)
	{
		this.unitWidth = w;
		return this;
	}

	public Block add(int itemId)
	{
		List<Integer> u = new ArrayList<>();
		u.add(itemId);
		units.add(u);
		return this;
	}

	public Block addUnit(List<Integer> ids)
	{
		if (!ids.isEmpty())
		{
			units.add(new ArrayList<>(ids));
		}
		return this;
	}

	/** Explicit rows (each at most 8 cells, null = gap). Rows that are all gaps are dropped. */
	public static Block rows(String name, int rgb, List<List<Integer>> rows)
	{
		Block b = new Block(name, rgb);
		b.rows = new ArrayList<>();
		for (List<Integer> r : rows)
		{
			if (r.stream().anyMatch(Objects::nonNull))
			{
				b.rows.add(r.size() > Grid.COLUMNS ? r.subList(0, Grid.COLUMNS) : r);
			}
		}
		return b;
	}

	/**
	 * Rows where every cell can belong to its own coloured section (e.g. a slot grid mixing melee,
	 * ranged and magic items). {@code sectionOf} has the same shape as {@code rows}.
	 */
	public static Block rows(String name, int rgb, List<List<Integer>> rows, List<List<Integer>> sectionOf,
		List<Section> sections)
	{
		Block b = new Block(name, rgb);
		b.rows = new ArrayList<>();
		b.rowSections = new ArrayList<>();
		for (int i = 0; i < rows.size(); i++)
		{
			if (rows.get(i).stream().anyMatch(Objects::nonNull))
			{
				b.rows.add(rows.get(i));
				b.rowSections.add(sectionOf.get(i));
			}
		}
		b.cellSections = sections;
		return b;
	}

	/** Two lists lined up by column (e.g. grimy herbs above clean herbs), wrapped every 8 columns. */
	public static Block paired(String name, int rgb, List<Integer> upper, List<Integer> lower)
	{
		List<List<Integer>> out = new ArrayList<>();
		int lastWidth = Grid.COLUMNS;
		for (int start = 0; start < upper.size(); start += Grid.COLUMNS)
		{
			int end = Math.min(upper.size(), start + Grid.COLUMNS);
			out.add(new ArrayList<>(upper.subList(start, end)));
			out.add(new ArrayList<>(lower.subList(start, end)));
			lastWidth = end - start;
		}
		Block b = rows(name, rgb, out);
		// the last pair of rows may be short: the next group can use the space next to it
		if (b.rows.size() >= 2 && b.rows.size() == out.size())
		{
			b.fillRight(2, lastWidth);
		}
		return b;
	}

	/** Columns mode: several blocks next to each other, each in its own column range. */
	private List<Block> parts;
	private int[] widths;

	/**
	 * Blocks next to each other: part i gets {@code widths[i]} columns. Plain parts are packed row by
	 * row inside their columns, rows parts keep their shape.
	 */
	static Block columns(String name, List<Block> parts, int[] widths)
	{
		Block b = new Block(name, parts.get(0).getRgb());
		b.parts = parts;
		b.widths = widths;
		return b;
	}

	public boolean isColumns()
	{
		return parts != null;
	}

	public boolean isRows()
	{
		return rows != null;
	}

	public boolean isEmpty()
	{
		if (isRows())
		{
			return rows.isEmpty();
		}
		if (isColumns())
		{
			return parts.stream().allMatch(Block::isEmpty);
		}
		return units.isEmpty();
	}

	/** Cells this block takes when laid out unpadded. */
	int cellCount()
	{
		int n = 0;
		for (List<Integer> u : units)
		{
			n += u.size();
		}
		return n;
	}

	private List<Integer> flatIds()
	{
		List<Integer> out = new ArrayList<>();
		for (List<Integer> u : units)
		{
			out.addAll(u);
		}
		return out;
	}

	/**
	 * Packs blocks into a grid.
	 *
	 * @param policy ALWAYS: every block starts a new row; IF_NO_FIT: a block shares the current row only
	 *               when it fits in what's left of it (units such as a potion family are never split across
	 *               rows either); NEVER: everything is packed back to back
	 */
	static Grid layout(List<Block> blocks, FillerMode.RowPolicy policy)
	{
		Grid grid = new Grid();
		int row = 0;
		int col = 0;
		boolean newRowPerBlock = policy == FillerMode.RowPolicy.ALWAYS;
		// absolute cells next to / under the previous rows block that the next plain block may use
		List<int[]> free = null;
		boolean pendingBreak = false;
		// the previous block was a small plain group in the left half of its row
		boolean smallLeft = false;
		// the free cells are beside a rows block (runes...), not behind a column that the next group continues
		boolean freeBesideRows = false;
		for (Block b : blocks)
		{
			if (b.isEmpty())
			{
				continue;
			}
			boolean plain = !b.isRows() && !b.isColumns() && b.getUnitWidth() == 0;
			if (Boolean.TRUE.equals(b.newRow))
			{
				free = null;
			}
			if (free != null && freeBesideRows && plain && !fitsFree(grid, free, b.cellCount()) && b.cellCount() <= Grid.COLUMNS)
			{
				// a small group that only partly fits beside the previous block isn't split: it starts a row
				free = null;
				pendingBreak = true;
			}
			if (free != null && plain)
			{
				// use the space beside the previous block first, then carry on below it
				smallLeft = false;
				int section = grid.addSection(b.getName(), b.getRgb());
				List<Integer> ids = b.flatIds();
				int i = 0;
				for (int[] cell : free)
				{
					if (i < ids.size() && !grid.hasItem(cell[0], cell[1]))
					{
						grid.put(cell[0], cell[1], ids.get(i++), section);
					}
				}
				if (i < ids.size())
				{
					free = null; // full: the rest goes below
				}
				// otherwise the next small group may use the cells that are still free
				for (; i < ids.size(); i++)
				{
					grid.put(row, col, ids.get(i), section);
					if (++col == Grid.COLUMNS)
					{
						col = 0;
						row++;
					}
				}
				pendingBreak = newRowPerBlock;
				continue;
			}
			free = null;
			boolean shaped = b.isRows() || b.isColumns() || b.getUnitWidth() > 0;
			boolean breakRow = shaped || newRowPerBlock || pendingBreak
				|| policy == FillerMode.RowPolicy.IF_NO_FIT && col + b.cellCount() > Grid.COLUMNS;
			if (Boolean.TRUE.equals(b.newRow))
			{
				breakRow = true;
			}
			else if (Boolean.FALSE.equals(b.newRow))
			{
				breakRow = shaped || col + b.cellCount() > Grid.COLUMNS;
			}
			if (b.continueRow)
			{
				breakRow = false;
			}
			pendingBreak = false;
			// two small groups share a row, one per half: the second starts in the right half, so both
			// still start in a fixed column and a 2-item group doesn't cost a whole padded row
			boolean rightHalf = newRowPerBlock && plain && smallLeft && b.cellCount() <= HALF
				&& !Boolean.TRUE.equals(b.newRow) && !b.continueRow;
			smallLeft = false;
			if (rightHalf)
			{
				col = HALF;
			}
			else if (breakRow && col != 0)
			{
				row++;
				col = 0;
			}
			int startRow = row;
			int startCol = col;

			if (b.isRows())
			{
				int section = grid.addSection(b.getName(), b.getRgb());
				int[] mapped = null;
				if (b.cellSections != null)
				{
					mapped = new int[b.cellSections.size()];
					for (int i = 0; i < mapped.length; i++)
					{
						mapped[i] = grid.addSection(b.cellSections.get(i).getName(), b.cellSections.get(i).getRgb());
					}
				}
				for (int ri = 0; ri < b.rows.size(); ri++)
				{
					List<Integer> r = b.rows.get(ri);
					for (int c = 0; c < r.size(); c++)
					{
						int sec = section;
						if (mapped != null)
						{
							Integer si = b.rowSections.get(ri).get(c);
							if (si != null && si >= 0)
							{
								sec = mapped[si];
							}
						}
						place(grid, row, c, r.get(c), sec);
					}
					row++;
				}
				if (!b.freeCells.isEmpty())
				{
					int top = row - b.rows.size();
					free = new ArrayList<>();
					for (int[] cell : b.freeCells)
					{
						free.add(new int[]{top + cell[0], cell[1]});
					}
					free.sort(java.util.Comparator.<int[]>comparingInt(c -> c[0]).thenComparingInt(c -> c[1]));
					freeBesideRows = true;
				}
				continue;
			}
			if (b.isColumns())
			{
				int top = row;
				int col0 = 0;
				int end = row;
				int othersEnd = row;
				for (int i = 0; i < b.parts.size(); i++)
				{
					Block part = b.parts.get(i);
					int w = b.widths[i];
					if (!part.isEmpty())
					{
						int sec = grid.addSection(part.getName(), part.getRgb());
						int partEnd;
						if (part.isRows())
						{
							int[] mapped = null;
							if (part.cellSections != null)
							{
								mapped = new int[part.cellSections.size()];
								for (int m = 0; m < mapped.length; m++)
								{
									mapped[m] = grid.addSection(part.cellSections.get(m).getName(), part.cellSections.get(m).getRgb());
								}
							}
							for (int ri = 0; ri < part.rows.size(); ri++)
							{
								List<Integer> r = part.rows.get(ri);
								for (int c = 0; c < Math.min(w, r.size()); c++)
								{
									int cellSec = sec;
									if (mapped != null)
									{
										Integer si = part.rowSections.get(ri).get(c);
										cellSec = si != null && si >= 0 ? mapped[si] : sec;
									}
									place(grid, row + ri, col0 + c, r.get(c), cellSec);
								}
							}
							partEnd = row + part.rows.size();
						}
						else
						{
							partEnd = grid.packBlock(col0, w, row, part.flatIds(), sec);
						}
						end = Math.max(end, partEnd);
						if (i > 0)
						{
							othersEnd = Math.max(othersEnd, partEnd);
						}
					}
					col0 += w;
				}
				row = end;
				Block first = b.parts.get(0);
				if (b.flowAfterFirst && !first.isEmpty() && !first.isRows())
				{
					int n = first.cellCount();
					int w0 = b.widths[0];
					int lastRow = top + (n - 1) / w0;
					int lastCol = (n - 1) % w0;
					free = new ArrayList<>();
					freeBesideRows = false;
					for (int r = lastRow; r < end; r++)
					{
						int to = r >= othersEnd ? Grid.COLUMNS : w0;
						for (int c = r == lastRow ? lastCol + 1 : 0; c < to; c++)
						{
							free.add(new int[]{r, c});
						}
					}
				}
				continue;
			}

			int section = grid.addSection(b.getName(), b.getRgb());
			for (List<Integer> unit : b.units)
			{
				int w = b.unitWidth > 0 ? ((unit.size() + b.unitWidth - 1) / b.unitWidth) * b.unitWidth : unit.size();
				boolean keepTogether = b.unitWidth > 0 || policy == FillerMode.RowPolicy.IF_NO_FIT && unit.size() > 1;
				if (keepTogether && col != 0 && col + Math.min(w, Grid.COLUMNS) > Grid.COLUMNS)
				{
					row++;
					col = 0;
				}
				for (int i = 0; i < w; i++)
				{
					Integer id = i < unit.size() ? unit.get(i) : null;
					place(grid, row, col, id, section);
					col++;
					if (col == Grid.COLUMNS)
					{
						col = 0;
						row++;
					}
				}
			}
			// break after this block, unless the next one asks to continue the row
			pendingBreak = newRowPerBlock || b.getUnitWidth() > 0;
			// a plain group that fits in the left half of one row (with a free cell before the right half)
			// lets the next small group take the right half
			smallLeft = plain && startCol == 0 && row == startRow && col > 0 && col < HALF;
		}
		return grid;
	}

	/** True when {@code n} ids fit in the free cells that are still empty. */
	private static boolean fitsFree(Grid grid, List<int[]> free, int n)
	{
		int empty = 0;
		for (int[] cell : free)
		{
			if (!grid.hasItem(cell[0], cell[1]))
			{
				empty++;
			}
		}
		return n <= empty;
	}

	private static void place(Grid grid, int row, int col, Integer id, int section)
	{
		if (id == null)
		{
			grid.reserve(row, col, section);
		}
		else
		{
			grid.put(row, col, id, section);
		}
	}
}
