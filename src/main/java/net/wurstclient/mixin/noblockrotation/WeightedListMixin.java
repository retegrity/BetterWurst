/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.mixin.noblockrotation;

import java.util.List;
import java.util.Optional;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.util.RandomSource;
import net.minecraft.util.random.Weighted;
import net.minecraft.util.random.WeightedList;
import net.wurstclient.WurstClient;
import net.wurstclient.hack.HackList;
import net.wurstclient.mixinterface.IWeightedList;

/**
 * Makes the random variants of block models always pick the first one,
 * which in vanilla's blockstate files is the one without rotation. Runs on
 * the chunk building threads, so only marked lists check the hack.
 */
@Mixin(WeightedList.class)
public abstract class WeightedListMixin<E> implements IWeightedList
{
	@Shadow
	@Final
	private List<Weighted<E>> items;
	
	@Unique
	private boolean blockModelVariants;
	
	@Override
	public void wurst_markAsBlockModelVariants()
	{
		blockModelVariants = true;
	}
	
	@Inject(
		method = "getRandomOrThrow(Lnet/minecraft/util/RandomSource;)Ljava/lang/Object;",
		at = @At("HEAD"),
		cancellable = true)
	private void onGetRandomOrThrow(RandomSource random,
		CallbackInfoReturnable<E> cir)
	{
		if(shouldPickFirst())
			cir.setReturnValue(items.getFirst().value());
	}
	
	@Inject(
		method = "getRandom(Lnet/minecraft/util/RandomSource;)Ljava/util/Optional;",
		at = @At("HEAD"),
		cancellable = true)
	private void onGetRandom(RandomSource random,
		CallbackInfoReturnable<Optional<E>> cir)
	{
		if(shouldPickFirst())
			cir.setReturnValue(Optional.of(items.getFirst().value()));
	}
	
	@Unique
	private boolean shouldPickFirst()
	{
		if(!blockModelVariants || items.isEmpty())
			return false;
		
		HackList hax = WurstClient.INSTANCE.getHax();
		return hax != null && hax.noBlockRotationHack.isEnabled();
	}
}
