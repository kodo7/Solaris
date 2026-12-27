package haven;

import addons.PathWalker;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import union.JSBotUtils;
import union.JSThread;

/**
 * Something the character does by itself for a while after one click or key: walking to a place on the
 * map, picking up everything of a kind, drinking. Only one at a time; a click in the world ends it.
 */
public abstract class Errand extends Thread {
	static final int TILE = 11;

	/** What there is once per account. */
	static class Mine {
		volatile Errand current = null;
	}

	private static Mine my() {
		return Account.here().own(Mine.class);
	}

	protected final UI ui;
	protected final MapView mv;
	protected volatile boolean stopped = false;
	volatile boolean answered = false;		// a menu opened and an option was taken right away (see FlowerMenu)

	protected Errand(UI ui, String name) {
		super(name);
		this.ui = ui;
		this.mv = ui.mainview;
		setDaemon(true);
	}

	public static Errand current() {
		Errand e = my().current;
		return e != null && !e.stopped && (e.isAlive() || e.getState() == Thread.State.NEW) ? e : null;
	}

	/** Ends the one before and starts this one. */
	public void begin() {
		synchronized (ui) {
			cancel();
			ui.firstOption.forget();		// this replaces what the last click was for
			my().current = this;
		}
		start();
	}

	/** The player does something else. Returns whether there was anything to end. */
	public static boolean cancel() {
		Errand e = current();
		if (e == null) return false;
		synchronized (e.ui) {
			e.stopped = true;
			if (my().current == e) my().current = null;
			PathWalker w = e.mv.walk;
			if (w != null && w.isAlive()) w.stopPF();	// do not wait for it, the game's own thread is here
		}
		return true;
	}

	/** Like cancel, and the character stands still. */
	public static boolean halt() {
		Errand e = current();
		if (!cancel()) return false;
		Coord at = e.position();
		if (at != null) e.mv.wdgmsg("click", JSBotUtils.getCenterScreenCoord(), at, 1, 0);
		return true;
	}

	public void run() {
		try {
			work();
		} catch (InterruptedException e) {
			// the client is closing
		} catch (RuntimeException e) {
			System.out.println("[" + getName() + "] stopped:");
			e.printStackTrace();
		} finally {
			synchronized (ui) {
				if (my().current == this) my().current = null;
			}
		}
	}

	protected abstract void work() throws InterruptedException;

	/** Does it choose from the menus that open meanwhile? */
	protected boolean ownMenus() {
		return true;
	}

	/** What we stand in ourselves does not block the way out. */
	protected static ArrayList<Rectangle> clear(List<Rectangle> all, Coord me) {
		ArrayList<Rectangle> ret = new ArrayList<Rectangle>();
		for (Rectangle r : all)
			if (me.x < r.x || me.y < r.y || me.x > r.x + r.width || me.y > r.y + r.height) ret.add(r);
		return ret;
	}

	/** False when this one should end: the player did something else, or logged out. */
	protected boolean pause(int ms) throws InterruptedException {
		Thread.sleep(ms);
		return going();
	}

	protected boolean going() {
		return !stopped && UI.getInstance() == ui && ui.mainview == mv;
	}

	protected void say(String msg) {
		synchronized (ui) {
			if (UI.getInstance() == ui && ui.slenhud != null) ui.slenhud.error(msg);
		}
	}

	protected Gob me() {
		return mv.glob.oc.getgob(mv.playergob);
	}

	protected Coord position() {
		Gob me = me();
		return me == null ? null : me.getc();		// getr is only where the last step began, until it ends
	}

	protected boolean moving() {
		return moving(me());
	}

	static boolean moving(Gob me) {
		if (me == null) return false;
		Moving m = me.getattr(Moving.class);
		if (m instanceof Following) {					// in a boat or on a horse: does that move?
			Gob ride = ((Following) m).tgt();
			return ride != null && ride.getattr(Moving.class) != null;
		}
		return m != null;
	}

	protected boolean walkerRuns() {
		PathWalker w = mv.walk;
		return w != null && w.isAlive() && ui.m_util.PFrunning;
	}

	/** Ends the pathfinder and waits until it has. */
	protected void stopWalker() {
		PathWalker w = mv.walk;
		if (w == null || !w.isAlive()) return;
		w.stopPF();
		if (w == Thread.currentThread()) return;
		try {
			w.join(1000);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	protected void walk(PathWalker w) {
		stopWalker();
		synchronized (ui) {				// not after the player did something else
			if (stopped) return;
			mv.startWalk(w);
			w.start();
		}
	}

	/** A left click on the ground (gob is null) or a right click on an object. */
	protected void click(Coord c, Gob gob) {
		stopWalker();
		synchronized (ui) {
			if (stopped) return;
			if (gob == null) mv.wdgmsg("click", JSBotUtils.getCenterScreenCoord(), c, 1, 0);
			else ui.m_util.clickWorldObject(3, gob);
		}
	}

	/** The item in the mouse hand. */
	protected Item held() {
		return held(ui);
	}

	static Item held(UI ui) {
		synchronized (ui) {
			for (Widget w = ui.root.child; w != null; w = w.next)
				if (w instanceof Item && ((Item) w).isDragging) return (Item) w;
		}
		return null;
	}

	/** Picks one of these from the right-click menu. False: it has none of them, and is closed. */
	protected boolean choose(FlowerMenu menu, String... names) {
		synchronized (ui) {
			if (ui.popupMenu != menu) return false;
			for (String n : names) {
				if (menu.haveOpt(n)) {
					menu.SelectOpt(n);
					return true;
				}
			}
			menu.closeMenu();
			return false;
		}
	}

	protected static boolean busy() {
		return JSBotUtils.haveHourGlass();
	}

	static boolean scriptRuns() {
		synchronized (JSThread.threads()) {
			for (JSThread t : JSThread.threads().values())
				if (t.isAlive()) return true;
		}
		return false;
	}
}
