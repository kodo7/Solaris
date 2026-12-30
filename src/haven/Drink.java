package haven;

import java.awt.event.KeyEvent;

/** The Drink key: the server drinks from the first water in the inventory. */
public class Drink {
	public static void drink(UI ui) {
		if (ui.slenhud != null) ui.slenhud.wdgmsg("drink");
	}

	/** The key left of 1, whatever the keyboard layout calls it. */
	static boolean isKey(KeyEvent ev) {
		if (ev.isControlDown() || ev.isAltDown() || Config.profile) return false;
		int code = ev.getKeyCode();
		return code == KeyEvent.VK_BACK_QUOTE || code == KeyEvent.VK_DEAD_GRAVE || code == KeyEvent.VK_DEAD_TILDE
			|| "`~\u00a7\u00bd".indexOf(ev.getKeyChar()) >= 0;
	}
}
