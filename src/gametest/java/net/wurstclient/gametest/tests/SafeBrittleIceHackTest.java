/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.gametest.tests;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrackingIceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.wurstclient.gametest.SingleplayerTest;

public final class SafeBrittleIceHackTest extends SingleplayerTest
{
	private static final BlockPos ICE = new BlockPos(100, -51, 100);
	
	public SafeBrittleIceHackTest(ClientGameTestContext context,
		TestSingleplayerContext spContext)
	{
		super(context, spContext);
	}
	
	@Override
	protected void runImpl()
	{
		logger.info("Testing SafeBrittleIce hack");
		
		// Without the hack, the ice should crack
		standOnIce();
		if(getAge() == 0)
			throw new RuntimeException(
				"Brittle ice didn't crack without SafeBrittleIce");
		
		// With the hack, it shouldn't, also not when landing on it
		runWurstCommand("t SafeBrittleIce on");
		standOnIce();
		if(getAge() != 0)
			throw new RuntimeException(
				"SafeBrittleIce didn't stop the brittle ice from cracking");
		
		// Clean up
		runWurstCommand("t SafeBrittleIce off");
		runCommand("setblock 100 -51 100 air");
		runCommand("tp @s 0 -57 0 0 0");
		context.waitFor(mc -> mc.player.getY() == -57);
		context.runOnClient(mc -> mc.player.setDeltaMovement(Vec3.ZERO));
		connection.waitForChunksRender();
		clearParticles();
		clearChat();
	}
	
	/**
	 * Drops you onto fresh brittle ice from 2 blocks up and stands on it
	 * for long enough to crack it a few times.
	 */
	private void standOnIce()
	{
		runCommand("setblock 100 -51 100 air");
		runCommand("setblock 100 -51 100 brittle_ice");
		runCommand("tp @s 100.5 -48 100.5 0 0");
		waitFor(mc -> mc.player.getY() == -50 && mc.player.onGround(),
			"Didn't land on the brittle ice");
		context.waitTicks(80);
	}
	
	private int getAge()
	{
		BlockState state =
			server.computeOnServer(s -> s.overworld().getBlockState(ICE));
		if(!state.is(Blocks.BRITTLE_ICE))
			return CrackingIceBlock.MAX_AGE + 1;
		
		return state.getValue(CrackingIceBlock.AGE);
	}
}
