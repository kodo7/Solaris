package haven;

import java.awt.Color;
import java.util.Arrays;

import union.APXUtils;

/**
 * The inventory, equipment, character, kin and options buttons, on a bar of their own docked on the menu grid.
 * They are still menu actions, so toolbar slots and the action search use them; the grid just does not show them.
 */
public class MainMenu extends Widget {
	private static final int PAD = 7;		// frame and a little air
	private static final int CAPTION = 14;	// below the buttons, for the menu's caption to reach into
	private static final int OVERLAP = 3;	// so that the two frames run into one
	private static final int COLUMN = 15;	// where the grid's first column starts
	private static final Color OPEN = new Color(255, 255, 0, 64);
	private static final Color PRESSED = new Color(0, 0, 0, 128);
	private static final String[] WINDOWS = { "inventory", "equipment", "character", "kin", "options" };	// key bindings, in the buttons' order

	private final MenuGrid menu;
	private final APXUtils.Mine actions;
	private final Resource[] buttons;
	private Resource pressed, dragging;

	MainMenu(MenuGrid menu, APXUtils.Mine actions) {
		super(Coord.z, Coord.z, menu.parent);
		this.menu = menu;
		this.actions = actions;
		buttons = new Resource[] { actions.invElement.res, actions.equipElement.res, actions.charElement.res,
				actions.buddyElement.res, actions.optElement.res };
		place();
	}

	boolean holds(Resource r) {
		for (Resource b : buttons)
			if (b.name.equals(r.name))
				return true;
		return false;
	}

	/** The bar's width, and how far it reaches above the menu when on top of it. */
	Coord dock() {
		return new Coord(Math.max(menu.sz.x, row() + 2 * PAD), PAD + MenuGrid.bg.sz().y + CAPTION - OVERLAP);
	}

	/** On top of the menu, or underneath when the menu is at the top of the screen. */
	private void place() {
		Coord dock = dock();
		int w = dock.x;
		int h = dock.y + OVERLAP;
		boolean below = menu.c.y - dock.y < 0;
		if (below)
			h = 2 * PAD + MenuGrid.bg.sz().y;
		sz = new Coord(w, h);
		c = new Coord(menu.c.x + (menu.sz.x - w) / 2, below ? menu.c.y + menu.sz.y - OVERLAP : menu.c.y - h + OVERLAP);
		visible = menu.visible;
	}

	private int row() {
		return buttons.length * MenuGrid.bgsz.x + 1;
	}

	private Coord slot(int i) {
		int x = (COLUMN + row() + PAD <= sz.x) ? COLUMN : (sz.x - row()) / 2;	// lined up with the grid if there is room
		return new Coord(x + i * MenuGrid.bgsz.x, PAD);
	}

	private Resource bhit(Coord c) {
		for (int i = 0; i < buttons.length; i++)
			if (c.isect(slot(i), MenuGrid.bg.sz()))
				return buttons[i];
		return null;
	}

	private boolean open(Resource button) {
		Widget w;
		if (button == actions.invElement.res)
			w = ui.m_util.findWindowWidget("Inventory");
		else if (button == actions.equipElement.res)
			w = ui.m_util.findWindowWidget("Equipment");
		else if (button == actions.charElement.res)
			w = ui.wnd_char;
		else if (button == actions.buddyElement.res)
			w = BuddyWnd.getInstance();
		else
			w = (ui.slenhud == null) ? null : ui.slenhud.optwnd;
		return w != null && w.visible && ActionSearch.linked(w, w.parent);
	}

	public void update(long dt) {
		place();
		super.update(dt);
	}

	public void draw(GOut g) {
		Window.drawbg(g, sz);
		Window.wbox.draw(g, Coord.z, sz);

		for (int i = 0; i < buttons.length; i++) {
			Coord p = slot(i);
			g.image(MenuGrid.bg, p);
			Resource.Image img = buttons[i].layer(Resource.imgc);
			if (img == null)
				continue;
			g.image(img.tex(), p.add(1, 1));
			Color tint = (buttons[i] == pressed) ? PRESSED : open(buttons[i]) ? OPEN : null;
			if (tint != null) {
				g.chcolor(tint);
				g.frect(p.add(1, 1), img.tex().sz());
				g.chcolor();
			}
		}

		if (dragging != null) {
			final Tex dt = dragging.layer(Resource.imgc).tex();
			ui.drawafter(new UI.AfterDraw() {
				public void draw(GOut g) {
					g.image(dt, ui.mc.add(dt.sz().div(2).inv()));
				}
			});
		}
	}

	private Resource curttr = null;
	private boolean curttl = false;
	private KeyBinding.Key curttk;
	private Text curtt = null;
	private long hoverstart;

	public Object tooltip(Coord c, boolean again) {
		Resource res = bhit(c);
		long now = System.currentTimeMillis();
		if (res == null) {
			hoverstart = now;
			return ("");
		}
		if (!again)
			hoverstart = now;
		boolean ttl = (now - hoverstart) > 500;
		KeyBinding.Key key = KeyBinding.get(WINDOWS[Arrays.asList(buttons).indexOf(res)]).key();
		if ((res != curttr) || (ttl != curttl) || !key.equals(curttk)) {
			curtt = MenuGrid.rendertt(res, ttl, key.equals(KeyBinding.Key.NONE) ? null : key.toString());
			curttr = res;
			curttl = ttl;
			curttk = key;
		}
		return (curtt);
	}

	public boolean mousedown(Coord c, int button) {
		parent.setfocus(menu);
		menu.raise();
		if (button == 1) {
			pressed = bhit(c);
			if (pressed != null) {
				ui.grabmouse(this);
			} else {
				// the rest of the bar moves the menu, and itself with it
				ui.grabmouse(menu);
				menu.dm = true;
				menu.doff = c.add(this.c).add(menu.c.inv());
			}
		}
		return (true);
	}

	public void mousemove(Coord c) {
		if (pressed != null && dragging == null && bhit(c) != pressed)
			dragging = pressed;		// onto a toolbar
	}

	public boolean mouseup(Coord c, int button) {
		if (button == 1 && pressed != null) {
			if (dragging != null)
				ui.dropthing(ui.root, ui.mc, dragging);
			else if (bhit(c) == pressed)
				menu.use(pressed);
			pressed = dragging = null;
			ui.grabmouse(null);
		}
		return (true);
	}
}
