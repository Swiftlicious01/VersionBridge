package com.swiftlicious.versionbridge.nms.entity.fishing;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * A client-only fishing bobber with a real fishing line. The game only draws a
 * line from a bobber whose owner is a player, so each line is a pair: an
 * invisible, unlisted fake player (the angler) and the bobber it owns. Nothing
 * is added to the server world. Callers own viewer updates and must destroy the
 * line for every viewer they showed it to.
 */
public interface FakeFishingLine {

	/** Standing eye height of a player; the line hangs from just below it. */
	double EYE_HEIGHT = 1.62;

	/**
	 * Where an angler must stand so the line starts at {@code hand}. The game draws
	 * a remote player's line from a point beside and in front of its eyes; this
	 * undoes that offset for an angler facing {@code hand}'s yaw with an empty main
	 * hand, which puts the line on its left side.
	 *
	 * @param hand where the line should start, facing the way the line is cast
	 * @return the angler's feet, facing the same way
	 */
	@NotNull
	static Location anglerForHand(@NotNull Location hand) {
		final double yaw = Math.toRadians(hand.getYaw());
		final double sin = Math.sin(yaw);
		final double cos = Math.cos(yaw);
		// Main arm is the right one; without a rod in it the line moves to the left.
		final double side = -0.35;
		final double forward = 0.8;
		final double x = hand.getX() - (-cos * side - sin * forward);
		final double y = hand.getY() + 0.45 - EYE_HEIGHT;
		final double z = hand.getZ() - (-sin * side + cos * forward);
		return new Location(hand.getWorld(), x, y, z, hand.getYaw(), 0F);
	}

	/**
	 * Shows the angler and then its bobber to a viewer. The angler is always sent
	 * first, because the game discards a bobber whose owner it does not know.
	 *
	 * @param viewer the player who should see the line
	 */
	void spawn(@NotNull Player viewer);

	/**
	 * Removes the bobber and its angler for a viewer.
	 *
	 * @param viewer the player who was shown the line
	 */
	void destroy(@NotNull Player viewer);

	/**
	 * Moves the bobber for a viewer and stops it drifting between moves. Call it
	 * every tick to keep the bobber steady, or with small changes to make it bob.
	 *
	 * @param viewer the player who was shown the line
	 * @param bobber the bobber's new position
	 */
	void moveBobber(@NotNull Player viewer, @NotNull Location bobber);

	/** @return the angler's feet position */
	@NotNull
	Location getAnglerLocation();

	/** @return the bobber's latest position */
	@NotNull
	Location getBobberLocation();

	/** @return the client-side entity id of the angler */
	int anglerEntityID();

	/** @return the client-side entity id of the bobber */
	int bobberEntityID();
}
