package haven;

import java.util.ArrayList;
import java.util.List;

/**
 * Ctrl + Shift + right click on an item: what is then picked from its menu is done to all of that kind in the
 * same window, one after the other.
 */
class RepeatOption extends Errand {
	private static final int STEP = 10;			// ms between two looks
	private static final int MENU = 3000;		// longest wait for a menu to come
	private static final int START = 1000;		// longest wait for the hourglass to come
	private static final int SETTLE = 200;		// this long without one after it, and it is over

	/** What there is once per account. */
	static class Mine {
		volatile RepeatOption asking = null;	// whose menu is on the way, not to be shown
	}

	private static Mine my() {
		return Account.here().own(Mine.class);
	}

	private final Item first;
	private final Widget bag;
	private final String kind;
	private final FlowerMenu before;
	private String option;
	private long until;							// a menu that comes later is not the one asked for
	private volatile int answer;				// 1: the option was taken, -1: the menu lacks it, 0: no menu yet

	private RepeatOption(UI ui, Item item) {
		super(ui, "Repeat a menu option");
		this.first = item;
		this.bag = item.parent;
		this.kind = item.GetResName();
		this.before = ui.popupMenu;
	}

	/** Is a right click on this item the start of one? */
	static boolean wants(UI ui, Item item) {
		return Config.repeatOption && ui.modflags() == 3 && item.parent instanceof Inventory
			&& !(item.parent.parent instanceof Equipory) && item.GetResName().length() > 0;
	}

	/** Call before the item is right clicked, so that nothing else answers its menu. */
	static void watch(UI ui, Item item) {
		new RepeatOption(ui, item).begin();
	}

	/** The player right clicks an item: that ends a running one, and leaves other errands alone. */
	static void end() {
		if (current() instanceof RepeatOption) cancel();
	}

	/** For a new menu: what to take from it unseen (-1: close it), or -2 when it was not asked for here. */
	static int choice(String[] options) {
		RepeatOption r = my().asking;
		if (r == null) return -2;
		my().asking = null;
		if (System.currentTimeMillis() >= r.until) return -2;
		int ret = -1;
		for (int i = 0; !r.stopped && i < options.length; i++)	// ended meanwhile: just close it
			if (options[i].equals(r.option)) ret = i;
		r.answer = ret < 0 ? -1 : 1;
		return ret;
	}

	protected void work() throws InterruptedException {
		FlowerMenu menu = opened();
		if (menu == null) return;
		while (menu.taken == -2 && ui.popupMenu == menu) if (!pause(STEP)) return;	// as long as the player likes
		if (menu.taken < 0) return;
		option = menu.menuOptions[menu.taken].name;
		if (option.equals("Eat") || option.equals("Study")) {
			say(option + " is not repeated, only done once.");
			return;
		}
		List<Item> rest = others();
		if (!rest.isEmpty()) repeat(rest);
	}

	/** The menu of the player's click, or null when none comes. */
	private FlowerMenu opened() throws InterruptedException {
		long end = System.currentTimeMillis() + MENU;
		while (System.currentTimeMillis() < end) {
			if (!pause(STEP)) return null;
			FlowerMenu menu = ui.popupMenu;
			if (menu != null && menu != before) {
				synchronized (ui) {
					menu.target = null;		// with Ctrl still down, do not walk to what is behind the window
				}
				return menu;
			}
		}
		return null;
	}

	/** The others of that kind beside the first one, as they are now. */
	private List<Item> others() {
		List<Item> ret = new ArrayList<Item>();
		synchronized (ui) {
			for (Widget w = bag.child; w != null; w = w.next)
				if (w != first && w.visible && w instanceof Item && kind.equals(((Item) w).GetResName())) ret.add((Item) w);
		}
		return ret;
	}

	private void repeat(List<Item> rest) throws InterruptedException {
		int done = 0, skipped = 0, failed = 0;
		String why = null;
		boolean on = finish(first);
		for (int i = 0; on && i < rest.size(); i++) {
			Item item = rest.get(i);
			if (held() != null) {
				why = "Your hand is full.";
				break;
			}
			if (!there(item)) continue;
			int got = take(item);
			if (!going()) break;
			if (got > 0) {
				on = finish(item);
				if (on) done++;
			} else {
				skipped++;
			}
			failed = got == 0 ? failed + 1 : 0;
			if (failed >= 3) {
				why = "No menu came up.";
				break;
			}
		}
		String report = "Repeated " + option + " on " + done + ".";
		if (skipped > 0) report += " Skipped " + skipped + ".";
		if (why != null) report += " " + why;
		else if (!going()) report += " Stopped.";
		say(report);
	}

	private boolean there(Item item) {
		return ui.getId(item) >= 0 && kind.equals(item.GetResName());
	}

	/** Right clicks this one and takes the option from its unseen menu. Returns the answer. */
	private int take(Item item) throws InterruptedException {
		synchronized (ui) {
			if (stopped) return 0;
			answer = 0;
			until = System.currentTimeMillis() + MENU;
			my().asking = this;
			item.wdgmsg("iact", Coord.z);
		}
		while (answer == 0 && System.currentTimeMillis() < until) if (!pause(STEP)) break;
		return answer;
	}

	/**
	 * Waits until what the option does to this item is over: the hourglass has gone again, or none comes.
	 * False when this errand should end.
	 */
	private boolean finish(Item item) throws InterruptedException {
		boolean seen = false, gone = false;		// the hourglass; the item used up or turned into something else
		long since = System.currentTimeMillis();
		while (System.currentTimeMillis() - since < (seen || gone ? SETTLE : START)) {
			if (!pause(STEP)) return false;
			if (busy()) {
				seen = true;
				since = System.currentTimeMillis();
			} else if (!gone && !there(item)) {
				gone = true;
				since = System.currentTimeMillis();
			}
		}
		return true;
	}
}
