/*
 *  This file is part of the Haven & Hearth game client (Solaris, TrevHaven).
 */

package haven;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Outdoor ambience and songs (the user, 2026-12-28, as Hafen has them; free sounds from Pixabay):
 * anywhere above ground, whatever the ground, a bed of outdoor sound (BED, ACCENT) plays all
 * the time, and now and then a song: one of the outdoor pieces, whole, the songs in a random
 * order, with a quiet while (SONG_QUIET) after each.
 *
 * Above ground: not in a house or below ground, told by the server's own tune for those places
 * (Account.serverMusic(): sfx/music/cabin, sandhouse, cave), whether or not that tune is wanted in
 * Options. Songs also wait while any tune of the server's plays (fishing), so two never play at once.
 *
 * The sounds are Ogg Vorbis, kept as they are in "ogg" layers (frames, gain, then the file) and decoded
 * as they play, a few at a time (the "audio" layer decodes all at once: minutes of it would be
 * tens of megabytes each). Every part is a segment of 10 to 60 seconds; a layer plays its
 * segments one after another in a random order, each fading into the next (XFADE). Volumes:
 * Options > Audio, Ambience (the bed) and Music (the songs), each with its own box.
 */
public class Ambience {
	/**
	 * The sounds (the user's, free from Pixabay, 2026-12-28; Hafen's wind and birds were taken out):
	 * BED, long outdoor recordings (amb1, amb3, amb5) one after another in a random order, each
	 * fading slowly into the next; ACCENT, a close bird or the like (amb2, amb4) now and then,
	 * ACCENT_QUIET apart, a little to one side.
	 */
	static final String BED = "sfx/amb/bed", ACCENT = "sfx/amb/accent";
	/**
	 * Where the player is (the user, 2026-12-28): on land, the land's bed (90% of the world); on dry
	 * land near the sea, or wading in its shallows, the beach (BEACH: full within BEACH_NEAR tiles of
	 * the sea, none past BEACH_FAR); swimming in the sea or in a boat on it, the sea (SEA). Each
	 * fades into the other over ZONE_EASE seconds.
	 */
	static final String BEACH = "sfx/amb/beach", SEA = "sfx/amb/sea";
	/** Rain (rainamb: the user, 2026-12-29), looped while it rains (Rain.level), over the rest, which goes quieter by RAIN_DUCK. */
	static final String RAIN = "sfx/amb/rain";
	/** Below ground, in any cave or mine (mineamb1, mineamb2: the user, 2026-12-29), in place of the outdoor sounds. */
	static final String CAVE = "sfx/amb/cave", CAVE_TUNE = "sfx/music/cave";
	/**
	 * The night's own bed on land (the user, 2026-12-31: nightamb1-3): the day's bed and its birds by
	 * day, this by night, eased across dusk and dawn as Lighting Mood's colours (LightMood.KEYS): night
	 * from 19:36 to 4:30, day from 5:48 to 18:18. It keeps the same breaks as the day's.
	 */
	static final String NIGHT = "sfx/amb/night";
	static final double DUSK_FROM = 18.3, DUSK_TO = 19.6, DAWN_FROM = 4.5, DAWN_TO = 5.8;
	static final double RAIN_DUCK = 0.6;
	static final double BEACH_NEAR = 8, BEACH_FAR = 18, ZONE_EASE = 4;
	/**
	 * Breaks (the user, 2026-12-28): the bed plays for PLAY_MIN to PLAY_MAX seconds, then fades
	 * out (BREAK_FADE) and stays quiet for BREAK_MIN to BREAK_MAX, then fades back in. The accents
	 * go on now and then all the while.
	 */
	static final int PLAY_MIN = 180, PLAY_MAX = 480, BREAK_MIN = 60, BREAK_MAX = 240;
	static final double BREAK_FADE = 8;
	static final int ACCENT_QUIET_MIN = 30, ACCENT_QUIET_MAX = 120;
	static final int BED_XFADE = 6 * 44100;
	/**
	 * The songs (the user, 2026-12-29: royalty free, credited by name while they play: Options > Audio,
	 * Now Playing): each played whole, fairly quietly (their gain set at build time), at the Music volume.
	 */
	static final String[] SONGS = { "sfx/amb/song-swing", "sfx/amb/song-heritage", "sfx/amb/song-breton", "sfx/amb/song-greenhills" };
	static final String[] SONG_TITLES = { "Swing by Pufino", "Heritage by Pufino", "Breton by Pufino", "Green Hills by Zambolino" };
	/** How quiet it stays after a song before the next (seconds, a random time between these; the user, 2026-12-29: 15 to 30 minutes). */
	static final int SONG_QUIET_MIN = 900, SONG_QUIET_MAX = 1800;
	/** The song playing now ("Swing by Pufino"), or null; frames until the next (while quiet). */
	static volatile String nowPlaying = null;
	static volatile long quietLeft = 0;
	/** Options > Audio, Skip: the song playing fades out and the next begins; with none playing, the next begins now. */
	static volatile boolean skip = false;
	static final int SKIP_FADE = 44100 * 2 / 5;	// (0.4 s)
	static final int RATE = 44100;
	/** How long one segment fades into the next (frames); how fast the volumes follow (seconds to most of the way). */
	static final int XFADE = 3 * RATE, SONG_XFADE = RATE * 3 / 2;
	static final double EASE_S = 1.5;
	/** The tunes of the server's that mean indoors or below ground. */
	static final String[] INDOORS = { "sfx/music/cabin", "sfx/music/sandhouse", "sfx/music/cave" };

