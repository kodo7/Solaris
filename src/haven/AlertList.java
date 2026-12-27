package haven;

import java.awt.Color;
import java.util.*;

public class AlertList extends Widget {
	static final int ROW = 22, SOUND_X = 190, SOUND_W = 140, TEST_X = 340;
	private final Scrollbar sb;
	private List<String[]> things = new ArrayList<String[]>();
	private String[] files = new String[0];
	private final Map<String, Text.Line> texts = new HashMap<String, Text.Line>();

	public AlertList(Coord c, Coord sz, Widget parent) {
		super(c, sz, parent);
		sb = new Scrollbar(new Coord(sz.x, 0), sz.y, this, 0, 0);
		refresh();
	}

	public void refresh() {
		things = Alerts.things();
		files = Alerts.files();
		sb.max = Math.max(0, things.size() - sz.y / ROW);
		sb.val = Math.min(sb.val, sb.max);
	}

	private Text.Line text(String s, Color col) {
		String k = col.getRGB() + s;
		Text.Line t = texts.get(k);
		if (t == null)
			texts.put(k, t = Text.render(s, col));
		return t;
	}

	private long refreshed;

	public void draw(GOut g) {
		long now = System.currentTimeMillis();
		if (now - refreshed > 2000) {
			refreshed = now;
			refresh();
		}
		int rows = sz.y / ROW;
		for (int i = 0; i < rows && sb.val + i < things.size(); i++) {
			String[] th = things.get(sb.val + i);
			int y = i * ROW;
			if (i % 2 == 0) {
				g.chcolor(0, 0, 0, 48);
				g.frect(new Coord(0, y), new Coord(sz.x - 2, ROW));
				g.chcolor();
			}
			boolean on = Alerts.on(th[0]);
			Coord bc = new Coord(0, y + ROW / 2 - 25);
			g.image(CheckBox.box, bc);
			if (on)
				g.image(CheckBox.mark, bc);
			g.image(text(th[1], Color.WHITE).tex(), new Coord(24, y + 3));
			String s = Alerts.sound(th[0]);
			Color sc = on ? Color.WHITE : new Color(150, 150, 150);
			g.image(text("<  " + (s == null ? "(no sound)" : s) + "  >", sc).tex(), new Coord(SOUND_X, y + 3));
			g.image(text("Test", new Color(255, 230, 150)).tex(), new Coord(TEST_X, y + 3));
		}
		if (things.size() <= 5)
			g.image(text("(Add herbs or animals to the Highlights list to alert on them too.)", Color.LIGHT_GRAY).tex(), new Coord(4, things.size() * ROW + 6));
		super.draw(g);
	}

	public boolean mousedown(Coord c, int button) {
		if (c.x >= sz.x - 4)
			return super.mousedown(c, button);
		int i = sb.val + c.y / ROW;
		if (i < 0 || i >= things.size())
			return true;
		String key = things.get(i)[0];
		String s = Alerts.sound(key);
		if (c.x < SOUND_X && button == 1) {
			if (s == null && files.length > 0)
				s = files[0];
			Alerts.set(key, !Alerts.on(key), s);
		} else if (c.x < SOUND_X + SOUND_W && files.length > 0) {
			int at = Arrays.asList(files).indexOf(s);
			int n = files.length;
			at = (button == 3) ? (at <= 0 ? n - 1 : at - 1) : (at + 1) % n;
			Alerts.set(key, Alerts.on(key), files[at]);
		} else if (c.x >= TEST_X && button == 1) {
			Alerts.play(s);
		}
		return true;
	}

	public boolean mousewheel(Coord c, int amount) {
		sb.val = Utils.clip(sb.val + amount, sb.min, sb.max);
		return true;
	}
}
