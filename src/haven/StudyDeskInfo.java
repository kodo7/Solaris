package haven;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Under the grid of a study desk: the LP and attention of its curios, and how long each kind of them lasts. */
class StudyDeskInfo extends Widget {
	private static final String TARGET = "studydesk_target";		// in hours
	private static final int DEFAULT_TARGET = 10, MAX_TARGET = 7 * 24;
	private static final int ROW = 14, GAP = 6, SLIDER = 170, TOTALS = 2;
	private static final Color SHORT = new Color(230, 50, 50), ENOUGH = new Color(0, 230, 0), PLENTY = new Color(0, 130, 0);

	private final Window wnd;
	private final Inventory inv;
	private final Label targetlbl;
	private final HSlider slider;
	private final List<Tex> lines = new ArrayList<Tex>();
	private List<String> texts = new ArrayList<String>();
	private List<Color> colors = new ArrayList<Color>();

	/** The curios of one name. */
	private static class Kind {
		final String name;
		final Config.CuriosityStat stat;	// null if curio.conf does not have it
		int count = 0, minutes = 0;
		long lp = 0;

		Kind(String name) {
			this.name = name;
			this.stat = Config.CurioMap.get(name);
		}

		int order() {
			return stat == null ? Integer.MAX_VALUE : minutes;
		}
	}

	/** Adds one for a new grid, if that is in a "<player name>'s Study Desk" window. */
	static void attach(Inventory inv) {
		if (inv.parent instanceof Window) {
			Window wnd = (Window) inv.parent;
			if (wnd.cap != null && wnd.cap.text.endsWith("Study Desk"))
				new StudyDeskInfo(wnd, inv);
		}
	}

	private StudyDeskInfo(Window wnd, Inventory inv) {
		super(Coord.z, Coord.z, wnd);
		this.wnd = wnd;
		this.inv = inv;
		targetlbl = new Label(Coord.z, this, "");
		int hours = DEFAULT_TARGET;
		try {
			hours = Utils.clip(Integer.parseInt(Config.window_props.getProperty(TARGET, "")), 0, MAX_TARGET);
		} catch (NumberFormatException e) {
			// not set yet
		}
		slider = new HSlider(Coord.z, Math.max(SLIDER, inv.sz.x), this, 0, MAX_TARGET, hours) {
			public void changed() {
				Config.setWindowOpt(TARGET, String.valueOf(val));
			}
		};
		refresh();
	}

	public void update(long dt) {
		refresh();		// items come, go and progress, and their names load late
		super.update(dt);
	}

	public void draw(GOut g) {
		for (int i = 0; i < lines.size(); i++)
			g.image(lines.get(i), new Coord(0, rowy(i)));
		super.draw(g);
	}

	private static int rowy(int i) {
		return i * ROW + (i < TOTALS ? 0 : GAP);
	}

	private void refresh() {
		Map<String, Kind> kinds = new TreeMap<String, Kind>();
		double expmode = ui.wnd_char == null ? 1 : ui.wnd_char.getExpMode();
		long lp = 0;
		int attention = 0;
		for (Widget w = inv.child; w != null; w = w.next) {
			if (!(w instanceof Item))
				continue;
			Item item = (Item) w;
			String name = name(item);
			if (name == null)
				continue;
			Kind kind = kinds.get(name);
			if (kind == null) {
				kinds.put(name, kind = new Kind(name));
				if (kind.stat != null)
					attention += kind.stat.attention;		// one of each kind is studied at a time
			}
			kind.count++;
			if (kind.stat != null) {
				long gain = Math.round(kind.stat.baseLP * item.qmult * expmode);
				kind.lp += gain;
				lp += gain;
				kind.minutes += kind.stat.studyTime * (100 - Utils.clip(item.meter, 0, 100)) / 100;
			}
		}
		List<Kind> sorted = new ArrayList<Kind>(kinds.values());
		Collections.sort(sorted, new Comparator<Kind>() {		// what runs out first is on top
			public int compare(Kind a, Kind b) {
				return a.order() - b.order();
			}
		});

		List<String> texts = new ArrayList<String>();
		List<Color> colors = new ArrayList<Color>();
		texts.add(String.format("Total LP: %,d", lp));
		colors.add(Color.WHITE);
		texts.add("Total attention: " + attention);
		colors.add(Color.WHITE);
		int target = slider.val * 60;
		for (Kind kind : sorted) {
			String text = kind.name + " x" + kind.count + ": ";
			if (kind.stat == null) {
				texts.add(text + "unknown");
				colors.add(Color.LIGHT_GRAY);
			} else {
				texts.add(text + duration(kind.minutes) + String.format(" - %,d LP", kind.lp));
				colors.add(kind.minutes < target ? SHORT : kind.minutes > 3 * target ? PLENTY : ENOUGH);
			}
		}
		if (!texts.equals(this.texts) || !colors.equals(this.colors)) {
			this.texts = texts;
			this.colors = colors;
			render();
		}

		String label = "Time target: " + (slider.val < 24 ? slider.val + "h" : slider.val / 24 + "d " + slider.val % 24 + "h");
		if (!label.equals(targetlbl.texts))
			targetlbl.settext(label);
		layout();
	}

	/** The name curio.conf would know the item by, or that of its picture if it has none. Null while that loads. */
	private static String name(Item item) {
		String name = item.lookupName();
		if (name != null)
			return name;
		String res = item.GetResName();
		return res.length() == 0 ? null : res.substring(res.lastIndexOf('/') + 1);
	}

	private static String duration(int minutes) {
		String ret = minutes / 60 % 24 + "h " + minutes % 60 + "m";
		return minutes < 24 * 60 ? ret : minutes / (24 * 60) + "d " + ret;
	}

	private void render() {
		for (Tex line : lines)
			line.dispose();
		lines.clear();
		for (int i = 0; i < texts.size(); i++)
			lines.add(new TexI(Utils.outline2(Text.render(texts.get(i), colors.get(i)).img, Color.BLACK)));
	}

	/** Below everything else in the window, which is then made to fit. */
	private void layout() {
		int y = 0;
		for (Widget w = wnd.child; w != null; w = w.next) {
			if (w != this && w != wnd.cbtn && w != wnd.fbtn)
				y = Math.max(y, w.c.y + w.sz.y);
		}
		int width = slider.sz.x;
		for (Tex line : lines)
			width = Math.max(width, line.sz().x);
		targetlbl.c = new Coord(0, rowy(lines.size()) + GAP);
		slider.c = new Coord(0, targetlbl.c.y + targetlbl.sz.y + 2);
		Coord at = new Coord(inv.c.x, y + GAP), size = new Coord(width, slider.c.y + slider.sz.y);
		if (!at.equals(c) || !size.equals(sz)) {
			c = at;
			sz = size;
			wnd.pack();
		}
	}
}
