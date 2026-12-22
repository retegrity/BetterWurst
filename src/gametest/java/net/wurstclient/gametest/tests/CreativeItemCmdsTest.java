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
import net.wurstclient.gametest.SingleplayerTest;

/**
 * Checks that commands that change your held item also change it on the
 * server right away, not just once you open your inventory.
 */
public final class CreativeItemCmdsTest extends SingleplayerTest
{
	private static final int OFFHAND = 40;
	
	public CreativeItemCmdsTest(ClientGameTestContext context,
		TestSingleplayerContext spContext)
	{
		super(context, spContext);
	}
	
	@Override
	protected void runImpl()
	{
		logger.info("Testing creative item commands");
		
		testCommand("diamond_sword", "enchant", 0);
		testCommand("diamond_sword", "enchant", OFFHAND);
		testCommand("diamond_sword", "rename $cTest", 0);
		testCommand("diamond_sword", "modify set custom_name \"Test\"", 0);
		testCommand(
			"written_book[written_book_content={title:\"T\",author:\"Old\"}]",
			"author New", 0);
		testCommand("potion[potion_contents={potion:\"minecraft:healing\"}]",
			"potion add minecraft:speed 2 60", 0);
		testCommand("potion[potion_contents={potion:\"minecraft:healing\"}]",
			"potion remove minecraft:instant_health", 0);
		
		// Clean up
		clearInventory();
		clearChat();
		clearToasts();
		waitForHandSwing();
	}
	
	private void testCommand(String item, String command, int slot)
	{
		clearInventory();
		runCommand("item replace entity @s "
			+ (slot == OFFHAND ? "weapon.offhand" : "hotbar.0") + " with "
			+ item);
		context
			.waitFor(mc -> !mc.player.getInventory().getItem(slot).isEmpty());
		ItemStack before = getServerItem(slot);
		
		runWurstCommand(command);
		context.waitTicks(5);
		
		ItemStack client = context.computeOnClient(
			mc -> mc.player.getInventory().getItem(slot).copy());
		ItemStack server = getServerItem(slot);
		if(ItemStack.matches(before, client))
			throw new RuntimeException("." + command + " did nothing");
		if(!ItemStack.matches(client, server))
			throw new RuntimeException(
				"." + command + " didn't change the item on the server: "
					+ server + " " + server.getComponentsPatch());
	}
	
	private ItemStack getServerItem(int slot)
	{
		return server.computeOnServer(s -> s.getPlayerList().getPlayers()
			.getFirst().getInventory().getItem(slot).copy());
	}
}
