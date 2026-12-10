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
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.wurstclient.gametest.SingleplayerTest;

public final class NoControlHackTest extends SingleplayerTest
{
	public NoControlHackTest(ClientGameTestContext context,
		TestSingleplayerContext spContext)
	{
		super(context, spContext);
	}
	
	@Override
	protected void runImpl()
	{
		logger.info("Testing NoControl hack");
		float startYaw = context.computeOnClient(mc -> mc.player.getYRot());
		float startPitch = context.computeOnClient(mc -> mc.player.getXRot());
		ServerPlayer serverPlayer = server
			.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst());
		
		// Without NoControl, /rotate should turn you
		runCommand("rotate @s 90 30");
		waitFor(
			mc -> isRotation(mc.player.getYRot(), mc.player.getXRot(), 90, 30),
			"/rotate didn't turn the player without NoControl");
		runCommand("rotate @s " + startYaw + " " + startPitch);
		waitFor(mc -> isRotation(mc.player.getYRot(), mc.player.getXRot(),
			startYaw, startPitch), "/rotate didn't turn the player back");
		
		runWurstCommand("t NoControl on");
		
		logger.info("Testing NoControl with /rotate");
		runCommand("rotate @s 90 30");
		context.waitTicks(5);
		assertRotation(startYaw, startPitch, "/rotate");
		assertServerRotation(serverPlayer, startYaw, startPitch, "/rotate");
		
		logger.info("Testing NoControl with /tp and a rotation");
		// The server only takes your rotation again after you accept the
		// teleport, so the server check also shows that it was accepted.
		runCommand("tp @s ~ ~ ~ 45 -20");
		context.waitTicks(5);
		assertRotation(startYaw, startPitch, "/tp");
		assertServerRotation(serverPlayer, startYaw, startPitch, "/tp");
		
		logger.info("Testing NoControl with /tp facing");
		runCommand("tp @s ~ ~ ~ facing ~5 ~ ~");
		context.waitTicks(5);
		assertRotation(startYaw, startPitch, "/tp facing");
		assertServerRotation(serverPlayer, startYaw, startPitch, "/tp facing");
		
		logger.info("Testing NoControl with a slot change");
		int startSlot = context
			.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
		int otherSlot = (startSlot + 4) % 9;
		server.runOnServer(s -> {
			serverPlayer.getInventory().setSelectedSlot(otherSlot);
			serverPlayer.connection
				.send(new ClientboundSetHeldSlotPacket(otherSlot));
		});
		context.waitTicks(5);
		int clientSlot = context
			.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
		if(clientSlot != startSlot)
			throw new RuntimeException(
				"NoControl didn't keep the selected slot");
		int serverSlot = server.computeOnServer(
			s -> serverPlayer.getInventory().getSelectedSlot());
		if(serverSlot != startSlot)
			throw new RuntimeException(
				"NoControl didn't tell the server the real slot");
		
		logger.info("Testing NoControl with the demo screen");
		server.runOnServer(
			s -> serverPlayer.connection.send(new ClientboundGameEventPacket(
				ClientboundGameEventPacket.DEMO_EVENT,
				ClientboundGameEventPacket.DEMO_PARAM_INTRO)));
		context.waitTicks(5);
		if(context.computeOnClient(mc -> mc.screen != null))
			throw new RuntimeException(
				"NoControl didn't block the demo screen");
		
		logger.info("Testing NoControl with reduced debug info");
		runCommand("gamerule reduced_debug_info true");
		context.waitTicks(5);
		if(context.computeOnClient(mc -> mc.showOnlyReducedInfo()))
			throw new RuntimeException(
				"NoControl didn't ignore reduced debug info");
		runWurstCommand("setcheckbox NoControl no_reduced_debug_info_(f3) off");
		waitFor(mc -> mc.showOnlyReducedInfo(),
			"reduced debug info didn't come back when NoControl ignores it");
		runWurstCommand("setcheckbox NoControl no_reduced_debug_info_(f3) on");
		runCommand("gamerule reduced_debug_info false");
		
		runWurstCommand("t NoControl off");
		context.waitTicks(5);
		clearChat();
	}
	
	private void assertRotation(float yaw, float pitch, String command)
	{
		float clientYaw = context.computeOnClient(mc -> mc.player.getYRot());
		float clientPitch = context.computeOnClient(mc -> mc.player.getXRot());
		if(!isRotation(clientYaw, clientPitch, yaw, pitch))
			throw new RuntimeException("NoControl didn't keep the rotation on "
				+ command + ": expected " + yaw + "/" + pitch + ", got "
				+ clientYaw + "/" + clientPitch);
	}
	
	private void assertServerRotation(ServerPlayer player, float yaw,
		float pitch, String command)
	{
		float serverYaw = server.computeOnServer(s -> player.getYRot());
		float serverPitch = server.computeOnServer(s -> player.getXRot());
		if(!isRotation(serverYaw, serverPitch, yaw, pitch))
			throw new RuntimeException(
				"NoControl didn't send the real rotation back after " + command
					+ ": server has " + serverYaw + "/" + serverPitch);
	}
	
	private static boolean isRotation(float yaw, float pitch, float expectedYaw,
		float expectedPitch)
	{
		return Math.abs(Mth.wrapDegrees(yaw - expectedYaw)) < 0.01F
			&& Math.abs(pitch - expectedPitch) < 0.01F;
	}
}
