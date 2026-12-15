/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.mixinterface;

import net.minecraft.util.random.WeightedList;

public interface IWeightedList
{
	/**
	 * Marks the list as the random variants of a block model, so that
	 * NoBlockRotation can always pick the first one.
	 */
	public void wurst_markAsBlockModelVariants();
	
	public static IWeightedList get(WeightedList<?> list)
	{
		return (IWeightedList)(Object)list;
	}
}
