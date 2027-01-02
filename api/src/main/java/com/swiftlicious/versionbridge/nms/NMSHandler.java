package com.swiftlicious.versionbridge.nms;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Player;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Wither;
import org.bukkit.entity.minecart.ExplosiveMinecart;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.swiftlicious.versionbridge.nms.border.BorderColor;
import com.swiftlicious.versionbridge.nms.bossbar.BossBarColor;
import com.swiftlicious.versionbridge.nms.bossbar.BossBarOverlay;
import com.swiftlicious.versionbridge.nms.entity.armorstand.FakeArmorStand;
import com.swiftlicious.versionbridge.nms.entity.display.FakeItemDisplay;
import com.swiftlicious.versionbridge.nms.entity.display.FakeTextDisplay;
import com.swiftlicious.versionbridge.nms.entity.firework.FakeFirework;
import com.swiftlicious.versionbridge.nms.entity.fishing.FakeFishingLine;
import com.swiftlicious.versionbridge.nms.entity.dragon.FakeDragon;
import com.swiftlicious.versionbridge.nms.entity.wither.FakeWither;
import com.swiftlicious.versionbridge.nms.entity.ghast.FakeGhast;
import com.swiftlicious.versionbridge.nms.encounter.EndermanAIUtils;
import com.swiftlicious.versionbridge.nms.encounter.EndermiteAIUtils;
import com.swiftlicious.versionbridge.nms.encounter.PhantomAIUtils;
import com.swiftlicious.versionbridge.nms.entity.phantom.FakePhantom;
import com.swiftlicious.versionbridge.nms.fluid.FluidData;
import com.swiftlicious.versionbridge.nms.inventory.HandSlot;

public interface NMSHandler {

	// Messages and notifications

	/** Sends colored tab-list text using this server version's native packet. */
	abstract void sendPlayerListHeaderFooter(@NotNull Player player, @NotNull String header, @NotNull String footer);

	/**
	 * Converts a JSON string into a Minecraft chat component.
	 * 
	 * @param json the JSON string to convert.
	 * @return the Minecraft chat component.
	 */
	// Player list (tab)

	/**
	 * Lists a player in one viewer's player list (tab), even while the viewer
	 * cannot see them. Bukkit's hidePlayer takes a hidden player out of the
	 * list as well; this puts them back without showing their body.
	 *
	 * @param viewer          whose player list
	 * @param target          the player to list
	 * @param displayNameJson the name to show in that viewer's list, as JSON, or
	 *                        {@code null} for the target's own list name
	 * @since 1.0.5
	 */
	default void showInPlayerList(@NotNull Player viewer, @NotNull Player target, @Nullable String displayNameJson) {
	}

	/**
	 * Changes how one player is named in one viewer's player list only, such
	 * as to mark a party member.
	 *
	 * @param viewer          whose player list
	 * @param target          the listed player
	 * @param displayNameJson the name to show, as JSON, or {@code null} to show
	 *                        the target's own list name again
	 * @since 1.0.5
	 */
	default void updatePlayerListName(@NotNull Player viewer, @NotNull Player target,
			@Nullable String displayNameJson) {
	}

	/**
	 * Takes a player out of one viewer's player list, such as when a player
	 * listed with {@link #showInPlayerList} leaves while still hidden from
	 * that viewer, which the server does not tell them about.
	 *
	 * @param viewer whose player list
	 * @param target the player to take out
	 * @since 1.0.5
	 */
	default void removeFromPlayerList(@NotNull Player viewer, @NotNull Player target) {
	}

	@NotNull
	abstract Object getMinecraftComponent(@NotNull String json);

	/**
	 * Sends a JSON message to the player.
	 * 
	 * @param player      the player to send the message to.
	 * @param messageJson the JSON message to send.
	 */
	abstract void sendMessage(@NotNull Player player, @NotNull String messageJson);

	/**
	 * Sends a JSON action bar message to the player.
	 * 
	 * @param player        the player to send the action bar to.
	 * @param actionBarJson the JSON action bar message to send.
	 */
	abstract void sendActionBar(@NotNull Player player, @NotNull String actionBarJson);

