package haven;

import addons.PathWalker;
import java.util.HashSet;
import java.util.Set;

/** Shift + right click on something lying on the ground: picks up everything of that kind nearby. */
public class PickAll extends Errand {
	static final int RANGE = 40 * TILE;			// from where the click was
	static final String[] OPTIONS = {"Pick", "Pick up", "Gather", "Collect", "Take"};
	private final String kind;
	private final Coord around;
	private final int first;
	private final Set<Integer> skip = new HashSet<Integer>();
	private boolean full = false, one = false;
	private static final int STEP = 10;			// ms between two looks
	private FlowerMenu used = null;				// this menu had its answer, it is only still fading away
	private boolean shows = true;				// the open bag shows what comes into it

	private PickAll(UI ui, Gob gob) {
		super(ui, "Pick up all");
		this.kind = gob.resname();
		this.around = gob.getr();
		this.first = gob.id;
	}

	/** Dropped items and herbs. */
	public static boolean wants(Gob gob) {
		if (gob == null) return false;
		String name = gob.resname();
		return name.contains("gfx/terobjs/items/") || (name.contains("gfx/terobjs/herbs/") && !name.contains("flotsam"));
	}

	public static void pick(UI ui, Gob gob) {
		new PickAll(ui, gob).begin();
	}

	/** Only this one. */
	static PickAll one(UI ui, Gob gob) {
		PickAll p = new PickAll(ui, gob);
		p.one = true;
		p.begin();
		return p;
	}

	protected void work() throws InterruptedException {
		int got = 0, failed = 0;
		Gob next = mv.glob.oc.getgob(first);
		if (held() != null) {
			say("Your hand is full.");
			return;
		}
		if (one) {
			boolean ok = next != null && take(next);
			if (going() && full) say("There is no more room.");
			else if (going() && !ok) say("I can not get it.");
			return;
		}
		while (next != null && going()) {
			if (take(next)) {
				got++;
				failed = 0;
			} else {
				if (!going()) return;
				skip.add(next.id);
				failed++;
			}
			if (full || failed >= 3) break;
			next = nearest();
		}
		if (!going()) return;
		String what = got == 1 ? "Picked up 1." : "Picked up " + got + ".";
		if (full) say(what + " There is no more room.");
		else if (!skip.isEmpty()) say(what + " Could not get " + (failed >= 3 ? "the others." : skip.size() + "."));
		else if (got > 1) say(what);
	}

	private Gob nearest() {
		Coord at = position();
		if (at == null) return null;
		Gob best = null;
		double min = 0;
		synchronized (mv.glob.oc) {
			for (Gob g : mv.glob.oc) {
				if (skip.contains(g.id) || !kind.equals(g.resname()) || g.getr().dist(around) > RANGE) continue;
				if (g.getattr(Following.class) != null) continue;	// somebody carries it
				double d = g.getr().dist(at);
				if (best == null || d < min) {
					best = g;
					min = d;
				}
			}
		}
		return best;
	}

	private boolean there(Gob g) {
		return mv.glob.oc.getgob(g.id) == g;
	}

