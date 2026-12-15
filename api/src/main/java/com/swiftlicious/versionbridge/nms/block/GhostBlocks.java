package com.swiftlicious.versionbridge.nms.block;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;

/**
 * Blocks that exist only on one player's screen, and stay there.
 *
 * <p>
 * {@link Player#sendBlockChange} alone is not enough for blocks a player
 * stands on or builds against: the server does not know they exist, so it keeps
 * telling the client those spots are air (after every block placed or broken
 * nearby, for instance), and the block vanishes until it is sent again. Here
 * every block update on its way to the player is checked first, and one for a
 * spot holding a ghost block is sent as the ghost block instead, so the client
 * never loses it.
 * </p>
 *
 * <p>
 * Everything is found by its shape rather than its name, so the same code works
 * on Spigot's and Paper's mappings alike. Where it cannot be set up,
 * {@link #isFiltering()} is false and ghost blocks are only sent, as
 * {@link Player#sendBlockChange} does.
 * </p>
 */
public final class GhostBlocks {

	/** A ghost block: where, what the player sees, and the same as the server's own types. */
	private record Ghost(@NotNull Location location, @NotNull BlockData data, @NotNull Object position,
			@NotNull Object state) {
	}

	/** Single block update packets, Mojang's name first, then Spigot's. */
	private static final Set<String> BLOCK_UPDATE = Set.of("ClientboundBlockUpdatePacket", "PacketPlayOutBlockChange");
	/** Packets that set many blocks of a chunk section at once. */
	private static final Set<String> SECTION_UPDATE = Set.of("ClientboundSectionBlocksUpdatePacket",
			"PacketPlayOutMultiBlockChange");
	/** Packets that send a whole chunk. */
	private static final Set<String> CHUNK = Set.of("ClientboundLevelChunkWithLightPacket", "ClientboundLevelChunkPacket",
			"PacketPlayOutMapChunk");
	private static final Set<String> POSITION_TYPE = Set.of("BlockPos", "BlockPosition");
	private static final Set<String> LISTENER_TYPE = Set.of("ServerGamePacketListenerImpl", "PlayerConnection");
	private static final Set<String> CONNECTION_TYPE = Set.of("Connection", "NetworkManager");
	/** The handler every server version puts the player's connection under. */
	private static final String PACKET_HANDLER = "packet_handler";

	private final @NotNull Plugin plugin;
	private final @NotNull String handlerName;
	private final @NotNull Map<UUID, Map<Object, Ghost>> ghosts = new ConcurrentHashMap<>();
	private final @Nullable Access access;

	public GhostBlocks(@NotNull Plugin plugin) {
		this.plugin = plugin;
		this.handlerName = "versionbridge_ghost_blocks_" + plugin.getName().toLowerCase(Locale.ROOT);
		Access found = null;
		try {
			found = new Access();
		} catch (ReflectiveOperationException | RuntimeException unsupported) {
			plugin.getLogger().log(Level.WARNING,
					"Ghost blocks can not be kept on screen on this server; they are only sent", unsupported);
		}
		this.access = found;
	}

	/** Whether block updates are checked, so ghost blocks cannot vanish. */
	public boolean isFiltering() {
		return access != null;
	}

	/**
	 * Shows a ghost block to one player. Call it before anything that makes the
	 * server send that spot again, such as in the event of a click that put it
	 * there, so the server's own update for the spot already carries it.
	 */
	public void show(@NotNull Player player, @NotNull Location location, @NotNull BlockData data) {
		final Location spot = blockLocation(location);
		if (access != null) {
			try {
				final Object position = access.position(spot);
				final Ghost ghost = new Ghost(spot, data, position, access.state(data));
				ghosts.computeIfAbsent(player.getUniqueId(), unused -> new ConcurrentHashMap<>()).put(position, ghost);
				access.install(player, this);
			} catch (ReflectiveOperationException | RuntimeException failed) {
				plugin.getLogger().log(Level.WARNING, "Could not keep a ghost block on screen", failed);
			}
		}
		player.sendBlockChange(spot, data);
	}

	/** Takes one ghost block away, showing the player what the world really holds there. */
	public void hide(@NotNull Player player, @NotNull Location location) {
		final Location spot = blockLocation(location);
		final Map<Object, Ghost> own = ghosts.get(player.getUniqueId());
		if (own != null && access != null) {
			try {
				own.remove(access.position(spot));
			} catch (ReflectiveOperationException | RuntimeException failed) {
				plugin.getLogger().log(Level.WARNING, "Could not forget a ghost block", failed);
			}
		}
		if (player.isOnline() && sameWorld(player.getWorld(), spot.getWorld()))
			player.sendBlockChange(spot, spot.getBlock().getBlockData());
		if (own != null && own.isEmpty())
			forget(player);
	}

	/** Takes every ghost block of a player away. */
	public void clear(@NotNull Player player) {
		final Map<Object, Ghost> own = ghosts.remove(player.getUniqueId());
		if (access != null)
			access.uninstall(player, handlerName);
		if (own == null || !player.isOnline())
			return;
		for (Ghost ghost : own.values())
			if (sameWorld(player.getWorld(), ghost.location().getWorld()))
				player.sendBlockChange(ghost.location(), ghost.location().getBlock().getBlockData());
	}

