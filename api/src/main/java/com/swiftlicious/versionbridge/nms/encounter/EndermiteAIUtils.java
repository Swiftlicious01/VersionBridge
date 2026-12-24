package com.swiftlicious.versionbridge.nms.encounter;

import org.bukkit.entity.Endermite;
import org.bukkit.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Encounter AI for endermites. Replaces vanilla wandering and target picking
 * with an encounter-controlled fighter: it floats in liquid, chases and hits
 * the target the encounter sets, and strikes back at whatever hurts it. Call
 * on the server thread.
 */
public interface EndermiteAIUtils {

	/**
	 * Replaces the endermite's goals with the encounter set. Call once after
	 * spawning; calling again resets the goals to that set.
	 *
	 * @param endermite an encounter-owned endermite
	 */
	void prepareEncounterAI(@NotNull Endermite endermite);

	/**
	 * Sets the endermite's target, or clears it. An invalid, dead or other-world
	 * target, or one the endermite cannot attack, clears it.
	 *
	 * @param endermite the endermite
	 * @param target    the target, or null to clear it
	 */
	void setTarget(@NotNull Endermite endermite, @Nullable LivingEntity target);
}
