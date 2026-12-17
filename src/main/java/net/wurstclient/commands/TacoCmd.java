/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.commands;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.wurstclient.Category;
import net.wurstclient.command.CmdException;
import net.wurstclient.command.CmdSyntaxError;
import net.wurstclient.command.Command;
import net.wurstclient.events.GUIRenderListener;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.util.ChatUtils;
import net.wurstclient.util.RenderUtils;

public final class TacoCmd extends Command
	implements GUIRenderListener, UpdateListener
{
	private final Identifier[] tacos =
		{Identifier.fromNamespaceAndPath("betterwurst", "dancingtaco1.png"),
			Identifier.fromNamespaceAndPath("betterwurst", "dancingtaco2.png"),
			Identifier.fromNamespaceAndPath("betterwurst", "dancingtaco3.png"),
			Identifier.fromNamespaceAndPath("betterwurst", "dancingtaco4.png")};
	
	/**
	 * The Yuri picture isn't bundled, since it's Team Salvato's art. Users
	 * put their own copy in the BetterWurst folder, e.g. the poem game
	 * sticker from their DDLC installation.
	 */
	private static final String YURI_FILE = "yuri.png";
	private static final Identifier YURI_ID =
		Identifier.fromNamespaceAndPath("betterwurst", "dynamic/taco_yuri");
	private static final int YURI_HEIGHT = 32;
	
	private boolean enabled;
	private boolean yuri;
	private int ticks = 0;
	
	private NativeImage yuriImage;
	private int yuriWidth;
	private int yuriTextureScale = -1;
	
	public TacoCmd()
	{
		super("taco",
			"Spawns a dancing taco on your hotbar.\n"
				+ "\"I love that little guy. So cute!\" -WiZARD\n\n"
				+ "Shows Yuri instead with .taco yuri, using yuri.png from the"
				+ " BetterWurst folder.",
			".taco", ".taco yuri");
		setCategory(Category.FUN);
	}
	
	@Override
	public void call(String[] args) throws CmdException
	{
		boolean yuriArg = args.length == 1 && args[0].equalsIgnoreCase("yuri");
		if(args.length != 0 && !yuriArg)
			throw new CmdSyntaxError("Tacos don't need arguments!");
		
		// same mode again turns it off, the other mode switches to it
		if(enabled && yuri == yuriArg)
		{
			disable();
			return;
		}
		
		if(yuriArg && !loadYuri())
			return;
		
		yuri = yuriArg;
		if(!enabled)
		{
			enabled = true;
			EVENTS.add(GUIRenderListener.class, this);
			EVENTS.add(UpdateListener.class, this);
		}
	}
	
	private void disable()
	{
		enabled = false;
		EVENTS.remove(GUIRenderListener.class, this);
		EVENTS.remove(UpdateListener.class, this);
		unloadYuri();
	}
	
	private boolean loadYuri()
	{
		Path file = WURST.getWurstFolder().resolve(YURI_FILE);
		if(!Files.isRegularFile(file))
		{
			ChatUtils.error("Put a picture of Yuri at " + file);
			return false;
		}
		
		NativeImage image;
		try(InputStream in = Files.newInputStream(file))
		{
			image = NativeImage.read(in);
			
		}catch(IOException | RuntimeException e)
		{
			ChatUtils
				.error("Couldn't load " + YURI_FILE + ": " + e.getMessage());
			return false;
		}
		
		unloadYuri();
		yuriImage = image;
		yuriWidth = Math.max(1, Math
			.round(YURI_HEIGHT * (float)image.getWidth() / image.getHeight()));
		return true;
	}
	
	private void unloadYuri()
	{
		if(yuriTextureScale != -1)
			MC.getTextureManager().release(YURI_ID);
		yuriTextureScale = -1;
		
		if(yuriImage != null)
			yuriImage.close();
		yuriImage = null;
	}
	
	/**
	 * Scales the picture to the exact on-screen pixel size. Letting the GUI
	 * shrink a big picture would make it look jagged, since GUI textures
	 * don't get smoothed.
	 */
	private void updateYuriTexture()
	{
		int scale = Math.max(1, MC.getWindow().getGuiScale());
		if(scale == yuriTextureScale)
			return;
		
		try(NativeImage resized =
			new NativeImage(yuriWidth * scale, YURI_HEIGHT * scale, false))
		{
			yuriImage.resizeSubRectTo(0, 0, yuriImage.getWidth(),
				yuriImage.getHeight(), resized);
			
			TextureManager textures = MC.getTextureManager();
			textures.release(YURI_ID);
			textures.registerProvider(YURI_ID, new ExternalTextureProvider(
				TextureResources.from2dImage(YURI_ID::toString, resized)));
		}
		yuriTextureScale = scale;
	}
	
	@Override
	public String getPrimaryAction()
	{
		return "Be a BOSS!";
	}
	
	@Override
	public void doPrimaryAction()
	{
		WURST.getCmdProcessor().process("taco");
	}
	
	@Override
	public void onUpdate()
	{
		if(ticks >= 31)
			ticks = 0;
		else
			ticks++;
	}
	
	@Override
	public void onRenderGUI(GuiGraphicsExtractor extractor, float partialTicks)
	{
		// both stand right of the hotbar's middle
		int centerX = extractor.guiWidth() / 2 + 76;
		int bottom = extractor.guiHeight() - 19;
		
		if(yuri)
		{
			updateYuriTexture();
			int w = yuriWidth;
			int h = YURI_HEIGHT;
			extractor.blit(GuiPipeline.TEXTURED, YURI_ID, centerX - w / 2,
				bottom - h, 0, 0, w, h, w, h);
			return;
		}
		
		int color = WURST.getHax().rainbowUiHack.isEnabled()
			? RenderUtils.toIntColor(WURST.getGui().getAcColor(), 1)
			: 0xFFFFFFFF;
		
		int w = 64;
		int h = 32;
		extractor.blit(GuiPipeline.TEXTURED, tacos[ticks / 8], centerX - w / 2,
			bottom - h, 0, 0, w, h, w, h, color);
	}
}
