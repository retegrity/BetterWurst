/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.events;

import java.util.ArrayList;

import net.minecraft.world.level.ChunkPos;
import net.wurstclient.event.Event;
import net.wurstclient.event.Listener;

/**
 * Called on the client thread when the light in a chunk has changed. This
 * happens some time after the blocks have changed or the chunk was loaded.
 */
public interface LightUpdateListener extends Listener
{
	public void onLightUpdate(ChunkPos chunkPos);
	
	public static class LightUpdateEvent extends Event<LightUpdateListener>
	{
		private final ChunkPos chunkPos;
		
		public LightUpdateEvent(ChunkPos chunkPos)
		{
			this.chunkPos = chunkPos;
		}
		
		@Override
		public void fire(ArrayList<LightUpdateListener> listeners)
		{
			for(LightUpdateListener listener : listeners)
				listener.onLightUpdate(chunkPos);
		}
		
		@Override
		public Class<LightUpdateListener> getListenerType()
		{
			return LightUpdateListener.class;
		}
	}
}
