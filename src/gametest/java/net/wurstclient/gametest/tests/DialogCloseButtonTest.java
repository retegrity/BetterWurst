/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.gametest.tests;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.wurstclient.gametest.SingleplayerTest;

public final class DialogCloseButtonTest extends SingleplayerTest
{
	public DialogCloseButtonTest(ClientGameTestContext context,
		TestSingleplayerContext spContext)
	{
		super(context, spContext);
	}
	
	@Override
	protected void runImpl()
	{
		logger.info("Testing the close button on server dialogs");
		
		// a dialog that can't be closed with Escape
		runCommand("dialog show @s {type:\"minecraft:notice\","
			+ "title:\"Security Verification\",can_close_with_escape:false,"
			+ "body:{type:\"minecraft:plain_message\","
			+ "contents:\"This dialog can't be closed with Escape.\"}}");
		context.waitForScreen(DialogScreen.class);
		context.waitTicks(2);
		context.takeScreenshot("dialog_close_button");
		
		double[] center = context.computeOnClient(mc -> {
			for(Object child : mc.gui.screen().children())
				if(child instanceof SpriteIconButton button
					&& button.getMessage().getString().equals("Close"))
					return getCenter(button);
			return null;
		});
		if(center == null)
			throw new RuntimeException("The dialog has no close button");
		
		context.runOnClient(
			mc -> mc.gui.screen().mouseClicked(new MouseButtonEvent(center[0],
				center[1], new MouseButtonInfo(0, 0)), false));
		waitFor(mc -> mc.gui.screen() == null,
			"The close button didn't close the dialog");
	}
	
	private static double[] getCenter(AbstractWidget widget)
	{
		return new double[]{widget.getX() + widget.getWidth() / 2.0,
			widget.getY() + widget.getHeight() / 2.0};
	}
}
