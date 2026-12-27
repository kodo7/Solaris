package haven;

import java.awt.Color;
import java.awt.event.KeyEvent;
import java.util.*;

/** The options window's Alerts tab: the list of alarms and a line to add one. */
public class AlertList extends Widget {
	static final int ROW = 22, ROWS = 19, TOP = 16, W = 465;
	private static final int NAME_X = 24, SOUND_X = 164, VOL_X = 308, DEAD_X = 378, TEST_X = 404, DEL_X = 434, END_X = 448;
	private static final int ADD_Y = TOP + ROWS * ROW + 6;
	static final String HINT = "Object: part of its name. The debug text (see the Keys tab) shows the name of what is under the mouse.";
	private static final Color GREY = new Color(150, 150, 150), YELLOW = new Color(255, 230, 150), RED = new Color(255, 110, 110);

	private final Scrollbar sb;
	private final TextEntry name, object;
	private final Label note;
	private List<Alerts.Alarm> things = new ArrayList<Alerts.Alarm>();
	private final Map<String, Text.Line> texts = new HashMap<String, Text.Line>();
	private Sounds menu = null;
	private long refreshed;

	public AlertList(Coord c, Widget parent) {
		super(c, new Coord(W, 500), parent);
		sb = new Scrollbar(new Coord(W, TOP), ROWS * ROW, this, 0, 0);
		new Label(new Coord(NAME_X, 0), this, "Alarm");
		new Label(new Coord(SOUND_X, 0), this, "Sound");
		new Label(new Coord(VOL_X, 0), this, "Volume");
		new Label(new Coord(DEAD_X - 6, 0), this, "Dead").tooltip = "Also ring for dead animals";
		OptWnd.heading(new Coord(0, ADD_Y + 3), this, "New alarm:");
		new Label(new Coord(70, ADD_Y + 3), this, "Name");
		name = new Entry(105, 100);
		new Label(new Coord(212, ADD_Y + 3), this, "Object");
		object = new Entry(252, 145);
		new Button(new Coord(403, ADD_Y), 60, this, "Add") {
			public void click() {
				add();
			}
		};
		note = new Label(new Coord(0, ADD_Y + 24), this, HINT);
		new Button(new Coord(0, ADD_Y + 44), 140, this, "Open alerts folder") {
			public void click() {
				openFolder();
			}
		};
		new Button(new Coord(150, ADD_Y + 44), 170, this, "Load Hurricane's defaults") {
			public void click() {
				Alerts.defaults();
				refresh();
				say("Hurricane's alarms are back as they were. The ones you added are still there.", Color.WHITE);
			}
		};
		refresh();
	}

	private class Entry extends TextEntry {
		Entry(int x, int w) {
			super(new Coord(x, ADD_Y + 1), new Coord(w, 17), AlertList.this, "");
		}

		private boolean shown() {		// it keeps the focus while another tab is shown, and must not take that tab's keys
			return AlertList.this.parent.visible;
		}

		public boolean type(char c, KeyEvent ev) {
			return shown() && super.type(c, ev);
		}

		public boolean keydown(KeyEvent ev) {
			return shown() && super.keydown(ev);
		}

		public void activate(String text) {
			add();
		}
	}

	private void add() {
		String wrong = Alerts.add(name.text, object.text);
		if (wrong != null) {
			say(wrong, RED);
			return;
		}
		name.settext("");
		object.settext("");
		refresh();
		sb.val = 0;				// the player's own are on top
		say("Added. Choose its sound in the list.", Color.WHITE);
	}

	private void say(String s, Color col) {
		note.col = col;
		note.settext(s);
	}

	private static void openFolder() {
		Alerts.files();
		new Thread(new Runnable() { public void run() {
			try {
				java.awt.Desktop.getDesktop().open(Alerts.DIR.getAbsoluteFile());
			} catch (Exception e) {
				System.out.println("[alerts] could not open " + Alerts.DIR.getAbsolutePath() + ": " + e);
			}
		}}, "Open alerts folder").start();
	}

	public void refresh() {
		things = Alerts.things();
		sb.max = Math.max(0, things.size() - ROWS);
		sb.val = Math.min(sb.val, sb.max);
	}

	private Text.Line text(String s, Color col, int w) {
		String k = col.getRGB() + " " + w + s;
		Text.Line t = texts.get(k);
		if (t == null) {
			t = Text.render(s, col);
			for (int n = s.length() - 1; t.sz().x > w && n > 0; n--)
				t = Text.render(s.substring(0, n) + "...", col);
			texts.put(k, t);
		}
		return t;
	}

	private void box(GOut g, int x, int y, boolean on) {
		Coord c = new Coord(x, y + ROW / 2 - 25);
		g.image(CheckBox.box, c);
		if (on)
			g.image(CheckBox.mark, c);
	}

	static String file(String sound) {
		return sound.toLowerCase().endsWith(".wav") ? sound.substring(0, sound.length() - 4) : sound;
	}