	/** One sound file: how many frames, how much louder it is played (the files are quiet, as Hafen mixes many at once), and its bytes. */
	public static class Ogg extends Resource.Layer {
		public final int frames;
		public final float gain;
		public final byte[] data;

		public Ogg(Resource res, byte[] buf) {
			res.super();
			java.nio.ByteBuffer b = java.nio.ByteBuffer.wrap(buf).order(java.nio.ByteOrder.LITTLE_ENDIAN);
			frames = b.getInt(0);
			gain = b.getFloat(4);
			data = new byte[buf.length - 8];
			System.arraycopy(buf, 8, data, 0, data.length);
		}

		public void init() {
		}
	}

	static {
		Resource.addltype("ogg", Ogg.class);
	}

	/** The volumes wanted now (0 to 1), set each frame (tick), followed smoothly by the mixer. */
	static volatile double bedWant = 0, songWant = 0;
	static volatile boolean songsAllowed = false;
	static volatile List<Ogg> bed = null, accents = null, beach = null, sea = null, rain = null, cave = null, night = null;
	/** How loud the rain should be (0 none); how much it rains (Rain.level). */
	static volatile double rainWant = 0, rainLevel = 0;
	private static Resource rainRes = null, caveRes = null, nightRes = null;
	/** How much of each place's sound is wanted (0 to 1, together 1): set by tick, every half second. */
	static volatile double landW = 1, beachW = 0, seaW = 0, caveW = 0;
	/** How much it is night (0 day, 1 night), from the game's clock: set by tick. */
	static volatile double nightW = 0;
	private static long nextLook = 0;
	static volatile List<List<Ogg>> songs = null;
	/** The titles of the songs loaded, in the same order as songs. */
	static volatile List<String> titles = new ArrayList<String>();
	private static Mix mix = null;
	private static final List<Resource> loading = new ArrayList<Resource>();
	private static boolean asked = false;

