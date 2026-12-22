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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.wurstclient.gametest.SingleplayerTest;

public final class GiveCmdTest extends SingleplayerTest
{
	public GiveCmdTest(ClientGameTestContext context,
		TestSingleplayerContext spContext)
	{
		super(context, spContext);
	}
	
	@Override
	protected void runImpl()
	{
		logger.info("Testing .give command");
		
		runWurstCommand("give diamond");
		context.waitTick();
		clearToasts();
		assertOneItemInSlot(0, Items.DIAMOND);
		takeScreenshot("give_command_result");
		
		// The server ignores stacks that are too big
		clearInventory();
		runWurstCommand("give diamond_sword 2");
		assertNoItemInSlot(0);
		runWurstCommand("give ender_pearl 17");
		assertNoItemInSlot(0);
		runWurstCommand("give ender_pearl 16");
		context.waitTicks(5);
		assertServerHasSameItem();
		
		// Clean up
		clearInventory();
		clearChat();
		waitForHandSwing();
	}
	
	private void assertServerHasSameItem()
	{
		ItemStack client =
			context.computeOnClient(mc -> mc.player.getInventory().getItem(0));
		ItemStack server = this.server.computeOnServer(s -> s.getPlayerList()
			.getPlayers().getFirst().getInventory().getItem(0));
		if(client.isEmpty() || !ItemStack.matches(client, server))
			throw new RuntimeException(
				"Client has " + client + ", but server has " + server);
	}
}
