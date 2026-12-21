/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.gametest.tests;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.wurstclient.WurstClient;
import net.wurstclient.gametest.SingleplayerTest;
import net.wurstclient.hack.Hack;

/**
 * Checks that TabGUI works while playing, but ignores typing in the chat.
 */
public final class TabGuiTest extends SingleplayerTest
{
	public TabGuiTest(ClientGameTestContext context,
		TestSingleplayerContext spContext)
	{
		super(context, spContext);
	}
	
	@Override
	protected void runImpl()
	{
		logger.info("Testing TabGUI");
		runWurstCommand("setmode TabGUI status enabled");
		context.waitTick();
		long before = countEnabledHacks();
		
		// Right moves the cursor, Enter sends the message
		input.pressKey(InputConstants.KEY_T);
		context.waitTicks(2);
		input.typeChars("hello");
		input.pressKey(InputConstants.KEY_RIGHT);
		input.pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(2);
		if(countEnabledHacks() != before)
			throw new RuntimeException("TabGUI reacted to typing in chat");
		
		// opens the first tab and toggles its first hack
		input.pressKey(InputConstants.KEY_RIGHT);
		input.pressKey(InputConstants.KEY_RETURN);
		if(countEnabledHacks() != before + 1)
			throw new RuntimeException("TabGUI didn't toggle a hack");
		
		// Clean up
		input.pressKey(InputConstants.KEY_RETURN);
		input.pressKey(InputConstants.KEY_LEFT);
		if(countEnabledHacks() != before)
			throw new RuntimeException("TabGUI didn't toggle the hack back");
		runWurstCommand("setmode TabGUI status disabled");
		context.waitTicks(5);
		clearChat();
	}
	
	private long countEnabledHacks()
	{
		return context.computeOnClient(mc -> WurstClient.INSTANCE.getHax()
			.getAllHax().stream().filter(Hack::isEnabled).count());
	}
}
