/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.stream.Stream;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.item.consume_effects.ConsumeEffect;
import net.minecraft.world.item.consume_effects.TeleportRandomlyConsumeEffect;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.HandleInputListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.mixinterface.IKeyMapping;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;
import net.wurstclient.settings.TakeItemsFromSetting;
import net.wurstclient.settings.TakeItemsFromSetting.TakeItemsFrom;
import net.wurstclient.util.InventoryUtils;
import net.wurstclient.util.StandStillClicker;

@SearchTags({"auto eat", "AutoFood", "auto food", "AutoFeeder", "auto feeder",
	"AutoFeeding", "auto feeding", "AutoSoup", "auto soup"})
public final class AutoEatHack extends Hack implements HandleInputListener
{
	private final SliderSetting targetHunger = new SliderSetting(
		"Target hunger", "description.wurst.setting.autoeat.target_hunger", 10,
		0, 10, 0.5, ValueDisplay.DECIMAL);
	
	private final SliderSetting minHunger = new SliderSetting("Min hunger",
		"description.wurst.setting.autoeat.min_hunger", 6.5, 0, 10, 0.5,
		ValueDisplay.DECIMAL);
	
	private final SliderSetting injuredHunger = new SliderSetting(
		"Injured hunger", "description.wurst.setting.autoeat.injured_hunger",
		10, 0, 10, 0.5, ValueDisplay.DECIMAL);
	
	private final SliderSetting injuryThreshold =
		new SliderSetting("Injury threshold",
			"description.wurst.setting.autoeat.injury_threshold", 1.5, 0.5, 10,
			0.5, ValueDisplay.DECIMAL);
	
	private final TakeItemsFromSetting takeItemsFrom =
		TakeItemsFromSetting.withHands(this, TakeItemsFrom.HOTBAR);
	
	private final CheckboxSetting allowOffhand =
		new CheckboxSetting("Allow offhand", true);
	
	private final CheckboxSetting eatWhileWalking =
		new CheckboxSetting("Eat while walking",
			"description.wurst.setting.autoeat.eat_while_walking", false);
	
	private final CheckboxSetting allowHunger =
		new CheckboxSetting("Allow hunger effect",
			"description.wurst.setting.autoeat.allow_hunger", true);
	
	private final CheckboxSetting allowPoison =
		new CheckboxSetting("Allow poison effect",
			"description.wurst.setting.autoeat.allow_poison", false);
	
	private final CheckboxSetting allowChorus =
		new CheckboxSetting("Allow chorus fruit",
			"description.wurst.setting.autoeat.allow_chorus", false);
	
	// moves food from the inventory to the hotbar
	private final StandStillClicker clicker = new StandStillClicker();
	
	private int oldSlot = -1;
	private boolean eatingOffhand;
	private int lastActionTick = -1;
	private int waitingTick = -1;
	
	public AutoEatHack()
	{
		super("AutoEat");
		setCategory(Category.ITEMS);
		
		addSetting(targetHunger);
		addSetting(minHunger);
		addSetting(injuredHunger);
		addSetting(injuryThreshold);
		
		addSetting(takeItemsFrom);
		addSetting(allowOffhand);
		
		addSetting(eatWhileWalking);
		addSetting(allowHunger);
		addSetting(allowPoison);
		addSetting(allowChorus);
	}
	
	@Override
	protected void onEnable()
	{
		WURST.getHax().autoSoupHack.setEnabled(false);
		EVENTS.add(HandleInputListener.class, this);
	}
	
	@Override
	protected void onDisable()
	{
		EVENTS.remove(HandleInputListener.class, this);
		
		clicker.reset();
		if(isEating())
			stopEating();
	}
	
	/**
	 * Runs right before the game handles the use key, so food is selected
	 * before vanilla can right-click whatever you are holding. That click
	 * and then switching slots in the same tick would flag Grim's
	 * PacketOrderE.
	 */
	@Override
	public void onHandleInput()
	{
		if(clicker.update())
			return;
		
		LocalPlayer player = MC.player;
		
		// Lets go of the use key once the off-hand food is eaten. The client
		// only finishes eating when the server says so, and that packet is
		// handled right before this. Otherwise, the game would use the main
		// hand with the key that is still held.
		if(eatingOffhand && !player.isUsingItem())
		{
			IKeyMapping.get(MC.options.keyUse).turnOff();
			eatingOffhand = false;
		}
		
		if(!shouldEat())
		{
			if(isEating() && !waitForAttack())
				stopEating();
			
			return;
		}
		
		FoodData hungerManager = player.getFoodData();
		int foodLevel = hungerManager.getFoodLevel();
		int targetHungerI = (int)(targetHunger.getValue() * 2);
		int minHungerI = (int)(minHunger.getValue() * 2);
		int injuredHungerI = (int)(injuredHunger.getValue() * 2);
		
		if(isInjured(player) && foodLevel < injuredHungerI)
		{
			eat(-1);
			return;
		}
		
		if(foodLevel < minHungerI)
		{
			eat(-1);
			return;
		}
		
		if(foodLevel < targetHungerI)
		{
			int maxPoints = targetHungerI - foodLevel;
			eat(maxPoints);
			return;
		}
		
		// reached the target hunger
		if(isEating() && !waitForAttack())
			stopEating();
	}
	
