package haven;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import javax.imageio.ImageIO;

/**
 * Finds the way over long distances with the pieces of the map that the client keeps in the folder "map":
 * around lakes, rivers and cliffs. It reads the map in cells of 4 by 4 tiles, so it knows nothing of trees and
 * houses; the pathfinder takes care of those on the way.
 */
class MapRoute {
	static final int CELL = 4, SIDE = 25;			// tiles in a cell, cells in a piece of the map (to each side)
	static final byte UNKNOWN = 0, LAND = 1, WATER = 2, CLIFF = 3, SHALLOW = 4;
	private static final int STEPS = 200000;
	private static final int[][] WAYS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
	private static final int UNIT = CELL * 11;

	private static class Piece {
		String from;
		byte[] kind;
		long read;
	}

	private static final Map<Long, Piece> pieces = new HashMap<Long, Piece>();
	private final MCache map;
	private final boolean boat;
	private final Map<Long, Long> closed = new HashMap<Long, Long>();	// where we got stuck, and until when that counts
	private final Map<Long, byte[]> seen = new HashMap<Long, byte[]>();
	private int startx, starty, endx, endy;

	MapRoute(MCache map, boolean boat) {
		this.map = map;
		this.boat = boat;
	}

	static long key(int x, int y) {
		return ((long) x << 32) | (y & 0xffffffffL);
	}

	static Coord cell(Coord pos) {
		return new Coord(Math.floorDiv(pos.x, UNIT), Math.floorDiv(pos.y, UNIT));
	}

	static Coord middle(Coord cell) {
		return new Coord(cell.x * UNIT + UNIT / 2, cell.y * UNIT + UNIT / 2);
	}

	// ---- the map -------------------------------------------------------------------------

	private byte[] kinds(int px, int py) {
		Long k = key(px, py);
		byte[] ret = seen.get(k);
		if (ret == null && !seen.containsKey(k)) seen.put(k, ret = load(new Coord(px, py)));
		return ret;
	}

	private byte[] load(Coord gc) {
		String name;
		synchronized (MiniMap.known) {
			name = MiniMap.known.get(gc);
		}
		File dir = MiniMap.keepDir;
		if (name != null && dir != null) {
			synchronized (pieces) {
				Piece p = pieces.get(key(gc.x, gc.y));
				long now = System.currentTimeMillis();
				if (p == null || !p.from.equals(name) || (p.kind == null && now - p.read > 5000)) {
					p = new Piece();
					p.from = name;
					p.read = now;
					try {
						p.kind = picture(ImageIO.read(new File(dir, name + ".png")));
					} catch (IOException e) {
						// not kept yet
					}
					pieces.put(key(gc.x, gc.y), p);
				}
				if (p.kind != null) return p.kind;
			}
		}
		MCache.Grid g;
		synchronized (map.grids) {
			g = map.grids.get(gc);
		}
		return g == null || g.tiles == null ? null : ground(g.tiles);		// caves have no pictures
	}

	static byte[] ground(int[][] tiles) {
		byte[] ret = new byte[SIDE * SIDE];
		for (int i = 0; i < ret.length; i++) {
			int wall = 0, deep = 0, shallow = 0;
			for (int t = 0; t < CELL * CELL; t++) {
				int tile = tiles[i % SIDE * CELL + t % CELL][i / SIDE * CELL + t / CELL];
				if (tile >= 254 || tile < 0) wall++;
				else if (MCache.isDeep(tile)) deep++;
				else if (MCache.isWater(tile)) shallow++;
			}
			ret[i] = wall >= 13 ? CLIFF : deep >= 5 ? WATER : shallow >= 8 ? SHALLOW : LAND;
		}
		return ret;
	}

	private static boolean black(int c) {
		return (c & 0xfefefe) == 0;
	}

	/** One dot for a tile: water is blue, cliffs are black lines at least 3 dots thick (others are thinner). */
	static byte[] picture(BufferedImage img) {
		int n = SIDE * CELL;
		if (img == null || img.getWidth() != n || img.getHeight() != n) return null;
		int[] px = img.getRGB(0, 0, n, n, null, 0, n), water = new int[SIDE * SIDE];
		boolean[] cliff = new boolean[SIDE * SIDE];
		for (int i = 0; i < px.length; i++) {
			int c = px[i], x = i % n, y = i / n, r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
			if (b >= 130 && b > g + 20 && b > r + 50) {
				water[y / CELL * SIDE + x / CELL]++;
				continue;
			}
			if (!black(c) || x > n - 3 || y > n - 3) continue;
			boolean all = true;
			for (int k = 1; k < 9 && all; k++) all = black(px[i + k % 3 + k / 3 * n]);
			for (int k = 0; k < 9 && all; k++) cliff[(y + k / 3) / CELL * SIDE + (x + k % 3) / CELL] = true;
		}
		byte[] ret = new byte[SIDE * SIDE];
		for (int i = 0; i < ret.length; i++) ret[i] = cliff[i] ? CLIFF : water[i] >= 5 ? WATER : LAND;
		return ret;
	}

	byte kind(int x, int y) {
		int px = Math.floorDiv(x, SIDE), py = Math.floorDiv(y, SIDE);
		byte[] k = kinds(px, py);
		return k == null ? UNKNOWN : k[(y - py * SIDE) * SIDE + x - px * SIDE];
	}

