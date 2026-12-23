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

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundAddEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.wurstclient.WurstClient;
import net.wurstclient.hack.HackList;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin
{
	// Regular knockback goes through Entity.lerpMotion(), see EntityMixin,
	// so that Delay mode and JumpReset can see it.
	
	/**
	 * Applies AntiKnockback's settings to additive knockback (explosions) for
	 * the local player. This doesn't call lerpMotion(), since EntityMixin would
	 * then apply the strength settings again, and to your own movement too.
	 */
	@WrapOperation(
		method = "handleAddEntityMotion(Lnet/minecraft/network/protocol/game/ClientboundAddEntityMotionPacket;)V",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;lerpMotion(Lnet/minecraft/world/phys/Vec3;)V"))
	private void wrapAddEntityMotion(Entity entity, Vec3 movement,
		Operation<Void> original, ClientboundAddEntityMotionPacket packet)
	{
		LocalPlayer player = WurstClient.MC.player;
		if(entity != player)
		{
			original.call(entity, movement);
			return;
		}
		
		HackList hax = WurstClient.INSTANCE.getHax();
		boolean ownWindCharge = hax.antiKnockbackHack.isOwnWindCharge();
		boolean fromHit =
			!ownWindCharge && hax.jumpResetHack.isHitKnockback(player);
		
		// can change the player's velocity, so it has to be called first
		Vec3 impulse =
			hax.antiKnockbackHack.modifyExplosionKnockback(packet.impulse());
		Vec3 newMovement = player.getDeltaMovement().add(impulse);
		
		if(!ownWindCharge
			&& hax.antiKnockbackHack.delayKnockback(newMovement, fromHit))
			return;
		
		player.setDeltaMovement(newMovement);
		if(fromHit)
			hax.jumpResetHack.onKnockback(newMovement);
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
