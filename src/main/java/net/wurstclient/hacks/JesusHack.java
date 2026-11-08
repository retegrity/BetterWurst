/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import java.util.ArrayList;
import java.util.stream.Collectors;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.AirBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.PacketOutputListener;
import net.wurstclient.events.PreMotionListener;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.util.BlockUtils;

/**
 * Prevent lava burning: In 26.x, the server also runs physics on your player
 * every tick, with its own velocity. Lava isn't solid on the server, so to
 * the server you keep falling, and about two ticks after you step onto lava,
 * that fall dips into the lava and sets you on fire. Your next movement
 * packet then puts you back on top, so you never see it on your end.
 *
 * <p>
 * The fix is the same trick as AntiCactus' "Prevent cactus-top damage": when
 * the server gets a packet that moves you up and takes you off the ground, it
 * calls jumpFromGround(), which sets its velocity to 0.42 upwards. The server
 * puts you back at your last packet's position after every tick, so only its
 * velocity carries over, and after a fake jump, its fall only reaches the
 * lava on the 8th server tick (with the 0.05 offset from onSentPacket()). So
 * every 2 ticks leaves 6 ticks for packet jitter and short lag spikes. A
 * longer lag spike on the server can still set you on fire, since the server
 * catches up on the missed ticks without any packets in between.
 *
 * <p>
 * Each fake jump costs as much hunger as a real jump, which is 4x as much
 * while sprinting (and also pushes you forward on the server), so it briefly
 * tells the server that you stopped sprinting. The server only sends the jump
 * velocity to other players, not back to you.
 */