	private void eat(int maxPoints)
	{
		LocalPlayer player = MC.player;
		Inventory inventory = player.getInventory();
		
		// vanilla would also stop using an item that was replaced later
		// this tick
		if(player.isUsingItem() && !ItemStack.isSameItem(
			player.getItemInHand(player.getUsedItemHand()),
			player.getUseItem()))
			player.stopUsingItem();
		
		int foodSlot =
			findBestFoodSlot(maxPoints, takeItemsFrom.getMaxInvSlot());
		
		// food in the inventory: move it to the hotbar first, unless you're
		// already eating something else
		if(foodSlot >= 9 && foodSlot != 40 && !isEatingAnything())
		{
			if(canMoveFood())
			{
				moveFood(foodSlot);
				return;
			}
			
			// can't move it right now, so eat something from the hotbar
			foodSlot = findBestFoodSlot(maxPoints, 9);
		}
		
		if(foodSlot == -1)
		{
			if(isEating() && !waitForAttack())
				stopEating();
			
			return;
		}
		
		// already eating, so just keep holding the use key, or vanilla stops
		// eating
		if(isEatingAnything())
		{
			if(!isEating())
			{
				// you're eating by yourself
				if(MC.options.keyUse.isDown())
					return;
				
				// you just let go, so finish it for you
				oldSlot = inventory.getSelectedSlot();
				eatingOffhand =
					player.getUsedItemHand() == InteractionHand.OFF_HAND;
			}
			
			IKeyMapping.get(MC.options.keyUse).forceDown(true);
			return;
		}
		
		if(waitForAttack())
			return;
			
		// using something else, e.g. a shield, so let go of it first. Using
		// right after that in the same tick would flag Grim's PacketOrderI.
		if(player.isUsingItem())
		{
			IKeyMapping.get(MC.options.keyUse).forceDown(false);
			MC.gameMode.releaseUsingItem(player);
			lastActionTick = IMC.getTicks();
			return;
		}
		
		if(!isEating())
			oldSlot = inventory.getSelectedSlot();
		
		lastActionTick = IMC.getTicks();
		
		if(foodSlot == 40)
		{
			eatOffhand();
			return;
		}
		
		// select and eat food, which sends the slot first
		inventory.setSelectedSlot(foodSlot);
		IMC.getGameMode().rightClickItem();
		IKeyMapping.get(MC.options.keyUse).forceDown(true);
		
		// like a vanilla right-click, so vanilla doesn't send another one
		// this tick if the food can't be eaten
		MC.rightClickDelay = 4;
	}
	
	private boolean isEatingAnything()
	{
		return MC.player.isUsingItem()
			&& MC.player.getUseItem().has(DataComponents.FOOD);
	}
	
	/**
	 * Moving food while you're walking stops you for a tick, so that only
	 * happens if AutoEat is supposed to eat while you're walking. Not while
	 * sneaking, since you could fall off the edge you're sneaking on.
	 */
	private boolean canMoveFood()
	{
		if(!clicker.canStart())
			return false;
		
		if(InventoryUtils.isStandingStill())
			return true;
		
		return eatWhileWalking.isChecked()
			&& !MC.player.getLastSentInput().shift();
	}
	
	private void moveFood(int slot)
	{
		// otherwise, the game would keep using the item you are holding
		if(isEating())
			IKeyMapping.get(MC.options.keyUse).forceDown(false);
		
		Item food = MC.player.getInventory().getItem(slot).getItem();
		clicker.start(() -> InventoryUtils.selectItem(slot),
			() -> MC.player.getInventory().getItem(slot).is(food));
	}
	
	/**
	 * Starts eating with the off-hand directly. Holding the use key to start
	 * would make the game try the main hand first, which places the block
	 * you are holding there.
	 */
	private void eatOffhand()
	{
		LocalPlayer player = MC.player;
		MC.gameMode.useItem(player, InteractionHand.OFF_HAND);
		
		// the game stops eating when the use key isn't held
		eatingOffhand = player.isUsingItem();
		IKeyMapping.get(MC.options.keyUse).forceDown(eatingOffhand);
	}
	
