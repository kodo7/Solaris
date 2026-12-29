package haven;

import java.awt.Color;
import java.awt.Font;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Keeps the numbers that pop up over animals and characters when they are hit, and shows their total over the
 * head for as long as you are logged in. The game uses different colours for different kinds of damage, so each
 * colour has its own total. Yellow ones do not count.
 */
class Damage {
	private static final Text.Foundry FONT = new Text.Foundry(new Font("SansSerif", Font.BOLD, 12));

	/** What there is once per account. */
	static class Mine {
		final Map<Integer, Damage> all = new HashMap<Integer, Damage>();
		Glob world = null;
	}

	private static Mine my() {
		return Account.here().own(Mine.class);
	}

	private final int id;
	private final Map<Integer, Integer> sums = new LinkedHashMap<Integer, Integer>();	// colour as the server sends it
	private final Map<Integer, Tex> drawn = new HashMap<Integer, Tex>();
	private Gob gob;
	private Gob.Overlay last;
	private long when;

	private Damage(int id) {
		this.id = id;
	}

	/** Something new is shown on this object. Is it such a number? */
	static synchronized void seen(Gob gob, Gob.Overlay ol) {
		Resource res = ol.res.get();
		if (res == null || !res.name.equals("gfx/fx/score") || ol.sdt == null || ol.sdt.blob.length < 7) return;
		Message m = new Message(0, ol.sdt.blob);			// a copy: the effect itself reads the other one
		int n = m.int32(), flags = m.uint8(), colour = m.uint16();
		if (n == 0 || (flags & 1) != 0 && n > 0) return;		// shown as "+5": won, not lost
		if (yellow(colour)) return;
		if (gob.glob != my().world) {						// logged in again
			my().world = gob.glob;
			my().all.clear();
		}
		Damage d = my().all.get(gob.id);
		if (d == null) my().all.put(gob.id, d = new Damage(gob.id));
		long now = System.currentTimeMillis();
		// out of view and back at once: the server sends the same number again
		if (d.gob != gob && d.last != null && now - d.when < 5000 && d.last.id == ol.id && d.last.sdt.equals(ol.sdt)) {
			d.gob = gob;
			return;
		}
		d.gob = gob;
		d.last = ol;
		d.when = now;
		Integer sum = d.sums.get(colour);
		d.sums.put(colour, (sum == null ? 0 : sum) + n);
		Tex old = d.drawn.remove(colour);
		if (old != null) old.dispose();
	}

	/** The yellow numbers beside the damage are left out: the player does not want them. */
	private static boolean yellow(int colour) {
		return (colour >> 12 & 15) >= 12 && (colour >> 8 & 15) >= 10 && (colour >> 4 & 15) <= 8;
	}

	/** The total of one colour, or 0. */
	static synchronized int total(int id, int colour) {
		Damage d = my().all.get(id);
		Integer sum = d == null ? null : d.sums.get(colour);
		return sum == null ? 0 : sum;
	}

	static void draw(GOut g, MapView mv) {
		if (!Config.showDamage) return;
		List<Damage> list;
		synchronized (Damage.class) {
			if (my().world != mv.glob) return;
			list = new ArrayList<Damage>(my().all.values());
		}
		for (Damage d : list) {
			Gob gob = mv.glob.oc.getgob(d.id);
			if (gob == null || gob.sc == null || d.id == mv.playergob || !fights(gob)) continue;
			Coord c = gob.sc.add(gob.drawoff());
			if (!c.isect(new Coord(-50, 0), mv.sz.add(100, 100))) continue;
			KinInfo kin = gob.getattr(KinInfo.class);
			mv.nudge(g, gob);
			d.draw(g, c.add(0, kin == null ? -40 : -42 - kin.rendered().sz().y));	// over the name
		}
		mv.nudge(g, null);
	}

	private static boolean fights(Gob gob) {
		for (String name : gob.resnames())
			if (name.contains("/kritter/") || name.contains("/borka/")) return true;
		return false;
	}

	private void draw(GOut g, Coord bottom) {
		synchronized (Damage.class) {
			int w = -4, h = 0;
			for (int colour : sums.keySet()) {
				w += tex(colour).sz().x + 4;
				h = Math.max(h, tex(colour).sz().y);
			}
			int x = bottom.x - w / 2;
			g.chcolor(0, 0, 0, 140);
			g.frect(new Coord(x - 4, bottom.y - h - 1), new Coord(w + 8, h + 2));
			g.chcolor();
			for (int colour : sums.keySet()) {
				Tex t = tex(colour);
				g.image(t, new Coord(x, bottom.y - t.sz().y));
				x += t.sz().x + 4;
			}
		}
	}

	private Tex tex(int colour) {
		Tex t = drawn.get(colour);
		if (t == null) {
			Color c = new Color((colour >> 12 & 15) * 17, (colour >> 8 & 15) * 17, (colour >> 4 & 15) * 17);
			t = new TexI(Utils.outline2(FONT.render(String.valueOf(sums.get(colour)), c).img, edge(c)));
			drawn.put(colour, t);
		}
		return t;
	}

	private static Color edge(Color c) {
		return c.getRed() * 3 + c.getGreen() * 6 + c.getBlue() < 500 ? Color.WHITE : Color.BLACK;
	}
}
