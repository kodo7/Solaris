package haven;

import java.awt.Color;
import java.awt.Font;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Search: find anything to craft or build by typing part of its name, and pick it from a list (the
 * user, 2026-12-28, after Hurricane's MenuSearch). It lists the Craft and Build entries in the
 * player's own menu (what they have unlocked; it follows the menu as it changes), each with its
 * menu picture and name.
 *
 *   typing   narrows the list: the letters in order, anywhere in the name ("stax": Stone Axe), as
 *            Hurricane's; names with the typed text in one piece first.
 *   scroll   the mouse wheel over the list (no arrow keys: the user).
 *   pick     a click: as if it were clicked in the menu (MenuGrid.use): a recipe opens the Crafting
 *            window, a building starts being placed. The window then closes; with Ctrl held, it stays.
 *            No popup over the rows (the user).
 *   opening  Ctrl + S, or the Search button in the menu (APXUtils). Kept where it was left ("Search"
 *            in Window's stored positions).
 */
public class ActionSearch extends Window {
	public static ActionSearch instance;
	static final Coord SIZE = new Coord(260, 380);
	static final int ROWH = 28, ICON = 24;
	/** The menu entries it lists: their actions' first word (recipes, buildings, rune stones). */
	static final String[] KINDS = { "craft", "bp", "swrk" };
	static final Text.Foundry rowf = new Text.Foundry(new Font("SansSerif", Font.PLAIN, 12), Color.WHITE);

	final TextEntry sbox;
	final Results rls;
	List<Resource> all = new ArrayList<Resource>(), shown = new ArrayList<Resource>();
	String lastq = null;
	int lastcount = -1;

	/** Opens it, or closes it if it is open. */
	public static void toggle(UI ui) {
		if (instance != null) {
			ui.destroy(instance);
			return;
		}
		Coord c = ui.root.sz.div(2).add(SIZE.div(2).inv());
		new ActionSearch(c, ui.root);
	}

	public ActionSearch(Coord c, Widget parent) {
		super(c, SIZE, parent, "Search");
		instance = this;
		justclose = true;		// (its X and Esc just close it: nothing on the server)
		sbox = new TextEntry(new Coord(0, 0), new Coord(SIZE.x, 20), this, "");
		rls = new Results(new Coord(0, 26), new Coord(SIZE.x, SIZE.y - 26), this);
		setfocus(sbox);
		update();
	}

	public void unlink() {
		super.unlink();
		if (instance == this) instance = null;
	}

	// ------------------------------------------------------------ the list

	static boolean listed(Resource r) {
		if (r == null || r.loading) return (false);
		Resource.AButton a = r.layer(Resource.action);
		if (a == null || a.ad == null || a.ad.length < 2) return (false);
		for (String k : KINDS) if (k.equals(a.ad[0])) return (true);
		return (false);
	}

	static String name(Resource r) { return (r.layer(Resource.action).name); }

	/** Everything to craft or build in their menu, by name. */
	List<Resource> gather() {
		List<Resource> l = new ArrayList<Resource>();
		Glob glob = (ui.sess == null) ? null : ui.sess.glob;
		if (glob == null) return (l);
		synchronized (glob.paginae) {
			for (Resource r : glob.paginae) if (listed(r)) l.add(r);
		}
		Collections.sort(l, new Comparator<Resource>() {
			public int compare(Resource a, Resource b) { return (name(a).compareToIgnoreCase(name(b))); }
		});
		return (l);
	}

	/** The letters of q in order in s (any case), or q in one piece: the score (2: in one piece, 1: in order, 0: no). */
	static int matches(String s, String q) {
		s = s.toLowerCase(); q = q.toLowerCase().trim();
		if (q.length() == 0) return (2);
		if (s.contains(q)) return (2);
		int i = 0;
		for (int j = 0; j < s.length() && i < q.length(); j++) if (s.charAt(j) == q.charAt(i)) i++;
		if (i == q.length()) return (1);
		String nq = q.replace(" ", "");		// (spaces typed between the letters: ignored)
		i = 0;
		for (int j = 0; j < s.length() && i < nq.length(); j++) if (s.charAt(j) == nq.charAt(i)) i++;
		return ((nq.length() > 0 && i == nq.length()) ? 1 : 0);
	}

	/** The list again, if what was typed or the menu changed. */
	void update() {
		int count;
		Glob glob = (ui.sess == null) ? null : ui.sess.glob;
		synchronized (glob.paginae) { count = glob.paginae.size(); }
		boolean loading = false;
		for (Resource r : all) if (r.loading) loading = true;
		String q = sbox.text == null ? "" : sbox.text;
		if (count != lastcount || loading || all.isEmpty()) { all = gather(); lastcount = count; lastq = null; }
		if (q.equals(lastq)) return;
		lastq = q;
		List<Resource> whole = new ArrayList<Resource>(), inorder = new ArrayList<Resource>();
		for (Resource r : all) {
			int m = matches(name(r), q);
			if (m == 2) whole.add(r); else if (m == 1) inorder.add(r);
		}
		whole.addAll(inorder);
		shown = whole;
		rls.top = 0;
	}

	public void draw(GOut g) {
		update();
		super.draw(g);
	}

	/** Uses a menu entry, as a click on it in the menu does. */
	void pick(Resource r) {
		if (ui.menugrid == null) return;
		ui.menugrid.use(r);
		if (!ui.modctrl) ui.destroy(this);
	}

	/** The rows: picture and name; the mouse wheel scrolls, a click picks. */
	class Results extends Widget {
		int top = 0, hover = -1;
		private final java.util.Map<Resource, Text> names = new java.util.HashMap<Resource, Text>();

		Results(Coord c, Coord sz, Widget parent) { super(c, sz, parent); }

		int rows() { return (sz.y / ROWH); }

		void clamp() {
			int max = Math.max(0, shown.size() - rows());
			if (top > max) top = max;
			if (top < 0) top = 0;
		}

		public void draw(GOut g) {
			clamp();
			g.chcolor(0, 0, 0, 90);
			g.frect(Coord.z, sz);
			g.chcolor();
			for (int i = 0; i < rows(); i++) {
				int idx = top + i;
				if (idx >= shown.size()) break;
				Resource r = shown.get(idx);
				Coord rc = new Coord(0, i * ROWH);
				if (idx == hover) {
					g.chcolor(ChatPanel.SELBG);		// (a soft dark grey, as the chat's: the user, 2026-12-28)
					g.frect(rc, new Coord(sz.x, ROWH));
					g.chcolor();
				}
				Resource.Image img = r.layer(Resource.imgc);
				if (img != null) g.image(img.tex(), rc.add(3, (ROWH - ICON) / 2), new Coord(ICON, ICON));
				Text t = names.get(r);
				if (t == null) names.put(r, t = rowf.render(name(r)));
				g.chcolor((idx == hover) ? new Color(255, 220, 120) : new Color(235, 232, 220));
				g.image(t.tex(), rc.add(ICON + 10, (ROWH - t.sz().y) / 2));
				g.chcolor();
			}
			if (shown.size() > rows()) {		// a thin scrollbar
				int x = sz.x - 5, th = Math.max(16, sz.y * rows() / shown.size());
				int ty = (sz.y - th) * top / Math.max(1, shown.size() - rows());
				g.chcolor(255, 255, 255, 24);
				g.frect(new Coord(x, 0), new Coord(4, sz.y));
				g.chcolor(225, 200, 100, 160);
				g.frect(new Coord(x, ty), new Coord(4, th));
				g.chcolor();
			}
			if (shown.isEmpty()) {
				Text t = rowf.render(all.isEmpty() ? "Nothing to craft or build yet." : "Nothing by that name.");
				g.chcolor(180, 180, 170, 255);
				g.image(t.tex(), new Coord(8, 8));
				g.chcolor();
			}
		}

		int at(Coord c) {
			if (c.x < 0 || c.y < 0 || c.x >= sz.x || c.y >= sz.y) return (-1);
			int idx = top + c.y / ROWH;
			return ((idx < shown.size()) ? idx : -1);
		}

		public void mousemove(Coord c) { hover = at(c); }

		public boolean mousewheel(Coord c, int amount) {
			top += amount * 2;
			clamp();
			hover = at(c);
			return (true);
		}

		public boolean mousedown(Coord c, int button) {
			int idx = at(c);
			if (button == 1 && idx >= 0) pick(shown.get(idx));
			return (true);
		}

		public Object tooltip(Coord c, boolean again) { return (null); }	// (no popup over the rows: the user, 2026-12-28)
	}
}