	/** Each frame (HavenPanel): what should play, from where the player is and the options. */
	public static void tick(UI ui) {
		boolean ingame = (ui != null) && (ui.sess != null) && (ui.mapview != null);
		String sm = Account.serverMusic();
		boolean indoors = false;
		if (sm != null)
			for (String n : INDOORS)
				if (n.equals(sm)) indoors = true;
		boolean outdoors = ingame && !indoors;
		boolean below = ingame && CAVE_TUNE.equals(sm);		// (in a cave or a mine: the server's tune for it)
		bedWant = ((outdoors || below) && Config.outdoorAmbience) ? Config.ambVol / 100.0 : 0;
		rainLevel = outdoors ? Rain.level : 0;
		rainWant = (outdoors && Config.outdoorAmbience) ? Rain.level * Config.ambVol / 100.0 : 0;
		songsAllowed = outdoors && Config.outdoorMusic && Config.isMusicOn && (sm == null);
		songWant = songsAllowed ? Config.musicVol / 100.0 : 0;
		if (!outdoors && !below && (mix == null))
			return;
		if (below) { landW = 0; beachW = 0; seaW = 0; caveW = 1; }
		else caveW = 0;
		if (ingame && ui.sess.glob != null && ui.sess.glob.ast != null)
			nightW = nightness(ui.sess.glob.ast.dt * 24);
		long now = System.currentTimeMillis();
		if (outdoors && now >= nextLook) {
			nextLook = now + 500;
			where(ui);
		}
		load();
		if ((mix == null) && (bed != null)) {
			mix = new Mix();
			Audio.play(mix);
		}
	}

	/** Where the player is: land, beach or sea (landW, beachW, seaW). */
	private static void where(UI ui) {
		try {
			Gob me = ui.sess.glob.oc.getgob(ui.mapview.playergob);
			if (me == null) return;
			MCache map = ui.sess.glob.map;
			Coord tc = me.position().div(MCache.tileSize);
			int here = map.seaAt(tc);
			boolean afloat = (me.getattr(Following.class) != null);	// (in a boat: riding it)
			if (here == 2 || (here == 1 && afloat)) {
				landW = 0; beachW = 0; seaW = 1;
				return;
			}
			double best = 1e9;
			int r = (int) BEACH_FAR;
			for (int dy = -r; dy <= r; dy++)
				for (int dx = -r; dx <= r; dx++) {
					double d = Math.sqrt(dx * dx + dy * dy);
					if (d >= best || d > BEACH_FAR) continue;
					if (map.seaAt(tc.add(dx, dy)) != 0) best = d;
				}
			double b = (best <= BEACH_NEAR) ? 1 : (best >= BEACH_FAR) ? 0 : 1 - (best - BEACH_NEAR) / (BEACH_FAR - BEACH_NEAR);
			b = b * b * (3 - 2 * b);					// (smooth at both ends)
			landW = 1 - b; beachW = b; seaW = 0;
		} catch (Exception e) {
		}
	}

	/** How much it is night at this hour of the game's day (0 to 24): 0 by day, 1 by night, eased across dusk and dawn. */
	static double nightness(double h) {
		h = ((h % 24) + 24) % 24;
		double u;
		if (h >= DAWN_TO && h <= DUSK_FROM) return (0);
		if (h >= DUSK_TO || h <= DAWN_FROM) return (1);
		if (h > DUSK_FROM && h < DUSK_TO) u = (h - DUSK_FROM) / (DUSK_TO - DUSK_FROM);
		else u = 1 - (h - DAWN_FROM) / (DAWN_TO - DAWN_FROM);
		return (u * u * (3 - 2 * u));
	}

	/** The sound files, loaded once in the background, and handed to the mixer when ready. */
	private static void load() {
		if (rainRes == null) rainRes = Resource.load(RAIN);	// (on its own: the rest never waits for it)
		else if (rain == null && !rainRes.loading) rain = segs(rainRes);
		if (caveRes == null) caveRes = Resource.load(CAVE);	// (on its own too)
		else if (cave == null && !caveRes.loading) cave = segs(caveRes);
		if (nightRes == null) nightRes = Resource.load(NIGHT);	// (on its own too)
		else if (night == null && !nightRes.loading) night = segs(nightRes);
		if (!asked) {
			asked = true;
			loading.add(Resource.load(BED));
			loading.add(Resource.load(ACCENT));
			loading.add(Resource.load(BEACH));
			loading.add(Resource.load(SEA));
			for (String s : SONGS)
				loading.add(Resource.load(s));
		}
		if (bed != null)
			return;
		for (Resource r : loading)
			if (r.loading)
				return;
		List<List<Ogg>> s = new ArrayList<List<Ogg>>();
		List<String> t = new ArrayList<String>();
		for (int i = 4; i < loading.size(); i++) {
			List<Ogg> l = segs(loading.get(i));
			if (!l.isEmpty()) { s.add(l); t.add((i - 4 < SONG_TITLES.length) ? SONG_TITLES[i - 4] : null); }
		}
		titles = t;
		songs = s;
		beach = segs(loading.get(2));
		sea = segs(loading.get(3));
		accents = segs(loading.get(1));
		bed = segs(loading.get(0));
	}

