package haven;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Ctrl+L: select an area by dragging over the ground, and this window lists how many of each object are in it. */
public class AreaCount extends Window implements MapView.Grabber {
	private static final int WIDTH = 240, ROWS = 14, ROW = 15, TOP = 40, OVERLAY = 16, COUNT_EVERY = 500;
	private static Coord place = null;		// where it was closed last

	private final Label size, total;
	private final Label[] names = new Label[ROWS], counts = new Label[ROWS];
	private final Scrollbar bar;
	private final MapView view;
	private MCache.Overlay ol = null;
	private Coord from, to, c1 = null, c2 = null;	// in tiles; c1 is the smaller corner and c2 belongs to the area
	private boolean dragging = false;
	private List<Map.Entry<String, Integer>> found = new ArrayList<Map.Entry<String, Integer>>();
	private long last = 0;

	/** Opens it, or closes it if it is open. False: there is no map. */
	static boolean toggle(UI ui) {
		if (ui.mainview == null || ui.sess == null)
			return false;
		for (Widget w = ui.root.child; w != null; w = w.next) {
			if (w instanceof AreaCount) {
				ui.destroy(w);
				return true;
			}
		}
		if (ui.mainview.grabbed()) {		// a bot asks for an area, for example
			if (ui.slenhud != null)
				ui.slenhud.error("Finish selecting the other area first.");
			return true;
		}
		Coord c = place;
		if (c == null || c.x < 0 || c.y < 0 || c.x > ui.root.sz.x - 100 || c.y > ui.root.sz.y - 50)
			c = new Coord(ui.root.sz.x - WIDTH - 100, 150);
		new AreaCount(c, ui.root);
		return true;
	}

	private AreaCount(Coord c, Widget parent) {
		super(c, new Coord(WIDTH, TOP + ROWS * ROW), parent, "Count objects");
		view = ui.mainview;
		size = new Label(Coord.z, this, "");
		total = new Label(new Coord(0, 17), this, "");
		for (int i = 0; i < ROWS; i++) {
			names[i] = new Label(new Coord(0, TOP + i * ROW), this, "");
			counts[i] = new Label(new Coord(0, TOP + i * ROW), this, "");
		}
		bar = new Scrollbar(new Coord(WIDTH, TOP), ROWS * ROW, this, 0, 0) {
			public void changed() {
				list();
			}
		};
		view.enol(OVERLAY);
		view.grab(this);
		count();
	}

	// ---- selecting ------------------------------------------------------------------------

	public void mmousedown(Coord mc, int button) {
		if (button != 1)
			throw new MapView.GrabberException();	// the other buttons work as if this window was not there
		from = mc.div(MCache.tilesz);
		if (ol != null)
			ol.destroy();
		ol = ui.sess.glob.map.new Overlay(from, from, 1 << OVERLAY);
		select(from);
		dragging = true;
		ui.grabmouse(view);
	}

	public void mmousemove(Coord mc) {
		Coord tc = mc.div(MCache.tilesz);
		if (dragging && !tc.equals(to))
			select(tc);
	}

	public void mmouseup(Coord mc, int button) {
		if (button != 1)
			throw new MapView.GrabberException();
		if (dragging)
			ui.grabmouse(null);
		dragging = false;
		bar.val = 0;
		count();
	}

	private void select(Coord tc) {
		to = tc;
		c1 = new Coord(Math.min(from.x, tc.x), Math.min(from.y, tc.y));
		c2 = new Coord(Math.max(from.x, tc.x), Math.max(from.y, tc.y));
		ol.update(c1, c2);
		int w = c2.x - c1.x + 1, h = c2.y - c1.y + 1;
		set(size, String.format("Area: %d x %d = %d tiles", w, h, w * h));
	}

	public void destroy() {
		if (dragging)
			ui.grabmouse(null);
		place = c;
		view.disol(OVERLAY);
		view.release(this);
		if (ol != null)
			ol.destroy();
		super.destroy();
	}

	// ---- counting -------------------------------------------------------------------------

	public void update(long dt) {
		if (!view.grabbed())
			view.grab(this);		// another window had the clicks and is gone
		if (System.currentTimeMillis() - last >= COUNT_EVERY)
			count();				// things come and go
		super.update(dt);
	}

