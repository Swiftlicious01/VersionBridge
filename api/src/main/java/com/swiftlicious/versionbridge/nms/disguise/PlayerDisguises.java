package com.swiftlicious.versionbridge.nms.disguise;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.BiPredicate;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.swiftlicious.versionbridge.nms.NMSHandler;
import com.swiftlicious.versionbridge.nms.entity.zombie.FakeZombie;

/**
 * Disguises players as zombies with packets alone: everyone near a disguised
 * player sees a client-only zombie in their gear where they stand, and hits on
 * that zombie reach the player as their own hits would. Nothing is added to the
 * server world. Hiding the player's own body is up to the plugin, so it can
 * keep them in the tab list.
 *
 * <p>
 * The plugin registers this as a listener, calls {@link #tick()} every tick on
 * its own scheduler, and runs each hit the {@link HitHandler} hears with
 * {@link #hit(Player, Player)} on the thread that owns the players.
 * </p>
 *
 * @since 1.0.14
 */
public final class PlayerDisguises implements Listener {

	/** Told about a hit on a disguise. Called on the hitter's network thread. */
	@FunctionalInterface
	public interface HitHandler {
		/**
		 * @param attacker who hit the disguise
		 * @param owner    the disguised player
		 */
		void hit(@NotNull UUID attacker, @NotNull UUID owner);
	}

	/** How far away a disguise is shown, in blocks. */
	private static final double VIEW_RANGE = 64.0;
	/** How far away a hit on a disguise still counts, in blocks; a little over survival reach for lag. */
	private static final double HIT_RANGE = 6.0;
	/** How often the gear is checked, in ticks. */
	private static final int EQUIPMENT_EVERY = 5;
	private static final EquipmentSlot[] WORN = { EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD,
			EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };

	private final @NotNull NMSHandler nms;
	private final @NotNull FakeEntityClicks clicks;
	/** Disguises by their player's id. Only touched on the main thread. */
	private final @NotNull Map<UUID, Disguise> disguises = new HashMap<>();
	/** Disguised players by their zombie's entity id, read on network threads. */
	private final @NotNull Map<Integer, UUID> owners = new ConcurrentHashMap<>();
	private @NotNull BiPredicate<Player, Player> mayView = (viewer, owner) -> true;
	private int ticks;

	private static final class Disguise {
		private final @NotNull UUID owner;
		private final @NotNull Function<Player, String> name;
		private @NotNull FakeZombie zombie;
		private @NotNull UUID worldId;
		private @NotNull Location last;
		private final @NotNull Set<UUID> viewers = new HashSet<>();
		private final @NotNull Map<EquipmentSlot, ItemStack> gear = new HashMap<>();
		private boolean glowing;

		private Disguise(@NotNull UUID owner, @NotNull Function<Player, String> name, @NotNull FakeZombie zombie,
				@NotNull Location at) {
			this.owner = owner;
			this.name = name;
			this.zombie = zombie;
			this.worldId = Objects.requireNonNull(at.getWorld()).getUID();
			this.last = at.clone();
		}
	}

	/**
	 * @param plugin the plugin using it
	 * @param nms    this server's adapter
	 * @param hits   told about hits on disguises, on network threads
	 */
	public PlayerDisguises(@NotNull Plugin plugin, @NotNull NMSHandler nms, @NotNull HitHandler hits) {
		this.nms = nms;
		this.clicks = new FakeEntityClicks(plugin, "disguises", (clicker, entityId, attack) -> {
			final UUID owner = owners.get(entityId);
			if (attack && owner != null && !owner.equals(clicker))
				hits.hit(clicker, owner);
		});
		for (Player online : Bukkit.getOnlinePlayers())
			clicks.install(online);
	}

	/**
	 * Whether players can be disguised on this server: its adapter makes fake
	 * zombies and hits for them, and their hits can be heard.
	 */
	public boolean isSupported() {
		if (!clicks.isListening())
			return false;
		final World world = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
		if (world == null)
			return false;
		try {
			return nms.createFakeZombie(world.getSpawnLocation()) != null;
		} catch (RuntimeException | LinkageError unsupported) {
			return false;
		}
	}

	/**
	 * Who may see whose disguise, such as only the players the disguised
	 * player's body is hidden from. Everyone near them by default.
	 *
	 * @param mayView tested with the viewer, then the disguised player
	 */
	public void viewers(@NotNull BiPredicate<Player, Player> mayView) {
		this.mayView = mayView;
	}

	/**
	 * Disguises a player as a zombie in the gear they have on now.
	 *
	 * @param player the player
	 * @param name   the JSON text shown over the zombie, asked again if they change worlds; null for none
	 * @return whether they are disguised; false if this server cannot
	 */
	public boolean disguise(@NotNull Player player, @NotNull Function<Player, String> name) {
		if (disguises.containsKey(player.getUniqueId()))
			return true;
		final FakeZombie zombie = create(player, name);
		if (zombie == null)
			return false;
		final Disguise disguise = new Disguise(player.getUniqueId(), name, zombie, player.getLocation());
		disguises.put(player.getUniqueId(), disguise);
		owners.put(zombie.entityID(), player.getUniqueId());
		clicks.watch(zombie.entityID());
		syncGear(player, disguise, true);
		show(player, disguise);
		return true;
	}

