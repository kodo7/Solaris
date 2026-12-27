package haven;

import java.io.*;
import java.util.Properties;

public final class ClientFiles {
	public static final File DATA = new File("data");
	public static final File SETTINGS = new File("settings.ini");

	private ClientFiles() {
	}

	public static File data(String name) {
		if (!DATA.isDirectory())
			DATA.mkdirs();
		return new File(DATA, name);
	}

	public static File old(String name) {
		File d = new File(DATA, "old");
		if (!d.isDirectory())
			d.mkdirs();
		return new File(d, name);
	}

	public static File belts(String charName) {
		File d = new File(DATA, "belts");
		if (!d.isDirectory())
			d.mkdirs();
		return new File(d, beltName(charName) + ".conf");
	}

	private static String beltName(String charName) {
		return charName.replaceAll("[^a-zA-Z()]", "_");
	}

	public static InputStream gameData(String name) {
		return ClientFiles.class.getResourceAsStream("/data/" + name);
	}

	private static boolean moved = false;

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
		for (String n : new String[] { "fep.conf", "curio.conf", "smileys.conf" })
			if (new File(n).isFile())
				move(new File(n), old(n));
	}

	static void move(File from, File to) {
		if (!from.isFile() || to.exists())
			return;
		File dir = to.getAbsoluteFile().getParentFile();
		if (dir != null)
			dir.mkdirs();
		if (from.renameTo(to))
			return;
		try {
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

	public static boolean isLoginKey(String name) {
		return name.equals("username") || name.equals("password") || name.equals("savedtoken");
	}

	private static Properties login;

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
