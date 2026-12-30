package haven;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Puts the materials a build sign still needs into it as its window opens: from the inventory, no more than are
 * needed, the best quality first. A closed inventory is opened unseen for that. Once for each opening: after that,
 * or after the materials were handled, nothing more happens until the player right clicks in the world, so that
 * what was taken out does not go straight back.
 */
class AutoFill {
	private static final int WAIT = 3000;			// ms to wait for the boxes of a new window
	private static final int BAG = 5000, SETTLE = 300;	// ms to wait for the bag, and after its last item

	private final UI ui;
	private final Map<Window, Long> fresh = new HashMap<Window, Long>();	// new windows, and when they last grew
	private volatile boolean done = false;		// a sign was seen to, or materials handled, since the last right click
	private volatile boolean handled = false;	// materials, by the player or a bot, since the filling began
	private volatile boolean atSign = false;	// what was last done in the world is a right click on a sign
	private Window sign = null;			// the one being filled
	private boolean opened = false;			// the bag, for that
	private long grew, until;			// when the bag last grew, and when to stop waiting for it

	AutoFill(UI ui) {
		this.ui = ui;
	}

	/** A new widget from the server. */
	void added(Widget w) {
		long now = System.currentTimeMillis();
		if (w instanceof Window)
			fresh.put((Window) w, now);
		else if (fresh.containsKey(w.parent))
			fresh.put((Window) w.parent, now);
		if (w instanceof Inventory || w.parent instanceof Inventory)
			grew = now;
	}

	/** A message to the server, from the player or a bot. */
	void sending(Widget sender, String msg, Object... args) {
		if (sender instanceof ISBox)
			done = handled = true;
		else if (sender instanceof MapView && (msg.equals("click") || msg.equals("itemact") || msg.equals("place")))
			atSign = msg.equals("click") && args.length > 4 && Integer.valueOf(3).equals(args[2])
					&& args[4] instanceof Integer && signpost(((MapView) sender).glob.oc.getgob((Integer) args[4]));
	}

	/** The player right clicked something: what opens now is asked for. */
	void rightClick() {
		done = false;
	}

	/** Called all the time by the game's own thread. */
	void tick() {
		long now = System.currentTimeMillis();
		for (Iterator<Map.Entry<Window, Long>> i = fresh.entrySet().iterator(); i.hasNext();) {
			Map.Entry<Window, Long> e = i.next();
			Window w = e.getKey();
			// all the boxes are there once nothing has been added for a while
			boolean boxes = hasBoxes(w);
			if (now - e.getValue() < (boxes ? Config.autoStoreDelay : WAIT)) continue;
			i.remove();
			if (boxes && Config.autoFill && !done && isSign(w) && ui.rwidgets.containsKey(w) && !Errand.scriptRuns()) {
				done = true;
				handled = false;
				sign = w;
				until = now + WAIT;
			}
		}
		if (sign != null) fill(now);
	}

	/** One step: has the bag opened if it is closed, sends from it once it is there, and closes it again. */
	private void fill(long now) {
		Map<String, Integer> needed = needed(sign);
		if (Config.autoFill && !handled && !needed.isEmpty() && ui.rwidgets.containsKey(sign) && !Errand.scriptRuns()) {
			if (!opened) {
				if (HiddenBag.inUse() || HiddenBag.closing(ui)) {	// somebody drinks: after that
					until = now + WAIT;
					return;
				}
				if (HiddenBag.open(ui)) {
					opened = true;
					grew = now;
					until = now + BAG;
					return;
				}
			}
			Inventory bag = ui.m_util.getInventory("Inventory");
			if (now < until && (bag == null || opened && now - grew < SETTLE || HiddenBag.loading(ui))) return;
			if (bag != null)
				for (Map.Entry<String, Integer> e : needed.entrySet()) bag.transferBest(e.getKey(), e.getValue());
		}
		if (opened) {
			if (HiddenBag.opening() && now < until) return;		// still on its way: closed once it is here
			HiddenBag.close(ui);
			opened = false;
		}
		sign = null;
	}

	private static boolean signpost(Gob gob) {
		return gob != null && gob.resname().contains("gfx/arch/sign");
	}

	/** Has it boxes with three numbers, as a build sign? A bin's have two. */
	private static boolean hasBoxes(Window w) {
		for (Widget b = w.child; b != null; b = b.next)
			if (b instanceof ISBox && ((ISBox) b).needed() >= 0) return true;
		return false;
	}

	/** Opened at a sign, or has the button that builds. Other windows with such boxes must not be filled. */
	private boolean isSign(Window w) {
		if (atSign) return true;
		for (Widget b = w.child; b != null; b = b.next)
			if (b instanceof Button && ((Button) b).text != null && "Build".equals(((Button) b).text.text)) return true;
		return false;
	}

	/** What the boxes of this window still want, and how many. */
	private static Map<String, Integer> needed(Window w) {
		Map<String, Integer> ret = new LinkedHashMap<String, Integer>();
		for (Widget b = w.child; b != null; b = b.next)
			if (b instanceof ISBox && ((ISBox) b).needed() > 0) ret.put(((ISBox) b).resName, ((ISBox) b).needed());
		return ret;
	}
}
