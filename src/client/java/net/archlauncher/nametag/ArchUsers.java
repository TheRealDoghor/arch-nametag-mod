package net.archlauncher.nametag;

import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The accounts that use Arch Launcher. Arch Launcher keeps arch-users.json in the game folder up to date. */
public final class ArchUsers {
	private static final Pattern UUID_PATTERN = Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
	private static volatile Set<UUID> users = Set.of();
	private static long lastModified = -1;

	private ArchUsers() {}

	public static boolean has(UUID id) {
		return id != null && users.contains(id);
	}

	/** UUID of a PlayerInfo (tab list entry). Done by reflection so it works whatever the profile class is called in this Minecraft version. */
	private static volatile java.lang.reflect.Method getProfile, idOf;

	public static UUID uuidOf(Object playerInfo) {
		try {
			if (getProfile == null) getProfile = playerInfo.getClass().getMethod("getProfile");
			Object profile = getProfile.invoke(playerInfo);
			if (profile == null) return null;
			if (idOf == null) {
				java.lang.reflect.Method m;
				try { m = profile.getClass().getMethod("id"); } catch (NoSuchMethodException e) { m = profile.getClass().getMethod("getId"); }
				idOf = m;
			}
			Object id = idOf.invoke(profile);
			return id instanceof UUID u ? u : null;
		} catch (Throwable t) {
			return null;
		}
	}

	static void start() {
		Thread t = new Thread(() -> {
			Path file = FabricLoader.getInstance().getGameDir().resolve("arch-users.json");
			while (true) {
				try {
					if (Files.exists(file)) {
						long m = Files.getLastModifiedTime(file).toMillis();
						if (m != lastModified) {
							lastModified = m;
							Set<UUID> next = new HashSet<>();
							Matcher match = UUID_PATTERN.matcher(Files.readString(file));
							while (match.find()) next.add(UUID.fromString(match.group()));
							users = next;
						}
					} else if (!users.isEmpty()) {
						users = Set.of();
						lastModified = -1;
					}
					Thread.sleep(5000);
				} catch (InterruptedException e) {
					return;
				} catch (Exception ignored) {
					try { Thread.sleep(5000); } catch (InterruptedException e) { return; }
				}
			}
		}, "arch-users-reader");
		t.setDaemon(true);
		t.start();
	}
}
