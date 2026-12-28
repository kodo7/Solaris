package haven;

import java.awt.Color;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/**
 * The floating window that the server's crafting widgets go into, with a tab for each recipe used. There is one
 * per UI, so each account has its own; its place and its tabs last until logout.
 */
public class CraftWindow extends Window {
	static final int MAXTABS = 14;
	/** Wide enough for all the tabs. */
	static final int TABS_W = MAXTABS * Inventory.invSqSizeSubOne.x + 1;
	/** How long the window waits for the next recipe, or for its ingredients, before it gives up on them. */
	static final long SWAP_MS = 500;
	static final int TABS_H = 36;
	static final Coord CONTENT = new Coord(430, 100);

	/** Newest first. */
	final List<Resource> recipes = new ArrayList<Resource>();
	/** The recipe of the window that came last, which the key opens again. */
	Resource last;
	/** Asked for by a tab or the key, so it keeps its place among the tabs. */
	private Resource own;
	/** The server's newest crafting widget, and the one on the screen: the one before, until the newest is ready. */
	private Makewindow newest, shown;
	private long since;

	private CraftWindow(Widget parent) {
		super(Coord.z, new Coord(Math.max(CONTENT.x, TABS_W), CONTENT.y + TABS_H), parent, "Crafting");
		visible = false;
		if (!restored())
			c = parent.sz.sub(sz).div(new Coord(2, 3));
		new Tabs();
	}

	static CraftWindow of(UI ui) {
		synchronized (ui) {
			if (ui.craftwnd == null)
				ui.craftwnd = new CraftWindow(ui.root);
			return ui.craftwnd;
		}
	}

	/** Sees what goes to the server, to know which recipe the next crafting widget is for. */
	static void sending(UI ui, Widget sender, String msg, Object[] args) {
		Resource res = null;
		if (msg.equals("act") && args.length > 0 && "craft".equals(args[0])) {
			res = recipe(ui, args);
		} else if (msg.equals("belt") && sender == ui.slenhud && Integer.valueOf(1).equals(args[1])) {
			Indir<Resource> belt = ToolbarWnd.getbelt((Integer) args[0]);
			Resource r = (belt == null) ? null : belt.get();
			if (r != null && !r.loading) {
				Resource.AButton b = r.layer(Resource.action);
				if (b != null && b.ad.length > 0 && b.ad[0].equals("craft"))
					res = r;
			}
		}
		if (res != null)
			ui.craftRecipe = res;
	}

	private static Resource recipe(UI ui, Object[] act) {
		Collection<Resource> paginae = ui.sess.glob.paginae;
		synchronized (paginae) {
			for (Resource r : paginae) {
				if (r.loading)
					continue;
				Resource.AButton b = r.layer(Resource.action);
				if (b != null && Arrays.equals(b.ad, act))
					return r;
			}
		}
		return null;
	}

	/** A crafting widget has come from the server. */
	void added(Makewindow m) {
		newest = m;
		since = System.currentTimeMillis();
		if (!visible || shown == null) {
			swap();
			if (!visible) {
				raise();
				show();
			}
		} else {
			m.visible = false;		// the old one stays until the ingredients are here
		}
		Resource res = ui.craftRecipe;
		ui.craftRecipe = null;
		if (res != null) {
			if (res != own || !recipes.contains(res)) {
				recipes.remove(res);
				recipes.add(0, res);
				while (recipes.size() > MAXTABS)
					recipes.remove(recipes.size() - 1);
			}
			last = res;
		}
		own = null;
		// a window that nobody asked for may still be the last recipe again
		if (last != null && (res != null || last.layer(Resource.action).name.equalsIgnoreCase(m.craft_name))) {
			String[] act = last.layer(Resource.action).ad;
			if (act.length > 1)
				m.softcap = Softcaps.get(act[1]);
		}
	}

	/** The server has removed a crafting widget. It may be about to send the next one. */
	void removed(Makewindow m) {
		if (m == newest) {
			newest = null;
			since = System.currentTimeMillis();
		}
	}

	private void swap() {
		if (shown != null)
			shown.visible = false;
		shown = newest;
		shown.visible = true;
	}

	@Override
	public void update(long dt) {
		super.update(dt);
		boolean waited = System.currentTimeMillis() - since > SWAP_MS;
		if (newest == null) {
			if (visible && waited)
				hide();
		} else if (shown != newest && (newest.is_ready || waited)) {
			swap();
		}
	}

	/** The key: closes the window, or opens the last recipe again. False: there is none yet. */
	boolean toggle() {
		if (visible)
			close();
		else if (last != null)
			open(last);
		else
			return false;
		return true;
	}

	private void open(Resource res) {
		if (ui.menugrid == null)
			return;
		own = res;
		ui.menugrid.use(res);		// exactly what a click in the menu does
	}

	private void close() {
		if (newest != null)
			newest.closeMe();
		hide();
	}

	@Override
	protected boolean focusOnOpen() {
		return false;
	}

	@Override
	public void wdgmsg(Widget sender, String msg, Object... args) {
		if (sender == cbtn || (sender == this && msg.equals("close")))
			close();
		else
			super.wdgmsg(sender, msg, args);
	}

	@Override
	public boolean type(char key, KeyEvent ev) {
		return visible && super.type(key, ev);
	}

	@Override
	public void cdraw(GOut g) {
		if (shown != null && shown.dead)	// no longer a child, but not yet replaced
			shown.draw(g.reclip(shown.c, shown.sz));
	}

	@Override
	public void destroy() {
		if (ui.make_window != null && ui.make_window.parent == this)
			ui.make_window = null;
		ui.craftwnd = null;
		super.destroy();
	}

	private class Tabs extends Widget {
		private final Coord cell = Inventory.invsq.sz();

		Tabs() {
			super(Coord.z, new Coord(TABS_W, TABS_H), CraftWindow.this);
		}

		private Resource at(Coord c) {
			if (c.x < 0 || c.y < 0 || c.y >= cell.y)
				return null;
			int i = c.x / (cell.x - 1);
			return (i < recipes.size()) ? recipes.get(i) : null;
		}

		@Override
		public void draw(GOut g) {
			for (int i = 0; i < recipes.size(); i++) {
				Coord p = new Coord(i * (cell.x - 1), 0);
				Resource res = recipes.get(i);
				g.image(Inventory.invsq, p);
				Resource.Image img = res.layer(Resource.imgc);
				if (img != null)
					g.image(img.tex(), p.add(1, 1));
			}
			int sel = recipes.indexOf(last);
			if (sel >= 0) {
				g.chcolor(Color.YELLOW);
				g.rect(new Coord(sel * (cell.x - 1), 0), cell);
				g.chcolor();
			}
		}

		@Override
		public boolean mousedown(Coord c, int button) {
			Resource res = at(c);
			if (button != 1 || res == null)
				return false;		// the window can be dragged by the rest of the row
			open(res);
			return true;
		}

		@Override
		public Object tooltip(Coord c, boolean again) {
			Resource res = at(c);
			return (res == null) ? null : res.layer(Resource.action).name;
		}
	}
}
