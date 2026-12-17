/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import net.wurstclient.DontBlock;
import net.wurstclient.SearchTags;
import net.wurstclient.hack.DontSaveState;
import net.wurstclient.hack.Hack;
import net.wurstclient.navigator.NavigatorMainScreen;
import net.wurstclient.settings.CheckboxSetting;

@DontSaveState
@DontBlock
@SearchTags({"ClickGUI", "click gui", "SearchGUI", "search gui", "HackMenu",
	"hack menu"})
public final class NavigatorHack extends Hack
{
	private final CheckboxSetting noArrows = new CheckboxSetting("No arrows",
		"Removes the arrows from the features in the Navigator.\n\n"
			+ "Shift-click or middle-click a feature to open its settings, or"
			+ " right-click it if \"Right-click to open settings\" is on.",
		false);
	
	private final CheckboxSetting centeredNames =
		new CheckboxSetting("Centered hack names",
			"Centers the feature names in the Navigator.", false);
	
	private final CheckboxSetting rightClickSettings =
		new CheckboxSetting("Right-click to open settings",
			"Opens the settings of a feature when you right-click it.", true);
	
	public NavigatorHack()
	{
		super("Navigator");
		addSetting(noArrows);
		addSetting(centeredNames);
		addSetting(rightClickSettings);
	}
	
	public boolean hasArrows()
	{
		return !noArrows.isChecked();
	}
	
	public boolean hasCenteredNames()
	{
		return centeredNames.isChecked();
	}
	
	public boolean isRightClickSettings()
	{
		return rightClickSettings.isChecked();
	}
	
	@Override
	protected void onEnable()
	{
		if(!(MC.gui.screen() instanceof NavigatorMainScreen))
			MC.gui.setScreen(new NavigatorMainScreen());
		
		setEnabled(false);
	}
}
