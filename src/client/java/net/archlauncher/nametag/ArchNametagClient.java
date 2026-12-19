package net.archlauncher.nametag;

import net.fabricmc.api.ClientModInitializer;

public class ArchNametagClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ArchUsers.start();
		try { ArchPvp.init(); } catch (Throwable t) { /* the PvP features are optional */ }
	}
}
