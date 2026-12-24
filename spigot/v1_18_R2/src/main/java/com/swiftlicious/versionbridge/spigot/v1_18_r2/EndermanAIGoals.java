package com.swiftlicious.versionbridge.spigot.v1_18_r2;

import java.util.List;

import org.bukkit.craftbukkit.v1_18_R2.entity.CraftLivingEntity;
import org.bukkit.craftbukkit.v1_18_R2.entity.CraftMob;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.LivingEntity;

import com.swiftlicious.versionbridge.nms.encounter.EndermanAIUtils;

import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;

/**
 * Encounter AI for endermen: only floating, melee chasing of the encounter's target and
 * striking back remain. Block pickup and placing, freezing when stared at,
 * teleporting toward a target and stare-only targeting are vanilla goals, all
 * removed here.
 */
public final class EndermanAIGoals implements EndermanAIUtils {

	@Override
	public void prepareEncounterAI(Enderman enderman) {
		final PathfinderMob handle = (PathfinderMob) ((CraftMob) enderman).getHandle();
		for (WrappedGoal wrapped : List.copyOf(handle.goalSelector.getAvailableGoals()))
			handle.goalSelector.removeGoal(wrapped.getGoal());
		for (WrappedGoal wrapped : List.copyOf(handle.targetSelector.getAvailableGoals()))
			handle.targetSelector.removeGoal(wrapped.getGoal());
		handle.goalSelector.addGoal(0, new FloatGoal(handle));
		handle.goalSelector.addGoal(2, new MeleeAttackGoal(handle, 1.0D, false));
		handle.targetSelector.addGoal(1, new HurtByTargetGoal(handle));
	}

	@Override
	public void setTarget(Enderman enderman, LivingEntity target) {
		if (target == null || !target.isValid() || target.isDead()
				|| !enderman.getWorld().getUID().equals(target.getWorld().getUID())) {
			enderman.setTarget(null);
			return;
		}
		final PathfinderMob handle = (PathfinderMob) ((CraftMob) enderman).getHandle();
		if (!handle.canAttack(((CraftLivingEntity) target).getHandle())) {
			enderman.setTarget(null);
			return;
		}
		enderman.setTarget(target);
		// Endermen are neutral mobs: keep it angry so vanilla does not drop the target.
		if (handle instanceof net.minecraft.world.entity.NeutralMob neutral)
			neutral.startPersistentAngerTimer();
	}
}
