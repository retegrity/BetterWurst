/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.phys.AABB;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.PacketOutputListener;
import net.wurstclient.events.PlayerAttacksEntityListener;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.filters.FilterCreativeSetting;
import net.wurstclient.util.EntityUtils;
import net.wurstclient.util.PacketUtils;
import net.wurstclient.util.text.WText;

@SearchTags({"mace dmg", "MaceDamage", "mace damage"})
public final class MaceDmgHack extends Hack
	implements PlayerAttacksEntityListener, UpdateListener, PacketOutputListener
{
	// The server accepts a single move packet only if its squared distance
	// from the tick-start position is at most 100 * packetCount, and
	// packetCount is capped at 5 (a 6th move packet in a tick drops the
	// budget back to 1). So 4 filler packets + 1 real packet is the most
	// head room we can get, and sqrt(500) is the largest fall we can fake.
	// See ServerGamePacketListenerImpl.handleMovePlayer().
	private static final double MAX_FALL_OFFSET = Math.sqrt(500);
	
	// How many ticks to keep the onGround flag masked after a spoof. This
	// covers the spoof tick's own end-of-tick movement packet and leaves a
	// safe margin for event ordering before we reset the fall distance.
	private static final int MASK_TICKS = 2;
	
	// A small upward move makes the server forget the faked fall distance
	// (handleMovePlayer calls resetFallDistance() on any upward movement),
	// which lets us stop masking without waiting for a smash to land.
	private static final double RESET_OFFSET = 0.0625;
	
	private LocalPlayer debtPlayer;
	private int maskTicks;
	
	private final FilterCreativeSetting filterCreative =
		new FilterCreativeSetting(WText.translated(
			"description.wurst.setting.macedmg.filter_creative"), true);
	
	public MaceDmgHack()
	{
		super("MaceDMG");
		setCategory(Category.COMBAT);
		addSetting(filterCreative);
	}
	
	@Override
	protected void onEnable()
	{
		EVENTS.add(PlayerAttacksEntityListener.class, this);
		EVENTS.add(UpdateListener.class, this);
		EVENTS.add(PacketOutputListener.class, this);
	}
	
	@Override
	protected void onDisable()
	{
		// Clear the faked fall distance before unhooking, so turning the hack
		// off never leaves the player with pending fall damage.
		resolveFallDebt();
		EVENTS.remove(PlayerAttacksEntityListener.class, this);
		EVENTS.remove(UpdateListener.class, this);
		EVENTS.remove(PacketOutputListener.class, this);
	}
	
	@Override
	public void onPlayerAttacksEntity(Entity target)
	{
		if(MC.player == null || MC.player.connection == null)
			return;
		
		if(!MC.player.getMainHandItem().is(Items.MACE)
			|| MC.player.isFallFlying())
			return;
		
		if(!EntityUtils.IS_ATTACKABLE_MELEE.test(target)
			|| !filterCreative.test(target))
			return;
		
		double fakeFallDistance = findFakeFallDistance();
		if(fakeFallDistance <= 1.5)
			return;
			
		// already falling far enough, so faking a fall would only make the
		// smash weaker
		if(MaceItem.canSmashAttack(MC.player)
			&& MC.player.fallDistance > fakeFallDistance)
			return;
			
		// Fake a fall so the following attack packet lands as a mace smash.
		// The 4 filler packets raise the server's per-tick movement budget
		// enough to accept the jump; the final packet drops us back down,
		// leaving the server with the fall distance the smash reads.
		for(int i = 0; i < 4; i++)
			sendFakeY(0);
		sendFakeY(fakeFallDistance);
		sendFakeY(0);
		
		// The server now believes we have up to ~22 blocks of pending fall. If
		// the
		// smash lands, postHurtEnemy() clears that server-side; but on a miss,
		// out-of-range hit or rejected smash it stays, and the next
		// onGround=true packet would apply it as real fall damage. Arm the
		// guard to prevent that until we reset the fall distance ourselves.
		debtPlayer = MC.player;
		maskTicks = MASK_TICKS;
	}
	
	@Override
	public void onUpdate()
	{
		if(!hasFallDebt())
		{
			maskTicks = 0;
			debtPlayer = null;
			return;
		}
		
		if(--maskTicks <= 0)
			resolveFallDebt();
	}
	
	@Override
	public void onSentPacket(PacketOutputEvent event)
	{
		if(!hasFallDebt())
			return;
		if(!(event.getPacket() instanceof ServerboundMovePlayerPacket move)
			|| !move.isOnGround())
			return;
			
		// Mask the grounded flag while the faked fall distance is unresolved.
		// Fall damage for a player is only applied on the server via
		// doCheckFallDamage(..., packet.isOnGround()) (the physics path is
		// skipped because the player is client-authoritative), so forcing
		// onGround=false keeps the server from ever cashing in the fake fall.
		event.setPacket(PacketUtils.modifyOnGround(move, false));
	}
	
	/**
	 * The highest fake fall that fits above you without hitting anything, so
	 * that the server doesn't reject the move (like in caves).
	 */
	private double findFakeFallDistance()
	{
		AABB playerBox = MC.player.getBoundingBox();
		if(!MC.level.noBlockCollision(MC.player, playerBox)
			|| !MC.level.noEntityCollision(MC.player, playerBox))
			return 0;
		
		for(double distance = MAX_FALL_OFFSET; distance > 1.5; distance -= 0.25)
		{
			AABB box = playerBox.move(0, distance, 0);
			
			if(!BlockPos.betweenClosedStream(box.deflate(1e-7))
				.allMatch(pos -> MC.level.isOutsideBuildHeight(pos)
					|| MC.level.isLoaded(pos)))
				continue;
			
			if(MC.level.noBlockCollision(MC.player, box)
				&& MC.level.noEntityCollision(MC.player, box))
				return distance;
		}
		
		return 0;
	}
	
	private boolean hasFallDebt()
	{
		// A respawn or dimension change swaps the player instance and resets
		// the server's fall distance, so the debt no longer applies.
		return maskTicks > 0 && MC.player != null && MC.player == debtPlayer;
	}
	
	private void resolveFallDebt()
	{
		if(MC.player != null && MC.player.connection != null
			&& MC.player == debtPlayer)
		{
			// A small upward move resets the faked fall distance server-side,
			// so the next real onGround=true packet is harmless.
			sendFakeY(RESET_OFFSET);
			sendFakeY(0);
		}
		
		maskTicks = 0;
		debtPlayer = null;
	}
	
	private void sendFakeY(double offset)
	{
		MC.player.connection
			.send(new Pos(MC.player.getX(), MC.player.getY() + offset,
				MC.player.getZ(), false, MC.player.horizontalCollision));
	}
}