@SearchTags({"WaterWalking", "water walking"})
public final class JesusHack extends Hack
	implements UpdateListener, PacketOutputListener, PreMotionListener
{
	// how many ticks apart the fake jumps are while standing on lava
	private static final int LAVA_JUMP_INTERVAL = 2;
	
	private final CheckboxSetting preventLavaBurning =
		new CheckboxSetting("Prevent lava burning",
			"description.wurst.setting.jesus.prevent_lava_burning", true);
	
	private int tickTimer = 10;
	private int packetTimer = 0;
	private int lavaJumpTimer;
	private boolean wasOnLava;
	
	public JesusHack()
	{
		super("Jesus");
		setCategory(Category.MOVEMENT);
		addSetting(preventLavaBurning);
	}
	
	@Override
	protected void onEnable()
	{
		wasOnLava = false;
		EVENTS.add(UpdateListener.class, this);
		EVENTS.add(PacketOutputListener.class, this);
		EVENTS.add(PreMotionListener.class, this);
	}
	
	@Override
	protected void onDisable()
	{
		EVENTS.remove(UpdateListener.class, this);
		EVENTS.remove(PacketOutputListener.class, this);
		EVENTS.remove(PreMotionListener.class, this);
	}
	
	@Override
	public void onUpdate()
	{
		// check if sneaking
		if(MC.options.keyShift.isDown())
			return;
		
		LocalPlayer player = MC.player;
		
		// move up in liquid
		if(player.isInWater() || player.isInLava())
		{
			Vec3 velocity = player.getDeltaMovement();
			player.setDeltaMovement(velocity.x, 0.11, velocity.z);
			tickTimer = 0;
			return;
		}
		
		// simulate jumping out of water
		Vec3 velocity = player.getDeltaMovement();
		if(tickTimer == 0)
			player.setDeltaMovement(velocity.x, 0.30, velocity.z);
		else if(tickTimer == 1)
			player.setDeltaMovement(velocity.x, 0, velocity.z);
		
		// update timer
		tickTimer++;
	}
	
	@Override
	public void onSentPacket(PacketOutputEvent event)
	{
		// check packet type
		if(!(event.getPacket() instanceof ServerboundMovePlayerPacket))
			return;
		
		ServerboundMovePlayerPacket packet =
			(ServerboundMovePlayerPacket)event.getPacket();
		
		// check if packet contains a position
		if(!(packet instanceof ServerboundMovePlayerPacket.Pos
			|| packet instanceof ServerboundMovePlayerPacket.PosRot))
			return;
		
		// check inWater
		if(MC.player.isInWater())
			return;
		
		// check fall distance
		if(MC.player.fallDistance > 3F)
			return;
		
		if(!isOverLiquid())
			return;
		
		// if not actually moving, cancel packet
		if(MC.player.input == null)
		{
			event.cancel();
			return;
		}
		
		// wait for timer
		packetTimer++;
		if(packetTimer < 4)
			return;
		
		// cancel old packet
		event.cancel();
		
		// get position
		double x = packet.getX(0);
		double y = packet.getY(0);
		double z = packet.getZ(0);
		
		// offset y
		y += 0.05;
		
		// create new packet
		Packet<?> newPacket;
		if(packet instanceof ServerboundMovePlayerPacket.Pos)
			newPacket = new ServerboundMovePlayerPacket.Pos(x, y, z, true,
				MC.player.horizontalCollision);
		else
			newPacket = new ServerboundMovePlayerPacket.PosRot(x, y, z,
				packet.getYRot(0), packet.getXRot(0), true,
				MC.player.horizontalCollision);
		
		// send new packet
		MC.player.connection.getConnection().send(newPacket);
	}
	
	@Override
	public void onPreMotion()
	{
		LocalPlayer player = MC.player;
		if(!preventLavaBurning.isChecked() || player.isPassenger()
			|| !shouldBeSolid())
		{
			wasOnLava = false;
			return;
		}
		
		boolean onLava = player.onGround() && isAboveLava(0.5);
		
		// The server's own copy of your falls also needs to be stopped
		// before you land on lava, since it would dip into the lava on the
		// tick you land.
		boolean landingOnLava = !player.onGround()
			&& player.getDeltaMovement().y < 0 && isAboveLava(1);
		
		boolean jump;
		if(onLava)
			jump = !wasOnLava || ++lavaJumpTimer >= LAVA_JUMP_INTERVAL;
		else
			jump = landingOnLava;
		wasOnLava = onLava;
		
		if(!jump)
			return;
		
		lavaJumpTimer = 0;
		
		// Sent straight to the connection, so that onSentPacket() doesn't
		// change them. With the same 0.05 offset as onSentPacket(), since
		// while you stand still, no other position packets are sent.
		Vec3 pos = player.position().add(0, 0.05, 0);
		boolean hCollision = player.horizontalCollision;
		Connection connection = player.connection.getConnection();
		boolean sprinting = player.isSprinting();
		if(sprinting)
			connection.send(new ServerboundPlayerCommandPacket(player,
				ServerboundPlayerCommandPacket.Action.STOP_SPRINTING));
		
		connection
			.send(new ServerboundMovePlayerPacket.Pos(pos, true, hCollision));
		connection.send(new ServerboundMovePlayerPacket.Pos(pos.add(0, 1e-6, 0),
			false, hCollision));
		connection
			.send(new ServerboundMovePlayerPacket.Pos(pos, true, hCollision));
		
		if(sprinting)
			connection.send(new ServerboundPlayerCommandPacket(player,
				ServerboundPlayerCommandPacket.Action.START_SPRINTING));
	}
	
	/**
	 * Whether there is lava below you, at most the given distance below your
	 * feet.
	 */
	private boolean isAboveLava(double distance)
	{
		AABB box = MC.player.getBoundingBox();
		BlockPos min =
			BlockPos.containing(box.minX, box.minY - distance, box.minZ);
		BlockPos max = BlockPos.containing(box.maxX, box.minY, box.maxZ);
		
		for(BlockPos pos : BlockPos.betweenClosed(min, max))
			if(MC.level.getFluidState(pos).is(FluidTags.LAVA))
				return true;
			
		return false;
	}
	
	public boolean isOverLiquid()
	{
		boolean foundLiquid = false;
		boolean foundSolid = false;
		AABB box = MC.player.getBoundingBox().move(0, -0.5, 0);
		
		// check collision boxes below player
		ArrayList<Block> blockCollisions = BlockUtils.getBlockCollisions(box)
			.map(bb -> BlockUtils.getBlock(BlockPos.containing(bb.getCenter())))
			.collect(Collectors.toCollection(ArrayList::new));
		
		for(Block block : blockCollisions)
			if(block instanceof LiquidBlock)
				foundLiquid = true;
			else if(!(block instanceof AirBlock))
				foundSolid = true;
			
		return foundLiquid && !foundSolid;
	}
	
	public boolean shouldBeSolid()
	{
		return isEnabled() && MC.player != null && MC.player.fallDistance <= 3
			&& !MC.options.keyShift.isDown() && !MC.player.isInWater()
			&& !MC.player.isInLava();
	}
}
