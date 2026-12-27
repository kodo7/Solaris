package haven;

import java.awt.event.KeyEvent;
import java.util.Properties;

public final class BeltPages {
	private BeltPages() { }

	public static final int PAGES = 14;
	public static final int BARS = 4;
	public static final int TOTAL = BARS * PAGES;

	public static int base(int bar) { return bar * PAGES; }

	public static int next(int base, int page) { return base + ((page - base) % PAGES + PAGES + 1) % PAGES; }

	public static int prev(int base, int page) { return base + ((page - base) % PAGES + PAGES - 1) % PAGES; }

	public static int shown(int base, int page) { return ((page - base) % PAGES + PAGES) % PAGES + 1; }

	public static int pick(int base, int n) { return base + n - 1; }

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

	public static int qwerty(int code) {
		for (int i = 0; i < QWERTY.length; i++)
			if (QWERTY[i] == code)
				return i;
		return -1;
	}

	private static final int[][] OLD_PAGES = { { 1, 0, 0 }, { 3, 0, 1 }, { 5, 0, 2 }, { 7, 0, 3 }, { 9, 0, 4 }, { 11, 0, 5 },
		{ 13, 0, 6 }, { 0, 0, 7 }, { 2, 1, 0 }, { 4, 1, 1 }, { 6, 1, 2 }, { 8, 1, 3 }, { 12, 1, 4 }, { 10, 2, 0 }, { 14, 3, 0 } };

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
			if (oldPages > 0) {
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
