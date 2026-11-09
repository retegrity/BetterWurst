/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks.detector;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.wurstclient.WurstClient;

/**
 * Finds hidden players through what they do to the world, which the server
 * can't hide from you: opening containers, doors and the like, placing and
 * breaking blocks, and dropping items.
 *
 * <p>
 * Block changes are checked on the main thread right before the client
 * applies them, so the block that was there before is still known. Things
 * that happen on their own (plants growing, fire, leaves decaying, fluids,
 * falling blocks, pistons, redstone, ...) are ignored, and so is anything
 * that a visible player within reach, a visible mob right next to it or a
 * recent explosion could have done.
 *
 * <p>
 * Only things within {@link #MAX_DISTANCE} of you count. Further away, a
 * normal player can be out of the server's entity tracking range (48 blocks
 * by default on Spigot/Paper) while the blocks around them are still loaded,
 * which would look exactly like a hidden player.
 */
public final class WorldClues
{
	private static final double MAX_DISTANCE = 32;
	
	// survival reach is 4.5 blocks from the eyes, plus some room for lag and
	// creative mode
	private static final double PLAYER_REACH = 7;
	
	// villagers opening doors, copper golems opening chests, arrows pressing
	// buttons, endermen moving blocks, falling blocks landing, ...
	private static final double MOB_RANGE = 2.5;
	
	private static final double EXPLOSION_RANGE = 10;
	private static final long EXPLOSION_NANOS = 1_500_000_000L;
	
	// more changes at once are a plugin, a growing tree or an explosion
	private static final int MAX_PLAYER_CHANGES = 4;
	
	// dropped items spawn 0.3 below the eyes, which are 1.62 above the feet
	private static final double ITEM_DROP_HEIGHT = 1.32;
	private static final double OWN_DROP_RANGE = 2.5;
	private static final double ITEM_MAX_DISTANCE = 24;
	
	private final HiddenPlayerFinder finder;
	private final HashMap<BlockPos, Integer> containerOpeners = new HashMap<>();
	// network thread and main thread, synchronized
	private final ArrayDeque<Explosion> explosions = new ArrayDeque<>();
	
	public WorldClues(HiddenPlayerFinder finder)
	{
		this.finder = finder;
	}
	
	public void reset()
	{
		containerOpeners.clear();
		synchronized(explosions)
		{
			explosions.clear();
		}
	}
	
	/**
	 * Network thread. Explosions arrive before the blocks that they destroy.
	 */
	public void onExplosion(Vec3 center)
	{
		synchronized(explosions)
		{
			explosions.add(new Explosion(center, System.nanoTime()));
		}
	}
	
	/**
	 * Main thread, before the changes are applied.
	 */
	public void onBlockChanges(ClientLevel level, List<BlockChange> changes)
	{
		if(changes.size() > MAX_PLAYER_CHANGES)
			return;
		
		for(BlockChange change : changes)
		{
			BlockPos pos = change.pos();
			BlockState old = level.getBlockState(pos);
			String action = getAction(level, pos, old, change.state());
			if(action != null)
				report(level, pos, action);
		}
	}
	
	/**
	 * Main thread, before the event is applied. Chests, ender chests and
	 * shulker boxes send the number of players looking inside them.
	 */
	public void onBlockEvent(ClientLevel level, BlockPos pos, Block block,
		int type, int data)
	{
		if(type != 1
			|| !(block instanceof ChestBlock || block instanceof EnderChestBlock
				|| block instanceof ShulkerBoxBlock))
			return;
		
		BlockPos key = pos.immutable();
		int before = containerOpeners.getOrDefault(key, 0);
		if(data > 0)
			containerOpeners.put(key, data);
		else
			containerOpeners.remove(key);
		
		if(data > before)
			report(level, key, "opened " + name(block));
	}
	
