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
import java.util.List;
import java.util.function.Predicate;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.RenderListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.ColorSetting;
import net.wurstclient.util.BlockUtils;
import net.wurstclient.util.EntityUtils;
import net.wurstclient.util.RenderUtils;

/**
 * Shows where the item in your hand would land if you shot or threw it now.
 *
 * <p>
 * Simulates the projectile tick by tick, the same way vanilla does
 * (checked against Minecraft 26.2):
 * <ul>
 * <li>Where it starts: at the center of your body, 0.1 below your eyes (wind
 * charges at your eyes, crossbow fireworks 0.15 below, fishing hooks 0.3 in
 * front at your eyes). The line still starts at your hand and joins the
 * real path over the first few ticks.</li>
 * <li>How fast and where it goes: each item's own power and pitch offset.
 * Bows, tridents and thrown items also get your movement from the last
 * tick (only horizontally while you're on the ground). Crossbows and
 * fishing rods don't.</li>
 * <li>How it moves: arrows and tridents move, then slow down, then fall.
 * Thrown items fall, then slow down, then move. Fishing hooks fall, move,
 * then slow down a lot. Wind charges and crossbow fireworks fly straight.
 * Water slows most of them down more.</li>
 * </ul>
 * The only thing it can't know is the small random spread that the server
 * adds to every shot (up to about 1 degree).
 */
@SearchTags({"ArrowTrajectories", "ArrowPrediction", "aim assist",
	"arrow trajectories", "bow trajectories"})
public final class TrajectoriesHack extends Hack implements RenderListener
{
	private static final int MAX_TICKS = 400;
	
	// over how many ticks the line moves from your hand to the real path
	private static final int HAND_BLEND_TICKS = 5;
	
	private final ColorSetting missColor = new ColorSetting("Miss Color",
		"Color of the trajectory when it doesn't hit anything.", Color.GRAY);
	
	private final ColorSetting entityHitColor =
		new ColorSetting("Entity Hit Color",
			"Color of the trajectory when it hits an entity.", Color.RED);
	
	private final ColorSetting blockHitColor =
		new ColorSetting("Block Hit Color",
			"Color of the trajectory when it hits a block.", Color.GREEN);
	
	public TrajectoriesHack()
	{
		super("Trajectories");
		setCategory(Category.RENDER);
		addSetting(missColor);
		addSetting(entityHitColor);
		addSetting(blockHitColor);
	}
	
	@Override
	protected void onEnable()
	{
		EVENTS.add(RenderListener.class, this);
	}
	
	@Override
	protected void onDisable()
	{
		EVENTS.remove(RenderListener.class, this);
	}
	
	@Override
	public void onRender(PoseStack matrixStack, float partialTicks)
	{
		Shot shot = getShot(partialTicks);
		if(shot == null)
			return;
		
		Trajectory trajectory = simulate(shot);
		ColorSetting color = getColor(trajectory);
		int lineColor = color.getColorI(0xC0);
		int quadColor = color.getColorI(0x40);
		
		AABB endBox = trajectory.getEndBox();
		RenderUtils.drawSolidBox(matrixStack, endBox, quadColor, false);
		RenderUtils.drawOutlinedBox(matrixStack, endBox, lineColor, false);
		
		RenderUtils.drawCurvedLine(matrixStack,
			startAtHand(trajectory.path(), shot.handOffset()), lineColor,
			false);
	}
	
	/**
	 * Moves the start of the path to your hand, then back onto the real path
	 * over the first few ticks, so the line comes out of the item.
	 */
	private ArrayList<Vec3> startAtHand(List<Vec3> path, Vec3 handOffset)
	{
		ArrayList<Vec3> line = new ArrayList<>(path.size());
		for(int i = 0; i < path.size(); i++)
		{
			double blend = Math.max(0, 1 - i / (double)HAND_BLEND_TICKS);
			line.add(path.get(i).add(handOffset.scale(blend)));
		}
		
		return line;
	}
	
	/**
	 * What the item in your hand would shoot right now, or null if it can't
	 * shoot anything.
	 */
	public Shot getShot(float partialTicks)
	{
		LocalPlayer player = MC.player;
		if(player == null)
			return null;
		
		for(InteractionHand hand : InteractionHand.values())
		{
			Shot shot = getShot(player, hand, partialTicks);
			if(shot != null)
				return shot;
		}
		
		return null;
	}
	
