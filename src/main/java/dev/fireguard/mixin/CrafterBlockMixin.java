package dev.fireguard.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.fireguard.FireGuard;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.CrafterBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Makes the Crafter block treat restricted items as "no recipe": it clicks and fails,
 * and the ingredients stay inside.
 */
@Mixin(CrafterBlock.class)
public abstract class CrafterBlockMixin {
	@ModifyExpressionValue(method = "dispenseFrom", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/item/crafting/CraftingRecipe;assemble(Lnet/minecraft/world/item/crafting/RecipeInput;)Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack fireguard$blockCrafter(ItemStack result) {
		return FireGuard.config.blockCrafterRecipes && FireGuard.isRestrictedItem(result) ? ItemStack.EMPTY : result;
	}
}
