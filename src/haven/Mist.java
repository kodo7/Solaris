/*
 *  This file is part of the Haven & Hearth game client (Solaris, TrevHaven).
 */

package haven;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Morning mist (the user, 2026-12-29): around dawn, soft pale patches of haze rise over lakes and
 * rivers, drift slowly with the wind and fade, and are gone by mid-morning. Drawn over the ground,
 * under objects and the darkness. With Lighting Mood (Options > Video).
 *
 * How much by the game's hour (Glob.ast.dt): none before 3:30, growing to full at 5:00, full until
 * 7:00, gone by 9:30.
 */
public class Mist {
	static final double RATE = 0.018;			// (new patches a second for one tile of fresh water, at full)
	static final int MAX = 90;
	static final double ALPHA = 0.06, DRIFT = 2.5;	// (ALPHA was 0.16, then 0.10: "still too intense and thick", the user 2026-12-29; RATE and MAX about halved, patches larger)		// (DRIFT: view pixels a second)

	static final class Puff {
		final double wx, wy, life, w, h, vy;
		double t = 0;

		Puff(double wx, double wy, Random rnd) {
			this.wx = wx; this.wy = wy;
			life = 18 + rnd.nextDouble() * 14;
			w = 70 + rnd.nextDouble() * 70;
			h = w * (0.4 + rnd.nextDouble() * 0.15);
			vy = (rnd.nextDouble() - 0.5) * 1.0;
		}
	}

	private static final List<Puff> live = new ArrayList<Puff>();
	private static final Random rnd = new Random();
	private static long last = 0;
	private static double dt = 0, much = 0;
	private static TexI tex = null;

	/** How much mist at this time of day (0 to 1 from midnight). */
	static double much(double dayTime) {
		double h = ((dayTime % 1) + 1) % 1 * 24;
		if (h < 3.5 || h > 9.5) return (0);
		if (h < 5) return (smooth((h - 3.5) / 1.5));
		if (h <= 7) return (1);
		return (1 - smooth((h - 7) / 2.5));
	}

	private static double smooth(double u) {
		return (u * u * (3 - 2 * u));
	}

	/** Once a frame, before the tiles. */
	static void begin(MapView mv) {
		long n = System.nanoTime();
		dt = (last == 0) ? 0 : Math.min(0.1, (n - last) / 1e9);
		last = n;
		boolean on = Config.lightMood && !Rain.indoors() && mv.glob.ast != null;
		much = on ? much(mv.glob.ast.dt) : 0;
		if (!on) live.clear();
	}

	/** One tile, just drawn: now and then a patch of mist starts over fresh water. */
	static void tile(MCache map, Coord tc) {
		if (much <= 0 || dt <= 0 || live.size() >= MAX) return;
		int w = map.waterAt(tc);
		if (w != 1 && w != 2) return;				// (lakes and rivers)
		if (rnd.nextDouble() >= RATE * much * dt) return;
		double T = MCache.tileSize.x;
		live.add(new Puff(tc.x * T + rnd.nextDouble() * T, tc.y * MCache.tileSize.y + rnd.nextDouble() * T, rnd));
	}

	private static TexI tex() {
		if (tex == null) {
			int sz = 64;
			BufferedImage img = new BufferedImage(sz, sz, BufferedImage.TYPE_INT_ARGB);
			for (int y = 0; y < sz; y++)
				for (int x = 0; x < sz; x++) {
					double dx = (x - sz / 2.0 + 0.5) / (sz / 2.0), dy = (y - sz / 2.0 + 0.5) / (sz / 2.0);
					double d = Math.min(1, Math.sqrt(dx * dx + dy * dy));
					double u = 1 - d;
					double a = u * u * (3 - 2 * u);
					img.setRGB(x, y, ((int) (a * 255) << 24) | (226 << 16) | (233 << 8) | 240);
				}
			tex = new TexI(img);
		}
		return (tex);
	}

	/** After the tiles, before objects (oc: the map's offset). */
	static void draw(GOut g, Coord oc) {
		if (live.isEmpty()) return;
		TexI t = tex();
		for (Iterator<Puff> i = live.iterator(); i.hasNext();) {
			Puff p = i.next();
			p.t += dt;
			if (p.t >= p.life) { i.remove(); continue; }
			double k = p.t / p.life;
			double fade = Math.sin(k * Math.PI);
			double al = fade * fade * ALPHA * Math.max(much, 0.15);
			double grow = 0.8 + 0.3 * k;
			double w = p.w * grow, h = p.h * grow;
			double x = 2 * (p.wx - p.wy) + oc.x + p.t * DRIFT - w / 2 + g.ul.x;
			double y = p.wx + p.wy + oc.y + p.t * p.vy - h / 2 + g.ul.y;
			g.chcolor(255, 255, 255, (int) (al * 255));
			t.render(g, new Coord((int) x, (int) y), Coord.z, new Coord(64, 64), new Coord((int) w, (int) h));
		}
		g.chcolor();
	}
}