	private Shot getShot(LocalPlayer player, InteractionHand hand,
		float partialTicks)
	{
		ItemStack stack = player.getItemInHand(hand);
		if(stack.isEmpty())
			return null;
		
		Item item = stack.getItem();
		Vec3 feet = EntityUtils.getLerpedPos(player, partialTicks);
		Vec3 eyes = feet.add(0, player.getEyeHeight(), 0);
		Vec3 arrowStart = eyes.add(0, -0.1, 0);
		Vec3 hand3d = getHandOffset(player, hand);
		float xRot = player.getXRot();
		float yRot = player.getYRot();
		
		if(item instanceof BowItem)
		{
			if(player.getProjectile(stack).isEmpty())
				return null;
			
			// full power until you start drawing it
			float pow = 1;
			if(player.isUsingItem() && player.getUsedItemHand() == hand)
			{
				pow = BowItem.getPowerForTime(player.getTicksUsingItem());
				if(pow < 0.1F)
					return null;
			}
			
			Vec3 velocity = fromRotation(player, xRot, yRot, 0, pow * 3);
			return new Shot(arrowStart, velocity, Physics.ARROW, MAX_TICKS,
				hand3d);
		}
		
		if(item instanceof CrossbowItem)
			return getCrossbowShot(player, stack, eyes, hand3d);
		
		if(item instanceof TridentItem)
		{
			// riptide launches you instead of the trident
			if(EnchantmentHelper.getTridentSpinAttackStrength(stack,
				player) > 0)
				return null;
			
			Vec3 velocity = fromRotation(player, xRot, yRot, 0, 2.5F);
			return new Shot(arrowStart, velocity, Physics.TRIDENT, MAX_TICKS,
				hand3d);
		}
		
		// ice balls fly exactly like snowballs
		if(item instanceof SnowballItem || item instanceof IceBallItem
			|| item instanceof EggItem || item instanceof EnderpearlItem)
		{
			Vec3 velocity = fromRotation(player, xRot, yRot, 0, 1.5F);
			return new Shot(arrowStart, velocity, Physics.THROWABLE, MAX_TICKS,
				hand3d);
		}
		
		if(item instanceof ThrowablePotionItem)
		{
			Vec3 velocity = fromRotation(player, xRot, yRot, -20, 0.5F);
			return new Shot(arrowStart, velocity, Physics.POTION, MAX_TICKS,
				hand3d);
		}
		
		if(item instanceof ExperienceBottleItem)
		{
			Vec3 velocity = fromRotation(player, xRot, yRot, -20, 0.7F);
			return new Shot(arrowStart, velocity, Physics.EXPERIENCE_BOTTLE,
				MAX_TICKS, hand3d);
		}
		
		if(item instanceof WindChargeItem)
		{
			Vec3 velocity = fromRotation(player, xRot, yRot, 0, 1.5F);
			return new Shot(eyes, velocity, Physics.STRAIGHT, MAX_TICKS,
				hand3d.add(0, -0.1, 0));
		}
		
		// (using it with the hook already out reels it in)
		if(item instanceof FishingRodItem && player.fishing == null)
			return getFishingHookShot(player, eyes, hand3d);
		
		return null;
	}
	
	/**
	 * A crossbow shoots straight where you're looking, at a fixed power and
	 * without your movement. Shows the loaded shot, or the one that it will
	 * have once loaded (nothing if you have no ammo).
	 */
	private Shot getCrossbowShot(LocalPlayer player, ItemStack crossbow,
		Vec3 eyes, Vec3 hand3d)
	{
		boolean firework;
		float pow;
		ChargedProjectiles charged = crossbow.getOrDefault(
			DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY);
		ItemStack projectile;
		if(!charged.isEmpty())
		{
			projectile =
				charged.itemCopies().findFirst().orElse(ItemStack.EMPTY);
			pow = charged.contains(Items.FIREWORK_ROCKET) ? 1.6F : 3.15F;
			
		}else
		{
			projectile = player.getProjectile(crossbow);
			if(projectile.isEmpty())
				return null;
			
			pow = projectile.is(Items.FIREWORK_ROCKET) ? 1.6F : 3.15F;
		}
		firework = projectile.is(Items.FIREWORK_ROCKET);
		
		Vec3 velocity = player.getViewVector(1).normalize().scale(pow);
		if(!firework)
			return new Shot(eyes.add(0, -0.1, 0), velocity, Physics.ARROW,
				MAX_TICKS, hand3d);
		
		// flies straight until it explodes, after this many ticks (+0-11)
		Fireworks fireworks = projectile.get(DataComponents.FIREWORKS);
		int flight = fireworks == null ? 0 : fireworks.flightDuration();
		int lifetime = 10 * (1 + flight) + 5;
		return new Shot(eyes.add(0, -0.15, 0), velocity, Physics.STRAIGHT,
			lifetime, hand3d.add(0, 0.05, 0));
	}
	
