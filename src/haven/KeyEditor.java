package haven;

import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;

/** The options window's Keys tab: change the shortcuts, and see the other keys and mouse actions. */
public class KeyEditor extends Widget {
	private static final int TOP = 36, ROW = 22, ROWS = 19, BUTTON = 140;

	/** Built-in keys that can not be changed yet, then the mouse. A null second part is a heading. */
	private static final String[][] FIXED = {
		{ "Keys not changeable yet", null },
		{ "Alt+Q", "Crawl" }, { "Alt+W", "Walk" }, { "Alt+E", "Run" }, { "Alt+R", "Sprint" },
		{ "Ctrl+T", "Character sheet" }, { "Ctrl+B", "Kin list" }, { "Ctrl+M", "Fold the minimap" },
		{ "Ctrl+F", "Search all actions" }, { "~", "Drink" }, { "F", "Pick up closest herb/critter" },
		{ "Home", "Recenter the camera" }, { "End", "Take a screenshot" },
		{ "Enter", "Nearest object's menu" }, { "Alt+L", "Log out" }, { ":", "Console command" },
		{ "Space", "Fold the bottom panel" }, { "Ctrl+Space", "Travel to your Village" },
		{ "Shift+Space", "Travel to your Hearth Fire" },
		{ "Shift+F9", "Clear the bots' ignore list" }, { "Shift+F11", "Bot messages in the console" },
		{ "Shift+F12", "Menu actions in the console" },
		{ "Mouse", null },
		{ "Shift + left click ground", "Queue a walking point" },
		{ "Ctrl+Shift + click", "Walk there, around things" },
		{ "Ctrl + pick a menu option", "Walk to it around things first" },
		{ "Shift + right click ground item", "Pick up all of that kind" },
		{ "Click minimap", "Walk there (drag: move, wheel: zoom)" },
		{ "Right click minimap", "Use what is there, change a marker" },
		{ "Middle mouse drag", "Move the camera (some cameras)" },
		{ "Ctrl+Alt + left click object", "Bots ignore it" },
		{ "Items", null },
		{ "Alt + click item", "Move all of that kind, best first" },
		{ "Alt + right click item", "Move all of that kind, worst first" },
		{ "Ctrl+Alt + right click item", "Drop all of that kind" },
		{ "Menus and Windows", null },
		{ "Letter keys", "Menu buttons (letter in tooltip)" },
		{ "Esc", "Back one menu level" },
		{ "Toolbar keys", "Shown on each toolbar" },
		{ "Enter / Ctrl+Enter", "Craft one / craft all" } };

	private final List<Widget> rows = new ArrayList<Widget>();
	private final List<KeyButton> buttons = new ArrayList<KeyButton>();
	private final Scrollbar bar;
	private final Label status;
	private KeyButton capturing = null;

	public KeyEditor(Coord c, Widget parent) {
		super(c, new Coord(450, TOP + ROWS * ROW + 48), parent);
		new Label(new Coord(0, 0), this, "Click a key on the right, then press the new one.");
		new Label(new Coord(0, 16), this, "Esc cancels, Backspace restores the default, Delete removes the key.");

		int width = sz.x - Scrollbar.sflarp.sz().x - 6;
		String group = null;
		for (KeyBinding b : KeyBinding.all()) {
			if (!b.group.equals(group))
				OptWnd.heading(new Coord(0, 3), row(width), group = b.group);
			Widget row = row(width);
			new Label(new Coord(8, 3), row, b.name);
			buttons.add(new KeyButton(new Coord(width - BUTTON, 1), row, b));
		}
		for (String[] k : FIXED) {
			Widget row = row(width);
			if (k[1] == null) {
				OptWnd.heading(new Coord(0, 3), row, k[0]);
			} else {
				OptWnd.keyLabel(new Coord(8, 3), row, k[0]);
				new Label(new Coord(190, 3), row, k[1]);
			}
		}

		bar = new Scrollbar(new Coord(sz.x, TOP), ROWS * ROW, this, 0, Math.max(0, rows.size() - ROWS)) {
			public void changed() {
				layout();
			}
		};
		status = new Label(new Coord(0, TOP + ROWS * ROW + 6), this, "");
		new Button(new Coord(0, sz.y - 19), 120, this, "Reset all keys") {
			public void click() {
				KeyBinding.reset();
				stop();
				refresh();
				say("Every key is back to its default.");
				Config.saveOptions();
			}
		};
		layout();
	}

