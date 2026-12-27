package haven;

import java.awt.Color;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What a food would add to the food event bar, shown in the bar while the mouse is over the food. */
public class FepPreview {
	/** The names in fep.conf, in the order of the character sheet. */
	static final String[] STATS = {"STR", "AGI", "INT", "CON", "PER", "CHA", "DEX", "PSY"};
	/** The table's window says "Base food event bonus: 73%". */
	private static final Pattern BONUS = Pattern.compile("food\\s+event[a-z ]*[:\\s]*([+-]?\\d+(?:[.,]\\d+)?)\\s*%", Pattern.CASE_INSENSITIVE);
	/** Used until the server has told the real color of a stat. */
	private static final int[] COLORS = {0xc03030, 0x40a0e0, 0x30c0a0, 0xa06030, 0xe08020, 0x40b040, 0xe0d040, 0xa050d0};
	private static final Map<String, Color> seen = new HashMap<String, Color>();

	/** The name in fep.conf for what the server calls it ("str", "agil", "csm", "Dexterity"...), or null. */
	static String stat(String id) {
		String s = id.toLowerCase();
		if (s.startsWith("cs"))
			return "CHA";
		if (s.startsWith("dx"))
			return "DEX";
		for (String n : STATS) {
			if (s.startsWith(n.substring(0, 2).toLowerCase()))
				return n;
		}
		return null;
	}

	/** Remembers the color that the server uses for a stat, also for the next start. */
	static synchronized void learn(String id, Color col) {
		String n = stat(id);
		if (n != null && col != null && !col.equals(color(n))) {
			seen.put(n, col);
			Utils.setpref("fepcol-" + n, Integer.toString(col.getRGB() & 0xffffff));
		}
	}

	static synchronized Color color(String stat) {
		Color c = seen.get(stat);
		if (c == null) {
			int rgb = 0x808080;
			for (int i = 0; i < STATS.length; i++) {
				if (STATS[i].equals(stat))
					rgb = COLORS[i];
			}
			try {
				rgb = Integer.parseInt(Utils.getpref("fepcol-" + stat, Integer.toString(rgb)));
			} catch (NumberFormatException e) {
			}
			seen.put(stat, c = new Color(rgb));
		}
		return c;
	}

	/** Points for each of STATS if this item was eaten where it lies, or null if it gives none. */
	static double[] points(Item item) {
		Map<String, Float> fep = item.fepBase();
		if (fep == null || fep.containsKey("isItem") || item.quality <= 0)
			return null;
		double mult = Math.sqrt(item.quality / 10.0) * (1.0 + tableBonus(item));
		double[] ret = new double[STATS.length];
		boolean any = false;
		for (int i = 0; i < STATS.length; i++) {
			Float f = fep.get(STATS[i]);
			if (f != null) {
				ret[i] = f * mult;
				any |= ret[i] > 0;
			}
		}
		return any ? ret : null;
	}

	/** The food event bonus of the table on which the item lies, 0.73 for 73%, or 0 if it does not lie on one. */
	static double tableBonus(Item item) {
		Widget w = item.parent;
		while (w != null && !(w instanceof Window))
			w = w.parent;
		if (w == null)
			return 0;
		StringBuilder text = new StringBuilder();
		labels(w, text);
		Matcher m = BONUS.matcher(text);
		return m.find() ? Double.parseDouble(m.group(1).replace(',', '.')) / 100.0 : 0;
	}

	/** All that is written in the window: the number may be in a label of its own. */
	private static void labels(Widget w, StringBuilder text) {
		for (Widget c = w.child; c != null; c = c.next) {
			if (c instanceof Label)
				text.append(((Label) c).texts).append('\n');
			else if (!(c instanceof Item))
				labels(c, text);
		}
	}
}