	/**
	 * Fishing hooks start 0.3 in front of you and are thrown faster the
	 * further up or down you look (FishingHook's constructor).
	 */
	private Shot getFishingHookShot(LocalPlayer player, Vec3 eyes, Vec3 hand3d)
	{
		float xRot = player.getXRot();
		float yRot = player.getYRot();
		float yCos = Mth.cos(-yRot * Mth.DEG_TO_RAD - Mth.PI);
		float ySin = Mth.sin(-yRot * Mth.DEG_TO_RAD - Mth.PI);
		float xCos = -Mth.cos(-xRot * Mth.DEG_TO_RAD);
		float xSin = Mth.sin(-xRot * Mth.DEG_TO_RAD);
		
		Vec3 start = eyes.add(-ySin * 0.3, 0, -yCos * 0.3);
		Vec3 direction =
			new Vec3(-ySin, Math.clamp(-(xSin / xCos), -5.0F, 5.0F), -yCos);
		
		// (the server adds a tiny random bit to the 0.5)
		Vec3 velocity = direction.scale(0.6 / direction.length() + 0.5);
		return new Shot(start, velocity, Physics.FISHING_HOOK, MAX_TICKS,
			hand3d.add(0, -0.1, 0).subtract(-ySin * 0.3, 0, -yCos * 0.3));
	}
	
	/**
	 * Projectile.shootFromRotation(): the direction from your rotation (with
	 * the pitch offset only applied to the vertical part, like vanilla) at
	 * the given power, plus your movement from the last tick, which the
	 * server knows from your last movement packet (only horizontally while
	 * you're on the ground).
	 */
	private Vec3 fromRotation(LocalPlayer player, float xRot, float yRot,
		float pitchOffset, float pow)
	{
		float xd =
			-Mth.sin(yRot * Mth.DEG_TO_RAD) * Mth.cos(xRot * Mth.DEG_TO_RAD);
		float yd = -Mth.sin((xRot + pitchOffset) * Mth.DEG_TO_RAD);
		float zd =
			Mth.cos(yRot * Mth.DEG_TO_RAD) * Mth.cos(xRot * Mth.DEG_TO_RAD);
		Vec3 velocity = new Vec3(xd, yd, zd).normalize().scale(pow);
		
		Vec3 movement = new Vec3(player.getX() - player.xo,
			player.getY() - player.yo, player.getZ() - player.zo);
		return velocity.add(movement.x, player.onGround() ? 0 : movement.y,
			movement.z);
	}
	
	/**
	 * Simulates the shot tick by tick until it hits something.
	 */
	public Trajectory simulate(Shot shot)
	{
		ArrayList<Vec3> path = new ArrayList<>();
		HitResult.Type type = HitResult.Type.MISS;
		Physics physics = shot.physics();
		Fluid fluidHandling =
			physics == Physics.FISHING_HOOK ? Fluid.ANY : Fluid.NONE;
		Predicate<Entity> canHit = e -> !e.isSpectator() && e.isPickable();
		
		Vec3 pos = shot.start();
		Vec3 velocity = shot.velocity();
		path.add(pos);
		
		for(int i = 0; i < shot.maxTicks(); i++)
		{
			boolean inWater = isInWater(pos);
			velocity = physics.beforeMove(velocity, inWater);
			Vec3 next = pos.add(velocity);
			
			BlockHitResult blockHit =
				BlockUtils.raycast(pos, next, fluidHandling);
			if(blockHit.getType() != HitResult.Type.MISS)
			{
				type = HitResult.Type.BLOCK;
				path.add(blockHit.getLocation());
				break;
			}
			
			EntityHitResult entityHit =
				ProjectileUtil.getEntityHitResult(MC.player, pos, next,
					new AABB(pos, next).inflate(1), canHit, 64 * 64);
			if(entityHit != null)
			{
				type = HitResult.Type.ENTITY;
				path.add(entityHit.getLocation());
				break;
			}
			
			path.add(next);
			pos = next;
			velocity = physics.afterMove(velocity, inWater);
			
			if(pos.y < MC.level.getMinY() - 64)
				break;
		}
		
		return new Trajectory(path, type);
	}
	
