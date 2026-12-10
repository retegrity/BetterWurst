/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks.detector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.jetbrains.annotations.Nullable;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.wurstclient.WurstClient;
import net.wurstclient.mixin.ClientboundEntityEventPacketAccessor;
import net.wurstclient.mixin.ClientboundMoveEntityPacketAccessor;
import net.wurstclient.mixin.ClientboundRotateHeadPacketAccessor;
import net.wurstclient.util.ChatUtils;
import net.wurstclient.util.RenderUtils;

/**
 * Looks for players that the server is hiding from you (like vanished staff)
 * but that still show up in packets.
 *
 * <p>
 * The server should only send packets about entities that you can see, i.e.
 * that it has sent you an AddEntity packet for and no RemoveEntities packet
 * since. Vanish plugins hide a player by removing them, so any packet about
 * an entity ID that you don't have means that the server is leaking an
 * entity that it's hiding. Removed players are remembered, so a leak about
 * them can show their name and use their last position as a starting point
 * for relative movement packets.
 *
 * <p>
 * Whether an entity is known has to be decided in packet order, on the
 * network thread. Checking the world later on the main thread would flag
 * every entity that moved and was then removed in the same tick. The world
 * is still checked on the main thread before reporting anything, which
 * catches entities that were added before Detector was turned on.
 *
 * <p>
 * Sounds have no entity ID, but player sounds (like attack sounds, which
 * Paper doesn't filter by visibility) that come from a spot without any
 * visible player nearby are reported too.
 *
 * <p>
 * Projectiles (arrows, pearls, snowballs, fishing hooks, ...) carry the
 * entity ID of whoever launched them, so a projectile from an entity that you
 * don't have is a leak too. Paper only hides the hidden player, not the
 * entities that they launch. Only projectiles that spawn within
 * {@link #PROJECTILE_MAX_DISTANCE} of you count, since one that flew in from
 * further away can belong to a normal player outside your tracking range.
 *
 * <p>
 * What hidden players do to the world (blocks, containers, doors, dropped
 * items) is handled by {@link WorldClues}.
 *
 * <p>
 * Players that are in the world but not in the tab list are reported as
 * well, except for those with version 2 UUIDs, which is what NPC plugins
 * like Citizens use. Real players have version 4 (online mode) or version 3
 * (offline mode) UUIDs.
 */
public final class HiddenPlayerFinder
{
	private static final long SIGHTING_TIMEOUT_MS = 10_000;
	private static final long PRINT_INTERVAL_MS = 1000;
	private static final int TAB_LIST_GRACE_TICKS = 20;
	private static final double SOUND_OWNER_RANGE = 3;
	private static final double SOUND_MERGE_RANGE = 5;
	// the hidden player can be anywhere within reach of the block
	private static final double BLOCK_MERGE_RANGE = 8;
	private static final double PROJECTILE_MAX_DISTANCE = 24;
	// projectiles spawn 0.1 below the eyes, which are 1.62 above the feet
	private static final double PROJECTILE_HEIGHT = 1.52;
	private static final Set<EntityType<?>> PLAYER_PROJECTILES =
		Set.of(EntityTypes.ARROW, EntityTypes.SPECTRAL_ARROW,
			EntityTypes.TRIDENT, EntityTypes.SNOWBALL, EntityTypes.ICE_BALL,
			EntityTypes.EGG, EntityTypes.ENDER_PEARL, EntityTypes.SPLASH_POTION,
			EntityTypes.LINGERING_POTION, EntityTypes.EXPERIENCE_BOTTLE,
			EntityTypes.FISHING_BOBBER, EntityTypes.WIND_CHARGE,
			EntityTypes.FIREWORK_ROCKET);
	private static final int MAX_REMEMBERED = 1000;
	private static final int BOX_COLOR = 0xFFFF0000;
	
	// network thread (and reset() on the main thread), synchronized
	private final HashMap<Integer, Tracked> known = new HashMap<>();
	private final Map<Integer, Tracked> removed = lruMap();
	private final Map<Integer, Tracked> hidden = lruMap();
	private int selfId = Integer.MIN_VALUE;
	private ResourceKey<Level> dimension;
	
	private final ConcurrentLinkedQueue<Leak> leaks =
		new ConcurrentLinkedQueue<>();
	private final ConcurrentLinkedQueue<ItemSpawn> itemSpawns =
		new ConcurrentLinkedQueue<>();
	private final WorldClues worldClues = new WorldClues(this);
	