	/** Takes a player's disguise away. */
	public void undisguise(@NotNull Player player) {
		remove(player.getUniqueId());
	}

	/** Whether a player is disguised. */
	public boolean isDisguised(@NotNull Player player) {
		return disguises.containsKey(player.getUniqueId());
	}

	/** Takes every disguise away, such as when a round ends or the plugin stops. */
	public void clear() {
		for (UUID owner : Set.copyOf(disguises.keySet()))
			remove(owner);
	}

	/** Takes every disguise away and stops hearing hits, when the plugin stops. */
	public void shutdown() {
		clear();
		for (Player online : Bukkit.getOnlinePlayers())
			clicks.uninstall(online);
	}

	/**
	 * Makes a player's hit on a disguise land on the player under it, if they
	 * could reach them. Call it on the thread that owns both players.
	 *
	 * @return whether the hit was made
	 */
	public boolean hit(@NotNull Player attacker, @NotNull Player owner) {
		final Disguise disguise = disguises.get(owner.getUniqueId());
		if (disguise == null || !attacker.isOnline() || attacker.isDead() || owner.isDead()
				|| attacker.getGameMode() == GameMode.SPECTATOR
				|| !attacker.getWorld().getUID().equals(owner.getWorld().getUID())
				|| attacker.getEyeLocation().distanceSquared(nearestPoint(attacker, owner)) > HIT_RANGE * HIT_RANGE)
			return false;
		return nms.attack(attacker, owner);
	}

	/** Moves, dresses and shows every disguise to whoever is near it. Call it every tick. */
	public void tick() {
		if (disguises.isEmpty())
			return;
		final boolean gear = ++ticks % EQUIPMENT_EVERY == 0;
		for (Disguise disguise : Set.copyOf(disguises.values())) {
			final Player owner = Bukkit.getPlayer(disguise.owner);
			if (owner == null || !owner.isOnline()) {
				remove(disguise.owner);
				continue;
			}
			if (!owner.getWorld().getUID().equals(disguise.worldId) && !recreate(owner, disguise))
				continue;
			if (gear)
				syncGear(owner, disguise, false);
			if (owner.isGlowing() != disguise.glowing) {
				disguise.glowing = owner.isGlowing();
				disguise.zombie.glowing(disguise.glowing);
				forEachViewer(disguise, disguise.zombie::updateMetaData);
			}
			final Location at = owner.getLocation();
			if (moved(disguise.last, at)) {
				disguise.last = at.clone();
				final boolean onGround = isOnGround(owner);
				forEachViewer(disguise, viewer -> disguise.zombie.move(viewer, at, onGround));
			}
			show(owner, disguise);
		}
	}

