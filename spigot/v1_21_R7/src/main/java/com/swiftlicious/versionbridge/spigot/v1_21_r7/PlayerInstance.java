package com.swiftlicious.versionbridge.spigot.v1_21_r7;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.craftbukkit.v1_21_R7.CraftEquipmentSlot;
import org.bukkit.craftbukkit.v1_21_R7.CraftWorld;
import org.bukkit.craftbukkit.v1_21_R7.entity.CraftPlayer;
import org.bukkit.craftbukkit.v1_21_R7.inventory.CraftItemStack;
import org.bukkit.craftbukkit.v1_21_R7.util.CraftChatMessage;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;

import com.mojang.datafixers.util.Pair;
import com.swiftlicious.versionbridge.nms.entity.player.FakePlayer;

import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

/**
 * A figure like a player, with a skin, only its viewers see: a mannequin,
 * which is never in the tab list. It is never added to the server world.
 */
public final class PlayerInstance implements FakePlayer {

	private final UUID worldId;
	private final Mannequin zombie;
	private final Map<UUID, ViewerState> viewers = new HashMap<>();
	private final Map<EquipmentSlot, org.bukkit.inventory.ItemStack> equipment = new EnumMap<>(EquipmentSlot.class);

	private Location location;
	private String name;
	private boolean glowing;
	private boolean crouching;
	private boolean onGround = true;

	private record ViewerState(Player player, Location location) {
	}

	public PlayerInstance(Location location) {
		this.location = location.clone();
		this.worldId = Objects.requireNonNull(location.getWorld()).getUID();
		final ServerLevel world = ((CraftWorld) location.getWorld()).getHandle();
		this.zombie = new Mannequin(EntityType.MANNEQUIN, world);
		this.zombie.setSilent(true);
		this.zombie.setInvulnerable(true);
		// No "NPC" line under it.
		this.zombie.setHideDescription(true);
		position(location, true);
		// Never add this entity to the server world.
	}

	private void position(Location target, boolean onGround) {
		zombie.setPos(target.getX(), target.getY(), target.getZ());
		zombie.setYRot(target.getYaw());
		zombie.setXRot(target.getPitch());
		zombie.setYHeadRot(target.getYaw());
		zombie.setYBodyRot(target.getYaw());
		zombie.setOnGround(onGround);
		this.onGround = onGround;
	}

	private boolean canView(Player player) {
		return player.isOnline() && player.getWorld().getUID().equals(worldId);
	}

	private static byte packedAngle(float angle) {
		return (byte) Math.floor(angle * 256.0 / 360.0);
	}

	private static long packedPosition(double coordinate) {
		return Math.round(coordinate * 4096.0);
	}

	private void sendSpawn(Player player) {
		final ServerPlayer handle = ((CraftPlayer) player).getHandle();
		position(location, onGround);
		handle.connection.send(new ClientboundAddEntityPacket(zombie.getId(), zombie.getUUID(), location.getX(),
				location.getY(), location.getZ(), location.getPitch(), location.getYaw(), zombie.getType(), 0, Vec3.ZERO,
				location.getYaw()));
		viewers.put(player.getUniqueId(), new ViewerState(player, location.clone()));
		handle.connection.send(metaPacket());
		handle.connection.send(new ClientboundRotateHeadPacket(zombie, packedAngle(location.getYaw())));
		handle.connection.send(equipmentPacket());
	}

	@Override
	public void spawn(Player player) {
		if (!canView(player) || viewers.containsKey(player.getUniqueId()))
			return;
		sendSpawn(player);
	}

	@Override
	public void move(Player viewer, Location target, boolean onGround) {
		location = target.clone();
		if (target.getWorld() == null || !target.getWorld().getUID().equals(worldId) || !canView(viewer)) {
			destroy(viewer);
			return;
		}
		if (!viewers.containsKey(viewer.getUniqueId())) {
			sendSpawn(viewer);
			return;
		}
		final ViewerState previous = viewers.get(viewer.getUniqueId());
		final long dx = packedPosition(target.getX()) - packedPosition(previous.location().getX());
		final long dy = packedPosition(target.getY()) - packedPosition(previous.location().getY());
		final long dz = packedPosition(target.getZ()) - packedPosition(previous.location().getZ());
		// Relative packets have a limited range; respawn for a large jump.
		if (dx < Short.MIN_VALUE || dx > Short.MAX_VALUE || dy < Short.MIN_VALUE || dy > Short.MAX_VALUE
				|| dz < Short.MIN_VALUE || dz > Short.MAX_VALUE) {
			destroy(viewer);
			sendSpawn(viewer);
			return;
		}
		position(target, onGround);
		final ServerPlayer handle = ((CraftPlayer) viewer).getHandle();
		handle.connection.send(new ClientboundMoveEntityPacket.PosRot(zombie.getId(), (short) dx, (short) dy,
				(short) dz, packedAngle(target.getYaw()), packedAngle(target.getPitch()), onGround));
		handle.connection.send(new ClientboundRotateHeadPacket(zombie, packedAngle(target.getYaw())));
		viewers.put(viewer.getUniqueId(), new ViewerState(viewer, target.clone()));
	}

	@Override
	public void destroy(Player player) {
		final ViewerState removed = viewers.remove(player.getUniqueId());
		if (removed == null || !removed.player().isOnline())
			return;
		((CraftPlayer) removed.player()).getHandle().connection
				.send(new ClientboundRemoveEntitiesPacket(zombie.getId()));
	}

