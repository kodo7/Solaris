package haven;

/**
 * Where to start playing, chosen on the character's card (Charlist). The server answers "play" with a window that asks
 * for it ("Start playing from:"): that window stays unseen, and its button is pressed here. In combat there is no such
 * window and the game starts at once, so nothing waits for it. One for each UI, and so for each account.
 */
class StartChoice {
	/** The words on the server's buttons, exactly. */
	static final String HEARTH = "Your hearth fire", LAST = "Where you logged out";
	private static final int WINDOW = 5000, BUTTON = 1000, ANSWER = 3000;	// ms to wait for the window, its button, and the game

	private final UI ui;
	private String name = null, place = null;	// the character and the button's words; null: nothing chosen
	private Window hidden = null;
	private boolean pressed = false;
	private long until;				// when to stop waiting

	StartChoice(UI ui) {
		this.ui = ui;
	}

	/** A button on a card was clicked. False: the last click is still being dealt with. */
	boolean pick(String name, String place) {
		synchronized (ui) {
			if (this.name != null) return false;
			this.name = name;
			this.place = place;
			until = System.currentTimeMillis() + WINDOW;
			return true;
		}
	}

	/** A new window: is it the question that is answered already? */
	boolean hides(Window w, String cap) {
		if (name == null || hidden != null || ui.mainview != null || w.getClass() != Window.class || !name.equals(cap)) return false;
		hidden = w;
		until = System.currentTimeMillis() + BUTTON;
		w.setcanfocus(false);		// no keys for a window nobody sees
		return true;
	}

	/** Called all the time by the game's own thread. */
	void tick() {
		if (name == null) return;
		if (hidden == null ? ui.mainview != null : !ui.rwidgets.containsKey(hidden)) {	// the game starts, or the window is gone
			hidden = null;
			forget();
			return;
		}
		Button b = (hidden == null || pressed) ? null : button(hidden);
		if (b != null) {
			pressed = true;
			until = System.currentTimeMillis() + ANSWER;
			b.click();
		} else if (System.currentTimeMillis() >= until) {
			forget();
		}
	}

	private Button button(Window w) {
		for (Widget c = w.child; c != null; c = c.next)
			if (c instanceof Button && ((Button) c).text != null && place.equals(((Button) c).text.text)) return (Button) c;
		return null;
	}

	/** Nothing is chosen any more. A window that is still there is for the player to answer. */
	void forget() {
		synchronized (ui) {
			Window w = hidden;
			name = place = null;
			hidden = null;
			pressed = false;
			if (w == null || ui.mainview != null || !ui.rwidgets.containsKey(w)) return;
			w.setcanfocus(true);
			w.show();
			w.raise();
			w.parent.setfocus(w);
		}
	}
}