	private boolean take(Gob g) throws InterruptedException {
		Coord at = position();
		if (at == null) return false;
		Coord to = g.getr();
		boolean around = at.dist(to) > 2 * TILE && !ui.m_util.freePath(at, to, false);
		boolean again = false, chosen = false;
		int had = inBag(), look = 0;
		FlowerMenu open = ui.popupMenu;
		if (open != null && open != used) choose(used = open);
		if (around) walk(new PathWalker(ui.m_util, to));
		else click(null, g);
		int idle = 0;
		while (there(g)) {
			if (!pause(STEP)) return false;
			FlowerMenu menu = ui.popupMenu;
			if (menu != null && menu != used && !chosen) {
				used = menu;
				if (!choose(menu, OPTIONS)) return false;
				chosen = true;
				idle = 0;
			}
			if (picked() != null) {				// this one, or the one before came late
				stow(had);
				if (full) return true;
				for (int t = 0; t < 200 && there(g); t += STEP) if (!pause(STEP)) return false;
				if (!there(g)) return true;
				had = inBag();
				chosen = false;
				idle = 0;
				click(null, g);
				continue;
			}
			at = position();
			if (at == null) return false;
			double d = at.dist(to);
			idle = moving() || walkerRuns() || busy() ? 0 : idle + STEP;
			if (around) {					// on the way there, along the pathfinder's path
				boolean free = (look += STEP) % 100 == 0 && ui.m_util.freePath(at, to, false);	// round the corner
				if (d > 1.5 * TILE && idle < 300 && !free) continue;
				if (d > 4 * TILE && !free) return false;		// it knows no way
				around = false;
				idle = 0;
				click(null, g);
			} else if (idle >= 1500 && !again) {		// something is in the way after all
				again = true;
				chosen = false;
				idle = 0;
				around = d > 2 * TILE;
				if (around) walk(new PathWalker(ui.m_util, to));
				else click(null, g);
			} else if (idle >= 2500) {
				return false;
			}
		}
		stow(had);
		return true;
	}

	/** What a pick brought onto the mouse, not what a hand key lifted. */
	private Item picked() {
		Item item = held();
		return item == null || item.fromHand ? null : item;
	}

	/** How many things are in the bag, or -1 when it is not open. */
	private int inBag() {
		synchronized (ui) {
			Inventory bag = ui.m_util.getInventory("Inventory");
			if (bag == null) return -1;
			int n = 0;
			for (Widget w = bag.child; w != null; w = w.next) if (w instanceof Item) n++;
			return n;
		}
	}

	/**
	 * What does not go into the bag by itself comes into the hand: put it where there is room. "had" is
	 * how many things were in the bag: as soon as there are more, there is nothing to wait for.
	 */
	private void stow(int had) throws InterruptedException {
		int longest = had >= 0 && shows ? 300 : 80;
		for (int t = 0; picked() == null; t += STEP) {
			if (had >= 0 && inBag() > had) return;
			if (t >= longest) {
				shows = false;
				return;
			}
			if (!pause(STEP)) return;
		}
		Item item = picked();
		if (item == null) return;
		synchronized (ui) {
			Inventory bag = ui.m_util.getInventory("Inventory");
			Coord free = bag == null ? null : room(bag, item);
			if (free == null) {
				full = true;
				return;
			}
			bag.wdgmsg("drop", free);
		}
		for (int t = 0; t < 2000 && picked() != null; t += STEP) if (!pause(STEP)) return;
		if (picked() != null) full = true;
	}

	/** The first place in the bag where this fits, or null. */
	static Coord room(Inventory bag, Item item) {
		Coord sq = Inventory.invSqSizeSubOne, need = cells(item.sz, sq);
		boolean[][] used = new boolean[bag.isz.x][bag.isz.y];
		for (Widget w = bag.child; w != null; w = w.next) {
			if (!(w instanceof Item)) continue;
			Coord at = w.c.add(sq.div(2)).div(sq), size = cells(w.sz, sq);
			for (int x = 0; x < size.x; x++)
				for (int y = 0; y < size.y; y++)
					if (at.x + x >= 0 && at.y + y >= 0 && at.x + x < bag.isz.x && at.y + y < bag.isz.y) used[at.x + x][at.y + y] = true;
		}
		for (int y = 0; y + need.y <= bag.isz.y; y++) {
			for (int x = 0; x + need.x <= bag.isz.x; x++) {
				boolean ok = true;
				for (int i = 0; i < need.x && ok; i++)
					for (int j = 0; j < need.y && ok; j++) ok = !used[x + i][y + j];
				if (ok) return new Coord(x, y);
			}
		}
		return null;
	}

	private static Coord cells(Coord size, Coord sq) {
		return new Coord(Math.max(1, (size.x + sq.x / 2) / sq.x), Math.max(1, (size.y + sq.y / 2) / sq.y));
	}
}
