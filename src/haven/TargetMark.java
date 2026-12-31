package haven;

import java.awt.Color;

/** A red X on the ground under the current combat target (the user, 2026-12-31). */
public class TargetMark {
	private static final Color FILL = new Color(225, 30, 30);
	private static final Color EDGE = new Color(30, 0, 0);

	static void draw(GOut g, MapView mv, Coord oc) {
		Gob gob = target(mv);
		if (gob == null) return;
		Coord c = MapView.m2s(gob.position()).add(oc);	// (gob.sc is still the last frame's without a smooth camera)
		mv.nudge(g, gob);
		g.chcolor(EDGE);	// both arms' edges first, so that none crosses the red middle
		arms(g, c, 46);
		g.chcolor(FILL);
		arms(g, c, 40);
		mv.nudge(g, null);
		g.chcolor();
	}

	private static Gob target(MapView mv) {
		Fightview fight = mv.ui.fight;	// (read once: the network thread clears it)
		if (fight == null) return null;
		Fightview.Relation rel = fight.current;
		if (rel == null || !fight.lsrel.contains(rel)) return null;	// (current stays set when that enemy leaves)
		return mv.glob.oc.getgob(rel.gob_id);
	}

	/**
	 * Flat on the ground, so squashed 2:1. An arm's end has its corners at (30, far / 2) and (far, 15) from the
	 * middle. Keep far even, or the edges are not quite 2:1 and come out ragged.
	 */
	private static void arms(GOut g, Coord c, int far) {
		for (int s = -1; s <= 1; s += 2)
			g.frect(c.add(s * 30, far / 2), c.add(s * far, 15), c.add(-s * 30, -far / 2), c.add(-s * far, -15));
	}
}
