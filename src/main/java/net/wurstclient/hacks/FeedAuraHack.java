/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import java.util.HashMap;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.monster.cubemob.SulfurCube;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.HandleInputListener;
import net.wurstclient.events.PacketInputListener;
import net.wurstclient.events.PreMotionListener;
import net.wurstclient.events.RenderListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.AimAtSetting;
import net.wurstclient.settings.AimAtSetting.AimAt;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.InteractSwingSetting.InteractSwing;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;
import net.wurstclient.settings.filters.FilterBabiesSetting;
import net.wurstclient.util.EntityUtils;
import net.wurstclient.util.RenderUtils;

@SearchTags({"feed aura", "BreedAura", "breed aura", "AutoBreeder",
	"auto breeder"})
public final class FeedAuraHack extends Hack implements PreMotionListener,
	HandleInputListener, PacketInputListener, RenderListener
{
	// how long animals stay in love, and how long they need after breeding
	private static final int LOVE_TICKS = 600;
	private static final int BREEDING_COOLDOWN = 6000;
	
	// how long to wait for the server to react to a try
	private static final int REACTION_TICKS = 20;
	private static final int UNDO_TICKS = 100;
	private static final int PET_RETRY_TICKS = 1200;
	
	private static final int HEALING_DELAY = 10;
	private static final int RENDER_TICKS = 10;
	
	private final SliderSetting range = new SliderSetting("Range",
		"Determines how far FeedAura will reach to feed animals.\n"
			+ "Anything that is further away than the specified value will not be fed.",
		5, 1, 10, 0.05, ValueDisplay.DECIMAL);
	
	private final AimAtSetting aimAt =
		new AimAtSetting(AimAtSetting.genericDescription(this), AimAt.AUTO);
	
	private final FilterBabiesSetting filterBabies =
		new FilterBabiesSetting(this, true);
	
	private final CheckboxSetting filterUntamed =
		new CheckboxSetting("Filter untamed",
			"description.wurst.setting.feedaura.filter_untamed", false);
	
	private final CheckboxSetting filterHorses =
		new CheckboxSetting("Filter horse-like animals",
			"description.wurst.setting.feedaura.filter_horses", false);
	
	private final Random random = new Random();
	private final HashMap<UUID, FeedingState> states = new HashMap<>();
	private ClientLevel level;
	private int tick;
	
	private LivingEntity clickTarget;
	private LivingEntity renderTarget;
	private int renderTimer;
	
	public FeedAuraHack()
	{
		super("FeedAura");
		setCategory(Category.OTHER);
		addSetting(range);
		addSetting(aimAt);
		addSetting(filterBabies);
		addSetting(filterUntamed);
		addSetting(filterHorses);
	}
	
	@Override
	protected void onEnable()
	{
		states.clear();
		level = MC.level;
		tick = 0;
		EVENTS.add(PreMotionListener.class, this);
		EVENTS.add(HandleInputListener.class, this);
		EVENTS.add(PacketInputListener.class, this);
		EVENTS.add(RenderListener.class, this);
	}
	
	@Override
	protected void onDisable()
	{
		EVENTS.remove(PreMotionListener.class, this);
		EVENTS.remove(HandleInputListener.class, this);
		EVENTS.remove(PacketInputListener.class, this);
		EVENTS.remove(RenderListener.class, this);
		clickTarget = null;
		renderTarget = null;
		states.clear();
		level = null;
	}
	
	@Override
	public void onPreMotion()
	{
		tick++;
		if(level != MC.level)
		{
			level = MC.level;
			states.clear();
		}
		states.values().forEach(this::updateState);
		
		if(renderTimer > 0 && --renderTimer == 0)
			renderTarget = null;
		
		ItemStack heldStack = MC.player.getInventory().getSelectedItem();
		double rangeSq = range.getValueSq();
		
		List<LivingEntity> targets = EntityUtils
			.getAliveEntities(LivingEntity.class)
			.filter(e -> EntityUtils.distanceToHitboxSq(e) <= rangeSq)
			.filter(e -> canFeed(e, heldStack)).filter(filterBabies)
			.filter(e -> !filterUntamed.isChecked() || !isUntamed(e))
			.filter(
				e -> !filterHorses.isChecked() || !(e instanceof AbstractHorse))
			.filter(this::isReady).toList();
		
		if(targets.isEmpty())
		{
			clickTarget = null;
			return;
		}
		
		clickTarget = targets.get(random.nextInt(targets.size()));
		renderTarget = clickTarget;
		renderTimer = RENDER_TICKS;
		WURST.getRotationFaker()
			.faceVectorPacket(aimAt.getAimPoint(clickTarget));
	}
	
	private boolean canFeed(LivingEntity entity, ItemStack stack)
	{
		if(entity instanceof Animal animal)
			return animal.isFood(stack) && animal.canFallInLove();
		
		if(entity instanceof SulfurCube cube)
			return cube.canAgeUp() && stack.is(ItemTags.SULFUR_CUBE_FOOD);
		
		return false;
	}
	
	/**
	 * The server doesn't say when an animal can be fed, so this has to work it
	 * out from what happened before. Clicking at the wrong time doesn't use up
	 * any food, but it makes your pets sit down or stand up.
	 */
	private boolean isReady(LivingEntity entity)
	{
		FeedingState state = states.get(entity.getUUID());
		if(isHurtPet(entity))
			return state == null || tick >= state.healAgainAt;
		
		// each feeding makes babies grow a bit faster
		if(entity.isBaby())
			return !(entity instanceof AgeableMob mob) || mob.canAgeUp();
		
		if(state == null || state.needsUndo)
			return true;
		
		return state.triedEntity == null && tick >= state.feedAgainAt;
	}
	
	/**
	 * Whether it's your pet and feeding it will heal it.
	 */
	private boolean isHurtPet(LivingEntity entity)
	{
		return isOwnPet(entity) && entity.getHealth() < entity.getMaxHealth();
	}
	
	private boolean isOwnPet(LivingEntity entity)
	{
		return entity instanceof TamableAnimal animal && animal.isTame()
			&& animal.isOwnedBy(MC.player);
	}
	
	private boolean isSitting(LivingEntity entity)
	{
		return entity instanceof TamableAnimal animal
			&& animal.isInSittingPose();
	}
	
	/**
	 * Checks what happened after the last try, if the animal didn't fall in
	 * love.
	 */
	private void updateState(FeedingState state)
	{
		// too late, you might have clicked it yourself by now
		if(state.needsUndo && tick >= state.triedAt + UNDO_TICKS)
			state.needsUndo = false;
		
		if(state.triedEntity == null)
			return;
			
		// The server only makes pets sit down or stand up if they couldn't be
		// fed, so click again to undo that.
		if(isSitting(state.triedEntity) != state.wasSitting)
		{
			state.triedEntity = null;
			state.needsUndo = true;
			state.feedAgainAt = tick + PET_RETRY_TICKS;
			return;
		}
		
		if(tick < state.triedAt + REACTION_TICKS)
			return;
			
		// Not ready, or the click didn't reach the server. Wait longer each
		// time.
		state.triedEntity = null;
		state.failedTries++;
		state.feedAgainAt = tick + Math.min(LOVE_TICKS,
			REACTION_TICKS << Math.min(state.failedTries, 5));
	}
	
	private void onClicked(LivingEntity entity)
	{
		FeedingState state = states.computeIfAbsent(entity.getUUID(),
			uuid -> new FeedingState());
		
		if(isHurtPet(entity))
		{
			state.healAgainAt = tick + HEALING_DELAY;
			return;
		}
		
		if(entity.isBaby())
			return;
		
		if(state.needsUndo)
		{
			state.needsUndo = false;
			return;
		}
		
		state.triedEntity = entity;
		state.triedAt = tick;
		state.wasSitting = isSitting(entity);
	}
	
	@Override
	public void onReceivedPacket(PacketInputEvent event)
	{
		if(event.getPacket() instanceof ClientboundEntityEventPacket packet
			&& packet.getEventId() == EntityEvent.IN_LOVE_HEARTS)
			MC.execute(() -> onHearts(packet));
	}
	
	/**
	 * The server sends hearts when an animal falls in love, and again for one
	 * of the parents when they have a baby.
	 */
	private void onHearts(ClientboundEntityEventPacket packet)
	{
		if(!isEnabled() || MC.level == null || MC.level != level
			|| !(packet.getEntity(MC.level) instanceof Animal animal))
			return;
		
		FeedingState state = states.computeIfAbsent(animal.getUUID(),
			uuid -> new FeedingState());
		
		if(state.triedEntity == null && tick < state.inLoveUntil)
		{
			Animal partner = findPartner(animal);
			state.onBred(tick);
			if(partner != null)
				states.get(partner.getUUID()).onBred(tick);
			return;
		}
		
		state.triedEntity = null;
		state.failedTries = 0;
		state.inLoveUntil = tick + LOVE_TICKS;
		state.feedAgainAt = state.inLoveUntil;
	}
	
	/**
	 * Returns the animal that the given one just had a baby with, or null if
	 * it could be more than one.
	 */
	private Animal findPartner(Animal animal)
	{
		List<Animal> partners = EntityUtils.getAliveEntities(Animal.class)
			.filter(e -> e != animal && e.getClass() == animal.getClass())
			.filter(e -> e.distanceToSqr(animal) < 16).filter(e -> {
				FeedingState state = states.get(e.getUUID());
				return state != null && tick < state.inLoveUntil;
			}).toList();
		
		return partners.size() == 1 ? partners.get(0) : null;
	}
	
	private boolean isUntamed(LivingEntity entity)
	{
		return entity instanceof AbstractHorse horse && !horse.isTamed()
			|| entity instanceof TamableAnimal animal && !animal.isTame();
	}
	
	@Override
	public void onHandleInput()
	{
		if(clickTarget == null)
			return;
		
		MultiPlayerGameMode gm = MC.gameMode;
		LocalPlayer player = MC.player;
		
		if(gm.isDestroying() || player.isHandsBusy())
			return;
		
		EntityHitResult hitResult = EntityUtils.createHitResult(clickTarget,
			aimAt.getAimPoint(clickTarget));
		InteractionHand hand = InteractionHand.MAIN_HAND;
		SwingAnimation swingAnimation =
			player.getItemInHand(hand).getInteractAnimation();
		InteractionResult result =
			gm.interact(player, clickTarget, hitResult, hand);
		
		if(result instanceof InteractionResult.Success success
			&& success.swingSource() == InteractionResult.SwingSource.PREDICTED)
			InteractSwing.CLIENT.swing(hand, swingAnimation);
		
		onClicked(clickTarget);
		clickTarget = null;
	}
	
	@Override
	public void onRender(PoseStack matrixStack, float partialTicks)
	{
		if(renderTarget == null)
			return;
		
		float p = 1;
		if(renderTarget.getMaxHealth() > 1e-5)
			p = renderTarget.getHealth() / renderTarget.getMaxHealth();
		float green = p * 2F;
		float red = 2 - green;
		float[] rgb = {red, green, 0};
		int quadColor = RenderUtils.toIntColor(rgb, 0.25F);
		int lineColor = RenderUtils.toIntColor(rgb, 0.5F);
		
		AABB box = EntityUtils.getLerpedBox(renderTarget, partialTicks);
		if(p < 1)
			box = box.deflate((1 - p) * 0.5 * box.getXsize(),
				(1 - p) * 0.5 * box.getYsize(), (1 - p) * 0.5 * box.getZsize());
		
		RenderUtils.drawSolidBox(matrixStack, box, quadColor, false);
		RenderUtils.drawOutlinedBox(matrixStack, box, lineColor, false);
	}
	
	private static final class FeedingState
	{
		// set while waiting for the server to react
		private LivingEntity triedEntity;
		private int triedAt;
		private boolean wasSitting;
		
		private boolean needsUndo;
		private int failedTries;
		private int inLoveUntil;
		private int feedAgainAt;
		private int healAgainAt;
		
		private void onBred(int tick)
		{
			inLoveUntil = 0;
			failedTries = 0;
			feedAgainAt = tick + BREEDING_COOLDOWN;
		}
	}
}
