package haven;

import java.awt.Color;
import java.awt.Font;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The portraits of all accounts and the + for one more, over everything else. It belongs to no session, so it is
 * the same one on every screen, the login screen too. Click: go there. Right click: close. Drag: move the bar.
 */
class AccountBar {
	static final Coord FACE = new Coord(44, 44);
	private static final int GAP = 6, DRAG_PX = 4;
	static final Coord HOME = new Coord(180, 10);		// until it is dragged; the meters keep clear of it
	private static final Color SELECTED = new Color(64, 255, 64);
	private static final Text.Foundry FONT = new Text.Foundry(new Font("SansSerif", Font.PLAIN, 10));
	private static final Map<String, Tex> names = new HashMap<String, Tex>();

	private static Coord place = null;
	private static boolean down = false, moved = false;
	private static int button;
	private static Object pressed;			// an account, PLUS, or null for the space between
	private static Coord grip;
	static final Object PLUS = new Object();

	private static Coord box() {
		return FACE.add(Window.wbox.bisz()).add(Avaview.unborder.mul(2).inv());
	}

	static Coord size() {
		int n = Account.list().size() + 1;
		return new Coord(n * (box().x + GAP) - GAP, box().y);
	}

	/** Where the bar is: always inside of the window, also when that is smaller than last time. */
	static Coord place() {
		if (place == null) {
			String s;
			synchronized (Config.window_props) {
				s = Config.window_props.getProperty("sessions_pos", HOME.toString());
			}
			try {
				place = new Coord(s);
			} catch (RuntimeException e) {
				place = HOME;
			}
		}
		Coord room = MainFrame.getInnerSize().sub(size());
		return new Coord(Math.max(0, Math.min(place.x, room.x)), Math.max(0, Math.min(place.y, room.y)));
	}

	/** The middle of the nth picture; the one after the last account is the +. */
	static Coord middle(int n) {
		return place().add(n * (box().x + GAP), 0).add(box().div(2));
	}

	private static Object at(Coord c) {
		if (!c.isect(place(), size())) return null;
		int x = c.x - place().x, w = box().x + GAP;
		if (x % w >= box().x) return null;
		List<Account> all = Account.list();
		return x / w < all.size() ? all.get(x / w) : PLUS;
	}

	static boolean over(Coord c) {
		return c.isect(place(), size());
	}

	// These say whether the bar took it. If not, it is for the session.

	static boolean mousedown(Coord c, int b) {
		if (down) return true;
		if (!over(c)) return false;
		down = true;
		moved = false;
		button = b;
		pressed = at(c);
		grip = c.sub(place());
		return true;
	}

	static boolean mousemove(Coord c) {
		if (!down) return false;
		if (button == 1 && (moved || c.sub(place()).dist(grip) > DRAG_PX)) {
			moved = true;
			place = c.sub(grip);
			place = place();
		}
		return true;
	}

	static boolean mouseup(Coord c, int b) {
		if (!down) return false;
		if (b != button) return true;
		down = false;
		if (moved) Config.setWindowOpt("sessions_pos", place().toString());
		else if (pressed != null && pressed == at(c)) click(pressed, b);
		pressed = null;
		return true;
	}

	private static void click(Object on, int b) {
		if (on == PLUS) {
			if (b == 1) Account.open();
			return;
		}
		final Account a = (Account) on;
		if (b == 1) Account.show(a);
		if (b != 3 || Account.list().size() < 2) return;
		if (!a.playing()) {
			a.close();
			return;
		}
		UI ui = Account.shown().screen;
		new ConfirmWnd(MainFrame.getCenterPoint().sub(100, 60), ui.root, "Log out " + a.label() + " and close this session?", new ConfirmWnd.Callback() {
			public void result(Boolean yes) {
				if (yes) a.close();
			}
		});
	}

	static Object tooltip(Coord c) {
		Object on = down ? null : at(c);
		if (on == null) return null;
		if (on == PLUS) return "Play another character at the same time";
		return ((Account) on).label() + (Account.list().size() > 1 ? " (right click: close)" : "");
	}

	// ---- drawing -------------------------------------------------------------------------

	static void draw(GOut g) {
		Coord at = place(), box = box();
		Object over = down ? pressed : null;
		for (Account a : Account.list()) {
			picture(g, a, at, box, a == Account.shown());
			at = at.add(box.x + GAP, 0);
		}
		plus(g, at, box, over == PLUS);
	}

	private static void picture(GOut g, Account a, Coord at, Coord box, boolean selected) {
		Coord in = at.add(Window.wbox.tloff()).sub(Avaview.unborder);
		GOut g2 = g.reclip(in, FACE);
		Tex face = a.face();
		g2.chcolor(0, 0, 0, 160);
		g2.frect(Coord.z, FACE);
		g2.chcolor();
		int down = 0;
		if (face == null) {
			face = Avaview.missing;
		} else {
			g2.image(Equipory.bg, new Coord(Equipory.bg.sz().x / 2 - FACE.x / 2, 20).inv());
			down = 20 * FACE.y / Avaview.dasz.y;
		}
		Coord sz = new Coord(face.sz().x * FACE.x / Avaview.dasz.x, face.sz().y * FACE.y / Avaview.dasz.y);
		g2.image(face, new Coord(sz.x / 2 - FACE.x / 2, down).inv(), sz);
		Tex name = name(a.label());
		g2.chcolor(0, 0, 0, 150);
		g2.frect(new Coord(0, FACE.y - name.sz().y), new Coord(FACE.x, name.sz().y));
		g2.chcolor();
		g2.image(name, new Coord(Math.max(1, (FACE.x - name.sz().x) / 2), FACE.y - name.sz().y));
		if (!selected) {
			g2.chcolor(0, 0, 0, 90);
			g2.frect(Coord.z, FACE);
			g2.chcolor();
		}
		Window.wbox.draw(g, at, box);
		if (selected) {
			g.chcolor(SELECTED);
			g.frect(at.sub(2, 2), new Coord(box.x + 4, 3));
			g.frect(at.add(-2, box.y - 1), new Coord(box.x + 4, 3));
			g.frect(at.add(-2, 1), new Coord(3, box.y - 2));
			g.frect(at.add(box.x - 1, 1), new Coord(3, box.y - 2));
			g.chcolor();
		}
	}

	private static void plus(GOut g, Coord at, Coord box, boolean pressed) {
		Coord in = at.add(Window.wbox.tloff()).sub(Avaview.unborder);
		g.chcolor(0, 0, 0, 160);
		g.frect(in, FACE);
		int c = pressed ? 170 : 225, len = 20, w = 4;
		g.chcolor(c, c, c, 255);
		Coord m = in.add(FACE.div(2));
		g.frect(m.sub(len / 2, w / 2), new Coord(len, w));
		g.frect(m.sub(w / 2, len / 2), new Coord(w, len));
		g.chcolor();
		Window.wbox.draw(g, at, box);
	}

	private static Tex name(String s) {
		Tex t = names.get(s);
		if (t == null) {
			if (names.size() > 50) names.clear();
			t = FONT.render(s).tex();
			names.put(s, t);
		}
		return t;
	}
}
