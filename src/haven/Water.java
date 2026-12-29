/*
 *  This file is part of the Haven & Hearth game client (Solaris, TrevHaven).
 */

package haven;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import javax.media.opengl.GL;

/**
 * Water that is alive (the user, 2026-12-28): two things drawn over water tiles, the tiles' own
 * art left as it is.
 *
 *   streaks   short faint lines of light, gently curved and a little tilted, appearing at random
 *             spots (STREAKS a second for each tile of sea, fewer on lakes and rivers), drifting
 *             right with the wind (as the leaves do) and wobbling, each for 1.8 to 3.5 seconds.
 *             (In place of the first tries' light patches, which looked like a grid: the user.)
 *   glints    tiny white-blue specks blinking on and off at random spots (GLINTS a second for each
 *             tile of sea, fewer on fresh water), each LIFE_MIN to LIFE_MAX seconds; some a small
 *             cross.
 *
 * Both fade at night (the world's ambient darkness: Glob.amblight). Options > General: Water Shimmer.
 */
public class Water {
	static final double GLINTS = 0.09, LIFE_MIN = 0.5, LIFE_MAX = 1.2;
	static final double STREAKS = 0.35, STREAK_ALPHA = 0.22, DRIFT = 3;	// (DRIFT: view pixels a second)
	static final int MAX_GLINTS = 120, MAX_STREAKS = 400;

	static final class Streak {
		final double wx, wy, born, life, len, phase, tilt;

		Streak(double wx, double wy, double born, double life, double len, double phase, double tilt) {
			this.wx = wx; this.wy = wy; this.born = born; this.life = life; this.len = len; this.phase = phase; this.tilt = tilt;
		}
	}

	private static final List<Streak> streaks = new ArrayList<Streak>();

	static final class Glint {
		final double wx, wy;		// where, in map units
		final double born, life;
		final boolean cross;

		Glint(double wx, double wy, double born, double life, boolean cross) {
			this.wx = wx; this.wy = wy; this.born = born; this.life = life; this.cross = cross;
		}
	}

	private static final List<Glint> glints = new ArrayList<Glint>();
	private static final Random rnd = new Random();
	private static long last = 0;
	private static double dt = 0, now = 0, day = 1;

	/** Once a frame, before the tiles: the time, and how light it is. */
	static void begin(MapView mv) {
		long n = System.nanoTime();
		dt = (last == 0) ? 0 : Math.min(0.1, (n - last) / 1e9);
		last = n;
		now = System.currentTimeMillis() / 1000.0 % 100000;
		java.awt.Color amb = mv.glob.amblight;
		double dark = (amb == null || Config.nightvision) ? 0 : amb.getAlpha() / 255.0;
		day = Math.max(0, 1 - dark);
		if (!Config.waterShimmer) { glints.clear(); streaks.clear(); }
	}

	/** How strong it is on this kind of water (MCache.waterAt): fresh shallow, fresh deep, shallow sea, sea. */
	private static double strength(int kind) {
		return (kind == 1 ? 0.55 : kind == 2 ? 0.7 : kind == 3 ? 0.8 : 1.0);
	}

	/** How many glints on this kind of water: few on lakes and rivers ("the rivers look a bit too sparkly": the user). */
	private static double glintsOn(int kind) {
		return (kind == 1 ? 0.25 : kind == 2 ? 0.35 : kind == 3 ? 0.8 : 1.0);
	}

	/** One water tile, just drawn at sc (its top corner, in view pixels): now and then a streak or a glint starts on it. */
	static void tile(GOut g, MCache map, Coord tc, Coord sc) {
		if (!Config.waterShimmer) return;
		int kind = map.waterAt(tc);
		if (kind == 0) return;
		double st = strength(kind);
		double wx = tc.x * MCache.tileSize.x, wy = tc.y * MCache.tileSize.y, T = MCache.tileSize.x;
		if (dt > 0 && streaks.size() < MAX_STREAKS && rnd.nextDouble() < STREAKS * st * dt) {
			streaks.add(new Streak(wx + rnd.nextDouble() * T, wy + rnd.nextDouble() * T, now, 1.8 + rnd.nextDouble() * 1.7,
					4 + rnd.nextInt(7), rnd.nextDouble() * 2 * Math.PI, (rnd.nextDouble() - 0.5) * 0.3));
		}
		if (dt > 0 && glints.size() < MAX_GLINTS && rnd.nextDouble() < GLINTS * glintsOn(kind) * day * dt) {
			glints.add(new Glint(wx + rnd.nextDouble() * T, wy + rnd.nextDouble() * T, now,
					LIFE_MIN + rnd.nextDouble() * (LIFE_MAX - LIFE_MIN), rnd.nextDouble() < 0.25));
		}
	}

	/** After the tiles: the streaks and glints, where they are on the screen now (oc: the map's offset). */
	static void glints(GOut g, Coord oc) {
		if (!streaks.isEmpty()) streaks(g, oc);
		if (glints.isEmpty()) return;
		for (Iterator<Glint> it = glints.iterator(); it.hasNext();) {
			Glint l = it.next();
			double a = (now - l.born) / l.life;
			if (a < 0 || a > 1) { it.remove(); continue; }
			double al = Math.pow(Math.sin(a * Math.PI), 2) * 0.5 * day;	// (0.85 at first, then 0.65; toned down twice by the user)
			double x = Math.floor(2 * (l.wx - l.wy) + oc.x), y = Math.floor(l.wx + l.wy + oc.y);
			g.chcolor(235, 248, 255, (int) (al * 255));
			g.frectd(x, y, 1, 1);
			if (l.cross) {
				g.chcolor(235, 248, 255, (int) (al * 0.45 * 255));
				g.frectd(x - 1, y, 1, 1); g.frectd(x + 1, y, 1, 1);
				g.frectd(x, y - 1, 1, 1); g.frectd(x, y + 1, 1, 1);
			}
		}
		g.chcolor();
	}

	private static void streaks(GOut g, Coord oc) {
		GL gl = g.gl;
		double fade = 0.3 + 0.7 * day;
		g.texsel(-1);
		gl.glEnable(GL.GL_LINE_SMOOTH);
		gl.glLineWidth(1f);
		for (Iterator<Streak> it = streaks.iterator(); it.hasNext();) {
			Streak l = it.next();
			double age = now - l.born, a = age / l.life;
			if (a < 0 || a > 1) { it.remove(); continue; }
			double s = Math.sin(a * Math.PI);
			double al = s * s * STREAK_ALPHA * fade;
			double L = l.len * (0.6 + 0.4 * s);
			double cx = 2 * (l.wx - l.wy) + oc.x + age * DRIFT + g.ul.x, cy = l.wx + l.wy + oc.y + g.ul.y;
			int n = Math.max(2, (int) Math.round(L));
			gl.glBegin(GL.GL_LINE_STRIP);
			for (int k = 0; k < n; k++) {
				double f = k / (double) (n - 1), dx = f * L - L / 2;
				double y = cy + dx * l.tilt + 0.9 * Math.sin(f * Math.PI * 1.6 + l.phase + age * 1.5);
				gl.glColor4f(220 / 255f, 240 / 255f, 1f, (float) (al * (0.45 + 0.55 * Math.sin(f * Math.PI))));
				gl.glVertex2d(cx + dx, y);
			}
			gl.glEnd();
		}
		gl.glDisable(GL.GL_LINE_SMOOTH);
		g.chcolor();
	}
}
