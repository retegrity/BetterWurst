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

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.wurstclient.gametest.SingleplayerTest;
import net.wurstclient.options.WurstOptionsIconButton;

public final class PauseScreenTest extends SingleplayerTest
{
	public PauseScreenTest(ClientGameTestContext context,
		TestSingleplayerContext spContext)
	{
		super(context, spContext);
	}
	
	@Override
	protected void runImpl()
	{
		logger.info("Opening game menu");
		input.pressKey(InputConstants.KEY_ESCAPE);
		assertIconRow("gui.friends.open", "BetterWurst Options");
		input.setCursorPos(0, 0);
		input.setCursorPos(427, 240);
		waitForScreenshotMatch("game_menu", "https://i.imgur.com/WxuKtG6.png");
		
		logger.info("Opening BetterWurst Options screen");
		// Back to Game, Advancements, Statistics, Friends, BetterWurst Options
		for(int i = 0; i < 5; i++)
			input.pressKey(InputConstants.KEY_TAB);
		input.pressKey(InputConstants.KEY_RETURN);
		input.setCursorPos(0, 0);
		input.setCursorPos(427, 240);
		waitForScreenshotMatch("wurst_options_screen",
			"https://i.imgur.com/HR0AmQO.png");
		// TODO: Test manager screens
		input.pressKey(InputConstants.KEY_ESCAPE);
		
		logger.info("Opening statistics screen");
		input.setCursorPos(0, 0);
		context.clickScreenButton("gui.stats");
		context.waitFor(mc -> mc.gui.screen() instanceof StatsScreen statsScreen
			&& !statsScreen.isLoading);
		assertScreenshotEquals("statistics_screen",
			"https://i.imgur.com/CPMAfzO.png");
		// TODO: Test Disable BWurst button
		input.pressKey(InputConstants.KEY_ESCAPE);
		input.pressKey(InputConstants.KEY_ESCAPE);
		
		testKeepingGameMenuButtons();
		testAlternativeWurstOptionsLocation();
	}
	
	private void testKeepingGameMenuButtons()
	{
		runWurstCommand("setcheckbox WurstOptions"
			+ " remove_unnecessary_buttons_from_the_game_menu off");
		
		logger.info("Opening game menu with all vanilla buttons");
		input.pressKey(InputConstants.KEY_ESCAPE);
		assertIconRow("gui.friends.open", "menu.other_players",
			"menu.reportBugs", "menu.sendFeedback", "BetterWurst Options");
		input.pressKey(InputConstants.KEY_ESCAPE);
		
		runWurstCommand("setcheckbox WurstOptions"
			+ " remove_unnecessary_buttons_from_the_game_menu on");
	}
	
	private void testAlternativeWurstOptionsLocation()
	{
		runWurstCommand("setmode WurstOptions location statistics");
		
		logger.info("Opening game menu without BetterWurst Options");
		input.pressKey(InputConstants.KEY_ESCAPE);
		assertIconRow("gui.friends.open");
		input.pressKey(InputConstants.KEY_TAB);
		assertScreenshotEquals("game_menu_alt",
			"https://i.imgur.com/g7RRSkR.png");
		
		logger.info("Opening statistics screen with BetterWurst Options");
		context.clickScreenButton("gui.stats");
		context.waitFor(mc -> mc.gui.screen() instanceof StatsScreen statsScreen
			&& !statsScreen.isLoading);
		assertScreenshotEquals("statistics_screen_alt",
			"https://i.imgur.com/e8q4hJo.png");
		input.pressKey(InputConstants.KEY_ESCAPE);
		input.pressKey(InputConstants.KEY_ESCAPE);
		
		runWurstCommand("setmode WurstOptions location game_menu");
	}
	
	/**
	 * Checks which square buttons are in the game menu's icon row, from left
	 * to right, by their translation key or, for the BetterWurst button, by
	 * its name.
	 */
	private void assertIconRow(String... expected)
	{
		context.waitFor(mc -> mc.gui.screen() instanceof PauseScreen);
		List<String> actual = context.computeOnClient(mc -> {
			ArrayList<AbstractWidget> row = new ArrayList<>();
			for(Object child : mc.gui.screen().children())
				if(child instanceof AbstractWidget widget
					&& widget.getWidth() == WurstOptionsIconButton.SIZE
					&& widget.getHeight() == WurstOptionsIconButton.SIZE)
					row.add(widget);
				
			row.sort((a, b) -> Integer.compare(a.getX(), b.getX()));
			ArrayList<String> names = new ArrayList<>();
			for(AbstractWidget widget : row)
				names.add(widget.getMessage()
					.getContents() instanceof TranslatableContents contents
						? contents.getKey() : widget.getMessage().getString());
			return names;
		});
		
		logger.info("Game menu icon row: {}", actual);
		if(!actual.equals(List.of(expected)))
			throw new RuntimeException("Expected the game menu icon row to be "
				+ List.of(expected) + ", but it's " + actual);
	}
}
