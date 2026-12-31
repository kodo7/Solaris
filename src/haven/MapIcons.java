package haven;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import haven.INIFile.Pair;
import union.KerriUtils;

/** The window behind the minimap's list button: which of the highlighted things get an icon on the map. */
class MapIcons extends Window {
	/** Cave entrances, mineholes and ladders: always on the map, not in the Highlights list. */
	static final String WAYS = "ways";
	private static final int ROW = 22, ROWS = 14, W = 230;

	private static final String[][] NAMES = {
		{WAYS, "Caves, mineholes, ladders"},
		{"kritter/hen", "Chicken"}, {"kritter/moth", "Silkmoth"},
		{"kritter/aurochs", "Aurochs"}, {"kritter/mufflon", "Mouflon"},
		{"herbs/amberinsect", "Amber Insect"}, {"herbs/bloatedbolete", "Bloated Bolete"},
		{"herbs/bottle-message", "Message in a Bottle"}, {"herbs/cavebulb", "Cave Bulb"},
		{"herbs/caveclay", "Cave Clay"}, {"herbs/chantrelle", "Chantrelle"},
		{"herbs/chimingbluebell", "Chiming Bluebell"}, {"herbs/fourleafclover", "Four-Leaf Clover"},
		{"herbs/frogscrown", "Frog's Crown"}, {"herbs/glimmermoss", "Glimmermoss"},
		{"herbs/grayclay", "Gray Clay"}, {"herbs/ladysmantle", "Lady's Mantle"},
		{"herbs/royaltoadstool", "Royal Toadstool"}, {"herbs/spindlytaproot", "Spindly Taproot"},
		{"herbs/stingingnettle", "Stinging Nettle"}, {"herbs/tangledbramble", "Tangled Bramble"},
		{"herbs/thornythistle", "Thorny Thistle"}, {"herbs/uncommonsnapdragon", "Uncommon Snapdragon"},
		{"herbs/washedupbladderwrack", "Washed-up Bladderwrack"},
	};

	/** What there is once per account. */
	static class Mine {
		MapIcons open = null;
	}

	static class Row {
		final String key, name;
		final Color col;
		Tex text;

		Row(String key, Color col) {
			this.key = key;
			this.col = col;
			String n = Alerts.nice(key);
			for (String[] s : NAMES)
				if (s[0].equals(key)) n = s[1];
			name = n;
		}
	}

	final List<Row> rows = rows();
	final Rows list;

	static void toggle(UI ui, Window map) {
		Mine my = Account.here().own(Mine.class);
		if (my.open != null && ActionSearch.linked(my.open, ui.root)) {
			ui.destroy(my.open);
			my.open = null;
		} else {
			my.open = new MapIcons(ui, map);
		}
	}

	private MapIcons(UI ui, Window map) {
		super(map.c, Coord.z, ui.root, "Map Icons");
		justclose = true;
		new CheckBox(new Coord(0, -14), this, "Show icons on the map") {
			public void changed(boolean val) {
				Config.show_minimap_profits = val;
				Config.saveOptions();
			}

			public void draw(GOut g) {
				a = Config.show_minimap_profits;	// the options window has it too
				super.draw(g);
			}
		}.a = Config.show_minimap_profits;
		list = new Rows(new Coord(0, 26), this);
		new Button(new Coord(0, 32 + ROWS * ROW), 70, this, "All") {
			public void click() {
				all(true);
			}
		};
		new Button(new Coord(80, 32 + ROWS * ROW), 70, this, "None") {
			public void click() {
				all(false);
			}
		};
		pack();
		if (Config.window_props.getProperty("Map Icons_pos") == null)		// beside the map, until it is dragged
			c = new Coord(map.c.x >= sz.x ? map.c.x - sz.x : map.c.x + map.sz.x, map.c.y);
		ui.root.setfocus(this);
	}

