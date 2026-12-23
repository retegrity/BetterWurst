/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks.templatetool.states;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.TreeSet;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.wurstclient.hacks.TemplateToolHack;
import net.wurstclient.hacks.templatetool.TemplateToolState;
import net.wurstclient.util.RenderUtils;

public final class CreatingTemplateState extends TemplateToolState
{
	private static final int NEARBY_RADIUS = 4;
	private static final List<Vec3i> NEARBY_OFFSETS = createNearbyOffsets();
	
	private int totalBlocks;
	private int blocksPerTick;
	private float progress;
	private ArrayDeque<BlockPos> unsortedBlocks;
	private TreeSet<BlockPos> sortingHelper;
	
	// remaining blocks that touch a sorted block
	private HashSet<BlockPos> reachableBlocks;
	
	@Override
	public void onEnter(TemplateToolHack hack)
	{
		totalBlocks = hack.getNonEmptyBlocks().size();
		blocksPerTick = Math.clamp(totalBlocks / 15, 1, 1024);
		
		unsortedBlocks = new ArrayDeque<>(hack.getNonEmptyBlocks().keySet());
		
		BlockPos origin = hack.getOriginPos();
		sortingHelper = new TreeSet<>(
			Comparator.<BlockPos> comparingDouble(pos -> pos.distSqr(origin))
				.thenComparing(pos -> pos));
		reachableBlocks = new HashSet<>();
	}
	
	@Override
	public void onUpdate(TemplateToolHack hack)
	{
		// Pass 1: sort by distance from origin
		if(!unsortedBlocks.isEmpty())
		{
			for(int i = 0; i < blocksPerTick && !unsortedBlocks.isEmpty(); i++)
				sortingHelper.add(unsortedBlocks.removeLast());
			
			progress = sortingHelper.size() / (float)totalBlocks;
			return;
		}
		
		// Pass 2: walk from the closest-to-origin block until no blocks are
		// left
		LinkedHashSet<BlockPos> sortedBlocks = hack.getSortedBlocks();
		for(int i = 0; i < blocksPerTick && !sortingHelper.isEmpty(); i++)
		{
			BlockPos next = getNextBlock(sortedBlocks);
			sortedBlocks.add(next);
			sortingHelper.remove(next);
			reachableBlocks.remove(next);
			
			for(Direction side : Direction.values())
			{
				BlockPos neighbor = next.relative(side);
				if(sortingHelper.contains(neighbor))
					reachableBlocks.add(neighbor);
			}
		}
		
		progress = sortingHelper.size() / (float)totalBlocks;
		if(sortedBlocks.size() == totalBlocks)
			hack.setState(new ChooseNameState());
	}
	
	/**
	 * Returns the block that is closest to the last one, out of those that
	 * touch any of the sorted blocks. If there are none, returns the remaining
	 * block that is closest to the origin.
	 */
	private BlockPos getNextBlock(LinkedHashSet<BlockPos> sortedBlocks)
	{
		if(reachableBlocks.isEmpty())
			return sortingHelper.first();
			
		// The closest block is almost always right next to the last one, so
		// look there first. Going through all blocks every time would freeze
		// the game for minutes with large templates.
		BlockPos last = sortedBlocks.getLast();
		BlockPos closest = null;
		int closestDistSq = Integer.MAX_VALUE;
		for(Vec3i offset : NEARBY_OFFSETS)
		{
			int distSq = getLengthSq(offset);
			if(distSq > closestDistSq)
				break;
			
			BlockPos pos = last.offset(offset);
			if(!reachableBlocks.contains(pos))
				continue;
			
			if(closest == null
				|| sortingHelper.comparator().compare(pos, closest) < 0)
			{
				closest = pos;
				closestDistSq = distSq;
			}
		}
		
		if(closest != null)
			return closest;
		
		return reachableBlocks.stream()
			.min(Comparator.<BlockPos> comparingDouble(last::distSqr)
				.thenComparing(sortingHelper.comparator()))
			.orElseThrow();
	}
	
	private static List<Vec3i> createNearbyOffsets()
	{
		ArrayList<Vec3i> offsets = new ArrayList<>();
		for(int x = -NEARBY_RADIUS; x <= NEARBY_RADIUS; x++)
			for(int y = -NEARBY_RADIUS; y <= NEARBY_RADIUS; y++)
				for(int z = -NEARBY_RADIUS; z <= NEARBY_RADIUS; z++)
					offsets.add(new Vec3i(x, y, z));
				
		// only the full sphere, or a closer block could be missed
		offsets.removeIf(o -> getLengthSq(o) > NEARBY_RADIUS * NEARBY_RADIUS);
		offsets
			.sort(Comparator.comparingInt(CreatingTemplateState::getLengthSq));
		return List.copyOf(offsets);
	}
	
	private static int getLengthSq(Vec3i vec)
	{
		return vec.getX() * vec.getX() + vec.getY() * vec.getY()
			+ vec.getZ() * vec.getZ();
	}
	
	@Override
	public void onRender(TemplateToolHack hack, PoseStack matrixStack,
		float partialTicks)
	{
		int black = 0x80000000;
		int green30 = 0x4D00FF00;
		
		BlockPos start = hack.getStartPos();
		BlockPos end = hack.getEndPos();
		AABB bounds =
			AABB.encapsulatingFullBlocks(start, end).deflate(1 / 16.0);
		
		// Draw scanner
		double scannerX = Mth.lerp(progress, bounds.minX, bounds.maxX);
		AABB scanner = bounds.setMinX(scannerX).setMaxX(scannerX);
		RenderUtils.drawOutlinedBox(matrixStack, scanner, black, true);
		RenderUtils.drawSolidBox(matrixStack, scanner, green30, true);
		
		// Draw recently sorted blocks
		List<AABB> boxes = hack.getSortedBlocks().reversed().stream()
			.map(pos -> new AABB(pos).deflate(1 / 16.0)).limit(1024).toList();
		RenderUtils.drawOutlinedBoxes(matrixStack, boxes, black, false);
	}
	
	@Override
	protected String getMessage(TemplateToolHack hack)
	{
		return "Creating template...";
	}
}
