package com.swiftlicious.versionbridge.spigot.r26_3;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;

import com.mojang.authlib.GameProfile;
import com.swiftlicious.versionbridge.nms.entity.fishing.FakeFishingLine;
import com.swiftlicious.versionbridge.nms.util.SelfIncreaseEntityID;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.component.SwingAnimation;

/**
 * A fishing bobber and line that only exist on the viewers' clients. The game
 * only draws a line from a bobber owned by a player, so the bobber is owned by
 * an invisible fake player (the angler) that is never added to the world.
 * The angler is a spectator, so it cannot be clicked, and is never listed in
 * the player list.
 */
public class FishingLineInstance implements FakeFishingLine {

	/** Fake players by angler and world; making one is costly, so each is made once. */
	private static final Map<AnglerKey, ServerPlayer> ANGLERS = new ConcurrentHashMap<>();

	/** How often, in bobber moves, the angler swings to keep its body facing the bobber. */
	private static final int SWING_EVERY = 4;

	private record AnglerKey(UUID angler, UUID world) {
	}

	private final ServerLevel level;
	private final ServerPlayer angler;
	private final int anglerID = SelfIncreaseEntityID.getAndIncrease();
	private final int bobberID = SelfIncreaseEntityID.getAndIncrease();
	private final UUID bobberUUID = UUID.randomUUID();
	private final Location anglerLocation;
	private Location bobberLocation;
	private int moves;

	public FishingLineInstance(UUID anglerId, Location angler, Location bobber) {
		this.level = ((CraftWorld) angler.getWorld()).getHandle();
		this.anglerLocation = angler.clone();
		this.bobberLocation = bobber.clone();
		// Let go of fake players whose world has been unloaded, and the world with them.
		ANGLERS.keySet().removeIf(key -> Bukkit.getWorld(key.world()) == null);
		this.angler = ANGLERS.computeIfAbsent(new AnglerKey(anglerId, angler.getWorld().getUID()),
				key -> createAngler(level, key.angler()));
	}

	private static ServerPlayer createAngler(ServerLevel level, UUID anglerId) {
		final UUID id = UUID.nameUUIDFromBytes(("VersionBridge:fishing-line:" + anglerId).getBytes(StandardCharsets.UTF_8));
		// Profile names are limited to 16 characters.
		final String name = "vb" + id.toString().substring(0, 8);
		final ServerPlayer fake = new ServerPlayer(level.getServer(), level, new GameProfile(id, name), ClientInformation.createDefault());
		try {
			// It never earns advancements; stop it listening for them.
			fake.getAdvancements().clearTriggers();
		} catch (RuntimeException ignored) {
		}
		fake.setInvisible(true);
		return fake;
	}

	/** Puts the shared fake player where this line's angler stands. */
	private void placeAngler() {
		angler.setId(anglerID);
		angler.setPos(anglerLocation.getX(), anglerLocation.getY(), anglerLocation.getZ());
		angler.setYRot(anglerLocation.getYaw());
		angler.setXRot(anglerLocation.getPitch());
		angler.setYHeadRot(anglerLocation.getYaw());
	}

	private byte headYaw() {
		return (byte) (int) Math.floor(anglerLocation.getYaw() * 256.0 / 360.0);
	}

	private static void send(ServerPlayer viewer, Packet<?> packet) {
		viewer.connection.send(packet);
	}

	private boolean canSee(Player viewer) {
		return viewer != null && viewer.isOnline() && viewer.getWorld().equals(anglerLocation.getWorld());
	}