	/**
	 * Sends a JSON title and subtitle to the player.
	 * 
	 * @param player       the player to send the title to.
	 * @param titleJson    the JSON title to send.
	 * @param subTitleJson the JSON subtitle to send.
	 * @param fadeInTicks  the amount of ticks it takes for the title to fade in.
	 * @param stayTicks    the amount of ticks the title stays on screen.
	 * @param fadeOutTicks the amount of ticks it takes for the title to fade out.
	 */
	abstract void sendTitle(@NotNull Player player, @NotNull String titleJson, @NotNull String subTitleJson,
			int fadeInTicks, int stayTicks, int fadeOutTicks);

	/**
	 * Sends a toast (tutorial / advancement tab in the top right corner of the
	 * screen).
	 * 
	 * @param player          the player to show the toast to.
	 * @param icon            the item of the toast.
	 * @param titleJson       the title of the toast.
	 * @param advancementType the advancement type of the toast.
	 */
	abstract void sendToast(Player player, @NotNull ItemStack icon, @NotNull String titleJson,
			@NotNull String advancementType);

	// Boss bars

	/**
	 * Creates and displays a boss bar to the specified player.
	 *
	 * @param player         The player to whom the boss bar should be shown.
	 * @param uuid           A unique identifier for the boss bar instance.
	 * @param component      The name or title of the boss bar (represented as a
	 *                       component object).
	 * @param color          The color of the boss bar (e.g., PINK, BLUE, RED).
	 * @param overlay        The overlay style of the boss bar (e.g., PROGRESS,
	 *                       NOTCHED_10).
	 * @param progress       The initial progress of the boss bar (from 0.0 to 1.0).
	 * @param createWorldFog Whether to create fog in the world while the boss bar
	 *                       is displayed.
	 * @param playBossMusic  Whether to play boss music when the boss bar is
	 *                       visible.
	 * @param darkenScreen   Whether to darken the screen background when the boss
	 *                       bar appears.
	 */
	abstract void createBossBar(@NotNull Player player, @NotNull UUID uuid, @NotNull Object component,
			@NotNull BossBarColor color, @NotNull BossBarOverlay overlay, float progress, boolean createWorldFog,
			boolean playBossMusic, boolean darkenScreen);

	/**
	 * Updates the title (name) of an existing boss bar for the specified player.
	 *
	 * @param player    The player for whom the boss bar title should be updated.
	 * @param uuid      The unique identifier of the boss bar to update.
	 * @param component The new title or name of the boss bar (as a component
	 *                  object).
	 */
	abstract void updateBossBarName(@NotNull Player player, @NotNull UUID uuid, @NotNull Object component);

	/**
	 * Updates the progress value of an existing boss bar for the specified player.
	 *
	 * @param player   The player for whom the boss bar progress should be updated.
	 * @param uuid     The unique identifier of the boss bar to update.
	 * @param progress The new progress value (from 0.0 to 1.0) to set for the boss
	 *                 bar.
	 */
	abstract void updateBossBarProgress(@NotNull Player player, @NotNull UUID uuid, float progress);

	/**
	 * Updates the color and overlay of an existing boss bar without recreating it.
	 *
	 * @param player  The player for whom the boss bar progress should be updated.
	 * @param uuid    The unique identifier of the boss bar to update.
	 * @param color   The color of the boss bar (e.g., PINK, BLUE, RED).
	 * @param overlay The overlay style of the boss bar (e.g., PROGRESS,
	 *                NOTCHED_10).
	 */
	abstract void updateBossBarStyle(@NotNull Player player, @NotNull UUID uuid, @NotNull BossBarColor color,
			@NotNull BossBarOverlay overlay);

	/**
	 * Removes an existing boss bar from the specified player.
	 *
	 * @param player The player from whom the boss bar should be removed.
	 * @param uuid   The unique identifier of the boss bar to be removed.
	 */
	abstract void removeBossBar(@NotNull Player player, @NotNull UUID uuid);

	// Inventories and container displays

	/**
	 * Selects a full table offer using Minecraft's seed, enchantability, weights,
	 * cost ranges and compatibility rules, including the supplied native custom
	 * entries. Older runtimes return null and retain their existing enchanting
	 * path.
	 */
	@Nullable
	default com.swiftlicious.versionbridge.nms.inventory.EnchantmentSelection selectTableEnchantments(
			@NotNull Player player, @NotNull ItemStack item, int button, int cost,
			@NotNull java.util.Collection<org.bukkit.enchantments.Enchantment> additional) {
		return null;
	}

