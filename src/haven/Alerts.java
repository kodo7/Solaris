package haven;

import java.awt.Color;
import java.io.*;
import java.util.*;
import java.util.regex.*;
import haven.INIFile.Pair;

/** The alarms: a sound when something comes into view or happens. The list and the sounds are those of the Hurricane client. */
public class Alerts {
	public static final File DIR = new File("alerts");
	public static final String UNKNOWN = "player/unknown", VILLAGE = "player/village", RED = "player/red",
			RAM = "gfx/kritter/bram", TROLL = "gfx/kritter/troll", TIMER = "timer/done", COMBAT = "combat/start", HUNGER = "hunger/low";
	/** The kin list's colours, as in BuddyWnd.gc. */
	private static final String[] KIN = { UNKNOWN, "player/green", RED, "player/blue", "player/teal", "player/yellow", "player/purple", "player/orange" };
	private static final String COIN = "ND_MarioCoin.wav", HEADS_UP = "ND_YoHeadsUp.wav";
	static final int MAX_VOLUME = 200, HUNGRY = 55;
	private static final long FORGET_MS = 60000, AGAIN_MS = 1500;
	static final String GIVEN = "alarmDefaults";		// the setting that says that DEFAULTS were put in once

	/** What Hurricane has for the things of this game: key, sound, volume, on. (Its volume of 50 is our 100%.) */
	private static final Object[][] DEFAULTS = {
		{ UNKNOWN, HEADS_UP, 100, true },
		{ VILLAGE, "ND_HelloFriend.wav", 100, true },
		{ "player/green", "ND_FlyingTheFriendlySkies.wav", 100, false },
		{ RED, "ND_EnemySighted.wav", 100, true },
		{ COMBAT, "ND_HitAndRun.wav", 100, false },
		{ HUNGER, "ND_NotEnoughEnergy.wav", 100, true },
		{ TROLL, "ND_Troll.wav", 100, true },
		{ "kritter/bear", "ND_Bear.wav", 100, true },
		{ "kritter/boar", "ND_Boar.wav", 100, true },
		{ "kritter/wolf", "ND_Wolf.wav", 50, true },
		{ "herbs/flotsam", COIN, 50, true },
		{ "herbs/edelweiss", COIN, 50, true },
		{ "herbs/glimmermoss", COIN, 50, true },
		{ "herbs/bloatedbolete", COIN, 50, false },
	};

	/** These are in the client itself. A file with the same name in the alerts folder goes first. */
	private static final String[] BUNDLED = { "ND_Bear.wav", "ND_Boar.wav", "ND_EnemySighted.wav", "ND_FlyingTheFriendlySkies.wav",
		"ND_HelloFriend.wav", "ND_HitAndRun.wav", COIN, "ND_NotEnoughEnergy.wav", "ND_Troll.wav", "ND_Wolf.wav", HEADS_UP };

	public static class Alarm {
		public final String key;	// part of the picture name, or one of the above
		public String name, sound;	// a name only when it was typed in
		public int volume = 100;	// in %
		public boolean on, dead;	// dead: also for dead animals

		Alarm(String key) {
			this.key = key;
			this.sound = key.startsWith("player/") || key.equals(RAM) ? HEADS_UP : COIN;
			for (Object[] d : DEFAULTS)
				if (d[0].equals(key))
					defaults(d);
		}

		private void defaults(Object[] d) {
			sound = (String) d[1];
			volume = (Integer) d[2];
		}

		public boolean animal() {
			return key.contains("kritter");
		}

		private String line() {
			return sound + " | " + (on ? "on" : "off") + " | " + volume + (dead ? " | dead" : "") + (name != null ? " | name:" + name : "");
		}
	}

	/** What there is once per account. */
	static class Mine {
		final Map<Integer, Long> heard = new HashMap<Integer, Long>();	// object -> when it was last in view
		boolean hungry = false;
	}

	private static final LinkedHashMap<String, Alarm> alarms = new LinkedHashMap<String, Alarm>();
	private static final Alarm NONE = new Alarm("");
	private static final Map<String, Alarm> found = new HashMap<String, Alarm>();	// picture names -> their alarm
	private static final Map<String, Long> lastPlayed = new HashMap<String, Long>();
	private static final Map<String, byte[]> clips = new HashMap<String, byte[]>();
	private static final Map<String, Long> clipTimes = new HashMap<String, Long>();
	private static final Set<String> bad = new HashSet<String>();

	// ---- the list ------------------------------------------------------------------------

