/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.gametest.tests;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.wurstclient.gametest.SingleplayerTest;

public final class NoBlockRotationHackTest extends SingleplayerTest
{
	public NoBlockRotationHackTest(ClientGameTestContext context,
		TestSingleplayerContext spContext)
	{
		super(context, spContext);
	}
	
	@Override
	protected void runImpl()
	{
		logger.info("Testing NoBlockRotation hack");
		
		int variants = countGrassVariants();
		if(variants < 2)
			throw new RuntimeException("Grass blocks only used " + variants
				+ " variant(s) without NoBlockRotation");
		
		// a patch of grass to look at
		runCommand("fill 96 -51 96 104 -51 104 grass_block");
		runCommand("tp @s 100.5 -48 100.5 0 90");
		context.waitFor(mc -> mc.player.getY() == -48);
		connection.waitForChunksRender();
		context.takeScreenshot("noblockrotation_off");
		
		runWurstCommand("t NoBlockRotation on");
		variants = countGrassVariants();
		if(variants != 1)
			throw new RuntimeException("Grass blocks still used " + variants
				+ " variants with NoBlockRotation");
		// (the chunks are only marked for rebuilding on the next frame)
		context.waitTicks(2);
		connection.waitForChunksRender();
		context.takeScreenshot("noblockrotation_on");
		
		// Clean up
		runWurstCommand("t NoBlockRotation off");
		runCommand("fill 96 -51 96 104 -51 104 air");
		runCommand("tp @s 0 -57 0 0 0");
		context.waitFor(mc -> mc.player.getY() == -57);
		context.runOnClient(mc -> mc.player.setDeltaMovement(Vec3.ZERO));
		connection.waitForChunksRender();
	}
	
	/**
	 * How many different grass block variants the renderer would pick for 64
	 * different positions, using the same random seed as the renderer.
	 */
	private int countGrassVariants()
	{
		return context.computeOnClient(mc -> {
			BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
			BlockStateModel model =
				mc.getModelManager().getBlockStateModelSet().get(grass);
			
			Set<BlockStateModelPart> picked =
				Collections.newSetFromMap(new IdentityHashMap<>());
			for(int x = 0; x < 8; x++)
				for(int z = 0; z < 8; z++)
				{
					BlockPos pos = new BlockPos(x, -60, z);
					ArrayList<BlockStateModelPart> parts = new ArrayList<>();
					model.collectParts(RandomSource.create(grass.getSeed(pos)),
						parts);
					picked.add(parts.getFirst());
				}
			
			return picked.size();
		});
	}
}