	/**
	 * Opens an custom inventory using packets.
	 * 
	 * @param player    the player to open an inventory for.
	 * @param inventory the inventory to open.
	 * @param jsonTitle the title of the inventory.
	 */
	abstract void openCustomInventory(@NotNull Player player, @NotNull Inventory inventory, @NotNull String jsonTitle);

	/**
	 * Updates the inventory's title.
	 * 
	 * @param player    the player to update the title for.
	 * @param jsonTitle the title to change it to.
	 */
	abstract void updateInventoryTitle(@NotNull Player player, @NotNull String jsonTitle);

	/**
	 * Sends client-only brewing progress and fuel values for the currently open
	 * brewing menu. Call on the server thread; this must not start vanilla brewing
	 * or consume fuel. Progress uses the vanilla 400-tick scale and fuel 20
	 * charges.
	 *
	 * @param player    the viewer of the brewing stand
	 * @param ticksLeft remaining displayed progress, or zero to stop the animation
	 * @param fuel      remaining fuel charges
	 */
	abstract void sendBrewingDisplay(@NotNull Player player, int ticksLeft, int fuel);

	/**
	 * Plays an open or close animation for a container block (chest, barrel, etc.)
	 * at the given location, visible only to the specified player.
	 *
	 * This method sends a block event packet and a matching open/close sound effect
	 * that mimics the container being opened or closed, without actually affecting
	 * its state.
	 * <p>
	 * Supported block types:
	 * <li>Single or double chests</li>
	 * <li>Trapped chests</li>
	 * <li>Ender chests</li>
	 * <li>Barrels</li>
	 * <li>Shulker boxes (all colors)</li>
	 * <p>
	 * 
	 * @param player   the target player to show the animation and sound to
	 * @param location the location of the container block
	 * @param open     true to play the open animation, false for close
	 */
	abstract void playChestAnimation(@NotNull Player player, @NotNull Location location, boolean open);

	// World borders

	/**
	 * Sets the world border for the defined player.
	 * 
	 * @param player      the player to set the world border for.
	 * @param bounds      the center location of the world border.
	 * @param borderColor the color of the border.
	 */
	abstract void sendWorldBorder(@NotNull Player player, @NotNull BoundingBox bounds,
			@NotNull BorderColor borderColor);

	/**
	 * Updates the world border when expanding.
	 * 
	 * @param player      the player to update the world border for.
	 * @param center      the center of the border.
	 * @param startSize   the starting size of the border.
	 * @param endSize     the end size the border should be.
	 * @param durationMs  the duration it will last.
	 * @param borderColor the color of the border.
	 */
	abstract void updateWorldBorder(@NotNull Player player, @NotNull Location center, double startSize, double endSize,
			long durationMs, @NotNull BorderColor borderColor);

	/**
	 * Clears the world border by making it huge.
	 * 
	 * @param player the player to clear the world border for.
	 */
	abstract void clearWorldBorder(@NotNull Player player);

	// World data and block physics

	/**
	 * Retrieve the fluid data from the defined location.
	 * 
	 * @param location the location to retrieve the fluid data from.
	 * @return the fluid data reference.
	 */
	@NotNull
	abstract FluidData getFluidData(@NotNull Location location);

	/**
	 * Retrieves the biome from the defined location.
	 * 
	 * @param location the location to retrieve the biome from.
	 * @return the biome that resides in the given location.
	 */
	@NotNull
	abstract String getBiomeResourceLocation(@NotNull Location location);

	/**
	 * Schedules the block's normal gravity tick without triggering a broad
	 * neighboring-block physics update.
	 *
	 * Must run on the server thread. Does not load chunks or manually spawn
	 * falling-block entities.
	 *
	 * @param block the potential gravity block
	 * @return true if a gravity tick was scheduled
	 */
	abstract boolean scheduleGravityCheck(@NotNull Block block);

	// Fortress regions

	/**
	 * Creates a fake Nether Fortress structure region within the given world and
	 * bounding box. No blocks are modified — this only affects internal structure
	 * data, which influences mob spawning and structure lookups.
	 *
	 * @param world  Bukkit world (must be a server world)
	 * @param bounds Bukkit BoundingBox defining the fortress area
	 */
	abstract void injectFakeFortress(@NotNull World world, @NotNull BoundingBox bounds);

