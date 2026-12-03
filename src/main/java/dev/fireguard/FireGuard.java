package dev.fireguard;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.core.Holder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class FireGuard implements ModInitializer {
	public static final String MOD_ID = "fireguard";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static FireGuardConfig config;

	private static final Set<Identifier> itemIds = new HashSet<>();
	private static final List<TagKey<Item>> itemTags = new ArrayList<>();
	private static final Set<Identifier> enchantmentIds = new HashSet<>();
	private static final Map<UUID, Long> lastMessage = new HashMap<>();
	private static long tick;

	@Override
	public void onInitialize() {
		reload();

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
				FireGuardCommand.register(dispatcher));

		UseItemCallback.EVENT.register((player, level, hand) ->
				blockUse(player, hand) || blockEnchanted(player, player.getItemInHand(hand), "use")
						? InteractionResult.FAIL : InteractionResult.PASS);
		UseBlockCallback.EVENT.register((player, level, hand, hit) ->
				blockUse(player, hand) || blockExplodingBlock(player, level, hit.getBlockPos())
						? InteractionResult.FAIL : InteractionResult.PASS);
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
				blockEnchanted(player, player.getMainHandItem(), "attack with")
						? InteractionResult.FAIL : InteractionResult.PASS);
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
				blockUse(player, hand) ? InteractionResult.FAIL : InteractionResult.PASS);

		ServerTickEvents.END_SERVER_TICK.register(FireGuard::onServerTick);
	}

	public static void reload() {
		config = FireGuardConfig.load();
		itemIds.clear();
		itemTags.clear();
		for (String entry : config.restrictedItems) {
			String s = entry.trim();
			boolean tag = s.startsWith("#");
			Identifier id = Identifier.tryParse(tag ? s.substring(1) : s);
			if (id == null) {
				LOGGER.warn("Ignoring invalid entry in restrictedItems: '{}'", entry);
			} else if (tag) {
				itemTags.add(TagKey.create(Registries.ITEM, id));
			} else {
				itemIds.add(id);
			}
		}
		enchantmentIds.clear();
		for (String entry : config.restrictedEnchantments) {
			Identifier id = Identifier.tryParse(entry.trim());
			if (id == null) LOGGER.warn("Ignoring invalid entry in restrictedEnchantments: '{}'", entry);
			else enchantmentIds.add(id);
		}
	}

	public static boolean isRestricted(Player player) {
		if (!(player instanceof ServerPlayer)) return false; // all checks are done server-side
		String uuid = player.getUUID().toString();
		if (config.exemptPlayers.containsKey(uuid)) return false;
		if (config.restrictedPlayers.containsKey(uuid)) return true;
		return config.restrictByDefault;
	}

	public static boolean isRestrictedItem(ItemStack stack) {
		if (stack.isEmpty()) return false;
		if (itemIds.contains(BuiltInRegistries.ITEM.getKey(stack.getItem()))) return true;
		for (TagKey<Item> tag : itemTags) {
			if (stack.is(holder -> holder.is(tag))) return true;
		}
		return false;
	}

	/** True when this player is restricted and the stack is a restricted item. */
	public static boolean blocks(Player player, ItemStack stack) {
		return isRestrictedItem(stack) && isRestricted(player);
	}

	private static boolean blockUse(Player player, InteractionHand hand) {
		if (!config.blockUse) return false;
		ItemStack stack = player.getItemInHand(hand);
		if (blocks(player, stack)) {
			notify(player, stack, "use");
			return true;
		}
		return false;
	}

	/** Fire Aspect / Flame / Channeling (or whatever is configured) on the item in hand. */
	private static boolean blockEnchanted(Player player, ItemStack stack, String action) {
		if (!config.blockFireEnchantments || stack.isEmpty() || !stack.isEnchanted() || !isRestricted(player)) return false;
		for (Holder<Enchantment> enchantment : stack.getEnchantments().keySet()) {
			for (Identifier id : enchantmentIds) {
				if (enchantment.is(id)) {
					notify(player, stack, action);
					return true;
				}
			}
		}
		return false;
	}

	/** Beds in the Nether/End and charged respawn anchors outside the Nether explode when used. */
	private static boolean blockExplodingBlock(Player player, Level level, BlockPos pos) {
		if (!(level instanceof ServerLevel serverLevel) || !isRestricted(player)) return false;
		BlockState state = level.getBlockState(pos);
		boolean explodes = false;
		if (config.blockBedExplosions && state.getBlock() instanceof AbstractBedBlock bed) {
			explodes = bed.getBedRule(level, pos).destroyOnUse();
		} else if (config.blockAnchorExplosions && state.getBlock() instanceof RespawnAnchorBlock) {
			explodes = state.getValue(RespawnAnchorBlock.CHARGE) > 0 && !RespawnAnchorBlock.canSetSpawn(serverLevel, pos);
		}
		if (explodes) notify(player, new ItemStack(state.getBlock()), "use");
		return explodes;
	}

	public static void notify(Player player, ItemStack stack, String action) {
		if (!config.showMessage || !(player instanceof ServerPlayer serverPlayer)) return;
		Long last = lastMessage.get(player.getUUID());
		if (last != null && tick - last < 40) return; // at most one message every 2 seconds
		lastMessage.put(player.getUUID(), tick);
		serverPlayer.sendOverlayMessage(Component.literal("You are not allowed to " + action + " ")
				.append(stack.getHoverName())
				.withStyle(ChatFormatting.RED));
	}

	private static void onServerTick(MinecraftServer server) {
		tick++;
		if (!config.dropFromInventory || tick % 10 != 0) return;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!isRestricted(player) || player.isSpectator()) continue;
			Inventory inventory = player.getInventory();
			for (int i = 0; i < inventory.getContainerSize(); i++) {
				ItemStack stack = inventory.getItem(i);
				if (isRestrictedItem(stack)) {
					inventory.setItem(i, ItemStack.EMPTY);
					player.drop(stack, false, Prediction.SERVER_ONLY);
					notify(player, stack, "carry");
				}
			}
			// Item held on the mouse cursor inside an open inventory screen
			ItemStack carried = player.containerMenu.getCarried();
			if (isRestrictedItem(carried)) {
				player.containerMenu.setCarried(ItemStack.EMPTY);
				player.drop(carried, false, Prediction.SERVER_ONLY);
				notify(player, carried, "carry");
			}
		}
	}
}
