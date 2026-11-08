/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import java.util.ArrayDeque;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.entity.player.Player;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.PacketInputListener;
import net.wurstclient.hack.Hack;

/**
 * Your attack cooldown is counted in ticks, separately on your client and
 * on the server. When the server lags, it ticks slower than your client, so
 * your client is done with the cooldown before the server is, and hits that
 * look fully charged do less damage and knockback. TPS-Sync makes combat hacks
 * that wait for the cooldown wait until the server is done with it too.
 *
 * <p>
 * The server's TPS comes from the time packet, which the server sends every
 * 20 ticks and which contains the game time. Unlike Meteor (and KAMI Blue,
 * where Meteor got it from), this doesn't assume that every time packet
 * means 20 ticks, since the server also sends one whenever a clock changes
 * (like with /time set). Instead, it divides how much the game time went up
 * by how long that took, over the last few seconds. That also averages out
 * ping jitter, since a packet that arrives late makes the gap before it
 * longer, but the gap after it shorter by the same amount.
 *
 * <p>
 * The game time also goes up slower when the server has a lower tick rate
 * on purpose (/tick rate), but then your client ticks slower too, so this
 * compares against your client's tick rate instead of 20.
 *
 * <p>
 * Meteor's TPS sync also gets the cooldown backwards: it adds more partial
 * ticks to getAttackStrengthScale() when the TPS is low, so it attacks
 * slightly earlier instead of later.
 */
@SearchTags({"tps sync", "TPSSync", "TickSync", "tick sync", "LagCompensator",
	"lag compensator"})
public final class TpsSyncHack extends Hack implements PacketInputListener
{
	// how many seconds of time packets to average over
	private static final long WINDOW_NANOS = 5_000_000_000L;
	// how many seconds they have to span before the TPS is trusted
	private static final long MIN_SPAN_NANOS = 1_500_000_000L;
	
	// {arrival time in nanoseconds, game time}, written on the network thread
	private final ArrayDeque<long[]> samples = new ArrayDeque<>();
	
	public TpsSyncHack()
	{
		super("TPS-Sync");
		setCategory(Category.COMBAT);
	}
	
	@Override
	public String getRenderName()
	{
		double tps = getServerTPS();
		if(Double.isNaN(tps))
			return getName();
		
		return getName() + String.format(" [%.1f]", tps);
	}
	
	@Override
	protected void onEnable()
	{
		clearSamples();
		EVENTS.add(PacketInputListener.class, this);
	}
	
	@Override
	protected void onDisable()
	{
		EVENTS.remove(PacketInputListener.class, this);
	}
	
	@Override
	public void onReceivedPacket(PacketInputEvent event)
	{
		Packet<?> packet = event.getPacket();
		if(packet instanceof ClientboundLoginPacket)
			clearSamples();
		else if(packet instanceof ClientboundSetTimePacket time)
			addSample(System.nanoTime(), time.gameTime());
	}
	
	private synchronized void clearSamples()
	{
		samples.clear();
	}
	
	private synchronized void addSample(long nanos, long gameTime)
	{
		// game time went backwards, so probably a different server (like
		// switching servers on a BungeeCord network)
		if(!samples.isEmpty() && gameTime < samples.peekLast()[1])
			samples.clear();
		
		samples.addLast(new long[]{nanos, gameTime});
		while(samples.size() > 2
			&& nanos - samples.peekFirst()[0] > WINDOW_NANOS)
			samples.removeFirst();
	}
	
	/**
	 * The server's ticks per second over the last few seconds, or NaN if
	 * there aren't enough time packets yet.
	 */
	public synchronized double getServerTPS()
	{
		if(samples.size() < 2)
			return Double.NaN;
		
		long[] first = samples.peekFirst();
		long[] last = samples.peekLast();
		long nanos = last[0] - first[0];
		if(nanos < MIN_SPAN_NANOS)
			return Double.NaN;
		
		return (last[1] - first[1]) * 1e9 / nanos;
	}
	
	/**
	 * How fast the server ticks compared to your client, at most 1.
	 */
	private float getTickRatio()
	{
		ClientLevel level = MC.level;
		double serverTPS = getServerTPS();
		if(level == null || Double.isNaN(serverTPS))
			return 1;
			
		// while frozen with /tick freeze, the game time doesn't go up, but
		// players still tick on the server
		TickRateManager tickRate = level.tickRateManager();
		if(!tickRate.runsNormally())
			return 1;
		
		// never below 0.1, so a long lag spike can't block attacks forever
		double ratio = serverTPS / tickRate.tickrate();
		return (float)Math.max(0.1, Math.min(1, ratio));
	}
	
	/**
	 * Whether the given player's attack is fully charged, both on the client
	 * and (if TPS-Sync is enabled) on the server.
	 */
	public boolean isAttackCharged(Player player)
	{
		if(player.getAttackStrengthScale(0) < 1)
			return false;
		
		if(!isEnabled())
			return true;
		
		float ratio = getTickRatio();
		if(ratio >= 1)
			return true;
			
		// The server counts ticks * ratio of the client's ticks, and it
		// checks the cooldown half a tick ahead
		// (getAttackStrengthScale(0.5F) in Player.attack()). So the server is
		// done once ticks * ratio + 0.5 >= delay. That also means that a
		// server that only lags a little doesn't make you wait any longer.
		float delay = player.getCurrentItemAttackStrengthDelay();
		float neededTicks = (delay - 0.5F) / ratio;
		
		// getAttackStrengthScale(a) is (ticks + a) / delay, so this is
		// ticks >= neededTicks
		return player.getAttackStrengthScale(delay - neededTicks) >= 1;
	}
}
