/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.mixin.antiknockback;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.world.phys.Vec3;
import net.wurstclient.WurstClient;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin
{
	// Regular knockback goes through Entity.lerpMotion(), see EntityMixin,
	// so that Delay mode and JumpReset can see it.
	
	/**
	 * Applies AntiKnockback's strength settings to additive knockback
	 * (explosions) for the local player.
	 */
	@ModifyExpressionValue(
		method = "handleAddEntityMotion(Lnet/minecraft/network/protocol/game/ClientboundAddEntityMotionPacket;)V",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/network/protocol/game/ClientboundAddEntityMotionPacket;impulse()Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 modifyAddEntityMotion(Vec3 original,
		ClientboundAddEntityMotionPacket packet)
	{
		if(WurstClient.MC.player == null
			|| packet.id() != WurstClient.MC.player.getId())
			return original;
		
		return WurstClient.INSTANCE.getHax().antiKnockbackHack
			.modifyKnockback(original);
	}
	
	/**
	 * Lets AntiKnockback's Delay mode release everything it holds back
	 * before the teleport is accepted, on the main thread.
	 */
	@Inject(
		method = "handleMovePlayer(Lnet/minecraft/network/protocol/game/ClientboundPlayerPositionPacket;)V",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
			shift = At.Shift.AFTER))
	private void onHandleMovePlayer(ClientboundPlayerPositionPacket packet,
		CallbackInfo ci)
	{
		WurstClient.INSTANCE.getHax().antiKnockbackHack.onTeleport();
	}
}
