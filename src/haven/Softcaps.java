package haven;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Which stats cap the quality of what a recipe makes: data/softcaps.conf, by the recipe's craft id. */
public class Softcaps {
	/** Stats by what the server calls them. */
	private static final Map<String, String> NAMES = new HashMap<String, String>();
	static {
		String[] names = { "str", "Strength", "agil", "Agility", "intel", "Intelligence", "cons", "Constitution",
				"perc", "Perception", "csm", "Charisma", "dxt", "Dexterity", "psy", "Psyche",
				"unarmed", "Unarmed Combat", "melee", "Melee Combat", "ranged", "Marksmanship",
				"explore", "Exploration", "stealth", "Stealth", "sewing", "Sewing", "smithing", "Smithing",
				"carpentry", "Carpentry", "cooking", "Cooking", "farming", "Farming", "survive", "Survival" };
		for (int i = 0; i < names.length; i += 2)
			NAMES.put(names[i], names[i + 1]);
	}

	static class Cap {
		/** Empty: nothing caps it. */
		final List<String> stats;
		/** Not confirmed: only the general rule for this kind of item, or unverified on the wiki. */
		final boolean guess;

		Cap(List<String> stats, boolean guess) {
			this.stats = stats;
			this.guess = guess;
		}

		/** The geometric mean of the stats as they are now, or -1 if the server has not told them. */
		int value(Map<String, Glob.CAttr> attrs) {
			double product = 1;
			synchronized (attrs) {
				for (String s : stats) {
					Glob.CAttr a = attrs.get(s);
					if (a == null)
						return -1;
					product *= a.comp;
				}
			}
			return (int) Math.floor(Math.pow(product, 1.0 / stats.size()) + 1e-9);
		}

		private String formula() {
			StringBuilder names = new StringBuilder();
			for (String s : stats)
				names.append((names.length() == 0) ? "" : " \u00d7 ").append(NAMES.get(s));
			String root = (stats.size() == 1) ? "" : (stats.size() == 2) ? "\u221a" : "\u00b3\u221a";
			return root + "(" + names + ")";
		}
	}

	private static Map<String, Cap> caps;

	/** Null: not known. */
	static synchronized Cap get(String id) {
		if (caps == null)
			caps = load();
		return caps.get(id);
	}

	static String line(Cap cap, Map<String, Glob.CAttr> attrs) {
		if (cap == null)
			return "Softcap: unknown";
		if (cap.stats.isEmpty())
			return "Softcap: none";
		int v = cap.value(attrs);
		return "Softcap: " + ((v < 0) ? "-" : String.valueOf(v)) + (cap.guess ? "?" : "") + "  " + cap.formula();
	}

	static String explain(Cap cap) {
		if (cap == null)
			return "The wiki does not say what caps this";
		if (cap.stats.isEmpty())
			return "The wiki says that no stat caps this";
		if (cap.guess)
			return "Not confirmed: a general rule, or unverified on the wiki";
		return "Ingredients of higher quality than this are averaged down with it";
	}

	private static Map<String, Cap> load() {
		Map<String, Cap> ret = new HashMap<String, Cap>();
		InputStream in = ClientFiles.gameData("softcaps.conf");
		if (in == null) {
			System.out.println("[softcaps] data/softcaps.conf is missing");
			return ret;
		}
		try {
			BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
			try {
				for (String line = r.readLine(); line != null; line = r.readLine())
					parse(ret, line);
			} finally {
				r.close();
			}
		} catch (IOException e) {
			System.out.println("[softcaps] " + e);
		}
		return ret;
	}

	/** "id = stat stat ?  # comment" */
	private static void parse(Map<String, Cap> into, String line) {
		String s = line.replaceFirst("#.*", "").trim();
		if (s.length() == 0)
			return;
		int eq = s.indexOf('=');
		String value = s.substring(eq + 1).trim();
		boolean guess = value.endsWith("?");
		if (guess)
			value = value.substring(0, value.length() - 1).trim();
		if (value.equals("unknown"))
			return;
		List<String> stats = Arrays.asList(value.equals("none") ? new String[0] : value.split("[\\s,]+"));
		if (eq < 0 || !NAMES.keySet().containsAll(stats)) {
			System.out.println("[softcaps] not understood: " + line);
			return;
		}
		into.put(s.substring(0, eq).trim(), new Cap(stats, guess));
	}
}
