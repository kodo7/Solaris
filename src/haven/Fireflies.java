/*
 *  This file is part of the Haven & Hearth game client (Solaris, TrevHaven).
 */

package haven;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import javax.media.opengl.GL;

/**
 * Fireflies (the user, 2026-12-29): on dark nights outdoors, tiny yellow-green lights drift low
 * over grass, heath, moor and forest floor, more over marsh and fresh water. Each wanders slowly,
 * blinks on and off, and after a while fades. Added light, drawn after the darkness, so they glow.
 * With Lighting Mood (Options > Video).
 */
public class Fireflies {
	static final double LAND = 0.00075, WET = 0.003;	// (halved, with MAX: the user 2026-12-29)	// (new ones a second for one tile)
	static final int MAX = 25;
	static final double SPEED = 7;				// (view pixels a second)

	static final class Fly {
		final double wx, wy;		// where it started, in map units
		double dx, dy, vx, vy;		// how far it has wandered, in view pixels, and its way
		final double h, life, on, off, phase;
		double t = 0;

		Fly(double wx, double wy, Random rnd) {
			this.wx = wx; this.wy = wy;
			h = 6 + rnd.nextDouble() * 14;
			life = 10 + rnd.nextDouble() * 8;
			on = 0.6 + rnd.nextDouble() * 0.6;
			off = 0.8 + rnd.nextDouble() * 1.7;
			phase = rnd.nextDouble() * (on + off);
			double a = rnd.nextDouble() * Math.PI * 2;
			vx = Math.cos(a) * SPEED; vy = Math.sin(a) * SPEED * 0.5;
		}
	}

	private static final List<Fly> live = new ArrayList<Fly>();
	private static final Random rnd = new Random();
	private static long last = 0;
	private static double dt = 0, dark = 0;
	private static boolean active = false;
	private static TexI halo = null;

	/** Once a frame, before the tiles. */
	static void begin(MapView mv) {
		long n = System.nanoTime();
		dt = (last == 0) ? 0 : Math.min(0.1, (n - last) / 1e9);
		last = n;
		java.awt.Color amb = mv.glob.amblight;
		dark = (amb == null) ? 0 : amb.getAlpha() / 255.0;
		active = Config.lightMood && !Rain.indoors();
		if (!active) live.clear();
	}

	/** One tile, just drawn: now and then a firefly starts over it, on a dark night. */
	static void tile(MCache map, Coord tc) {
		if (!active || dt <= 0 || dark < 0.3 || live.size() >= MAX) return;
		double rate = rate(map, tc);
		if (rate <= 0 || rnd.nextDouble() >= rate * dt) return;
		double T = MCache.tileSize.x;
		live.add(new Fly(tc.x * T + rnd.nextDouble() * T, tc.y * MCache.tileSize.y + rnd.nextDouble() * T, rnd));
	}

	private static double rate(MCache map, Coord tc) {
		int w = map.waterAt(tc);
		if (w == 1 || w == 2) return (WET);			// (lakes and rivers, not the sea)
		if (w != 0) return (0);
		int tn = map.gettilen(tc);
		if (tn < 0) return (0);
		String n = map.setnames[tn];
		if (n == null) return (0);
		if (n.startsWith("gfx/tiles/swamp") || n.startsWith("gfx/tiles/bog") || n.startsWith("gfx/tiles/fen")) return (WET);
		if (n.startsWith("gfx/tiles/grass") || n.startsWith("gfx/tiles/heath") || n.startsWith("gfx/tiles/moor")
				|| n.startsWith("gfx/tiles/wald") || n.startsWith("gfx/tiles/dwald")) return (LAND);
		return (0);
	}

	private static TexI halo() {
		if (halo == null) {
			int sz = 16;
			BufferedImage img = new BufferedImage(sz, sz, BufferedImage.TYPE_INT_ARGB);
			for (int y = 0; y < sz; y++)
				for (int x = 0; x < sz; x++) {
					double dx = (x - sz / 2.0 + 0.5) / (sz / 2.0), dy = (y - sz / 2.0 + 0.5) / (sz / 2.0);
					double d = Math.min(1, Math.sqrt(dx * dx + dy * dy));
					double a = Math.pow(1 - d, 2);
					img.setRGB(x, y, ((int) (a * 255) << 24) | (200 << 16) | (255 << 8) | 110);
				}
			halo = new TexI(img);
		}
		return (halo);
	}

	/** After the darkness, where the tiles are (oc: the map's offset). */
	static void draw(GOut g, Coord oc) {
		if (live.isEmpty()) return;
		double bright = Math.max(0, Math.min(1, (dark - 0.2) / 0.4));
		GL gl = g.gl;
		gl.glBlendFunc(GL.GL_SRC_ALPHA, GL.GL_ONE);			// (added: light, not paint)
		TexI t = halo();
		for (Iterator<Fly> i = live.iterator(); i.hasNext();) {
			Fly f = i.next();
			f.t += dt;
			if (f.t >= f.life) { i.remove(); continue; }
			// a slow wander: its way turns a little at random
			double turn = (rnd.nextDouble() - 0.5) * 3.0 * dt;
			double c = Math.cos(turn), s = Math.sin(turn);
			double nvx = f.vx * c - f.vy * 2 * s, nvy = (f.vx * s) / 2 + f.vy * c;
			f.vx = nvx; f.vy = nvy;
			f.dx += f.vx * dt; f.dy += f.vy * dt;
			double cyc = (f.t + f.phase) % (f.on + f.off);
			double blink = (cyc < f.on) ? Math.sin(cyc / f.on * Math.PI) : 0;
			double fade = Math.min(1, f.t / 1.5) * Math.min(1, (f.life - f.t) / 1.5);
			double al = blink * fade * bright;
			if (al <= 0.01) continue;
			double x = 2 * (f.wx - f.wy) + oc.x + f.dx + g.ul.x;
			double y = f.wx + f.wy + oc.y + f.dy - f.h + 0.6 * Math.sin(f.t * 2 + f.phase) + g.ul.y;
			g.chcolor(255, 255, 255, (int) (al * 150));
			t.render(g, new Coord((int) x - 8, (int) y - 8), Coord.z, new Coord(16, 16), new Coord(16, 16));
			g.chcolor(235, 255, 150, (int) (al * 255));
			g.frectd(x - 1 - g.ul.x, y - 1 - g.ul.y, 2, 2);
		}
		gl.glBlendFunc(GL.GL_SRC_ALPHA, GL.GL_ONE_MINUS_SRC_ALPHA);
		g.chcolor();
	}
}
