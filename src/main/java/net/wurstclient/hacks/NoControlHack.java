/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import java.util.EnumMap;
import java.util.EnumSet;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerRotationPacket;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPickItemFromBlockPacket;
import net.minecraft.network.protocol.game.ServerboundPickItemFromEntityPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.Inventory;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.PacketOutputListener;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.util.ChatUtils;

/**
 * Ignores things that the server forces on the client. The packet handlers
 * call this from ClientPacketListenerMixin and PlayerMixin on the main
 * thread, after vanilla's ensureRunningOnSameThread(), so the player can't
 * change while a packet is being checked.
 */
@SearchTags({"no control", "NoRotate", "no rotate", "NoRotateSet", "AntiRotate",
	"anti rotate", "no slot change", "no demo screen", "AntiReducedDebugInfo",
	"anti reduced debug info", "reduced debug info", "F3 debug screen"})
public final class NoControlHack extends Hack
	implements PacketOutputListener, UpdateListener
{
	private final CheckboxSetting noSlotChanges =
		new CheckboxSetting("No slot changes",
			"Keeps your selected hotbar slot when the server tries to change"
				+ " it. Pick block still works.",
			true);
	
	private final CheckboxSetting noRotationChanges =
		new CheckboxSetting("No rotation changes",
			"Keeps the direction you're looking in when the server tries to"
				+ " turn you, including when it teleports you.",
			true);
	
	private final CheckboxSetting noDemoScreen =
		new CheckboxSetting("No demo screen",
			"Blocks the demo mode screen that servers can open.", true);
	
	private final CheckboxSetting noReducedDebugInfo =
		new CheckboxSetting("No reduced debug info (F3)",
			"Shows the full F3 debug screen, even when the server reduces it.",
			true);
	
	private final CheckboxSetting notify = new CheckboxSetting("Notify",
		"Shows a chat message when something was ignored.", true);
	
	private static final long NOTIFY_COOLDOWN_MS = 1000;
	
	// how long the server has to answer a pick block with a slot change
	private static final long PICK_TIMEOUT_MS = 3000;
	
	private final EnumMap<Action, Long> lastNotified =
		new EnumMap<>(Action.class);
	
	private volatile long lastPickTime;
	private boolean expectingJoinSlot;
	private LocalPlayer lastTeleportPlayer;
	private boolean debugInfoUnlocked;
	
	public NoControlHack()
	{
		super("NoControl");
		setCategory(Category.OTHER);
		addSetting(noSlotChanges);
		addSetting(noRotationChanges);
		addSetting(noDemoScreen);
		addSetting(noReducedDebugInfo);
		addSetting(notify);
	}
	
	@Override
	protected void onEnable()
	{
		lastNotified.clear();
		lastPickTime = 0;
		EVENTS.add(PacketOutputListener.class, this);
		EVENTS.add(UpdateListener.class, this);
		updateDebugInfo();
	}
	
	@Override
	protected void onDisable()
	{
		EVENTS.remove(PacketOutputListener.class, this);
		EVENTS.remove(UpdateListener.class, this);
		updateDebugInfo();
	}
	
	@Override
	public void onUpdate()
	{
		// in case the setting was changed
		updateDebugInfo();
	}
	
	@Override
	public void onSentPacket(PacketOutputEvent event)
	{
		Packet<?> packet = event.getPacket();
		if(packet instanceof ServerboundPickItemFromBlockPacket
			|| packet instanceof ServerboundPickItemFromEntityPacket)
			lastPickTime = System.currentTimeMillis();
	}
	
	/**
	 * Called by ClientPacketListenerMixin when joining a world.
	 */
	public void onJoin()
	{
		expectingJoinSlot = true;
	}
	
	/**
	 * Returns true if the slot change should be ignored. Since 1.21.4, the
	 * server also uses this packet to answer pick block, so that one goes
	 * through.
	 */
	public boolean shouldIgnoreSlotChange(ClientboundSetHeldSlotPacket packet)
	{
		LocalPlayer player = MC.player;
		if(player == null)
			return false;
			
		// When joining, the server sends the slot that it saved. (Respawning
		// doesn't send one.) Tracked while disabled too.
		boolean joinSlot = expectingJoinSlot;
		expectingJoinSlot = false;
		if(joinSlot || !isEnabled() || !noSlotChanges.isChecked())
			return false;
		
		Inventory inventory = player.getInventory();
		int slot = packet.slot();
		int selected = inventory.getSelectedSlot();
		if(!Inventory.isHotbarSlot(slot) || slot == selected)
			return false;
		
		if(System.currentTimeMillis() - lastPickTime < PICK_TIMEOUT_MS)
		{
			lastPickTime = 0;
			return false;
		}
		
		// the server already switched, so tell it which slot you're holding
		MC.getConnection().send(new ServerboundSetCarriedItemPacket(selected));
		notify(Action.SLOT);
		return true;
	}
	
	/**
	 * Returns true if the rotation packet (e.g. from /rotate) should be
	 * ignored.
	 */
	public boolean shouldIgnoreRotation(ClientboundPlayerRotationPacket packet)
	{
		LocalPlayer player = MC.player;
		if(player == null || !isEnabled() || !noRotationChanges.isChecked())
			return false;
		
		// same calculation as vanilla's handleRotatePlayer()
		PositionMoveRotation current = PositionMoveRotation.of(player);
		PositionMoveRotation target = PositionMoveRotation.calculateAbsolute(
			current, current.withRotation(packet.yRot(), packet.xRot()),
			Relative.rotation(packet.relativeY(), packet.relativeX()));
		if(isSameRotation(target, player.getYRot(), player.getXRot()))
			return false;
		
		// vanilla answers with the new rotation, so answer with yours
		MC.getConnection().send(new ServerboundMovePlayerPacket.Rot(
			player.getYRot(), player.getXRot(), false, false));
		notify(Action.ROTATION);
		return true;
	}
	
	/**
	 * Returns true if the look-at packet (e.g. from /tp facing) should be
	 * ignored.
	 */
	public boolean shouldIgnoreLookAt()
	{
		LocalPlayer player = MC.player;
		if(player == null || !isEnabled() || !noRotationChanges.isChecked())
			return false;
			
		// Vanilla doesn't answer this one, it just sends the new rotation with
		// the next movement packet. The server already turned you, so make
		// that packet include your rotation by making it look changed.
		player.yRotLast = player.getYRot() + 1;
		notify(Action.ROTATION);
		return true;
	}
	
	/**
	 * Keeps your rotation when the server teleports you. The position part
	 * of the teleport has to be accepted, or the server would ignore all of
	 * your movement until you accept it.
	 */
	public ClientboundPlayerPositionPacket onTeleport(
		ClientboundPlayerPositionPacket packet)
	{
		LocalPlayer player = MC.player;
		if(player == null)
			return packet;
			
		// The first teleport for a new player places you where you spawn,
		// with your saved rotation. Tracked while disabled too.
		boolean first = player != lastTeleportPlayer;
		lastTeleportPlayer = player;
		if(first || !isEnabled() || !noRotationChanges.isChecked())
			return packet;
		
		PositionMoveRotation target = PositionMoveRotation.calculateAbsolute(
			PositionMoveRotation.of(player), packet.change(),
			packet.relatives());
		if(isSameRotation(target, player.getYRot(), player.getXRot()))
			return packet;
			
		// Setbacks often send back the rotation you sent last, which isn't a
		// new direction, so keep your rotation but don't mention it.
		if(!isSameRotation(target, player.yRotLast, player.xRotLast))
			notify(Action.ROTATION);
		
		// turn by 0 degrees instead
		EnumSet<Relative> relatives =
			EnumSet.of(Relative.Y_ROT, Relative.X_ROT);
		relatives.addAll(packet.relatives());
		PositionMoveRotation change = packet.change();
		return new ClientboundPlayerPositionPacket(packet.id(),
			new PositionMoveRotation(change.position(), change.deltaMovement(),
				0, 0),
			relatives);
	}
	
	/**
	 * Returns true if the game event should be ignored. Only the demo screen
	 * is blocked, the demo hints in the chat are left alone.
	 */
	public boolean shouldIgnoreGameEvent(ClientboundGameEventPacket packet)
	{
		if(!isEnabled() || !noDemoScreen.isChecked())
			return false;
		
		if(packet.getEvent() != ClientboundGameEventPacket.DEMO_EVENT
			|| packet.getParam() != ClientboundGameEventPacket.DEMO_PARAM_INTRO)
			return false;
		
		notify(Action.DEMO);
		return true;
	}
	
	/**
	 * Whether the reducedDebugInfo game rule should be ignored. Your own
	 * "Reduced Debug Info" option in the chat settings still works.
	 */
	public boolean isReducedDebugInfoBlocked()
	{
		return isEnabled() && noReducedDebugInfo.isChecked();
	}
	
	private void updateDebugInfo()
	{
		boolean unlocked = isReducedDebugInfoBlocked();
		if(unlocked == debugInfoUnlocked)
			return;
		
		debugInfoUnlocked = unlocked;
		
		// the F3 screen only checks this when its list of entries is rebuilt
		// (null if the hack is enabled while the game is still starting)
		if(MC.debugEntries != null)
			MC.debugEntries.rebuildCurrentList();
	}
	
	private static boolean isSameRotation(PositionMoveRotation target,
		float yRot, float xRot)
	{
		return Math.abs(Mth.wrapDegrees(target.yRot() - yRot)) < 0.001F
			&& Math.abs(target.xRot() - xRot) < 0.001F;
	}
	
	private void notify(Action action)
	{
		if(!notify.isChecked())
			return;
		
		long now = System.currentTimeMillis();
		Long last = lastNotified.get(action);
		if(last != null && now - last < NOTIFY_COOLDOWN_MS)
			return;
		
		lastNotified.put(action, now);
		ChatUtils.message(action.message);
	}
	
	private enum Action
	{
		SLOT("Slot change ignored."),
		ROTATION("Rotation change ignored."),
		DEMO("Demo screen ignored.");
		
		private final String message;
		
		private Action(String message)
		{
			this.message = message;
		}
	}
}
