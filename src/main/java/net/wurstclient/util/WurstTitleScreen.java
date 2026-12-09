/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.util;

import java.time.LocalDate;
import java.time.Month;

import net.minecraft.SharedConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.wurstclient.WurstClient;
import net.wurstclient.other_feature.OtfList;

/**
 * The retro main menu: Wurst artwork in place of the Minecraft
 * logo,
 * upside-down logo for the "umop-apisdn!" splash, Santa hat in December and
 * the copyright texts in the corners.
 */
public enum WurstTitleScreen
{
	;
	
	private static final String WEBSITE = "BetterWurst on GitHub";
	public static final String WEBSITE_URL =
		"https://github.com/retegrity/BetterWurst";
	
	private static final Identifier LOGO =
		Identifier.fromNamespaceAndPath("betterwurst", "wurst_380.png");
	private static final Identifier SANTA_HAT =
		Identifier.fromNamespaceAndPath("betterwurst", "santa_hat");
	
	private static final int LOGO_WIDTH = 256;
	private static final int LOGO_HEIGHT = 64;
	private static final int LOGO_TEXTURE_WIDTH = 1500;
	private static final int LOGO_TEXTURE_HEIGHT = 380;
	private static final int HAT_SIZE = 48;
	private static final int WEBSITE_BOTTOM_MARGIN = 12;
	
	/**
	 * Whether the retro main menu is turned on in WurstOptions.
	 * It's
	 * off while BetterWurst is disabled.
	 */
	public static boolean isEnabled()
	{
		WurstClient wurst = WurstClient.INSTANCE;
		OtfList otfs = wurst.getOtfs();
		return otfs != null && wurst.isEnabled()
			&& otfs.wurstOptionsOtf.isMainMenuEnabled();
	}
	
	public static void renderLogo(GuiGraphicsExtractor graphics, int width,
		float alpha, boolean upsideDown)
	{
		// 30 is the height offset that the title screen uses
		renderLogo(graphics, width, alpha, 30, upsideDown);
	}
	
	public static void renderLogo(GuiGraphicsExtractor graphics, int width,
		float alpha, int heightOffset, boolean upsideDown)
	{
		int x = width / 2 - LOGO_WIDTH / 2;
		int y = heightOffset + 6;
		int color = ARGB.white(alpha);
		
		graphics.pose().pushMatrix();
		if(upsideDown)
		{
			graphics.pose().translate(x + LOGO_WIDTH / 2F,
				y + LOGO_HEIGHT / 2F);
			graphics.pose().rotate((float)Math.PI);
			graphics.pose().translate(-(x + LOGO_WIDTH / 2F),
				-(y + LOGO_HEIGHT / 2F));
		}
		
		graphics.blit(GuiPipeline.TEXTURED, LOGO, x, y, 0, 0, LOGO_WIDTH,
			LOGO_HEIGHT, LOGO_TEXTURE_WIDTH, LOGO_TEXTURE_HEIGHT,
			LOGO_TEXTURE_WIDTH, LOGO_TEXTURE_HEIGHT, color);
		
		if(LocalDate.now().getMonth() == Month.DECEMBER)
			graphics.blitSprite(GuiPipeline.TEXTURED, SANTA_HAT, x + 112,
				y - 36, HAT_SIZE, HAT_SIZE, color);
		
		graphics.pose().popMatrix();
	}
	
	public static void renderTexts(GuiGraphicsExtractor graphics, Font font,
		int width, int height)
	{
		int white = 0xFFFFFFFF;
		
		String[] right =
			{"Minecraft " + SharedConstants.getCurrentVersion().name(),
				"Copyright Mojang AB", "Do not distribute!"};
		for(int i = 0; i < right.length; i++)
			graphics.text(font, right[i], width - font.width(right[i]) - 8,
				8 + i * 10, white);
		
		graphics.text(font, "BetterWurst " + WurstClient.VERSION, 8, 8, white);
		graphics.text(font, "Copyright Alexander01998, retegrity", 8, 18,
			white);
		graphics.text(font, "All rights reserved.", 8, 28, white);
		
		graphics.centeredText(font, "§n" + WEBSITE, width / 2,
			height - WEBSITE_BOTTOM_MARGIN, white);
	}
	
	public static boolean isWebsiteLink(Font font, int width, int height,
		double mouseX, double mouseY)
	{
		int linkWidth = font.width("§n" + WEBSITE);
		int linkY = height - WEBSITE_BOTTOM_MARGIN;
		return mouseY >= linkY && mouseY < linkY + 10
			&& mouseX > width / 2.0 - linkWidth / 2.0
			&& mouseX < width / 2.0 + linkWidth / 2.0;
	}
}