	@Override
	public void spawn(Player viewer) {
		if (!canSee(viewer))
			return;
		final ServerPlayer handle = ((CraftPlayer) viewer).getHandle();
		placeAngler();
		send(handle, anglerInfo());
		send(handle, new ClientboundAddEntityPacket(anglerID, angler.getUUID(), anglerLocation.getX(),
				anglerLocation.getY(), anglerLocation.getZ(), anglerLocation.getPitch(), anglerLocation.getYaw(),
				EntityTypes.PLAYER, 0, Vec3.ZERO, anglerLocation.getYaw()));
		send(handle, anglerData());
		send(handle, new ClientboundRotateHeadPacket(angler, headYaw()));
		// A swinging player turns its body to where it looks, and the line hangs from the body.
		send(handle, new ClientboundSwingAnimationPacket(angler, InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT));
		// The bobber's owner must already exist on the client, or the bobber is thrown away.
		send(handle, new ClientboundAddEntityPacket(bobberID, bobberUUID, bobberLocation.getX(), bobberLocation.getY(),
				bobberLocation.getZ(), 0F, 0F, EntityTypes.FISHING_BOBBER, anglerID, Vec3.ZERO, 0D));
		send(handle, new ClientboundSetEntityMotionPacket(bobberID, Vec3.ZERO));
	}

	@Override
	public void destroy(Player viewer) {
		if (viewer == null || !viewer.isOnline())
			return;
		final ServerPlayer handle = ((CraftPlayer) viewer).getHandle();
		send(handle, new ClientboundRemoveEntitiesPacket(bobberID, anglerID));
		send(handle, new ClientboundPlayerInfoRemovePacket(List.of(angler.getUUID())));
	}

	@Override
	public void moveBobber(Player viewer, Location bobber) {
		this.bobberLocation = bobber.clone();
		if (!canSee(viewer))
			return;
		final ServerPlayer handle = ((CraftPlayer) viewer).getHandle();
		final PositionMoveRotation position = new PositionMoveRotation(
				new Vec3(bobber.getX(), bobber.getY(), bobber.getZ()), Vec3.ZERO, 0F, 0F);
		final Set<Relative> absolute = EnumSet.noneOf(Relative.class);
		send(handle, new ClientboundTeleportEntityPacket(bobberID, position, absolute, false));
		// The client runs the bobber's own physics between moves; keep it from sinking.
		send(handle, new ClientboundSetEntityMotionPacket(bobberID, Vec3.ZERO));
		if (moves++ % SWING_EVERY == 0) {
			placeAngler();
			send(handle, new ClientboundSwingAnimationPacket(angler, InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT));
		}
	}

	/**
	 * Tells the client about the angler: unlisted, and a spectator so it cannot
	 * be clicked or block clicks meant for what stands in front of it.
	 */
	private ClientboundPlayerInfoUpdatePacket anglerInfo() {
		final ClientboundPlayerInfoUpdatePacket.Entry entry = new ClientboundPlayerInfoUpdatePacket.Entry(
				angler.getUUID(), angler.getGameProfile(), false, 0, GameType.SPECTATOR, null, false, 0, null);
		final EnumSet<ClientboundPlayerInfoUpdatePacket.Action> actions = EnumSet.of(
				ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER,
				ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE);
		// This server has no constructor that takes entries, so fill the packet's entry list.
		final ClientboundPlayerInfoUpdatePacket packet = new ClientboundPlayerInfoUpdatePacket(actions,
				Collections.<ServerPlayer>emptyList());
		try {
			for (Field field : ClientboundPlayerInfoUpdatePacket.class.getDeclaredFields()) {
				if (!Modifier.isStatic(field.getModifiers()) && List.class.isAssignableFrom(field.getType())) {
					field.setAccessible(true);
					field.set(packet, List.of(entry));
					return packet;
				}
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			throw new IllegalStateException("Could not fill the fishing angler's player info", e);
		}
		throw new IllegalStateException("The player info packet has no entry list");
	}

	/** The angler is invisible, which also hides its name and shadow. */
	private ClientboundSetEntityDataPacket anglerData() {
		return new ClientboundSetEntityDataPacket(anglerID, List.<SynchedEntityData.DataValue<?>>of(
				SynchedEntityData.DataValue.create(new EntityDataAccessor<>(0, EntityDataSerializers.BYTE), (byte) 0x20)));
	}

	@Override
	public Location getAnglerLocation() {
		return anglerLocation.clone();
	}

	@Override
	public Location getBobberLocation() {
		return bobberLocation.clone();
	}

	@Override
	public int anglerEntityID() {
		return anglerID;
	}

	@Override
	public int bobberEntityID() {
		return bobberID;
	}
}
