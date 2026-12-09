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
import net.wurstclient.altmanager.Alt;
import net.wurstclient.altmanager.AltManager;
import net.wurstclient.altmanager.BrowserLoginManager;

/**
 * The "Edit Alt" screen for cracked alts. Looks like the Cracked tab of
 * {@link AddAltScreen}, without the tabs. Premium alts can't be edited, since
 * they have no name or password to change.
 */
public final class EditAltScreen extends AltLoginScreen
{
	private final AltManager altManager;
	private final Alt editedAlt;
	
	public EditAltScreen(Screen prevScreen, AltManager altManager,
		Alt editedAlt)
	{
		super(prevScreen, Component.literal("Edit Alt"));
		this.altManager = altManager;
		this.editedAlt = editedAlt;
	}
	
	@Override
	protected boolean hasPremiumTab()
	{
		return false;
	}
	
	@Override
	protected String getDefaultName()
	{
		return editedAlt.getName();
	}
	
	@Override
	protected String getCrackedButtonText()
	{
		return "Save";
	}
	
	@Override
	protected void onCrackedSubmit(String name)
	{
		altManager.edit(editedAlt, name);
		minecraft.gui.setScreen(prevScreen);
	}
	
	// no Premium tab
	
	@Override
	protected String getPremiumButtonIdleText()
	{
		return "";
	}
	
	@Override
	protected void onPremiumLoginSuccess(BrowserLoginManager.Session session)
	{}
}
