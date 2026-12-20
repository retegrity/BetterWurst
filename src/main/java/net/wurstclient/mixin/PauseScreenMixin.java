/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.mixin;

import java.util.ArrayList;
import java.util.Set;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.layouts.LayoutSettings;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.wurstclient.WurstClient;
import net.wurstclient.options.WurstOptionsIconButton;
import net.wurstclient.options.WurstOptionsScreen;
import net.wurstclient.other_features.WurstOptionsOtf;

@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin extends Screen
{
	/**
	 * The icon buttons that "Remove unnecessary buttons from the Game Menu"
	 * removes. Friends stays.
	 */
	@Unique
	private static final Set<String> UNNECESSARY_BUTTONS =
		Set.of("menu.reportBugs", "menu.sendFeedback", "menu.playerReporting");
	
	private PauseScreenMixin(WurstClient wurst, Component title)
	{
		super(title);
	}
	
	/**
	 * Rearranges the row of icon buttons right before it's added to the menu,
	 * after vanilla and other mods (like Mod Menu) have filled it. Doing it
	 * here works whatever order they add their buttons in, and the menu then
	 * lays out the row like it would in vanilla.
	 */
	@WrapOperation(method = "createPauseMenu()V",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/layouts/GridLayout$RowHelper;addChild(Lnet/minecraft/client/gui/layouts/LayoutElement;ILnet/minecraft/client/gui/layouts/LayoutSettings;)Lnet/minecraft/client/gui/layouts/LayoutElement;"))
	private LayoutElement wrapAddIconButtonRow(GridLayout.RowHelper helper,
		LayoutElement child, int occupiedColumns, LayoutSettings cellSettings,
		Operation<LayoutElement> original)
	{
		if(child instanceof LinearLayout row)
			rearrangeIconButtons(row);
		
		return original.call(helper, child, occupiedColumns, cellSettings);
	}
	
	/**
	 * Removes the unnecessary buttons and adds the BetterWurst Options button
	 * after the vanilla ones, so it ends up right before the buttons from
	 * other mods, or at the end of the row.
	 */
	@Unique
	private void rearrangeIconButtons(LinearLayout row)
	{
		WurstOptionsOtf wurstOptions =
			WurstClient.INSTANCE.getOtfs().wurstOptionsOtf;
		boolean removeButtons = wurstOptions.shouldRemoveGameMenuButtons();
		boolean addButton = wurstOptions.isVisibleInGameMenu();
		if(!removeButtons && !addButton)
			return;
		
		ArrayList<LayoutElement> buttons = new ArrayList<>();
		row.visitChildren(buttons::add);
		
		if(removeButtons)
			buttons.removeIf(this::isUnnecessaryButton);
		
		if(addButton)
		{
			int index = 0;
			while(index < buttons.size() && buttons.get(index).getClass()
				.getName().startsWith("net.minecraft."))
				index++;
			
			buttons.add(index,
				new WurstOptionsIconButton(this::openWurstOptions));
		}
		
		row.removeChildren();
		for(LayoutElement button : buttons)
			row.addChild(button);
	}
	
	@Unique
	private boolean isUnnecessaryButton(LayoutElement element)
	{
		return element instanceof AbstractWidget widget
			&& widget.getMessage()
				.getContents() instanceof TranslatableContents contents
			&& UNNECESSARY_BUTTONS.contains(contents.getKey());
	}
	
	@Unique
	private void openWurstOptions(Button button)
	{
		minecraft.gui.setScreen(new WurstOptionsScreen(this));
	}
}
