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

import org.lwjgl.glfw.GLFW;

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
		input.pressKey(GLFW.GLFW_KEY_ESCAPE);
		assertIconRow("gui.friends.open", "BetterWurst Options");
		assertScreenshotEquals("game_menu", "https://i.imgur.com/ruPsaNz.png");
		
		logger.info("Opening BetterWurst Options screen");
		// Back to Game, Advancements, Statistics, Friends, BetterWurst Options
		for(int i = 0; i < 5; i++)
			input.pressKey(GLFW.GLFW_KEY_TAB);
		input.pressKey(GLFW.GLFW_KEY_ENTER);
		assertScreenshotEquals("wurst_options_screen",
			"https://i.imgur.com/ZCt7eiE.png");
		// TODO: Test manager screens
		input.pressKey(GLFW.GLFW_KEY_ESCAPE);
		
		logger.info("Opening statistics screen");
		for(int i = 0; i < 2; i++)
			input.pressKey(GLFW.GLFW_KEY_TAB);
		input.pressKey(GLFW.GLFW_KEY_ENTER);
		context.waitFor(mc -> mc.gui.screen() instanceof StatsScreen statsScreen
			&& !statsScreen.isLoading);
		assertScreenshotEquals("statistics_screen",
			"https://i.imgur.com/CPMAfzO.png");
		// TODO: Test Disable BWurst button
		input.pressKey(GLFW.GLFW_KEY_ESCAPE);
		input.pressKey(GLFW.GLFW_KEY_ESCAPE);
		
		testKeepingGameMenuButtons();
		testAlternativeWurstOptionsLocation();
	}
	
	private void testKeepingGameMenuButtons()
	{
		runWurstCommand("setcheckbox WurstOptions"
			+ " remove_unnecessary_buttons_from_the_game_menu off");
		
		logger.info("Opening game menu with all vanilla buttons");
		input.pressKey(GLFW.GLFW_KEY_ESCAPE);
		assertIconRow("menu.reportBugs", "menu.sendFeedback",
			"gui.friends.open", "menu.playerReporting", "BetterWurst Options");
		input.pressKey(GLFW.GLFW_KEY_ESCAPE);
		
		runWurstCommand("setcheckbox WurstOptions"
			+ " remove_unnecessary_buttons_from_the_game_menu on");
	}
	
	private void testAlternativeWurstOptionsLocation()
	{
		runWurstCommand("setmode WurstOptions location statistics");
		
		logger.info("Opening game menu without BetterWurst Options");
		input.pressKey(GLFW.GLFW_KEY_ESCAPE);
		assertIconRow("gui.friends.open");
		assertScreenshotEquals("game_menu_alt",
			"https://i.imgur.com/RdY7QPA.png");
		
		logger.info("Opening statistics screen with BetterWurst Options");
		for(int i = 0; i < 3; i++)
			input.pressKey(GLFW.GLFW_KEY_TAB);
		input.pressKey(GLFW.GLFW_KEY_ENTER);
		context.waitFor(mc -> mc.gui.screen() instanceof StatsScreen statsScreen
			&& !statsScreen.isLoading);
		assertScreenshotEquals("statistics_screen_alt",
			"https://i.imgur.com/e8q4hJo.png");
		input.pressKey(GLFW.GLFW_KEY_ESCAPE);
		input.pressKey(GLFW.GLFW_KEY_ESCAPE);
		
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
