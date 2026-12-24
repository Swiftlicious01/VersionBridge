package com.swiftlicious.versionbridge.nms.entity.dragon;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import com.swiftlicious.versionbridge.nms.entity.FakeEntity;

/**
 * A client-only Ender Dragon for cosmetic animations, such as a death
 * animation. It is never added to the server world, so it has no AI, hitbox,
 * drops or dragon fight.
 *
 * @since 1.0.11
 */
public interface FakeDragon extends FakeEntity {

	/**
	 * Updates the fake dragon's position and rotation for the specified viewer.
	 * Spawns the visual entity first if it is not already tracked for that viewer.
	 * The dragon's model faces the opposite way to its yaw.
	 *
	 * @param viewer   the player receiving the visual update
	 * @param location the destination, including yaw and pitch, in the same world
	 */
	void teleport(Player viewer, Location location);

	/**
	 * Removes the fake dragon from all tracked viewers' clients and clears viewer
	 * tracking. Does not remove or modify any real server entity.
	 */
	void destroyAll();
}
