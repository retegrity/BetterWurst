/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.altmanager.screens;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import net.minecraft.util.Util;
import net.wurstclient.WurstClient;
import net.wurstclient.altmanager.AltRenderer;
import net.wurstclient.altmanager.BrowserLoginManager;
import net.wurstclient.altmanager.LoginException;
import net.wurstclient.altmanager.NameGenerator;
import net.wurstclient.altmanager.SkinStealer;
import net.wurstclient.util.FileUtils;

/**
 * Base class for the two-tab alt screens ({@link AddAltScreen} and
 * {@link DirectLoginScreen}), and for {@link EditAltScreen}, which only has
 * the Cracked tab.
 *
 * <ul>
 * <li><b>Cracked</b> - a single name field (with a "Name for cracked alt"
 * label) plus the usual helpers.
 * <li><b>Premium</b> - a single button that signs in through the browser (see
 * {@link BrowserLoginManager}).
 * </ul>
 *
 * Subclasses decide the button texts and what happens on submit / successful
 * login.
 */
public abstract class AltLoginScreen extends Screen
{
	protected final Screen prevScreen;
	
	private final Path skinFolder =
		WurstClient.INSTANCE.getWurstFolder().resolve("skins");
	
	// Survives rebuildWidgets(), so the selected tab and the login state are
	// kept when the widgets are rebuilt.
	private boolean premiumTab;
	private volatile boolean loggingIn;
	private volatile boolean waitingForBrowser;
	// The login that's currently running. Results from an older login that
	// was cancelled (and might still be finishing a network request) are
	// ignored, so they can't mess with a new login.
	private volatile Thread loginThread;
	
	private Button crackedTabButton;
	private Button premiumTabButton;
	private EditBox nameBox;
	private Button crackedButton;
	private Button stealSkinButton;
	private Button premiumButton;
	
	protected String message = "";
	private int errorTimer;
	
	public AltLoginScreen(Screen prevScreen, Component title)
	{
		super(title);
		this.prevScreen = prevScreen;
	}
	
	/**
	 * @return the text on the Cracked tab's submit button.
	 */
	protected abstract String getCrackedButtonText();
	
	/**
	 * @return the text on the Premium tab's button while idle (not logging in).
	 */
	protected abstract String getPremiumButtonIdleText();
	
	/**
	 * Called when the user submits a non-empty cracked name.
	 */
	protected abstract void onCrackedSubmit(String name);
	
	/**
	 * Called on the render thread after a successful browser login.
	 */
	protected abstract void onPremiumLoginSuccess(
		BrowserLoginManager.Session session);
	
	/**
	 * @return whether to show the Cracked/Premium tabs. Without them, only
	 *         the Cracked tab is shown.
	 */
	protected boolean hasPremiumTab()
	{
		return true;
	}
	
	/**
	 * @return what the name field starts with.
	 */
	protected String getDefaultName()
	{
		return "";
	}
	
	@Override
	protected void init()
	{
		if(!hasPremiumTab())
		{
			premiumTab = false;
			initCrackedTab();
			addCancelButton();
			return;
		}
		
		addRenderableWidget(crackedTabButton = Button
			.builder(Component.literal("Cracked"), b -> switchToTab(false))
			.bounds(width / 2 - 100, 70, 99, 20).build());
		
		addRenderableWidget(premiumTabButton =
			Button.builder(Component.literal("Premium"), b -> switchToTab(true))
				.bounds(width / 2 + 1, 70, 99, 20).build());
		
		// The active tab's button is disabled so it reads as selected.
		crackedTabButton.active = premiumTab;
		premiumTabButton.active = !premiumTab;
		
		if(premiumTab)
			initPremiumTab();
		else
			initCrackedTab();
		
		addCancelButton();
	}
	
	private void addCancelButton()
	{
		addRenderableWidget(Button
			.builder(Component.literal("Cancel"), b -> onClose())
			.bounds(width / 2 - 100, height / 4 + 120 + 12, 200, 20).build());
	}
	
