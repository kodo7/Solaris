package haven;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.List;

/** The player's own markers on the minimap, placed with its marker button. They are kept in "marks.txt", next to the pieces of the map. */
class MapMarks {
	static class Mark {
		final Coord tile;
		String name;
		Tex text;

		Mark(Coord tile, String name) {
			this.tile = tile;
			this.name = name;
		}
	}

	private static final Color GOLD = new Color(255, 215, 80);
	private static final List<Mark> marks = new ArrayList<Mark>();
	private static File dir = null;

	private static File file() {
		return new File(dir, "marks.txt");
	}

	/** False: the client does not know yet which world this is. */
	static synchronized boolean load() {
		File now = MiniMap.keepDir;
		if (now == null) return false;
		if (now.equals(dir)) return true;
		dir = now;
		marks.clear();
		if (!file().exists()) return true;
		try {
			BufferedReader in = new BufferedReader(new InputStreamReader(new FileInputStream(file()), "UTF-8"));
			try {
				String line;
				while ((line = in.readLine()) != null) {
					String[] p = line.split(" ", 3);
					if (p.length < 3 || !p[0].matches("-?\\d{1,9}") || !p[1].matches("-?\\d{1,9}")) continue;
					marks.add(new Mark(new Coord(Integer.parseInt(p[0]), Integer.parseInt(p[1])), p[2]));
				}
			} finally {
				in.close();
			}
		} catch (IOException e) {
			System.out.println("[map] could not read " + file() + ": " + e);
		}
		return true;
	}

	private static void save() {
		File tmp = new File(dir, "marks.tmp"), old = new File(dir, "marks.old");
		try {
			Writer out = new OutputStreamWriter(new FileOutputStream(tmp), "UTF-8");
			try {
				for (Mark m : marks) out.write(m.tile.x + " " + m.tile.y + " " + m.name + "\r\n");
			} finally {
				out.close();
			}
			old.delete();
			file().renameTo(old);
			if (!tmp.renameTo(file())) throw new IOException("could not rename " + tmp);
		} catch (IOException e) {
			System.out.println("[map] could not save the marks: " + e);
		}
	}

	static boolean ready(UI ui) {
		if (load()) return true;
		if (ui.slenhud != null) ui.slenhud.error("The map is not ready yet, try again in a minute.");
		return false;
	}

