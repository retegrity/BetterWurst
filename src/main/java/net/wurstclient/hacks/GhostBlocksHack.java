/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.PacketInputListener;
import net.wurstclient.events.PacketOutputListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.CheckboxSetting;

@SearchTags({"ghost blocks", "client side blocks", "ClientSideEdit",
	"fake blocks"})
public final class GhostBlocksHack extends Hack
	implements PacketOutputListener, PacketInputListener
{
	private final CheckboxSetting infiniteBlocks =
		new CheckboxSetting("Infinite blocks",
			"Placing a block doesn't use it up, so you can place as many as you"
				+ " want.",
			true);
	
	private final CheckboxSetting freezeWorld = new CheckboxSetting(
		"Freeze world",
		"Also ignores block changes from the server, e.g. from other players,"
			+ " while GhostBlocks is enabled. They are applied once you"
			+ " disable it.",
		true);
	
	// block changes from the server that were held back, newest per position
	private final Map<BlockPos, BlockState> heldBackChanges =
		new ConcurrentHashMap<>();
	
	// what the ghost blocks have used up without "Infinite blocks", by
	// inventory slot
	private final Map<Integer, UsedStack> usedStacks =
		new ConcurrentHashMap<>();
	
	public GhostBlocksHack()
	{
		super("GhostBlocks");
		setCategory(Category.BLOCKS);
		addSetting(infiniteBlocks);
		addSetting(freezeWorld);
	}
	
	@Override
	protected void onEnable()
	{
		heldBackChanges.clear();
		usedStacks.clear();
		EVENTS.add(PacketOutputListener.class, this);
		EVENTS.add(PacketInputListener.class, this);
	}
	
	@Override
	protected void onDisable()
	{
		EVENTS.remove(PacketOutputListener.class, this);
		EVENTS.remove(PacketInputListener.class, this);
		
		ClientLevel level = MC.level;
		if(level != null)
		{
			// apply the server's block changes that were held back
			heldBackChanges.forEach((pos, state) -> level
				.setServerVerifiedBlockState(pos, state, 19));
			
			// Placing and breaking blocks is predicted by the client and only
			// undone once the server confirms it. Confirming everything at
			// once puts back the real block states of all ghost blocks.
			level.handleBlockChangedAck(Integer.MAX_VALUE);
			
			// the server doesn't know that these were used
			Inventory inventory = MC.player.getInventory();
			usedStacks.forEach((slot, used) -> {
				if(used.isUnchanged(inventory.getItem(slot)))
					inventory.setItem(slot, used.original);
			});
		}
		
		heldBackChanges.clear();
		usedStacks.clear();
	}
	
	public boolean shouldKeepPlacedItem()
	{
		return isEnabled() && infiniteBlocks.isChecked();
	}
	
	/**
	 * Called right before a placed block is taken from the stack, unless it's
	 * kept because of "Infinite blocks".
	 */
	public void onPlacedItemUsed(LocalPlayer player, ItemStack stack)
	{
		if(!isEnabled() || player.hasInfiniteMaterials())
			return;
		
		int slot = stack == player.getOffhandItem() ? Inventory.SLOT_OFFHAND
			: player.getInventory().getSelectedSlot();
		UsedStack used = usedStacks.get(slot);
		if(used == null || !used.isUnchanged(stack))
		{
			used = new UsedStack(stack.copy());
			usedStacks.put(slot, used);
		}
		
		used.count--;
	}
	
	@Override
	public void onSentPacket(PacketOutputEvent event)
	{
		Packet<?> packet = event.getPacket();
		
		// placing blocks (and any other right-click on a block)
		if(packet instanceof ServerboundUseItemOnPacket)
		{
			event.cancel();
			return;
		}
		
		// breaking blocks
		if(packet instanceof ServerboundPlayerActionPacket p
			&& isBreakingAction(p.getAction()))
			event.cancel();
	}
	
	private boolean isBreakingAction(
		ServerboundPlayerActionPacket.Action action)
	{
		return action == ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK
			|| action == ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK
			|| action == ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK;
	}
	
	@Override
	public void onReceivedPacket(PacketInputEvent event)
	{
		Packet<?> packet = event.getPacket();
		
		// sent when you join, die or change dimensions, which replaces the
		// world and the inventory
		if(packet instanceof ClientboundLoginPacket
			|| packet instanceof ClientboundRespawnPacket)
		{
			heldBackChanges.clear();
			usedStacks.clear();
			return;
		}
		
		// same for a chunk that gets sent again
		if(packet instanceof ClientboundLevelChunkWithLightPacket p)
		{
			heldBackChanges.keySet().removeIf(
				pos -> SectionPos.blockToSectionCoord(pos.getX()) == p.getX()
					&& SectionPos.blockToSectionCoord(pos.getZ()) == p.getZ());
			return;
		}
		
		if(!freezeWorld.isChecked())
			return;
		
		if(packet instanceof ClientboundBlockUpdatePacket p)
		{
			heldBackChanges.put(p.getPos(), p.getBlockState());
			event.cancel();
			return;
		}
		
		if(packet instanceof ClientboundSectionBlocksUpdatePacket p)
		{
			p.runUpdates(
				(pos, state) -> heldBackChanges.put(pos.immutable(), state));
			event.cancel();
		}
	}
	
	private static final class UsedStack
	{
		private final ItemStack original;
		private int count;
		
		private UsedStack(ItemStack original)
		{
			this.original = original;
			count = original.getCount();
		}
		
		/**
		 * Whether only ghost blocks have changed the stack. Otherwise, the
		 * server has already corrected it.
		 */
		private boolean isUnchanged(ItemStack stack)
		{
			if(count <= 0)
				return stack.isEmpty();
			
			return stack.getCount() == count
				&& ItemStack.isSameItemSameComponents(stack, original);
		}
	}
}
