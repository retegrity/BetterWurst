/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.mixinterface;

import net.minecraft.client.KeyMapping;

public interface IKeyMapping
{
	/*
	 * Returns whether the user is actually pressing this key on their keyboard
	 * or mouse.
	 */
	public default boolean isActuallyDown()
	{
		return wurst_isActuallyDown();
	}
	
	/**
	 * Holds or releases this key, even if it's set to "Toggle" in the
	 * controls, until {@link #resetDownState()} is called. In contrast,
	 * {@link #setDown(boolean)} would toggle the key when called with
	 * {@code true} and do nothing when called with {@code false}.
	 */
	public default void forceDown(boolean down)
	{
		wurst_forceDown(down);
	}
	
	/**
	 * Releases this key, even if it's set to "Toggle", and leaves it that way
	 * until the user presses it again.
	 */
	public default void turnOff()
	{
		wurst_turnOff();
	}
	
	/**
	 * Undoes {@link #forceDown(boolean)} for keys that are set to "Toggle".
	 */
	public default void endForceDown()
	{
		wurst_endForceDown();
	}
	
	/**
	 * Resets the pressed state to whether or not the user is actually pressing
	 * this key on their keyboard or mouse. If the key is set to "Toggle", this
	 * resets it to what the user has toggled it to instead.
	 */
	public default void resetDownState()
	{
		wurst_resetDownState();
	}
	
	/**
	 * Simulates the user pressing this key on their keyboard or mouse. This is
	 * much more aggressive than using {@link #setDown(boolean)} and should
	 * be used sparingly.
	 */
	public default void simulatePress(boolean pressed)
	{
		wurst_simulatePress(pressed);
	}
	
	public default void setDown(boolean down)
	{
		asVanilla().setDown(down);
	}
	
	public default KeyMapping asVanilla()
	{
		return (KeyMapping)this;
	}
	
	/**
	 * Returns the given KeyMapping object as an IKeyMapping.
	 */
	public static IKeyMapping get(KeyMapping kb)
	{
		return (IKeyMapping)kb;
	}
	
	/**
	 * @deprecated Use {@link #isActuallyDown()} instead.
	 */
	@Deprecated
	public boolean wurst_isActuallyDown();
	
	/**
	 * @deprecated Use {@link #forceDown(boolean)} instead.
	 */
	@Deprecated
	public void wurst_forceDown(boolean down);
	
	/**
	 * @deprecated Use {@link #turnOff()} instead.
	 */
	@Deprecated
	public void wurst_turnOff();
	
	/**
	 * @deprecated Use {@link #endForceDown()} instead.
	 */
	@Deprecated
	public void wurst_endForceDown();
	
	/**
	 * @deprecated Use {@link #resetDownState()} instead.
	 */
	@Deprecated
	public void wurst_resetDownState();
	
	/**
	 * @deprecated Use {@link #simulatePress()} instead.
	 */
	@Deprecated
	public void wurst_simulatePress(boolean pressed);
}