	public void draw(GOut g) {
		long now = System.currentTimeMillis();
		if (now - refreshed > 2000) {
			refreshed = now;
			refresh();
		}
		for (int i = 0; i < ROWS && sb.val + i < things.size(); i++) {
			Alerts.Alarm a = things.get(sb.val + i);
			int y = TOP + i * ROW;
			if (i % 2 == 0) {
				g.chcolor(0, 0, 0, 48);
				g.frect(new Coord(0, y), new Coord(END_X, ROW));
				g.chcolor();
			}
			Color col = a.on ? Color.WHITE : GREY;
			box(g, 0, y, a.on);
			g.image(text(Alerts.name(a), col, SOUND_X - NAME_X - 6).tex(), new Coord(NAME_X, y + 3));
			g.image(text(file(a.sound), col, VOL_X - SOUND_X - 8).tex(), new Coord(SOUND_X, y + 3));
			g.image(text("-", YELLOW, 20).tex(), new Coord(VOL_X, y + 3));
			g.aimage(text(a.volume + "%", col, 50).tex(), new Coord(VOL_X + 30, y + 3), 0.5, 0);
			g.image(text("+", YELLOW, 20).tex(), new Coord(VOL_X + 52, y + 3));
			if (a.animal())
				box(g, DEAD_X, y, a.dead);
			g.image(text("Test", YELLOW, 30).tex(), new Coord(TEST_X, y + 3));
			if (Alerts.own(a))
				g.image(text("X", RED, 20).tex(), new Coord(DEL_X, y + 3));
		}
		super.draw(g);
	}

	public boolean mousedown(Coord c, int button) {
		if (menu != null && !c.isect(menu.c, menu.sz)) {
			closeMenu();
			return true;
		}
		if (menu != null || c.x >= END_X || c.y < TOP || c.y >= TOP + ROWS * ROW)
			return super.mousedown(c, button);
		int row = (c.y - TOP) / ROW, i = sb.val + row;
		if (i >= things.size() || button != 1)
			return true;
		Alerts.Alarm a = things.get(i);
		if (c.x < SOUND_X) {
			a.on = !a.on;
		} else if (c.x < VOL_X - 4) {
			menu = new Sounds(a, row);
			return true;
		} else if (c.x < DEAD_X - 4) {
			a.volume = Utils.clip(a.volume + (c.x < VOL_X + 30 ? -10 : 10), 0, Alerts.MAX_VOLUME);
		} else if (c.x < TEST_X - 2) {
			if (!a.animal())
				return true;
			a.dead = !a.dead;
		} else if (c.x < DEL_X - 4) {
			test(a);
			return true;
		} else {
			if (Alerts.own(a)) {
				Alerts.remove(a);
				refresh();
			}
			return true;
		}
		Alerts.keep(a);
		return true;
	}

	private void test(Alerts.Alarm a) {
		if (!Config.isAlertOn)
			say("Alerts are switched off on the Audio tab.", RED);
		else
			Alerts.play(a);
	}

	private void closeMenu() {
		if (menu != null)
			menu.unlink();
		menu = null;
	}

	public boolean mousewheel(Coord c, int amount) {
		if (menu != null)
			menu.sb.ch(amount);
		else
			sb.ch(amount);
		return true;
	}

	/** The sounds to choose from. */
	private class Sounds extends Widget {
		static final int LINE = 17, LINES = 14, MW = 200;
		final String[] files = Alerts.files();
		final Alerts.Alarm a;
		final Scrollbar sb;

		Sounds(Alerts.Alarm a, int row) {
			super(new Coord(SOUND_X - 4, Math.min(TOP + (row + 1) * ROW, TOP + ROWS * ROW - LINES * LINE)), new Coord(MW, LINES * LINE), AlertList.this);
			this.a = a;
			sb = new Scrollbar(new Coord(MW, 0), sz.y, this, 0, Math.max(0, files.length - LINES));
			sb.ch(Arrays.asList(files).indexOf(a.sound) - LINES / 2);
		}

		public void draw(GOut g) {
			g.chcolor(20, 20, 20, 245);
			g.frect(Coord.z, sz);
			g.chcolor();
			for (int i = 0; i < LINES && sb.val + i < files.length; i++) {
				String f = files[sb.val + i];
				g.image(text(file(f), f.equals(a.sound) ? YELLOW : Color.WHITE, MW - 22).tex(), new Coord(4, i * LINE + 1));
			}
			super.draw(g);
			g.chcolor(150, 200, 125, 255);
			g.rect(Coord.z, sz);
			g.chcolor();
		}

		public boolean mousedown(Coord c, int button) {
			if (c.x >= MW - 16)
				return super.mousedown(c, button);
			int i = sb.val + c.y / LINE;
			if (button == 1 && i < files.length) {
				a.sound = files[i];
				Alerts.keep(a);
				test(a);
				closeMenu();
			}
			return true;
		}
	}
}
