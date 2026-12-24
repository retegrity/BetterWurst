/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.HandleInputListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;
import net.wurstclient.util.InventoryUtils;
import net.wurstclient.util.ItemUtils;
import net.wurstclient.util.StandStillClicker;

@SearchTags({"AutoPotion", "auto potion", "AutoSplashPotion",
	"auto splash potion"})
public final class AutoPotionHack extends Hack implements HandleInputListener
{
	private final SliderSetting health = new SliderSetting("Health",
		"Throws a potion when your health reaches this value or falls below it.",
		6, 0.5, 9.5, 0.5, ValueDisplay.DECIMAL.withSuffix(" hearts"));
	
	// moves potions to the hotbar and pauses your clicks
	private final StandStillClicker clicker = new StandStillClicker();
	
	private int timer;
	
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
		
		clicker.reset();
		timer = 0;
	}
	
	/**
	 * Returns true while AutoPotion is throwing or moving a potion. Combat
	 * hacks wait during that time, since attacking in the same tick flags
	 * Grim.
	 */
	public boolean isBusy()
	{
		return isEnabled() && clicker.isBusy();
	}
	
	/**
	 * Runs before the game handles the attack and use keys, so that your own
	 * clicks can be paused while AutoPotion throws or moves a potion.
	 */
	@Override
	public void onHandleInput()
	{
		if(clicker.update())
			return;
		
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
		if(potionInInventory != -1 && clicker.canStart()
			&& InventoryUtils.hasFreeHotbarSlot())
			clicker.start(
				() -> IMC.getGameMode()
					.windowClick_QUICK_MOVE(potionInInventory),
				() -> isPotion(
					MC.player.getInventory().getItem(potionInInventory))
					&& InventoryUtils.hasFreeHotbarSlot());
	}
	
	private void throwPotion(int slot)
	{
		LocalPlayer player = MC.player;
		Inventory inventory = player.getInventory();
		
		// stop using something else first, e.g. a shield. Throwing right
		// after that in the same tick would flag Grim's PacketOrderI.
		if(player.isUsingItem())
		{
			clicker.pauseActions();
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
		clicker.pauseActions();
		
		// reset timer
		timer = 10;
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