	// main thread
	private final HashMap<Integer, Sighting> sightings = new HashMap<>();
	private final HashMap<Integer, Integer> notInTabListSince = new HashMap<>();
	private final HashMap<UUID, String> names = new HashMap<>();
	private ClientLevel lastLevel;
	private int nextClueKey = -1;
	private int ticks;
	
	/**
	 * Forgets everything and starts over from the entities that are in the
	 * world right now. Main thread.
	 */
	public void reset()
	{
		ClientLevel level = WurstClient.MC.level;
		synchronized(this)
		{
			known.clear();
			removed.clear();
			hidden.clear();
			selfId = WurstClient.MC.player == null ? Integer.MIN_VALUE
				: WurstClient.MC.player.getId();
			dimension = level == null ? null : level.dimension();
			if(level != null)
				for(Entity e : level.entitiesForRendering())
					known.put(e.getId(),
						new Tracked(e.getType(), e.getUUID(), e.position()));
		}
		
		leaks.clear();
		itemSpawns.clear();
		sightings.clear();
		notInTabListSince.clear();
		worldClues.reset();
		lastLevel = level;
	}
	
	public WorldClues getWorldClues()
	{
		return worldClues;
	}
	
	/**
	 * Main thread. Keeps tracking which entities you have.
	 */
	public void clearSightings()
	{
		leaks.clear();
		itemSpawns.clear();
		sightings.clear();
		notInTabListSince.clear();
	}
	
	// =================================================================
	// Network thread
	// =================================================================
	