	private Widget row(int width) {
		Widget row = new Widget(Coord.z, new Coord(width, ROW), this);
		rows.add(row);
		return row;
	}

	private void layout() {
		for (int i = 0; i < rows.size(); i++) {
			Widget row = rows.get(i);
			row.c = new Coord(0, TOP + (i - bar.val) * ROW);
			row.visible = (i >= bar.val) && (i < bar.val + ROWS);
		}
	}

	public boolean mousewheel(Coord c, int amount) {
		bar.ch(amount);
		layout();
		return true;
	}

	public void update(long dt) {
		// gives the keyboard back when the button is out of sight or something else has taken it
		if (capturing != null && !(shown(capturing) && ui.grabbing(capturing)))
			stop();
		super.update(dt);
	}

	private static boolean shown(Widget w) {
		for (; w != null; w = w.parent)
			if (!w.visible)
				return false;
		return true;
	}

	private void say(String text) {
		status.settext(text);
	}

	private void stop() {
		if (capturing == null)
			return;
		if (ui.grabbing(capturing))
			ui.grabkeys(null);
		capturing = null;
		say("");
		refresh();
	}

	private void refresh() {
		for (KeyButton b : buttons)
			if (b != capturing)
				b.change(b.binding.key().toString());
	}

	private void assign(KeyBinding b, KeyBinding.Key key) {
		StringBuilder lost = new StringBuilder();
		for (KeyBinding o : KeyBinding.set(b, key))
			lost.append(o.name).append(" no longer has a key. ");
		stop();
		say(lost.toString());
		Config.saveOptions();
	}

	/** Why this key can not be given to a binding (something takes it before they are asked), or null. */
	private static String taken(KeyEvent ev, KeyBinding.Key key) {
		if (ActionSearch.isKey(ev))
			return "Ctrl+F opens the action search.";
		switch (key.code) {
		case KeyEvent.VK_UP:
		case KeyEvent.VK_DOWN:
		case KeyEvent.VK_LEFT:
		case KeyEvent.VK_RIGHT:
			return "The arrow keys walk.";
		case KeyEvent.VK_F4:
			if ((key.mods & KeyBinding.ALT) != 0)
				return "Alt+F4 closes the window.";
		}
		return null;
	}

	class KeyButton extends Button {
		final KeyBinding binding;

		KeyButton(Coord c, Widget parent, KeyBinding binding) {
			super(c, BUTTON, parent, binding.key().toString());
			this.binding = binding;
		}

		public void click() {
			boolean again = (capturing == this);
			stop();
			if (again)
				return;
			capturing = this;
			ui.grabkeys(this);
			change("Press a key...");
			say("");
		}

		public boolean keydown(KeyEvent ev) {
			if (capturing != this)
				return super.keydown(ev);
			ui.swallow();		// or its character would reach the game, and Esc would close this window
			KeyBinding.Key key = KeyBinding.Key.of(ev);
			if (key.isModifier())
				return true;
			if (key.code == KeyEvent.VK_ESCAPE)
				stop();
			else if (key.equals(new KeyBinding.Key(KeyEvent.VK_BACK_SPACE, 0)))
				assign(binding, null);
			else if (key.equals(new KeyBinding.Key(KeyEvent.VK_DELETE, 0)))
				assign(binding, KeyBinding.Key.NONE);
			else if (taken(ev, key) != null)
				say(taken(ev, key));
			else
				assign(binding, key);
			return true;
		}

		public boolean type(char c, KeyEvent ev) {
			return (capturing == this) || super.type(c, ev);
		}
	}
}
