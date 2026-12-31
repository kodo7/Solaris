package haven;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import union.JSThread;

/**
 * Puts the materials a build sign still needs into it as its window opens, however it was opened: from the
 * inventory, no more than are needed, the best quality first. A closed inventory is opened unseen for that.
 * A box that was used is left alone until the window is closed, so that what was taken out does not go straight
 * back. Not into a sign that a script opens.
 */
class AutoFill {
	private static final int BAG = 5000, SETTLE = 300;	// ms to wait for the bag, and after its last item
	private static final int WAIT = 3000;	// ms to wait for the bag closed before
	private static final int ANEW = 2000;	// ms within which a window that the server sends anew is there again

	/** Materials that come in kinds with names of their own: { what a box shows, what may go into it }. */
	private static final String[][] KINDS = {
		{ "bough", ".*bough" },
		{ "wax", "(bees|berry)?wax" },
		{ "(unit-)?brick", "brick(-.*)?" },
		{ "(unit-)?clay", "clay(-.*)?" },
		{ "unit-wool", "wool" },
		{ "stone", "stone(-.*)?" },
		{ "(bar|nugget)-metal", "$1-.*" },
		{ "(bar|nugget)-hardmetal", "$1-(bronze|iron|wroughtiron|steel)" },
		{ "(bar|nugget)-toolmetal", "$1-(copper|tin|bronze|castiron|iron|wroughtiron|steel)" },	// no gold, silver
	};

	/** A window with the boxes of a build sign, as long as it is open. */
	private static class Sign {
		final Window wnd;
		final int id;			// of the sign opened last when it came
		final int opening;		// how many openings there had been by then
		final boolean script;		// the last of those was a script's
		boolean clicked;		// opened by a click on a sign
		long grew, gone = 0;		// when something was last added to it, and when it was destroyed
		boolean closed = false;		// by the player or a bot
		final Set<String> seen = new HashSet<String>();	// materials seen to since the sign was opened
		final Set<String> used = new HashSet<String>();	// materials whose box was used while it was open
		final Set<Item> sent = new HashSet<Item>();

		Sign(Window wnd, int id, int opening, boolean script, long now) {
			this.wnd = wnd;
			this.id = id;
			this.opening = opening;
			this.script = script;
			grew = now;
		}
	}

	private final UI ui;
	private final Map<Window, Sign> signs = new LinkedHashMap<Window, Sign>();
	private int last = 0, placed = 0, openings = 0;	// the sign opened last, how many were placed, and opened
	private boolean atSign = false;		// what was last done in the world is a click that opens a sign
	private boolean byScript = false;	// a script opened the last sign
	private Sign filling = null;		// the one the bag is for
	private boolean opened = false;		// the bag, for that
	private long grew, until;		// when the bag last grew, and when to stop waiting for it

	AutoFill(UI ui) {
		this.ui = ui;
	}

	/** A new widget from the server. */
	void added(Widget w) {
		long now = System.currentTimeMillis();
		if (w instanceof Inventory || w.parent instanceof Inventory)
			grew = now;
		Sign s = signs.get(w.parent);
		if (s != null)
			s.grew = now;
		else if (w instanceof ISBox && ((ISBox) w).needed() >= 0 && w.parent instanceof Window)
			track((Window) w.parent, now);
	}

	/** The first box of a window has come: a sign's, by its three numbers. */
	private void track(Window w, long now) {
		Sign s = new Sign(w, last, openings, byScript, now);
		s.clicked = atSign;
		for (Iterator<Sign> i = signs.values().iterator(); i.hasNext();) {
			Sign old = i.next();
			// the same sign, or a newly placed one (its number was not known) whose window this replaces
			boolean same = old.id == s.id || old.id < 0 && !ui.rwidgets.containsKey(old.wnd);
			if (!same || !title(old.wnd).equals(title(w))) continue;
			i.remove();		// sent anew: for the player it has been open all along
			s.clicked |= isSign(old);
			s.used.addAll(old.used);
			if (old.opening == s.opening) {		// not opened again meanwhile
				s.seen.addAll(old.seen);
				s.sent.addAll(old.sent);
			}
			if (filling == old) filling = s;
		}
		signs.put(w, s);
	}

	/** A message to the server, from the player or a bot. */
	void sending(Widget sender, String msg, Object... args) {
		synchronized (ui) {
			if (sender instanceof ISBox) {
				Sign s = signs.get(sender.parent);
				if (s != null) s.used.add(((ISBox) sender).resName);
			} else if (sender instanceof Window && msg.equals("close")) {
				Sign s = signs.remove(sender);
				if (s != null) s.closed = true;
			} else if (sender instanceof MapView && (msg.equals("click") || msg.equals("itemact") || msg.equals("place"))) {
				clicked((MapView) sender, msg, args);
			}
		}
	}