	public synchronized void onPacket(Packet<?> packet)
	{
		if(packet instanceof ClientboundBundlePacket bundle)
		{
			for(Packet<?> subPacket : bundle.subPackets())
				onPacket(subPacket);
			return;
		}
		
		if(packet instanceof ClientboundLoginPacket p)
		{
			known.clear();
			removed.clear();
			hidden.clear();
			selfId = p.playerId();
			known.put(selfId, new Tracked(EntityTypes.PLAYER, null, null));
			dimension = p.commonPlayerSpawnInfo().dimension();
			
		}else if(packet instanceof ClientboundRespawnPacket p)
		{
			// the server sends all entities again after this
			ResourceKey<Level> newDimension =
				p.commonPlayerSpawnInfo().dimension();
			if(!newDimension.equals(dimension))
			{
				removed.clear();
				hidden.clear();
			}
			
			Tracked self = known.get(selfId);
			known.clear();
			if(self != null)
				known.put(selfId, self);
			dimension = newDimension;
			
		}else if(packet instanceof ClientboundAddEntityPacket p)
		{
			int id = p.getId();
			Vec3 pos = new Vec3(p.getX(), p.getY(), p.getZ());
			EntityType<?> type = p.getType();
			if(type == EntityTypes.ITEM)
				itemSpawns.add(new ItemSpawn(pos, p.getMovement()));
			else if(PLAYER_PROJECTILES.contains(type))
				checkProjectileOwner(id, p.getData(), type, pos,
					p.getMovement());
			
			known.put(id, new Tracked(type, p.getUUID(), pos));
			removed.remove(id);
			hidden.remove(id);
			
		}else if(packet instanceof ClientboundRemoveEntitiesPacket p)
			p.entityIds().forEach(id -> {
				Tracked tracked = known.remove(id);
				if(tracked != null)
					removed.put(id, tracked);
			});
		
		else if(packet instanceof ClientboundMoveEntityPacket p)
		{
			int id =
				((ClientboundMoveEntityPacketAccessor)p).wurst_getEntityId();
			// decoded from 0, 0, 0, which gives just the delta
			Vec3 delta = p.hasPosition()
				? p.getPositionDelta().decode(new VecDeltaCodec()).endPosition()
				: null;
			move(id, null, delta, delta != null ? "movement" : "rotation");
			
		}else if(packet instanceof ClientboundTeleportEntityPacket p)
		{
			Tracked tracked = getTracked(p.id());
			Vec3 base = tracked == null || tracked.pos == null ? Vec3.ZERO
				: tracked.pos;
			Set<Relative> relatives = p.relatives();
			Vec3 pos = p.change().position();
			boolean relative =
				relatives.contains(Relative.X) || relatives.contains(Relative.Y)
					|| relatives.contains(Relative.Z);
			if(relative && (tracked == null || tracked.pos == null))
				move(p.id(), null, null, "teleport");
			else
				move(p.id(), new Vec3(
					relatives.contains(Relative.X) ? base.x + pos.x : pos.x,
					relatives.contains(Relative.Y) ? base.y + pos.y : pos.y,
					relatives.contains(Relative.Z) ? base.z + pos.z : pos.z),
					null, "teleport");
			
		}else if(packet instanceof ClientboundEntityPositionSyncPacket p)
			move(p.id(), p.hasPosition() ? p.position().endPosition() : null,
				null, "position sync");
		
		else if(packet instanceof ClientboundSetEntityDataPacket p)
			check(p.id(), "metadata", null);
		else if(packet instanceof ClientboundSetEquipmentPacket p)
			check(p.getEntity(), "equipment", null);
		else if(packet instanceof ClientboundAnimatePacket p)
			check(p.getId(), "swing", null);
		else if(packet instanceof ClientboundRotateHeadPacket p)
			check(((ClientboundRotateHeadPacketAccessor)p).wurst_getEntityId(),
				"head rotation", null);
		else if(packet instanceof ClientboundEntityEventPacket p)
			check(((ClientboundEntityEventPacketAccessor)p).wurst_getEntityId(),
				"entity event", null);
		else if(packet instanceof ClientboundSetEntityMotionPacket p)
			check(p.id(), "velocity", null);
		else if(packet instanceof ClientboundUpdateAttributesPacket p)
			check(p.getEntityId(), "attributes", null);
		else if(packet instanceof ClientboundUpdateMobEffectPacket p)
			check(p.getEntityId(), "potion effect", null);
		else if(packet instanceof ClientboundRemoveMobEffectPacket p)
			check(p.entityId(), "potion effect", null);
		else if(packet instanceof ClientboundHurtAnimationPacket p)
			check(p.id(), "hurt", null);
		else if(packet instanceof ClientboundSoundEntityPacket p)
			check(p.getId(), "sound", null);
		
		else if(packet instanceof ClientboundDamageEventPacket p)
		{
			Vec3 targetPos = getPos(p.entityId());
			check(p.entityId(), "took damage", null);
			// the attacker is within reach of the target
			Vec3 near = p.sourcePosition().orElse(targetPos);
			if(p.sourceCauseId() >= 0)
				check(p.sourceCauseId(), "attacked something", near);
			if(p.sourceDirectId() >= 0
				&& p.sourceDirectId() != p.sourceCauseId())
				check(p.sourceDirectId(), "attacked something", near);
			
		}else if(packet instanceof ClientboundTakeItemEntityPacket p)
			check(p.playerId(), "picked up an item", getPos(p.itemId()));
		
		else if(packet instanceof ClientboundBlockDestructionPacket p)
			check(p.getId(), "breaking a block", Vec3.atCenterOf(p.getPos()));
		
		else if(packet instanceof ClientboundSetPassengersPacket p)
		{
			Vec3 vehiclePos = getPos(p.getVehicle());
			check(p.getVehicle(), "has passengers", null);
			for(int passenger : p.getPassengers())
				check(passenger, "riding something", vehiclePos);
			
		}else if(packet instanceof ClientboundSetEntityLinkPacket p)
		{
			check(p.getSourceId(), "leashed", getPos(p.getDestId()));
			if(p.getDestId() != 0)
				check(p.getDestId(), "holding a leash",
					getPos(p.getSourceId()));
			
		}else if(packet instanceof ClientboundExplodePacket p)
			worldClues.onExplosion(p.center());
		
		else if(packet instanceof ClientboundSoundPacket p)
		{
			String sound = p.getSound().value().location().getPath();
			if(p.getSource() == SoundSource.PLAYERS
				|| sound.startsWith("entity.player."))
				leaks.add(new Leak(-1, null,
					new Vec3(p.getX(), p.getY(), p.getZ()), "sound " + sound));
		}
	}
	
	private void checkProjectileOwner(int id, int owner, EntityType<?> type,
		Vec3 pos, Vec3 movement)
	{
		// no owner is 0, or the hook's own ID for fishing hooks
		if(owner == 0 || owner == id || known.containsKey(owner))
			return;
		
		LocalPlayer player = WurstClient.MC.player;
		if(player == null
			|| player.position().distanceTo(pos) > PROJECTILE_MAX_DISTANCE)
			return;
		
		// it has usually flown for one tick already
		Vec3 start = pos.subtract(movement);
		String reason = type == EntityTypes.FISHING_BOBBER ? "fishing"
			: "launched " + type.getDescription().getString();
		leak(owner, reason, start.subtract(0, PROJECTILE_HEIGHT, 0), null);
	}
	
	private void move(int id, @Nullable Vec3 absolute, @Nullable Vec3 delta,
		String reason)
	{
		Tracked tracked = known.get(id);
		if(tracked != null)
		{
			tracked.update(absolute, delta);
			return;
		}
		
		leak(id, reason, absolute, delta);
	}
	