	/**
	 * Main thread, with the position and velocity that the item spawned with.
	 */
	public void onItemSpawn(ClientLevel level, Vec3 pos, Vec3 velocity)
	{
		if(WurstClient.MC.player == null || WurstClient.MC.player.position()
			.distanceTo(pos) > ITEM_MAX_DISTANCE)
			return;
			
		// Items that were already lying around or floating in water when they
		// came into range move slowly. Items that pop out of blocks, dying
		// mobs and broken containers fly up at about 0.2 with only a little
		// sideways movement. Dropped items fly 0.3 in the direction that the
		// player is looking, plus 0.1 up.
		double horizontal = velocity.horizontalDistance();
		if(velocity.length() < 0.08
			|| horizontal < 0.16 && velocity.y > 0.1 && velocity.y < 0.32)
			return;
		
		Vec3 feet = pos.subtract(0, ITEM_DROP_HEIGHT, 0);
		
		// nobody can stand inside a block (items in water channels)
		BlockPos feetPos = BlockPos.containing(feet);
		if(!level.getBlockState(feetPos).getCollisionShape(level, feetPos)
			.isEmpty())
			return;
		
		for(AbstractClientPlayer player : level.players())
			if(player.position().distanceTo(feet) < OWN_DROP_RANGE)
				return;
			
		if(isMobNearby(level, pos) || isExplosionNearby(pos)
			|| isItemBlockNearby(level, BlockPos.containing(pos)))
			return;
		
		finder.addClue(feet, "dropped an item", true, false);
	}
	
	private void report(ClientLevel level, BlockPos pos, String action)
	{
		Vec3 center = Vec3.atCenterOf(pos);
		if(WurstClient.MC.player == null || WurstClient.MC.player.position()
			.distanceTo(center) > MAX_DISTANCE)
			return;
		
		for(AbstractClientPlayer player : level.players())
			if(player.getEyePosition().distanceTo(center) <= PLAYER_REACH)
				return;
			
		if(isMobNearby(level, center) || isExplosionNearby(center))
			return;
		
		finder.addClue(Vec3.atLowerCornerOf(pos), action, false, true);
	}
	
	private static boolean isMobNearby(ClientLevel level, Vec3 pos)
	{
		AABB box = new AABB(pos, pos).inflate(MOB_RANGE);
		return !level
			.getEntities((Entity)null, box, e -> !(e instanceof Player)
				&& !(e instanceof ItemEntity) && !(e instanceof ExperienceOrb))
			.isEmpty();
	}
	
	private boolean isExplosionNearby(Vec3 pos)
	{
		long now = System.nanoTime();
		synchronized(explosions)
		{
			explosions.removeIf(e -> now - e.time > EXPLOSION_NANOS);
			return explosions.stream()
				.anyMatch(e -> e.center.distanceTo(pos) < EXPLOSION_RANGE);
		}
	}
	
	/**
	 * Blocks that spit out items on their own.
	 */
	private static boolean isItemBlockNearby(ClientLevel level, BlockPos pos)
	{
		for(BlockPos p : BlockPos.betweenClosed(pos.offset(-2, -2, -2),
			pos.offset(2, 2, 2)))
		{
			Block block = level.getBlockState(p).getBlock();
			if(block instanceof DispenserBlock || block instanceof CrafterBlock
				|| block instanceof VaultBlock
				|| block instanceof TrialSpawnerBlock
				|| block instanceof JukeboxBlock
				|| block instanceof ComposterBlock
				|| block instanceof DecoratedPotBlock
				|| block instanceof BrushableBlock)
				return true;
		}
		
		return false;
	}
	
	@Nullable
	private static String getAction(ClientLevel level, BlockPos pos,
		BlockState old, BlockState now)
	{
		if(old == now)
			return null;
		
		if(old.getBlock() == now.getBlock())
			return getInteraction(old, now);
		
		if(now.isAir())
			return old.isAir() || isNatural(old) ? null : "broke " + name(old);
		
		if(isEmpty(old))
			return isNatural(now) || isGrownByStem(level, pos, now) ? null
				: "placed " + name(now);
		
		return null;
	}
	
