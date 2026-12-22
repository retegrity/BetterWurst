/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.commands;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.ContainerInput;
import net.wurstclient.command.CmdException;
import net.wurstclient.command.CmdSyntaxError;
import net.wurstclient.command.Command;
import net.wurstclient.events.RenderListener;
import net.wurstclient.util.ChatUtils;

public final class InvseeCmd extends Command implements RenderListener
{
	private String targetName;
	
	public InvseeCmd()
	{
		super("invsee",
			"Allows you to see parts of another player's inventory.",
			".invsee <player>");
	}
	
	@Override
	public void call(String[] args) throws CmdException
	{
		if(args.length != 1)
			throw new CmdSyntaxError();
		
		if(MC.player.getAbilities().instabuild)
		{
			ChatUtils.error("Survival mode only.");
			return;
		}
		
		targetName = args[0];
		EVENTS.add(RenderListener.class, this);
	}
	
	@Override
	public void onRender(PoseStack matrixStack, float partialTicks)
	{
		boolean found = false;
		
		for(Entity entity : MC.level.entitiesForRendering())
		{
			if(!(entity instanceof RemotePlayer))
				continue;
			
			RemotePlayer player = (RemotePlayer)entity;
			
			String otherPlayerName = player.getName().getString();
			if(!otherPlayerName.equalsIgnoreCase(targetName))
				continue;
			
			ChatUtils.message("Showing inventory of " + otherPlayerName + ".");
			MC.gui.setScreen(new InvseeScreen(player));
			found = true;
			break;
		}
		
		if(!found)
			ChatUtils.error("Player not found.");
		
		targetName = null;
		EVENTS.remove(RenderListener.class, this);
	}
	
	/**
	 * Only for looking at the other player's items. Minecraft would send any
	 * clicks to the server as if they were in your own inventory.
	 */
	private static final class InvseeScreen extends InventoryScreen
	{
		public InvseeScreen(RemotePlayer player)
		{
			super(player);
		}
		
		// also used by the drop key and the hotbar keys
		@Override
		public void slotClicked(SlotWidget slot, int slotId, int buttonNum,
			ContainerInput containerInput)
		{}
		
		// includes the recipe book
		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick)
		{
			return true;
		}
		
		@Override
		public boolean mouseReleased(MouseButtonEvent event)
		{
			return true;
		}
		
		@Override
		public boolean mouseDragged(MouseButtonEvent event, double dx,
			double dy)
		{
			return true;
		}
	}
}
