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
 * Rain (the user, 2026-12-29), to look at only. The server says when it rains (its weather: every
 * couple of hours, for 7 to 10 minutes; RootWidget's "rain" message sets server). :rain in the
 * console (":" opens it) still starts or stops it on this screen alone, to look at it. Options >
 * Video, Rain, turns it off (and its sound: Ambience).
 *
 *   streaks   thin light lines falling fast at a slight slant with the wind (+x, as the leaves),
 *             each landing at a random spot on the screen with a small splash
 *   tint      the world a little darker and greyer while it rains
 *
 * It fades in and out over FADE seconds, and is never drawn indoors or below ground (the same
 * test as the ambience: Ambience.INDOORS).
 */
public class Rain {
	static final double FADE = 6;
	/** Streaks for each screen pixel at full rain (about 500 on a 1200 x 800 view). */
	static final double DENSITY = 1.0 / 1900;
	static final int MAX = 900;

	static boolean on = false;		// (:rain, this screen only)
	static volatile boolean server = false;	// (the server's weather)
	static double level = 0;		// 0 none, 1 full
	private static long last = 0;
	private static final Random rnd = new Random();

	static final class Drop {
		double x, y, vy, len, alpha, ground;
	}

	/** A splash: where on the ground it is (view pixels: m2s of the map), so it stays put as the camera moves. */
	static final class Splash {
		double vx, vy, age;
	}

	private static final List<Drop> drops = new ArrayList<Drop>();
	private static final List<Splash> splashes = new ArrayList<Splash>();

	static {
		Console.setscmd("rain", new Console.Command() {
			public void run(Console cons, String[] args) {
				if (args.length > 1) on = args[1].equals("on");
				else on = !on;
			}
		});
	}

	/** Loaded with the map (so :rain is there once the world is). */
	static void init() {
	}

	static boolean indoors() {
		String sm = Account.serverMusic();
		if (sm != null)
			for (String n : Ambience.INDOORS)
				if (n.equals(sm)) return (true);
		return (false);
	}

	/**
	 * Once a frame, over the world. sz: the screen's size. (ax, ay): where the ground's view pixel 0,0 is
	 * on the screen now, and scale its zoom, so a point of the ground is at ax + scale * v (the user,
	 * 2026-12-29: the splashes went along with the player as they walked).
	 */
	static void frame(GOut g, Coord sz, double ax, double ay, double scale) {
		long now = System.nanoTime();
		double dt = (last == 0) ? 0 : Math.min(0.1, (now - last) / 1e9);
		last = now;
		boolean want = (on || server) && Config.showRain && !indoors();
		level = Math.max(0, Math.min(1, level + (want ? dt : -dt) / FADE));
		if (level <= 0) {
			drops.clear();
			splashes.clear();
			return;
		}
		// the tint
		g.chcolor(40, 48, 62, (int) (60 * level));
		g.frect(Coord.z, sz);
		g.chcolor();
		// new streaks, as many as the rain is heavy
		int want_n = Math.min(MAX, (int) (sz.x * sz.y * DENSITY * level));
		while (drops.size() < want_n) drops.add(drop(sz, true));
		while (drops.size() > want_n) drops.remove(drops.size() - 1);
		GL gl = g.gl;
		g.texsel(-1);
		gl.glEnable(GL.GL_LINE_SMOOTH);
		gl.glLineWidth(1f);
		gl.glBegin(GL.GL_LINES);
		for (int i = 0; i < drops.size(); i++) {
			Drop d = drops.get(i);
			d.y += d.vy * dt;
			d.x += d.vy * 0.22 * dt;
			if (d.y >= d.ground) {				// landed: a splash, and a new streak from the top
				if (splashes.size() < 300) {
					Splash s = new Splash();
					s.vx = (d.x - ax) / scale; s.vy = (d.ground - ay) / scale;
					splashes.add(s);
				}
				drops.set(i, drop(sz, false));
				continue;
			}
			double dx = d.len * 0.22, a = d.alpha * level;
			gl.glColor4f(0.80f, 0.84f, 0.92f, 0f);
			gl.glVertex2d(d.x - dx + g.ul.x, d.y - d.len + g.ul.y);
			gl.glColor4f(0.80f, 0.84f, 0.92f, (float) a);
			gl.glVertex2d(d.x + g.ul.x, d.y + g.ul.y);
		}
		// the splashes: a little crown of two short lines, gone in SPLASH seconds
		for (Iterator<Splash> it = splashes.iterator(); it.hasNext();) {
			Splash s = it.next();
			s.age += dt;
			if (s.age > 0.25) { it.remove(); continue; }
			double t = s.age / 0.25, r = 1.5 + t * 3, a = (1 - t) * 0.5 * level;
			double x = ax + scale * s.vx, y = ay + scale * s.vy;
			gl.glColor4f(0.85f, 0.88f, 0.95f, (float) a);
			gl.glVertex2d(x - 1 + g.ul.x, y + g.ul.y);
			gl.glVertex2d(x - r + g.ul.x, y - r * 0.8 + g.ul.y);
			gl.glVertex2d(x + 1 + g.ul.x, y + g.ul.y);
			gl.glVertex2d(x + r + g.ul.x, y - r * 0.8 + g.ul.y);
		}
		gl.glEnd();
		gl.glDisable(GL.GL_LINE_SMOOTH);
		g.chcolor();
	}

	/** A streak: anywhere on the screen to start with, else from just above it; landing somewhere on it. */
	private static Drop drop(Coord sz, boolean anywhere) {
		Drop d = new Drop();
		d.x = rnd.nextDouble() * (sz.x + 200) - 200;
		d.ground = rnd.nextDouble() * sz.y;
		d.y = anywhere ? rnd.nextDouble() * d.ground : -rnd.nextDouble() * 120;
		d.vy = 620 + rnd.nextDouble() * 220;
		d.len = 12 + rnd.nextDouble() * 10;
		d.alpha = 0.22 + rnd.nextDouble() * 0.25;
		return (d);
	}
}
