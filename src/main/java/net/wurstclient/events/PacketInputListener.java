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

import net.minecraft.network.protocol.Packet;
import net.wurstclient.event.CancellableEvent;
import net.wurstclient.event.Listener;

public interface PacketInputListener extends Listener
{
	public void onReceivedPacket(PacketInputEvent event);
	
	public static class PacketInputEvent
		extends CancellableEvent<PacketInputListener>
	{
		private Packet<?> packet;
		private final ArrayList<PacketInputListener> notified;
		
		public PacketInputEvent(Packet<?> packet)
		{
			this(packet, List.of());
		}
		
		/**
		 * Continues with a packet that a listener has held back.
		 *
		 * @param notified
		 *            the listeners that already know about the packet and don't
		 *            get it again, see {@link #getNotifiedListeners()}
		 */
		public PacketInputEvent(Packet<?> packet,
			List<PacketInputListener> notified)
		{
			this.packet = packet;
			this.notified = new ArrayList<>(notified);
		}
		
		public Packet<?> getPacket()
		{
			return packet;
		}
		
		public void setPacket(Packet<?> packet)
		{
			this.packet = packet;
		}
		
		/**
		 * The listeners that have received the packet so far, including the
		 * one that's being called right now.
		 */
		public List<PacketInputListener> getNotifiedListeners()
		{
			return List.copyOf(notified);
		}
		
		@Override
		public void fire(ArrayList<PacketInputListener> listeners)
		{
			for(PacketInputListener listener : listeners)
			{
				if(notified.contains(listener))
					continue;
				
				notified.add(listener);
				listener.onReceivedPacket(this);
				
				if(isCancelled())
					break;
			}
		}
		
		@Override
		public Class<PacketInputListener> getListenerType()
		{
			return PacketInputListener.class;
		}
	}
}