	private static List<Ogg> segs(Resource r) {
		List<Ogg> l = new ArrayList<Ogg>();
		try {
			l.addAll(r.layers(Ogg.class));
		} catch (Exception e) {
		}
		return (l);
	}

	/** One segment as it plays: decoded a little at a time. */
	static final class Stream {
		final Ogg ogg;
		private VorbisDecoder dec;
		private final byte[] buf = new byte[4096];
		private int len = 0, at = 0;
		int played = 0;
		boolean done = false;

		Stream(Ogg ogg) {
			this.ogg = ogg;
			try {
				dec = new VorbisDecoder(new ByteArrayInputStream(ogg.data));
			} catch (Exception e) {
				done = true;
			}
		}

		/** The next frame into lr, or false at the end. */
		boolean next(double[] lr) {
			if (done)
				return (false);
			if (len - at < 4) {
				try {
					int keep = len - at;
					System.arraycopy(buf, at, buf, 0, keep);
					len = keep;
					at = 0;
					while (len < 4) {
						int n = dec.read(buf, len, buf.length - len);
						if (n < 0) { done = true; return (false); }
						len += n;
					}
				} catch (Exception e) {
					done = true;
					return (false);
				}
			}
			lr[0] = (short) ((buf[at] & 0xff) | (buf[at + 1] << 8)) * ogg.gain / 32768.0;
			lr[1] = (short) ((buf[at + 2] & 0xff) | (buf[at + 3] << 8)) * ogg.gain / 32768.0;
			at += 4;
			played++;
			return (true);
		}

		int left() {
			return (ogg.frames - played);
		}
	}

	/** Segments one after another, in a random order, each fading into the next. */
	static class Layer {
		final Random rnd = new Random();
		final int xfade;
		List<Ogg> pool;
		Stream cur, nxt;
		Ogg last;
		private final double[] a = new double[2], b = new double[2];

		Layer(int xfade) {
			this.xfade = xfade;
		}

		Ogg pick() {
			if (pool == null || pool.isEmpty())
				return (null);
			Ogg o;
			int tries = 0;
			do {
				o = pool.get(rnd.nextInt(pool.size()));
			} while (o == last && pool.size() > 1 && ++tries < 8);
			last = o;
			return (o);
		}

		/** Whether another segment should follow this one (a song: only so many). */
		boolean more() {
			return (true);
		}

		void get(double[] lr) {
			lr[0] = lr[1] = 0;
			if (cur == null) {
				if (!more()) return;
				Ogg o = pick();
				if (o == null) return;
				cur = new Stream(o);
			}
			if ((nxt == null) && (cur.left() <= xfade) && more()) {
				Ogg o = pick();
				if (o != null) nxt = new Stream(o);
			}
			boolean ca = cur.next(a);
			if (nxt != null) {
				boolean cb = nxt.next(b);
				double t = Math.min(1, nxt.played / (double) xfade);
				double ga = Math.cos(t * Math.PI / 2), gb = Math.sin(t * Math.PI / 2);   // (equal-power: no dip in the middle)
				lr[0] = (ca ? a[0] * ga : 0) + (cb ? b[0] * gb : 0);
				lr[1] = (ca ? a[1] * ga : 0) + (cb ? b[1] * gb : 0);
				if (!ca || t >= 1) {
					cur = nxt;
					nxt = null;
				}
				if (!cb) nxt = null;
			} else if (ca) {
				lr[0] = a[0];
				lr[1] = a[1];
			} else {
				cur = null;
			}
		}
	}

