package haven;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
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
 * back. Not into a sign that a script opens. What is not put in, and why, goes to data/autofill.log.
 */
class AutoFill {
	private static final int BAG = 5000, SETTLE = 300;	// ms to wait for the bag, and after its last item
	private static final int WAIT = 3000;	// ms to wait for the bag closed before, and for what makes a window a sign
	private static final int ANEW = 2000;	// ms within which a window that the server sends anew is there again
	private static final int TAKE = 3000;	// ms for the sign to take what was sent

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
		final long born;
		boolean clicked;		// opened by a click on a sign
		long grew, gone = 0;		// when something was last added to it, and when it was destroyed
		boolean anew = false;		// it has taken the place of an earlier one
		boolean closed = false, complained = false;
		final Set<String> seen = new HashSet<String>();	// materials seen to since the sign was opened
		final Set<String> used = new HashSet<String>();	// materials whose box was used while it was open
		final Set<Item> sent = new HashSet<Item>();
		final Map<String, int[]> check = new HashMap<String, int[]>();	// on their way: { needed, sent }
		long checkAt = 0;

		Sign(Window wnd, int id, int opening, boolean script, long now) {
			this.wnd = wnd;
			this.id = id;
			this.opening = opening;
			this.script = script;
			born = grew = now;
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
			s.anew = true;
			s.clicked |= isSign(old);
			s.used.addAll(old.used);
			if (old.opening == s.opening) s.seen.addAll(old.seen);	// not if it was opened again meanwhile
			s.sent.addAll(old.sent);
			s.check.putAll(old.check);
			s.checkAt = old.checkAt;
			if (filling == old) filling = s;
		}
		signs.put(w, s);
	}

	/** A message to the server, from the player or a bot. */
	void sending(Widget sender, String msg, Object... args) {
		synchronized (ui) {
			if (sender instanceof ISBox) {
				Sign s = signs.get(sender.parent);
				if (s == null) return;
				ISBox b = (ISBox) sender;
				if (b.needed() > 0 && !s.seen.contains(b.resName))
					log(s, "needs " + b.needed() + " " + b.resName + ", not put in: its box was used first");
				s.seen.add(b.resName);
				s.used.add(b.resName);
			} else if (sender instanceof Window && msg.equals("close")) {
				Sign s = signs.remove(sender);
				if (s != null) closed(s);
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
			if (s.id == last && !ui.rwidgets.containsKey(s.wnd)) {	// it was closed: this opens it anew
				i.remove();
				closed(s);
			}
		}
	}

	/** Called all the time by the game's own thread. */
	void tick() {
		long now = System.currentTimeMillis();
		for (Iterator<Sign> i = signs.values().iterator(); i.hasNext();) {
			Sign s = i.next();
			if (!ui.rwidgets.containsKey(s.wnd)) {	// closed by the server, unless it sends it anew
				if (s.gone == 0) {
					s.gone = now;
				} else if (now - s.gone >= ANEW) {
					i.remove();
					closed(s);
				}
				continue;
			}
			if (s.checkAt != 0 && now >= s.checkAt) check(s);
			// for the boxes that are there once nothing has been added for a while; later ones as they come
			if (filling == null && now - s.grew >= Config.autoStoreDelay && wants(s)) decide(s, now);
		}
		if (filling != null) fill(now);
	}

	/** A box asks for something: the bag is got ready, if anything is to be sent from it. */
	private void decide(Sign s, long now) {
		if (!isSign(s)) {		// the Build button may still come
			if (!s.complained && now - s.born >= WAIT) {
				log(s, "not filled: no sign was clicked and the window has no Build button");
				s.complained = true;
			}
			return;
		}
		if (why(s) == null)
			for (ISBox b : boxes(s.wnd))
				if (b.needed() > 0 && !s.seen.contains(b.resName) && !s.used.contains(b.resName)
						&& !s.check.containsKey(b.resName)) {
					filling = s;
					until = now + WAIT;
					return;
				}
		seeTo(s, null, now);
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
			seeTo(s, bag, now);
		}
		if (opened) {
			if (HiddenBag.opening() && now < until) return;		// still on its way: closed once it is here
			HiddenBag.close(ui);
			opened = false;
		}
		filling = null;
	}

	/**
	 * For each box that asks and has not been seen to: sends what it needs from the bag, no more, the best quality
	 * first, whatever its kind; or notes why not.
	 */
	private void seeTo(Sign s, Inventory bag, long now) {
		String why = why(s);
		for (ISBox b : boxes(s.wnd)) {
			int need = b.needed();
			if (need <= 0 || !s.seen.add(b.resName)) continue;
			if (s.check.containsKey(b.resName) && !s.used.contains(b.resName)) continue;	// on its way
			String what = "needs " + need + " " + b.resName + ", ";
			if (why != null) {
				log(s, what + "not put in: " + why);
			} else if (s.used.contains(b.resName)) {
				log(s, what + "left alone: its box was used while the window was open");
			} else if (bag == null) {
				log(s, what + "not put in: the inventory did not arrive");
			} else {
				int n = 0;
				for (Item item : bag.bestFirst(kinds(b.resName))) {
					if (n < need && s.sent.add(item)) {
						item.wdgmsg("transfer", Coord.z);
						n++;
					}
				}
				if (n < need) log(s, what + n + " found in the inventory " + contents(bag));
				if (n > 0) {
					s.check.put(b.resName, new int[] { need, n });
					s.checkAt = now + TAKE;
				}
			}
		}
	}

	/** Did the sign take what was sent to it? */
	private void check(Sign s) {
		for (ISBox b : boxes(s.wnd)) {
			int[] c = s.check.get(b.resName);
			if (c == null || s.used.contains(b.resName)) continue;
			int took = c[0] - b.needed();
			if (took < c[1]) log(s, "sent " + c[1] + " " + b.resName + ", but the sign took " + Math.max(took, 0));
		}
		s.check.clear();
		s.sent.clear();		// what is still in the inventory may be sent again
		s.checkAt = 0;
	}

	/** A window is closed, and with it what was to be left alone. Was something still to go into it? */
	private void closed(Sign s) {
		s.closed = true;
		if (!isSign(s)) return;
		boolean asks = false;
		for (ISBox b : boxes(s.wnd)) {
			if (b.needed() <= 0) continue;
			asks = true;
			if (!s.seen.contains(b.resName))
				log(s, "needs " + b.needed() + " " + b.resName + ", not put in: the window was closed first");
		}
		if (!asks && !s.anew && s.seen.isEmpty()) log(s, "nothing put in: no box asked for anything");
	}

	/** Does a box ask for something and has not been seen to? */
	private static boolean wants(Sign s) {
		for (ISBox b : boxes(s.wnd))
			if (b.needed() > 0 && !s.seen.contains(b.resName)) return true;
		return false;
	}

	/** Why nothing at all is to go into this sign, or null. */
	private static String why(Sign s) {
		return !Config.autoFill ? "auto-fill is switched off" : s.script ? "a script opened the sign" : null;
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
		return w.cap == null ? "sign" : w.cap.text;
	}

	/** For the log: how much there was to look through. */
	private static String contents(Inventory bag) {
		int items = 0, loading = 0;
		for (Widget w = bag.child; w != null; w = w.next) {
			if (!(w instanceof Item)) continue;
			items++;
			if (((Item) w).GetResName().length() == 0) loading++;
		}
		return "(" + items + " items there, " + loading + " of them not loaded yet)";
	}

	/** A line in data/autofill.log. */
	private void log(Sign s, String what) {
		String line = String.format("%tF %<tT %s, %s (%d): %s", new Date(), ui.account.charName, title(s.wnd), s.id, what);
		try {
			Writer out = new OutputStreamWriter(new FileOutputStream(ClientFiles.data("autofill.log"), true), "UTF-8");
			try {
				out.write(line + System.lineSeparator());
			} finally {
				out.close();
			}
		} catch (IOException e) {
			System.out.println("[autofill] " + e + ": " + line);
		}
	}
}
