/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;

import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.hack.Hack;

@SearchTags({"name protect"})
public final class NameProtectHack extends Hack
{
	public NameProtectHack()
	{
		super("NameProtect");
		setCategory(Category.RENDER);
	}
	
	public String protect(String string)
	{
		if(!isEnabled() || MC.player == null || MC.level == null)
			return string;
		
		LinkedHashMap<String, String> names = new LinkedHashMap<>();
		addName(names, string, MC.getUser().getName(), "Me");
		
		int i = 0;
		for(PlayerInfo info : MC.player.connection.getOnlinePlayers())
		{
			i++;
			addName(names, string,
				info.getProfile().name().replaceAll("\u00a7(?:\\w|\\d)", ""),
				"Player" + i);
		}
		
		for(AbstractClientPlayer player : MC.level.players())
		{
			i++;
			addName(names, string, player.getName().getString(), "Player" + i);
		}
		
		return names.isEmpty() ? string : replaceNames(string, names);
	}
	
	private void addName(LinkedHashMap<String, String> names, String string,
		String name, String replacement)
	{
		// servers can add tab list entries without a name, which would match
		// between all letters
		if(!name.isBlank() && string.contains(name))
			names.putIfAbsent(name, "\u00a7o" + replacement + "\u00a7r");
	}
	
	/**
	 * Replaces all names in one go, so names that are part of a longer name or
	 * of a replacement (like "Play") don't mess up the result.
	 */
	private String replaceNames(String string,
		LinkedHashMap<String, String> names)
	{
		List<String> longestFirst = names.keySet().stream()
			.sorted(Comparator.comparingInt(String::length).reversed())
			.toList();
		
		StringBuilder result = new StringBuilder();
		int pos = 0;
		while(pos < string.length())
		{
			String name = null;
			for(String candidate : longestFirst)
				if(string.startsWith(candidate, pos))
				{
					name = candidate;
					break;
				}
			
			if(name == null)
			{
				result.append(string.charAt(pos));
				pos++;
				continue;
			}
			
			result.append(names.get(name));
			pos += name.length();
		}
		
		return result.toString();
	}
}
