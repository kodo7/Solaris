package haven;

import java.awt.event.KeyEvent;
import java.util.HashMap;
import java.util.Map;

/** Picks up the closest herb, or goes after the closest small animal, whichever is nearer (the F key). */
class PickNearest {
	private static final String CRITTERS = ".*/kritter/(ladybug|moth|dragonfly|hare|frog|rat/body)\\b.*";
	private static final long SKIP = 30000;
	private static int held = KeyEvent.VK_UNDEFINED;		// the key that is still down

	/** What there is once per account. */
	static class Mine {
		Errand last = null;
		int target = -1;
		Map<Integer, Long> skip = new HashMap<Integer, Long>();		// could not get these a moment ago
	}

	static void release(KeyEvent ev) {
		if (KeyBinding.Key.of(ev).code == held) held = KeyEvent.VK_UNDEFINED;
	}

	static boolean critter(Gob g) {
		if (!g.resname().contains("kritter/")) return false;
		boolean ret = false;
		for (String n : g.resnames()) {
			if (MapView.deadBody(n) || n.contains("/dead")) return false;
			if (n.matches(CRITTERS)) ret = true;
		}
		return ret;
	}

	/** Once per press: a key that is held down keeps coming. */
	static void press(UI ui, int key) {
		if (held == key) return;
		held = key;
		MapView mv = ui.mainview;
		Gob me = mv == null ? null : mv.glob.oc.getgob(mv.playergob);
		if (me == null) return;
		Mine my = Account.here().own(Mine.class);
		if (my.last != null && Errand.current() == my.last) return;		// still at it
		long now = System.currentTimeMillis();
		if (my.last != null && !my.last.stopped && mv.glob.oc.getgob(my.target) != null) my.skip.put(my.target, now + SKIP);
		my.last = null;
		if (ui.m_util.checkPlayerCarry()) {
			say(ui, "Put down what you carry first.");
			return;
		}
		Gob best = null, skipped = null;
		double min = 0, smin = 0;
		Coord at = me.getc();
		synchronized (mv.glob.oc) {
			for (Gob g : mv.glob.oc) {
				if (g.getattr(Following.class) != null) continue;
				boolean herb = g.resname().contains("gfx/terobjs/herbs/") && PickAll.wants(g);
				if (!herb && !critter(g)) continue;
				double d = g.getc().dist(at);
				Long until = my.skip.get(g.id);
				if (until != null && until > now) {
					if (skipped == null || d < smin) {
						skipped = g;
						smin = d;
					}
				} else if (best == null || d < min) {
					best = g;
					min = d;
				}
			}
		}
		if (best == null) best = skipped;			// nothing else: try that one again
		if (best == null) {
			say(ui, "No herbs or critters in view.");
			return;
		}
		my.skip.remove(best.id);
		my.target = best.id;
		my.last = critter(best) ? MapUse.fetch(ui, best) : PickAll.one(ui, best);
	}

	private static void say(UI ui, String msg) {
		if (ui.slenhud != null) ui.slenhud.error(msg);
	}
}
