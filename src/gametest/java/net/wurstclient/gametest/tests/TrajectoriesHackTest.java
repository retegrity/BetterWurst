/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.gametest.tests;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.StreamSupport;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.throwableitemprojectile.IceBall;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.wurstclient.WurstClient;
import net.wurstclient.gametest.SingleplayerTest;
import net.wurstclient.hacks.TrajectoriesHack;

/**
 * Throws and shoots projectiles for real and checks that every position the
 * server gives them lies on the path that Trajectories predicted, give or
 * take the small random spread that the server adds to every shot.
 */
public final class TrajectoriesHackTest extends SingleplayerTest
{
	// up to about 1 degree of random spread, plus a little margin
	private static final double TOLERANCE_PER_BLOCK = 0.03;
	private static final double TOLERANCE = 0.1;
	
	public TrajectoriesHackTest(ClientGameTestContext context,
		TestSingleplayerContext spContext)
	{
		super(context, spContext);
	}
	
	@Override
	protected void runImpl()
	{
		logger.info("Testing Trajectories hack");
		runCommand("fill 99 -51 99 101 -51 101 stone");
		
		checkShot("snowball", "snowball", Items.SNOWBALL, Snowball.class,
			false);
		checkShot("ice ball", "ice_ball", Items.ICE_BALL, IceBall.class, false);
		checkShot("splash potion",
			"splash_potion[potion_contents={potion:\"minecraft:water\"}]",
			Items.SPLASH_POTION, ThrownSplashPotion.class, false);
		checkShot("crossbow",
			"crossbow[charged_projectiles=[{id:\"minecraft:arrow\"}]]",
			Items.CROSSBOW, Arrow.class, false);
		checkShot("snowball while jumping sideways", "snowball", Items.SNOWBALL,
			Snowball.class, true);
		
		// Clean up
		runCommand("kill @e[type=!player]");
		runCommand("fill 99 -51 99 101 -51 101 air");
		runCommand("item replace entity @s weapon.mainhand with air");
		runCommand("tp @s 0 -57 0 0 0");
		context.waitFor(mc -> mc.player.getY() == -57);
		context.runOnClient(mc -> mc.player.setDeltaMovement(Vec3.ZERO));
		clearParticles();
		clearChat();
	}
	
	private void checkShot(String name, String item, Item heldItem,
		Class<? extends Entity> type, boolean moving)
	{
		runCommand("kill @e[type=!player]");
		runCommand("item replace entity @s weapon.mainhand with " + item);
		runCommand("tp @s 100.5 -50 100.5 0 -10");
		// (the last item stays in creative mode, so wait for the new one)
		context.waitFor(mc -> mc.player.getY() == -50 && mc.player.onGround()
			&& mc.player.getMainHandItem().is(heldItem));
		
		// jump sideways, so the throw gets your movement in all 3 axes
		if(moving)
		{
			context.runOnClient(mc -> mc.player.setDeltaMovement(0.3, 0.42, 0));
			context.waitTicks(2);
		}
		
		// predict, then shoot, in the same moment
		TrajectoriesHack hack = WurstClient.INSTANCE.getHax().trajectoriesHack;
		List<Vec3> predicted = context.computeOnClient(mc -> {
			TrajectoriesHack.Shot shot = hack.getShot(1);
			if(shot == null)
				throw new AssertionError(
					"Trajectories shows nothing for " + name);
			
			List<Vec3> path = hack.simulate(shot).path();
			mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
			return path;
		});
		
		List<Vec3> actual = trackProjectile(type);
		if(actual.size() < 5)
			throw new AssertionError(
				"Only saw the " + name + " for " + actual.size() + " ticks");
		
		Vec3 start = predicted.get(0);
		double worst = 0;
		for(Vec3 pos : actual)
		{
			double off = distanceToPath(pos, predicted);
			double allowed =
				TOLERANCE + TOLERANCE_PER_BLOCK * pos.distanceTo(start);
			worst = Math.max(worst, off / allowed);
			if(off > allowed)
				throw new AssertionError("The " + name + " was " + off
					+ " blocks off the predicted path at " + pos + " (allowed: "
					+ allowed + ")");
		}
		
		logger.info(
			"{}: {} ticks, at most {}% of the allowed distance off"
				+ " the predicted path",
			name, actual.size(), Math.round(worst * 100));
	}
	
	/**
	 * The server-side positions of the newest projectile of the given type,
	 * every tick until it's gone or stops moving.
	 */
	private List<Vec3> trackProjectile(Class<? extends Entity> type)
	{
		ArrayList<Vec3> positions = new ArrayList<>();
		int id = -1;
		int unchanged = 0;
		for(int tick = 0; tick < 200; tick++)
		{
			context.waitTick();
			int wanted = id;
			Vec3 pos = server.computeOnServer(s -> {
				Entity e = findProjectile(s, type, wanted);
				return e == null ? null : e.position();
			});
			if(id == -1)
				id = server.computeOnServer(s -> {
					Entity e = findProjectile(s, type, -1);
					return e == null ? -1 : e.getId();
				});
			
			if(pos == null)
			{
				if(positions.isEmpty() && tick < 5)
					continue;
				break;
			}
			
			// the server doesn't always tick between two client ticks, so
			// only stop once it hasn't moved for a while (like an arrow
			// stuck in the ground)
			if(!positions.isEmpty()
				&& positions.get(positions.size() - 1).distanceTo(pos) < 1e-6)
			{
				if(++unchanged >= 10)
					break;
				continue;
			}
			
			unchanged = 0;
			positions.add(pos);
		}
		
		return positions;
	}
	
	private static Entity findProjectile(MinecraftServer server,
		Class<? extends Entity> type, int id)
	{
		return StreamSupport
			.stream(server.overworld().getAllEntities().spliterator(), false)
			.filter(type::isInstance).filter(e -> id == -1 || e.getId() == id)
			.max((a, b) -> Integer.compare(a.getId(), b.getId())).orElse(null);
	}
	
	private static double distanceToPath(Vec3 pos, List<Vec3> path)
	{
		double best = Double.MAX_VALUE;
		for(int i = 1; i < path.size(); i++)
		{
			Vec3 a = path.get(i - 1);
			Vec3 b = path.get(i);
			Vec3 ab = b.subtract(a);
			double lengthSq = ab.lengthSqr();
			double t = lengthSq < 1e-12 ? 0
				: Math.max(0, Math.min(1, pos.subtract(a).dot(ab) / lengthSq));
			best = Math.min(best, pos.distanceTo(a.add(ab.scale(t))));
		}
		
		return best;
	}
}