	/**
	 * Injects a fortress region with optional diagnostics supplied by core.
	 *
	 * Older implementations delegate to their existing method.
	 */
	default void injectFakeFortress(@NotNull World world, @NotNull BoundingBox bounds,
			@NotNull Consumer<String> debug) {
		injectFakeFortress(world, bounds);
	}

	/**
	 * Removes any previously injected fake Nether Fortress data within the
	 * specified bounding box.
	 *
	 * @param world  Bukkit world (must be a server world)
	 * @param bounds BoundingBox region to clear
	 */
	abstract void removeFakeFortress(@NotNull World world, @NotNull BoundingBox bounds);

	/**
	 * Removes a fortress region with optional diagnostics supplied by core.
	 *
	 * Older implementations delegate to their existing method.
	 */
	default void removeFakeFortress(@NotNull World world, @NotNull BoundingBox bounds,
			@NotNull Consumer<String> debug) {
		removeFakeFortress(world, bounds);
	}

	// Fishing

	/**
	 * Retrieves the fishing loot for the defined hook and rod used.
	 * 
	 * @param player the player fishing.
	 * @param hook   the hook that caught the loot.
	 * @param rod    the fishing rod used.
	 * @return the loot that was captured.
	 */
	@NotNull
	abstract List<ItemStack> getFishingLoot(@NotNull Player player, @NotNull FishHook hook, @NotNull ItemStack rod);

	/**
	 * Checks whether or not a fish hook is bit.
	 * 
	 * @param hook the hook to check if it is bit.
	 * @return whether or not the hook is bit.
	 */
	abstract boolean isFishingHookBit(@NotNull FishHook hook);

	/**
	 * Gets the UUID of the owner of the given fish hook.
	 * 
	 * @param hook the hook to check for the owner of.
	 * @return the uuid of the fish hook's holder.
	 */
	@Nullable
	abstract UUID getFishingHookOwner(@NotNull FishHook hook);

	/**
	 * Asks the server to load the chunks around one in the background and keep
	 * them, or lets them go again. Nothing waits on the load: the chunk system
	 * does it over the next ticks. The default does nothing; the Spigot adapters
	 * from 26.1 hold them with a plugin ticket.
	 *
	 * @param world  the world
	 * @param chunkX the middle chunk's x
	 * @param chunkZ the middle chunk's z
	 * @param radius how many chunks around it
	 * @param hold   true to load and keep them, false to let them go
	 * @return whether the server took the request
	 */
	default boolean holdChunks(@NotNull World world, int chunkX, int chunkZ, int radius, boolean hold) {
		return false;
	}

	/**
	 * Shows fixed text in place of a score's number, such as the hearts under a
	 * player's name. Paper has API for this, so the default does nothing; the
	 * Spigot adapters from 26.1 set it on the server's own scoreboard.
	 *
	 * @param score    the score
	 * @param jsonText the text, as JSON
	 * @return whether the score now shows the text
	 */
	default boolean setScoreText(@NotNull org.bukkit.scoreboard.Score score, @NotNull String jsonText) {
		return false;
	}

	/**
	 * Sets the vanilla fishing wait time. The default uses Paper's API; Spigot
	 * adapters override it, since Spigot has no such method.
	 * 
	 * @param hook  the hook to set the wait time for.
	 * @param ticks the amount of ticks the hook needs to wait for.
	 */
	default void setWaitTime(@NotNull FishHook hook, int ticks) {
		hook.setWaitTime(ticks);
	}

	/**
	 * Gets the vanilla fishing wait time. The default uses Paper's API; Spigot
	 * adapters override it, since Spigot has no such method.
	 * 
	 * @param hook the hook to get the wait time for.
	 * @return the amount of ticks before the wait time is over.
	 */
	default int getWaitTime(@NotNull FishHook hook) {
		return hook.getWaitTime();
	}

	// Items and player actions

	/**
	 * Get the enchantment map for this item.
	 * 
	 * @param item the item to retrieve the enchantment map from.
	 * @return the enchantment map for this item.
	 */
	@NotNull
	default Map<String, Integer> itemEnchantmentsToMap(@NotNull Object item) {
		return Map.of();
	}

