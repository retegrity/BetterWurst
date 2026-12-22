/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.mixin.liquids;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.wurstclient.WurstClient;
import net.wurstclient.hack.HackList;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin
{
	/**
	 * Makes Liquids work. Must take priority over Freecam's raycast wrapper.
	 */
	@ModifyArg(
		method = "pick(Lnet/minecraft/world/entity/Entity;DDF)Lnet/minecraft/world/phys/HitResult;",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;pick(DFZ)Lnet/minecraft/world/phys/HitResult;",
			ordinal = 0),
		index = 2)
	private static boolean modifyIncludeFluidsForLiquids(boolean includeFluids,
		@Local(argsOnly = true) Entity cameraEntity,
		@Local(argsOnly = true) float partialTicks)
	{
		HackList hax = WurstClient.INSTANCE.getHax();
		Vec3 eyePos = hax.freecamHack.isClickingFromCamera()
			? hax.freecamHack.getCamPos(partialTicks)
			: cameraEntity.getEyePosition(partialTicks);
		
		return includeFluids || hax.liquidsHack.shouldTargetLiquids(eyePos);
	}
}
