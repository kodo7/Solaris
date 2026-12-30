package haven;

/**
 * The inventory when it is closed: the client then does not know what is in it. So it is opened without showing
 * it, and closed again afterwards. One at a time for each account (see Drink and AutoFill).
 */
class HiddenBag {
	private static final int NONE = 0, OPENING = 1, HIDDEN = 2;

	/** What there is once per account. */
	static class Mine {
		volatile int bag = NONE;
		volatile Window hidden = null, leaving = null;
		boolean own = false;
	}

	private static Mine my() {
		return Account.here().own(Mine.class);
	}

	/** Open unseen, or on its way. */
	static boolean inUse() {
		return my().bag != NONE;
	}

	static boolean opening() {
		return my().bag == OPENING;
	}

	/** Is the one closed last still there? */
	static boolean closing(UI ui) {
		return my().leaving != null && ActionSearch.linked(my().leaving, ui.root);
	}

	/** Opens it if it is closed, and returns whether it had to. To be called with the UI locked. */
	static boolean open(UI ui) {
		if (ui.m_util.getInventory("Inventory") != null) return false;
		my().bag = OPENING;
		toggle(ui);
		return true;
	}

	/** Closes it again, unless the player has taken it over. To be called with the UI locked. */
	static void close(UI ui) {
		if (my().bag == HIDDEN && UI.getInstance() == ui && ActionSearch.linked(my().hidden, ui.root)) {
			my().leaving = my().hidden;
			toggle(ui);
		}
		my().bag = NONE;
		my().hidden = null;
	}

	private static void toggle(UI ui) {
		my().own = true;
		try {
			ui.root.wdgmsg("gk", 9);
		} finally {
			my().own = false;
		}
	}

	/** A new window: is it the bag that nobody should see? */
	static boolean hides(Window w, String cap) {
		if (my().bag != OPENING || !"Inventory".equals(cap)) return false;
		my().bag = HIDDEN;
		my().hidden = w;
		return true;
	}

	/** The player opens the bag, but it is open already and only hidden: then just show it. */
	static boolean show(UI ui) {
		if (my().own || my().bag == NONE) return false;
		Window w = my().hidden;
		boolean there = my().bag == OPENING || ActionSearch.linked(w, ui.root);
		my().bag = NONE;						// not ours any more, so it stays open
		my().hidden = null;
		if (there && w != null) {
			w.show();
			w.raise();
			ui.root.setfocus(w);
		}
		return there;
	}

	/** Are there items whose picture, and so their name, is not loaded yet? */
	static boolean loading(UI ui) {
		synchronized (ui) {
			Inventory inv = ui.m_util.getInventory("Inventory");
			for (Widget w = inv == null ? null : inv.child; w != null; w = w.next)
				if (w instanceof Item && ((Item) w).GetResName().length() == 0) return true;
			return false;
		}
	}
}