	/** Forgets every ghost block of a player who has left; nothing is sent. */
	public void discard(@NotNull UUID playerId) {
		ghosts.remove(playerId);
	}

	/**
	 * Takes every ghost block away from everyone and the filter out of every
	 * connection. Call it when the plugin stops, so no connection keeps a filter
	 * belonging to a plugin that is gone.
	 */
	public void close() {
		for (UUID id : List.copyOf(ghosts.keySet())) {
			final Player player = plugin.getServer().getPlayer(id);
			if (player != null)
				clear(player);
			else
				ghosts.remove(id);
		}
		if (access == null)
			return;
		for (Player player : plugin.getServer().getOnlinePlayers())
			access.uninstall(player, handlerName);
	}

	/** Sends a player all their ghost blocks again, such as after their chunks were resent. */
	public void resend(@NotNull Player player) {
		final Map<Object, Ghost> own = ghosts.get(player.getUniqueId());
		if (own == null)
			return;
		for (Ghost ghost : own.values())
			if (sameWorld(player.getWorld(), ghost.location().getWorld()))
				player.sendBlockChange(ghost.location(), ghost.data());
	}

	/** Whether a player sees a ghost block at this spot. */
	public boolean has(@NotNull Player player, @NotNull Location location) {
		final Map<Object, Ghost> own = ghosts.get(player.getUniqueId());
		if (own == null || own.isEmpty())
			return false;
		final Location spot = blockLocation(location);
		for (Ghost ghost : own.values())
			if (ghost.location().equals(spot))
				return true;
		return false;
	}

	private void forget(@NotNull Player player) {
		ghosts.computeIfPresent(player.getUniqueId(), (id, own) -> own.isEmpty() ? null : own);
		if (!ghosts.containsKey(player.getUniqueId()) && access != null)
			access.uninstall(player, handlerName);
	}

	private static @NotNull Location blockLocation(@NotNull Location location) {
		return new Location(location.getWorld(), location.getBlockX(), location.getBlockY(), location.getBlockZ());
	}

	private static boolean sameWorld(@Nullable World first, @Nullable World second) {
		return first != null && second != null && first.getUID().equals(second.getUID());
	}

	/**
	 * Sits in one player's connection and swaps the server's updates for spots
	 * holding a ghost block. Runs on the connection's own thread.
	 */
	private static final class Filter extends ChannelOutboundHandlerAdapter {
		private final @NotNull Access access;
		private final @NotNull Map<UUID, Map<Object, Ghost>> ghosts;
		private final @NotNull UUID player;

		private Filter(@NotNull Access access, @NotNull Map<UUID, Map<Object, Ghost>> ghosts, @NotNull UUID player) {
			this.access = access;
			this.ghosts = ghosts;
			this.player = player;
		}

		@Override
		public void write(ChannelHandlerContext context, Object message, ChannelPromise promise) throws Exception {
			final Map<Object, Ghost> own = ghosts.get(player);
			if (own == null || own.isEmpty() || message == null) {
				super.write(context, message, promise);
				return;
			}
			final Class<?> type = message.getClass();
			if (type == access.blockUpdate) {
				final Ghost ghost = own.get(access.blockUpdatePosition.get(message));
				if (ghost != null && access.blockUpdateState.get(message) != ghost.state())
					message = access.blockUpdateConstructor.newInstance(ghost.position(), ghost.state());
				super.write(context, message, promise);
				return;
			}
			if (type == access.sectionUpdate || access.chunk.contains(type)) {
				// The whole area is sent again: the ghost blocks follow it at once.
				super.write(context, message, promise);
				for (Ghost ghost : List.copyOf(own.values()))
					super.write(context, access.blockUpdateConstructor.newInstance(ghost.position(), ghost.state()),
							context.newPromise());
				return;
			}
			super.write(context, message, promise);
		}
	}

	/** The server's own classes and fields, found once. */
	private static final class Access {
		private final Class<?> blockUpdate;
		private final Field blockUpdatePosition;
		private final Field blockUpdateState;
		private final Constructor<?> blockUpdateConstructor;
		private final @Nullable Class<?> sectionUpdate;
		private final Collection<Class<?>> chunk = new ArrayList<>();
		private final Constructor<?> positionConstructor;
		private final Map<Class<?>, Method> stateGetters = new ConcurrentHashMap<>();
		private final Map<Class<?>, Field[]> channelPaths = new ConcurrentHashMap<>();