	/** Something is done in the world: what opens now is for that. */
	private void clicked(MapView mv, String msg, Object[] args) {
		Object gob = null;	// what was right clicked, with or without something on the cursor
		if (msg.equals("click") && args.length > 4 && Integer.valueOf(3).equals(args[2])) gob = args[4];
		else if (msg.equals("itemact") && args.length > 3) gob = args[3];
		atSign = gob instanceof Integer && signpost(mv.glob.oc.getgob((Integer) gob));
		if (atSign)
			last = (Integer) gob;
		else if (msg.equals("place"))
			last = -(++placed);	// a new one, which has no number yet
		else
			return;
		openings++;
		byScript = JSThread.inScript();
		for (Iterator<Sign> i = signs.values().iterator(); i.hasNext();) {
			Sign s = i.next();
			if (s.id == last && !ui.rwidgets.containsKey(s.wnd)) i.remove();	// it was closed: this opens it anew
		}
	}

	/** Called all the time by the game's own thread. */
	void tick() {
		long now = System.currentTimeMillis();
		for (Iterator<Sign> i = signs.values().iterator(); i.hasNext();) {
			Sign s = i.next();
			if (!ui.rwidgets.containsKey(s.wnd)) {	// closed by the server, unless it sends it anew
				if (s.gone == 0)
					s.gone = now;
				else if (now - s.gone >= ANEW)
					i.remove();
				continue;
			}
			// for the boxes that are there once nothing has been added for a while; later ones as they come
			if (filling == null && now - s.grew >= Config.autoStoreDelay && Config.autoFill && !s.script
					&& isSign(s) && wants(s)) {
				filling = s;
				until = now + WAIT;
			}
		}
		if (filling != null) fill(now);
	}

	/** One step: has the bag opened if it is closed, sends from it once it is there, and closes it again. */
	private void fill(long now) {
		Sign s = filling;
		if (!s.closed && ui.rwidgets.containsKey(s.wnd)) {
			if (!opened) {
				if (now < until && (HiddenBag.inUse() || HiddenBag.closing(ui))) return;	// still closing from before: after that
				if (HiddenBag.open(ui)) {
					opened = true;
					grew = now;
					until = now + BAG;
					return;
				}
			}
			Inventory bag = ui.m_util.getInventory("Inventory");
			if (now < until && (bag == null || opened && now - grew < SETTLE || HiddenBag.loading(ui))) return;
			send(s, bag);
		}
		if (opened) {
			if (HiddenBag.opening() && now < until) return;		// still on its way: closed once it is here
			HiddenBag.close(ui);
			opened = false;
		}
		filling = null;
	}

	/** For each box that wants something: no more than it needs, the best quality first, whatever its kind. */
	private static void send(Sign s, Inventory bag) {
		for (ISBox b : boxes(s.wnd)) {
			if (!wants(s, b)) continue;
			s.seen.add(b.resName);		// only once, also when there is nothing to send
			if (bag == null) continue;	// it did not arrive
			int left = b.needed();
			for (Item item : bag.bestFirst(kinds(b.resName))) {
				if (left > 0 && s.sent.add(item)) {
					item.wdgmsg("transfer", Coord.z);
					left--;
				}
			}
		}
	}

	/** Does it ask for something, and has it neither been seen to nor been used? */
	private static boolean wants(Sign s, ISBox b) {
		return b.needed() > 0 && !s.seen.contains(b.resName) && !s.used.contains(b.resName);
	}

	private static boolean wants(Sign s) {
		for (ISBox b : boxes(s.wnd))
			if (wants(s, b)) return true;
		return false;
	}

	/** The resource names of the items that may go into a box showing this one. */
	private static Pattern kinds(String box) {
		box = box.replace("/invobjs/small/", "/invobjs/");	// for what takes several squares, a box shows a one-square picture
		for (String[] k : KINDS) {
			String shown = "gfx/invobjs/" + k[0];
			if (box.matches(shown)) return Pattern.compile(box.replaceFirst(shown, "gfx/invobjs/" + k[1]));
		}
		return Pattern.compile(box, Pattern.LITERAL);
	}

	private static boolean signpost(Gob gob) {
		return gob != null && gob.resname().contains("gfx/arch/sign");
	}

	/** The boxes with three numbers, as a build sign has. A bin's have two. */
	private static List<ISBox> boxes(Window w) {
		List<ISBox> ret = new ArrayList<ISBox>();
		for (Widget b = w.child; b != null; b = b.next)
			if (b instanceof ISBox && ((ISBox) b).needed() >= 0 && ((ISBox) b).resName != null) ret.add((ISBox) b);
		return ret;
	}

	/** Opened at a sign, or has the button that builds. Other windows with such boxes must not be filled. */
	private static boolean isSign(Sign s) {
		if (s.clicked) return true;
		for (Widget b = s.wnd.child; b != null; b = b.next)
			if (b instanceof Button && ((Button) b).text != null && "Build".equals(((Button) b).text.text)) return true;
		return false;
	}

	private static String title(Window w) {
		return w.cap == null ? "" : w.cap.text;
	}
}