	/**
	 * Swing a player's hand using packets.
	 * 
	 * @param player the player to swing their hand for.
	 * @param slot   the offhand or main hand to swing.
	 */
	abstract void swingHand(@NotNull Player player, @NotNull HandSlot slot);

	/**
	 * Perform a use item action for the given itemstack.
	 * 
	 * @param player    the player to perform the action for.
	 * @param handSlot  the hand slot the item is in.
	 * @param itemStack the item to perform the use action on.
	 */
	abstract void useItem(@NotNull Player player, @NotNull HandSlot handSlot, @Nullable ItemStack itemStack);

	// Lava Riptide

	/**
	 * Starts the held trident's native charging animation in dry conditions. The
	 * caller must first validate active lava rain and sky exposure. Call on the
	 * server thread; ordinary wet-weather use remains handled by Minecraft.
	 *
	 * @param player the player charging the trident
	 * @param hand   the hand holding the trident
	 * @return true if a custom charge was started
	 */
	abstract boolean startLavaRainRiptide(@NotNull Player player, @NotNull HandSlot hand);

	/**
	 * Reads the native charge duration for the requested hand.
	 *
	 * @param player the charging player
	 * @param hand   the hand being tracked
	 * @return elapsed use ticks, -1 when use has stopped, or -2 when vanilla wet
	 *         conditions should take over
	 */
	abstract int getLavaRainRiptideTicks(@NotNull Player player, @NotNull HandSlot hand);

	/**
	 * Performs a charged Riptide launch without requiring vanilla water/rain.
	 * Applies the native spin attack and durability handling, plus launch motion
	 * synchronized to the client. The caller must revalidate weather, exposure,
	 * held item and the minimum charge before calling on the server thread.
	 *
	 * @param player the releasing player
	 * @param hand   the hand holding the charged trident
	 * @param level  the Riptide enchantment level
	 * @return true if a launch was performed
	 */
	abstract boolean releaseLavaRainRiptide(@NotNull Player player, @NotNull HandSlot hand, int level);

	/**
	 * Stops only the tracked hand's active trident use without launching it. Called
	 * on cancellation, weather end, disconnect or plugin reload.
	 *
	 * @param player the charging player
	 * @param hand   the tracked trident hand
	 */
	abstract void cancelLavaRainRiptide(@NotNull Player player, @NotNull HandSlot hand);

	// Worlds

	/**
	 * Detaches the vanilla Ender Dragon fight from an End-type world, so the
	 * world never spawns its own dragon, builds an exit portal or gateways, or
	 * shows the fight's boss bar. Dragons spawned by a plugin in that world are
	 * then ordinary entities: their death places nothing and drops the
	 * repeat-kill experience. Call it on the server thread right after the world
	 * is created or loaded, before it ticks.
	 *
	 * <p>
	 * The server checks the world's fight for null wherever it is used, as it
	 * does for worlds that are not the End. Each version module clears it with
	 * that version's own server code.
	 * </p>
	 *
	 * @param world the world
	 * @return true when the world has no dragon fight afterwards
	 * @since 1.0.11
	 */
	abstract boolean detachDragonFight(@NotNull World world);

	// Entity behavior

	/**
	 * Releases original shoulder entities only after the server successfully
	 * restores them.
	 */
	abstract boolean releaseShoulderPets(@NotNull Player player);

	/**
	 * Restricts the AI behavior of a Wither entity by clearing all default goals
	 * and targets, and setting it to only target players.
	 * 
	 * It ensures the Wither will no longer attack other entities or wander, but
	 * will still attempt to attack nearby players.
	 *
	 * @param bukkitWither the Bukkit Wither entity to restrict
	 */
	abstract void restrictWitherAI(@NotNull Wither bukkitWither);

	/**
	 * Restricts an Ender Dragon so a plugin can fly it: it hovers in place instead
	 * of flying the vanilla phases (circling, strafing, perching), is detached
	 * from any dragon fight and treats its current position as its fight centre,
	 * so a phase the game falls back to stays here instead of heading for the
	 * main End's portal. Its body still hurts and knocks back what it touches.
	 * Call it on the server thread after spawning the dragon, and again whenever
	 * its flight is handed back to the plugin.
	 *
	 * @param bukkitDragon the Bukkit Ender Dragon entity to restrict
	 * @since 1.0.11
	 */
	abstract void restrictDragonAI(@NotNull EnderDragon bukkitDragon);

