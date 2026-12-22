/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.ChatInputListener;
import net.wurstclient.hack.Hack;

@SearchTags({"NoSpam", "ChatFilter", "anti spam", "no spam", "chat filter"})
public final class AntiSpamHack extends Hack implements ChatInputListener
{
	private static final Pattern SPAM_COUNTER =
		Pattern.compile(" \\[x(\\d{1,8})\\]");
	
	public AntiSpamHack()
	{
		super("AntiSpam");
		setCategory(Category.CHAT);
	}
	
	@Override
	protected void onEnable()
	{
		EVENTS.add(ChatInputListener.class, this);
	}
	
	@Override
	protected void onDisable()
	{
		EVENTS.remove(ChatInputListener.class, this);
	}
	
	@Override
	public void onReceivedMessage(ChatInputEvent event)
	{
		String newText = getText(event.getComponent());
		int spamCounter = 1;
		
		// Compares whole messages instead of the lines on screen, since those
		// are wrapped differently if the message has an icon.
		Set<GuiMessage> repeated =
			Collections.newSetFromMap(new IdentityHashMap<>());
		for(GuiMessage message : event.getMessages())
		{
			int count = countRepeats(getText(message.content()), newText);
			if(count == 0)
				continue;
			
			spamCounter += count;
			repeated.add(message);
		}
		
		if(repeated.isEmpty())
			return;
			
		// Must be removed from both lists. Otherwise, they would come back when
		// Minecraft rebuilds the lines, for example after resizing the window.
		event.getMessages().removeIf(repeated::contains);
		event.getChatLines().removeIf(line -> repeated.contains(line.parent()));
		
		event.setComponent(
			event.getComponent().copy().append(" [x" + spamCounter + "]"));
	}
	
	/**
	 * Returns how many times the old message stands for the new one: 0 if it's
	 * a different message, 1 if it's the same one, or the number in its spam
	 * counter.
	 */
	private int countRepeats(String oldText, String newText)
	{
		if(!oldText.startsWith(newText))
			return 0;
		
		String addedText = oldText.substring(newText.length());
		if(addedText.isEmpty())
			return 1;
		
		Matcher matcher = SPAM_COUNTER.matcher(addedText);
		return matcher.matches() ? Integer.parseInt(matcher.group(1)) : 0;
	}
	
	private String getText(Component component)
	{
		return ChatFormatting.stripFormatting(component.getString());
	}
}
