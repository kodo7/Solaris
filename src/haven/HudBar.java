package haven;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/**
 * A bar of the HUD that the player places: a meter, the speed bar or the aiming bar. It is drawn by the client, dragged
 * to where it is wanted and sized by its lower right corner; windows.conf remembers both. While dragged or sized it
 * snaps to the other bars and to the window (HudSnap), unless Shift is held. Ctrl+drag takes along the bars snapped to
 * it. A right click locks it: it stays where it is, and left clicks go through it. Another one unlocks it.
 * With the old bars switched on it is instead as the game has it: see drawOld.
 */
public abstract class HudBar extends Widget {
	static final Coord DEFSZ = new Coord(210, 26), MINSZ = new Coord(80, 16), MAXSZ = new Coord(800, 80);
	static final int GRIP = 12;			// the corner that sizes it
	static final int GAP = 4;			// between two that are snapped together
	static final int NO_AVATAR = 95;		// how far left they start out while our portrait is hidden
	private static final int DRAG_PX = 3;
	private static final int LOCKED_ALPHA = 230;	// how solid a locked one is drawn, of 255: 10% see-through

	final Coord home;				// where the server put it
	private Tex face;
	private Coord facesz;
	private boolean facelit;
	volatile boolean stale;				// what it shows has changed

	private boolean hover, resizing, dragged;
	private boolean held;				// moving with a drag, its own or another one's
	private Coord grab, startsz;			// while the mouse has hold of it
	private List<HudBar> group;			// and what moves with it, itself first

	HudBar(Coord c, Widget parent) {
		super(c, new Coord(DEFSZ), parent);
		home = new Coord(c);
	}

	/** What its keys in windows.conf start with. */
	abstract String key();

	/** Where it is as long as the player has not put it anywhere. */
	abstract Coord spot();

	abstract BufferedImage render(boolean lit);

	/** The size of the old bar. */
	abstract Coord oldSize();

	/** Where the old bar is: where the server put it, only making way for the portrait. */
	Coord oldSpot() {
		return new Coord(Config.showMyAvatar ? home.x : home.x - NO_AVATAR, home.y);
	}

	/** The old bar, as the game drew it before. */
	abstract void drawOld(GOut g);

	/** A press of the button that did not turn into a drag. */
	void click(Coord at) {
	}

	boolean locked() {
		return "true".equals(Config.window_props.getProperty(key() + "_locked"));
	}

	/** Once locked it has a place of its own: where one starts out changes, as with the sizes of other meters. */
	private void lock(boolean on) {
		if (on && (saved("_pos") == null))
			pin();
		Config.setWindowOpt(key() + "_locked", on);
	}

	/** Does our size decide where that one is, as long as neither has been moved? */
	boolean carries(HudBar o) {
		return false;
	}

	public void update(long dt) {
		super.update(dt);
		if (Config.oldBars) {
			if (grab != null)
				release();
			hover = false;
			sz = oldSize();
			c = oldSpot();
			return;
		}
		if ((grab != null) && !ui.grabbingmouse(this))
			finish();		// something else took the mouse, the button will not come up for us
		if (held)
			return;
		Coord set = saved("_sz");
		sz = (set == null) ? new Coord(DEFSZ) : limit(set);
		Coord at = saved("_pos");
		c = inside((at != null) ? at : spot(), sz);
	}

	private Coord saved(String what) {
		String s = Config.window_props.getProperty(key() + what);
		try {
			return (s == null) ? null : new Coord(s);
		} catch (RuntimeException e) {
			return null;
		}
	}

	/** The room to leave for it among those not moved: its size or, once moved, the size it had when it left. */
	Coord room() {
		Coord slot = (saved("_pos") == null) ? sz : saved("_slot");
		return (slot == null) ? DEFSZ : slot;
	}

