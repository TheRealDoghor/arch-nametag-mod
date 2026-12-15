package net.archlauncher.nametag;

import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * Press H in game to show or hide entity hitboxes (the same thing F3+B does). Display only: nothing about hitboxes is changed.
 * Everything that touches Minecraft internals is looked up by reflection, so if a Minecraft update renames something this
 * quietly turns itself off (and says so in the log) instead of stopping the game from starting.
 */
public final class ArchHitbox {
	private static final Logger LOG = LoggerFactory.getLogger("ArchHitbox");
	private static final int KEY = GLFW.GLFW_KEY_H;
	private static boolean wasDown;
	private static boolean broken;

	private ArchHitbox() {}

	/** Called every client tick with the Minecraft instance. */
	public static void tick(Object mc) {
		if (broken || mc == null) return;
		try {
			long window = windowHandle(mc);
			boolean down = window != 0L && GLFW.glfwGetKey(window, KEY) == GLFW.GLFW_PRESS;
			if (down && !wasDown && !screenOpen(mc)) toggle(mc);
			wasDown = down;
		} catch (Throwable t) {
			broken = true;
			LOG.warn("Arch hitbox key is off on this Minecraft version ({}). F3+B still works.", t.toString());
		}
	}

	private static long windowHandle(Object mc) throws Exception {
		Object window = null;
		for (Method m : mc.getClass().getMethods()) {
			if (m.getParameterCount() == 0 && m.getName().equals("getWindow")) { window = m.invoke(mc); break; }
		}
		if (window == null) throw new IllegalStateException("no window");
		Method best = null;
		for (Method m : window.getClass().getMethods()) {
			if (m.getParameterCount() != 0 || m.getReturnType() != long.class || Modifier.isStatic(m.getModifiers())) continue;
			if (m.getName().equals("handle") || m.getName().equals("getWindow") || m.getName().equals("getHandle")) { best = m; break; }
			if (best == null) best = m;
		}
		if (best == null) throw new IllegalStateException("no window handle");
		return (long) best.invoke(window);
	}

	/** True while any menu, chat box or inventory is open, so typing an H never toggles anything. */
	private static boolean screenOpen(Object mc) throws Exception {
		Field f = null;
		for (Class<?> c = mc.getClass(); c != null && f == null; c = c.getSuperclass()) {
			for (Field x : c.getDeclaredFields()) {
				if (x.getName().equals("screen") && !Modifier.isStatic(x.getModifiers())) { f = x; break; }
			}
		}
		if (f == null) throw new IllegalStateException("no screen field");
		f.setAccessible(true);
		return f.get(mc) != null;
	}

	private static void toggle(Object mc) throws Exception {
		Object list = null;
		for (Field x : mc.getClass().getDeclaredFields()) {
			if (x.getType().getSimpleName().equals("DebugScreenEntryList")) { x.setAccessible(true); list = x.get(mc); break; }
		}
		if (list == null) throw new IllegalStateException("no debug entry list");
		Object id = null;
		for (String cls : new String[] { "net.minecraft.client.gui.components.debug.DebugScreenEntries" }) {
			try { id = Class.forName(cls).getField("ENTITY_HITBOXES").get(null); } catch (ReflectiveOperationException ignored) { /* try next */ }
		}
		if (id == null) throw new IllegalStateException("no hitbox entry");
		for (Method m : list.getClass().getMethods()) {
			if (m.getParameterCount() == 1 && m.getParameterTypes()[0].isInstance(id) && m.getName().toLowerCase().contains("toggle")) {
				m.invoke(list, id);
				return;
			}
		}
		throw new IllegalStateException("no toggle method");
	}
}
