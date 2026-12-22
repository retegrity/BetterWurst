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

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import net.minecraft.world.level.ChunkPos;
import net.wurstclient.event.EventManager;
import net.wurstclient.events.LightUpdateListener.LightUpdateEvent;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin
{
	/**
	 * Light data from the server, mostly from newly loaded chunks.
	 */
	@Inject(
		method = "applyLightData(IILnet/minecraft/network/protocol/game/ClientboundLightUpdatePacketData;Z)V",
		at = @At("TAIL"))
	private void onApplyLightData(int x, int z,
		ClientboundLightUpdatePacketData lightData, boolean scheduleRebuild,
		CallbackInfo ci)
	{
		EventManager.fire(new LightUpdateEvent(new ChunkPos(x, z)));
	}
}
