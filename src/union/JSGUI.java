package union;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;

import union.jsbot.JSGUI_Button;
import union.jsbot.JSGUI_CheckBox;
import union.jsbot.JSGUI_Label;
import union.jsbot.JSGUI_TextEntry;
import union.jsbot.JSGUI_Window;

import haven.*;

/** Windows and buttons a script makes (jGUIWindow ...). They are built and taken away under the UI lock, as the server's windows are: a script runs on its own thread, and the screen must not draw one half made (the user, 2026-12-07). */
public class JSGUI {
	private static final Map<Integer, Widget> local_widgets = Collections.synchronizedMap(new TreeMap<Integer, Widget>());
	private static final AtomicInteger last_index = new AtomicInteger();	// bots of several accounts count here at the same time
	
	public static abstract class JSGUI_Widget {
		protected int wdgid;
		
		public JSGUI_Widget(int id) {
			wdgid = id;
		}
		
		protected Widget wdg() {
			Object wdg = local_widgets.get(wdgid);
			if (wdg instanceof Widget) {
				return (Widget) wdg;
			} else
				return null;
		}
		
		public boolean isActual() {
			return wdg() != null;
		}
		
		public void destroy() {
			synchronized (UI.getInstance()) { wdg().destroyAll(); }
			local_widgets.remove(wdgid);
		}
	}
	
	public static JSGUI_Window createWindow(Coord pos, Coord size, String caption) {
		int local_index = last_index.incrementAndGet();
		Window wnd;
		synchronized (UI.getInstance()) { wnd = new Window(pos, size, UI.getInstance().root, caption); }
		local_widgets.put(local_index, wnd);
		return new JSGUI_Window(local_index);	
	}
	
	public static JSGUI_Button createButton(JSGUI_Widget parent, Coord pos, int width, String text) {
		int local_index = last_index.incrementAndGet();
		Button btn;
		synchronized (UI.getInstance()) { btn = new Button(pos, width, parent.wdg(), text); }
		local_widgets.put(local_index, btn);
		return new JSGUI_Button(local_index);	
	}
	
	public static JSGUI_Label createLabel(JSGUI_Widget parent, Coord pos, String text) {
		int local_index = last_index.incrementAndGet();
		Label lbl;
		synchronized (UI.getInstance()) { lbl = new Label(pos, parent.wdg(), text); }
		local_widgets.put(local_index, lbl);
		return new JSGUI_Label(local_index);	
	}
	
	public static JSGUI_TextEntry createEntry(JSGUI_Widget parent, Coord pos, Coord size, String deftext) {
		int local_index = last_index.incrementAndGet();
		TextEntry entry;
		synchronized (UI.getInstance()) { entry = new TextEntry(pos, size, parent.wdg(), deftext); }
		local_widgets.put(local_index, entry);
		return new JSGUI_TextEntry(local_index);
	}
	
	public static JSGUI_CheckBox createBox(JSGUI_Widget parent, Coord pos, String text) {
		int local_index = last_index.incrementAndGet();
		CheckBox cbox;
		synchronized (UI.getInstance()) { cbox = new CheckBox(pos, parent.wdg(), text); }
		local_widgets.put(local_index, cbox);
		return new JSGUI_CheckBox(local_index);
	}
	
	public static JSGUI_Widget unWrapGUI_Widget(Object obj) {
		if (obj instanceof org.mozilla.javascript.Wrapper) {
			Object temp = ((org.mozilla.javascript.Wrapper)obj).unwrap();
			if (temp instanceof JSGUI_Widget)
				return (JSGUI_Widget) temp;
		}
		return null;
	}
}
