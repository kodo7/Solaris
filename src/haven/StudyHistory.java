package haven;

import java.awt.Color;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Behind the items of the study: a faded picture of the curio that was last in each slot that is empty now. The
 * pictures are no items, so neither bots nor the study totals count them. Each character has a history of its own.
 */
class StudyHistory extends Widget {
	private static final Color FADED = new Color(255, 255, 255, 128);

	private final Inventory inv;
	private final String pref;
	private Set<Curio> curios = new LinkedHashSet<Curio>();		// those in the study now, and those that were

	/** A curio and the slots it covers. */
	private static class Curio {
		final Coord c, slots;		// where its item is in the grid, and how many slots wide and high it is
		final Resource res;
		private Tex tex = null;
		private boolean broken = false;

		Curio(Coord c, Coord slots, Resource res) {
			this.c = c;
			this.slots = slots;
			this.res = res;
		}

		/** Do they share a slot? */
		boolean overlaps(Coord oc, Coord oslots) {
			Coord a = c.div(Inventory.invSqSizeSubOne), b = oc.div(Inventory.invSqSizeSubOne);
			return a.x < b.x + oslots.x && b.x < a.x + slots.x && a.y < b.y + oslots.y && b.y < a.y + slots.y;
		}

		/** The picture, or null while it loads and if it can not be loaded. */
		Tex tex() {
			if (tex == null && !broken && !res.loading) {
				Resource.Image img = res.layer(Resource.imgc);
				if (img == null)
					broken = true;
				else
					tex = img.tex();
			}
			return tex;
		}

		public boolean equals(Object o) {
			if (!(o instanceof Curio))
				return false;
			Curio other = (Curio) o;
			return c.equals(other.c) && slots.equals(other.slots) && res.name.equals(other.res.name);
		}

		public int hashCode() {
			return res.name.hashCode() + 31 * c.x + 1009 * c.y;
		}
	}

	/** Adds one for a new grid, if that is the study's. */
	static void attach(Inventory inv) {
		if (inv.parent instanceof CharWnd.Study)
			new StudyHistory(inv);
	}

	private StudyHistory(Inventory inv) {
		super(Coord.z, inv.sz, inv);
		this.inv = inv;
		pref = "studyhistory-" + Integer.toHexString(Account.here().charName.toLowerCase().hashCode());
		for (String s : Utils.getpref(pref, "").split(";")) {
			if (s.matches("\\d+,\\d+,\\d+,\\d+,.+")) {
				String[] f = s.split(",", 5);
				curios.add(new Curio(new Coord(Integer.parseInt(f[0]), Integer.parseInt(f[1])),
						new Coord(Integer.parseInt(f[2]), Integer.parseInt(f[3])), Resource.load(f[4])));
			}
		}
	}

	public void update(long dt) {
		sz = inv.sz;
		Set<Curio> now = new LinkedHashSet<Curio>();
		for (Widget w = inv.child; w != null; w = w.next) {
			if (!inGrid(w))
				continue;
			Resource res = ((Item) w).res.get();
			if (res != null)		// pictures can load late
				now.add(new Curio(new Coord(w.c), slots((Item) w), res));
		}
		// the curios that are there now replace everything that was on any of their slots
		Set<Curio> next = new LinkedHashSet<Curio>(now);
		for (Curio old : curios) {
			boolean replaced = false;
			for (Curio curio : now)
				replaced |= old.overlaps(curio.c, curio.slots);
			if (!replaced)
				next.add(old);
		}
		if (!next.equals(curios)) {
			curios = next;
			save();
		}
		super.update(dt);
	}

	public void draw(GOut g) {
		if (!Config.studyHistory)
			return;
		g.chcolor(FADED);
		for (Curio curio : curios) {
			if (!taken(curio))
				g.image(curio.tex(), curio.c);		// draws nothing while there is no picture
		}
		g.chcolor();
	}

	/** An item of the grid, not one that is held over it. */
	private static boolean inGrid(Widget w) {
		return w instanceof Item && !((Item) w).isDragging;
	}

	/** How many slots wide and high the item is; one while its picture is not here. */
	private static Coord slots(Item item) {
		Coord n = item.size();
		return new Coord(Math.max(1, n.x), Math.max(1, n.y));
	}

	/** Does an item lie on any of these slots now? */
	private boolean taken(Curio curio) {
		for (Widget w = inv.child; w != null; w = w.next) {
			if (inGrid(w) && curio.overlaps(w.c, slots((Item) w)))
				return true;
		}
		return false;
	}

	private void save() {
		StringBuilder b = new StringBuilder();
		for (Curio curio : curios) {
			b.append(curio.c.x).append(',').append(curio.c.y).append(',');
			b.append(curio.slots.x).append(',').append(curio.slots.y).append(',');
			b.append(curio.res.name).append(';');
		}
		Utils.setpref(pref, b.toString());
	}
}
