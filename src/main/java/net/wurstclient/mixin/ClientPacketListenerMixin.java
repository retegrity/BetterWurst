/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.mixin;

import java.util.ArrayList;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.CommonListenerCookie;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.Connection;
import net.minecraft.network.TickablePacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerLookAtPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerRotationPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.wurstclient.WurstClient;
import net.wurstclient.hacks.DetectorHack;
import net.wurstclient.hacks.NoControlHack;
import net.wurstclient.hacks.detector.WorldClues.BlockChange;
import net.wurstclient.util.ChatUtils;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin
	extends ClientCommonPacketListenerImpl
	implements TickablePacketListener, ClientGamePacketListener
{
	private ClientPacketListenerMixin(WurstClient wurst, Minecraft client,
		Connection connection, CommonListenerCookie connectionState)
	{
		super(client, connection, connectionState);
	}
	
	@Inject(
		method = "handleLogin(Lnet/minecraft/network/protocol/game/ClientboundLoginPacket;)V",
		at = @At("TAIL"))
	public void onHandleLogin(ClientboundLoginPacket packet, CallbackInfo ci)
	{
		getNoControl().onJoin();
		
		WurstClient wurst = WurstClient.INSTANCE;
		if(!wurst.isEnabled())
			return;
		
		// Remove Mojang's dishonest warning toast on safe servers
		if(!packet.enforcesSecureChat())
		{
			minecraft.getToastManager().queued.removeIf(toast -> toast
				.getToken() == SystemToast.SystemToastId.UNSECURE_SERVER_WARNING);
			return;
		}
		
		// Add an honest warning toast on unsafe servers
		MutableComponent title = Component.literal(ChatUtils.WURST_PREFIX
			+ wurst.translate("toast.wurst.nochatreports.unsafe_server.title"));
		MutableComponent message = Component.literal(
			wurst.translate("toast.wurst.nochatreports.unsafe_server.message"));
		
		SystemToast systemToast = SystemToast.multiline(minecraft,
			SystemToast.SystemToastId.UNSECURE_SERVER_WARNING, title, message);
		minecraft.getToastManager().addToast(systemToast);
	}
	
	/**
	 * Lets KeepSprint keep your sprint when the server turns it off after a
	 * knockback hit.
	 */
	@WrapOperation(
		method = "handleSetEntityData(Lnet/minecraft/network/protocol/game/ClientboundSetEntityDataPacket;)V",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/network/syncher/SynchedEntityData;assignValues(Ljava/util/List;)V"))
	private void wrapAssignValues(SynchedEntityData entityData,
		List<SynchedEntityData.DataValue<?>> values, Operation<Void> original)
	{
		LocalPlayer player = minecraft.player;
		boolean wasSprinting = player != null
			&& entityData == player.getEntityData() && player.isSprinting();
		original.call(entityData, values);
		
		if(wasSprinting && !player.isSprinting())
			WurstClient.INSTANCE.getHax().keepSprintHack.afterServerUpdate();
	}
	
	/**
	 * Lets KeepSprint put the sprinting bonus back onto your movement speed
	 * when the server sends it without that bonus.
	 */
	@Inject(
		method = "handleUpdateAttributes(Lnet/minecraft/network/protocol/game/ClientboundUpdateAttributesPacket;)V",
		at = @At("TAIL"))
	private void onHandleUpdateAttributes(
		ClientboundUpdateAttributesPacket packet, CallbackInfo ci)
	{
		LocalPlayer player = minecraft.player;
		if(player != null && packet.getEntityId() == player.getId()
			&& player.isSprinting())
			WurstClient.INSTANCE.getHax().keepSprintHack.afterServerUpdate();
	}
	
	/**
	 * Lets Detector see which block was there before, for "Find hidden
	 * players". After ensureRunningOnSameThread(), so on the main thread.
	 */
	@Inject(
		method = "handleBlockUpdate(Lnet/minecraft/network/protocol/game/ClientboundBlockUpdatePacket;)V",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/ClientLevel;setServerVerifiedBlockState(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)V"))
	private void beforeBlockUpdate(ClientboundBlockUpdatePacket packet,
		CallbackInfo ci)
	{
		DetectorHack detector = WurstClient.INSTANCE.getHax().detectorHack;
		if(detector.isFindingHiddenPlayers())
			detector.beforeBlockChanges(List
				.of(new BlockChange(packet.getPos(), packet.getBlockState())));
	}
	
	@Inject(
		method = "handleChunkBlocksUpdate(Lnet/minecraft/network/protocol/game/ClientboundSectionBlocksUpdatePacket;)V",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/network/protocol/game/ClientboundSectionBlocksUpdatePacket;runUpdates(Ljava/util/function/BiConsumer;)V"))
	private void beforeSectionBlocksUpdate(
		ClientboundSectionBlocksUpdatePacket packet, CallbackInfo ci)
	{
		DetectorHack detector = WurstClient.INSTANCE.getHax().detectorHack;
		if(!detector.isFindingHiddenPlayers())
			return;
		
		ArrayList<BlockChange> changes = new ArrayList<>();
		packet.runUpdates((pos, state) -> changes
			.add(new BlockChange(pos.immutable(), state)));
		detector.beforeBlockChanges(changes);
	}
	
	@Inject(
		method = "handleBlockEvent(Lnet/minecraft/network/protocol/game/ClientboundBlockEventPacket;)V",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/ClientLevel;blockEvent(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;II)V"))
	private void beforeBlockEvent(ClientboundBlockEventPacket packet,
		CallbackInfo ci)
	{
		DetectorHack detector = WurstClient.INSTANCE.getHax().detectorHack;
		if(detector.isFindingHiddenPlayers())
			detector.beforeBlockEvent(packet.getPos(), packet.getBlock(),
				packet.getB0(), packet.getB1());
	}
	
	/*
	 * The NoControl hooks below run right after ensureRunningOnSameThread(),
	 * which only returns on the main thread.
	 */
	
	@Inject(
		method = "handleSetHeldSlot(Lnet/minecraft/network/protocol/game/ClientboundSetHeldSlotPacket;)V",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
			shift = At.Shift.AFTER),
		cancellable = true)
	private void onHandleSetHeldSlot(ClientboundSetHeldSlotPacket packet,
		CallbackInfo ci)
	{
		if(getNoControl().shouldIgnoreSlotChange(packet))
			ci.cancel();
	}
	
	@Inject(
		method = "handleRotatePlayer(Lnet/minecraft/network/protocol/game/ClientboundPlayerRotationPacket;)V",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
			shift = At.Shift.AFTER),
		cancellable = true)
	private void onHandleRotatePlayer(ClientboundPlayerRotationPacket packet,
		CallbackInfo ci)
	{
		if(getNoControl().shouldIgnoreRotation(packet))
			ci.cancel();
	}
	
	@Inject(
		method = "handleLookAt(Lnet/minecraft/network/protocol/game/ClientboundPlayerLookAtPacket;)V",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
			shift = At.Shift.AFTER),
		cancellable = true)
	private void onHandleLookAt(ClientboundPlayerLookAtPacket packet,
		CallbackInfo ci)
	{
		if(getNoControl().shouldIgnoreLookAt())
			ci.cancel();
	}
	
	@ModifyVariable(
		method = "handleMovePlayer(Lnet/minecraft/network/protocol/game/ClientboundPlayerPositionPacket;)V",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
			shift = At.Shift.AFTER),
		argsOnly = true)
	private ClientboundPlayerPositionPacket onHandleMovePlayer(
		ClientboundPlayerPositionPacket packet)
	{
		return getNoControl().onTeleport(packet);
	}
	
	@Inject(
		method = "handleGameEvent(Lnet/minecraft/network/protocol/game/ClientboundGameEventPacket;)V",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
			shift = At.Shift.AFTER),
		cancellable = true)
	private void onHandleGameEvent(ClientboundGameEventPacket packet,
		CallbackInfo ci)
	{
		if(getNoControl().shouldIgnoreGameEvent(packet))
			ci.cancel();
	}
	
	private static NoControlHack getNoControl()
	{
		return WurstClient.INSTANCE.getHax().noControlHack;
	}
}
