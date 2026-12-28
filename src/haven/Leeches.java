package haven;

/**
 * Auto-Drop Leeches: a leech on the character is taken off and dropped on the ground. The equipment is only
 * known while its window is open, so Hands keeps that open, unseen, and calls this.
 */
class Leeches {
	private static final String LEECH = "gfx/invobjs/leech";	// the Leech Jar is another one
	private static final int ANSWER = 5000;				// ms to wait for the server

	private final UI ui;
	private long until = 0;		// when to stop waiting for the server
	private Item leech = null;	// on the mouse, about to be on the ground

	Leeches(UI ui) {
		this.ui = ui;
	}

	/** Is the mouse spoken for, by a leech on its way onto it or off it? */
	boolean busy() {
		boolean waiting = System.currentTimeMillis() < until;
		if (leech != null && (!waiting || Errand.held(ui) != leech)) {		// it is down, or stays on the mouse
			if (Errand.held(ui) == leech) ui.grabmouse(leech);		// then it is an item like any other
			leech = null;
			until = 0;
			return false;
		}
		return waiting;
	}

	/** Takes a leech from the character's own equipment window, if the mouse is empty. */
	void take(Equipory own) {
		if (Errand.held(ui) != null) return;
		for (int i = 0; i < own.equed.size(); i++) {
			Item item = own.equed.get(i);
			if (item != null && LEECH.equals(item.GetResName())) {
				until = System.currentTimeMillis() + ANSWER;
				own.wdgmsg("take", i, item.sz.div(2));
				return;
			}
		}
	}

	/** A new thing on the mouse: if it is the leech, down it goes. */
	boolean lifted(Item item) {
		if (leech != null || System.currentTimeMillis() >= until || !LEECH.equals(item.GetResName())) return false;
		leech = item;
		until = System.currentTimeMillis() + ANSWER;
		item.fromHand = true;		// not picked up, so nothing for PickAll to put away
		ui.mainview.drop_thing(0);
		return true;
	}
}