	private void check(int id, String reason, @Nullable Vec3 near)
	{
		if(!known.containsKey(id))
			leak(id, reason, near, null);
	}
	
	private void leak(int id, String reason, @Nullable Vec3 absolute,
		@Nullable Vec3 delta)
	{
		Tracked tracked = hidden.get(id);
		if(tracked == null)
		{
			Tracked old = removed.get(id);
			// only players
			if(old != null && old.type != EntityTypes.PLAYER)
				return;
			
			tracked = old == null ? new Tracked(null, null, null)
				: new Tracked(old.type, old.uuid, old.pos);
			hidden.put(id, tracked);
		}
		
		tracked.update(absolute, delta);
		leaks.add(new Leak(id, tracked.uuid, tracked.pos, reason));
	}
	
	@Nullable
	private Tracked getTracked(int id)
	{
		Tracked tracked = known.get(id);
		return tracked != null ? tracked : hidden.get(id);
	}
	
	@Nullable
	private Vec3 getPos(int id)
	{
		Tracked tracked = getTracked(id);
		return tracked == null ? null : tracked.pos;
	}
	
	// =================================================================
	// Main thread
	// =================================================================
	
	public void onUpdate()
	{
		ClientLevel level = WurstClient.MC.level;
		if(level != lastLevel)
		{
			sightings.clear();
			notInTabListSince.clear();
			worldClues.reset();
			lastLevel = level;
		}
		
		ClientPacketListener connection = WurstClient.MC.getConnection();
		if(level == null || WurstClient.MC.player == null || connection == null)
		{
			leaks.clear();
			return;
		}
		
		ticks++;
		long now = System.currentTimeMillis();
		
		for(PlayerInfo info : connection.getOnlinePlayers())
			names.put(info.getProfile().id(), info.getProfile().name());
		for(AbstractClientPlayer player : level.players())
			names.put(player.getUUID(), player.getName().getString());
		
		for(Leak leak; (leak = leaks.poll()) != null;)
			if(leak.id >= 0)
				onEntityLeak(level, leak, now);
			else
				onSoundLeak(level, leak);
			
		for(ItemSpawn spawn; (spawn = itemSpawns.poll()) != null;)
			worldClues.onItemSpawn(level, spawn.pos, spawn.velocity);
		
		checkTabList(level, connection, now);
		
		// visible again, or nothing new for a while
		sightings.values()
			.removeIf(s -> now - s.lastUpdate > SIGHTING_TIMEOUT_MS
				|| !s.inWorld && s.id >= 0 && level.getEntity(s.id) != null);
		
		for(Sighting s : sightings.values())
		{
			if(s.reasons.isEmpty() || now - s.lastPrinted < PRINT_INTERVAL_MS)
				continue;
			
			ChatUtils.message(describe(s));
			s.reasons.clear();
			s.lastPrinted = now;
		}
	}
	
	private void onEntityLeak(ClientLevel level, Leak leak, long now)
	{
		// added before Detector was turned on, or with a packet that this
		// class doesn't know about
		if(level.getEntity(leak.id) != null)
			return;
		
		Sighting s = sightings.computeIfAbsent(leak.id, Sighting::new);
		if(leak.uuid != null)
			s.uuid = leak.uuid;
		if(leak.pos != null)
		{
			s.pos = leak.pos;
			s.precise = true;
			s.block = false;
		}
		s.reasons.add(leak.reason);
		s.lastUpdate = now;
	}
	
	private void onSoundLeak(ClientLevel level, Leak leak)
	{
		for(AbstractClientPlayer player : level.players())
			if(player.position().distanceTo(leak.pos) < SOUND_OWNER_RANGE)
				return;
			
		addClue(leak.pos, leak.reason, true, false);
	}
	
	/**
	 * Main thread. Adds something that a hidden player did at or near this
	 * position, merged into an earlier sighting if it's probably the same
	 * player.
	 *
	 * @param precise
	 *            Whether this is where they are, rather than somewhere they
	 *            can reach.
	 * @param block
	 *            Whether the position is a block that they did something to.
	 */
	public void addClue(Vec3 pos, String reason, boolean precise, boolean block)
	{
		double range = block ? BLOCK_MERGE_RANGE : SOUND_MERGE_RANGE;
		Sighting nearest = null;
		double nearestDist = range;
		for(Sighting s : sightings.values())
		{
			if(s.inWorld || s.pos == null)
				continue;
			
			double dist = s.pos.distanceTo(pos);
			if(dist < nearestDist)
			{
				nearest = s;
				nearestDist = dist;
			}
		}
		
		if(nearest == null)
		{
			nearest = new Sighting(nextClueKey--);
			sightings.put(nearest.id, nearest);
		}
		
		// don't replace where they are with something they can reach
		if(precise || nearest.pos == null || !nearest.precise)
		{
			nearest.pos = pos;
			nearest.precise = precise;
			nearest.block = block;
		}
		
		nearest.reasons.add(reason);
		nearest.lastUpdate = System.currentTimeMillis();
	}
	
