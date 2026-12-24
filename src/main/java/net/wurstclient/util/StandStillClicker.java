/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.util;

import java.util.function.BooleanSupplier;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.wurstclient.WurstClient;
import net.wurstclient.mixinterface.IKeyMapping;
import net.wurstclient.mixinterface.IMinecraft;

/**
 * Clicks something in your own inventory while you're moving. Grim's
 * MultiActionsC cancels inventory clicks while the server thinks that you're
 * moving, since you can't move with your inventory open. So this stops your
 * movement for a tick first, like InvWalk's Grim mode, unless you're already
 * standing still.
 *
 * <p>
 * Everything in here has to be called from HandleInputEvent, before the game
 * handles the attack and use keys, so that your own clicks can be paused too.
 */
public final class StandStillClicker
{
	private static final Minecraft MC = WurstClient.MC;
	private static final IMinecraft IMC = WurstClient.IMC;
	
	// how many ticks to wait for the server to know that you stopped before
	// giving up, and how long to wait after giving up
	private static final int MAX_RETRIES = 3;
	private static final int COOLDOWN = 20;
	
	// the click that is done once the server knows that you stopped moving
	private Runnable click;
	private BooleanSupplier stillNeeded;
	private int retries;
	private int cooldown;
	private boolean movementPaused;
	
	// the tick in which your attacks and right-clicks are paused
	private int actionsPausedTick = -1;
	private boolean actionsPaused;
	
	/**
	 * Continues a click that was started earlier. Has to be called at the
	 * start of every HandleInputEvent.
	 *
	 * @return true if it was still working on that click in this tick
	 */
	public boolean update()
	{
		if(actionsPaused)
			resumeActions();
		
		if(click != null)
		{
			continueClick();
			return true;
		}
		
		if(cooldown > 0)
			cooldown--;
		
		return false;
	}
	
	/**
	 * Whether a new click can be started. It can't for a while after giving
	 * up, and while a chest or other container is open, since the clicks are
	 * for your own inventory.
	 */
	public boolean canStart()
	{
		return click == null && cooldown <= 0 && isOwnInventory();
	}
	
	/**
	 * Clicks right away if you're standing still. Otherwise, this stops your
	 * movement and clicks in one of the next ticks.
	 *
	 * @param click
	 *            does the inventory click
	 * @param stillNeeded
	 *            checked again right before clicking, since the item could be
	 *            gone by then
	 */
	public void start(Runnable click, BooleanSupplier stillNeeded)
	{
		this.click = click;
		this.stillNeeded = stillNeeded;
		retries = 0;
		
		if(InventoryUtils.isStandingStill())
			continueClick();
		else
			pauseMovement();
	}
	
	private void continueClick()
	{
		if(!isOwnInventory() || !stillNeeded.getAsBoolean())
		{
			finish();
			return;
		}
		
		// the server doesn't know yet that you stopped, e.g. because
		// something else made you sprint. Keys can also get pressed again in
		// the meantime.
		if(!InventoryUtils.isStandingStill()
			|| IMC.getGameMode().hasAttackedThisTick())
		{
			if(++retries > MAX_RETRIES)
			{
				finish();
				cooldown = COOLDOWN;
				return;
			}
			
			pauseMovement();
			return;
		}
		
		// do the click, then close the inventory that you didn't really open,
		// like AutoTotem
		click.run();
		if(!(MC.gui.screen() instanceof InventoryScreen))
			MC.player.connection.send(new ServerboundContainerClosePacket(
				MC.player.inventoryMenu.containerId));
			
		// clicks are only flagged before the input packet that says you're
		// moving, so you can move again this tick, but not attack or use
		// anything
		pauseActions();
		finish();
	}
	
	private void finish()
	{
		click = null;
		stillNeeded = null;
		if(movementPaused)
			resumeMovement();
	}
	
	/**
	 * Gives you back control of everything. Has to be called when the hack is
	 * turned off.
	 */
	public void reset()
	{
		finish();
		if(actionsPaused)
			resumeActions();
		
		cooldown = 0;
		actionsPausedTick = -1;
	}
	
	/**
	 * Returns true while waiting for a click, or if your actions are paused in
	 * this tick. Combat hacks have to wait during that time, since attacking
	 * in the same tick flags Grim.
	 */
	public boolean isBusy()
	{
		return click != null || actionsPausedTick == IMC.getTicks();
	}
	
	private boolean isOwnInventory()
	{
		return MC.player.containerMenu == MC.player.inventoryMenu;
	}
	
	private void pauseMovement()
	{
		for(KeyMapping key : getMovementKeys())
			IKeyMapping.get(key).forceDown(false);
		
		MC.player.setSprinting(false);
		movementPaused = true;
	}
	
	private void resumeMovement()
	{
		for(KeyMapping key : getMovementKeys())
			IKeyMapping.get(key).resetDownState();
		
		movementPaused = false;
	}
	
	private KeyMapping[] getMovementKeys()
	{
		// sneaking also flags Grim's MultiActionsC
		return new KeyMapping[]{MC.options.keyUp, MC.options.keyDown,
			MC.options.keyLeft, MC.options.keyRight, MC.options.keyJump,
			MC.options.keySprint, MC.options.keyShift};
	}
	
	/**
	 * Pauses your attacks and right-clicks for the rest of this tick, by
	 * letting go of those keys and dropping clicks that haven't been
	 * handled yet. They come back at the start of the next tick.
	 */
	public void pauseActions()
	{
		for(KeyMapping key : getActionKeys())
		{
			IKeyMapping.get(key).forceDown(false);
			while(key.consumeClick())
			{}
		}
		
		actionsPausedTick = IMC.getTicks();
		actionsPaused = true;
	}
	
	private void resumeActions()
	{
		for(KeyMapping key : getActionKeys())
			IKeyMapping.get(key).resetDownState();
		
		actionsPaused = false;
	}
	
	private KeyMapping[] getActionKeys()
	{
		return new KeyMapping[]{MC.options.keyAttack, MC.options.keyUse};
	}
}
