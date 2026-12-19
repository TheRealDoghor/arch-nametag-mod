package net.archlauncher.nametag.mixin;

import net.archlauncher.nametag.ArchHitbox;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives the hitbox key (H) a place to run once per game tick. */
@Mixin(Minecraft.class)
public abstract class MinecraftTickMixin {
	@Inject(method = "tick", at = @At("HEAD"), require = 0)
	private void arch$tick(CallbackInfo ci) {
		ArchHitbox.tick(this);
		net.archlauncher.nametag.ArchPvp.tick(this);
	}
}