	@Override
	public void destroyAll() {
		for (ViewerState viewer : new ArrayList<>(viewers.values()))
			destroy(viewer.player());
	}

	@Override
	public int entityID() {
		return zombie.getId();
	}

	@Override
	public void name(String json) {
		this.name = json;
	}

	@Override
	public void glowing(boolean glowing) {
		this.glowing = glowing;
	}

	@Override
	public void equipment(EquipmentSlot slot, org.bukkit.inventory.ItemStack item) {
		if (item == null || item.getType().isAir())
			equipment.remove(slot);
		else
			equipment.put(slot, item.clone());
	}

	@Override
	public void updateMetaData(Player player) {
		if (!viewers.containsKey(player.getUniqueId()) || !canView(player))
			return;
		((CraftPlayer) player).getHandle().connection.send(metaPacket());
	}

	@Override
	public void updateEquipment(Player player) {
		if (!viewers.containsKey(player.getUniqueId()) || !canView(player))
			return;
		((CraftPlayer) player).getHandle().connection.send(equipmentPacket());
	}

	@Override
	public void swing(Player viewer) {
		if (!viewers.containsKey(viewer.getUniqueId()) || !canView(viewer))
			return;
		((CraftPlayer) viewer).getHandle().connection.send(new ClientboundAnimatePacket(zombie, 0));
	}

	@Override
	public void hurt(Player viewer, float yaw) {
		if (!viewers.containsKey(viewer.getUniqueId()) || !canView(viewer))
			return;
		((CraftPlayer) viewer).getHandle().connection.send(new ClientboundHurtAnimationPacket(zombie.getId(), yaw));
	}

	@Override
	public Location getLocation() {
		return location.clone();
	}

	private ClientboundSetEntityDataPacket metaPacket() {
		final List<SynchedEntityData.DataValue<?>> values = new ArrayList<>();
		// Sent every time, so turning one off reaches the viewer too.
		values.add(SynchedEntityData.DataValue.create(new EntityDataAccessor<>(0, EntityDataSerializers.BYTE),
				(byte) ((glowing ? 0x40 : 0) | (crouching ? 0x02 : 0))));
		values.add(SynchedEntityData.DataValue.create(new EntityDataAccessor<>(2, EntityDataSerializers.OPTIONAL_COMPONENT),
				name == null ? Optional.empty() : Optional.of(CraftChatMessage.fromJSON(name))));
		values.add(SynchedEntityData.DataValue.create(new EntityDataAccessor<>(3, EntityDataSerializers.BOOLEAN),
				name != null));
		values.add(SynchedEntityData.DataValue.create(new EntityDataAccessor<>(6, EntityDataSerializers.POSE),
				crouching ? Pose.CROUCHING : Pose.STANDING));
		// The rest, such as its skin and hidden description, as the mannequin holds them.
		final List<SynchedEntityData.DataValue<?>> held = zombie.getEntityData().getNonDefaultValues();
		if (held != null)
			for (SynchedEntityData.DataValue<?> value : held)
				if (value.id() != 0 && value.id() != 2 && value.id() != 3 && value.id() != 6)
					values.add(value);
		return new ClientboundSetEntityDataPacket(zombie.getId(), values);
	}

	@Override
	public void skin(String value, String signature) {
		final com.mojang.authlib.properties.Property textures = new com.mojang.authlib.properties.Property("textures",
				value, signature);
		final com.mojang.authlib.GameProfile profile = new com.mojang.authlib.GameProfile(zombie.getUUID(), "npc",
				new com.mojang.authlib.properties.PropertyMap(
						com.google.common.collect.ImmutableMultimap.of("textures", textures)));
		zombie.setProfile(ResolvableProfile.createResolved(profile));
	}

	@Override
	public void skinOf(UUID id, String name) {
		if (id != null)
			zombie.setProfile(ResolvableProfile.createUnresolved(id));
		else if (name != null && !name.isBlank())
			zombie.setProfile(ResolvableProfile.createUnresolved(name));
	}

	@Override
	public void defaultSkin(@NotNull UUID id) {
		// A profile with an id and no skin: the viewer's game picks its default skin from the id.
		zombie.setProfile(ResolvableProfile.createResolved(new com.mojang.authlib.GameProfile(id, "npc")));
	}

	@Override
	public void crouching(boolean crouching) {
		this.crouching = crouching;
	}

	/** Every slot, so one emptied since the last update is emptied for the viewer too. */
	private ClientboundSetEquipmentPacket equipmentPacket() {
		final List<Pair<net.minecraft.world.entity.EquipmentSlot, ItemStack>> items = new ArrayList<>();
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			final net.minecraft.world.entity.EquipmentSlot nmsSlot;
			try {
				nmsSlot = CraftEquipmentSlot.getNMS(slot);
			} catch (RuntimeException unknown) {
				continue;
			}
			if (nmsSlot == null || !isWorn(slot))
				continue;
			final org.bukkit.inventory.ItemStack item = equipment.get(slot);
			items.add(Pair.of(nmsSlot, item == null ? ItemStack.EMPTY : CraftItemStack.asNMSCopy(item)));
		}
		return new ClientboundSetEquipmentPacket(zombie.getId(), items);
	}

	/** The hands and armor slots it shows. */
	private static boolean isWorn(EquipmentSlot slot) {
		return switch (slot.name()) {
		case "HAND", "OFF_HAND", "HEAD", "CHEST", "LEGS", "FEET" -> true;
		default -> false;
		};
	}
}