	private void count() {
		last = System.currentTimeMillis();
		if (c1 == null) {
			set(size, "Drag over the ground to select an area.");
			return;
		}
		Map<String, Integer> n = new HashMap<String, Integer>();
		int all = 0;
		OCache oc = ui.sess.glob.oc;
		synchronized (oc) {
			for (Gob g : oc) {
				if (g.id < 0 || g.id == view.playergob)		// decoration of the ground, or oneself
					continue;
				Coord tc = g.getr().div(MCache.tilesz);
				if (tc.x < c1.x || tc.x > c2.x || tc.y < c1.y || tc.y > c2.y)
					continue;
				String name = name(g.resnames());
				Integer had = n.get(name);
				n.put(name, had == null ? 1 : had + 1);
				all++;
			}
		}
		found = new ArrayList<Map.Entry<String, Integer>>(n.entrySet());
		Collections.sort(found, new Comparator<Map.Entry<String, Integer>>() {
			public int compare(Map.Entry<String, Integer> a, Map.Entry<String, Integer> b) {
				int d = b.getValue().compareTo(a.getValue());
				return d != 0 ? d : a.getKey().compareTo(b.getKey());
			}
		});
		set(total, all == 0 ? "Nothing in it" : String.format("Objects: %d, kinds: %d", all, found.size()));
		bar.max = Math.max(0, found.size() - ROWS);
		bar.val = Math.min(bar.val, bar.max);
		list();
	}

	/** Shows the part of the list where the scrollbar is. */
	private void list() {
		for (int i = 0; i < ROWS; i++) {
			int n = i + bar.val;
			boolean there = n < found.size();
			set(names[i], there ? found.get(n).getKey() : "");
			set(counts[i], there ? String.valueOf(found.get(n).getValue()) : "");
			counts[i].c = new Coord(WIDTH - 25 - counts[i].sz.x, counts[i].c.y);
		}
	}

	private static void set(Label l, String text) {
		if (!text.equals(l.texts))
			l.settext(text);
	}

	/** A readable name for the resources of an object: "gfx/terobjs/trees/maple/03" is a "Maple tree". */
	static String name(String[] res) {
		if (res.length == 0)
			return "Unknown";
		if (res[0].startsWith("gfx/borka/"))
			return "Character";
		if (res[0].startsWith("gfx/kritter/")) {
			String kind = "";
			for (String r : res) {			// a ladybug is a rat that looks like a ladybug
				if (r.startsWith("gfx/kritter/"))
					kind = r.split("/")[2];
			}
			return title(kind);
		}
		String[] part = res[0].split("/");
		int end = part.length;
		while (end > 1 && part[end - 1].matches("\\d+"))		// how far it has grown, or what it looks like
			end--;
		String name = part[end - 1], group = part.length > 3 ? part[2] : "";
		if (group.equals("ridges"))
			return "Cliff";
		if (group.equals("bumlings"))
			return name.equals(group) ? "Boulder" : title(name) + " boulder";
		if (group.equals("plants"))
			return title(name) + " plant";
		if (group.equals("walls") || group.equals("gates"))		// "palisade-we" runs from west to east, "-cp" is a cornerpost
			return title(name.replaceAll("-(ns|we|cp)$", "")) + (name.endsWith("-cp") ? " cornerpost" : group.equals("gates") ? " gate" : " wall");
		if (group.equals("trees") && part.length > 4)
			return title(part[3]) + (end > 4 ? " " + name : " tree");
		return title(name);
	}

	private static String title(String s) {
		return s.length() == 0 ? "Unknown" : Character.toUpperCase(s.charAt(0)) + s.substring(1).replace('-', ' ');
	}

	// ---- the window -----------------------------------------------------------------------

	public boolean mousewheel(Coord c, int amount) {
		bar.ch(amount);
		list();
		return true;
	}

	public void wdgmsg(Widget sender, String msg, Object... args) {
		if (sender == cbtn || (sender == this && msg.equals("close")))
			ui.destroy(this);
		else
			super.wdgmsg(sender, msg, args);
	}
}