	private static List<Row> rows() {
		List<Row> l = new ArrayList<Row>();
		Set<String> had = new LinkedHashSet<String>();
		for (Pair<String, Color> pp : Config.minimap_highlights)
			if (had.add(pp.fst)) l.add(new Row(pp.fst, pp.snd));
		Collections.sort(l, new Comparator<Row>() {
			public int compare(Row a, Row b) {
				boolean x = a.key.contains("kritter/"), y = b.key.contains("kritter/");
				return x != y ? (x ? -1 : 1) : a.name.compareToIgnoreCase(b.name);
			}
		});
		l.add(0, new Row(WAYS, MapView.WAY_COLOUR));
		return l;
	}

	static boolean shown(String key) {
		return !Config.hiddenMapIcons.contains(key);
	}

	/** The set is never changed, only replaced: other accounts read it meanwhile. */
	static void choose(List<Row> which, boolean on) {
		Set<String> s = new LinkedHashSet<String>(Config.hiddenMapIcons);
		for (Row r : which)
			if (on) s.remove(r.key);
			else s.add(r.key);
		Config.hiddenMapIcons = s;
		Config.saveOptions();
	}

	void all(boolean on) {
		choose(rows, on);
	}

	/** The picture of the button: a list on a disc like those of the buttons beside it. */
	static BufferedImage icon(boolean pressed) {
		BufferedImage img = new BufferedImage(18, 19, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.setPaint(pressed ? new Color(168, 134, 72) : new GradientPaint(2, 2, new Color(226, 188, 116), 15, 17, new Color(184, 140, 72)));
		g.fillOval(1, 1, 15, 16);
		g.setColor(new Color(120, 86, 40));
		g.drawOval(1, 1, 15, 16);
		Color[] dots = {new Color(190, 30, 30), new Color(30, 110, 40), new Color(30, 70, 190)};
		for (int i = 0; i < 3; i++) {
			g.setColor(dots[i]);
			g.fillRect(4, 5 + i * 3, 2, 2);
			g.setColor(pressed ? new Color(255, 235, 120) : new Color(60, 36, 10));
			g.fillRect(7, 5 + i * 3, 7, 2);
		}
		g.dispose();
		return img;
	}

	class Rows extends Widget {
		final Scrollbar sb;

		Rows(Coord c, Widget parent) {
			super(c, new Coord(W, ROWS * ROW), parent);
			sb = new Scrollbar(new Coord(W, 0), ROWS * ROW, this, 0, Math.max(0, rows.size() - ROWS));
		}

		public void draw(GOut g) {
			for (int i = 0; i < ROWS && sb.val + i < rows.size(); i++) {
				Row r = rows.get(sb.val + i);
				int y = i * ROW;
				if (i % 2 == 0) {
					g.chcolor(0, 0, 0, 48);
					g.frect(new Coord(0, y), new Coord(W - 18, ROW));
					g.chcolor();
				}
				Coord box = new Coord(0, y + ROW / 2 - 25);
				g.image(CheckBox.box, box);
				if (shown(r.key)) g.image(CheckBox.mark, box);
				Coord mid = new Coord(36, y + ROW / 2);
				Tex t = KerriUtils.mmicon(MapView.iconFor(r.key), r.col);
				if (t != null) {
					g.aimage(t, mid, 0.5, 0.5);
				} else {
					g.chcolor(Color.BLACK);
					g.fellipse(mid, new Coord(5, 5));
					g.chcolor(r.col);
					g.fellipse(mid, new Coord(4, 4));
					g.chcolor();
				}
				if (r.text == null) r.text = Text.render(r.name).tex();
				g.aimage(r.text, new Coord(52, y + ROW / 2), 0, 0.5);
			}
			super.draw(g);
		}

		public boolean mousedown(Coord c, int button) {
			if (c.x >= W - 18) return super.mousedown(c, button);
			int i = c.y < 0 ? -1 : sb.val + c.y / ROW;
			if (button != 1 || i < 0 || i >= rows.size()) return true;
			Row r = rows.get(i);
			choose(Collections.singletonList(r), !shown(r.key));
			return true;
		}

		public boolean mousewheel(Coord c, int amount) {
			sb.ch(amount);
			return true;
		}
	}
}