	/**
	 * Enables native flight physics while removing autonomous movement and attack
	 * goals. The encounter supplies velocity, targets and attacks afterwards. Call
	 * once when a combat or departing ghast enters controlled flight.
	 *
	 * @param mob the encounter-owned flying mob; must be called on the server
	 *            thread
	 */
	abstract void prepareControlledFlight(@NotNull org.bukkit.entity.Mob mob);

	/**
	 * Checks if the ExplosiveMinecart is ignited. This is mainly needed for
	 * versions below 1.19.4 because there is no given isIgnited() method for the
	 * ExplosiveMinecart class. Default set to use the given method if available and
	 * not overriden.
	 * 
	 * @param bukkitExplosiveMinecart the Bukkit ExplosiveMinecart entity to check
	 *                                if ignited
	 * @return Whether or not the tnt minecart is ignited to explode.
	 */
	default boolean isTNTMinecartIgnited(@NotNull ExplosiveMinecart bukkitExplosiveMinecart) {
		return bukkitExplosiveMinecart.isIgnited();
	}

	/**
	 * Ignites the ExplosiveMinecart. This is mainly needed for versions below
	 * 1.19.4 because there is no given ignite() method for the ExplosiveMinecart
	 * class. Default set to use the given method if available and not overriden.
	 * 
	 * @param bukkitExplosiveMinecart the Bukkit ExplosiveMinecart entity to ignite
	 */
	default void igniteTNTMinecart(@NotNull ExplosiveMinecart bukkitExplosiveMinecart) {
		bukkitExplosiveMinecart.ignite();
	}

	// Client entities and camera movement

	/**
	 * Client-only sky flash far below the viewer, outside bolt and vanilla sound
	 * range.
	 */
	abstract int sendClientSideSkyFlash(@NotNull Player player);

	/**
	 * Resends the player's current spectator camera and synchronizes the movement
	 * baseline without teleporting the viewer or changing their camera target. Call
	 * on the server thread after moving a cinematic camera anchor.
	 *
	 * @param player the spectator following the camera anchor
	 */
	abstract void synchronizeSpectatorCamera(@NotNull Player player);

	/**
	 * Teleports an entity using packets.
	 * 
	 * @param player    the player to show the packet to.
	 * @param location  the location the entity will teleport to.
	 * @param motion    the vector motion of the entity.
	 * @param onGround  whether or not the entity is on the ground.
	 * @param entityIDs an array of entities to teleport.
	 */
	public abstract void sendClientSideTeleportEntity(@NotNull Player player, @NotNull Location location,
			@NotNull Vector motion, boolean onGround, int... entityIDs);

	default void sendClientSideTeleportEntity(@NotNull Player player, @NotNull Location location, boolean onGround,
			int... entityIDs) {
		this.sendClientSideTeleportEntity(player, location, new Vector(0, 0, 0), onGround, entityIDs);
	}

	/**
	 * Moves an entity using packets.
	 * 
	 * @param player    the player to show the packet to.
	 * @param vector    the vector amount to move the entity.
	 * @param entityIDs an array of entities to move.
	 */
	abstract void sendClientSideEntityMotion(@NotNull Player player, @NotNull Vector vector, int... entityIDs);

	/**
	 * Removes the entity using packets.
	 * 
	 * @param player    the player to show packet for.
	 * @param entityIDs an array of entities to remove.
	 */
	abstract void removeClientSideEntity(@NotNull Player player, int... entityIDs);

	/**
	 * Turns an entity's head and body for one player only, using packets. Every
	 * other player keeps seeing it as it is. The server's own rotation updates
	 * replace this, so it suits an entity whose AI is off.
	 * 
	 * @param player the player to show the packet to.
	 * @param entity the entity to turn.
	 * @param yaw    the way it faces, in degrees.
	 * @param pitch  how far it looks up or down, in degrees.
	 */
	abstract void sendClientSideEntityRotation(@NotNull Player player, @NotNull org.bukkit.entity.Entity entity,
			float yaw, float pitch);