	private void initCrackedTab()
	{
		// The "Name for Cracked Alt" label is drawn above it in
		// extractRenderState(). Keeps what was typed when the widgets are
		// rebuilt (tab switch, resize).
		String name = nameBox != null ? nameBox.getValue() : getDefaultName();
		nameBox = new EditBox(font, width / 2 - 100, 112, 200, 20,
			Component.literal(""));
		nameBox.setMaxLength(48);
		nameBox.setValue(name);
		addWidget(nameBox);
		setFocused(nameBox);
		
		addRenderableWidget(crackedButton = Button
			.builder(Component.literal(getCrackedButtonText()),
				b -> pressCracked())
			.bounds(width / 2 - 100, height / 4 + 72 + 12, 200, 20).build());
		
		addRenderableWidget(Button
			.builder(Component.literal("Random Name"),
				b -> nameBox.setValue(NameGenerator.generateName()))
			.bounds(width / 2 - 100, height / 4 + 96 + 12, 200, 20).build());
		
		addRenderableWidget(stealSkinButton = Button
			.builder(Component.literal("Steal Skin"),
				b -> message = stealSkin(nameBox.getValue().trim()))
			.bounds(width - (width / 2 - 100) / 2 - 64, height - 32, 128, 20)
			.build());
		
		addRenderableWidget(Button
			.builder(Component.literal("Open Skin Folder"),
				b -> openSkinFolder())
			.bounds((width / 2 - 100) / 2 - 64, height - 32, 128, 20).build());
		
		// Set right away, so there's no one-tick flash of them looking
		// clickable (or not) before the first tick() runs.
		boolean hasName = !name.trim().isEmpty();
		crackedButton.active = hasName;
		stealSkinButton.active = hasName;
	}
	
	private void initPremiumTab()
	{
		// Pushed down to the same position as the cracked name field.
		addRenderableWidget(premiumButton = Button
			.builder(Component.literal(getPremiumButtonText()),
				b -> pressBrowserLogin())
			.bounds(width / 2 - 100, 112, 200, 20).build());
		
		premiumButton.active = !loggingIn;
	}
	
	private void switchToTab(boolean premium)
	{
		if(premiumTab == premium)
			return;
		
		premiumTab = premium;
		message = "";
		rebuildWidgets();
	}
	
	private String getPremiumButtonText()
	{
		if(!loggingIn)
			return getPremiumButtonIdleText();
		
		return waitingForBrowser ? "Waiting for login..." : "Loading...";
	}
	
	@Override
	public void tick()
	{
		if(crackedTabButton != null)
		{
			crackedTabButton.active = premiumTab;
			premiumTabButton.active = !premiumTab;
		}
		
		if(premiumTab)
		{
			premiumButton.setMessage(Component.literal(getPremiumButtonText()));
			premiumButton.active = !loggingIn;
			return;
		}
		
		boolean hasName = !nameBox.getValue().trim().isEmpty();
		crackedButton.active = hasName;
		stealSkinButton.active = hasName;
	}
	
	private void pressCracked()
	{
		String name = nameBox.getValue().trim();
		if(name.isEmpty())
			return;
		
		onCrackedSubmit(name);
	}
	
	private void pressBrowserLogin()
	{
		if(loggingIn)
			return;
		
		loggingIn = true;
		waitingForBrowser = false;
		message = "";
		
		Thread thread =
			new Thread(this::runBrowserLogin, "Wurst Browser Login");
		thread.setDaemon(true);
		loginThread = thread;
		thread.start();
	}
	
	private void runBrowserLogin()
	{
		Thread self = Thread.currentThread();
		try
		{
			BrowserLoginManager.Session session =
				BrowserLoginManager.deviceCodeLogin(deviceCode -> {
					if(loginThread != self)
						return;
					
					String url = deviceCode.getDirectVerificationUri();
					minecraft.execute(() -> {
						if(loginThread == self)
							showConfirmLink(url);
					});
				});
			
			minecraft.execute(() -> {
				if(loginThread == self)
					onLoginSuccess(session);
			});
			
		}catch(LoginException e)
		{
			minecraft.execute(() -> {
				if(loginThread == self)
					onLoginFailed(e);
			});
		}
	}
	
	private void showConfirmLink(String url)
	{
		minecraft.gui.setScreen(new LinkConfirmScreen(opened -> {
			if(opened)
			{
				Util.getPlatform().openUri(url);
				waitingForBrowser = true;
				minecraft.gui.setScreen(this);
				
			}else
			{
				cancelLogin();
				minecraft.gui.setScreen(this);
			}
		}, url));
	}
	
