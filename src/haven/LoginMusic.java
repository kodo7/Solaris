package haven;

import java.util.List;

/**
 * The login screen's song (the user, 2027-01-02), again and again while the account on the screen is
 * at its login screen. Its volume is the slider there (Config.loginMusicVol), apart from the Music
 * volume and the Music box of the options. One clip for all accounts, so it never plays twice at once.
 */
class LoginMusic {
	static final String SONG = "sfx/amb/login";
	private static final double RATE = 44100;
	/** From one sample to the next: fading in (0.05 s) and out (0.6 s), and following the slider (most of the way in 0.02 s). */
	private static final double IN = 1 / (0.05 * RATE), OUT = 1 / (0.6 * RATE), FOLLOW = 1 / (0.02 * RATE);
	private static final double SILENT = 0.0001;

	static {
		Resource.addltype("ogg", Ambience.Ogg.class);	// (Ambience does it too, but may not have been used yet)
	}

	private static Resource res = null;
	private static Clip clip = null;
	/** No such song, or not one that can be played: the login screen stays silent. */
	private static volatile boolean broken = false;
	private static volatile boolean wanted = false;

	/** Each frame (HavenPanel), also while the window is minimised: ui is what is on the screen. */
	static void tick(UI ui) {
		wanted = !broken && atLogin(ui);
		if (!wanted)
			return;
		if (res == null)
			res = Resource.load(SONG);
		if (res.loading || (clip != null && !clip.ended))
			return;
		List<Ambience.Ogg> l = Ambience.segs(res);
		if (l.isEmpty() || l.get(0).frames <= 0) {
			broken = true;
			System.err.println("No login screen music: " + SONG + " is missing or broken");
			return;
		}
		Audio.play(clip = new Clip(l.get(0)));
	}

	private static boolean atLogin(UI ui) {
		for (Widget w = ui.root.child; w != null; w = w.next)
			if (w instanceof LoginScreen)
				return (true);
		return (false);
	}

	/** The song as it plays: to its end and again from the start, until it is not wanted any more. */
	static final class Clip implements Audio.CS {
		private final Ambience.Ogg ogg;
		private Ambience.Stream cur = null;
		private double fade = 0, vol = 0;
		volatile boolean ended = false;

		Clip(Ambience.Ogg ogg) {
			this.ogg = ogg;
		}

		public boolean get(double[] sm) {
			fade = wanted ? Math.min(1, fade + IN) : fade - OUT;
			if (fade <= 0)
				return (end());
			vol += (Config.loginMusicVol / 100.0 - vol) * FOLLOW;
			sm[0] = sm[1] = 0;
			if (vol < SILENT)
				return (true);			// (at 0 % it waits where it is)
			if (cur == null || cur.left() <= 0)
				cur = new Ambience.Stream(ogg);
			if (!cur.next(sm)) {
				if (cur.played == 0) {
					broken = true;
					return (end());
				}
				cur = null;
			}
			sm[0] *= vol * fade;
			sm[1] *= vol * fade;
			return (true);
		}

		private boolean end() {
			ended = true;
			return (false);
		}
	}
}
