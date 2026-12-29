/*
 *  This file is part of the Haven & Hearth game client (Solaris, TrevHaven).
 */

package haven;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Falling leaves (the user, 2026-12-28: "bits of small leaves fall from tree canopies every now
 * and then"): now and then a leafy tree on the screen lets a tiny leaf go from its crown, coloured
 * from that spot of its own picture. It flutters down, turning and drifting with the wind
 * (MapView.sway), lands near the tree's foot, lies there a moment and fades. About one leaf a tree
 * every EVERY seconds, at most MAX at once; every kind of tree. Options > General: Swaying Trees, Plants & Leaves.
 */
public class Leaves {
	static final double EVERY = 20;		// (seconds, on average, for one tree; was 30: "a tad more", the user 2026-12-28)
	static final int MAX = 60;
	static final double FALL_MIN = 9, FALL_MAX = 15;	// (pixels a second)
	static final double LIE = 3.0, FADE = 1.5;	// (seconds on the ground, then fading)
	/** Trees that drop nothing: none (the user, 2026-12-28: "every tree type"; firs and pines drop needles, coloured as theirs). */
	static final String[] NO_LEAVES = { };

	static final class Leaf {
		final Gob tree;
		double x, y;			// from the tree's foot (its sc), in view pixels
		final double ground, speed, amp, freq, phase, spin;
		double t = 0, lying = -1;
		final int r, g, b;

		Leaf(Gob tree, double x, double y, double ground, Color c, Random rnd) {
			this.tree = tree;
			this.x = x;
			this.y = y;
			this.ground = ground;
			speed = FALL_MIN + rnd.nextDouble() * (FALL_MAX - FALL_MIN);
			amp = 2.5 + rnd.nextDouble() * 3.5;
			freq = 0.6 + rnd.nextDouble() * 0.7;
			phase = rnd.nextDouble() * Math.PI * 2;
			spin = 1.5 + rnd.nextDouble() * 2.5;
			double k = 1.05 + rnd.nextDouble() * 0.3;	// (a little lighter than the crown: seen against it and the grass)
			r = Math.min(255, (int) (c.getRed() * k));
			g = Math.min(255, (int) (c.getGreen() * k));
			b = Math.min(255, (int) (c.getBlue() * k));
		}
	}

	private static final List<Leaf> live = new ArrayList<Leaf>();
	private static final Random rnd = new Random();
	private static long last = 0;

	static boolean leafy(Gob g) {
		if (g.swaying() != Gob.SWAY_TREE)
			return (false);
		Resource r = g.getres();
		String n = (r == null) ? "" : r.name;
		for (String s : NO_LEAVES)
			if (n.contains(s))
				return (false);
		return (true);
	}

	/** Each frame, after the world is drawn: new leaves from the trees in view, and every leaf moved and drawn. */
	static void frame(GOut g, MapView mv, List<Sprite.Part> parts) {
		long now = System.nanoTime();
		double dt = (last == 0) ? 0 : Math.min(0.1, (now - last) / 1e9);
		last = now;
		if (!Config.swayTrees) {
			live.clear();
			return;
		}
		if (dt > 0 && live.size() < MAX) {
			double chance = dt / EVERY;
			for (Sprite.Part p : parts) {
				if (!(p instanceof ImageSprite.ImagePart) || !(p.owner instanceof Gob))
					continue;
				ImageSprite.ImagePart ip = (ImageSprite.ImagePart) p;
				if (ip.img.sz.y < 40)				// (the tree, not its shadow)
					continue;
				if (rnd.nextDouble() >= chance)
					continue;
				Gob tree = (Gob) p.owner;
				if (!leafy(tree))
					continue;
				spawn(tree, ip);
				if (live.size() >= MAX) break;
			}
		}
		double t = System.currentTimeMillis() / 1000.0;
		for (Iterator<Leaf> i = live.iterator(); i.hasNext();) {
			Leaf l = i.next();
			if (l.tree.sc == null) { i.remove(); continue; }
			l.t += dt;
			double alpha = 1;
			if (l.lying < 0) {
				double wind = mv.sway(l.tree) / MapView.SWAY;	// (-1 to 1: the same wind as the trees)
				l.y += l.speed * dt;
				l.x += (1.5 + 2.5 * wind) * dt;
				if (l.y >= l.ground) {
					l.y = l.ground;
					l.lying = 0;
				}
			} else {
				l.lying += dt;
				if (l.lying > LIE + FADE) { i.remove(); continue; }
				if (l.lying > LIE) alpha = 1 - (l.lying - LIE) / FADE;
			}
			double fx = (l.lying < 0) ? l.amp * Math.sin(l.t * l.freq * 2 * Math.PI + l.phase) : 0;
			// turning: seen from the side it is thin, flat on it is a small square
			double turn = (l.lying < 0) ? Math.abs(Math.cos(l.t * l.spin + l.phase)) : 1;
			double w = 1.5 + turn * 1.5, h = 2.8 - turn * 1.0;
			mv.nudge(g, l.tree);
			g.chcolor(l.r, l.g, l.b, (int) (235 * alpha));
			g.frectd(l.tree.sc.x + l.x + fx - w / 2, l.tree.sc.y + l.y - h / 2, w, h);
		}
		g.chcolor();
	}

	private static void spawn(Gob tree, ImageSprite.ImagePart ip) {
		java.awt.image.BufferedImage img = ip.img.img;
		int iw = ip.img.sz.x, ih = ip.img.sz.y;
		for (int tries = 0; tries < 8; tries++) {
			int px = (int) (iw * (0.15 + rnd.nextDouble() * 0.7));
			int py = (int) (ih * (0.05 + rnd.nextDouble() * 0.5));		// (the crown: the upper half)
			int argb = img.getRGB(px, py);
			if ((argb >>> 24) < 200)
				continue;
			Coord at = ip.ul.add(px, py);
			Leaf l = new Leaf(tree, at.x - tree.sc.x, at.y - tree.sc.y, rnd.nextDouble() * 6 - 2, new Color(argb), rnd);
			if (l.y >= l.ground - 10) return;			// (too low to fall: try another tree)
			live.add(l);
			return;
		}
	}
}
