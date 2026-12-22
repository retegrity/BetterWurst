/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.wurstclient.Category;
import net.wurstclient.hack.Hack;

public final class LiquidsHack extends Hack
{
	public LiquidsHack()
	{
		super("Liquids");
		setCategory(Category.BLOCKS);
	}
	
	/**
	 * Only while holding a block, so that you can still mine and attack through
	 * the liquid with anything else. Not while your eyes are in the liquid,
	 * since then it would be in the way of everything.
	 */
	public boolean shouldTargetLiquids(Vec3 eyePos)
	{
		if(!isEnabled() || MC.level == null || !isHoldingBlock())
			return false;
		
		BlockPos pos = BlockPos.containing(eyePos);
		FluidState fluid = MC.level.getFluidState(pos);
		return fluid.isEmpty()
			|| eyePos.y >= pos.getY() + fluid.getHeight(MC.level, pos);
	}
	
	private boolean isHoldingBlock()
	{
		return MC.player != null
			&& (MC.player.getMainHandItem().getItem() instanceof BlockItem
				|| MC.player.getOffhandItem().getItem() instanceof BlockItem);
	}
}
