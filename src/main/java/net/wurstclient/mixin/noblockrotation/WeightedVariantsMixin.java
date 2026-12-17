/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.mixin.noblockrotation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.WeightedVariants;
import net.minecraft.util.random.WeightedList;
import net.wurstclient.mixinterface.IWeightedList;

/**
 * WeightedVariants holds the randomly picked variants of a block model, e.g.
 * the 4 rotations of grass blocks. Fabric's renderer API (used by Sodium)
 * adds its own methods here that pick from the same list, so the list
 * itself is changed instead of collectParts().
 */
@Mixin(WeightedVariants.class)
public class WeightedVariantsMixin
{
	@Inject(method = "<init>(Lnet/minecraft/util/random/WeightedList;)V",
		at = @At("RETURN"))
	private void onInit(WeightedList<BlockStateModel> list, CallbackInfo ci)
	{
		IWeightedList.get(list).wurst_markAsBlockModelVariants();
	}
}
