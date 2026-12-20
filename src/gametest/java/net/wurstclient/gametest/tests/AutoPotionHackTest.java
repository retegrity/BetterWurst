/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.gametest.tests;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.wurstclient.WurstClient;
import net.wurstclient.events.PacketOutputListener;
import net.wurstclient.gametest.SingleplayerTest;

/**
 * Checks that AutoPotion throws the potion down even while you look up,
 * that it stops moving for a tick before moving a potion to the hotbar (so
 * the server knows you stopped, for Grim), and that it doesn't keep
 * clicking when the hotbar is full.
 */
public final class AutoPotionHackTest extends SingleplayerTest
{
	private static final String POTION =
		"splash_potion[potion_contents={potion:\"minecraft:healing\"}]";
	
	public AutoPotionHackTest(ClientGameTestContext context,
		TestSingleplayerContext spContext)
	{
		super(context, spContext);
	}
	
	@Override
	protected void runImpl()
	{
		logger.info("Testing AutoPotion hack");
		runCommand("gamemode survival");
		context.waitFor(mc -> !mc.player.getAbilities().instabuild);
		clearInventory();
		
		ServerPlayer player = server
			.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst());
		
		testThrowingDown(player);
		testMovingWhileWalking();
		testFullHotbar();
		
		// Clean up
		runWurstCommand("t AutoPotion off");
		server.runOnServer(s -> {
			player.setHealth(player.getMaxHealth());
			player.getFoodData().setFoodLevel(20);
		});
		clearInventory();
		runCommand("gamemode creative");
		context.waitFor(mc -> mc.player.getAbilities().instabuild);
		runCommand("tp @s 0 -57 0 0 0");
		context.waitFor(mc -> mc.player.getY() == -57);
		context.runOnClient(mc -> {
			mc.player.setDeltaMovement(Vec3.ZERO);
			mc.player.avatarState().resetBob();
		});
		clearParticles();
		clearChat();
		
		// getting stone in survival unlocks recipes
		clearToasts();
	}
	
	/**
	 * Looking 45 degrees up, a potion thrown where you look lands about six
	 * blocks away, too far to heal you.
	 */
	private void testThrowingDown(ServerPlayer player)
	{
		runCommand("tp @s 0 -60 0 0 -45");
		context.waitFor(mc -> mc.player.getY() == -60 && mc.player.onGround()
			&& mc.player.getXRot() == -45);
		runCommand("item replace entity @s hotbar.0 with " + POTION);
		context.waitFor(
			mc -> mc.player.getInventory().getItem(0).is(Items.SPLASH_POTION));
		
		// food below 18 turns off natural regeneration
		server.runOnServer(s -> {
			player.getFoodData().setFoodLevel(17);
			player.getFoodData().setSaturation(0);
			player.setHealth(6);
		});
		context.waitFor(mc -> mc.player.getHealth() == 6);
		
		runWurstCommand("t AutoPotion on");
		context.waitFor(mc -> mc.player.getInventory().getItem(0).isEmpty());
		float pitch = context.computeOnClient(mc -> mc.player.getXRot());
		context.waitTicks(20);
		runWurstCommand("t AutoPotion off");
		
		float health = server.computeOnServer(s -> player.getHealth());
		logger.info("AutoPotion healed from 6 to {} health", health);
		if(health < 9)
			throw new RuntimeException("AutoPotion only healed from 6 to "
				+ health + " health, so the potion wasn't thrown down");
		
		if(pitch != -45)
			throw new RuntimeException(
				"AutoPotion changed the camera pitch from -45 to " + pitch);
		
		server.runOnServer(s -> player.setHealth(player.getMaxHealth()));
		context
			.waitFor(mc -> mc.player.getHealth() == mc.player.getMaxHealth());
	}
	
	/**
	 * Walks forward with a potion in the main inventory and checks that the
	 * server knew that you stopped when the click arrived.
	 */
	private void testMovingWhileWalking()
	{
		runCommand("tp @s 0 -60 0 0 0");
		context.waitFor(mc -> mc.player.getY() == -60 && mc.player.onGround());
		runCommand("item replace entity @s inventory.0 with " + POTION);
		context.waitFor(
			mc -> mc.player.getInventory().getItem(9).is(Items.SPLASH_POTION));
		
		input.holdKey(options -> options.keyUp);
		input.holdKey(options -> options.keySprint);
		context.waitFor(mc -> mc.player.isSprinting()
			&& mc.player.getLastSentInput().forward());
		
		List<String> clicks = new ArrayList<>();
		PacketOutputListener listener = event -> {
			if(!(event.getPacket() instanceof ServerboundContainerClickPacket))
				return;
			
			Input sent = WurstClient.MC.player.getLastSentInput();
			clicks.add("forward=" + sent.forward() + " sprinting="
				+ WurstClient.MC.player.isSprinting());
		};
		context.runOnClient(mc -> WurstClient.INSTANCE.getEventManager()
			.add(PacketOutputListener.class, listener));
		
		runWurstCommand("t AutoPotion on");
		context.waitFor(mc -> mc.player.getInventory().getItem(9).isEmpty());
		context.waitTicks(5);
		boolean movingAgain = context
			.computeOnClient(mc -> mc.player.getLastSentInput().forward());
		runWurstCommand("t AutoPotion off");
		
		context.runOnClient(mc -> WurstClient.INSTANCE.getEventManager()
			.remove(PacketOutputListener.class, listener));
		input.releaseKey(options -> options.keyUp);
		input.releaseKey(options -> options.keySprint);
		
		logger.info("AutoPotion clicks while walking: {}", clicks);
		if(!clicks.equals(List.of("forward=false sprinting=false")))
			throw new RuntimeException(
				"Expected one click while the server knew that you stopped,"
					+ " got " + clicks);
		
		if(!context.computeOnClient(
			mc -> mc.player.getInventory().getItem(0).is(Items.SPLASH_POTION)))
			throw new RuntimeException(
				"AutoPotion didn't move the potion to the hotbar");
		
		if(!movingAgain)
			throw new RuntimeException(
				"AutoPotion didn't let you walk again after moving the potion");
		
		context.waitFor(mc -> mc.player.onGround()
			&& mc.player.getDeltaMovement().horizontalDistanceSqr() < 1e-6);
		clearInventory();
	}
	
	private void testFullHotbar()
	{
		for(int i = 0; i < 9; i++)
			runCommand("item replace entity @s hotbar." + i + " with stone");
		runCommand("item replace entity @s inventory.0 with " + POTION);
		context.waitFor(
			mc -> mc.player.getInventory().getItem(9).is(Items.SPLASH_POTION)
				&& mc.player.getInventory().getItem(8).is(Items.STONE));
		
		int[] clicks = {0};
		PacketOutputListener listener = event -> {
			if(event.getPacket() instanceof ServerboundContainerClickPacket)
				clicks[0]++;
		};
		context.runOnClient(mc -> WurstClient.INSTANCE.getEventManager()
			.add(PacketOutputListener.class, listener));
		
		runWurstCommand("t AutoPotion on");
		context.waitTicks(20);
		runWurstCommand("t AutoPotion off");
		
		context.runOnClient(mc -> WurstClient.INSTANCE.getEventManager()
			.remove(PacketOutputListener.class, listener));
		
		if(clicks[0] != 0)
			throw new RuntimeException("AutoPotion sent " + clicks[0]
				+ " clicks in 20 ticks with a full hotbar, expected none");
		
		clearInventory();
	}
}
