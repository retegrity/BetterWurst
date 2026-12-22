/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.HandleInputListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.mixinterface.IKeyMapping;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;
import net.wurstclient.util.InventoryUtils;
import net.wurstclient.util.ItemUtils;

@SearchTags({"AutoPotion", "auto potion", "AutoSplashPotion",
	"auto splash potion"})
public final class AutoPotionHack extends Hack implements HandleInputListener
{
	private final SliderSetting health = new SliderSetting("Health",
		"Throws a potion when your health reaches this value or falls below it.",
		6, 0.5, 9.5, 0.5, ValueDisplay.DECIMAL.withSuffix(" hearts"));
	
	// how many ticks to wait for the server to know that you stopped before
	// giving up on moving a potion, and how long to wait after giving up
	private static final int MAX_MOVE_RETRIES = 3;
	private static final int MOVE_COOLDOWN = 20;
	
	private int timer;
	
	// a potion in the main inventory that is moved to the hotbar once the
	// server knows that you stopped moving
	private int moveSlot = -1;
	private int moveRetries;
	private int moveCooldown;
	private boolean movementPaused;
	
	// the tick in which your attacks and right-clicks are paused
	private int actionsPausedTick = -1;
	private boolean actionsPaused;
	
	public AutoPotionHack()
	{
		super("AutoPotion");
		
		setCategory(Category.COMBAT);
		addSetting(health);
	}
	
	@Override
	protected void onEnable()
	{
		EVENTS.add(HandleInputListener.class, this);
	}
	
	@Override
	protected void onDisable()
	{
		EVENTS.remove(HandleInputListener.class, this);
		
		if(movementPaused)
			resumeMovement();
		if(actionsPaused)
			resumeActions();
		
		timer = 0;
		moveSlot = -1;
		moveCooldown = 0;
		actionsPausedTick = -1;
	}
	
	/**
	 * Returns true while AutoPotion is throwing or moving a potion. Combat
	 * hacks wait during that time, since attacking in the same tick flags
	 * Grim.
	 */
	public boolean isBusy()
	{
		return isEnabled()
			&& (moveSlot != -1 || actionsPausedTick == IMC.getTicks());
	}
	
	/**
	 * Runs before the game handles the attack and use keys, so that your own
	 * clicks can be paused while AutoPotion throws or moves a potion.
	 */
	@Override
	public void onHandleInput()
	{
		if(actionsPaused)
			resumeActions();
		
		if(moveSlot != -1)
		{
			continueMove();
			return;
		}
		
		if(moveCooldown > 0)
			moveCooldown--;
		
		// search potion in hotbar
		int potionInHotbar = findPotion(0, 9);
		
		// check if any potion was found
		if(potionInHotbar != -1)
		{
			// check timer
			if(timer > 0)
			{
				timer--;
				return;
			}
			
			// check health
			if(MC.player.getHealth() > health.getValueF() * 2F)
				return;
			
			// switching slots and throwing right after an attack flags Grim
			if(IMC.getGameMode().hasAttackedThisTick())
				return;
			
			throwPotion(potionInHotbar);
			return;
		}
		
		// search potion in inventory
		int potionInInventory = findPotion(9, 36);
		if(potionInInventory != -1 && moveCooldown <= 0 && canMoveToHotbar())
			startMove(potionInInventory);
	}
	
	private void throwPotion(int slot)
	{
		LocalPlayer player = MC.player;
		Inventory inventory = player.getInventory();
		
		// stop using something else first, e.g. a shield. Throwing right
		// after that in the same tick would flag Grim's PacketOrderI.
		if(player.isUsingItem())
		{
			pauseActions();
			MC.gameMode.releaseUsingItem(player);
			return;
		}
		
		// save old slot and rotation
		int oldSlot = inventory.getSelectedSlot();
		float oldPitch = player.getXRot();
		
		// The use item packet carries your rotation, and the server turns
		// you to it before throwing, so a separate look packet would just be
		// overridden. So this looks down only for that packet, and vanilla
		// sends the potion slot first. RotationFaker then makes this tick's
		// movement packet send the same rotation (Grim's BadPacketsJ).
		inventory.setSelectedSlot(slot);
		player.setXRot(90);
		IMC.getGameMode().rightClickItem();
		
		// reset rotation and slot. Vanilla sends the old slot at the start
		// of the next tick.
		player.setXRot(oldPitch);
		inventory.setSelectedSlot(oldSlot);
		
		// your own clicks would switch slots or use something in the same
		// tick
		pauseActions();
		
		// reset timer
		timer = 10;
	}
	
	/**
	 * Grim's MultiActionsC cancels inventory clicks while the server thinks
	 * that you're moving, since you can't move with your inventory open. So
	 * this stops your movement for a tick first, like InvWalk's Grim mode,
	 * unless you're already standing still.
	 */
	private void startMove(int slot)
	{
		moveSlot = slot;
		moveRetries = 0;
		
		if(InventoryUtils.isStandingStill())
		{
			continueMove();
			return;
		}
		
		pauseMovement();
	}
	
	private void continueMove()
	{
		// the potion was used or moved in the meantime
		if(!isPotion(MC.player.getInventory().getItem(moveSlot))
			|| !canMoveToHotbar())
		{
			finishMove();
			return;
		}
		
		// the server doesn't know yet that you stopped, e.g. because
		// something else made you sprint. Keys can also get pressed again in
		// the meantime.
		if(!InventoryUtils.isStandingStill()
			|| IMC.getGameMode().hasAttackedThisTick())
		{
			if(++moveRetries > MAX_MOVE_RETRIES)
			{
				finishMove();
				moveCooldown = MOVE_COOLDOWN;
				return;
			}
			
			pauseMovement();
			return;
		}
		
		// shift-click the potion into the hotbar, then close the inventory
		// that you didn't really open, like AutoTotem
		IMC.getGameMode().windowClick_QUICK_MOVE(moveSlot);
		if(!(MC.gui.screen() instanceof InventoryScreen))
			MC.player.connection.send(new ServerboundContainerClosePacket(
				MC.player.inventoryMenu.containerId));
			
		// clicks are only flagged before the input packet that says you're
		// moving, so you can move again this tick, but not attack or use
		// anything
		pauseActions();
		finishMove();
	}
	
	private void finishMove()
	{
		moveSlot = -1;
		if(movementPaused)
			resumeMovement();
	}
	
	/**
	 * Only moves potions when there is room for them in the hotbar.
	 * Otherwise, the shift-click wouldn't do anything and AutoPotion would
	 * try again every tick. Also not while a chest or other container is
	 * open, since the click is for your own inventory.
	 */
	private boolean canMoveToHotbar()
	{
		LocalPlayer player = MC.player;
		if(player.containerMenu != player.inventoryMenu)
			return false;
		
		for(int i = 0; i < 9; i++)
			if(player.getInventory().getItem(i).isEmpty())
				return true;
			
		return false;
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
	private void pauseActions()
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
	
	private int findPotion(int startSlot, int endSlot)
	{
		for(int i = startSlot; i < endSlot; i++)
			if(isPotion(MC.player.getInventory().getItem(i)))
				return i;
			
		return -1;
	}
	
	private boolean isPotion(ItemStack stack)
	{
		// filter out non-splash potion items
		if(stack.getItem() != Items.SPLASH_POTION)
			return false;
		
		// search for instant health effects
		return ItemUtils.hasEffect(stack, MobEffects.INSTANT_HEALTH);
	}
}
