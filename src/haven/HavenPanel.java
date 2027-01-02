/*
 *  This file is part of the Haven & Hearth game client.
 *  Copyright (C) 2009 Fredrik Tolf <fredrik@dolda2000.com>, and
 *                     Björn Johannessen <johannessen.bjorn@gmail.com>
 *
 *  Redistribution and/or modification of this file is subject to the
 *  terms of the GNU Lesser General Public License, version 3, as
 *  published by the Free Software Foundation.
 *
 *  This program is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  Other parts of this source tree adhere to other copying
 *  rights. Please see the file `COPYING' in the root directory of the
 *  source tree for details.
 *
 *  A copy the GNU Lesser General Public License is distributed along
 *  with the source tree of which this file is a part in the file
 *  `doc/LPGL-3'. If it is missing for any reason, please see the Free
 *  Software Foundation's website at <http://www.fsf.org/>, or write
 *  to the Free Software Foundation, Inc., 59 Temple Place, Suite 330,
 *  Boston, MA 02111-1307 USA
 */

package haven;

import java.awt.Cursor;
import java.awt.GraphicsConfiguration;
import java.awt.Toolkit;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionListener;
import java.awt.event.MouseWheelEvent;
import java.awt.event.MouseWheelListener;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.Queue;

import javax.media.opengl.GL;
import javax.media.opengl.GLAutoDrawable;
import javax.media.opengl.GLCanvas;
import javax.media.opengl.GLCapabilities;
import javax.media.opengl.GLEventListener;
import javax.media.opengl.GLException;

@SuppressWarnings("serial")
public class HavenPanel extends GLCanvas implements Runnable {
	UI ui;			// the one on the screen, of that account
	private Account account;
	boolean inited = false, rdr = false;
	int w, h;
	public long fps = 0;
	int dth = 0, dtm = 0;
	public static int texhit = 0, texmiss = 0;
	Queue<InputEvent> events = new LinkedList<InputEvent>();
	private String cursmode = "tex";
	private Resource lastcursor = null;
	public Coord mousepos = new Coord(0, 0);
	public Profile prof = new Profile(300);
	private Profile.Frame curf = null;
	private SyncFSM fsm = null;
	static volatile int focusLosses = 0;	// MapView forgets a held button when this goes up
	private static final GLCapabilities caps;
	static {
		caps = new GLCapabilities();
		caps.setDoubleBuffered(true);
		caps.setAlphaBits(8);
		caps.setRedBits(8);
		caps.setGreenBits(8);
		caps.setBlueBits(8);
	}

	public HavenPanel(int w, int h) {
		super(caps);
		setSize(this.w = w, this.h = h);
		initgl();
		if (Toolkit.getDefaultToolkit().getMaximumCursorColors() >= 256)
			cursmode = "awt";
		setCursor(Toolkit.getDefaultToolkit().createCustomCursor(
				TexI.mkbuf(new Coord(1, 1)), new java.awt.Point(), ""));
	}

	private void initgl() {
		final Thread caller = Thread.currentThread();
		addGLEventListener(new GLEventListener() {
			private boolean vsync;		// what the context was last told

			private void setvsync(GL gl) {
				vsync = Config.vsync;
				gl.setSwapInterval(vsync ? 1 : 0);
			}

			public void display(GLAutoDrawable d) {
				GL gl = d.getGL();
				if (vsync != Config.vsync)
					setvsync(gl);
				if (inited && rdr)
					redraw(gl);
				TexGL.disposeall(gl);
			}

			public void init(GLAutoDrawable d) {
				GL gl = d.getGL();
				if (caller.getThreadGroup() instanceof haven.error.ErrorHandler) {
					haven.error.ErrorHandler h = (haven.error.ErrorHandler) caller
							.getThreadGroup();
					h.lsetprop("gl.vendor", gl.glGetString(GL.GL_VENDOR));
					h.lsetprop("gl.version", gl.glGetString(GL.GL_VERSION));
					h.lsetprop("gl.renderer", gl.glGetString(GL.GL_RENDERER));
					h.lsetprop("gl.exts", Arrays.asList(gl.glGetString(
							GL.GL_EXTENSIONS).split(" ")));
					h.lsetprop("gl.caps", d.getChosenGLCapabilities()
							.toString());
				}
				gl.glColor3f(1, 1, 1);
				gl.glPointSize(4);
				setvsync(gl);
				gl.glEnable(GL.GL_BLEND);
				gl.glBlendFunc(GL.GL_SRC_ALPHA, GL.GL_ONE_MINUS_SRC_ALPHA);
				GOut.checkerr(gl);
			}

			public void reshape(GLAutoDrawable d, int x, int y, int w, int h) {
			}

			public void displayChanged(GLAutoDrawable d, boolean cp1,
					boolean cp2) {
			}
		});
	}

