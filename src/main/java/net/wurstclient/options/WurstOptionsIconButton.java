/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.options;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.wurstclient.WurstClient;

/**
 * A square BetterWurst Options button for the game menu's row of icon
 * buttons, showing the BetterWurst window icon in the middle like the vanilla
 * icon buttons show their sprites. It has no label, but its name is still
 * the message for narration, and its tooltip is the WurstOptions
 * description, like the old wide button.
 */
public final class WurstOptionsIconButton extends Button
{
	public static final int SIZE = 20;
	
	// the window icon is 32x32, so 16x16 scales it down evenly
	private static final int ICON_SIZE = 16;
	private static final Identifier ICON =
		Identifier.fromNamespaceAndPath("betterwurst", "window_icon.png");
	
	public WurstOptionsIconButton(OnPress onPress)
	{
		super(0, 0, SIZE, SIZE, Component.literal("BetterWurst Options"),
			onPress, DEFAULT_NARRATION);
		setTooltip(
			WurstClient.INSTANCE.getOtfs().wurstOptionsOtf.createTooltip());
	}
	
	@Override
	protected void extractContents(GuiGraphicsExtractor graphics, int mouseX,
		int mouseY, float partialTicks)
	{
		extractDefaultSprite(graphics);
		int x = getX() + (getWidth() - ICON_SIZE) / 2;
		int y = getY() + (getHeight() - ICON_SIZE) / 2;
		graphics.blit(RenderPipelines.GUI_TEXTURED, ICON, x, y, 0, 0, ICON_SIZE,
			ICON_SIZE, ICON_SIZE, ICON_SIZE);
	}
}
