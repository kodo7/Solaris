/*
 *  This file is part of the Haven & Hearth game client (Solaris, TrevHaven).
 */

package haven;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * A tile mined through (the user, 2026-12-31: "something a bit more subtle"): when a rock tile
 * turns into mine floor (MCache, as the server sends the changed part of the map), a light haze of
 * dust rises over that tile and settles within about a second, and two or three pebbles hop out and
 * settle. Seen by everyone nearby, not only the miner. No shake.
 */
public class MineDust {
	static final int DUST = 16, MAX_BURSTS = 12;
	/** More rock turned to floor than this in one map update is not mining (a cave-in undone, a developer's tool): no dust. */
	static final int MASS_CHANGE = 6;

	static final class Bit {
		final boolean pebble;
		double x, y, vx, vy, t = 0;
		final double life, size, ground;
		int bounces = 0;
		final int r, g, b;

		Bit(boolean pebble, double x, double y, double vx, double vy, double life, double size, double ground, int grey) {
			this.pebble = pebble;
			this.x = x; this.y = y; this.vx = vx; this.vy = vy;
			this.life = life; this.size = size; this.ground = ground;
			r = grey; g = grey - 7; b = grey - 13;
		}
	}

	static final class Burst {
		final Coord tc;
		final List<Bit> bits = new ArrayList<Bit>();

		Burst(Coord tc) { this.tc = tc; }
	}

	private static final List<Burst> live = new ArrayList<Burst>();
	private static final List<Coord> fresh = new ArrayList<Coord>();
	private static final Random rnd = new Random();
	private static long last = 0;

	/** A tile just mined through (from the network: drawn from the next frame). */
	static void add(Coord tc) {
		synchronized (fresh) {
			if (fresh.size() < MAX_BURSTS) fresh.add(tc);
		}
	}

	/** Whether this tile change is a wall mined into floor. */
	static boolean mined(String was, String now) {
		if (was == null || now == null) return (false);
		return ((was.startsWith("gfx/tiles/nil") || was.startsWith("gfx/tiles/mountain")) && now.startsWith("gfx/tiles/floor-mine"));
	}

	private static Burst burst(Coord tc) {
		Burst bu = new Burst(tc);
		double hw = MCache.tileSize.x * 0.4, hh = MCache.tileSize.y * 0.4;	// (in map units: within the tile)
		for (int i = 0; i < DUST; i++) {
			double u = rnd.nextDouble() * 2 - 1, v = rnd.nextDouble() * 2 - 1;
			Coord off = MapView.m2s(new Coord((int) Math.round(u * hw), (int) Math.round(v * hh)));
			bu.bits.add(new Bit(false, off.x, off.y, (rnd.nextDouble() - 0.5) * 5, -1 - rnd.nextDouble() * 3,
					0.9 + rnd.nextDouble() * 0.6, 1 + rnd.nextDouble(), 0, rnd.nextBoolean() ? 154 : 133));
		}
		int n = 2 + rnd.nextInt(2);
		for (int i = 0; i < n; i++) {
			double a = rnd.nextDouble() * Math.PI * 2;
			double x = (rnd.nextDouble() - 0.5) * 10;
			bu.bits.add(new Bit(true, x, -3, Math.cos(a) * (4 + rnd.nextDouble() * 6), -5 - rnd.nextDouble() * 5,
					1.2 + rnd.nextDouble() * 0.6, 1, Math.sin(a) * 3 + 1 + rnd.nextDouble() * 3, 110 + rnd.nextInt(20)));
		}
		return (bu);
	}

	/** Each frame, after the world is drawn (oc: the map's offset on the screen). */
	static void frame(GOut g, MapView mv, Coord oc) {
		long now = System.nanoTime();
		double dt = (last == 0) ? 0 : Math.min(0.1, (now - last) / 1e9);
		last = now;
		synchronized (fresh) {
			for (Coord tc : fresh)
				if (live.size() < MAX_BURSTS) live.add(burst(tc));
			fresh.clear();
		}
		if (live.isEmpty()) return;
		mv.nudge(g, null);
		for (Iterator<Burst> bi = live.iterator(); bi.hasNext();) {
			Burst bu = bi.next();
			Coord mid = MapView.m2s(bu.tc.mul(MCache.tileSize).add(MCache.tileSize.div(2))).add(oc);
			for (Iterator<Bit> i = bu.bits.iterator(); i.hasNext();) {
				Bit b = i.next();
				b.t += dt;
				if (b.t >= b.life) { i.remove(); continue; }
				double alpha;
				if (b.pebble) {
					if (b.bounces < 2) {
						b.vy += 60 * dt;
						b.x += b.vx * dt;
						b.y += b.vy * dt;
						if (b.y >= b.ground) { b.y = b.ground; b.vy = -b.vy * 0.3; b.vx *= 0.4; b.bounces++; }
					}
					alpha = Math.min(1, (b.life - b.t) / 0.4);
					g.chcolor(b.r, b.g, b.b, (int) (255 * alpha));
					g.frectd(mid.x + b.x, mid.y + b.y, 1, 1);
				} else {
					b.x += b.vx * dt;
					b.y += b.vy * dt;
					b.vx *= Math.pow(0.2, dt);
					b.vy *= Math.pow(0.3, dt);
					double u = b.t / b.life;
					alpha = 0.38 * (1 - u) * (u < 0.15 ? u / 0.15 : 1);	// (it rises in, then thins away)
					double s = b.size + u * 2;
					g.chcolor(b.r, b.g, b.b, (int) (255 * alpha));
					g.frectd(mid.x + b.x - s / 2, mid.y + b.y - s / 2, s, s);
				}
			}
			if (bu.bits.isEmpty()) bi.remove();
		}
		g.chcolor();
	}
}
