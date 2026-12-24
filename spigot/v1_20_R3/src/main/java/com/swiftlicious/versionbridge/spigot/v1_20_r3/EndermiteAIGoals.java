package com.swiftlicious.versionbridge.spigot.v1_20_r3;

import java.util.List;

import org.bukkit.craftbukkit.v1_20_R3.entity.CraftLivingEntity;
import org.bukkit.craftbukkit.v1_20_R3.entity.CraftMob;
import org.bukkit.entity.Endermite;
import org.bukkit.entity.LivingEntity;

import com.swiftlicious.versionbridge.nms.encounter.EndermiteAIUtils;

import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;

/**
 * Encounter AI for endermites: only floating, melee chasing of the encounter's
 * target and striking back remain; vanilla wandering and player targeting are
 * removed.
 */
public final class EndermiteAIGoals implements EndermiteAIUtils {

	@Override
	public void prepareEncounterAI(Endermite endermite) {
		final PathfinderMob handle = (PathfinderMob) ((CraftMob) endermite).getHandle();
		for (WrappedGoal wrapped : List.copyOf(handle.goalSelector.getAvailableGoals()))
			handle.goalSelector.removeGoal(wrapped.getGoal());
		for (WrappedGoal wrapped : List.copyOf(handle.targetSelector.getAvailableGoals()))
			handle.targetSelector.removeGoal(wrapped.getGoal());
		handle.goalSelector.addGoal(0, new FloatGoal(handle));
		handle.goalSelector.addGoal(2, new MeleeAttackGoal(handle, 1.0D, false));
		handle.targetSelector.addGoal(1, new HurtByTargetGoal(handle));
	}

	@Override
	public void setTarget(Endermite endermite, LivingEntity target) {
		if (target == null || !target.isValid() || target.isDead()
				|| !endermite.getWorld().getUID().equals(target.getWorld().getUID())) {
			endermite.setTarget(null);
			return;
		}
		final PathfinderMob handle = (PathfinderMob) ((CraftMob) endermite).getHandle();
		if (!handle.canAttack(((CraftLivingEntity) target).getHandle())) {
			endermite.setTarget(null);
			return;
		}
		endermite.setTarget(target);
	}
}
