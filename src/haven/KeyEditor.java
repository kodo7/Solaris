package haven;

import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;

/** The options window's Keys tab: change the shortcuts, and see the other keys and mouse actions. */
public class KeyEditor extends Widget {
	private static final int TOP = 36, ROW = 22, ROWS = 19, BUTTON = 140;

	/** The mouse actions and fixed keys, listed for reference. A null second part is a heading. */
	private static final String[][] FIXED = {
		{ "Mouse", null },
		{ "Shift + left click ground", "Queue a walking point" },
		{ "Ctrl+Shift + click", "Walk there, around things" },
		{ "Ctrl + pick a menu option", "Walk to it around things first" },
		{ "Shift + right click ground item", "Pick up all of that kind" },
		{ "Ctrl + right click", "Take the first menu option" },
		{ "Click minimap", "Walk there (drag: move, wheel: zoom)" },
		{ "Right click minimap", "Use what is there, change a marker" },
		{ "Middle mouse drag", "Move the camera (some cameras)" },
		{ "Ctrl+Alt + left click object", "Bots ignore it" },
		{ "Items", null },
		{ "Alt + click item", "Move all of that kind, best first" },
		{ "Alt + right click item", "Move all of that kind, worst first" },
		{ "Ctrl+Alt + right click item", "Drop all of that kind" },
		{ "Ctrl+Shift + right click item", "Repeat a menu option on that kind" },
		{ "Menus and Windows", null },
		{ "Drag a HUD bar / its corner", "Move it / resize it" },
		{ "Ctrl + drag a HUD bar", "Move it and those snapped to it" },
		{ "Shift while dragging a bar", "No snapping" },
		{ "Right click a HUD bar", "Lock it (clicks go through) / unlock" },
		{ "Letter keys", "Other menu buttons (letter in tooltip)" },
		{ "Esc", "Back one menu level" },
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
		bar.ch(amount * 3);		// the list is long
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

	void refresh() {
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

	/** Why this key can not be given to any binding, or null. */
	private static String taken(KeyBinding.Key key) {
		if (key.code == KeyEvent.VK_F4 && (key.mods & KeyBinding.ALT) != 0)
			return "Alt+F4 closes the window.";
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
			KeyBinding.Key key = binding.normalize(KeyBinding.Key.of(ev));
			if (key.isModifier())
				return true;
			if (key.code == KeyEvent.VK_ESCAPE)
				stop();
			else if (key.equals(new KeyBinding.Key(KeyEvent.VK_BACK_SPACE, 0)))
				assign(binding, null);
			else if (key.equals(new KeyBinding.Key(KeyEvent.VK_DELETE, 0)))
				assign(binding, KeyBinding.Key.NONE);
			else if (taken(key) != null)
				say(taken(key));
			else if (binding.refuses(key) != null)
				say(binding.refuses(key));
			else
				assign(binding, key);
			return true;
		}

		public boolean type(char c, KeyEvent ev) {
			return (capturing == this) || super.type(c, ev);
		}
	}
}
