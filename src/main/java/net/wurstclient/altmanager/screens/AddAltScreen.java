/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.altmanager.screens;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.wurstclient.altmanager.AltManager;
import net.wurstclient.altmanager.BrowserLoginManager;
import net.wurstclient.altmanager.CrackedAlt;
import net.wurstclient.altmanager.MicrosoftAlt;

/**
 * The "New Alt" screen. Adds the entered account to the alt manager, then
 * returns to the previous screen. See {@link AltLoginScreen} for the layout.
 */
public final class AddAltScreen extends AltLoginScreen
{
	private final AltManager altManager;
	
	public AddAltScreen(Screen prevScreen, AltManager altManager)
	{
		super(prevScreen, Component.literal("New Alt"));
		this.altManager = altManager;
	}
	
	@Override
	protected String getCrackedButtonText()
	{
		return "Add Cracked Alt";
	}
	
	@Override
	protected String getPremiumButtonIdleText()
	{
		return "Add Premium Alt (Browser Login)";
	}
	
	@Override
	protected void onCrackedSubmit(String name)
	{
		altManager.add(new CrackedAlt(name));
		minecraft.gui.setScreen(prevScreen);
	}
	
	@Override
	protected void onPremiumLoginSuccess(BrowserLoginManager.Session session)
	{
		altManager.add(new MicrosoftAlt(session.uuid(), session.name(),
			session.authManagerJson(), false));
		minecraft.gui.setScreen(prevScreen);
	}
}
