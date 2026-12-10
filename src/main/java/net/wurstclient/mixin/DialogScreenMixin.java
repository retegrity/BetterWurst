/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.wurstclient.WurstClient;

/**
 * Adds a close button next to the warning button of server dialogs (custom
 * screens that the server can open, even ones that can't be closed with
 * Escape).
 */
@Mixin(DialogScreen.class)
public abstract class DialogScreenMixin extends Screen
{
	@Unique
	private static final Identifier CLOSE_SPRITE =
		Identifier.fromNamespaceAndPath("betterwurst", "dialog/close");
	
	@Unique
	private Button closeButton;
	
	@Shadow
	private Button warningButton;
	
	private DialogScreenMixin(WurstClient wurst, Component title)
	{
		super(title);
	}
	
	@Inject(method = "init()V", at = @At("TAIL"))
	private void onInit(CallbackInfo ci)
	{
		closeButton = null;
		if(!WurstClient.INSTANCE.isEnabled())
			return;
			
		// Closes the screen without running the dialog's close action, so
		// the server isn't told.
		closeButton = SpriteIconButton
			.builder(Component.literal("Close"),
				b -> minecraft.gui.setScreen(
					((DialogScreen<?>)(Object)this).previousScreen()),
				true)
			.sprite(CLOSE_SPRITE, 12, 12).size(20, 20).build();
		closeButton.setTooltip(Tooltip.create(Component
			.literal("Closes this screen. The server isn't told about it.")));
		closeButton.setTabOrderGroup(-10);
		addRenderableWidget(closeButton);
		positionCloseButton();
	}
	
	@Inject(method = "makeSureWarningButtonIsInBounds()V", at = @At("TAIL"))
	private void onMakeSureWarningButtonIsInBounds(CallbackInfo ci)
	{
		positionCloseButton();
	}
	
	/**
	 * Puts the close button to the right of the warning button. If there is
	 * no room, both buttons move left.
	 */
	@Unique
	private void positionCloseButton()
	{
		if(closeButton == null)
			return;
		
		int x = warningButton.getX() + 24;
		if(x + 20 > width)
		{
			warningButton.setX(Math.max(0, width - 44));
			x = warningButton.getX() + 24;
		}
		
		closeButton.setPosition(x, warningButton.getY());
	}
}