	/**
	 * Shows or hides an entity's glowing outline for one player only, using
	 * packets. Every other player keeps seeing the entity as the server has it.
	 * The server's own updates to the entity's flags (catching fire, sneaking,
	 * becoming invisible) and the entity being sent again after it leaves view
	 * replace this, so callers refresh it regularly. Turning it off sends the
	 * server's real flags, so an entity glowing for everyone keeps glowing.
	 * 
	 * @param player  the player to show the outline to.
	 * @param entity  the entity to outline.
	 * @param glowing whether the player sees it glowing.
	 */
	abstract void sendClientSideGlowing(@NotNull Player player, @NotNull org.bukkit.entity.Entity entity,
			boolean glowing);

	// Client-only entity creation

	/**
	 * Drops a fake packet item at the provided location.
	 * 
	 * @param player    the player to see the fake item.
	 * @param itemStack the itemstack to drop.
	 * @param location  the location to place it at.
	 * @return the id of the itemstack.
	 */
	abstract int dropFakeItem(Player player, @NotNull ItemStack itemStack, @NotNull Location location);

	/**
	 * Creates a client-only armor stand for equipment displays and cosmetic
	 * animations. No entity is added to the server world. Callers own viewer
	 * updates and must destroy the visual for its viewers when finished.
	 *
	 * @param location the initial position and rotation in a loaded world
	 * @return the fake armor stand instance; no packets are sent until it is shown
	 */
	@NotNull
	abstract FakeArmorStand createFakeArmorStand(@NotNull Location location);

	/**
	 * Creates a client-only item display for cosmetic item models. No entity is
	 * added to the server world. Callers own viewer updates and must destroy the
	 * visual for its viewers when finished.
	 *
	 * @param location the initial position and rotation in a loaded world
	 * @return the fake item display instance; no packets are sent until it is shown
	 */
	@NotNull
	abstract FakeItemDisplay createFakeItemDisplay(@NotNull Location location);

	/**
	 * Creates a client-only text display for cosmetic text and labels. No entity is
	 * added to the server world. Callers own viewer updates and must destroy the
	 * visual for its viewers when finished.
	 *
	 * @param location the initial position and rotation in a loaded world
	 * @return the fake text display instance; no packets are sent until it is shown
	 */
	@NotNull
	abstract FakeTextDisplay createFakeTextDisplay(@NotNull Location location);

	/**
	 * Creates a client-only firework for cosmetic celebration effects. No entity is
	 * added to the server world. Callers own viewer updates and must destroy the
	 * visual for its viewers when finished.
	 *
	 * @param location the initial position and rotation in a loaded world
	 * @param color    the color of the firework effect
	 * @return the fake firework instance; no packets are sent until it is shown
	 */
	@NotNull
	abstract FakeFirework createFakeFirework(@NotNull Location location, @NotNull Color color);

	/**
	 * Creates a client-only Wither for cosmetic animations. No entity is added to
	 * the server world. Callers own viewer updates and must destroy the visual for
	 * its viewers when finished.
	 *
	 * @param location the initial position and rotation in a loaded world
	 * @return the fake Wither instance; no packets are sent until it is shown
	 */
	@NotNull
	abstract FakeWither createFakeWither(@NotNull Location location);

	/**
	 * Creates a client-only Ender Dragon for cosmetic animations, such as a death
	 * animation. No entity is added to the server world. Callers own viewer
	 * updates and must destroy the visual for its viewers when finished.
	 *
	 * @param location the initial position and rotation in a loaded world
	 * @return the fake dragon instance; no packets are sent until it is shown
	 * @since 1.0.11
	 */
	@NotNull
	abstract FakeDragon createFakeDragon(@NotNull Location location);

	/**
	 * Creates a client-only Ghast for cosmetic animations. The model is never added
	 * to the server world and therefore has no AI, collisions or drops. Callers own
	 * viewer updates and must destroy the model when finished.
	 *
	 * @param location the initial position and rotation in a loaded world
	 * @return the fake Ghast instance; no packets are sent until it is shown
	 */
	@NotNull
	abstract FakeGhast createFakeGhast(@NotNull Location location);

	/**
	 * Creates a client-only zombie, such as one a player is disguised as. The
	 * model is never added to the server world and therefore has no AI,
	 * collisions or drops. Callers own viewer updates and must destroy it for
	 * its viewers when finished.
	 *
	 * @param location the initial position and rotation in a loaded world
	 * @return the fake zombie, or null on adapters that do not support it; no
	 *         packets are sent until it is shown
	 * @since 1.0.14
	 */
	@Nullable
	default com.swiftlicious.versionbridge.nms.entity.zombie.FakeZombie createFakeZombie(@NotNull Location location) {
		return null;
	}

