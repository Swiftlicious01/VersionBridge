package com.swiftlicious.versionbridge.spigot.v1_19_r1;

import java.util.List;

import org.bukkit.craftbukkit.v1_19_R1.entity.CraftMob;
import org.bukkit.entity.Phantom;

import com.swiftlicious.versionbridge.nms.encounter.PhantomAIUtils;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.WrappedGoal;

/**
 * Encounter AI for phantoms: no goals, and the phantom is unaware, so it skips
 * its goals, pathfinding and own steering every tick. Its movement physics still
 * runs, so the velocity the encounter sets moves it.
 */
public final class PhantomAIGoals implements PhantomAIUtils {

	@Override
	public void prepareControlledFlight(Phantom phantom) {
		final Mob handle = ((CraftMob) phantom).getHandle();
		for (WrappedGoal wrapped : List.copyOf(handle.goalSelector.getAvailableGoals()))
			handle.goalSelector.removeGoal(wrapped.getGoal());
		for (WrappedGoal wrapped : List.copyOf(handle.targetSelector.getAvailableGoals()))
			handle.targetSelector.removeGoal(wrapped.getGoal());
		phantom.setAI(true);
		phantom.setAware(false);
		phantom.setGravity(false);
	}
}
