/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import java.util.UUID;

import com.mojang.authlib.GameProfile;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.StringUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;
import net.wurstclient.util.FakePlayerEntity;

@SearchTags({"anti bot", "no npc", "ignore npc", "fake players", "npc filter"})
public final class AntiBotHack extends Hack
{
	/**
	 * Width of a normal player's hitbox. It stays the same for all poses
	 * except sleeping and dying.
	 */
	private static final float STANDARD_WIDTH = 0.6F;
	
	private final CheckboxSetting smallHitbox =
		new CheckboxSetting("Also filter players with smaller hitbox",
			"Also ignores players whose hitbox is smaller than the hitbox of a"
				+ " standard player. This catches fake players that are shrunk"
				+ " down on purpose.",
			false);
	
	// Plugins that spawn a bot and then shrink it (or remove it from the tab
	// list) send that change one server tick after the spawn, because the
	// spawn packets go out as soon as the entity is added to the world. So
	// for a moment, the bot looks like a normal player.
	private final SliderSetting newPlayerDelay = new SliderSetting(
		"Ignore new players",
		"Ignores players for this long after they appear. Catches bots that"
			+ " are shrunk or removed from the tab list right after spawning.",
		3, 0, 20, 1, ValueDisplay.INTEGER.withSuffix(" ticks")
			.withLabel(1, "1 tick").withLabel(0, "off"));
	
	public AntiBotHack()
	{
		super("AntiBot");
		setCategory(Category.OTHER);
		addSetting(smallHitbox);
		addSetting(newPlayerDelay);
	}
	
	/**
	 * Returns true if the given entity is an NPC/fake player that should be
	 * ignored. Real players always have an entry in the tab list, so any
	 * player entity without one is treated as a bot. So is any player with a
	 * name or UUID that real players can't have.
	 */
	public boolean isBot(Entity e)
	{
		if(!isEnabled())
			return false;
		
		if(!(e instanceof AbstractClientPlayer player)
			|| e instanceof FakePlayerEntity || e == MC.player)
			return false;
		
		// tickCount counts the client ticks since the entity was added
		if(player.tickCount < newPlayerDelay.getValueI())
			return true;
		
		if(isNpcProfile(player.getGameProfile()))
			return true;
		
		if(smallHitbox.isChecked() && hasSmallHitbox(player))
			return true;
		
		if(MC.getConnection() == null)
			return false;
		
		return MC.getConnection().getPlayerInfo(player.getUUID()) == null;
	}
	
	/**
	 * Returns true if the name or UUID can't belong to a real player.
	 */
	public static boolean isNpcProfile(GameProfile profile)
	{
		// Citizens and others use version 2 for NPCs. Real players have version
		// 4, or version 3 on offline-mode servers.
		UUID uuid = profile.id();
		if(uuid.version() == 2)
			return true;
		
		// Bedrock players (from Geyser), who can have spaces in their names.
		if(uuid.getMostSignificantBits() == 0)
			return false;
			
		// Servers don't let anyone else join with a name like this, but NPCs
		// can have color codes or spaces in their names.
		String name = profile.name();
		return name.isEmpty() || !StringUtil.isValidPlayerName(name);
	}
	
	private boolean hasSmallHitbox(AbstractClientPlayer player)
	{
		// sleeping and dying players legitimately have a much smaller hitbox
		Pose pose = player.getPose();
		if(pose == Pose.SLEEPING || pose == Pose.DYING)
			return false;
		
		return player.getBbWidth() < STANDARD_WIDTH - 0.01F;
	}
}
