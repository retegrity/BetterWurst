/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.util;

import java.util.Objects;
import java.util.Random;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.wurstclient.WurstClient;

/**
 * Picks a random point on a block face to aim at, instead of always aiming at
 * the exact center. Aiming at the same spot on every block makes the rotation
 * change between placements repeat exactly (e.g. only one mouse step of pitch
 * each time), which Grim's DuplicateRotPlace check flags.
 *
 * <p>
 * The point stays the same while aiming at the same face, so the rotation
 * doesn't jitter, and changes after each click via {@link #next()}.
 */
public final class FaceAimPoint
{
	private static final double MAX_OFFSET = 0.3;
	private static final int MAX_TRIES = 10;
	
	private final Random random = new Random();
	private BlockPos pos;
	private Direction side;
	private double u;
	private double v;
	
	/**
	 * Returns the point to aim at on the given face. The face is given by
	 * its block, its side and the center of the face.
	 */
	public Vec3 get(BlockPos pos, Direction side, Vec3 faceCenter)
	{
		if(!Objects.equals(pos, this.pos) || side != this.side)
		{
			this.pos = pos;
			this.side = side;
			roll();
		}
		
		return getPoint(side, faceCenter);
	}
	
	/**
	 * Same as {@link #get(BlockPos, Direction, Vec3)}, but only returns points
	 * that you can click from where you are. Otherwise, a point that is
	 * slightly out of reach or behind another block could be picked and never
	 * be changed again.
	 *
	 * @return the point to aim at, or null if none was found
	 */
	public Vec3 getClickable(BlockPos pos, Direction side, Vec3 faceCenter,
		double range)
	{
		double oldU = u;
		double oldV = v;
		boolean sameFace = pos.equals(this.pos) && side == this.side;
		
		for(int i = 0; i < MAX_TRIES; i++)
		{
			if(i > 0 || !sameFace)
				roll();
			
			Vec3 point = getPoint(side, faceCenter);
			if(!isClickable(point, pos, side, range))
				continue;
			
			this.pos = pos;
			this.side = side;
			return point;
		}
		
		// keep the point on the other face, in case that one gets used instead
		u = oldU;
		v = oldV;
		return null;
	}
	
	private boolean isClickable(Vec3 point, BlockPos pos, Direction side,
		double range)
	{
		Vec3 eyes = WurstClient.MC.player.getEyePosition();
		Vec3 end = eyes.add(point.subtract(eyes).normalize().scale(range));
		BlockHitResult hit = BlockUtils.raycast(eyes, end);
		return hit.getType() == HitResult.Type.BLOCK
			&& hit.getBlockPos().equals(pos) && hit.getDirection() == side;
	}
	
	private Vec3 getPoint(Direction side, Vec3 faceCenter)
	{
		return switch(side.getAxis())
		{
			case X -> faceCenter.add(0, u, v);
			case Y -> faceCenter.add(u, 0, v);
			case Z -> faceCenter.add(u, v, 0);
		};
	}
	
	/**
	 * Picks a new point for the next click.
	 */
	public void next()
	{
		roll();
	}
	
	private void roll()
	{
		u = (random.nextDouble() * 2 - 1) * MAX_OFFSET;
		v = (random.nextDouble() * 2 - 1) * MAX_OFFSET;
	}
}