	/** All there is to choose from: what is always there, the Highlights list and the player's own. */
	public static synchronized List<Alarm> things() {
		LinkedHashMap<String, String> l = new LinkedHashMap<String, String>();
		l.put(UNKNOWN, "Unknown players");
		l.put(VILLAGE, "Village members");
		for (int i = 1; i < KIN.length; i++)
			l.put(KIN[i], nice(KIN[i]) + " kin");
		l.put(COMBAT, "Combat started");
		l.put(HUNGER, "Hunger under " + HUNGRY + "%");
		l.put(TIMER, "Timer finished");
		l.put(RAM, "Battering rams");
		l.put(TROLL, "Trolls");
		for (int beasts = 1; beasts >= 0; beasts--)
			for (Pair<String, Color> pp : Config.minimap_highlights)
				if (fixed(pp.fst) == null && pp.fst.contains("kritter/") == (beasts == 1) && !l.containsKey(pp.fst))
					l.put(pp.fst, nice(pp.fst));
		List<Alarm> r = new ArrayList<Alarm>();
		names.clear();
		names.putAll(l);
		for (Alarm a : alarms.values())
			if (own(a))
				r.add(a);
		for (String key : l.keySet())
			r.add(get(key));
		return r;
	}
	private static final Map<String, String> names = new HashMap<String, String>();

	/** Added by the player (or no longer in the Highlights list), so it can be deleted. */
	public static synchronized boolean own(Alarm a) {
		return !names.containsKey(a.key);
	}

	public static synchronized String name(Alarm a) {
		if (a.name != null && a.name.length() > 0)
			return a.name;
		String n = names.get(a.key);
		return n != null ? n : nice(a.key);
	}

	private static String nice(String key) {
		String k = key;
		while (k.endsWith("/"))
			k = k.substring(0, k.length() - 1);
		k = k.substring(k.lastIndexOf('/') + 1);
		return k.length() == 0 ? key : Character.toUpperCase(k.charAt(0)) + k.substring(1);
	}

	private static String fixed(String name) {
		if (name.contains(RAM))
			return RAM;
		if (name.contains(TROLL))
			return TROLL;
		return null;
	}

	static synchronized Alarm get(String key) {
		Alarm a = alarms.get(key);
		return a != null ? a : new Alarm(key);
	}

	/** Something about this one was changed. */
	public static void keep(Alarm a) {
		synchronized (Alerts.class) {
			alarms.put(a.key, a);
			found.clear();
		}
		SettingsFile.save();
	}

	public static void remove(Alarm a) {
		synchronized (Alerts.class) {
			alarms.remove(a.key);
			found.clear();
		}
		SettingsFile.save();
	}

	/** A new one. Returns what is wrong, or null. */
	public static String add(String name, String object) {
		String key = object.replaceAll("[\\s;#=|\\[\\]]", "");
		if (key.length() < 3)
			return "Type the object's name, for example herbs/flotsam";
		Alarm a;
		synchronized (Alerts.class) {
			things();
			if (alarms.containsKey(key) || names.containsKey(key))
				return "There is an alarm for " + key + " already";
			a = new Alarm(key);
		}
		name = clean(name);
		a.name = name.length() > 0 ? name : null;
		a.on = true;
		keep(a);
		return null;
	}

	private static String clean(String name) {
		return name.replace('|', ' ').trim();
	}

	/** Puts Hurricane's alarms (back) in. The player's own stay. */
	public static void defaults() {
		synchronized (Alerts.class) {
			putDefaults();
		}
		SettingsFile.save();
	}

	private static void putDefaults() {
		for (Object[] d : DEFAULTS) {
			Alarm a = get((String) d[0]);
			a.defaults(d);
			a.on = (Boolean) d[3];
			a.dead = false;
			alarms.put(a.key, a);
		}
		found.clear();
	}

	// ---- settings.ini --------------------------------------------------------------------

	static synchronized void forget() {
		alarms.clear();
		found.clear();
	}

	/** The first time, unless there are alarms already. Is there something new to save? */
	static synchronized boolean giveDefaults(Properties opts) {
		if (opts.getProperty(GIVEN, "").equals("true"))
			return false;
		if (alarms.isEmpty())
			putDefaults();
		opts.setProperty(GIVEN, "true");
		return true;
	}

	/** "sound.wav | on | 100 | dead | name:My alarm". A file alone, as it was before, is on. */
	static synchronized void restore(String key, String val) {
		Alarm a = new Alarm(key);
		String[] p = val.split("\\|");
		String file = p[0].trim();
		if (file.length() > 0)
			a.sound = file;
		a.on = true;
		if (p.length == 1)
			a.volume = 100;
		for (int i = 1; i < p.length; i++) {
			String s = p[i].trim();
			if (s.equals("on") || s.equals("off"))
				a.on = s.equals("on");
			else if (s.equals("dead"))
				a.dead = true;
			else if (s.startsWith("name:"))
				a.name = s.substring(5).trim();
			else if (s.matches("\\d{1,4}%?"))
				a.volume = Math.min(Integer.parseInt(s.replace("%", "")), MAX_VOLUME);
		}
		alarms.put(key, a);
		found.clear();
	}