		private Access() throws ReflectiveOperationException {
			final ClassLoader server = org.bukkit.Bukkit.getServer().getClass().getClassLoader();
			blockUpdate = findPacket(server, BLOCK_UPDATE);
			if (blockUpdate == null)
				throw new ClassNotFoundException("block update packet");
			Field position = null;
			Field state = null;
			for (Field field : blockUpdate.getDeclaredFields()) {
				if (Modifier.isStatic(field.getModifiers()))
					continue;
				if (POSITION_TYPE.contains(field.getType().getSimpleName()))
					position = field;
				else if (state == null)
					state = field;
			}
			if (position == null || state == null)
				throw new NoSuchFieldException("block update packet fields");
			position.setAccessible(true);
			state.setAccessible(true);
			blockUpdatePosition = position;
			blockUpdateState = state;
			blockUpdateConstructor = blockUpdate.getDeclaredConstructor(position.getType(), state.getType());
			blockUpdateConstructor.setAccessible(true);
			positionConstructor = position.getType().getConstructor(int.class, int.class, int.class);
			sectionUpdate = findPacket(server, SECTION_UPDATE);
			for (String name : CHUNK) {
				final Class<?> found = findPacket(server, Set.of(name));
				if (found != null)
					chunk.add(found);
			}
		}

		private static @Nullable Class<?> findPacket(@NotNull ClassLoader loader, @NotNull Set<String> names) {
			for (String name : names) {
				try {
					return Class.forName("net.minecraft.network.protocol.game." + name, false, loader);
				} catch (ClassNotFoundException missing) {
					// The other mapping's name is tried next.
					continue;
				}
			}
			return null;
		}

		private @NotNull Object position(@NotNull Location spot) throws ReflectiveOperationException {
			return positionConstructor.newInstance(spot.getBlockX(), spot.getBlockY(), spot.getBlockZ());
		}

		private @NotNull Object state(@NotNull BlockData data) throws ReflectiveOperationException {
			Method getter = stateGetters.get(data.getClass());
			if (getter == null) {
				getter = data.getClass().getMethod("getState");
				stateGetters.put(data.getClass(), getter);
			}
			final Object state = getter.invoke(data);
			if (!blockUpdateState.getType().isInstance(state))
				throw new IllegalStateException("Unexpected block state type: " + state);
			return state;
		}

		private void install(@NotNull Player player, @NotNull GhostBlocks owner) throws ReflectiveOperationException {
			final Channel channel = channel(player);
			if (channel == null)
				return;
			final ChannelPipeline pipeline = channel.pipeline();
			if (pipeline.get(owner.handlerName) != null)
				return;
			final Filter filter = new Filter(this, owner.ghosts, player.getUniqueId());
			try {
				if (pipeline.get(PACKET_HANDLER) != null)
					pipeline.addBefore(PACKET_HANDLER, owner.handlerName, filter);
				else
					pipeline.addLast(owner.handlerName, filter);
			} catch (IllegalArgumentException alreadyAdded) {
				// Added by another thread a moment ago.
				return;
			}
		}

		private void uninstall(@NotNull Player player, @NotNull String handlerName) {
			try {
				final Channel channel = channel(player);
				if (channel != null && channel.pipeline().get(handlerName) != null)
					channel.pipeline().remove(handlerName);
			} catch (ReflectiveOperationException | java.util.NoSuchElementException gone) {
				// The connection is closed, or the filter already went with it.
				return;
			}
		}

		/** The player's network channel: player, then their game listener, then its connection. */
		private @Nullable Channel channel(@NotNull Player player) throws ReflectiveOperationException {
			final Object handle = player.getClass().getMethod("getHandle").invoke(player);
			Field[] path = channelPaths.get(handle.getClass());
			if (path == null) {
				final Field listener = fieldOfType(handle.getClass(), LISTENER_TYPE);
				final Field connection = fieldOfType(listener.getType(), CONNECTION_TYPE);
				final Field channel = fieldAssignableTo(connection.getType(), Channel.class);
				path = new Field[] { listener, connection, channel };
				channelPaths.put(handle.getClass(), path);
			}
			Object value = handle;
			for (Field step : path) {
				value = step.get(value);
				if (value == null)
					return null;
			}
			return (Channel) value;
		}

		private static @NotNull Field fieldOfType(@NotNull Class<?> owner, @NotNull Set<String> typeNames)
				throws NoSuchFieldException {
			for (Class<?> type = owner; type != null && type != Object.class; type = type.getSuperclass())
				for (Field field : type.getDeclaredFields())
					if (!Modifier.isStatic(field.getModifiers()) && hasTypeNamed(field.getType(), typeNames)) {
						field.setAccessible(true);
						return field;
					}
			throw new NoSuchFieldException(typeNames + " in " + owner.getName());
		}

		/** Whether a type, or one of its superclasses, has one of these simple names. */
		private static boolean hasTypeNamed(@NotNull Class<?> type, @NotNull Set<String> names) {
			for (Class<?> current = type; current != null; current = current.getSuperclass())
				if (names.contains(current.getSimpleName()))
					return true;
			return false;
		}

		private static @NotNull Field fieldAssignableTo(@NotNull Class<?> owner, @NotNull Class<?> wanted)
				throws NoSuchFieldException {
			for (Class<?> type = owner; type != null && type != Object.class; type = type.getSuperclass())
				for (Field field : type.getDeclaredFields())
					if (!Modifier.isStatic(field.getModifiers()) && wanted.isAssignableFrom(field.getType())) {
						field.setAccessible(true);
						return field;
					}
			throw new NoSuchFieldException(wanted.getName() + " in " + owner.getName());
		}
	}
}
