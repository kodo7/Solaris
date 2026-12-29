package haven;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Where a bar of the HUD catches while it is dragged or sized. A box is {place, size}; the boxes and the window are all in the
 * coordinates of the bars' parent.
 */
final class HudSnap {
	static final int NEAR = 8;		// how close an edge must come to catch; half of that for heights

	private HudSnap() {
	}

	/** For a box dragged to here: in line with or right beside another one, or at an edge or the middle of the window. */
	static Coord place(Coord at, Coord sz, List<Coord[]> others, Coord wc, Coord wsz) {
		List<Integer> xs = new ArrayList<Integer>(), ys = new ArrayList<Integer>();
		Collections.addAll(xs, wc.x, wc.x + ((wsz.x - sz.x) / 2), (wc.x + wsz.x) - sz.x);
		Collections.addAll(ys, wc.y, wc.y + ((wsz.y - sz.y) / 2), (wc.y + wsz.y) - sz.y);
		for (Coord[] o : others) {
			Coord c = o[0], s = o[1];
			Collections.addAll(xs, c.x, (c.x + s.x) - sz.x);
			Collections.addAll(ys, c.y, (c.y + s.y) - sz.y);
			if (reaches(at.y, sz.y, c.y, s.y))		// level with it: beside it
				Collections.addAll(xs, c.x + s.x + HudBar.GAP, c.x - HudBar.GAP - sz.x);
			if (reaches(at.x, sz.x, c.x, s.x))		// over or under it
				Collections.addAll(ys, c.y + s.y + HudBar.GAP, c.y - HudBar.GAP - sz.y);
		}
		return new Coord(nearest(at.x, xs, NEAR), nearest(at.y, ys, NEAR));
	}

	/**
	 * For a box at c that is sized to this: as wide or high as another one, ending where that or the window does, or
	 * just short of it. Another box without a place lends only its size.
	 */
	static Coord size(Coord c, Coord sz, List<Coord[]> others, Coord wc, Coord wsz) {
		List<Integer> ws = new ArrayList<Integer>(), hs = new ArrayList<Integer>();
		ws.add((wc.x + wsz.x) - c.x);
		hs.add((wc.y + wsz.y) - c.y);
		for (Coord[] o : others) {
			Coord at = o[0], s = o[1];
			ws.add(s.x);
			hs.add(s.y);
			if (at == null)
				continue;
			ws.add((at.x + s.x) - c.x);
			hs.add((at.y + s.y) - c.y);
			if (reaches(c.y, sz.y, at.y, s.y))
				ws.add(at.x - HudBar.GAP - c.x);
			if (reaches(c.x, sz.x, at.x, s.x))
				hs.add(at.y - HudBar.GAP - c.y);
		}
		return new Coord(nearest(sz.x, ws, NEAR), nearest(sz.y, hs, NEAR / 2));
	}

	/** Are two boxes touching, overlapping or a snapping gap apart? Corner to corner does not count. */
	static boolean joined(Coord ac, Coord asz, Coord bc, Coord bsz) {
		int dx = Math.max(ac.x, bc.x) - Math.min(ac.x + asz.x, bc.x + bsz.x);	// negative: they overlap this way
		int dy = Math.max(ac.y, bc.y) - Math.min(ac.y + asz.y, bc.y + bsz.y);
		return ((dx < 0) && (dy <= HudBar.GAP)) || ((dy < 0) && (dx <= HudBar.GAP));
	}

	/** Do these two stretches overlap, or nearly? */
	private static boolean reaches(int a, int alen, int b, int blen) {
		return (a < b + blen + NEAR) && (b < a + alen + NEAR);
	}

	private static int nearest(int v, List<Integer> targets, int reach) {
		int best = v, off = reach + 1;
		for (int t : targets) {
			if (Math.abs(t - v) < off) {
				off = Math.abs(t - v);
				best = t;
			}
		}
		return best;
	}
}
