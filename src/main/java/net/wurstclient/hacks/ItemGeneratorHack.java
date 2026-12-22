/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import java.util.Optional;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;
import net.wurstclient.util.ChatUtils;
import net.wurstclient.util.InventoryUtils;

@SearchTags({"item generator", "drop infinite"})
public final class ItemGeneratorHack extends Hack implements UpdateListener
{
	private final SliderSetting speed = new SliderSetting("Speed",
		"\u00a74\u00a7lWARNING:\u00a7r High speeds will cause a ton of lag and can easily crash the game!",
		1, 1, 36, 1, ValueDisplay.INTEGER);
	
	private final SliderSetting stackSize = new SliderSetting("Stack size",
		"How many items to place in each stack.\n"
			+ "Doesn't seem to affect performance.",
		1, 1, 64, 1, ValueDisplay.INTEGER);
	
	private final RandomSource random =
		RandomSource.createThreadLocalInstance();
	
	public ItemGeneratorHack()
	{
		super("ItemGenerator");
		
		setCategory(Category.ITEMS);
		addSetting(speed);
		addSetting(stackSize);
	}
	
	@Override
	protected void onEnable()
	{
		EVENTS.add(UpdateListener.class, this);
	}
	
	@Override
	protected void onDisable()
	{
		EVENTS.remove(UpdateListener.class, this);
	}
	
	@Override
	public void onUpdate()
	{
		if(!MC.player.hasInfiniteMaterials())
		{
			ChatUtils.error("Creative mode only.");
			setEnabled(false);
			return;
		}
		
		// typed-in values can be outside of the slider's range
		int stacks = Math.min(speed.getValueI(), 36);
		for(int i = 0; i < stacks; i++)
		{
			// only the main inventory, to keep your hotbar and armor
			int slot = 9 + i % 27;
			InventoryUtils.setCreativeStack(slot, createRandomStack());
			IMC.getGameMode().windowClick_THROW(slot);
		}
	}
	
	private ItemStack createRandomStack()
	{
		// Not sure if it's possible to get an empty optional here,
		// but if so it will just retry.
		Optional<Holder.Reference<Item>> optional = Optional.empty();
		while(optional.isEmpty())
			optional = BuiltInRegistries.ITEM.getRandom(random);
		
		// the server ignores stacks that are larger than allowed
		Item item = optional.get().value();
		int count =
			Math.clamp(stackSize.getValueI(), 1, item.getDefaultMaxStackSize());
		return new ItemStack(item, count);
	}
}
