package dev.fireguard.mixin;

import dev.fireguard.FireGuard;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Stops restricted players from picking restricted items up off the ground. */
@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin {
	@Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true)
	private void fireguard$blockPickup(Player player, CallbackInfo ci) {
		ItemEntity self = (ItemEntity) (Object) this;
		if (FireGuard.config.blockPickup && FireGuard.blocks(player, self.getItem())) {
			FireGuard.notify(player, self.getItem(), "pick up");
			ci.cancel();
		}
	}
}