	/**
	 * A song now and then (the user, 2026-12-28): the whole piece, its phrases in their order (a, b, c
	 * ...), each fading into the next; then quiet for SONG_QUIET_MIN to SONG_QUIET_MAX seconds. The
	 * songs come in a random order, each once before any comes again.
	 */
	static final class Song extends Layer {
		int phrase = 0;
		long quiet;
		int fading = 0;
		private final List<Integer> order = new ArrayList<Integer>();
		private int lastSong = -1;

		Song() {
			super(SONG_XFADE);
			quiet = (long) RATE * (20 + rnd.nextInt(40));	// (the first one comes sooner)
		}

		boolean more() {
			return (pool != null && phrase < pool.size());
		}

		Ogg pick() {
			return (more() ? pool.get(phrase++) : null);
		}

		/** The next song: shuffled, each once in a round, never the same one twice running. */
		private int nextSong(int n) {
			if (order.isEmpty()) {
				for (int i = 0; i < n; i++) order.add(i);
				java.util.Collections.shuffle(order, rnd);
				if (order.size() > 1 && order.get(0) == lastSong) order.add(order.remove(0));
			}
			return (lastSong = order.remove(0));
		}

		void get(double[] lr) {
			if (skip) {
				skip = false;
				if (cur != null) fading = SKIP_FADE;		// (fades out, then the next)
				else quiet = Math.min(quiet, RATE / 2);	// (none playing: the next one now)
			}
			if (fading > 0 && --fading == 0) {			// (skipped: it has faded out)
				cur = null; nxt = null; pool = null; nowPlaying = null;
				quiet = RATE / 2;
			}
			if ((cur == null) && !more()) {
				lr[0] = lr[1] = 0;
				if (pool != null) {			// a song has just ended: the quiet after it
					pool = null;
					nowPlaying = null;
					quiet = (long) RATE * (SONG_QUIET_MIN + rnd.nextInt(SONG_QUIET_MAX - SONG_QUIET_MIN + 1));
				}
				quietLeft = quiet;
				if (quiet > 0) { quiet--; return; }
				List<List<Ogg>> s = songs;
				if (s == null || s.isEmpty() || !songsAllowed) { quiet = RATE; return; }   // (look again in a second)
				int i = nextSong(s.size());
				pool = s.get(i);
				nowPlaying = (i < titles.size()) ? titles.get(i) : null;
				phrase = 0;
			}
			super.get(lr);
			if (fading > 0) {
				double f = fading / (double) SKIP_FADE;
				lr[0] *= f; lr[1] *= f;
			}
		}
	}

	/** Now and then one of the accents, whole, a little to one side, then quiet a while. */
	static final class Accent extends Layer {
		long quiet;
		boolean playing = false;
		double pan = 0;

		Accent() {
			super(1);
			quiet = (long) RATE * (10 + rnd.nextInt(30));
		}

		boolean more() {
			return (false);				// (one at a time: no next one fading in)
		}

		void get(double[] lr) {
			if (cur == null) {
				lr[0] = lr[1] = 0;
				if (playing) {				// one has just ended
					playing = false;
					quiet = (long) RATE * (ACCENT_QUIET_MIN + rnd.nextInt(ACCENT_QUIET_MAX - ACCENT_QUIET_MIN + 1));
				}
				if (quiet > 0) { quiet--; return; }
				if (pool == null || pool.isEmpty()) { quiet = RATE; return; }
				Ogg o = pick();
				if (o == null) return;
				cur = new Stream(o);
				playing = true;
				pan = (rnd.nextDouble() * 2 - 1) * 0.5;	// (up to halfway to one side)
			}
			super.get(lr);
			double l = lr[0], r = lr[1];
			lr[0] = l * Math.min(1, 1 - pan);
			lr[1] = r * Math.min(1, 1 + pan);
		}
	}