	/** Within the smallest and largest size, and never so high for its width that there is no room for a meter's bar. */
	private static Coord limit(Coord s) {
		int h = Utils.clip(s.y, MINSZ.y, MAXSZ.y);
		return new Coord(Utils.clip(s.x, Math.max(MINSZ.x, 3 * h), MAXSZ.x), h);
	}

	/** The place nearest to this one where all of a box of this size is inside of the game window. */
	private Coord inside(Coord at, Coord size) {
		Coord off = parent.rootpos(), room = MainFrame.getInnerSize().sub(size), p = at.add(off);
		return new Coord(Math.max(0, Math.min(p.x, room.x)), Math.max(0, Math.min(p.y, room.y))).sub(off);
	}

	/** What stays where it is and is not to be covered: the buffs, and the account portraits until they are moved. */
	List<Coord[]> fixtures() {
		List<Coord[]> ret = new ArrayList<Coord[]>();
		for (Widget w = parent.child; w != null; w = w.next) {
			if (w instanceof Bufflist)
				ret.add(new Coord[] { w.c, w.sz });
		}
		if (Config.window_props.getProperty("sessions_pos") == null)
			ret.add(new Coord[] { AccountBar.HOME.sub(parent.rootpos()), AccountBar.size() });
		return ret;
	}

	/** Moves a box down until it covers none of these, each {place, size}. */
	static Coord clear(Coord top, Coord size, List<Coord[]> taken) {
		for (int i = 0; i < taken.size(); i++) {
			Coord c = taken.get(i)[0], s = taken.get(i)[1];
			if ((top.x < c.x + s.x) && (c.x < top.x + size.x) && (top.y < c.y + s.y) && (c.y < top.y + size.y)) {
				top = new Coord(top.x, c.y + s.y + GAP);
				i = -1;			// look at all of them again
			}
		}
		return top;
	}

	public void draw(GOut g) {
		if (Config.oldBars) {
			drawOld(g);
			return;
		}
		boolean locked = locked(), lit = !locked && (hover || held);
		if ((face == null) || stale || (lit != facelit) || !sz.equals(facesz)) {
			stale = false;			// first, so that a change during the drawing is not lost
			if (face != null)
				face.dispose();
			face = new TexI(render(lit));
			facesz = sz;
			facelit = lit;
		}
		if (locked)
			g.chcolor(255, 255, 255, LOCKED_ALPHA);
		g.image(face, Coord.z);
		g.chcolor();
	}

	/** This one and all that are snapped to it, or to one of those. Locked ones stay behind. */
	private List<HudBar> cluster() {
		List<HudBar> in = new ArrayList<HudBar>(), out = new ArrayList<HudBar>();
		for (Widget w = parent.child; w != null; w = w.next) {
			if ((w instanceof HudBar) && (w != this) && w.visible && !((HudBar) w).locked())
				out.add((HudBar) w);
		}
		in.add(this);
		for (int i = 0; i < in.size(); i++) {
			HudBar a = in.get(i);
			for (Iterator<HudBar> it = out.iterator(); it.hasNext();) {
				HudBar b = it.next();
				if (HudSnap.joined(a.c, a.sz, b.c, b.sz)) {
					in.add(b);
					it.remove();
				}
			}
		}
		return in;
	}

	/** The boxes of the bars that are not being dragged, to snap to. */
	private List<Coord[]> others() {
		boolean unmoved = resizing && (saved("_pos") == null);
		List<Coord[]> ret = new ArrayList<Coord[]>();
		for (Widget w = parent.child; w != null; w = w.next) {
			if (!(w instanceof HudBar) || !w.visible || ((HudBar) w).held)
				continue;
			HudBar o = (HudBar) w;
			// one that our size pushes along: catching on its place would hold us back
			boolean pushed = unmoved && carries(o) && (o.saved("_pos") == null);
			ret.add(new Coord[] { pushed ? null : o.c, o.sz });
		}
		return ret;
	}

