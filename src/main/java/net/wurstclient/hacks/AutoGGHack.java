/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import java.util.Locale;

import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.PacketInputListener;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;
import net.wurstclient.settings.TextFieldSetting;

@SearchTags({"auto gg", "good game", "gg"})
public final class AutoGGHack extends Hack
	implements PacketInputListener, UpdateListener
{
	// Common end-of-game phrases across minigame servers. Incoming chat is
	// stripped of formatting and lowercased before matching, so these are
	// plain lowercase substrings.
	private static final String[] DEFAULT_TRIGGERS =
		{"1st place", "1st killer", "winner:", "winner!", "you won", "you win",
			"victory", "won the game", "wins the game", "game over"};
	
	// After one trigger fires, ignore further triggers for a while so the
	// several lines a server prints at game end only send one message.
	private static final long COOLDOWN_NANOS = 8_000_000_000L;
	
	private final TextFieldSetting message = new TextFieldSetting("Message",
		"description.betterwurst.setting.autogg.message", "gg");
	
	private final SliderSetting delay = new SliderSetting("Delay",
		"description.betterwurst.setting.autogg.delay", 1, 0, 5, 0.1,
		ValueDisplay.DECIMAL.withSuffix("s"));
	
	private final TextFieldSetting customTriggers =
		new TextFieldSetting("Custom triggers",
			"description.betterwurst.setting.autogg.custom_triggers", "");
	
	private long sendTime;
	private long cooldownUntil = Long.MIN_VALUE;
	private boolean pending;
	// The connection a pending trigger belongs to, so a trigger on one server
	// can't make us send the message right after joining another server.
	private ClientPacketListener pendingConnection;
	
	public AutoGGHack()
	{
		super("AutoGG");
		setCategory(Category.CHAT);
		addSetting(message);
		addSetting(delay);
		addSetting(customTriggers);
	}
	
	@Override
	protected void onEnable()
	{
		pending = false;
		cooldownUntil = Long.MIN_VALUE;
		EVENTS.add(PacketInputListener.class, this);
		EVENTS.add(UpdateListener.class, this);
	}
	
	@Override
	protected void onDisable()
	{
		pending = false;
		EVENTS.remove(PacketInputListener.class, this);
		EVENTS.remove(UpdateListener.class, this);
	}
	
	@Override
	public void onReceivedPacket(PacketInputEvent event)
	{
		// Only react to server (system) chat, never player chat, so another
		// player typing e.g. "victory" can't trigger us.
		if(!(event.getPacket() instanceof ClientboundSystemChatPacket chat))
			return;
		
		// Skip action bar messages; those aren't real chat.
		if(chat.overlay())
			return;
		
		long now = System.nanoTime();
		if(pending || now < cooldownUntil)
			return;
		
		String text = ChatFormatting.stripFormatting(chat.content().getString())
			.toLowerCase(Locale.ROOT);
		
		if(!matchesTrigger(text))
			return;
		
		sendTime = now + (long)(Math.max(0, delay.getValue()) * 1e9);
		cooldownUntil = sendTime + COOLDOWN_NANOS;
		pending = true;
		pendingConnection = MC.getConnection();
	}
	
	private boolean matchesTrigger(String text)
	{
		for(String trigger : DEFAULT_TRIGGERS)
			if(text.contains(trigger))
				return true;
			
		for(String trigger : customTriggers.getValue().split(","))
		{
			String t = trigger.trim().toLowerCase(Locale.ROOT);
			if(!t.isEmpty() && text.contains(t))
				return true;
		}
		
		return false;
	}
	
	@Override
	public void onUpdate()
	{
		if(!pending)
			return;
			
		// If we changed servers since the trigger fired, drop it instead of
		// sending the message on the new server right after joining.
		if(MC.getConnection() != pendingConnection)
		{
			pending = false;
			return;
		}
		
		if(System.nanoTime() < sendTime)
			return;
		
		pending = false;
		sendMessage();
	}
	
	private void sendMessage()
	{
		String msg = message.getValue().strip();
		if(msg.isEmpty())
			return;
		
		ClientPacketListener connection = MC.getConnection();
		if(connection == null)
			return;
			
		// A leading slash means the player wants to run a command (like a
		// party or all-chat command) instead of sending a chat message.
		if(msg.startsWith("/"))
			connection.sendCommand(msg.substring(1));
		else
			connection.sendChat(msg);
	}
}
