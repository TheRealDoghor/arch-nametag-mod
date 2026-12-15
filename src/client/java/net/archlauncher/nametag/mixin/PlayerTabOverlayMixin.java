package net.archlauncher.nametag.mixin;

import net.archlauncher.nametag.ArchUsers;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Same Arch logo, in the player list (Tab). The list builds its names from PlayerInfo, not from the Player entity. */
@Mixin(PlayerTabOverlay.class)
public abstract class PlayerTabOverlayMixin {
	@Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true, require = 0)
	private void arch$addLogo(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
		if (ArchUsers.has(ArchUsers.uuidOf(info))) {
			cir.setReturnValue(Component.literal(" ").append(cir.getReturnValue()));
		}
	}
}
