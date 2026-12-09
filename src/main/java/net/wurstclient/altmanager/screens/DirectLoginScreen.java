/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.altmanager.screens;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.wurstclient.altmanager.BrowserLoginManager;
import net.wurstclient.altmanager.LoginManager;

/**
 * The "Direct Login" screen. Logs into the entered account immediately, without
 * saving it as an alt, then returns to the title screen. See
 * {@link AltLoginScreen} for the layout.
 */
public final class DirectLoginScreen extends AltLoginScreen
{
	public DirectLoginScreen(Screen prevScreen)
	{
		super(prevScreen, Component.literal("Direct Login"));
	}
	
	@Override
	protected String getCrackedButtonText()
	{
		return "Login into Cracked Alt";
	}
	
	@Override
	protected String getPremiumButtonIdleText()
	{
		return "Log into Premium Alt (Browser Login)";
	}
	
	@Override
	protected void onCrackedSubmit(String name)
	{
		LoginManager.changeCrackedName(name);
		minecraft.gui.setScreen(new TitleScreen());
	}
	
	@Override
	protected void onPremiumLoginSuccess(BrowserLoginManager.Session session)
	{
		BrowserLoginManager.apply(session);
		minecraft.gui.setScreen(new TitleScreen());
	}
}