	/** The picture of the button: a pin on a disc like those of the buttons beside it. */
	static BufferedImage icon(boolean pressed) {
		BufferedImage img = new BufferedImage(18, 19, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.setPaint(pressed ? new Color(168, 134, 72) : new GradientPaint(2, 2, new Color(226, 188, 116), 15, 17, new Color(184, 140, 72)));
		g.fillOval(1, 1, 15, 16);
		g.setColor(new Color(120, 86, 40));
		g.drawOval(1, 1, 15, 16);
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setColor(pressed ? new Color(255, 235, 120) : new Color(30, 70, 190));
		g.fillOval(5, 3, 8, 8);
		g.fillPolygon(new int[]{5, 13, 9}, new int[]{8, 8, 15}, 3);
		g.setColor(pressed ? new Color(120, 86, 40) : Color.WHITE);
		g.fillOval(7, 5, 4, 4);
		g.dispose();
		return img;
	}

	static synchronized void set(Coord tile, Mark old, String name) {
		if (!load()) return;
		name = name.replaceAll("\\s+", " ").trim();
		if (old != null) marks.remove(old);
		if (name.length() > 0) {
			for (int i = marks.size() - 1; i >= 0; i--)
				if (marks.get(i).tile.equals(tile)) marks.remove(i);
			marks.add(new Mark(tile, name));
		}
		save();
	}

	/** The marker whose square or name is under the mouse, or null. */
	static synchronized Mark at(MiniMap mm, Coord c) {
		if (!load()) return null;
		Mark best = null;
		double min = 8;
		for (Mark m : marks) {
			Coord at = mm.spot(m.tile);
			double d = at.dist(c);
			if (d > 8 && m.text != null && c.isect(at.add(5, -m.text.sz().y / 2), m.text.sz().add(4, 0))) d = 8;
			if (d <= min) {
				best = m;
				min = d;
			}
		}
		return best;
	}

	static synchronized void draw(GOut g, MiniMap mm) {
		if (!load()) return;
		for (Mark m : marks) {
			Coord c = mm.spot(m.tile);
			if (c.x < -100 || c.y < -20 || c.x > mm.sz.x + 100 || c.y > mm.sz.y + 20) continue;
			g.chcolor(0, 0, 0, 255);
			g.frect(c.sub(4, 4), new Coord(9, 9));
			g.chcolor(GOLD);
			g.frect(c.sub(3, 3), new Coord(7, 7));
			g.chcolor();
			if (m.text == null) m.text = Text.render(m.name).tex();
			Coord at = c.add(7, -m.text.sz().y / 2);
			g.chcolor(0, 0, 0, 130);
			g.frect(at.sub(1, 0), m.text.sz().add(2, 0));
			g.chcolor();
			g.image(m.text, at);
		}
	}

	private static final Text HINT = Text.render("Click where the marker goes");

	/** A line of text on a dark box at the top middle of the map, y below its top. */
	static void banner(GOut g, MiniMap mm, Tex text, int y) {
		Coord at = new Coord((mm.sz.x - text.sz().x) / 2, y);
		g.chcolor(0, 0, 0, 160);
		g.frect(at.sub(3, 1), text.sz().add(6, 2));
		g.chcolor();
		g.image(text, at);
	}

	/** While the button is pressed: the marker goes along with the mouse. */
	static void drawPlacing(GOut g, MiniMap mm, Coord c) {
		banner(g, mm, HINT.tex(), 4);
		if (!c.isect(Coord.z, mm.sz)) return;
		g.chcolor(0, 0, 0, 255);
		g.frect(c.sub(4, 4), new Coord(9, 9));
		g.chcolor(GOLD);
		g.frect(c.sub(3, 3), new Coord(7, 7));
		g.chcolor();
	}

	/** Names a new marker (old is null), or changes one. */
	static class MarkWindow extends Window {
		/** What there is once per account. */
		static class Mine {
			MarkWindow open = null;
		}

		private final TextEntry entry;
		private final Mark old;
		private final Coord tile;

		static void open(UI ui, MiniMap mm, Coord at, Mark old) {
			if (!ready(ui)) return;
			Mine my = Account.here().own(Mine.class);
			if (my.open != null && ActionSearch.linked(my.open, ui.root)) ui.destroy(my.open);
			my.open = new MarkWindow(ui, mm.parent.rootpos().add(mm.c).add(at), mm.tile(at), old);
		}

		private MarkWindow(UI ui, Coord at, Coord tile, Mark old) {
			super(Coord.z, new Coord(230, 55), ui.root, old == null ? "New marker" : "Marker");
			this.old = old;
			this.tile = old == null ? tile : old.tile;
			justclose = true;
			entry = new TextEntry(Coord.z, new Coord(230, 20), this, old == null ? "" : old.name) {
				public void activate(String text) {
					done(text);
				}

				public boolean type(char c, java.awt.event.KeyEvent ev) {
					super.type(c, ev);
					return c != 27;					// Esc closes the window
				}
			};
			new Button(new Coord(0, 30), 70, this, "Save") {
				public void click() {
					done(entry.text);
				}
			};
			if (old != null) {
				new Button(new Coord(80, 30), 70, this, "Walk") {
					public void click() {
						Coord to = MarkWindow.this.tile;
						ui.destroy(MarkWindow.this);
						MapWalk.to(ui, to.mul(MCache.tileSize).add(5, 5));
					}
				};
				new Button(new Coord(160, 30), 70, this, "Delete") {
					public void click() {
						done("");
					}
				};
			}
			c = new Coord(Math.max(0, Math.min(at.x, ui.root.sz.x - sz.x)), Math.max(0, Math.min(at.y, ui.root.sz.y - sz.y)));
			setfocus(entry);
			ui.root.setfocus(this);
		}

		@Override
		protected boolean remembersPos() {
			return false;
		}

		private void done(String name) {
			if (old != null || name.trim().length() > 0) set(tile, old, name);
			ui.destroy(this);
		}
	}
}