	/** What a cell costs, 0: we can not go there. */
	private int price(int x, int y, boolean unknown) {
		Long until = closed.get(key(x, y));
		if (until != null && until > System.currentTimeMillis()) return 0;
		int kind = kind(x, y);
		if (kind == CLIFF) return 0;
		if (kind == UNKNOWN) return unknown ? 3 : 0;
		if (boat ? kind != LAND : kind != WATER) return 1;
		if (!boat && near(x, y, startx, starty)) return 5;			// blue on the map can be shallow
		return near(x, y, endx, endy) ? 5 : 0;
	}

	private static boolean near(int x, int y, int tx, int ty) {
		return Math.max(Math.abs(x - tx), Math.abs(y - ty)) <= 3;
	}

	// ---- the way -------------------------------------------------------------------------

	private static class Node implements Comparable<Node> {
		final int x, y;
		final double cost, sum;
		final Node from;

		Node(int x, int y, double cost, double sum, Node from) {
			this.x = x;
			this.y = y;
			this.cost = cost;
			this.sum = sum;
			this.from = from;
		}

		public int compareTo(Node o) {
			return Double.compare(sum, o.sum);
		}
	}

	private double guess(int x, int y) {
		int dx = Math.abs(x - endx), dy = Math.abs(y - endy);
		return Math.max(dx, dy) + 0.41 * Math.min(dx, dy);
	}

	/**
	 * The points to walk to one after the other, the last one is "to". When there is no way, the way to the
	 * nearest place that can be reached ("whole" tells which); null when that is where we stand.
	 */
	List<Coord> find(Coord from, Coord to) {
		seen.clear();					// more of the map may be known by now
		Coord a = cell(from), b = cell(to);
		startx = a.x;
		starty = a.y;
		endx = b.x;
		endy = b.y;
		Node end = search(false);
		if (end.x != endx || end.y != endy) {
			Node other = search(true);
			if (guess(other.x, other.y) < guess(end.x, end.y)) end = other;
		}
		whole = end.x == endx && end.y == endy;
		List<Coord> cells = new ArrayList<Coord>();
		for (Node n = end; n != null; n = n.from) cells.add(new Coord(n.x, n.y));
		Collections.reverse(cells);
		List<Coord> ret = new ArrayList<Coord>();
		int at = 0;
		while (at < cells.size() - 1) {
			int next = at + 1;
			while (next < cells.size() - 1 && next - at < 8 && clear(cells.get(at), cells.get(next + 1))) next++;
			at = next;
			ret.add(at == cells.size() - 1 && whole ? to : middle(cells.get(at)));
		}
		if (ret.isEmpty()) {
			if (!whole) return null;
			ret.add(to);
		}
		return ret;
	}

	boolean whole;

	private Node search(boolean unknown) {
		PriorityQueue<Node> open = new PriorityQueue<Node>();
		Map<Long, Double> costs = new HashMap<Long, Double>();
		Map<Long, Boolean> done = new HashMap<Long, Boolean>();
		Node start = new Node(startx, starty, 0, guess(startx, starty), null), best = start;
		open.add(start);
		costs.put(key(startx, starty), 0.0);
		boolean[] free = new boolean[8];
		for (int steps = 0; steps < STEPS && !open.isEmpty(); steps++) {
			Node n = open.poll();
			if (done.put(key(n.x, n.y), true) != null) continue;
			if (guess(n.x, n.y) < guess(best.x, best.y)) best = n;
			if (n.x == endx && n.y == endy) return n;
			for (int d = 0; d < 8; d++) {
				int dx = WAYS[d][0], dy = WAYS[d][1], x = n.x + dx, y = n.y + dy;
				if (d >= 4 && (!free[dx > 0 ? 0 : 1] || !free[dy > 0 ? 2 : 3])) continue;	// not around a corner
				int price = price(x, y, unknown);
				free[d] = price > 0;
				if (price == 0 || done.containsKey(key(x, y))) continue;
				double cost = n.cost + price * (d >= 4 ? 1.41 : 1);
				Double had = costs.get(key(x, y));
				if (had != null && had <= cost) continue;
				costs.put(key(x, y), cost);
				open.add(new Node(x, y, cost, cost + guess(x, y), n));
			}
		}
		return best;
	}

	/** Can we go in a straight line from one cell to another? */
	private boolean clear(Coord a, Coord b) {
		int n = Math.max(Math.abs(b.x - a.x), Math.abs(b.y - a.y)) * 3;
		for (int i = 1; i <= n; i++) {
			double x = a.x + 0.5 + (b.x - a.x) * (double) i / n, y = a.y + 0.5 + (b.y - a.y) * (double) i / n;
			// a little to both sides too, not to cut corners
			for (int s = -1; s <= 1; s++) {
				int cx = (int) Math.floor(x + s * 0.3), cy = (int) Math.floor(y - s * 0.3), ex = (int) Math.floor(y + s * 0.3);
				if (price(cx, cy, true) == 0 || price(cx, ex, true) == 0) return false;
			}
		}
		return true;
	}

	/** We could not get past this place: something is there that the map does not show. */
	void close(Coord pos, Coord me) {
		Coord c = cell(pos), mine = cell(me);
		for (int x = -1; x <= 1; x++)
			for (int y = -1; y <= 1; y++)
				if (c.x + x != mine.x || c.y + y != mine.y) closed.put(key(c.x + x, c.y + y), System.currentTimeMillis() + 900000);
	}
}
