package haven;

import java.awt.event.KeyEvent;
import java.util.Properties;

/**
 * The toolbars' pages and keys, kept apart from the window so they can be tested
 * (tests/haven/ToolbarTest.java). Each of the four toolbars has PAGES pages of its own, which no
 * other toolbar shares (the user, 2026-12-05: 14 each):
 *   the 1-0 bar      pages  0-13
 *   the F-key bar    pages 14-27
 *   the numpad bar   pages 28-41
 *   the Q-P bar      pages 42-55
 * A page's slots are saved in data/belts/<character>.conf as belt_<page>_<slot>, with
 * pages=<PAGES> to say which numbering the file uses.
 */
public final class BeltPages {
	private BeltPages() { }

	/** Pages each toolbar has (the user, 2026-12-05). */
	public static final int PAGES = 14;
	/** The toolbars, in order: 1-0, F-keys, numpad, Q-P. */
	public static final int BARS = 4;
	/** Pages in all. */
	public static final int TOTAL = BARS * PAGES;

	/** A toolbar's first page (bar 0-3). */
	public static int base(int bar) { return bar * PAGES; }

	/** The page after this one on the same toolbar (the + button): after its last, its first again. */
	public static int next(int base, int page) { return base + ((page - base) % PAGES + PAGES + 1) % PAGES; }

	/** The page before this one on the same toolbar (the - button): before its first, its last. */
	public static int prev(int base, int page) { return base + ((page - base) % PAGES + PAGES - 1) % PAGES; }

	/** The number shown on the toolbar for this page: 1 to PAGES. */
	public static int shown(int base, int page) { return ((page - base) % PAGES + PAGES) % PAGES + 1; }

	/** Page n (1 to PAGES) of a toolbar (Alt+1-5, Ctrl+1-5). */
	public static int pick(int base, int n) { return base + n - 1; }

	/**
	 * The slot (0 to slots-1, as the toolbar holds them) a key presses on a toolbar whose first
	 * key is barKey, or -1 if that key is not one of its keys.
	 *   1-0 bar   1 2 ... 9 0  (0 is the last slot)
	 *   F bar     F1 ... F12
	 *   numpad    N0 ... N9
	 *   Q-P bar   Q W E R T Y U I O P
	 */
	public static int slotForKey(int barKey, int code, int slots) {
		int slot;
		if (barKey == KeyEvent.VK_Q) {
			slot = qwerty(code);
		} else {
			slot = code - barKey;
			if (barKey == KeyEvent.VK_0 && slot >= 0 && slot <= 9)
				slot = (slot == 0) ? 9 : slot - 1;
		}
		return (slot >= 0 && slot < slots) ? slot : -1;
	}

	private static final int[] QWERTY = { KeyEvent.VK_Q, KeyEvent.VK_W, KeyEvent.VK_E, KeyEvent.VK_R, KeyEvent.VK_T,
		KeyEvent.VK_Y, KeyEvent.VK_U, KeyEvent.VK_I, KeyEvent.VK_O, KeyEvent.VK_P };

	/** Q=0, W=1 ... P=9, else -1. */
	public static int qwerty(int code) {
		for (int i = 0; i < QWERTY.length; i++)
			if (QWERTY[i] == code)
				return i;
		return -1;
	}

	/* The numbering before each toolbar had its own pages (the 1-0 bar on the odd pages 1, 3 ... 13,
	 * the F-key bar on the even ones, the numpad bar from 10, the Q-P bar from 14): { old page, bar,
	 * its page on that bar }. Pages two bars shared go to the bar that started on them. */
	private static final int[][] OLD_PAGES = { { 1, 0, 0 }, { 3, 0, 1 }, { 5, 0, 2 }, { 7, 0, 3 }, { 9, 0, 4 }, { 11, 0, 5 },
		{ 13, 0, 6 }, { 0, 0, 7 }, { 2, 1, 0 }, { 4, 1, 1 }, { 6, 1, 2 }, { 8, 1, 3 }, { 12, 1, 4 }, { 10, 2, 0 }, { 14, 3, 0 } };

	/**
	 * Brings a belts file up to this numbering, once: one made with 13 pages a toolbar (2026-12-04),
	 * or one from before toolbars had their own pages (no pages= line). True if it changed
	 * (it is then to be saved).
	 */
	public static boolean migrate(Properties p) {
		String was = p.getProperty("pages");
		if (String.valueOf(PAGES).equals(was))
			return false;
		Properties moved = new Properties();
		int oldPages = 0;
		try { if (was != null) oldPages = Integer.parseInt(was.trim()); } catch (NumberFormatException e) { }
		for (String k : p.stringPropertyNames()) {
			String[] parts = k.split("_");
			if (parts.length != 3 || !parts[0].equals("belt"))
				continue;
			int old;
			try { old = Integer.parseInt(parts[1]); } catch (NumberFormatException e) { continue; }
			int now = -1;
			if (oldPages > 0) {						// (each bar had oldPages of its own: same bar, same page)
				int bar = old / oldPages, page = old % oldPages;
				if (bar < BARS && page < PAGES)
					now = base(bar) + page;
			} else {
				for (int[] m : OLD_PAGES)
					if (m[0] == old) { now = base(m[1]) + m[2]; break; }
			}
			if (now >= 0)
				moved.setProperty("belt_" + now + "_" + parts[2], p.getProperty(k));
		}
		p.clear();
		p.putAll(moved);
		p.setProperty("pages", String.valueOf(PAGES));
		return true;
	}
}