	/** Moves what is held so that this one comes to here, snapped into place and all of it inside of the window. */
	private void move(Coord to) {
		Coord ul = c, br = c.add(sz);
		for (HudBar b : group) {
			ul = new Coord(Math.min(ul.x, b.c.x), Math.min(ul.y, b.c.y));
			br = new Coord(Math.max(br.x, b.c.x + b.sz.x), Math.max(br.y, b.c.y + b.sz.y));
		}
		Coord box = br.sub(ul), at = to.add(ul.sub(c));
		if (!ui.modshift)
			at = HudSnap.place(at, box, others(), parent.rootpos().inv(), MainFrame.getInnerSize());
		Coord by = inside(at, box).sub(ul);
		for (HudBar b : group)
			b.c = b.c.add(by);
	}

	private void resize(Coord to) {
		Coord room = MainFrame.getInnerSize().sub(rootpos());
		if (!ui.modshift)
			to = HudSnap.size(c, to, others(), parent.rootpos().inv(), MainFrame.getInnerSize());
		to = limit(new Coord(to.x, Math.min(to.y, Math.min(room.y, room.x / 3))));
		sz = new Coord(Math.min(to.x, room.x), to.y);
	}

	/** Remembers where it is, and on the first move also how large it was, so that its gap stays as it is. */
	private void pin() {
		if (saved("_pos") == null)
			Config.setWindowOpt(key() + "_slot", sz.toString());
		Config.setWindowOpt(key() + "_pos", c.toString());
	}

	/** The end of a drag: remember what it did and let go. */
	private void finish() {
		if (dragged) {
			if (resizing) {
				Config.setWindowOpt(key() + "_sz", sz.toString());
			} else {
				for (HudBar b : group)
					b.pin();
			}
		}
		release();
	}

	private void release() {
		if (ui.grabbingmouse(this))
			ui.grabmouse(null);
		grab = null;
		for (HudBar b : group)
			b.held = false;
		group = null;
	}

	public boolean mousedown(Coord at, int button) {
		if (Config.oldBars)
			return false;
		if (rightHeld())
			return true;
		if ((button == 3) && (grab == null)) {
			lock(!locked());
			ui.grabmouse(this);		// so that the map does not get the release
			return true;
		}
		if ((button != 1) || locked())
			return false;			// for whatever is under it
		if (grab != null)
			release();
		resizing = at.isect(sz.sub(GRIP, GRIP), new Coord(GRIP, GRIP));
		group = (ui.modctrl && !resizing) ? cluster() : Collections.singletonList(this);
		for (HudBar b : group) {
			b.held = true;
			b.raise();
		}
		raise();
		ui.grabmouse(this);
		grab = at;
		startsz = sz;
		dragged = false;
		return true;
	}

	/** Do we have the mouse only until the right button that locked or unlocked us comes up? */
	private boolean rightHeld() {
		return (grab == null) && ui.grabbingmouse(this);
	}

	public void mousemove(Coord at) {
		if (grab == null) {
			hover = at.isect(Coord.z, sz);
			return;
		}
		Coord d = at.sub(grab);
		if (!dragged && (Math.abs(d.x) <= DRAG_PX) && (Math.abs(d.y) <= DRAG_PX))
			return;
		dragged = true;
		if (resizing)
			resize(startsz.add(d));
		else
			move(c.add(d));
	}

	public boolean mouseup(Coord at, int button) {
		if (rightHeld()) {
			ui.grabmouse(null);
			return true;
		}
		if ((grab == null) || (button != 1))
			return false;
		if (!dragged)
			click(grab);
		finish();
		hover = at.isect(Coord.z, sz);
		return true;
	}

	public Object tooltip(Coord at, boolean again) {
		return (grab != null) ? null : super.tooltip(at, again);
	}

	public void destroy() {
		if (grab != null)
			finish();		// taken away in the middle of a drag: it stays where that had got to
		if (face != null)
			face.dispose();
		super.destroy();
	}
}