	private void onLoginSuccess(BrowserLoginManager.Session session)
	{
		loggingIn = false;
		waitingForBrowser = false;
		loginThread = null;
		
		onPremiumLoginSuccess(session);
	}
	
	private void onLoginFailed(LoginException e)
	{
		loggingIn = false;
		waitingForBrowser = false;
		loginThread = null;
		
		message = "§c" + e.getMessage();
		errorTimer = 8;
		
		// Make sure we're back on this screen (not a stale "Open link?" screen)
		// so the error is visible.
		minecraft.gui.setScreen(this);
	}
	
	private void cancelLogin()
	{
		Thread thread = loginThread;
		if(thread != null)
			thread.interrupt();
		
		loginThread = null;
		loggingIn = false;
		waitingForBrowser = false;
	}
	
	@Override
	public boolean keyPressed(KeyEvent context)
	{
		if(context.key() == GLFW.GLFW_KEY_ENTER && !premiumTab)
			pressCracked();
		
		return super.keyPressed(context);
	}
	
	@Override
	public boolean mouseClicked(MouseButtonEvent context, boolean doubleClick)
	{
		if(!premiumTab && nameBox != null)
		{
			nameBox.mouseClicked(context, doubleClick);
			if(nameBox.isFocused())
				message = "";
		}
		
		if(context.button() == GLFW.GLFW_MOUSE_BUTTON_4)
		{
			onClose();
			return true;
		}
		
		return super.mouseClicked(context, doubleClick);
	}
	
	@Override
	public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX,
		int mouseY, float partialTicks)
	{
		if(!premiumTab)
		{
			// Show the current account's skin by default, until a name is
			// typed.
			String typed = nameBox.getValue().trim();
			String skinName =
				typed.isEmpty() ? minecraft.getUser().getName() : typed;
			
			AltRenderer.drawAltBack(extractor, skinName,
				(width / 2 - 100) / 2 - 64, height / 2 - 128, 128, 256);
			AltRenderer.drawAltBody(extractor, skinName,
				width - (width / 2 - 100) / 2 - 64, height / 2 - 128, 128, 256);
			
			extractor.text(font, "Name for Cracked Alt", width / 2 - 100, 100,
				CommonColors.LIGHT_GRAY);
			
			nameBox.extractRenderState(extractor, mouseX, mouseY, partialTicks);
		}
		
		String[] lines = message.split("\n");
		for(int i = 0; i < lines.length; i++)
			extractor.centeredText(font, lines[i], width / 2, 142 + 10 * i,
				CommonColors.WHITE);
		
		if(errorTimer > 0)
		{
			int alpha = (int)(Math.min(1, errorTimer / 16F) * 255);
			int color = 0xFF0000 | alpha << 24;
			extractor.fill(0, 0, width, height, color);
			errorTimer--;
		}
		
		for(Renderable drawable : renderables)
			drawable.extractRenderState(extractor, mouseX, mouseY,
				partialTicks);
	}
	
	@Override
	public void onClose()
	{
		cancelLogin();
		minecraft.gui.setScreen(prevScreen);
	}
	
	private void openSkinFolder()
	{
		createSkinFolder();
		Util.getPlatform().openFile(skinFolder.toFile());
	}
	
	private void createSkinFolder()
	{
		try
		{
			Files.createDirectories(skinFolder);
			
		}catch(IOException e)
		{
			e.printStackTrace();
			message = "§4§lSkin folder could not be created.";
		}
	}
	
	private String stealSkin(String name)
	{
		if(name.isEmpty())
			return message;
		
		createSkinFolder();
		
		try
		{
			Path path = FileUtils.resolve(skinFolder, name + ".png");
			URL url = SkinStealer.getSkinUrl(name);
			
			try(InputStream in = url.openStream())
			{
				Files.copy(in, path, StandardCopyOption.REPLACE_EXISTING);
			}
			
			return "§a§lSaved skin as " + name + ".png";
			
		}catch(IOException e)
		{
			e.printStackTrace();
			return "§4§lSkin could not be saved.";
			
		}catch(NullPointerException e)
		{
			e.printStackTrace();
			return "§4§lPlayer does not exist.";
		}
	}
}
