package dev.fireguard;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Stored at config/fireguard.json. Edit by hand and run /fireguard reload, or use the /fireguard commands.
 */
public class FireGuardConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("fireguard.json");

	/** If true, every player is restricted unless listed in exemptPlayers. */
	public boolean restrictByDefault = false;

	/** Stop restricted players from picking up restricted items from the ground. */
	public boolean blockPickup = true;
	/** Stop restricted players from taking restricted items out of a crafting result slot. */
	public boolean blockCrafting = true;
	/** Stop restricted players from using/placing restricted items (lighting fires, placing TNT, etc). */
	public boolean blockUse = true;
	/** Drop restricted items out of a restricted player's inventory if they get one some other way (chests, /give, ...). */
	public boolean dropFromInventory = true;
	/** Stop restricted players from moving restricted items in ANY inventory slot (chests, dispensers, hoppers, their own inventory). */
	public boolean blockContainerHandling = true;
	/** Stop restricted players from using beds where they explode (Nether, End). */
	public boolean blockBedExplosions = true;
	/** Stop restricted players from using charged respawn anchors where they explode (outside the Nether). */
	public boolean blockAnchorExplosions = true;
	/** Stop restricted players from attacking or shooting with items that have an enchantment in restrictedEnchantments. */
	public boolean blockFireEnchantments = true;
	/** Stop Crafter blocks from crafting restricted items. Applies to every Crafter (they belong to no player). */
	public boolean blockCrafterRecipes = true;
	/** Show an action-bar message when something is blocked. */
	public boolean showMessage = true;

	/** Enchantments a restricted player can't use (see blockFireEnchantments). */
	public List<String> restrictedEnchantments = new ArrayList<>(List.of(
			"minecraft:fire_aspect",
			"minecraft:flame",
			"minecraft:channeling"
	));

	/** Item ids (minecraft:tnt) or item tags (#minecraft:some_tag). */
	public List<String> restrictedItems = new ArrayList<>(List.of(
			"minecraft:tnt",
			"minecraft:tnt_minecart",
			"minecraft:flint_and_steel",
			"minecraft:fire_charge",
			"minecraft:lava_bucket",
			"minecraft:end_crystal"
	));

	/** UUID -> last known name. Always restricted. */
	public Map<String, String> restrictedPlayers = new LinkedHashMap<>();
	/** UUID -> last known name. Never restricted (overrides restrictByDefault). */
	public Map<String, String> exemptPlayers = new LinkedHashMap<>();

	public static FireGuardConfig load() {
		if (Files.exists(PATH)) {
			try (Reader reader = Files.newBufferedReader(PATH)) {
				FireGuardConfig config = GSON.fromJson(reader, FireGuardConfig.class);
				if (config != null) {
					if (config.restrictedItems == null) config.restrictedItems = new ArrayList<>();
					if (config.restrictedEnchantments == null) config.restrictedEnchantments = new ArrayList<>();
					if (config.restrictedPlayers == null) config.restrictedPlayers = new LinkedHashMap<>();
					if (config.exemptPlayers == null) config.exemptPlayers = new LinkedHashMap<>();
					config.save(); // writes any newly added options back to the file
					return config;
				}
			} catch (Exception e) {
				FireGuard.LOGGER.error("Could not read {}, using defaults (file left untouched)", PATH, e);
				return new FireGuardConfig();
			}
		}
		FireGuardConfig config = new FireGuardConfig();
		config.save();
		return config;
	}

	public void save() {
		try {
			Files.createDirectories(PATH.getParent());
			try (Writer writer = Files.newBufferedWriter(PATH)) {
				GSON.toJson(this, writer);
			}
		} catch (IOException e) {
			FireGuard.LOGGER.error("Could not save {}", PATH, e);
		}
	}
}
