/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.gametest.tests;

import java.util.List;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.network.chat.Component;
import net.wurstclient.gametest.SingleplayerTest;

/**
 * Checks that AntiSpam combines repeated messages, even if they are long and
 * have an icon, and that they stay combined when the chat is rebuilt.
 */
public final class AntiSpamHackTest extends SingleplayerTest
{
	private static final String LONG_MESSAGE =
		"<Steve> " + "buy cheap diamonds at my shop ".repeat(5).trim();
	
	public AntiSpamHackTest(ClientGameTestContext context,
		TestSingleplayerContext spContext)
	{
		super(context, spContext);
	}
	
	@Override
	protected void runImpl()
	{
		logger.info("Testing AntiSpam hack");
		runWurstCommand("t AntiSpam on");
		clearChat();
		
		// Spam with a different message in between
		sendMessage(LONG_MESSAGE);
		sendMessage(LONG_MESSAGE);
		sendMessage("<Steve> hi");
		sendMessage(LONG_MESSAGE);
		sendMessage("<Steve> hi there");
		
		List<String> expected =
			List.of("<Steve> hi there", LONG_MESSAGE + " [x3]", "<Steve> hi");
		assertMessages(expected);
		
		// Same as when resizing the window
		context.runOnClient(mc -> mc.gui.hud.getChat().rescaleChat());
		assertMessages(expected);
		
		// Clean up
		runWurstCommand("t AntiSpam off");
		clearChat();
	}
	
	private void sendMessage(String message)
	{
		// The icon makes the lines shorter
		context.runOnClient(mc -> mc.gui.hud.getChat().addPlayerMessage(
			Component.literal(message), null,
			GuiMessageTag.chatModified(message)));
	}
	
	/**
	 * Compares the messages that are shown in the chat, newest first.
	 */
	private void assertMessages(List<String> expected)
	{
		List<String> actual =
			context.computeOnClient(mc -> mc.gui.hud.getChat().trimmedMessages
				.stream().filter(line -> line.endOfEntry())
				.map(line -> line.parent().content().getString()).toList());
		
		if(!actual.equals(expected))
			throw new RuntimeException("Wrong messages in chat. Expected: "
				+ expected + ", actual: " + actual);
	}
}