	/**
	 * Creates a fake mob of any living kind, a skeleton, a spider or a piglin,
	 * that works as {@link #createFakeZombie(Location)} does: shown only to the
	 * players it is spawned for, never added to the server world, with gear,
	 * a name, a label, swings, hurt flashes and deaths. A kind this server
	 * can't make as a mob comes back as a zombie.
	 *
	 * @param location the initial position and rotation in a loaded world
	 * @param type     the kind of mob
	 * @return the fake mob, or null on adapters that do not support it
	 * @since 1.0.23
	 */
	@Nullable
	default com.swiftlicious.versionbridge.nms.entity.zombie.FakeZombie createFakeMob(@NotNull Location location,
			@NotNull org.bukkit.entity.EntityType type) {
		return null;
	}

	/**
	 * Creates a figure that looks like a player, with a skin, shown only to
	 * the players it is spawned for and never in the tab list. It is never
	 * added to the server world. Callers own viewer updates and must destroy it
	 * for its viewers when finished.
	 *
	 * @param location the initial position and rotation in a loaded world
	 * @return the fake player, or null on versions before 1.21.9, which have no
	 *         way to show one without a tab list entry
	 * @since 1.0.15
	 */
	@Nullable
	default com.swiftlicious.versionbridge.nms.entity.player.FakePlayer createFakePlayer(@NotNull Location location) {
		return null;
	}

	/**
	 * Makes a player attack an entity as a hit of their own does: the damage
	 * of what they hold, critical hits, knockback and the damage events. Used
	 * when they hit a client-only stand-in for that entity, such as a disguise.
	 *
	 * @param attacker who attacks
	 * @param target   what they attack
	 * @return whether the attack was made; false on adapters that do not support it
	 * @since 1.0.14
	 */
	default boolean attack(@NotNull Player attacker, @NotNull org.bukkit.entity.Entity target) {
		return false;
	}

	/**
	 * Creates a client-only Phantom for cosmetic animations, such as a death
	 * scene. The model is never added to the server world and therefore has no AI,
	 * collisions or drops. Callers own viewer updates and must destroy the model
	 * when finished.
	 *
	 * @param location the initial position and rotation in a loaded world
	 * @param size     the Phantom size, as Phantom#setSize uses (0 is the smallest)
	 * @return the fake Phantom instance; no packets are sent until it is shown
	 */
	@NotNull
	abstract FakePhantom createFakePhantom(@NotNull Location location, int size);

	/**
	 * Returns this server version's encounter AI editor for endermen.
	 *
	 * @return the enderman AI editor
	 */
	@NotNull
	abstract EndermanAIUtils getEndermanAI();

	/**
	 * Returns this server version's encounter AI editor for endermites.
	 *
	 * @return the endermite AI editor
	 */
	@NotNull
	abstract EndermiteAIUtils getEndermiteAI();

	/**
	 * Returns this server version's encounter AI editor for phantoms.
	 *
	 * @return the phantom AI editor
	 */
	@NotNull
	abstract PhantomAIUtils getPhantomAI();

	/**
	 * Creates a client-only fishing bobber with a real fishing line, cast by an
	 * invisible, unlisted fake player. No entity is added to the server world.
	 * Callers own viewer updates and must destroy the line for its viewers when
	 * finished. Use {@link FakeFishingLine#anglerForHand(Location)} to place the
	 * angler so the line starts at a given point.
	 * <p>
	 * The fake player for an angler id is created once and reused, so pass a stable
	 * id (such as the owning entity's UUID) rather than a random one.
	 *
	 * @param anglerId a stable id for whoever is fishing
	 * @param angler   the angler's feet position and facing, in a loaded world
	 * @param bobber   the bobber's starting position, in the same world
	 * @return the fishing line, or null on adapters that do not support it; no
	 *         packets are sent until it is shown
	 */
	@Nullable
	default FakeFishingLine createFakeFishingLine(@NotNull UUID anglerId, @NotNull Location angler,
			@NotNull Location bobber) {
		return null;
	}
}
