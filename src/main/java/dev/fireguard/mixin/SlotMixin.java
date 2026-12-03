package dev.fireguard.mixin;

import dev.fireguard.FireGuard;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Every way of taking an item out of a slot (click, shift-click, number keys, double-click,
 * dropping with Q, bundles) goes through Slot.mayPickup.
 * - Crafting result slots: blockCrafting (ingredients are not consumed).
 * - Every other slot: blockContainerHandling (stops carrying TNT from a chest to a dispenser on the cursor).
 */
@Mixin(Slot.class)
public abstract class SlotMixin {
	@Inject(method = "mayPickup", at = @At("HEAD"), cancellable = true)
	private void fireguard$blockPickup(Player player, CallbackInfoReturnable<Boolean> cir) {
		Slot self = (Slot) (Object) this;
		boolean resultSlot = self instanceof ResultSlot;
		boolean enabled = resultSlot ? FireGuard.config.blockCrafting : FireGuard.config.blockContainerHandling;
		if (enabled && FireGuard.blocks(player, self.getItem())) {
			FireGuard.notify(player, self.getItem(), resultSlot ? "craft" : "move");
			cir.setReturnValue(false);
		}
	}
}
