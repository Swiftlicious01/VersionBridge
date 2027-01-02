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
import com.swiftlicious.versionbridge.nms.entity.zombie.FakeZombie;

import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.FriendlyByteBuf;
import io.netty.buffer.Unpooled;

/**
 * A zombie only its viewers see, such as one a player is disguised as. It is
 * never added to the server world.
 */
public final class ZombieInstance implements FakeZombie {

	private final UUID worldId;
	private final net.minecraft.world.entity.Mob zombie;
	private final Map<UUID, ViewerState> viewers = new HashMap<>();
	private final Map<EquipmentSlot, org.bukkit.inventory.ItemStack> equipment = new EnumMap<>(EquipmentSlot.class);

	private Location location;
	private String name;
	private boolean glowing;
	/** Who sees it glow whatever glowing says. */
	private final java.util.Set<java.util.UUID> glowingFor = new java.util.HashSet<>();
	private boolean onGround = true;

	/** The text over it, riding on it; null for none. */
	private TextDisplayInstance label;
	/** How far over the zombie's head the label sits, in blocks. */
	private static final float LABEL_RAISE = 0.3F;

	private record ViewerState(Player player, Location location) {
	}

	public ZombieInstance(Location location) {
		this(location, null);
	}

	/**
	 * A fake mob of any living kind, shown and moved as the zombie is; a kind
	 * this server can't make, or one that isn't a mob, is a zombie.
	 */
	public ZombieInstance(Location location, org.bukkit.entity.EntityType type) {
		this.location = location.clone();
		this.worldId = Objects.requireNonNull(location.getWorld()).getUID();
		final ServerLevel world = ((CraftWorld) location.getWorld()).getHandle();
		this.zombie = type == null || type == org.bukkit.entity.EntityType.ZOMBIE ? new Zombie(EntityType.ZOMBIE, world)
				: mob(type, location, world);
		this.zombie.setNoAi(true);
		this.zombie.setSilent(true);
		this.zombie.setInvulnerable(true);
		position(location, true);
		// Never add this entity to the server world.
	}

	/** A mob of a kind, never added to the world; a zombie when the kind can't be made as a mob. */
	private static net.minecraft.world.entity.Mob mob(org.bukkit.entity.EntityType type, Location location,
			ServerLevel world) {
		org.bukkit.entity.Entity created = null;
		try {
			final Class<? extends org.bukkit.entity.Entity> entityClass = type.getEntityClass();
			if (entityClass != null)
				created = location.getWorld().createEntity(location, entityClass);
		} catch (RuntimeException unsupported) {
			created = null;
		}
		final net.minecraft.world.entity.Entity made = created instanceof org.bukkit.craftbukkit.v1_21_R7.entity.CraftEntity craft
				? craft.getHandle()
				: null;
		return made instanceof net.minecraft.world.entity.Mob mob ? mob : new Zombie(EntityType.ZOMBIE, world);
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
		handle.connection.send(metaPacket(player));
		handle.connection.send(new ClientboundRotateHeadPacket(zombie, packedAngle(location.getYaw())));
		handle.connection.send(equipmentPacket());
		if (label != null) {
			// Spawned where the zombie is now: a rider left in an area the game hasn't loaded never follows it.
			label.location(location);
			label.spawn(player);
			handle.connection.send(passengersPacket());
			handle.connection.send(labelOffsetPacket());
		}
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
		((CraftPlayer) removed.player()).getHandle().connection.send(label == null
				? new ClientboundRemoveEntitiesPacket(zombie.getId())
				: new ClientboundRemoveEntitiesPacket(zombie.getId(), label.entityID()));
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
	public void glowing(Player viewer, boolean glowing) {
		if (glowing ? glowingFor.add(viewer.getUniqueId()) : glowingFor.remove(viewer.getUniqueId()))
			updateMetaData(viewer);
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
		((CraftPlayer) player).getHandle().connection.send(metaPacket(player));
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
	public boolean label(String json) {
		if (json == null) {
			if (label != null)
				for (ViewerState viewer : new ArrayList<>(viewers.values()))
					if (viewer.player().isOnline())
						label.destroy(viewer.player());
			label = null;
			return true;
		}
		final boolean fresh = label == null;
		if (fresh) {
			label = new TextDisplayInstance(location);
			// The dark backing a name tag has.
			label.rgba(0, 0, 0, 64);
		}
		label.name(json);
		for (ViewerState viewer : new ArrayList<>(viewers.values())) {
			if (!viewer.player().isOnline())
				continue;
			if (fresh) {
				label.spawn(viewer.player());
				((CraftPlayer) viewer.player()).getHandle().connection.send(passengersPacket());
				((CraftPlayer) viewer.player()).getHandle().connection.send(labelOffsetPacket());
			} else
				label.updateMetaData(viewer.player());
		}
		return true;
	}

	/**
	 * The label raised off the zombie's head to where a name tag sits: riding,
	 * it starts right on top of the head.
	 */
	private ClientboundSetEntityDataPacket labelOffsetPacket() {
		return new ClientboundSetEntityDataPacket(label.entityID(),
				List.of(SynchedEntityData.DataValue.create(new EntityDataAccessor<>(11, EntityDataSerializers.VECTOR3),
						new org.joml.Vector3f(0F, LABEL_RAISE, 0F))));
	}

	/** The label riding the zombie, so the viewer's game keeps it on its head. */
	private ClientboundSetPassengersPacket passengersPacket() {
		final FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
		buffer.writeVarInt(zombie.getId());
		buffer.writeVarIntArray(new int[] { label.entityID() });
		return ClientboundSetPassengersPacket.STREAM_CODEC.decode(buffer);
	}

	@Override
	public void die(Player viewer) {
		if (!viewers.containsKey(viewer.getUniqueId()) || !canView(viewer))
			return;
		((CraftPlayer) viewer).getHandle().connection.send(new ClientboundEntityEventPacket(zombie, (byte) 3));
		if (label != null)
			label.destroy(viewer);
	}

	@Override
	public Location getLocation() {
		return location.clone();
	}

	private ClientboundSetEntityDataPacket metaPacket(Player viewer) {
		final List<SynchedEntityData.DataValue<?>> values = new ArrayList<>();
		values.add(SynchedEntityData.DataValue.create(new EntityDataAccessor<>(0, EntityDataSerializers.BYTE),
				glowing || glowingFor.contains(viewer.getUniqueId()) ? (byte) 0x40 : (byte) 0));
		values.add(SynchedEntityData.DataValue.create(new EntityDataAccessor<>(2, EntityDataSerializers.OPTIONAL_COMPONENT),
				name == null ? Optional.empty() : Optional.of(CraftChatMessage.fromJSON(name))));
		values.add(SynchedEntityData.DataValue.create(new EntityDataAccessor<>(3, EntityDataSerializers.BOOLEAN),
				name != null));
		return new ClientboundSetEntityDataPacket(zombie.getId(), values);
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

	/** The hands and armor slots a zombie shows. */
	private static boolean isWorn(EquipmentSlot slot) {
		return switch (slot.name()) {
		case "HAND", "OFF_HAND", "HEAD", "CHEST", "LEGS", "FEET" -> true;
		default -> false;
		};
	}
}
