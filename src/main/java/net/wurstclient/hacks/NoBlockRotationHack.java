/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.hack.Hack;

/**
 * Blocks like grass, dirt, sand and stone have several variants of their
 * model in their blockstate file, usually rotated or mirrored, and each
 * position picks one at random. This makes them always pick the first one
 * (see WeightedListMixin).
 */
@SearchTags({"no block rotation", "NoTextureRotations", "no texture rotations",
	"NoRandomTextures", "no random textures", "NoRandomRotations",
	"no random rotations", "texture rotation", "natural textures"})
public final class NoBlockRotationHack extends Hack
{
	public NoBlockRotationHack()
	{
		super("NoBlockRotation");
		setCategory(Category.RENDER);
	}
	
	@Override
	protected void onEnable()
	{
		MC.levelExtractor.allChanged();
	}
	
	@Override
	protected void onDisable()
	{
		MC.levelExtractor.allChanged();
	}
}
