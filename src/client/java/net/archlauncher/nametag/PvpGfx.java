package net.archlauncher.nametag;

import java.lang.reflect.Method;

/** Drawing on the HUD through whatever the graphics object offers in this Minecraft version (looked up once, by name and shape). */
final class PvpGfx {
	private static Class<?> seenFor;
	private static Method text, fill, item, decorations;
	private static boolean textWantsComponent;
	private static Method literal;

	private PvpGfx() {}

	private static boolean isInt(Class<?> c) { return c == int.class; }

	private static void resolve(Object g, Object font) {
		if (seenFor == g.getClass()) return;
		seenFor = g.getClass();
		text = fill = item = decorations = null;
		for (Method m : g.getClass().getMethods()) {
			Class<?>[] p = m.getParameterTypes();
			String n = m.getName();
			if (n.equals("text") && p.length == 6 && p[0].isInstance(font) && isInt(p[2]) && isInt(p[3]) && isInt(p[4]) && p[5] == boolean.class) {
				if (p[1].isAssignableFrom(String.class)) { text = m; textWantsComponent = false; }
				else if (text == null && p[1].getSimpleName().equals("Component")) { text = m; textWantsComponent = true; }
			} else if (n.equals("fill") && p.length == 5 && isInt(p[0]) && isInt(p[1]) && isInt(p[2]) && isInt(p[3]) && isInt(p[4])) {
				fill = m;
			} else if (n.equals("item") && p.length == 3 && p[0].getSimpleName().equals("ItemStack") && isInt(p[1]) && isInt(p[2])) {
				item = m;
			} else if (n.equals("itemDecorations") && p.length == 4 && p[1].getSimpleName().equals("ItemStack") && isInt(p[2]) && isInt(p[3])) {
				decorations = m;
			}
		}
		if (textWantsComponent && literal == null) {
			Class<?> comp = PvpRefl.cls("net.minecraft.network.chat.Component");
			if (comp != null) {
				try { literal = comp.getMethod("literal", String.class); } catch (Throwable ignored) { literal = null; }
			}
		}
	}

	/** True when this version can draw text and boxes (items are a bonus). */
	static boolean ready(Object g, Object font) {
		resolve(g, font);
		return text != null && fill != null && (!textWantsComponent || literal != null);
	}

	static void text(Object g, Object font, String s, int x, int y, int argb, boolean shadow) throws Exception {
		Object arg = textWantsComponent ? literal.invoke(null, s) : s;
		text.invoke(g, font, arg, x, y, argb, shadow);
	}

	static void fill(Object g, int x1, int y1, int x2, int y2, int argb) throws Exception {
		fill.invoke(g, x1, y1, x2, y2, argb);
	}

	/** A blue-edged dark panel in the Arch style. */
	static void box(Object g, int x, int y, int w, int h, int bg, int edge) throws Exception {
		fill(g, x, y, x + w, y + h, edge);
		fill(g, x + 1, y + 1, x + w - 1, y + h - 1, bg);
	}

	/** Draws an item icon; false if this version has no such call. */
	static boolean item(Object g, Object stack, int x, int y) {
		if (item == null) return false;
		try { item.invoke(g, stack, x, y); return true; } catch (Throwable t) { item = null; return false; }
	}

	static void decorations(Object g, Object font, Object stack, int x, int y) {
		if (decorations == null) return;
		try { decorations.invoke(g, font, stack, x, y); } catch (Throwable t) { decorations = null; }
	}
}