	private boolean isInWater(Vec3 pos)
	{
		return MC.level.getFluidState(BlockPos.containing(pos))
			.is(FluidTags.WATER);
	}
	
	/**
	 * Where the item is in first person, relative to where the projectile
	 * starts (0.1 below your eyes), so the line comes out of your hand.
	 */
	private Vec3 getHandOffset(LocalPlayer player, InteractionHand hand)
	{
		HumanoidArm mainArm = MC.options.mainHand().get();
		boolean rightSide = mainArm == HumanoidArm.RIGHT
			&& hand == InteractionHand.MAIN_HAND
			|| mainArm == HumanoidArm.LEFT && hand == InteractionHand.OFF_HAND;
		
		double yaw = Math.toRadians(player.getYRot());
		double side = rightSide ? -1 : 1;
		return new Vec3(Math.cos(yaw) * 0.16 * side, 0,
			Math.sin(yaw) * 0.16 * side);
	}
	
	private ColorSetting getColor(Trajectory trajectory)
	{
		return switch(trajectory.type())
		{
			case MISS -> missColor;
			case ENTITY -> entityHitColor;
			case BLOCK -> blockHitColor;
		};
	}
	
	/**
	 * How each kind of projectile moves per tick, from its tick() method.
	 */
	public enum Physics
	{
		// AbstractArrow: (water: slow down), move, (air: slow down), fall
		ARROW(0.05, 0.99, 0.6, Order.ARROW),
		TRIDENT(0.05, 0.99, 0.99, Order.ARROW),
		
		// ThrowableProjectile: fall, slow down, move
		THROWABLE(0.03, 0.99, 0.8, Order.THROWABLE),
		POTION(0.05, 0.99, 0.8, Order.THROWABLE),
		EXPERIENCE_BOTTLE(0.07, 0.99, 0.8, Order.THROWABLE),
		
		// FishingHook: fall (not in water), move, slow down
		FISHING_HOOK(0.03, 0.92, 0.92, Order.FISHING_HOOK),
		
		// wind charges, crossbow fireworks
		STRAIGHT(0, 1, 1, Order.STRAIGHT);
		
		private final double gravity;
		private final double airDrag;
		private final double waterDrag;
		private final Order order;
		
		private Physics(double gravity, double airDrag, double waterDrag,
			Order order)
		{
			this.gravity = gravity;
			this.airDrag = airDrag;
			this.waterDrag = waterDrag;
			this.order = order;
		}
		
		private Vec3 beforeMove(Vec3 v, boolean inWater)
		{
			return switch(order)
			{
				case ARROW -> inWater ? v.scale(waterDrag) : v;
				case THROWABLE -> v.add(0, -gravity, 0)
					.scale(inWater ? waterDrag : airDrag);
				case FISHING_HOOK -> inWater ? v : v.add(0, -gravity, 0);
				case STRAIGHT -> v;
			};
		}
		
		private Vec3 afterMove(Vec3 v, boolean inWater)
		{
			return switch(order)
			{
				case ARROW -> (inWater ? v : v.scale(airDrag)).add(0, -gravity,
					0);
				case FISHING_HOOK -> v.scale(airDrag);
				case THROWABLE, STRAIGHT -> v;
			};
		}
		
		private enum Order
		{
			ARROW,
			THROWABLE,
			FISHING_HOOK,
			STRAIGHT;
		}
	}
	
	/**
	 * A projectile as it leaves your hand, how it moves, for how long at
	 * most, and where your hand is relative to where it starts.
	 */
	public record Shot(Vec3 start, Vec3 velocity, Physics physics, int maxTicks,
		Vec3 handOffset)
	{}
	
	public record Trajectory(List<Vec3> path, HitResult.Type type)
	{
		public AABB getEndBox()
		{
			Vec3 end = path.get(path.size() - 1);
			return new AABB(end.subtract(0.5), end.add(0.5));
		}
	}
}
