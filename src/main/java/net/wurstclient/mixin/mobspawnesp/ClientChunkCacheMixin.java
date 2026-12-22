/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.mixin.mobspawnesp;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.wurstclient.event.EventManager;
import net.wurstclient.events.LightUpdateListener.LightUpdateEvent;

@Mixin(ClientChunkCache.class)
public abstract class ClientChunkCacheMixin
{
	/**
	 * Light changes that the client calculates itself, e.g. when a torch is
	 * placed.
	 */
	@Inject(
		method = "onLightUpdate(Lnet/minecraft/world/level/LightLayer;Lnet/minecraft/core/SectionPos;)V",
		at = @At("TAIL"))
	private void onOnLightUpdate(LightLayer layer, SectionPos pos,
		CallbackInfo ci)
	{
		EventManager.fire(new LightUpdateEvent(pos.chunk()));
	}
}
