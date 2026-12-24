package com.swiftlicious.versionbridge.nms.encounter;

import org.bukkit.entity.Phantom;
import org.jetbrains.annotations.NotNull;

/**
 * Encounter AI for phantoms. Hands a phantom's flight entirely to the
 * encounter: vanilla circling, swooping and target picking stop, and its own
 * steering no longer overrides the velocity the encounter sets each tick.
 * Physics still moves it by that velocity. Call on the server thread.
 */
public interface PhantomAIUtils {

	/**
	 * Removes the phantom's goals and stops its own steering, keeping it
	 * pickable but without gravity. The encounter then sets its velocity,
	 * rotation and target each tick.
	 *
	 * @param phantom an encounter-owned phantom
	 */
	void prepareControlledFlight(@NotNull Phantom phantom);
}