	public void init() {
		setFocusTraversalKeysEnabled(false);
		ui = newui(null);
		addFocusListener(new FocusAdapter() {
			public void focusLost(FocusEvent e) {
				focusLosses++;
			}
		});
		addKeyListener(new KeyAdapter() {
			public void keyTyped(KeyEvent e) {
				checkfs();
				synchronized (events) {
					events.add(e);
					events.notifyAll();
				}
			}

			public void keyPressed(KeyEvent e) {
				checkfs();
				synchronized (events) {
					events.add(e);
					events.notifyAll();
				}
			}

			public void keyReleased(KeyEvent e) {
				// or Windows goes to the window's menu, which takes the keyboard from the game
				if ((e.getKeyCode() == KeyEvent.VK_ALT) || (e.getKeyCode() == KeyEvent.VK_F10))
					e.consume();
				checkfs();
				synchronized (events) {
					events.add(e);
					events.notifyAll();
				}
			}
		});
		addMouseListener(new MouseAdapter() {
			public void mousePressed(MouseEvent e) {
				checkfs();
				synchronized (events) {
					events.add(e);
					events.notifyAll();
				}
			}

			public void mouseReleased(MouseEvent e) {
				checkfs();
				synchronized (events) {
					events.add(e);
					events.notifyAll();
				}
			}
		});
		addMouseMotionListener(new MouseMotionListener() {
			public void mouseDragged(MouseEvent e) {
				checkfs();
				synchronized (events) {
					events.add(e);
				}
			}

			public void mouseMoved(MouseEvent e) {
				checkfs();
				synchronized (events) {
					events.add(e);
				}
			}
		});
		addMouseWheelListener(new MouseWheelListener() {
			public void mouseWheelMoved(MouseWheelEvent e) {
				checkfs();
				synchronized (events) {
					events.add(e);
					events.notifyAll();
				}
			}
		});
		inited = true;
	}

	private class SyncFSM implements FSMan {
		private FSMan wrapped;
		private boolean tgt;

		private SyncFSM(FSMan wrapped) {
			this.wrapped = wrapped;
			tgt = wrapped.hasfs();
		}

		public void setfs() {
			tgt = true;
		}

		public void setwnd() {
			tgt = false;
		}

		public boolean hasfs() {
			return (tgt);
		}

		private void check() {
			synchronized (ui) {
				if (tgt && !wrapped.hasfs())
					wrapped.setfs();
				if (!tgt && wrapped.hasfs())
					wrapped.setwnd();
			}
		}
	}

	private void checkfs() {
		if (fsm != null) {
			fsm.check();
		}
	}

	public void setfsm(FSMan fsm) {
		this.fsm = new SyncFSM(fsm);
		ui.fsm = this.fsm;
	}

	/** A new screen for the account of this thread. */
	UI newui(Session sess) {
		UI ui = new UI(new Coord(w, h), sess);
		ui.root.gprof = prof;
		ui.fsm = this.fsm;
		ui.account.screen = ui;
		return (ui);
	}

	private static Cursor makeawtcurs(BufferedImage img, Coord hs) {
		java.awt.Dimension cd = Toolkit.getDefaultToolkit().getBestCursorSize(
				img.getWidth(), img.getHeight());
		BufferedImage buf = TexI.mkbuf(new Coord((int) cd.getWidth(), (int) cd
				.getHeight()));
		java.awt.Graphics g = buf.getGraphics();
		g.drawImage(img, 0, 0, null);
		g.dispose();
		return (Toolkit.getDefaultToolkit().createCustomCursor(buf,
				new java.awt.Point(hs.x, hs.y), ""));
	}

	long last_tick = 0;

	/** This can come on another thread than run(). */
	void redraw(GL gl) {
		Account was = Account.bind(account);
		try {
			redraw2(gl);
		} finally {
			Account.bind(was);
		}
	}

