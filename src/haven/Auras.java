package haven;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/**
 * The coloured circles on the ground around small critters, and which one is under the mouse: a right click in
 * a circle (also the one around a highlighted herb) counts as a right click on the thing itself. The big rings
 * of dangerous animals are only a warning. A hare's ring is as big, there the middle of it counts.
 */
public class Auras {
	static final int RADIUS = 15;		// in map units (a tile is 11)
	private static final String[] NAMES = {"kritter/ladybug", "kritter/moth", "kritter/dragonfly"};
	private static final Color[] COLOURS = {new Color(255, 70, 50), new Color(255, 240, 190), new Color(70, 210, 255)};

	/** The colour for this critter, or null when it is something else. Flying ones have the shadow of a rat as first picture, so look at all. */
	static Color critter(Gob g) {
		if (!g.resname().contains("kritter/")) return null;
		Color ret = null;
		for (String n : g.resnames()) {
			if (MapView.deadBody(n)) return null;
			for (int i = 0; i < NAMES.length; i++) if (n.contains(NAMES[i])) ret = COLOURS[i];
		}
		return ret;
	}

	private static boolean hare(Gob g) {
		return g.resname().contains("kritter/hare") && !MapView.deadBody(g.resname());
	}

	/** In the circle that drawradius draws? */
	static boolean inside(Coord c, Coord mid, int radius) {
		double x = (c.x - mid.x) / (radius * 4 * Math.sqrt(0.5)), y = (c.y - mid.y) / (radius * 2 * Math.sqrt(0.5));
		return x * x + y * y <= 1;
	}

	static int alpha(boolean lit) {
		return lit ? 170 : 96;
	}

	static void draw(GOut g, MapView mv, Gob lit) {
		if (!Config.critterAuras) return;
		synchronized (mv.glob.oc) {
			for (Gob gob : mv.glob.oc) {
				if (gob.sc == null) continue;
				Color c = critter(gob);
				if (c == null) continue;
				g.chcolor(c.getRed(), c.getGreen(), c.getBlue(), alpha(gob == lit));
				mv.nudge(g, gob);
				mv.drawradius(g, gob.sc, RADIUS);
			}
		}
		mv.nudge(g, null);
		g.chcolor();
	}

	/** What a right click at this point of the view would use, when no sprite is right under the mouse. The nearest, or null. */
	static Gob at(MapView mv, Coord c, List<Gob> herbs) {
		return Config.clickAuras && c != null ? small(mv, c, herbs) : null;
	}

	private static Gob small(MapView mv, Coord c, List<Gob> herbs) {
		List<Gob> all = new ArrayList<Gob>();
		synchronized (mv.glob.oc) {
			if (Config.show_minimap_profits)
				for (Gob g : herbs) if (g.sc != null && mv.glob.oc.getgob(g.id) == g && inside(c, g.sc, RADIUS)) all.add(g);
			for (Gob g : mv.glob.oc)
				if (g.sc != null && inside(c, g.sc, RADIUS) && (Config.critterAuras && critter(g) != null || Config.showBeast && hare(g))) all.add(g);
		}
		return nearest(all, c);
	}

	/** Whose circle is brighter, because the mouse is in it. The big rings of animals stay as they are. */
	static Gob lit(MapView mv, Coord c, List<Gob> herbs) {
		if (c == null) return null;
		Gob hit = mv.spriteatpos(c);	// a circle wins over a hidden object's box
		if (hit != null && (Config.critterAuras && critter(hit) != null || Config.show_minimap_profits && herbs.contains(hit))) return hit;
		return hit == null ? small(mv, c, herbs) : null;
	}

	private static Gob nearest(List<Gob> all, Coord c) {
		Gob best = null;
		double min = 0;
		for (Gob g : all) {
			double x = c.x - g.sc.x, y = 2 * (c.y - g.sc.y), d = x * x + y * y;
			if (best == null || d < min) {
				best = g;
				min = d;
			}
		}
		return best;
	}
}
