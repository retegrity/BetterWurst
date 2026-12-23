/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import net.minecraft.client.player.LocalPlayer;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.hack.Hack;

@SearchTags({"auto swim"})
public final class AutoSwimHack extends Hack
{
	public AutoSwimHack()
	{
		super("AutoSwim");
		setCategory(Category.MOVEMENT);
	}
	
	/**
	 * Whether AutoSwim holds the sprint key in this tick, which makes the game
	 * start swimming. Called from LocalPlayerMixin right after the game reads
	 * the keys.
	 */
	public boolean shouldHoldSprintKey(LocalPlayer player)
	{
		if(!isEnabled() || player.input.keyPresses.shift())
			return false;
		
		if(player.getAbilities().flying || !player.isInWater())
			return false;
		
		if(!player.isSwimming() && !player.isUnderWater())
			return false;
		
		return player.input.hasForwardImpulse();
	}
}