	@EventHandler
	public void onJoin(PlayerJoinEvent event) {
		clicks.install(event.getPlayer());
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onQuit(PlayerQuitEvent event) {
		final Player player = event.getPlayer();
		remove(player.getUniqueId());
		for (Disguise disguise : disguises.values())
			if (disguise.viewers.remove(player.getUniqueId()))
				disguise.zombie.destroy(player);
		clicks.uninstall(player);
	}

	/** A disguised player swings at nothing, or at a block: their zombie swings too. */
	@EventHandler(priority = EventPriority.MONITOR)
	public void onSwing(PlayerInteractEvent event) {
		if (event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.LEFT_CLICK_BLOCK)
			swing(event.getPlayer());
	}

	/** A disguised player hits something, or is hurt: their zombie swings or flinches too. */
	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onDamage(EntityDamageEvent event) {
		if (event instanceof EntityDamageByEntityEvent byEntity && byEntity.getDamager() instanceof Player attacker)
			swing(attacker);
		if (!(event.getEntity() instanceof Player victim))
			return;
		final Disguise disguise = disguises.get(victim.getUniqueId());
		if (disguise != null)
			forEachViewer(disguise, viewer -> disguise.zombie.hurt(viewer, 0F));
	}

	private void swing(@NotNull Player player) {
		final Disguise disguise = disguises.get(player.getUniqueId());
		if (disguise != null)
			forEachViewer(disguise, disguise.zombie::swing);
	}

	private @Nullable FakeZombie create(@NotNull Player player, @NotNull Function<Player, String> name) {
		final FakeZombie zombie;
		try {
			zombie = nms.createFakeZombie(player.getLocation());
		} catch (RuntimeException | LinkageError unsupported) {
			return null;
		}
		if (zombie == null)
			return null;
		final String text = name.apply(player);
		if (text != null)
			zombie.name(text);
		return zombie;
	}

	/** The player changed worlds: a new zombie in the new world, since one belongs to its world. */
	private boolean recreate(@NotNull Player owner, @NotNull Disguise disguise) {
		final FakeZombie replacement = create(owner, disguise.name);
		if (replacement == null) {
			remove(disguise.owner);
			return false;
		}
		hide(disguise);
		owners.remove(disguise.zombie.entityID());
		clicks.unwatch(disguise.zombie.entityID());
		disguise.zombie = replacement;
		disguise.worldId = owner.getWorld().getUID();
		disguise.last = owner.getLocation();
		owners.put(replacement.entityID(), disguise.owner);
		clicks.watch(replacement.entityID());
		replacement.glowing(disguise.glowing);
		for (Map.Entry<EquipmentSlot, ItemStack> worn : disguise.gear.entrySet())
			replacement.equipment(worn.getKey(), worn.getValue());
		return true;
	}

	/** Spawns the zombie for players who came near, and removes it for those who left. */
	private void show(@NotNull Player owner, @NotNull Disguise disguise) {
		final Location at = owner.getLocation();
		for (UUID id : Set.copyOf(disguise.viewers)) {
			final Player viewer = Bukkit.getPlayer(id);
			if (viewer == null) {
				disguise.viewers.remove(id);
				continue;
			}
			if (!canView(viewer, owner, at)) {
				disguise.viewers.remove(id);
				disguise.zombie.destroy(viewer);
			}
		}
		for (Player viewer : owner.getWorld().getPlayers())
			if (!disguise.viewers.contains(viewer.getUniqueId()) && canView(viewer, owner, at)) {
				disguise.viewers.add(viewer.getUniqueId());
				disguise.zombie.spawn(viewer);
			}
	}

	private boolean canView(@NotNull Player viewer, @NotNull Player owner, @NotNull Location at) {
		return !viewer.getUniqueId().equals(owner.getUniqueId()) && viewer.isOnline()
				&& viewer.getWorld().getUID().equals(at.getWorld().getUID())
				&& viewer.getLocation().distanceSquared(at) <= VIEW_RANGE * VIEW_RANGE && mayView.test(viewer, owner);
	}

	private void hide(@NotNull Disguise disguise) {
		forEachViewer(disguise, disguise.zombie::destroy);
		disguise.viewers.clear();
	}

	private void remove(@NotNull UUID owner) {
		final Disguise disguise = disguises.remove(owner);
		if (disguise == null)
			return;
		hide(disguise);
		owners.remove(disguise.zombie.entityID());
		clicks.unwatch(disguise.zombie.entityID());
	}

	private void forEachViewer(@NotNull Disguise disguise, @NotNull java.util.function.Consumer<Player> action) {
		for (UUID id : Set.copyOf(disguise.viewers)) {
			final Player viewer = Bukkit.getPlayer(id);
			if (viewer != null)
				action.accept(viewer);
		}
	}

	/** Copies the player's gear onto the zombie; sends it if anything changed, or if forced. */
	private void syncGear(@NotNull Player owner, @NotNull Disguise disguise, boolean force) {
		final EntityEquipment equipment = owner.getEquipment();
		if (equipment == null)
			return;
		boolean changed = force;
		for (EquipmentSlot slot : WORN) {
			final ItemStack now = equipment.getItem(slot);
			final ItemStack worn = now == null || now.getType().isAir() ? null : now;
			final ItemStack before = disguise.gear.get(slot);
			if (Objects.equals(before, worn))
				continue;
			changed = true;
			if (worn == null)
				disguise.gear.remove(slot);
			else
				disguise.gear.put(slot, worn.clone());
			disguise.zombie.equipment(slot, worn);
		}
		if (changed)
			forEachViewer(disguise, disguise.zombie::updateEquipment);
	}

	private static boolean moved(@NotNull Location before, @NotNull Location now) {
		return before.getX() != now.getX() || before.getY() != now.getY() || before.getZ() != now.getZ()
				|| before.getYaw() != now.getYaw() || before.getPitch() != now.getPitch();
	}

	/** Whether the block just under the player's feet is solid, as the client judges it closely enough. */
	private static boolean isOnGround(@NotNull Player player) {
		final Location feet = player.getLocation();
		return feet.clone().subtract(0, 0.05, 0).getBlock().getType().isSolid();
	}

	/** The point of the owner's body nearest the attacker's eyes, for a fair reach check. */
	private static @NotNull Location nearestPoint(@NotNull Player attacker, @NotNull Player owner) {
		final Location eye = attacker.getEyeLocation();
		final Location feet = owner.getLocation();
		final double y = Math.max(feet.getY(), Math.min(eye.getY(), feet.getY() + owner.getHeight()));
		final double half = owner.getWidth() / 2;
		final double x = Math.max(feet.getX() - half, Math.min(eye.getX(), feet.getX() + half));
		final double z = Math.max(feet.getZ() - half, Math.min(eye.getZ(), feet.getZ() + half));
		return new Location(feet.getWorld(), x, y, z);
	}
}