	private void redraw2(GL gl) {
		GOut g = new GOut(gl, getContext(), MainFrame.getInnerSize());
		long dt = System.currentTimeMillis() - last_tick;
		last_tick = System.currentTimeMillis();
		synchronized (ui) {
			ui.update(dt);
		}
		Ambience.tick(ui);			// (outdoor ambience and songs: the user, 2026-12-28)
		Account.tickOthers(dt);
		gl.glMatrixMode(GL.GL_PROJECTION);
		gl.glLoadIdentity();
		gl.glOrtho(0, getWidth(), getHeight(), 0, -1, 1);
		Account.drawOthers(g);
		gl.glMatrixMode(GL.GL_PROJECTION);
		gl.glLoadIdentity();
		gl.glOrtho(0, getWidth(), 0, getHeight(), -1, 1);
		TexRT.renderall(g);
		if (curf != null)
			curf.tick("texrt");

		gl.glMatrixMode(GL.GL_PROJECTION);
		gl.glLoadIdentity();
		gl.glOrtho(0, getWidth(), getHeight(), 0, -1, 1);
		gl.glClearColor(0, 0, 0, 1);
		gl.glClear(GL.GL_COLOR_BUFFER_BIT);
		if (curf != null)
			curf.tick("cls");
		synchronized (ui) {
			ui.draw(g);
		}
		if (curf != null)
			curf.tick("draw");

		if (Config.showDebug) {	// Ctrl+D (Loontick)
			g.atext("FPS: " + fps, new Coord(10, 545), 0, 1);
		}

		AccountBar.draw(g);
		ui.hoverItem = null;		// its tooltip() sets it
		Object tooltip = AccountBar.over(mousepos) ? AccountBar.tooltip(mousepos) : ui.root.tooltip(mousepos, true);
		Tex tt = null;
		if (tooltip != null) {
			if (tooltip instanceof Text) {
				tt = ((Text) tooltip).tex();
			} else if (tooltip instanceof Tex) {
				tt = (Tex) tooltip;
			} else if (tooltip instanceof String) {
				if (((String) tooltip).length() > 0)
					tt = (Text.render((String) tooltip)).tex();
			}
		}
		if (tt != null) {
			Coord sz = tt.sz();
			Coord pos = mousepos.add(sz.inv());
			if (pos.x < 0)
				pos.x = 0;
			if (pos.y < 0)
				pos.y = 0;
			if (Config.panelTheme) {		// a dark panel box with a gold border (the user, 2026-12-29)
				if (pos.x < 6) pos.x = 6;
				if (pos.y < 6) pos.y = 6;
				g.chcolor(0, 0, 0, 90);
				g.frect(pos.add(-3, -2), sz.add(12, 12));
				Window.themeBg(g, pos.add(-6, -6), sz.add(12, 12));	// (the theme's colour or texture)
				g.chcolor(ChatPanel.BORDER);
				g.rect(pos.add(-6, -6), sz.add(13, 13));
				g.chcolor();
			} else {
			g.chcolor(244, 247, 21, 192);
			g.rect(pos.add(-3, -3), sz.add(6, 6));
			g.chcolor(35, 35, 35, 192);
			g.frect(pos.add(-2, -2), sz.add(4, 4));
			g.chcolor();
			}
			g.image(tt, pos);
		}
		Resource curs = ui.root.getcurs(mousepos);
		if (!curs.loading) {
			if (cursmode == "awt") {
				if (curs != lastcursor) {
					try {
						setCursor(makeawtcurs(curs.layer(Resource.imgc).img,
								curs.layer(Resource.negc).cc));
						lastcursor = curs;
					} catch (Exception e) {
						cursmode = "tex";
					}
				}
			} else if (cursmode == "tex") {
				Coord dc = mousepos.add(curs.layer(Resource.negc).cc.inv());
				g.image(curs.layer(Resource.imgc), dc);
			}
		}
	}

	/** Does this mouse event belong to the portraits? */
	private boolean bar(MouseEvent me) {
		Coord c = new Coord(me.getX(), me.getY());
		if (me.getID() == MouseEvent.MOUSE_PRESSED)
			return AccountBar.mousedown(c, me.getButton());
		if (me.getID() == MouseEvent.MOUSE_RELEASED)
			return AccountBar.mouseup(c, me.getButton());
		if (me.getID() == MouseEvent.MOUSE_MOVED || me.getID() == MouseEvent.MOUSE_DRAGGED) {
			if (AccountBar.mousemove(c)) {
				mousepos = c;
				return true;
			}
		}
		return false;
	}

