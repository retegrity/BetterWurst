/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.events;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import net.wurstclient.event.CancellableEvent;
import net.wurstclient.event.Listener;

public interface ChatInputListener extends Listener
{
	public void onReceivedMessage(ChatInputEvent event);
	
	public static class ChatInputEvent
		extends CancellableEvent<ChatInputListener>
	{
		private Component component;
		private final List<GuiMessage> messages;
		private List<GuiMessage.Line> chatLines;
		
		public ChatInputEvent(Component component, List<GuiMessage> messages,
			List<GuiMessage.Line> visibleMessages)
		{
			this.component = component;
			this.messages = messages;
			chatLines = visibleMessages;
		}
		
		public Component getComponent()
		{
			return component;
		}
		
		public void setComponent(Component component)
		{
			this.component = component;
		}
		
		/**
		 * All messages in the chat, newest first.
		 */
		public List<GuiMessage> getMessages()
		{
			return messages;
		}
		
		/**
		 * The same messages, split into the lines that are shown on screen.
		 */
		public List<GuiMessage.Line> getChatLines()
		{
			return chatLines;
		}
		
		@Override
		public void fire(ArrayList<ChatInputListener> listeners)
		{
			for(ChatInputListener listener : listeners)
			{
				listener.onReceivedMessage(this);
				
				if(isCancelled())
					break;
			}
		}
		
		@Override
		public Class<ChatInputListener> getListenerType()
		{
			return ChatInputListener.class;
		}
	}
}