	static synchronized List<String> settings() {
		List<String> l = new ArrayList<String>();
		for (Alarm a : alarms.values())
			l.add(a.key + " = " + a.line());
		return l;
	}

	// ---- what happens --------------------------------------------------------------------

	/** This object is in view. */
	static synchronized void see(Gob g, String name) {
		String all = name;
		if (name.contains("kritter/")) {		// animals are put together from several pictures
			StringBuilder b = new StringBuilder(name);
			for (String n : g.resnames())
				b.append('\n').append(n);
			all = b.toString();
		}
		Alarm a = found.get(all);
		if (a == null) {
			a = NONE;
			for (Alarm o : alarms.values())
				if (o.on && all.contains(o.key) && o.key.length() > a.key.length())	// the one that says it best
					a = o;
			if (found.size() > 3000)
				found.clear();
			found.put(all, a);
		}
		if (a == NONE || (!a.dead && dead(all)))
			return;
		see(g.id, a);
	}

	private static boolean dead(String all) {
		for (String n : all.split("\n"))
			if (MapView.deadBody(n) || (n.contains("kritter/") && n.contains("/dead")))
				return true;
		return false;
	}

	/** This character is in view: neither ours nor one of our party. */
	static synchronized void see(Gob g, KinInfo k) {
		int group = (k != null && k.group >= 0 && k.group < KIN.length) ? k.group : 0;
		Alarm a = alarms.get(group == 0 && k != null && (k.type & 2) != 0 ? VILLAGE : KIN[group]);
		if (a != null && a.on)
			see(g.id, a);
	}

	/** Rings once for each object, and again when it comes back after a minute. */
	private static void see(int id, Alarm a) {
		long now = System.currentTimeMillis();
		Long last = Account.here().own(Mine.class).heard.put(id, now);
		if (last != null && now - last < FORGET_MS)
			return;
		Long played = lastPlayed.get(a.key);
		if (played != null && now - played < AGAIN_MS)		// a whole group of them
			return;
		lastPlayed.put(a.key, now);
		play(a);
	}

	/** All that is in view was seen. */
	static synchronized void endFrame() {
		long now = System.currentTimeMillis();
		for (Iterator<Long> i = Account.here().own(Mine.class).heard.values().iterator(); i.hasNext();)
			if (now - i.next() >= FORGET_MS)
				i.remove();
	}

	public static synchronized void ring(String key) {
		Alarm a = alarms.get(key);
		if (a != null && a.on)
			play(a);
	}

	private static final Pattern PERCENT = Pattern.compile("(\\d+)\\s*%");

	/** The hunger meter's text changed. Its second number is how full we are. */
	static synchronized void hunger(String text) {
		Matcher m = PERCENT.matcher(text);
		if (!m.find() || !m.find())
			return;
		Mine my = Account.here().own(Mine.class);
		boolean hungry = Integer.parseInt(m.group(1)) < HUNGRY;
		if (hungry && !my.hungry)
			ring(HUNGER);
		my.hungry = hungry;
	}

	// ---- the sounds ----------------------------------------------------------------------

	public static String[] files() {
		DIR.mkdirs();
		Set<String> l = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
		File[] fs = DIR.listFiles();
		if (fs != null)
			for (File f : fs)
				if (f.isFile() && f.getName().toLowerCase().endsWith(".wav"))
					l.add(f.getName());
		l.addAll(Arrays.asList(BUNDLED));
		return l.toArray(new String[0]);
	}

	public static synchronized void play(Alarm a) {
		if (!Config.isAlertOn)
			return;
		byte[] clip = clip(a.sound);
		if (clip != null)
			Audio.play(clip, Config.getAlertVolume() * a.volume / 100, 1.0);
	}

	private static byte[] clip(String file) {
		File f = new File(DIR, file);
		long time = f.isFile() ? f.lastModified() : -1;
		Long t = clipTimes.get(file);
		if (t != null && t == time)
			return clips.get(file);
		clipTimes.put(file, time);
		clips.remove(file);
		try {
			InputStream in = time >= 0 ? new FileInputStream(f) : ClientFiles.gameData("alerts/" + file);
			if (in == null)
				throw new FileNotFoundException("there is no such file");
			in = new BufferedInputStream(in);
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