	/**
	 * Something that only players do to a block, without breaking it.
	 */
	@Nullable
	private static String getInteraction(BlockState old, BlockState now)
	{
		Block block = now.getBlock();
		
		if(block instanceof DoorBlock door)
			return door.type().canOpenByHand()
				&& now.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER
					? getOpenOrClose(old, now) : null;
		
		if(block instanceof TrapDoorBlock)
			return now.is(Blocks.IRON_TRAPDOOR) ? null
				: getOpenOrClose(old, now);
		
		if(block instanceof FenceGateBlock)
			return getOpenOrClose(old, now);
		
		if(block instanceof BarrelBlock)
			return !old.getValue(BarrelBlock.OPEN)
				&& now.getValue(BarrelBlock.OPEN) ? "opened " + name(block)
					: null;
		
		if(block instanceof LeverBlock)
			return changed(old, now, BlockStateProperties.POWERED)
				? "flipped " + name(block) : null;
		
		if(block instanceof ButtonBlock)
			return !old.getValue(BlockStateProperties.POWERED)
				&& now.getValue(BlockStateProperties.POWERED)
					? "pressed " + name(block) : null;
		
		if(block instanceof RepeaterBlock)
			return changed(old, now, RepeaterBlock.DELAY)
				? "changed " + name(block) : null;
		
		if(block instanceof ComparatorBlock)
			return changed(old, now, ComparatorBlock.MODE)
				? "changed " + name(block) : null;
		
		if(block instanceof DaylightDetectorBlock)
			return changed(old, now, DaylightDetectorBlock.INVERTED)
				? "changed " + name(block) : null;
		
		if(block instanceof NoteBlock)
			return changed(old, now, NoteBlock.NOTE) ? "tuned " + name(block)
				: null;
		
		if(block instanceof CakeBlock)
			return now.getValue(CakeBlock.BITES) > old.getValue(CakeBlock.BITES)
				? "ate " + name(block) : null;
		
		if(block instanceof BedBlock)
			return now.getValue(BedBlock.PART) == BedPart.HEAD
				&& !old.getValue(BedBlock.OCCUPIED)
				&& now.getValue(BedBlock.OCCUPIED) ? "slept in " + name(block)
					: null;
		
		return null;
	}
	
	/**
	 * Doors, trapdoors and fence gates, unless redstone did it.
	 */
	@Nullable
	private static String getOpenOrClose(BlockState old, BlockState now)
	{
		boolean wasOpen = old.getValue(BlockStateProperties.OPEN);
		boolean isOpen = now.getValue(BlockStateProperties.OPEN);
		if(wasOpen == isOpen || old.getValue(BlockStateProperties.POWERED)
			|| now.getValue(BlockStateProperties.POWERED))
			return null;
		
		return (isOpen ? "opened " : "closed ") + name(now.getBlock());
	}
	
	private static boolean changed(BlockState old, BlockState now,
		net.minecraft.world.level.block.state.properties.Property<?> property)
	{
		return !old.getValue(property).equals(now.getValue(property));
	}
	
	/**
	 * Air, or something like tall grass that a placed block replaces.
	 */
	private static boolean isEmpty(BlockState state)
	{
		return state.isAir()
			|| state.canBeReplaced() && state.getFluidState().isEmpty();
	}
	
	/**
	 * Blocks that appear or disappear without a player.
	 */
	private static boolean isNatural(BlockState state)
	{
		Block b = state.getBlock();
		return b instanceof LiquidBlock || b instanceof BubbleColumnBlock
			|| b instanceof BaseFireBlock || b instanceof LeavesBlock
			|| b instanceof SnowLayerBlock || b instanceof IceBlock
			|| b instanceof VegetationBlock || b instanceof GrowingPlantBlock
			|| b instanceof VineBlock || b instanceof MultifaceBlock
			|| b instanceof BambooStalkBlock || b instanceof BambooSaplingBlock
			|| b instanceof SugarCaneBlock || b instanceof CactusBlock
			|| b instanceof ChorusPlantBlock || b instanceof ChorusFlowerBlock
			|| b instanceof AmethystClusterBlock || b instanceof Fallable
			|| b instanceof ScaffoldingBlock || b instanceof MovingPistonBlock
			|| b instanceof PistonHeadBlock || b instanceof TntBlock
			|| b instanceof FrogspawnBlock || b instanceof TurtleEggBlock
			|| b instanceof SnifferEggBlock || b instanceof NetherPortalBlock
			|| b instanceof SculkSensorBlock || b instanceof SculkShriekerBlock;
	}
	
	/**
	 * Melons and pumpkins that grew next to their stem.
	 */
	private static boolean isGrownByStem(ClientLevel level, BlockPos pos,
		BlockState state)
	{
		if(!state.is(Blocks.MELON) && !state.is(Blocks.PUMPKIN))
			return false;
		
		for(BlockPos p : new BlockPos[]{pos.north(), pos.south(), pos.east(),
			pos.west()})
		{
			Block block = level.getBlockState(p).getBlock();
			if(block instanceof StemBlock || block instanceof AttachedStemBlock)
				return true;
		}
		
		return false;
	}
	
	private static String name(Block block)
	{
		return block.getName().getString();
	}
	
	private static String name(BlockState state)
	{
		return name(state.getBlock());
	}
	
	public record BlockChange(BlockPos pos, BlockState state)
	{}
	
	private record Explosion(Vec3 center, long time)
	{}
}
