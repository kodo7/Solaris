package haven;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Puts what is carried into a window that opens: a new window with object slots gets a left click on the first
 * empty one. Once a slot has been clicked, by anyone, nothing more happens until the player right clicks in the
 * world: the server may send a window anew, and what was just taken out of it must not go straight back.
 */
class AutoStore {
	private static final int SETTLE = 300;	// ms without a new picture: all the slots are there
	private static final int WAIT = 3000;	// ms to wait for the first slot of a new window

	private final UI ui;
	private final Map<Window, Long> fresh = new HashMap<Window, Long>();	// new windows, and when they last grew
	private volatile boolean clicked = false;	// in a slot, since the last right click in the world

	AutoStore(UI ui) {
		this.ui = ui;
	}

	/** A new widget from the server. */
	void added(Widget w) {
		if (w instanceof Window)
			fresh.put((Window) w, System.currentTimeMillis());
		else if (w instanceof Img && fresh.containsKey(w.parent))
			fresh.put((Window) w.parent, System.currentTimeMillis());
	}

	/** A message to the server, from the player or a bot. */
	void sending(Widget sender, String msg) {
		if (msg.equals("click") && sender instanceof Img && sender.parent instanceof Window) clicked = true;
	}

	/** The player right clicked something: what opens now is asked for. */
	void rightClick() {
		clicked = false;
	}

	/** Called all the time by the game's own thread. */
	void tick() {
		long now = System.currentTimeMillis();
		for (Iterator<Map.Entry<Window, Long>> i = fresh.entrySet().iterator(); i.hasNext();) {
			Map.Entry<Window, Long> e = i.next();
			Window w = e.getKey();
			if (now - e.getValue() < (hasSlots(w) ? SETTLE : WAIT)) continue;
			i.remove();
			Img slot = firstEmpty(w);
			// a script clicks its slots itself, and a second click would take the object out again
			if (slot != null && Config.autoStore && !clicked && ui.rwidgets.containsKey(w) && !Errand.scriptRuns() && carrying())
				slot.wdgmsg("click", slot.sz.div(2), 1, 0);
		}
	}

	private boolean carrying() {
		MapView mv = ui.mainview;
		return mv != null && mv.glob.oc.getgob(mv.playergob) != null && ui.m_util.checkPlayerCarry();
	}

	private static boolean isSlot(Widget w) {
		return w instanceof Img && ((Img) w).hit && ((Img) w).textureName.contains("/invsq");
	}

	private static boolean hasSlots(Window w) {
		for (Widget s = w.child; s != null; s = s.next)
			if (isSlot(s)) return true;
		return false;
	}

	/** A stored object is a second picture on top of its slot. */
	private static boolean taken(Window w, Widget slot) {
		for (Widget o = w.child; o != null; o = o.next)
			if (o instanceof Img && !((Img) o).textureName.contains("/invsq") && o.c.isect(slot.c, slot.sz)) return true;
		return false;
	}

	/** The top one of the empty slots, the leftmost of those; null if there is none. */
	private static Img firstEmpty(Window w) {
		Widget best = null;
		for (Widget s = w.child; s != null; s = s.next) {
			if (!isSlot(s) || taken(w, s)) continue;
			if (best == null || s.c.y < best.c.y || s.c.y == best.c.y && s.c.x < best.c.x) best = s;
		}
		return (Img) best;
	}
}
