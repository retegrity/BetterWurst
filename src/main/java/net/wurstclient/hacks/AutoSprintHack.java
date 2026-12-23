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
import net.wurstclient.settings.CheckboxSetting;

@SearchTags({"auto sprint"})
public final class AutoSprintHack extends Hack
{
	private final CheckboxSetting allDirections =
		new CheckboxSetting("Omnidirectional Sprint",
			"Sprint in all directions, not just forward.", false);
	
	private final CheckboxSetting hungry = new CheckboxSetting("Hungry Sprint",
		"Sprint even on low hunger.", false);
	
	private boolean pausedThisTick;
	
	public AutoSprintHack()
	{
		super("AutoSprint");
		setCategory(Category.MOVEMENT);
		addSetting(allDirections);
		addSetting(hungry);
	}
	
	/**
	 * Skips the current tick, for hacks that walk by themselves and shouldn't
	 * sprint. Call it in onUpdate().
	 */
	public void pauseThisTick()
	{
		pausedThisTick = true;
	}
	
	/**
	 * Whether AutoSprint holds the sprint key in this tick, so the game starts
	 * sprinting by itself in the same tick, and the server sees the sprint key
	 * like with a real player. Doing this in onUpdate() would be too early,
	 * since the game reads the movement keys after that. Called from
	 * LocalPlayerMixin.
	 */
	public boolean shouldHoldSprintKey(LocalPlayer player)
	{
		boolean paused = pausedThisTick;
		pausedThisTick = false;
		if(!isEnabled() || paused)
			return false;
		
		// sprinting underwater would start swimming, that's what AutoSwim does
		if(player.isSwimming())
			return false;
		
		if(player.isUnderWater() && !player.getAbilities().flying)
			return false;
		
		if(allDirections.isChecked())
			return player.input.getMoveVector().length() > 1e-5F;
		
		return player.input.hasForwardImpulse();
	}
	
	public boolean shouldOmniSprint()
	{
		return isEnabled() && allDirections.isChecked();
	}
	
	public boolean shouldSprintHungry()
	{
		return isEnabled() && hungry.isChecked();
	}
}
