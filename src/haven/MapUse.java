package haven;

import addons.PathWalker;

/**
 * Right click on something shown on the minimap: the same as a right click on the thing itself, but it also
 * finds the way there. Small animals run away, so it keeps after those until it has them.
 */
public class MapUse extends Errand {
	private static final int LONGEST = 60000;
	private final Gob gob;

	private static final String[] SMALL = {"hare", "rabbit", "hen", "chicken", "frog", "rat", "moth", "dragonfly", "ladybug"};

	private boolean fetch = false;

	private MapUse(UI ui, Gob gob) {
		super(ui, "Map click");
		this.gob = gob;
	}

	public static void use(UI ui, Gob gob) {
		ui.mainview.glob.oc.movequeue.clear();
		if (ui.modflags() == 1 && PickAll.wants(gob)) PickAll.pick(ui, gob);
		else new MapUse(ui, gob).begin();
	}

	/** Goes after this small animal until it is caught. */
	static MapUse fetch(UI ui, Gob gob) {
		MapUse m = new MapUse(ui, gob);
		m.fetch = true;
		ui.mainview.glob.oc.movequeue.clear();
		m.begin();
		return m;
	}

	/** Look at all its pictures: the first one of a dragonfly is the shadow of a rat. */
	private static boolean small(Gob gob) {
		boolean ret = false;
		for (String name : gob.resnames()) {
			if (MapView.deadBody(name)) return false;
			for (String s : SMALL) if (name.matches(".*/kritter/" + s + "\\b.*")) ret = true;
		}
		return ret;
	}

	/** Its menu is for the player, like any other. */
	protected boolean ownMenus() {
		return false;
	}

	protected void work() throws InterruptedException {
		ui.m_util.stop = false;
		boolean boat = mv.boatTest(), small = fetch || small(gob);
		Coord at = position(), to = gob.getr();
		if (at == null) return;
		FlowerMenu before = ui.popupMenu;
		boolean around = blocked(at, to, boat), again = false;
		if (around) walk(new PathWalker(ui.m_util, to));
		else click(null, gob);
		int idle = 0, since = 0;
		for (int t = 0; t < LONGEST; t += 50) {
			if (!pause(50) || answered || mv.glob.oc.getgob(gob.id) != gob) return;		// ended, or it is gone: picked, caught
			FlowerMenu menu = ui.popupMenu;
			if (menu != null && menu != before) {
				if (fetch && has(menu)) {
					choose(before = menu, PickAll.OPTIONS);
					continue;
				}
				menu.target = gob;					// not what lies in the world behind the map
				return;
			}
			if ((at = position()) == null) return;
			Coord now = gob.getr();
			double d = at.dist(now);
			boolean moved = now.dist(to) > 2 * TILE;
			idle = moving() || walkerRuns() || busy() ? 0 : idle + 50;
			since += 50;
			if (around) {							// on the way there, along the pathfinder's path
				if (d > 3 * TILE && idle < 300 && !(moved && since >= 1000)) continue;
				boolean still = d > 3 * TILE && blocked(at, now, boat);
				if (still && !moved && d > 5 * TILE) {
					say("I can not find a way there.");
					return;
				}
				around = still && moved;
				if (around) walk(new PathWalker(ui.m_util, now));
				else click(null, gob);
			} else if (small && since >= 700 && (moved || idle >= 700)) {		// after it
				around = blocked(at, now, boat);
				if (around) walk(new PathWalker(ui.m_util, now));
				else click(null, gob);
			} else if (idle >= 1500) {
				if (again || small || d <= 3 * TILE) return;			// there, and it has no menu
				again = around = true;
				walk(new PathWalker(ui.m_util, now));
			} else {
				continue;
			}
			to = now;
			since = idle = 0;
		}
	}

	private static boolean has(FlowerMenu menu) {
		for (String o : PickAll.OPTIONS) if (menu.haveOpt(o)) return true;
		return false;
	}

	private boolean blocked(Coord at, Coord to, boolean boat) {
		return at.dist(to) > 3 * TILE && !ui.m_util.freePath(at, to, boat, clear(ui.m_util.getAllCorrectedHitboxes(boat, false, ui.m_util.walkable(gob)), at));
	}
}
