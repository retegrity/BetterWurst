/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.util;

import java.io.IOException;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mojang.blaze3d.platform.IconSet;

import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.wurstclient.WurstClient;
import net.wurstclient.mixin.WindowAccessor;
import net.wurstclient.other_feature.OtfList;

/**
 * The BetterWurst window title and the BetterWurst window icon, from
 * WurstOptions.
 */
public enum WurstWindowStyle
{
	;
	
	private static final Logger LOGGER =
		LoggerFactory.getLogger("BetterWurst Window Style");
	private static final String ICON_PATH =
		"/assets/betterwurst/window_icon.png";
	
	private static boolean applied;
	
	public static boolean isEnabled()
	{
		WurstClient wurst = WurstClient.INSTANCE;
		OtfList otfs = wurst.getOtfs();
		return otfs != null && wurst.isEnabled()
			&& otfs.wurstOptionsOtf.isWindowStyleEnabled();
	}
	
	public static String getTitle()
	{
		return "BetterWurst - Minecraft "
			+ SharedConstants.getCurrentVersion().name();
	}
	
	/**
	 * Updates the window when the setting changes or BetterWurst is turned on
	 * or
	 * off. Called every tick.
	 */
	public static void update()
	{
		Minecraft mc = WurstClient.MC;
		if(mc == null)
			return;
		
		boolean enabled = isEnabled();
		if(applied == enabled)
			return;
		
		applied = enabled;
		mc.updateTitle();
		
		try
		{
			if(enabled)
				setWurstIcon(mc);
			else
				mc.getWindow().setIcon(
					mc.getVanillaPackResources().fullResources(),
					SharedConstants.getCurrentVersion().stable()
						? IconSet.RELEASE : IconSet.SNAPSHOT);
			
		}catch(IOException | RuntimeException e)
		{
			LOGGER.warn("Couldn't change the window icon", e);
		}
	}
	
	/**
	 * Sets the BetterWurst icon the same way that {@code Window.setIcon()} sets
	 * the
	 * vanilla one.
	 */
	private static void setWurstIcon(Minecraft mc) throws IOException
	{
		if(WurstWindowStyle.class.getResource(ICON_PATH) == null)
			throw new IOException("Missing " + ICON_PATH);
		
		((WindowAccessor)(Object)mc.getWindow()).wurst_setIcon(List
			.of(() -> WurstWindowStyle.class.getResourceAsStream(ICON_PATH)));
	}
}