	private void checkTabList(ClientLevel level,
		ClientPacketListener connection, long now)
	{
		for(AbstractClientPlayer player : level.players())
		{
			if(player == WurstClient.MC.player)
				continue;
			
			UUID uuid = player.getUUID();
			if(uuid.version() == 2 || connection.getPlayerInfo(uuid) != null)
			{
				notInTabListSince.remove(player.getId());
				continue;
			}
			
			// they're added to the tab list before the world and removed from
			// it first, so give it a moment
			int since =
				notInTabListSince.computeIfAbsent(player.getId(), k -> ticks);
			if(ticks - since < TAB_LIST_GRACE_TICKS)
				continue;
			
			Sighting s =
				sightings.computeIfAbsent(player.getId(), Sighting::new);
			s.inWorld = true;
			s.uuid = uuid;
			s.pos = player.position();
			s.reasons.add("not in the tab list");
			s.lastUpdate = now;
		}
		
		notInTabListSince.keySet().removeIf(id -> level.getEntity(id) == null);
	}
	
	private String describe(Sighting s)
	{
		String name = s.uuid == null ? null : names.get(s.uuid);
		String who;
		if(name != null)
			who = name;
		else if(s.uuid != null)
			who = "a player";
		else if(s.id < 0)
			who = "a hidden player";
		else
			who = "an unknown entity (ID " + s.id + ")";
		
		String where;
		if(s.pos == null)
			where = ", position unknown";
		else if(s.block)
			where = " near " + (int)s.pos.x + ", " + (int)s.pos.y + ", "
				+ (int)s.pos.z;
		else
			where = " at " + Math.round(s.pos.x) + ", " + Math.round(s.pos.y)
				+ ", " + Math.round(s.pos.z);
		
		return "Found " + who + where + " (" + String.join(", ", s.reasons)
			+ ")";
	}
	
	public void onRender(PoseStack matrixStack)
	{
		ArrayList<AABB> boxes = new ArrayList<>();
		for(Sighting s : sightings.values())
			if(s.pos == null)
				continue;
			else if(s.block)
				boxes.add(new AABB(s.pos, s.pos.add(1, 1, 1)));
			else
				boxes.add(new AABB(s.pos.x - 0.3, s.pos.y, s.pos.z - 0.3,
					s.pos.x + 0.3, s.pos.y + 1.8, s.pos.z + 0.3));
			
		if(!boxes.isEmpty())
			RenderUtils.drawOutlinedBoxes(matrixStack, boxes, BOX_COLOR, false);
	}
	
	private static <V> Map<Integer, V> lruMap()
	{
		return new LinkedHashMap<>(16, 0.75F, true)
		{
			@Override
			protected boolean removeEldestEntry(Map.Entry<Integer, V> eldest)
			{
				return size() > MAX_REMEMBERED;
			}
		};
	}
	
	private static final class Tracked
	{
		private final EntityType<?> type;
		private final UUID uuid;
		private Vec3 pos;
		
		private Tracked(@Nullable EntityType<?> type, @Nullable UUID uuid,
			@Nullable Vec3 pos)
		{
			this.type = type;
			this.uuid = uuid;
			this.pos = pos;
		}
		
		private void update(@Nullable Vec3 absolute, @Nullable Vec3 delta)
		{
			if(absolute != null)
				pos = absolute;
			else if(delta != null && pos != null)
				pos = pos.add(delta);
		}
	}
	
	private record Leak(int id, @Nullable UUID uuid, @Nullable Vec3 pos,
		String reason)
	{}
	
	private record ItemSpawn(Vec3 pos, Vec3 velocity)
	{}
	
	private static final class Sighting
	{
		// entity ID, or negative for sounds and world clues
		private final int id;
		private final LinkedHashSet<String> reasons = new LinkedHashSet<>();
		// in the world, just not in the tab list
		private boolean inWorld;
		private UUID uuid;
		private Vec3 pos;
		// where they are, rather than somewhere they can reach
		private boolean precise;
		// pos is the corner of a block that they did something to
		private boolean block;
		private long lastUpdate;
		private long lastPrinted;
		
		private Sighting(int id)
		{
			this.id = id;
		}
	}
}
