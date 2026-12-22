/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.wurstclient.util.LastServerRememberer;

@Mixin(ConnectScreen.class)
public abstract class ConnectScreenMixin
{
	/**
	 * Remembers servers that weren't joined from the server list, e.g. with
	 * Quick Play. Otherwise, "Reconnect" and AutoReconnect would do nothing or
	 * join an older server.
	 */
	@Inject(
		method = "startConnecting(Lnet/minecraft/client/gui/screens/Screen;Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/multiplayer/resolver/ServerAddress;Lnet/minecraft/client/multiplayer/ServerData;ZLnet/minecraft/client/multiplayer/TransferState;)V",
		at = @At("HEAD"))
	private static void onStartConnecting(Screen parent, Minecraft minecraft,
		ServerAddress hostAndPort, ServerData data, boolean isQuickPlay,
		TransferState transferState, CallbackInfo ci)
	{
		LastServerRememberer.setLastServer(data);
	}
}
