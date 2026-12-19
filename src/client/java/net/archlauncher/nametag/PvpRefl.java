package net.archlauncher.nametag;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tiny reflection helpers for the Arch PvP features. Every Minecraft object is reached by name at run time, so a Minecraft
 * update that renames something turns the one affected feature off (with a line in the log) instead of breaking the game or the build.
 */
final class PvpRefl {
	private static final Map<String, Method[]> CACHE = new ConcurrentHashMap<>();

	private PvpRefl() {}

	/** A field (any visibility, any superclass) or null. */
	static Object field(Object o, String name) {
		if (o == null) return null;
		for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
			try {
				Field f = c.getDeclaredField(name);
				if (Modifier.isStatic(f.getModifiers())) continue;
				f.setAccessible(true);
				return f.get(o);
			} catch (NoSuchFieldException e) {
				// keep looking in the superclass
			} catch (Throwable t) {
				return null;
			}
		}
		return null;
	}

	static boolean setField(Object o, String name, Object value) {
		if (o == null) return false;
		for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
			try {
				Field f = c.getDeclaredField(name);
				f.setAccessible(true);
				f.set(o, value);
				return true;
			} catch (NoSuchFieldException e) {
				// keep looking
			} catch (Throwable t) {
				return false;
			}
		}
		return false;
	}

	private static Class<?> boxed(Class<?> c) {
		if (!c.isPrimitive()) return c;
		if (c == int.class) return Integer.class;
		if (c == long.class) return Long.class;
		if (c == float.class) return Float.class;
		if (c == double.class) return Double.class;
		if (c == boolean.class) return Boolean.class;
		if (c == short.class) return Short.class;
		if (c == byte.class) return Byte.class;
		if (c == char.class) return Character.class;
		return c;
	}

	private static Method[] methods(Class<?> cls, String name, int argc) {
		return CACHE.computeIfAbsent(cls.getName() + "#" + name + "/" + argc, k -> {
			java.util.List<Method> out = new java.util.ArrayList<>();
			for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
				for (Method m : c.getDeclaredMethods()) {
					if (m.getName().equals(name) && m.getParameterCount() == argc && !out.contains(m)) out.add(m);
				}
			}
			for (Method m : cls.getMethods()) {
				if (m.getName().equals(name) && m.getParameterCount() == argc && !out.contains(m)) out.add(m);
			}
			return out.toArray(new Method[0]);
		});
	}

	private static boolean fits(Method m, Object[] args) {
		Class<?>[] p = m.getParameterTypes();
		for (int i = 0; i < p.length; i++) {
			if (args[i] == null) { if (p[i].isPrimitive()) return false; continue; }
			if (!boxed(p[i]).isInstance(args[i])) return false;
		}
		return true;
	}

	/** Calls an instance method by name (first one whose parameters accept the arguments). Throws if there is none. */
	static Object call(Object o, String name, Object... args) throws Exception {
		if (o == null) throw new IllegalStateException("null." + name);
		for (Method m : methods(o.getClass(), name, args.length)) {
			if (Modifier.isStatic(m.getModifiers()) || !fits(m, args)) continue;
			m.setAccessible(true);
			return m.invoke(o, args);
		}
		throw new NoSuchMethodException(o.getClass().getSimpleName() + "." + name + "/" + args.length);
	}

	/** Same, but gives null instead of throwing. */
	static Object tryCall(Object o, String name, Object... args) {
		try { return call(o, name, args); } catch (Throwable t) { return null; }
	}

	static int intOf(Object v, int fallback) {
		return v instanceof Number n ? n.intValue() : fallback;
	}

	static float floatOf(Object v, float fallback) {
		return v instanceof Number n ? n.floatValue() : fallback;
	}

	static Class<?> cls(String name) {
		try { return Class.forName(name); } catch (Throwable t) { return null; }
	}
}
