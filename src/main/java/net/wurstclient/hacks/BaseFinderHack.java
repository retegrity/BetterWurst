/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;

import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.WurstRenderLayers;
import net.wurstclient.events.RenderListener;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.BlockListSetting;
import net.wurstclient.settings.ColorSetting;
import net.wurstclient.util.BlockUtils;
import net.wurstclient.util.BlockVertexCompiler;
import net.wurstclient.util.ChatUtils;
import net.wurstclient.util.EasyVertexBuffer;
import net.wurstclient.util.RegionPos;
import net.wurstclient.util.RenderUtils;

@SearchTags({"base finder", "factions"})
public final class BaseFinderHack extends Hack
	implements UpdateListener, RenderListener
{
	private final BlockListSetting naturalBlocks = new BlockListSetting(
		"Natural Blocks",
		"These blocks will be considered part of natural generation.\n\n"
			+ "They will NOT be highlighted as player bases.",
		// Unknown names are ignored, so blocks from newer versions are fine
		"minecraft:acacia_leaves", "minecraft:acacia_log", "minecraft:air",
		"minecraft:allium", "minecraft:amethyst_block",
		"minecraft:amethyst_cluster", "minecraft:ancient_debris",
		"minecraft:andesite", "minecraft:azalea", "minecraft:azalea_leaves",
		"minecraft:azure_bluet", "minecraft:bamboo", "minecraft:basalt",
		"minecraft:bedrock", "minecraft:bee_nest", "minecraft:big_dripleaf",
		"minecraft:big_dripleaf_stem", "minecraft:birch_leaves",
		"minecraft:birch_log", "minecraft:blackstone", "minecraft:blue_ice",
		"minecraft:blue_orchid", "minecraft:bone_block",
		"minecraft:brain_coral", "minecraft:brain_coral_block",
		"minecraft:brain_coral_fan", "minecraft:brain_coral_wall_fan",
		"minecraft:brittle_ice", "minecraft:brown_mushroom",
		"minecraft:brown_mushroom_block", "minecraft:brown_terracotta",
		"minecraft:bubble_column", "minecraft:bubble_coral",
		"minecraft:bubble_coral_block", "minecraft:bubble_coral_fan",
		"minecraft:bubble_coral_wall_fan", "minecraft:budding_amethyst",
		"minecraft:bush", "minecraft:cactus", "minecraft:cactus_flower",
		"minecraft:calcite", "minecraft:cave_air", "minecraft:cave_vines",
		"minecraft:cave_vines_plant", "minecraft:cherry_leaves",
		"minecraft:cherry_log", "minecraft:chorus_flower",
		"minecraft:chorus_plant", "minecraft:cinnabar", "minecraft:clay",
		"minecraft:closed_eyeblossom", "minecraft:coal_ore",
		"minecraft:coarse_dirt", "minecraft:cobweb", "minecraft:cocoa",
		"minecraft:copper_ore", "minecraft:cornflower",
		"minecraft:creaking_heart", "minecraft:crimson_fungus",
		"minecraft:crimson_nylium", "minecraft:crimson_roots",
		"minecraft:crimson_stem", "minecraft:dandelion",
		"minecraft:dark_oak_leaves", "minecraft:dark_oak_log",
		"minecraft:dead_bush", "minecraft:deepslate",
		"minecraft:deepslate_coal_ore", "minecraft:deepslate_copper_ore",
		"minecraft:deepslate_diamond_ore", "minecraft:deepslate_emerald_ore",
		"minecraft:deepslate_gold_ore", "minecraft:deepslate_iron_ore",
		"minecraft:deepslate_lapis_ore", "minecraft:deepslate_redstone_ore",
		"minecraft:diamond_ore", "minecraft:diorite", "minecraft:dirt",
		"minecraft:dripstone_block", "minecraft:emerald_ore",
		"minecraft:end_stone", "minecraft:fern", "minecraft:fire",
		"minecraft:fire_coral", "minecraft:fire_coral_block",
		"minecraft:fire_coral_fan", "minecraft:fire_coral_wall_fan",
		"minecraft:firefly_bush", "minecraft:flowering_azalea",
		"minecraft:flowering_azalea_leaves", "minecraft:frogspawn",
		"minecraft:glow_lichen", "minecraft:glowstone", "minecraft:gold_ore",
		"minecraft:granite", "minecraft:grass_block", "minecraft:gravel",
		"minecraft:hanging_roots", "minecraft:horn_coral",
		"minecraft:horn_coral_block", "minecraft:horn_coral_fan",
		"minecraft:horn_coral_wall_fan", "minecraft:ice",
		"minecraft:ice_crystal", "minecraft:icicle",
		"minecraft:infested_deepslate", "minecraft:infested_stone",
		"minecraft:iron_ore", "minecraft:jungle_leaves", "minecraft:jungle_log",
		"minecraft:kelp", "minecraft:kelp_plant", "minecraft:lapis_ore",
		"minecraft:large_amethyst_bud", "minecraft:large_fern",
		"minecraft:lava", "minecraft:leaf_litter",
		"minecraft:light_gray_terracotta", "minecraft:lilac",
		"minecraft:lily_of_the_valley", "minecraft:lily_pad",
		"minecraft:magma_block", "minecraft:mangrove_leaves",
		"minecraft:mangrove_log", "minecraft:mangrove_propagule",
		"minecraft:mangrove_roots", "minecraft:medium_amethyst_bud",
		"minecraft:melon", "minecraft:moss_block", "minecraft:moss_carpet",
		"minecraft:mossy_cobblestone", "minecraft:mud",
		"minecraft:muddy_mangrove_roots", "minecraft:mushroom_stem",
		"minecraft:mycelium", "minecraft:nether_gold_ore",
		"minecraft:nether_quartz_ore", "minecraft:nether_sprouts",
		"minecraft:nether_wart_block", "minecraft:netherrack",
		"minecraft:oak_leaves", "minecraft:oak_log", "minecraft:obsidian",
		"minecraft:open_eyeblossom", "minecraft:orange_poplar_leaves",
		"minecraft:orange_terracotta", "minecraft:orange_tulip",
		"minecraft:oxeye_daisy", "minecraft:packed_ice",
		"minecraft:pale_hanging_moss", "minecraft:pale_moss_block",
		"minecraft:pale_moss_carpet", "minecraft:pale_oak_leaves",
		"minecraft:pale_oak_log", "minecraft:peony", "minecraft:pink_petals",
		"minecraft:pink_tulip", "minecraft:podzol",
		"minecraft:pointed_dripstone", "minecraft:poplar_log",
		"minecraft:poppy", "minecraft:potent_sulfur", "minecraft:powder_snow",
		"minecraft:pumpkin", "minecraft:raw_copper_block",
		"minecraft:raw_iron_block", "minecraft:red_mushroom",
		"minecraft:red_mushroom_block", "minecraft:red_poplar_leaves",
		"minecraft:red_sand", "minecraft:red_sandstone", "minecraft:red_shrub",
		"minecraft:red_terracotta", "minecraft:red_tulip",
		"minecraft:redstone_ore", "minecraft:resin_clump",
		"minecraft:rooted_dirt", "minecraft:rose_bush", "minecraft:sand",
		"minecraft:sandstone", "minecraft:sculk", "minecraft:sculk_catalyst",
		"minecraft:sculk_sensor", "minecraft:sculk_shrieker",
		"minecraft:sculk_vein", "minecraft:sea_pickle", "minecraft:seagrass",
		"minecraft:shelf_mushroom", "minecraft:short_dry_grass",
		"minecraft:short_grass", "minecraft:shroomlight",
		"minecraft:small_amethyst_bud", "minecraft:small_dripleaf",
		"minecraft:smooth_basalt", "minecraft:snow", "minecraft:snow_block",
		"minecraft:soul_fire", "minecraft:soul_sand", "minecraft:soul_soil",
		"minecraft:spawner", "minecraft:spore_blossom",
		"minecraft:spruce_leaves", "minecraft:spruce_log", "minecraft:stone",
		"minecraft:sugar_cane", "minecraft:sulfur", "minecraft:sulfur_spike",
		"minecraft:sunflower", "minecraft:suspicious_sand",
		"minecraft:sweet_berry_bush", "minecraft:tall_dry_grass",
		"minecraft:tall_grass", "minecraft:tall_seagrass",
		"minecraft:terracotta", "minecraft:tube_coral",
		"minecraft:tube_coral_block", "minecraft:tube_coral_fan",
		"minecraft:tube_coral_wall_fan", "minecraft:tuff",
		"minecraft:twisting_vines", "minecraft:twisting_vines_plant",
		"minecraft:vine", "minecraft:warped_fungus", "minecraft:warped_nylium",
		"minecraft:warped_roots", "minecraft:warped_stem",
		"minecraft:warped_wart_block", "minecraft:water",
		"minecraft:weeping_vines", "minecraft:weeping_vines_plant",
		"minecraft:white_terracotta", "minecraft:white_tulip",
		"minecraft:wildflowers", "minecraft:yellow_poplar_leaves",
		"minecraft:yellow_terracotta");
	
	private final ColorSetting color = new ColorSetting("Color",
		"Man-made blocks will be highlighted in this color.", Color.RED);
	
	private ArrayList<String> blockNames;
	
	private final HashSet<BlockPos> matchingBlocks = new HashSet<>();
	private ArrayList<int[]> vertices = new ArrayList<>();
	private EasyVertexBuffer vertexBuffer;
	
	private int messageTimer = 0;
	private int counter;
	
	private RegionPos lastRegion;
	
	public BaseFinderHack()
	{
		super("BaseFinder");
		setCategory(Category.RENDER);
		addSetting(naturalBlocks);
		addSetting(color);
	}
	
	@Override
	public String getRenderName()
	{
		String name = getName() + " [";
		
		// counter
		if(counter >= 10000)
			name += "10000+ blocks";
		else if(counter == 1)
			name += "1 block";
		else if(counter == 0)
			name += "nothing";
		else
			name += counter + " blocks";
		
		name += " found]";
		return name;
	}
	
	@Override
	protected void onEnable()
	{
		// reset timer
		messageTimer = 0;
		blockNames = new ArrayList<>(naturalBlocks.getBlockNames());
		
		EVENTS.add(UpdateListener.class, this);
		EVENTS.add(RenderListener.class, this);
	}
	
	@Override
	protected void onDisable()
	{
		EVENTS.remove(UpdateListener.class, this);
		EVENTS.remove(RenderListener.class, this);
		matchingBlocks.clear();
		vertices.clear();
		
		if(vertexBuffer != null)
			vertexBuffer.close();
		vertexBuffer = null;
		lastRegion = null;
	}
	
	@Override
	public void onRender(PoseStack matrixStack, float partialTicks)
	{
		RegionPos region = RenderUtils.getCameraRegion();
		if(!region.equals(lastRegion))
			onUpdate();
		
		if(vertexBuffer == null)
			return;
		
		matrixStack.pushPose();
		RenderUtils.applyRegionalRenderOffset(matrixStack, region);
		
		vertexBuffer.draw(matrixStack, WurstRenderLayers.ESP_QUADS,
			color.getColorF(), 0.25F);
		
		matrixStack.popPose();
	}
	
	@Override
	public void onUpdate()
	{
		int modulo = MC.player.tickCount % 64;
		RegionPos region = RenderUtils.getCameraRegion();
		
		if(modulo == 0 || !region.equals(lastRegion))
		{
			if(vertexBuffer != null)
				vertexBuffer.close();
			
			vertexBuffer =
				EasyVertexBuffer.createAndUpload(PrimitiveTopology.QUADS,
					DefaultVertexFormat.POSITION_COLOR, buffer -> {
						for(int[] vertex : vertices)
							buffer
								.addVertex(vertex[0] - region.x(), vertex[1],
									vertex[2] - region.z())
								.setColor(0xFFFFFFFF);
					});
			
			lastRegion = region;
		}
		
		// reset matching blocks
		if(modulo == 0)
			matchingBlocks.clear();
		
		// rounded up, so that no layers are left out
		int stepSize = Mth.positiveCeilDiv(MC.level.getHeight(), 64);
		int startY = MC.level.getMaxY() - modulo * stepSize;
		int endY = Math.max(startY - stepSize, MC.level.getMinY() - 1);
		
		BlockPos playerPos =
			BlockPos.containing(MC.player.getX(), 0, MC.player.getZ());
		
		// search matching blocks
		loop: for(int y = startY; y > endY; y--)
			for(int x = 64; x > -64; x--)
				for(int z = 64; z > -64; z--)
				{
					if(matchingBlocks.size() >= 10000)
						break loop;
					
					BlockPos pos = new BlockPos(playerPos.getX() + x, y,
						playerPos.getZ() + z);
					
					if(Collections.binarySearch(blockNames,
						BlockUtils.getName(pos)) >= 0)
						continue;
					
					matchingBlocks.add(pos);
				}
			
		if(modulo != 63)
			return;
		
		// update timer
		if(matchingBlocks.size() < 10000)
			messageTimer--;
		else
		{
			// show message
			if(messageTimer <= 0)
			{
				ChatUtils
					.warning("BaseFinder found \u00a7lA LOT\u00a7r of blocks.");
				ChatUtils.message(
					"To prevent lag, it will only show the first 10000 blocks.");
			}
			
			// reset timer
			messageTimer = 3;
		}
		
		// update counter
		counter = matchingBlocks.size();
		
		// calculate vertices
		vertices = BlockVertexCompiler.compile(matchingBlocks);
	}
}