	/** The mix: the bed, the accents and the song, each at its own volume, eased as the volumes change. */
	static final class Mix implements Audio.CS {
		final Layer w = new Layer(BED_XFADE), wb = new Layer(BED_XFADE), ws = new Layer(BED_XFADE), wr = new Layer(BED_XFADE), wc = new Layer(BED_XFADE), wn = new Layer(BED_XFADE);
		final Accent bi = new Accent();
		final Song song = new Song();
		double bed = 0, mus = 0, gl = 1, gb = 0, gs = 0, gc = 0, brk = 1, gr = 0, rl = 0, gn = 0;
		private final double[] t = new double[2];
		private int n = 0;
		private final double k = 1 - Math.exp(-1.0 / (EASE_S * RATE / 64));
		private final double kz = 1 - Math.exp(-1.0 / (ZONE_EASE * RATE / 64));
		private final double kb = 1 - Math.exp(-1.0 / (BREAK_FADE / 3 * RATE / 64));
		private final Random rnd = new Random();
		/** The breaks: playing or not, and frames left of it. */
		private boolean playing = true;
		private long left = (long) RATE * (PLAY_MIN + new Random().nextInt(PLAY_MAX - PLAY_MIN + 1));

		/** One place's bed, if it is heard at all. */
		private void add(Layer l, double g, double[] sm) {
			double duck = 1 - RAIN_DUCK * rl;
			if (g * bed * brk * duck <= 0.0005) return;
			l.get(t);
			sm[0] += t[0] * 0.8 * g * bed * brk * duck;
			sm[1] += t[1] * 0.8 * g * bed * brk * duck;
		}

		public boolean get(double[] sm) {
			if ((n++ & 63) == 0) {
				bed += (bedWant - bed) * k;
				mus += (songWant - mus) * k;
				gl += (landW - gl) * kz;
				gb += (beachW - gb) * kz;
				gs += (seaW - gs) * kz;
				gc += (caveW - gc) * kz;
				gn += (nightW - gn) * kz;
				brk += ((playing ? 1 : 0) - brk) * kb;
				gr += (rainWant - gr) * k;
				rl += (rainLevel - rl) * k;
				if (wr.pool == null) wr.pool = rain;
				if (wc.pool == null) wc.pool = cave;
				if (wn.pool == null) wn.pool = night;
				if (w.pool == null) w.pool = Ambience.bed;
				if (wb.pool == null) wb.pool = beach;
				if (ws.pool == null) ws.pool = sea;
				if (bi.pool == null) bi.pool = accents;
			}
			if (--left <= 0) {				// (a break begins, or ends)
				playing = !playing;
				left = (long) RATE * (playing ? PLAY_MIN + rnd.nextInt(PLAY_MAX - PLAY_MIN + 1) : BREAK_MIN + rnd.nextInt(BREAK_MAX - BREAK_MIN + 1));
			}
			sm[0] = sm[1] = 0;
			if (bed > 0.0005) {
				double dn = (wn.pool != null) ? gn : 0;	// (until the night's sounds have loaded, the day's go on)
				add(w, gl * (1 - dn), sm);			// the day's bed, by day
				if (wn.pool != null) add(wn, gl * dn, sm);	// the night's, by night (the user, 2026-12-31)
				add(wb, gb, sm);
				add(ws, gs * 1.3, sm);		// (the sea recording is quieter in its middle)
				if (wc.pool != null) add(wc, gc, sm);	// (below ground)
				if (gl * (1 - dn) > 0.02) {		// (the accents: birds and the like, on land, by day)
					bi.get(t);
					sm[0] += t[0] * 0.6 * bed * gl * (1 - dn) * (1 - RAIN_DUCK * rl);
					sm[1] += t[1] * 0.6 * bed * gl * (1 - dn) * (1 - RAIN_DUCK * rl);
				}
			}
			if (gr > 0.0005 && wr.pool != null) {	// the rain: through the breaks too
				wr.get(t);
				sm[0] += t[0] * 0.8 * gr;
				sm[1] += t[1] * 0.8 * gr;
			}
			if (mus > 0.0005 || song.cur != null) {
				song.get(t);
				sm[0] += t[0] * 0.8 * mus;
				sm[1] += t[1] * 0.8 * mus;
			} else {
				song.get(t);		// (the quiet between songs goes on counting)
			}
			return (true);
		}
	}
}
