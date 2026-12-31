package com.swiftlicious.versionbridge.nms.disguise;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;

/**
 * Hears players clicking entities that exist only on their screens, such as
 * a fake zombie a player is disguised as. The server would ignore those
 * clicks, since it has no such entity; here every click a player sends is
 * checked first, and one on a watched entity is handed to the handler and
 * goes no further.
 *
 * <p>
 * Everything is found by its shape rather than its name, so the same code works
 * on Spigot's and Paper's mappings alike. Where it cannot be set up,
 * {@link #isListening()} is false and no clicks are heard.
 * </p>
 *
 * @since 1.0.14
 */
public final class FakeEntityClicks {

	/** Told about a click on a watched entity. Called on the player's network thread. */
	@FunctionalInterface
	public interface Handler {
		/**
		 * @param clicker  who clicked
		 * @param entityId the entity they clicked
		 * @param attack   whether it was a hit, rather than a right-click
		 */
		void clicked(@NotNull UUID clicker, int entityId, boolean attack);
	}

	/** The packet a click on an entity arrives in, Mojang's name first, then Spigot's. */
	private static final Set<String> INTERACT = Set.of("ServerboundInteractPacket", "PacketPlayInUseEntity");
	/** The packet a hit arrives in where hits have their own (Minecraft 26 and later). */
	private static final Set<String> ATTACK = Set.of("ServerboundAttackPacket");
	private static final Set<String> LISTENER_TYPE = Set.of("ServerGamePacketListenerImpl", "PlayerConnection");
	private static final Set<String> CONNECTION_TYPE = Set.of("Connection", "NetworkManager");
	/** The handler every server version puts the player's connection under. */
	private static final String PACKET_HANDLER = "packet_handler";

	private final @NotNull String handlerName;
	private final @NotNull Handler handler;
	private final @NotNull Set<Integer> watched = ConcurrentHashMap.newKeySet();
	/** How to reach a player's channel, by the class of their server-side player. */
	private final @NotNull Map<Class<?>, Field[]> channelPaths = new ConcurrentHashMap<>();
	/** Each interact packet class's entity id and action fields. */
	private final @NotNull Map<Class<?>, Field[]> packetFields = new ConcurrentHashMap<>();
	private final boolean listening;

	/**
	 * @param plugin  the plugin using it
	 * @param purpose a short name for what the clicks are for, such as
	 *                "disguises", so that one plugin can hear clicks for several
	 *                things at once
	 * @param handler told about each click on a watched entity
	 */
	public FakeEntityClicks(@NotNull Plugin plugin, @NotNull String purpose, @NotNull Handler handler) {
		this.handler = handler;
		this.handlerName = "versionbridge_fake_clicks_" + plugin.getName().toLowerCase(Locale.ROOT) + "_"
				+ purpose.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
		boolean works = true;
		try {
			Class.forName("io.netty.channel.Channel");
		} catch (ClassNotFoundException noNetty) {
			plugin.getLogger().log(Level.WARNING, "Clicks on client-only entities can not be heard on this server");
			works = false;
		}
		this.listening = works;
	}

	/** Whether clicks are heard on this server. */
	public boolean isListening() {
		return listening;
	}

	/** Starts handing clicks on an entity id to the handler. */
	public void watch(int entityId) {
		watched.add(entityId);
	}

	/** Stops handing clicks on an entity id to the handler. */
	public void unwatch(int entityId) {
		watched.remove(entityId);
	}

	/** Starts hearing a player's clicks, such as when they join. */
	public void install(@NotNull Player player) {
		if (!listening)
			return;
		try {
			final Channel channel = channel(player);
			if (channel == null)
				return;
			final ChannelPipeline pipeline = channel.pipeline();
			if (pipeline.get(handlerName) != null)
				return;
			final Listener listener = new Listener(player.getUniqueId());
			if (pipeline.get(PACKET_HANDLER) != null)
				pipeline.addBefore(PACKET_HANDLER, handlerName, listener);
			else
				pipeline.addLast(handlerName, listener);
		} catch (ReflectiveOperationException | RuntimeException notNow) {
			// The connection is closing, or the listener was added a moment ago.
			return;
		}
	}

	/** Stops hearing a player's clicks, such as when they leave or the plugin stops. */
	public void uninstall(@NotNull Player player) {
		try {
			final Channel channel = channel(player);
			if (channel != null && channel.pipeline().get(handlerName) != null)
				channel.pipeline().remove(handlerName);
		} catch (ReflectiveOperationException | RuntimeException gone) {
			// The connection is closed, or the listener already went with it.
			return;
		}
	}

	/** The click a packet holds on a watched entity: its entity id and whether it is a hit; null for any other packet. */
	private @Nullable int[] click(@NotNull Object packet) {
		final String name = packet.getClass().getSimpleName();
		final boolean attackPacket = ATTACK.contains(name);
		if (!attackPacket && !INTERACT.contains(name))
			return null;
		try {
			Field[] fields = packetFields.get(packet.getClass());
			if (fields == null) {
				fields = interactFields(packet.getClass());
				packetFields.put(packet.getClass(), fields);
			}
			final int entityId = fields[0].getInt(packet);
			if (!watched.contains(entityId))
				return null;
			if (attackPacket)
				return new int[] { entityId, 1 };
			final Object action = fields[1] == null ? null : fields[1].get(packet);
			return new int[] { entityId, isAttack(action) ? 1 : 0 };
		} catch (ReflectiveOperationException | RuntimeException unreadable) {
			return null;
		}
	}

	/**
	 * Whether a click's action is a hit. A hit carries nothing more, where a
	 * right-click carries its hand (and where on the entity it landed).
	 */
	private static boolean isAttack(@Nullable Object action) {
		if (action == null)
			return false;
		if (action instanceof Enum<?> type)
			return type.name().equals("ATTACK");
		for (Class<?> type = action.getClass(); type != null && type != Object.class; type = type.getSuperclass())
			for (Field field : type.getDeclaredFields())
				if (!Modifier.isStatic(field.getModifiers()) && !field.isSynthetic())
					return false;
		return true;
	}

	/** The interact packet's entity id (its first int) and action (its first field of an interface or enum type). */
	private static @NotNull Field[] interactFields(@NotNull Class<?> packet) throws NoSuchFieldException {
		Field id = null;
		Field action = null;
		for (Field field : packet.getDeclaredFields()) {
			if (Modifier.isStatic(field.getModifiers()))
				continue;
			if (id == null && field.getType() == int.class)
				id = field;
			else if (action == null && (field.getType().isInterface() || field.getType().isEnum()))
				action = field;
		}
		if (id == null)
			throw new NoSuchFieldException("entity id in " + packet.getName());
		id.setAccessible(true);
		if (action != null)
			action.setAccessible(true);
		return new Field[] { id, action };
	}

	private final class Listener extends ChannelInboundHandlerAdapter {
		private final @NotNull UUID player;

		Listener(@NotNull UUID player) {
			this.player = player;
		}

		@Override
		public void channelRead(ChannelHandlerContext context, Object message) throws Exception {
			final int[] click = click(message);
			if (click == null) {
				super.channelRead(context, message);
				return;
			}
			// The server has no such entity: the click is ours alone.
			try {
				handler.clicked(player, click[0], click[1] == 1);
			} catch (RuntimeException failed) {
				// A failing handler must not break the player's connection.
				return;
			}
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
