package com.swiftlicious.versionbridge.nms.encounter;

import org.bukkit.entity.Enderman;
import org.bukkit.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Encounter AI for endermen. Replaces vanilla enderman behavior with an
 * encounter-controlled fighter: it never picks up or places blocks, never
 * freezes when a player stares at it, never teleports toward or away from a
 * target on its own, and no longer only targets players who look at it. It
 * floats in liquid, chases and hits the target the encounter sets, and strikes
 * back at whatever hurts it. Call on the server thread.
 *
 * Teleports caused by damage or water are not goals; encounters cancel those
 * through Bukkit's EntityTeleportEvent.
 */
public interface EndermanAIUtils {

	/**
	 * Replaces the enderman's goals with the encounter set. Call once after
	 * spawning; calling again resets the goals to that set.
	 *
	 * @param enderman an encounter-owned enderman
	 */
	void prepareEncounterAI(@NotNull Enderman enderman);

	/**
	 * Sets the enderman's target and keeps it angry at it, or clears the target.
	 * An invalid, dead or other-world target, or one the enderman cannot attack,
	 * clears it.
	 *
	 * @param enderman the enderman
	 * @param target   the target, or null to clear it
	 */
	void setTarget(@NotNull Enderman enderman, @Nullable LivingEntity target);
}
