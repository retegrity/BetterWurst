/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.altmanager.screens;

import java.net.URI;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.network.chat.CommonComponents;

/**
 * A trusted {@link ConfirmLinkScreen} whose "Copy to Clipboard" button only
 * copies the link, leaving the dialog open.
 *
 * <p>
 * The vanilla "Copy to Clipboard" button also fires the no-callback, which
 * would abort the pending browser login. This matters because on some Linux
 * setups the "Open in Browser" button does nothing, so copying the link and
 * pasting it into a browser by hand is the only way to sign in.
 */
final class LinkConfirmScreen extends ConfirmLinkScreen
{
	LinkConfirmScreen(BooleanConsumer callback, String url)
	{
		super(callback, URI.create(url), true);
	}
	
	@Override
	protected void addButtons(LinearLayout buttonLayout)
	{
		yesButton = buttonLayout.addChild(
			Button.builder(yesButtonComponent, b -> callback.accept(true))
				.width(100).build());
		
		buttonLayout.addChild(
			Button.builder(CommonComponents.GUI_COPY_TO_CLIPBOARD, b -> {
				// Copy only - don't fire the callback, so the login keeps
				// going.
				copyToClipboard();
			}).width(100).build());
		
		noButton = buttonLayout.addChild(
			Button.builder(noButtonComponent, b -> callback.accept(false))
				.width(100).build());
	}
}
