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
 * Glowing embers rising from fires (the user, 2026-12-29: "like when leaves fall from trees"):
 * every light (anything with a Lumin: fires, torches, kilns) now and then lets a tiny spark go. It
 * rises, wavering and drifting with the trees' wind (MapView.sway), cools from yellow to red and
 * fades. Added light (not paint), brighter in the dark, so drawn after the darkness, in its place
 * (as LightMood.glows). With Lighting Mood (Options > Video).
 */
public class Embers {
	static final double RATE = 3.0;				// (sparks a second from one light, on average)
	static final int MAX = 150;
	static final double RISE_MIN = 14, RISE_MAX = 26;	// (pixels a second)
	static final double LIFE_MIN = 1.1, LIFE_MAX = 2.2;	// (seconds)

	static final class Ember {
		final Gob gob;
		double x, y;				// from the light's middle, in view pixels
		final double rise, life, amp, freq, phase, size, flick;
		double t = 0;
		final boolean blue;		// (a hearth fire's: blue, like its flame; the user 2026-12-29)

		Ember(Gob gob, Random rnd) {
			this.gob = gob;
			blue = hearth(gob);
			x = rnd.nextDouble() * 8 - 4;
			y = -2 - rnd.nextDouble() * 6;
			rise = RISE_MIN + rnd.nextDouble() * (RISE_MAX - RISE_MIN);
			life = LIFE_MIN + rnd.nextDouble() * (LIFE_MAX - LIFE_MIN);
			amp = 1.5 + rnd.nextDouble() * 2.5;
			freq = 0.8 + rnd.nextDouble() * 1.2;
			phase = rnd.nextDouble() * Math.PI * 2;
			size = 1.4 + rnd.nextDouble() * 0.9;
			flick = 6 + rnd.nextDouble() * 8;
		}
	}

	private static final List<Ember> live = new ArrayList<Ember>();
	private static final Random rnd = new Random();
	private static long last = 0;

	/** What gives off sparks: a fire, a bonfire, a hearth fire (the user, 2026-12-29: "only fires for now"). */
	static final String[] FIRES = { "gfx/terobjs/pow", "gfx/terobjs/bonfire", "gfx/terobjs/hearth" };

	static boolean hearth(Gob gob) {
		for (String n : gob.resnames())
			if (n.startsWith("gfx/terobjs/hearth"))
				return (true);
		return (false);
	}

	static boolean fire(Gob gob) {
		for (String n : gob.resnames())
			for (String f : FIRES)
				if (n.startsWith(f))
					return (true);
		return (false);
	}

	/** Each frame, after the darkness and the firelight, in their place (offx, offy as theirs); darkness 0 to 1. */
	static void frame(GOut g, MapView mv, OCache oc, double offx, double offy, double darkness) {
		long now = System.nanoTime();
		double dt = (last == 0) ? 0 : Math.min(0.1, (now - last) / 1e9);
		last = now;
		if (!Config.lightMood || oc == null) {
			live.clear();
			return;
		}
		if (dt > 0 && live.size() < MAX) {
			double chance = dt * RATE;
			synchronized (oc) {
				for (Gob gob : oc) {
					Lumin gl = (gob.sc == null) ? null : gob.getattr(Lumin.class);
					if (gl == null || gl.sz <= 0) continue;		// (size 0: the server's "no light", a fire gone out; the user 2026-12-29: an unlit kiln)
					if (rnd.nextDouble() >= chance) continue;
					if (!fire(gob)) continue;		// (fires only: not ovens, kilns, crucibles or people; the user 2026-12-29)
					live.add(new Ember(gob, rnd));
					if (live.size() >= MAX) break;
				}
			}
		}
		if (live.isEmpty()) return;
		double bright = 0.45 + 0.55 * Math.max(0, Math.min(1, darkness));	// (faint by day, bright at night)
		GL gl = g.gl;
		gl.glBlendFunc(GL.GL_SRC_ALPHA, GL.GL_ONE);			// (added: light, not paint)
		for (Iterator<Ember> i = live.iterator(); i.hasNext();) {
			Ember e = i.next();
			Lumin lum = e.gob.getattr(Lumin.class);
			if (e.gob.sc == null || lum == null || lum.sz <= 0) { i.remove(); continue; }
			e.t += dt;
			if (e.t >= e.life) { i.remove(); continue; }
			double wind = mv.sway(e.gob) / MapView.SWAY;	// (-1 to 1: the same wind as the trees)
			e.y -= e.rise * dt;
			e.x += (1.0 + 3.0 * wind) * dt;
			double k = e.t / e.life;			// (0 new, 1 gone)
			double fade = Math.min(1, e.t / 0.15) * (k < 0.55 ? 1 : 1 - (k - 0.55) / 0.45);
			double tw = 0.75 + 0.25 * Math.sin(e.t * e.flick + e.phase);	// (twinkle)
			int r, gr, b;
			if (e.blue) {			// (pale blue, cooling to deep blue)
				r = (int) (170 - 120 * k); gr = (int) (220 - 110 * k); b = 255;
			} else {			// (yellow, cooling to red)
				r = 255; gr = (int) (225 - 135 * k); b = (int) (120 - 90 * k);
			}
			g.chcolor(r, gr, b, (int) Math.max(0, Math.min(255, 255 * fade * tw * bright)));
			double cx = e.gob.sc.x + Math.floor(e.gob.nudgex + offx + 0.5 + 1e-6) + lum.off.x;
			double cy = e.gob.sc.y + Math.floor(e.gob.nudgey + offy + 0.5 + 1e-6) + lum.off.y;
			double fx = e.amp * Math.sin(e.t * e.freq * 2 * Math.PI + e.phase);
			double s = e.size * (1 - 0.35 * k);
			g.frectd(cx + e.x + fx - s / 2, cy + e.y - s / 2, s, s);
		}
		gl.glBlendFunc(GL.GL_SRC_ALPHA, GL.GL_ONE_MINUS_SRC_ALPHA);
		g.chcolor();
	}
}
