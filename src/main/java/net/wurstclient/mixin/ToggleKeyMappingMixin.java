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

import net.minecraft.client.ToggleKeyMapping;
import net.wurstclient.mixinterface.IKeyMapping;

/**
 * Whenever Minecraft changes one of these keys (because the user pressed it, a
 * screen was opened, etc.), that should apply to the user's own state and not
 * to the one that a hack has set with {@link IKeyMapping#forceDown(boolean)}.
 */
@Mixin(ToggleKeyMapping.class)
public abstract class ToggleKeyMappingMixin implements IKeyMapping
{
	@Inject(method = "setDown(Z)V", at = @At("HEAD"))
	private void onSetDown(boolean down, CallbackInfo ci)
	{
		if(down)
			endForceDown();
	}
	
	@Inject(method = "release()V", at = @At("HEAD"))
	private void onRelease(CallbackInfo ci)
	{
		endForceDown();
	}
	
	@Inject(method = "reset()V", at = @At("HEAD"))
	private void onReset(CallbackInfo ci)
	{
		endForceDown();
	}
}
