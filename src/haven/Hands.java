package haven;

import java.awt.event.KeyEvent;

/**
 * The left and right hand keys: what is on the mouse goes into that hand, and what the hand held comes
 * onto the mouse. A closed equipment window is opened without showing it, and closed again afterwards.
 * While leeches are dropped by themselves it stays open, unseen, for them to be noticed (see Leeches).
 * Not an Errand, so that walking, picking up and the like go on.
 */
class Hands {
	static final int LEFT = 6, RIGHT = 7;		// squares of the equipment window, by the character's own hands
	private static final int WINDOW = 3000, ANSWER = 1000;		// ms to wait for the server
	private static final int AGAIN = 10000, SETTLE = 2000;		// ms before asking for a window to keep, after asking or the player did

	private final UI ui;
	private final Leeches leeches;
	private long wanted = 0, toggled = 0;		// when a window to keep was asked for, and when the player asked for one
	private int down = KeyEvent.VK_UNDEFINED;	// the key that is still down: it keeps coming
	private int square = 0, next = 0;		// the hand being served (0: none), and one asked for meanwhile
	private long until;				// when to stop waiting for the server
	private boolean asked, sent;			// for the window, and for the hand
	private boolean hide = false, own = false, lifting = false;
	private Equipory hidden = null, leaving = null, used = null;
	private Item before = null;			// on the mouse when it was sent
	private int changes;				// of the window then

	Hands(UI ui) {
		this.ui = ui;
		leeches = new Leeches(ui);
	}

	void press(int hand, int key) {
		if (down == key) return;
		down = key;
		if (square != 0) {
			next = hand;		// after the one before, or what is on the mouse is not known yet
		} else {
			start(hand);
			tick();
		}
	}

	void release(KeyEvent ev) {
		if (KeyBinding.Key.of(ev).code == down) down = KeyEvent.VK_UNDEFINED;
	}

	private void start(int hand) {
		square = hand;
		asked = sent = false;
		until = System.currentTimeMillis() + WINDOW;
	}

	/** Called all the time by the game's own thread. */
	void tick() {
		if (leeches.busy()) return;		// the mouse is spoken for
		if (square == 0) {
			if (Config.autoDropLeeches) watch();
			else if (hidden != null) close();
			return;
		}
		boolean late = System.currentTimeMillis() >= until;
		if (sent) {
			// in a swap the mouse is empty for a moment, and the lifted item can be the last to come
			if (late || !lifting && used.changes != changes && Errand.held(ui) != before) finish();
			return;
		}
		Equipory e = window();
		if (e != null) {
			if (e.changes > 0 || late) send(e);		// what is in it comes after the window itself
		} else if (late) {
			hide = false;
			finish();
		} else if (!asked) {
			asked = true;
			if (!hide) {				// or it is on its way already
				hide = true;
				toggle();
			}
		}
	}

	/** Looks for leeches in our own equipment, and opens its window for that. */
	private void watch() {
		if (ui.mainview == null || ui.slenhud == null) return;		// not in the game yet
		Equipory e = window();
		if (e != null) {
			if (e.avagob == ui.mainview.playergob) leeches.take(e);	// never from somebody else
			return;
		}
		long now = System.currentTimeMillis();
		if (now - wanted < AGAIN || now - toggled < SETTLE) return;	// asking twice would close it
		wanted = now;
		hide = true;
		toggle();
	}

	private void send(Equipory e) {
		Item held = Errand.held(ui), worn = e.equed.get(square);
		if (held == null && worn == null) {
			finish();
			return;
		}
		used = e;
		before = held;
		changes = e.changes;
		sent = true;
		until = System.currentTimeMillis() + ANSWER;
		lifting = (worn != null);
		if (held != null) e.wdgmsg("drop", square);		// with a full hand the server swaps
		else e.wdgmsg("take", square, worn.sz.div(2));
	}

	private void finish() {
		lifting = false;
		square = 0;
		if (next != 0) {
			start(next);
			next = 0;
		}
	}

	/** A new thing on the mouse: did it come out of a hand? True: it is a leech, on its way to the ground. */
	boolean lifted(Item item) {
		if (leeches.lifted(item)) return true;
		if (lifting) {
			item.fromHand = true;
			lifting = false;
		}
		return false;
	}

	/** The character's own equipment window, once the server has said what is in it; otherwise null. */
	Equipory known() {
		Equipory e = window();
		return (e != null && e.changes > 0) ? e : null;
	}

	/** The character's own equipment window, not one that shows somebody else's. */
	private Equipory window() {
		for (Widget w = ui.root.child; w != null; w = w.next) {
			if (!(w instanceof Equipory) || w == leaving) continue;
			Equipory e = (Equipory) w;
			if (e == hidden || e.avagob < 0 || ui.mainview == null || e.avagob == ui.mainview.playergob) return e;
		}
		return null;
	}

	private void toggle() {
		own = true;
		try {
			ui.root.wdgmsg("gk", 5);
		} finally {
			own = false;
		}
	}

	private void close() {
		if (ActionSearch.linked(hidden, ui.root)) {
			leaving = hidden;
			toggle();
		}
		hidden = null;
	}

	/** A new window: is it the equipment that nobody should see? */
	boolean hides(Window w) {
		if (!hide || !(w instanceof Equipory)) return false;
		hide = false;
		hidden = (Equipory) w;
		w.setcanfocus(false);		// no keys for a window nobody sees
		return true;
	}

	/** The player opens the equipment window, but it is open already or on its way, only unseen: show it. */
	boolean show() {
		if (own) return false;
		toggled = System.currentTimeMillis();
		if (hide) {					// on its way
			hide = false;
			return true;
		}
		if (hidden == null || !ActionSearch.linked(hidden, ui.root)) return false;
		hidden.setcanfocus(true);
		hidden.show();
		hidden.raise();
		ui.root.setfocus(hidden);
		hidden = null;
		return true;
	}
}
