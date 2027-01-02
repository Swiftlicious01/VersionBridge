package com.swiftlicious.versionbridge.nms.entity.zombie;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.swiftlicious.versionbridge.nms.entity.FakeNamedEntity;

/**
 * A zombie that exists only on the screens it is sent to, such as one a
 * player is disguised as. The server never holds it, so it has no AI,
 * collisions or drops; everything it does is sent to each viewer.
 *
 * <p>
 * Its name, equipment and glow are kept here and sent with
 * {@link #spawn(Player)}, {@link #updateMetaData(Player)} and
 * {@link #updateEquipment(Player)}.
 * </p>
 *
 * @since 1.0.14
 */
public interface FakeZombie extends FakeNamedEntity {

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
	 *
	 * @param slot the slot
	 * @param item the item
	 */
	void equipment(@NotNull EquipmentSlot slot, @Nullable ItemStack item);

	/** Sends its equipment to one viewer. */
	void updateEquipment(@NotNull Player viewer);

	/**
	 * Whether it glows. Sent with the next {@link #updateMetaData(Player)} or
	 * spawn.
	 */
	void glowing(boolean glowing);

	/**
	 * Whether it glows for one viewer only; everyone else sees it as
	 * {@link #glowing(boolean)} has it. Sent to that viewer now, if they see it,
	 * and kept through every later update and spawn for them.
	 *
	 * @param viewer  who sees it glow
	 * @param glowing whether they do
	 * @since 1.0.22
	 */
	default void glowing(@NotNull Player viewer, boolean glowing) {
	}

	/** Swings its main arm for one viewer, as a hit does. */
	void swing(@NotNull Player viewer);

	/**
	 * Flashes it red for one viewer, as being hurt does.
	 *
	 * @param viewer who sees it
	 * @param yaw    the direction the hit came from
	 */
	void hurt(@NotNull Player viewer, float yaw);

	/**
	 * Plays its death for one viewer: it falls over and turns red, as a zombie
	 * killed in the world does. It stays lying there until it is destroyed.
	 *
	 * @param viewer who sees it
	 * @since 1.0.18
	 */
	void die(@NotNull Player viewer);

	/**
	 * Text over the zombie that rides on it, so it moves with it, sitting where
	 * a name tag does; it can have several lines. Null takes it away. Shown to
	 * its viewers now and with every spawn after. While it is there the game
	 * hides the zombie's own name, as it does for anything ridden, so put the
	 * name in it too.
	 *
	 * @param json the text, as JSON; null for none
	 * @return whether it can be shown: false before Minecraft 1.20.5, where
	 *         nothing is shown
	 * @since 1.0.19
	 */
	default boolean label(@Nullable String json) {
		return false;
	}

	/** Removes it from every viewer's screen. */
	void destroyAll();

	/** Where it was last moved to. */
	@NotNull
	Location getLocation();
}
