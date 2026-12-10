/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.PreMotionListener;
import net.wurstclient.hack.Hack;

/**
 * Brittle ice only cracks on the server, in BrittleIceBlock.stepOn(), which
 * runs every server tick that the server thinks you're on the ground. In
 * 26.x, the server also runs physics on your player every tick, and its own
 * fall lands on the ice and sets onGround from that collision. That's why
 * just sending onGround=false doesn't help.
 *
 * <p>
 * Same trick as AntiCactus and Jesus: a fake jump makes the server call
 * jumpFromGround(), which gives it 0.42 upward velocity. The server puts you
 * back at your last packet's position after every tick, so only that
 * velocity carries over, and its fall only lands again on the 7th server
 * tick. A jump every 2 ticks leaves 4 ticks for packet jitter. A longer lag
 * spike on the server can still crack the ice once.
 *
 * <p>
 * Each fake jump costs as much hunger as a real jump, 4x as much while
 * sprinting (which also pushes you forward on the server), so it briefly
 * tells the server that you stopped sprinting.
 */
@SearchTags({"safe brittle ice", "AntiBrittleIce", "anti brittle ice",
	"NoBrittleIce", "no brittle ice", "brittle ice", "ice cracking"})
public final class SafeBrittleIceHack extends Hack implements PreMotionListener
{
	private static final int JUMP_INTERVAL = 2;
	
	private int jumpTimer;
	private boolean wasOnIce;
	
	public SafeBrittleIceHack()
	{
		super("SafeBrittleIce");
		setCategory(Category.BLOCKS);
	}
	
	@Override
	protected void onEnable()
	{
		wasOnIce = false;
		jumpTimer = 0;
		EVENTS.add(PreMotionListener.class, this);
	}
	
	@Override
	protected void onDisable()
	{
		EVENTS.remove(PreMotionListener.class, this);
	}
	
	@Override
	public void onPreMotion()
	{
		LocalPlayer player = MC.player;
		if(player.isPassenger() || player.isSpectator()
			|| player.getAbilities().flying)
		{
			wasOnIce = false;
			return;
		}
		
		boolean onIce = player.onGround() && isAboveBrittleIce(0.5);
		
		// The server's own copy of your fall also needs to be stopped
		// before you land, since it would crack the ice on the tick you
		// land.
		boolean landingOnIce = !player.onGround()
			&& player.getDeltaMovement().y < 0 && isAboveBrittleIce(1);
		
		boolean jump;
		if(onIce)
			jump = !wasOnIce || ++jumpTimer >= JUMP_INTERVAL;
		else
			jump = landingOnIce;
		wasOnIce = onIce;
		
		if(!jump)
			return;
		
		jumpTimer = 0;
		
		// Sent straight to the connection, so that other hacks don't change
		// them.
		Vec3 pos = player.position();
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
	 * Whether there is brittle ice below you, at most the given distance
	 * below your feet. Checks the whole width of your hitbox, since any block
	 * under it can be the one that you're standing on.
	 */
	private boolean isAboveBrittleIce(double distance)
	{
		AABB box = MC.player.getBoundingBox();
		BlockPos min =
			BlockPos.containing(box.minX, box.minY - distance, box.minZ);
		BlockPos max = BlockPos.containing(box.maxX, box.minY - 1e-3, box.maxZ);
		
		for(BlockPos pos : BlockPos.betweenClosed(min, max))
			if(MC.level.getBlockState(pos).is(Blocks.BRITTLE_ICE))
				return true;
			
		return false;
	}
}
