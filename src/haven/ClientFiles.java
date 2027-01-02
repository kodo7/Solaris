package haven;

import java.io.*;
import java.util.Properties;

/**
 * Where the client keeps its files (hnhserver, 2026-11-13):
 *
 *   settings.ini   the player's settings, in sections with a comment for each (SettingsFile)
 *   data/          what the client writes itself: windows.conf (where windows are),
 *                  belts/ (what is on the toolbars: Belts), timers.conf, logins.bin (saved logins),
 *                  login.conf (the last user name, a saved password and the login token)
 *   game data      fep.conf, curio.conf, smileys.conf and the default highlight colours live inside
 *                  game-res.jar (/data/...), so they cannot be broken by accident and come with each
 *                  new client
 *
 * Older clients kept these loose beside haven.jar. moveOld() moves them in on the first start of
 * this client (SettingsFile merges haven.conf and haven.ini), so nobody loses settings, toolbars or
 * saved logins. Nothing outside the client folder is read or written: no ~/.haven cache and no
 * Windows registry (the user, 2026-12-04). Old copies of files that
 * are now merged or inside game-res.jar are put in data/old rather than deleted.
 */
public final class ClientFiles {
	public static final File DATA = new File("data");
	public static final File SETTINGS = new File("settings.ini");

	private ClientFiles() {
	}

	/** A file in the data folder (made if missing). */
	public static File data(String name) {
		if (!DATA.isDirectory())
			DATA.mkdirs();
		return new File(DATA, name);
	}

	/** Where old files that were merged or moved into game-res.jar are set aside. */
	public static File old(String name) {
		File d = new File(DATA, "old");
		if (!d.isDirectory())
			d.mkdirs();
		return new File(d, name);
	}

	/** The buttons on the toolbars of all characters of an account. */
	static File accountBelts(String user) {
		return beltFile("account-" + plain(user));
	}

	/** The items on one character's toolbars. */
	static File itemBelts(String charName) {
		return beltFile("items-" + plain(charName));
	}

	/** All that was on one character's toolbars, from before the account had them (Belts). */
	static File belts(String charName) {
		return beltFile(beltName(charName));
	}

	private static File beltFile(String name) {
		File d = new File(DATA, "belts");
		if (!d.isDirectory())
			d.mkdirs();
		return new File(d, name + ".conf");
	}

	/** In small letters, and what is no plain letter or digit as its code, so that no two names share a file. */
	private static String plain(String name) {
		StringBuilder buf = new StringBuilder();
		for (char c : name.toLowerCase(java.util.Locale.ROOT).toCharArray()) {
			if (((c >= 'a') && (c <= 'z')) || ((c >= '0') && (c <= '9')))
				buf.append(c);
			else
				buf.append(String.format("_%04x", (int) c));
		}
		return buf.toString();
	}

	private static String beltName(String charName) {
		return charName.replaceAll("[^a-zA-Z()]", "_");
	}

	/** One of the game's data tables (fep.conf, curio.conf, smileys.conf, highlights.ini) from inside game-res.jar, or null. */
	public static InputStream gameData(String name) {
		return ClientFiles.class.getResourceAsStream("/data/" + name);
	}

	private static boolean moved = false;

	/** The first start of this client: the old loose files go where they belong now. */
	public static synchronized void moveOld() {
		if (moved)
			return;
		moved = true;
		move(new File("windows.conf"), data("windows.conf"));
		move(new File("timers.conf"), data("timers.conf"));
		move(new File("data.bin"), data("logins.bin"));
		File[] here = new File(".").listFiles();
		if (here != null) {
			for (File f : here) {
				String n = f.getName();
				if (f.isFile() && n.startsWith("belts_") && n.endsWith(".conf") && n.length() > 11) {
					String who = n.substring(6, n.length() - 5);
					File d = new File(DATA, "belts");
					d.mkdirs();
					move(f, new File(d, who + ".conf"));
				}
			}
		}
		for (String n : new String[] { "fep.conf", "curio.conf", "smileys.conf" }) // (inside game-res.jar now)
			if (new File(n).isFile())
				move(new File(n), old(n));
	}

	/** Moves a file, unless it is not there or something is already where it would go. */
	static void move(File from, File to) {
		if (!from.isFile() || to.exists())
			return;
		File dir = to.getAbsoluteFile().getParentFile();
		if (dir != null)
			dir.mkdirs();
		if (from.renameTo(to))
			return;
		try { // (another drive, or the rename refused: copy, then remove)
			copy(from, to);
			from.delete();
		} catch (IOException e) {
			System.out.println("[files] could not move " + from + " to " + to + ": " + e);
		}
	}

	private static void copy(File from, File to) throws IOException {
		InputStream in = new FileInputStream(from);
		try {
			OutputStream out = new FileOutputStream(to);
			try {
				byte[] buf = new byte[8192];
				int n;
				while ((n = in.read(buf)) > 0)
					out.write(buf, 0, n);
			} finally {
				out.close();
			}
		} finally {
			in.close();
		}
	}

	// ------------------------------------------------------------ the saved login (data/login.conf)

	/** The keys kept in data/login.conf instead of settings.ini. */
	public static boolean isLoginKey(String name) {
		return name.equals("username") || name.equals("password") || name.equals("savedtoken");
	}

	private static Properties login;

	/** data/login.conf: the last user name, a saved password and the login token. */
	public static synchronized Properties login() {
		if (login == null) {
			login = new Properties();
			File f = data("login.conf");
			if (f.isFile()) {
				try {
					InputStream in = new FileInputStream(f);
					try {
						login.load(in);
					} finally {
						in.close();
					}
				} catch (IOException e) {
					System.out.println("[files] " + e);
				}
			}
		}
		return login;
	}

	public static synchronized void saveLogin() {
		try {
			OutputStream out = new FileOutputStream(data("login.conf"));
			try {
				login().store(out, "The last login: user name, saved password and login token (written by the client)");
			} finally {
				out.close();
			}
		} catch (IOException e) {
			System.out.println("[files] " + e);
		}
	}
}
