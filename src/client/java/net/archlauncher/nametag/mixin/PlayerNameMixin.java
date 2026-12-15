package net.archlauncher.nametag.mixin;

import net.archlauncher.nametag.ArchUsers;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Puts the Arch logo (a font glyph, see assets/minecraft/font/default.json) in front of Arch users' names. */
@Mixin(Player.class)
public abstract class PlayerNameMixin {
	@Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true, require = 0)
	private void arch$addLogo(CallbackInfoReturnable<Component> cir) {
		Player self = (Player) (Object) this;
		if (ArchUsers.has(self.getUUID())) {
			cir.setReturnValue(Component.literal(" ").append(cir.getReturnValue()));
		}
	}
}
