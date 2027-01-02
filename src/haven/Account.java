package haven;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import union.JSBot;

/**
 * One login of this client: its login screen, its session and everything that belongs to that character.
 * There can be several at a time. One is shown and gets the mouse and the keyboard, the others go on behind it.
 *
 * Every thread that works for an account (its connection, its bots, the pathfinder...) knows which one: here().
 * What used to be one static field for the whole client is kept once per account, with own().
 */
public class Account implements Runnable {
	private static final InheritableThreadLocal<Account> bound = new InheritableThreadLocal<Account>();
	private static final List<Account> all = new ArrayList<Account>();
	private static volatile Account shown = null;
	static final int DRAW_EVERY = 250;

	volatile UI ui;			// the newest one, already while it is being made
	volatile UI screen;		// the one to draw
	volatile Glob glob;
	public volatile boolean render = true;	// a bot can switch the drawing off
	volatile String charName = "";		// as chosen from the list, for the toolbars
	private volatile String title = null, user = null;
	private volatile Thread thread = null;
	private volatile boolean closing = false;
	private volatile AvaRender face = null;
	private final Map<Class<?>, Object> own = new ConcurrentHashMap<Class<?>, Object>();
	private String song = "";
	private int songver;
	private boolean songloop;
	private long drawn = 0, complained = 0;
	private volatile Coord home = null, left = null;	// our hearth fire, and where we were when we set out for it
	private volatile long travelled = 0;

	private Account() {
	}

	// ---- which one -----------------------------------------------------------------------

	/** The account this thread works for. A thread that works for none gets the one on the screen. */
	public static Account here() {
		Account a = bound.get();
		return a != null ? a : shown();
	}

	/** The account on the screen. */
	public static Account shown() {
		Account a = shown;
		return a != null ? a : first();
	}

	private static synchronized Account first() {
		if (shown == null) {
			Account a = new Account();
			all.add(a);
			shown = a;
		}
		return shown;
	}

	/** From now on this thread works for that account (or for none). Returns the one before. */
	public static Account bind(Account a) {
		Account was = bound.get();
		if (a == null) bound.remove();
		else bound.set(a);
		return was;
	}

	/** Does this thread work for an account that is not on the screen? */
	static boolean hidden() {
		return here() != shown();
	}

	public static synchronized List<Account> list() {
		return new ArrayList<Account>(all);
	}

	/** This account's own copy of what the class keeps. */
	public <T> T own(Class<T> c) {
		Object o = own.get(c);
		if (o == null) {
			synchronized (own) {
				o = own.get(c);
				if (o == null) {
					try {
						o = c.newInstance();
					} catch (InstantiationException e) {
						throw new RuntimeException(e);
					} catch (IllegalAccessException e) {
						throw new RuntimeException(e);
					}
					own.put(c, o);
				}
			}
		}
		return c.cast(o);
	}

	// ---- our hearth fire -----------------------------------------------------------------

	/** The game was told to bring us to our hearth fire. */
	void travels(Coord from) {
		left = from;
		travelled = System.currentTimeMillis();
	}

	/** Is this hearth fire ours? It has our name, or it is the one on which we came out when we travelled home. */
	public boolean isHome(String name, Coord at, Coord me) {
		if (name != null && charName.length() > 0 && charName.equalsIgnoreCase(name)) return true;
		Coord from = left;
		if (from != null && me != null && at.dist(me) <= 3 && me.dist(from) > 33 && System.currentTimeMillis() - travelled < 120000) {
			home = at;
			left = null;
		}
		Coord h = home;
		return h != null && at.dist(h) <= 1 && (name == null || charName.length() == 0);
	}

	// ---- opening, switching, closing -----------------------------------------------------

	void start() {
		thread = new HackThread(this, "Haven session");
		thread.start();
	}

	/** One more login screen. When there is one already, that is the one to use. */
	public static Account open() {
		Account a = null;
		synchronized (Account.class) {
			for (Account o : all) if (!o.playing()) a = o;
			if (a == null) all.add(a = new Account());
			else if (a.screen != null) {
				show(a);
				return a;
			}
		}
		if (a.thread == null) a.start();
		show(a);
		return a;
	}

	/** Puts this account on the screen. */
	public static void show(Account a) {
		Account old;
		synchronized (Account.class) {
			old = shown();
			if (old == a || !all.contains(a)) return;
			shown = a;
		}
		old.release();
		a.titled();
		a.playSong();
	}

	/** Nobody holds a key for this one any more. */
	private void release() {
		UI u = screen;
		if (u != null) u.modshift = u.modctrl = u.modmeta = u.modsuper = false;
		union.APXUtils.wPressed = union.APXUtils.aPressed = union.APXUtils.sPressed = union.APXUtils.dPressed = false;
	}

	/** Logs out and takes the account off the screen. The last one stays. */
	public void close() {
		Account next = null;
		synchronized (Account.class) {
			int i = all.indexOf(this);
			if (i < 0 || all.size() < 2) return;
			all.remove(i);
			if (shown == this) next = shown = all.get(Math.min(i, all.size() - 1));
			closing = true;
			Account.class.notifyAll();
		}
		Account was = bind(this);
		try {
			Errand.cancel();
			JSBot.StopAllScripts();
		} finally {
			bind(was);
		}
		Session s = session();
		if (s != null) s.close();
		if (thread != null) thread.interrupt();
		if (next != null) {
			release();
			next.titled();
			next.playSong();
		}
	}

	/** Waits until no account is left. */
	static void await() throws InterruptedException {
		synchronized (Account.class) {
			while (!all.isEmpty()) Account.class.wait();
		}
	}