	/**
	 * Switching slots, using or letting go of an item right after an attack
	 * flags Grim, so this waits for the next tick instead.
	 */
	private boolean waitForAttack()
	{
		if(!IMC.getGameMode().hasAttackedThisTick())
			return false;
		
		waitingTick = IMC.getTicks() + 1;
		return true;
	}
	
	/**
	 * Returns true while AutoEat is switching slots or starting to eat, so
	 * combat hacks don't attack in the same tick. Attacking first would make
	 * AutoEat wait a tick, and this keeps them from doing that forever.
	 */
	public boolean isBusy()
	{
		int ticks = IMC.getTicks();
		return isEnabled() && (lastActionTick == ticks || waitingTick == ticks
			|| clicker.isBusy());
	}
	
	private int findBestFoodSlot(int maxPoints, int maxInvSlot)
	{
		Inventory inventory = MC.player.getInventory();
		FoodProperties bestFood = null;
		int bestSlot = -1;
		
		ArrayList<Integer> slots = new ArrayList<>();
		if(maxInvSlot == 0)
			slots.add(inventory.getSelectedSlot());
		if(allowOffhand.isChecked())
			slots.add(40);
		Stream.iterate(0, i -> i < maxInvSlot, i -> i + 1)
			.forEach(i -> slots.add(i));
		
		Comparator<FoodProperties> comparator =
			Comparator.comparingDouble(FoodProperties::saturation);
		
		for(int slot : slots)
		{
			ItemStack stack = inventory.getItem(slot);
			
			// filter out non-food items
			if(!stack.has(DataComponents.FOOD))
				continue;
				
			// Some items (like fish buckets) have food properties but can't
			// actually be eaten, because they have no consumable component.
			Consumable consumable = stack.get(DataComponents.CONSUMABLE);
			if(consumable == null)
				continue;
			
			if(!isAllowedFood(consumable))
				continue;
			
			FoodProperties food = stack.get(DataComponents.FOOD);
			if(maxPoints >= 0 && food.nutrition() > maxPoints)
				continue;
			
			// compare to previously found food
			if(bestFood == null || comparator.compare(food, bestFood) > 0)
			{
				bestFood = food;
				bestSlot = slot;
			}
		}
		
		return bestSlot;
	}
	
	private boolean shouldEat()
	{
		if(MC.player.getAbilities().instabuild)
			return false;
		
		if(!MC.player.canEat(false))
			return false;
		
		if(!eatWhileWalking.isChecked()
			&& (MC.player.zza != 0 || MC.player.xxa != 0))
			return false;
		
		if(isClickable(MC.hitResult))
			return false;
		
		return true;
	}
	
	private void stopEating()
	{
		IKeyMapping.get(MC.options.keyUse).turnOff();
		eatingOffhand = false;
		MC.player.getInventory().setSelectedSlot(oldSlot);
		oldSlot = -1;
		lastActionTick = IMC.getTicks();
	}
	
	private boolean isAllowedFood(Consumable consumable)
	{
		if(consumable == null)
			return false;
		
		for(ConsumeEffect consumeEffect : consumable.onConsumeEffects())
		{
			if(!allowChorus.isChecked()
				&& consumeEffect instanceof TeleportRandomlyConsumeEffect)
				return false;
			
			if(!(consumeEffect instanceof ApplyStatusEffectsConsumeEffect applyEffectsConsumeEffect))
				continue;
			
			for(MobEffectInstance effect : applyEffectsConsumeEffect.effects())
			{
				Holder<MobEffect> entry = effect.getEffect();
				
				if(!allowHunger.isChecked() && entry == MobEffects.HUNGER)
					return false;
				
				if(!allowPoison.isChecked() && entry == MobEffects.POISON)
					return false;
			}
		}
		
		return true;
	}
	
	public boolean isEating()
	{
		return oldSlot != -1;
	}
	
	private boolean isClickable(HitResult hitResult)
	{
		if(hitResult instanceof EntityHitResult entityHitResult)
		{
			Entity entity = entityHitResult.getEntity();
			return entity instanceof Villager
				|| entity instanceof TamableAnimal;
		}
		
		if(hitResult instanceof BlockHitResult blockHitResult)
		{
			BlockPos pos = blockHitResult.getBlockPos();
			if(pos == null)
				return false;
			
			Block block = MC.level.getBlockState(pos).getBlock();
			return block instanceof BaseEntityBlock
				|| block instanceof CraftingTableBlock;
		}
		
		return false;
	}
	
	private boolean isInjured(LocalPlayer player)
	{
		int injuryThresholdI = (int)(injuryThreshold.getValue() * 2);
		return player.getHealth() < player.getMaxHealth() - injuryThresholdI;
	}
}
