package haven;

/**
 * The setting by which Ctrl + right click takes the first option of the menu it opens. The menu comes later, for a
 * thing in the world only once the character is there, so the click is remembered until it does or none can come
 * any more. Ctrl Lift and the pathfinder lift with the same click, so only one side can be on.
 */
class FirstOption {
	private static final int WAIT = 2000;		// ms without a menu and not on the way to one: none comes
	private final UI ui;
	private boolean wanted = false, world;
	private long last;

	FirstOption(UI ui) {
		this.ui = ui;
	}

	/**
	 * A right click that may open a menu, on an item or on a thing in the world. Returns whether that menu's
	 * first option will be taken.
	 */
	boolean click(boolean world) {
		this.world = world;
		last = System.currentTimeMillis();
		// with something lifted, a right click in the world puts it down
		wanted = Config.ctrlFirstOption && ui.modflags() == 2 && !(world && ui.m_util.checkPlayerCarry());
		return wanted;
	}

	void forget() {
		wanted = false;
	}

	/** Called all the time by the game's own thread. */
	void tick() {
		if (wanted && world && recent() && onTheWay()) last = System.currentTimeMillis();
	}

	/** A menu has come: take its first option? Only for the first menu after the click. */
	boolean take() {
		boolean ret = wanted && recent();
		wanted = false;
		return ret;
	}

	private boolean recent() {
		return System.currentTimeMillis() - last < WAIT;
	}

	private boolean onTheWay() {
		if (Errand.current() instanceof MapUse) return true;	// a click on the minimap, it finds its own way
		MapView mv = ui.mainview;
		return mv != null && Errand.moving(mv.glob.oc.getgob(mv.playergob));
	}

	/** Switches the setting. Returns what that switched off, or null. */
	static String set(boolean on) {
		Config.ctrlFirstOption = on;
		if (!on || !(Config.enableLiftClick || Config.pathfinder)) return null;
		String off = !Config.pathfinder ? "Ctrl Lift" : !Config.enableLiftClick ? "the pathfinder" : "Ctrl Lift and the pathfinder";
		Config.enableLiftClick = Config.pathfinder = false;
		return off;
	}

	/** Ctrl Lift or the pathfinder was switched on. Returns whether that switched the setting off. */
	static boolean off() {
		boolean was = Config.ctrlFirstOption;
		Config.ctrlFirstOption = false;
		return was;
	}
}
