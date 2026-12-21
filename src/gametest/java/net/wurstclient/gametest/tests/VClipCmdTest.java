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
import net.wurstclient.WurstClient;
import net.wurstclient.gametest.SingleplayerTest;

public final class VClipCmdTest extends SingleplayerTest
{
	public VClipCmdTest(ClientGameTestContext context,
		TestSingleplayerContext spContext)
	{
		super(context, spContext);
	}
	
	@Override
	protected void runImpl()
	{
		logger.info("Testing .vclip command with invalid numbers");
		double before = context.computeOnClient(mc -> mc.player.getY());
		for(String height : new String[]{"NaN", "Infinity", "-Infinity"})
		{
			// in one go, because the game would freeze on the next frame
			double y = context.computeOnClient(mc -> {
				WurstClient.INSTANCE.getCmdProcessor()
					.process("vclip " + height);
				double newY = mc.player.getY();
				if(newY != before)
					mc.player.setPos(mc.player.getX(), before,
						mc.player.getZ());
				return newY;
			});
			if(y != before)
				throw new RuntimeException(
					".vclip " + height + " moved you to y=" + y);
		}
		
		// Clean up
		clearChat();
	}
}
