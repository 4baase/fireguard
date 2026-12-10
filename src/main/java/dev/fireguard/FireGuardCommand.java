package dev.fireguard;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.StringArgument;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.players.NameAndId;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * /fireguard restrict <players>     - always restrict these players
 * /fireguard unrestrict <players>   - never restrict these players
 * /fireguard reset <players>        - follow restrictByDefault again
 * /fireguard check <players>        - show whether players are restricted
 * /fireguard default <true|false>   - restrict everyone by default?
 * /fireguard set <option> <true|false> - change any on/off setting from the config
 * /fireguard list                   - show settings, players and items
 * /fireguard item add|remove <id or #tag>
 * /fireguard reload                 - re-read config/fireguard.json
 */
public final class FireGuardCommand {
	private FireGuardCommand() {}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("fireguard")
				.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
				.then(Commands.literal("restrict").then(players((cfg, p) -> {
					cfg.exemptPlayers.remove(p.id().toString());
					cfg.restrictedPlayers.put(p.id().toString(), p.name());
				}, "is now restricted")))
				.then(Commands.literal("unrestrict").then(players((cfg, p) -> {
					cfg.restrictedPlayers.remove(p.id().toString());
					cfg.exemptPlayers.put(p.id().toString(), p.name());
				}, "is now unrestricted")))
				.then(Commands.literal("reset").then(players((cfg, p) -> {
					cfg.restrictedPlayers.remove(p.id().toString());
					cfg.exemptPlayers.remove(p.id().toString());
				}, "now follows the default")))
				.then(Commands.literal("check").then(Commands.argument("players", GameProfileArgument.gameProfile())
						.executes(FireGuardCommand::check)))
				.then(Commands.literal("default").then(Commands.argument("restricted", BooleanArgument.bool())
						.executes(ctx -> {
							FireGuard.config.restrictByDefault = BooleanArgument.getBool(ctx, "restricted");
							FireGuard.config.save();
							ctx.getSource().sendSuccess(() -> Component.literal("Players are now "
									+ (FireGuard.config.restrictByDefault ? "restricted" : "unrestricted") + " by default"), true);
							return 1;
						})))
				.then(Commands.literal("set").then(Commands.argument("option", StringArgument.word())
						.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(toggleNames(), builder)))
						.then(Commands.argument("value", BooleanArgument.bool()).executes(ctx -> {
							String option = StringArgument.getString(ctx, "option");
							boolean value = BooleanArgument.getBool(ctx, "value");
							Field field = toggle(option);
							if (field == null) {
								ctx.getSource().sendFailure(Component.literal("Unknown option: " + option
										+ ". Options: " + String.join(", ", toggleNames())));
								return 0;
							}
							try {
								field.setBoolean(FireGuard.config, value);
							} catch (IllegalAccessException e) {
								throw new IllegalStateException(e);
							}
							FireGuard.config.save();
							ctx.getSource().sendSuccess(() -> Component.literal(option + " = " + value), true);
							return 1;
						}))))
				.then(Commands.literal("list").executes(FireGuardCommand::list))
				.then(Commands.literal("item")
						.then(Commands.literal("add").then(Commands.argument("item", StringArgument.greedyString())
								.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(
										BuiltInRegistries.ITEM.keySet().stream().map(Identifier::toString), builder)))
								.executes(ctx -> {
									String item = StringArgument.getString(ctx, "item").trim();
									boolean tag = item.startsWith("#");
									Identifier id = Identifier.tryParse(tag ? item.substring(1) : item);
									if (id == null || (!tag && !BuiltInRegistries.ITEM.containsKey(id))) {
										ctx.getSource().sendFailure(Component.literal("Unknown item: " + item));
										return 0;
									}
									String entry = (tag ? "#" : "") + id;
									if (FireGuard.config.restrictedItems.contains(entry)) {
										ctx.getSource().sendFailure(Component.literal(entry + " is already restricted"));
										return 0;
									}
									FireGuard.config.restrictedItems.add(entry);
									FireGuard.config.save();
									FireGuard.reload();
									ctx.getSource().sendSuccess(() -> Component.literal("Added " + entry + " to restricted items"), true);
									return 1;
								})))
						.then(Commands.literal("remove").then(Commands.argument("item", StringArgument.greedyString())
								.suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> SuggestionContext.suggest(FireGuard.config.restrictedItems, builder)))
								.executes(ctx -> {
									String item = StringArgument.getString(ctx, "item").trim();
									if (!FireGuard.config.restrictedItems.remove(item)) {
										ctx.getSource().sendFailure(Component.literal(item + " is not in the restricted items list"));
										return 0;
									}
									FireGuard.config.save();
									FireGuard.reload();
									ctx.getSource().sendSuccess(() -> Component.literal("Removed " + item + " from restricted items"), true);
									return 1;
								}))))
				.then(Commands.literal("reload").executes(ctx -> {
					FireGuard.reload();
					ctx.getSource().sendSuccess(() -> Component.literal("FireGuard config reloaded"), true);
					return 1;
				})));
	}

	private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, GameProfileArgument.Result> players(
			BiConsumer<FireGuardConfig, NameAndId> action, String message) {
		return Commands.argument("players", GameProfileArgument.gameProfile()).executes(ctx -> {
			Collection<NameAndId> profiles = GameProfileArgument.getGameProfiles(ctx, "players");
			for (NameAndId profile : profiles) {
				action.accept(FireGuard.config, profile);
				ctx.getSource().sendSuccess(() -> Component.literal(profile.name() + " " + message), true);
			}
			FireGuard.config.save();
			return profiles.size();
		});
	}

	private static int check(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		Collection<NameAndId> profiles = GameProfileArgument.getGameProfiles(ctx, "players");
		FireGuardConfig cfg = FireGuard.config;
		for (NameAndId profile : profiles) {
			String uuid = profile.id().toString();
			String state = cfg.exemptPlayers.containsKey(uuid) ? "unrestricted (exempt)"
					: cfg.restrictedPlayers.containsKey(uuid) ? "restricted"
					: (cfg.restrictByDefault ? "restricted" : "unrestricted") + " (default)";
			ctx.getSource().sendSuccess(() -> Component.literal(profile.name() + ": " + state), false);
		}
		return profiles.size();
	}

	private static int list(CommandContext<CommandSourceStack> ctx) {
		FireGuardConfig cfg = FireGuard.config;
		CommandSourceStack src = ctx.getSource();
		StringBuilder toggles = new StringBuilder();
		for (Field field : toggleFields()) {
			try {
				toggles.append(toggles.isEmpty() ? "" : ", ").append(field.getName()).append('=').append(field.getBoolean(cfg));
			} catch (IllegalAccessException e) {
				throw new IllegalStateException(e);
			}
		}
		src.sendSuccess(() -> Component.literal("Settings: " + toggles), false);
		src.sendSuccess(() -> Component.literal("Restricted players: " + names(cfg.restrictedPlayers)), false);
		src.sendSuccess(() -> Component.literal("Exempt players: " + names(cfg.exemptPlayers)), false);
		src.sendSuccess(() -> Component.literal("Restricted items: " + String.join(", ", cfg.restrictedItems)), false);
		src.sendSuccess(() -> Component.literal("Restricted enchantments: " + String.join(", ", cfg.restrictedEnchantments)), false);
		return 1;
	}

	/** Every public boolean option in FireGuardConfig, so new options show up in /fireguard set automatically. */
	private static List<Field> toggleFields() {
		List<Field> fields = new ArrayList<>();
		for (Field field : FireGuardConfig.class.getFields()) {
			if (field.getType() == boolean.class && !Modifier.isStatic(field.getModifiers())) fields.add(field);
		}
		return fields;
	}

	private static List<String> toggleNames() {
		return toggleFields().stream().map(Field::getName).toList();
	}

	private static Field toggle(String name) {
		for (Field field : toggleFields()) {
			if (field.getName().equalsIgnoreCase(name)) return field;
		}
		return null;
	}

	private static String names(Map<String, String> players) {
		return players.isEmpty() ? "(none)" : String.join(", ", players.values());
	}
}
