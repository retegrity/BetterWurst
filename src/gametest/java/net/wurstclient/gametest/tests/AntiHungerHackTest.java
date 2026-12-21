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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import net.wurstclient.gametest.SingleplayerTest;

/**
 * Checks that AntiHunger still saves hunger, but doesn't make the server add
 * up the steps of a staircase into one big fall.
 */
public final class AntiHungerHackTest extends SingleplayerTest
{
	private static final int STEPS = 20;
	
	private ServerPlayer player;
	
	public AntiHungerHackTest(ClientGameTestContext context,
		TestSingleplayerContext spContext)
	{
		super(context, spContext);
	}
	
	@Override
	protected void runImpl()
	{
		logger.info("Testing AntiHunger hack");
		player = server
			.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst());
		buildStairs(true);
		runCommand("gamemode survival");
		context.waitFor(mc -> !mc.player.getAbilities().instabuild);
		
		testWalkingDown();
		testRealFall();
		testJumping();
		
		// Clean up
		runWurstCommand("t AntiHunger off");
		buildStairs(false);
		server.runOnServer(s -> {
			player.setHealth(player.getMaxHealth());
			player.getFoodData().setFoodLevel(20);
		});
		runCommand("gamemode creative");
		context.waitFor(mc -> mc.player.getAbilities().instabuild);
		runCommand("tp @s 0 -57 0 0 0");
		context.waitFor(mc -> mc.player.getY() == -57);
		context.runOnClient(mc -> {
			mc.player.setDeltaMovement(Vec3.ZERO);
			mc.player.avatarState().resetBob();
		});
		context.waitTicks(10);
		clearParticles();
		clearChat();
		clearToasts();
	}
	
	/**
	 * 10 blocks down in half block steps, then mining, which shows the server
	 * that you are on the ground.
	 */
	private void testWalkingDown()
	{
		start(20.5, -50, 5.5);
		runWurstCommand("t AntiHunger on");
		
		input.holdKey(options -> options.keyUp);
		double maxFall = 0;
		for(int i = 0; i < 300
			&& context.computeOnClient(mc -> mc.player.getZ()) < 27; i++)
		{
			context.waitTick();
			maxFall = Math.max(maxFall,
				server.computeOnServer(s -> (double)player.fallDistance));
		}
		input.releaseKey(options -> options.keyUp);
		context.waitTicks(25);
		
		double y = context.computeOnClient(mc -> mc.player.getY());
		if(y != -60)
			throw new RuntimeException("Didn't get down the stairs, y=" + y);
		
		context.runOnClient(mc -> mc.player.setXRot(90));
		input.holdKey(options -> options.keyAttack);
		context.waitTicks(30);
		input.releaseKey(options -> options.keyAttack);
		runWurstCommand("t AntiHunger off");
		context.waitTicks(25);
		
		float health = server.computeOnServer(s -> player.getHealth());
		logger.info("Walked down 10 blocks: max fall distance {}, health {}",
			maxFall, health);
		if(health != 20 || maxFall > 2)
			throw new RuntimeException(
				"Walking down stairs counted as a fall of " + maxFall
					+ " blocks, health is " + health);
	}
	
	/**
	 * A real fall should hurt when you land, not later.
	 */
	private void testRealFall()
	{
		start(5.5, -52, 0.5);
		runWurstCommand("t AntiHunger on");
		context.waitFor(mc -> !mc.player.onGround());
		context.waitFor(mc -> mc.player.onGround());
		context.waitTicks(3);
		float health = server.computeOnServer(s -> player.getHealth());
		context.waitTicks(25);
		runWurstCommand("t AntiHunger off");
		context.waitTicks(25);
		float later = server.computeOnServer(s -> player.getHealth());
		logger.info("Fell 8 blocks: health {}, later {}", health, later);
		if(health != 15 || later != health)
			throw new RuntimeException("Expected 5 fall damage on landing,"
				+ " but health was " + health + " and later " + later);
	}
	
	private void testJumping()
	{
		float without = jumpExhaustion();
		runWurstCommand("t AntiHunger on");
		float with = jumpExhaustion();
		runWurstCommand("t AntiHunger off");
		logger.info("Exhaustion from sprint-jumping: {} without AntiHunger,"
			+ " {} with it", without, with);
		if(without < 0.5F || with > without * 0.3F)
			throw new RuntimeException(
				"AntiHunger didn't save hunger while sprint-jumping: " + with
					+ " instead of " + without);
	}
	
	private float jumpExhaustion()
	{
		start(0.5, -60, -60.5);
		float before = exhaustion();
		input.holdKey(options -> options.keyUp);
		input.holdKey(options -> options.keySprint);
		input.holdKey(options -> options.keyJump);
		context.waitTicks(60);
		input.releaseKey(options -> options.keyUp);
		input.releaseKey(options -> options.keySprint);
		input.releaseKey(options -> options.keyJump);
		float after = exhaustion();
		context.waitTicks(20);
		return after - before;
	}
	
	/**
	 * Food 17 allows sprinting, but turns off natural regeneration.
	 */
	private void start(double x, double y, double z)
	{
		runCommand("tp @s " + x + " " + y + " " + z + " 0 0");
		context.waitFor(mc -> mc.player.getZ() == z);
		server.runOnServer(s -> {
			player.resetFallDistance();
			player.setHealth(20);
			player.getFoodData().setFoodLevel(17);
			player.getFoodData().setSaturation(5);
		});
	}
	
	private float exhaustion()
	{
		return server.computeOnServer(s -> {
			// each 4 points of exhaustion use up 1 point of saturation
			TagValueOutput output =
				TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
			player.getFoodData().addAdditionalSaveData(output);
			return output.buildResult().getFloatOr("foodExhaustionLevel", 0)
				- 4 * player.getFoodData().getSaturationLevel();
		});
	}
	
	private void buildStairs(boolean build)
	{
		server.runOnServer(s -> {
			for(int i = 0; i < STEPS; i++)
				for(int x = 19; x <= 21; x++)
				{
					int halves = STEPS - i;
					for(int y = 0; y < halves / 2; y++)
						setBlock(x, y, i,
							build ? Blocks.SMOOTH_STONE : Blocks.AIR);
					
					if(halves % 2 == 1)
						setBlock(x, halves / 2, i,
							build ? Blocks.SMOOTH_STONE_SLAB : Blocks.AIR);
				}
		});
		context.waitTicks(20);
	}
	
	private void setBlock(int x, int y, int z, Block block)
	{
		player.level().setBlockAndUpdate(new BlockPos(x, -60 + y, 5 + z),
			block.defaultBlockState());
	}
}