	void dispatch() {
		synchronized (events) {
			InputEvent e = null;
			while (account == Account.shown() && (e = events.poll()) != null) {	// the rest is for the other one
				if (e instanceof MouseEvent) {
					MouseEvent me = (MouseEvent) e;
					// another button goes to what it is over, not to a map that has the mouse
					if (me.getID() == MouseEvent.MOUSE_PRESSED && ui.mapview != null)
						ui.mapview.unhold();
					if (bar(me)) {
						// not for the session
					} else if (me.getID() == MouseEvent.MOUSE_PRESSED) {
						ui.mousedown(me, new Coord(me.getX(), me.getY()),
								me.getButton());
					} else if (me.getID() == MouseEvent.MOUSE_RELEASED) {
						ui.mouseup(me, new Coord(me.getX(), me.getY()),
								me.getButton());
					} else if (me.getID() == MouseEvent.MOUSE_MOVED
							|| me.getID() == MouseEvent.MOUSE_DRAGGED) {
						mousepos = new Coord(me.getX(), me.getY());
						ui.mousemove(me, mousepos);
					} else if (me instanceof MouseWheelEvent) {
						ui.mousewheel(me, new Coord(me.getX(), me.getY()),
								((MouseWheelEvent) me).getWheelRotation());
					}
				} else if (e instanceof KeyEvent) {
					KeyEvent ke = (KeyEvent) e;
					if (ke.getID() == KeyEvent.KEY_PRESSED) {
						ui.keydown(ke);
					} else if (ke.getID() == KeyEvent.KEY_RELEASED) {
						ui.keyup(ke);
					} else if (ke.getID() == KeyEvent.KEY_TYPED) {
						ui.type(ke);
					}
				}
				ui.lastevent = System.currentTimeMillis();
			}
		}
	}

	public void uglyjoglhack() throws InterruptedException {
		try {
			rdr = true;
			display();
		} catch (GLException e) {
			if (e.getCause() instanceof InterruptedException) {
				throw ((InterruptedException) e.getCause());
			} else {
				e.printStackTrace();
				throw (e);
			}
		} finally {
			rdr = false;
		}
	}

	/** Windows only times waits to about 16 ms, unless a thread is in a sleep of an odd length (nightdawg: steady frames). */
	private static void finetimer() {
		Thread t = new Thread("Timer resolution") {
			public void run() {
				try {
					Thread.sleep(Integer.MAX_VALUE);
				} catch (InterruptedException e) {
				}
			}
		};
		t.setDaemon(true);
		t.start();
	}

	public void run() {
		try {
			long now, fthen;
			long due = System.nanoTime();	// when the next frame should start (nightdawg's pacing)
			int frames = 0;
			fthen = System.currentTimeMillis();
			finetimer();
			while (true) {
				if (Config.profile)
					curf = prof.new Frame();
				Account next = Account.shown();
				if (next.screen != null || account == null) {	// a new one needs a moment until there is something to show
					account = next;
					if (next.screen != null) ui = next.screen;
				}
				Account.bind(account);
				synchronized (ui) {
					if (ui.sess != null)
						ui.sess.glob.oc.ctick();
					dispatch();
					LoginMusic.tick(ui);
				}
				if (curf != null)
					curf.tick("dsp");
				uglyjoglhack();
				if (curf != null)
					curf.tick("aux");
				frames++;
				int limit = background() ? Config.bgfps : Config.fps;
				if (limit > 0) {
					long period = 1000000000L / limit, time = System.nanoTime();
					// Counted from when this frame was due, so that late wake-ups even out. After a slow
					// frame, or one that input brought forward, it starts over.
					long left = Math.max(0, Math.min(due + period - time, period));
					due = time + left;
					long ms = (left + 500000) / 1000000;
					if (ms > 0) {
						synchronized (events) {
							events.wait(ms);
						}
					}
				}
				now = System.currentTimeMillis();
				if (curf != null)
					curf.tick("wait");
				if (now - fthen > 1000) {
					fps = Math.round(frames * 1000.0 / (now - fthen));
					frames = 0;
					dth = texhit;
					dtm = texmiss;
					texhit = texmiss = 0;
					fthen = now;
				}
				if (curf != null)
					curf.fin();
				if (Thread.interrupted())
					throw (new InterruptedException());
			}
		} catch (InterruptedException e) {
		}
	}

	/** True if the game's window is not the one in use (minimized, or another window focused): it draws slower then. */
	private boolean background() {
		java.awt.Window w = javax.swing.SwingUtilities.getWindowAncestor(this);
		if (w == null) return false;
		if (w instanceof java.awt.Frame && (((java.awt.Frame) w).getExtendedState() & java.awt.Frame.ICONIFIED) != 0) return true;
		return !w.isFocused();
	}

	public GraphicsConfiguration getconf() {
		return (getGraphicsConfiguration());
	}
}
