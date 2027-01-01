package com.swiftlicious.versionbridge.nms.entity.player;

import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.swiftlicious.versionbridge.nms.entity.FakeNamedEntity;

/**
 * A figure that looks like a player, with a skin, that exists only on the
 * screens it is sent to. It is never in the tab list and the server never
 * holds it, so it has no AI, collisions or drops; everything it does is sent
 * to each viewer.
 *
 * <p>
 * Its skin, name, equipment, glow and crouch are kept here and sent with
 * {@link #spawn(Player)}, {@link #updateMetaData(Player)} and
 * {@link #updateEquipment(Player)}. It shows no name over its head unless one
 * is given.
 * </p>
 *
 * @since 1.0.15
 */
public interface FakePlayer extends FakeNamedEntity {

	/**
	 * Wears a skin from its texture value, and signature where there is one.
	 * Sent with the next spawn.
	 *
	 * @param value     the textures property's value
	 * @param signature its signature, or null
	 */
	void skin(@NotNull String value, @Nullable String signature);

	/**
	 * Wears a player's skin, looked up by the viewer's game. Sent with the next
	 * spawn.
	 *
	 * @param id   the player's id, or null to look them up by name
	 * @param name the player's name, or null to look them up by id
	 */
	void skinOf(@Nullable UUID id, @Nullable String name);

	/**
	 * Wears one of the game's own default skins: the one a player with this id
	 * and no skin of their own gets, so different ids give different skins and
	 * arm widths. Nothing is looked up. Sent with the next spawn.
	 *
	 * @param id picks the skin
	 * @since 1.0.17
	 */
	void defaultSkin(@NotNull UUID id);

	/**
	 * Moves it for one viewer, its body and head turned to the location's yaw
	 * and its head to its pitch.
	 *
	 * @param viewer   who sees it move
	 * @param location where it stands now
	 * @param onGround whether it stands on the ground, for the client's smoothing
	 */
	void move(@NotNull Player viewer, @NotNull Location location, boolean onGround);

	/**
	 * What it holds or wears in one slot; null or air leaves the slot empty.
	 * Sent with the next {@link #updateEquipment(Player)} or spawn.
	 */
	void equipment(@NotNull EquipmentSlot slot, @Nullable ItemStack item);

	/** Sends its equipment to one viewer. */
	void updateEquipment(@NotNull Player viewer);

	/** Whether it glows. Sent with the next {@link #updateMetaData(Player)} or spawn. */
	void glowing(boolean glowing);

	/** Whether it crouches. Sent with the next {@link #updateMetaData(Player)} or spawn. */
	void crouching(boolean crouching);

	/** Swings its main arm for one viewer, as a hit does. */
	void swing(@NotNull Player viewer);

	/**
	 * Flashes it red for one viewer, as being hurt does.
	 *
	 * @param viewer who sees it
	 * @param yaw    the direction the hit came from
	 */
	void hurt(@NotNull Player viewer, float yaw);

	/** Removes it from every viewer's screen. */
	void destroyAll();

	/** Where it was last moved to. */
	@NotNull
	Location getLocation();
}