	/** The client closes: gives each session the time to tell the server. */
	static void leave() {
		long until = System.currentTimeMillis() + 1500;
		try {
			for (Account a : list()) {
				Session s = a.session();
				if (s == null) continue;
				s.close();
				s.sworker.join(Math.max(1, until - System.currentTimeMillis()));
			}
		} catch (InterruptedException e) {
			// then at once
		}
	}

	/** Login screen, game, login screen... as long as this account is open. */
	public void run() {
		bind(this);
		String notice = null;
		try {
			while (!closing) {
				face = null;
				user = null;
				title(null);
				Bootstrap bill = new Bootstrap();
				bill.notice = notice;
				notice = null;
				if (Config.defserv != null) bill.setaddr(Config.defserv);
				if (Config.authuser != null && Config.authck != null) {
					bill.setinitcookie(Config.authuser, Config.authck);
					Config.authck = null;
				}
				Session sess = null;
				try {
					sess = bill.run(MainFrame.havenPanel);
					user = sess.username;
					new RemoteUI(sess).run(MainFrame.havenPanel.newui(sess));
				} catch (RuntimeException e) {			// the other accounts go on
					System.err.println("[" + this + "] stopped:");
					e.printStackTrace();
					notice = "Something went wrong, please log in again";
					Thread.sleep(500);
				} finally {
					if (sess == null) sess = bill.sess;
					if (sess != null && sess.alive()) sess.close();
				}
			}
		} catch (InterruptedException e) {
			// closed
		} finally {
			synchronized (Account.class) {
				all.remove(this);
				if (shown == this && !all.isEmpty()) shown = all.get(0);
				Account.class.notifyAll();
			}
		}
	}

	// ---- what it looks like --------------------------------------------------------------

	Session session() {
		UI u = screen;
		return u == null ? null : u.sess;
	}

	/** Is it past the login screen? */
	boolean playing() {
		return session() != null;
	}

	/** Is another account logged in with this name? */
	boolean taken(String username) {
		for (Account a : list()) if (a != this && username.equals(a.user)) return true;
		return false;
	}

	/** The name it logged in with, or nothing on the login screen. */
	String user() {
		String u = user;
		return u == null ? "" : u;
	}

	/** The character's name, or null. */
	public void title(String name) {
		title = name;
		if (this == shown) titled();
	}

	private void titled() {
		if (MainFrame.instance != null) MainFrame.instance.setTitle(title);
	}

	String label() {
		if (!playing()) return "Login";
		if (title != null) return title;
		return user == null ? "" : user;
	}

	public String toString() {
		return "Session " + label();
	}

	/** The character's picture. The last one, while the character itself is not there (on the way to somewhere). */
	Tex face() {
		UI u = screen;
		if (u == null || u.sess == null || u.sess.glob == null) return null;
		MapView mv = u.mainview;
		Gob me = mv == null ? null : u.sess.glob.oc.getgob(mv.playergob);
		Avatar ava = me == null ? null : me.getattr(Avatar.class);
		if (ava != null && ava.rend != null) face = ava.rend;
		return face;
	}

	// ---- the others go on ----------------------------------------------------------------

	/** What the game's own thread does for the account on the screen, for all the others. */
	static void tickOthers(long dt) {
		for (Account a : list()) if (a != shown()) a.tick(dt);
	}

	private void tick(long dt) {
		UI u = screen;
		if (u == null) return;
		Account was = bind(this);
		try {
			synchronized (u) {
				if (u.sess != null) u.sess.glob.oc.ctick();
				u.update(dt);
			}
		} catch (RuntimeException e) {
			complain(e);
		} finally {
			bind(was);
		}
	}

	/** Much of the interface only finds out things while it is drawn, and bots need them. So it is drawn, and then
	 *  the account on the screen over it. (Without the world: that is what takes long, see MapView.) */
	static void drawOthers(GOut g) {
		long now = System.currentTimeMillis();
		for (Account a : list()) {
			if (a == shown() || now - a.drawn < DRAW_EVERY) continue;
			a.drawn = now;
			a.draw(g);
			return;						// one at a time, so that nobody notices
		}
	}

	private void draw(GOut g) {
		UI u = screen;
		if (u == null || u.sess == null) return;
		Account was = bind(this);
		try {
			synchronized (u) {
				u.draw(g);
			}
		} catch (RuntimeException e) {
			complain(e);
		} finally {
			g.chcolor();
			bind(was);
		}
	}

	private void complain(RuntimeException e) {
		long now = System.currentTimeMillis();
		if (now - complained < 60000) return;
		complained = now;
		System.err.println("[" + this + "] in the background:");
		e.printStackTrace();
	}

	// ---- music: only that of the account on the screen -------------------------------------

	void music(String name, int ver, boolean loop) {
		synchronized (this) {
			song = name;
			songver = ver;
			songloop = loop;
		}
		if (this == shown) startSong();
	}

	/** The server's tune for where the character on the screen is (house, cellar, cave ...), or null. */
	static String serverMusic() {
		Account a = shown();
		synchronized (a) {
			return (a.song == null || a.song.equals("")) ? null : a.song;
		}
	}

	private void playSong() {
		String now = Session.nowPlaying;
		if (!song.equals(now == null ? "" : now)) startSong();
	}

	private synchronized void startSong() {
		if (!Music.enabled) return;
		if (song.equals("")) {
			Music.play((Resource) null, false);
			Session.nowPlaying = null;
		} else if (Config.musicWanted(song)) {
			Music.play(Resource.load(song, songver), songloop);
			Session.nowPlaying = song;
		} else if (Session.nowPlaying != null) {
			Music.play((Resource) null, false);		// the one of the account before
			Session.nowPlaying = null;
		}
	}
}
