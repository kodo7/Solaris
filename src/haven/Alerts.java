package haven;

import java.io.File;
import java.util.*;
import haven.INIFile.Pair;

public class Alerts {
	public static final File DIR = new File("alerts");
	public static final String UNKNOWN = "player/unknown", RED = "player/red", RAM = "gfx/kritter/bram", TROLL = "gfx/kritter/troll", TIMER = "timer/done";

	static final LinkedHashMap<String, String> sounds = new LinkedHashMap<String, String>();
	private static final Map<String, String> picked = new HashMap<String, String>();


	/** What there is once per account. */
	static class Mine {
		Set<Long> shown = new HashSet<Long>(), seen = new HashSet<Long>();
	}

	private static final Map<String, Long> lastPlayed = new HashMap<String, Long>();
	private static final Map<String, byte[]> clips = new HashMap<String, byte[]>();
	private static final Map<String, Long> clipTimes = new HashMap<String, Long>();
	private static final Set<String> bad = new HashSet<String>();

	public static List<String[]> things() {
		List<String[]> l = new ArrayList<String[]>();
		l.add(new String[] { TIMER, "Timer finished" });
		l.add(new String[] { UNKNOWN, "Unknown players" });
		l.add(new String[] { RED, "Red kin" });
		l.add(new String[] { RAM, "Battering rams" });
		int animals = -1;
		for (Pair<String, java.awt.Color> pp : Config.minimap_highlights)
			if (fixed(pp.fst) == null) {
				l.add(new String[] { pp.fst, nice(pp.fst) });
				if (pp.fst.contains("kritter/"))
					animals = l.size();
			}
		l.add(animals < 0 ? l.size() : animals, new String[] { TROLL, "Trolls" });
		return l;
	}

	private static String nice(String key) {
		String k = key;
		while (k.endsWith("/"))
			k = k.substring(0, k.length() - 1);
		k = k.substring(k.lastIndexOf('/') + 1);
		return k.length() == 0 ? key : Character.toUpperCase(k.charAt(0)) + k.substring(1);
	}

	public static String[] files() {
		DIR.mkdirs();
		List<String> l = new ArrayList<String>();
		File[] fs = DIR.listFiles();
		if (fs != null)
			for (File f : fs)
				if (f.isFile() && f.getName().toLowerCase().endsWith(".wav"))
					l.add(f.getName());
		Collections.sort(l, String.CASE_INSENSITIVE_ORDER);
		return l.toArray(new String[0]);
	}

	public static String fixed(String name) {
		if (name.contains(RAM))
			return RAM;
		if (name.contains(TROLL) && !name.contains("/cdv"))
			return TROLL;
		return null;
	}

	public static synchronized boolean on(String key) {
		return sounds.containsKey(key);
	}

	public static synchronized String sound(String key) {
		String s = sounds.get(key);
		return s != null ? s : picked.get(key);
	}

	public static void set(String key, boolean on, String sound) {
		synchronized (Alerts.class) {
			if (sound != null)
				picked.put(key, sound);
			if (on && sound != null)
				sounds.put(key, sound);
			else
				sounds.remove(key);
		}
		SettingsFile.save();
	}

	public static synchronized void see(long id, String key) {
		Mine my = Account.here().own(Mine.class);
		my.seen.add(id);
		if (my.shown.contains(id))
			return;
		String s = sounds.get(key);
		if (s == null)
			return;
		long now = System.currentTimeMillis();
		Long last = lastPlayed.get(key);
		if (last != null && now - last < 1500)
			return;
		lastPlayed.put(key, now);
		play(s);
	}

	public static void ring(String key) {
		String s;
		synchronized (Alerts.class) {
			s = sounds.get(key);
		}
		if (s != null)
			play(s);
	}

	public static synchronized void endFrame() {
		Mine my = Account.here().own(Mine.class);
		Set<Long> t = my.shown;
		my.shown = my.seen;
		my.seen = t;
		my.seen.clear();
	}

	public static synchronized void play(String file) {
		if (!Config.isAlertOn || file == null)
			return;
		byte[] clip = clip(file);
		if (clip != null)
			Audio.play(clip, Config.getAlertVolume(), 1.0);
	}

	private static byte[] clip(String file) {
		File f = new File(DIR, file);
		if (!f.isFile())
			return null;
		Long t = clipTimes.get(file);
		if (t != null && t == f.lastModified())
			return clips.get(file);
		clipTimes.put(file, f.lastModified());
		clips.remove(file);
		try {
			java.io.InputStream in = new java.io.BufferedInputStream(new java.io.FileInputStream(f));
			try {
				byte[] b = Audio.readclip(in);
				clips.put(file, b);
				bad.remove(file);
				return b;
			} finally {
				in.close();
			}
		} catch (Exception e) {
			if (bad.add(file))
				System.out.println("[alerts] could not play " + f + ": " + e);
			return null;
		}
	}
}
