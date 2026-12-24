/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.ChatInputListener;
import net.wurstclient.events.ChatInputListener.ChatInputEvent;
import net.wurstclient.events.PacketInputListener;
import net.wurstclient.events.RenderListener;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.hacks.detector.HiddenPlayerFinder;
import net.wurstclient.hacks.detector.WorldClues.BlockChange;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;
import net.wurstclient.settings.TextFieldSetting;
import net.wurstclient.util.ChatUtils;

@SearchTags({"detector", "vanish", "vanish detector", "gamemode spy"})
public final class DetectorHack extends Hack implements UpdateListener,
	ChatInputListener, PacketInputListener, RenderListener
{
	// ---------------------------------------------------------------
	// Settings
	// ---------------------------------------------------------------
	
	private final SliderSetting vanishDelay = new SliderSetting("Vanish delay",
		"How many ticks a player has to be missing from the tab list\n"
			+ "before they're flagged as vanished rather than lagging.\n"
			+ "Raise this on servers with unstable tablist updates.",
		40, 10, 200, 5, ValueDisplay.INTEGER.withSuffix(" ticks"));
	
	private final SliderSetting minPresence =
		new SliderSetting("Minimum presence",
			"How many ticks a player has to have been in the tab list\n"
				+ "before Detector will track them for vanishing at all.\n"
				+ "Filters out fake/NPC players that briefly flicker into\n"
				+ "the tab list and then disappear (a known vanilla bug on\n"
				+ "some servers), since those would otherwise get reported\n"
				+ "as \"vanished\" every time they blip out.",
			30, 0, 200, 5, ValueDisplay.INTEGER.withSuffix(" ticks"));
	
	private final CheckboxSetting customJoinLeaveMessages = new CheckboxSetting(
		"Use custom join/leave patterns",
		"Enable this if the server replaces the vanilla join/leave\n"
			+ "messages with its own format. Otherwise Detector only\n"
			+ "recognises the vanilla \"X joined/left the game\" messages,\n"
			+ "which means it will misreport real leaves as vanishes.",
		false);
	
	private final TextFieldSetting leavePattern = new TextFieldSetting(
		"Leave message pattern",
		"Pattern for the server's leave message. Use {player} as a\n"
			+ "placeholder for the player's name, e.g. \"[-] {player}\".\n"
			+ "Only used when the setting above is enabled.",
		"[-] {player}");
	
	private final TextFieldSetting joinPattern = new TextFieldSetting(
		"Join message pattern",
		"Pattern for the server's join message. Use {player} as a\n"
			+ "placeholder for the player's name, e.g. \"[+] {player}\".\n"
			+ "Only used when the setting above is enabled.",
		"[+] {player}");
	
	private final CheckboxSetting detectGamemodeChanges =
		new CheckboxSetting("Detect gamemode changes",
			"Announces in chat when a player's gamemode changes, read\n"
				+ "straight from the tab list's PlayerInfo updates.",
			true);
	
	private final CheckboxSetting findHiddenPlayers = new CheckboxSetting(
		"Find hidden players (experimental)",
		"Watches packets for players that the server is hiding from you,\n"
			+ "like vanished staff, and shows where they are with a red box.\n"
			+ "Only works if the server leaks them, and can give false alarms.",
		false);
	
	private final HiddenPlayerFinder hiddenPlayerFinder =
		new HiddenPlayerFinder();
	
	// ---------------------------------------------------------------
	// Vanish / gamemode tracking state
	// ---------------------------------------------------------------
	
	private final Map<UUID, TrackedPlayer> tracked = new HashMap<>();
	private final Map<UUID, String> vanished = new HashMap<>();
	private final ArrayList<NameMessage> leaveMessages = new ArrayList<>();
	private final ArrayList<NameMessage> joinMessages = new ArrayList<>();
	
	private ClientPacketListener connection;
	private int tickCounter;
	
	// join and leave messages only explain what happens this many ticks
	// later, so that an old one doesn't hide a real vanish
	private static final int MESSAGE_LIFETIME = 100;
	private static final String PLACEHOLDER = "{player}";
	private String checkedPatterns;
	
	public DetectorHack()
	{
		super("Detector");
		setCategory(Category.RENDER);
		
		addSetting(vanishDelay);
		addSetting(minPresence);
		addSetting(customJoinLeaveMessages);
		addSetting(joinPattern);
		addSetting(leavePattern);
		addSetting(detectGamemodeChanges);
		addSetting(findHiddenPlayers);
	}
	
	@Override
	protected void onEnable()
	{
		resetPlayers();
		connection = null;
		checkedPatterns = null;
		hiddenPlayerFinder.reset();
		
		EVENTS.add(UpdateListener.class, this);
		EVENTS.add(ChatInputListener.class, this);
		EVENTS.add(PacketInputListener.class, this);
		EVENTS.add(RenderListener.class, this);
	}
	
	@Override
	protected void onDisable()
	{
		resetPlayers();
		connection = null;
		EVENTS.remove(UpdateListener.class, this);
		EVENTS.remove(ChatInputListener.class, this);
		EVENTS.remove(PacketInputListener.class, this);
		EVENTS.remove(RenderListener.class, this);
	}
	
	// =================================================================
	// Hidden players
	// =================================================================
	
	@Override
	public void onReceivedPacket(PacketInputEvent event)
	{
		// always, so that it knows which entities you have when the setting
		// gets turned on
		hiddenPlayerFinder.onPacket(event.getPacket());
	}
	
	public boolean isFindingHiddenPlayers()
	{
		return isEnabled() && findHiddenPlayers.isChecked();
	}
	
	/**
	 * Called right before the client applies block changes from the server.
	 */
	public void beforeBlockChanges(List<BlockChange> changes)
	{
		if(MC.level != null)
			hiddenPlayerFinder.getWorldClues().onBlockChanges(MC.level,
				changes);
	}
	
	/**
	 * Called right before the client applies a block event from the server.
	 */
	public void beforeBlockEvent(BlockPos pos, Block block, int type, int data)
	{
		if(MC.level != null)
			hiddenPlayerFinder.getWorldClues().onBlockEvent(MC.level, pos,
				block, type, data);
	}
	
	@Override
	public void onRender(PoseStack matrixStack, float partialTicks)
	{
		if(findHiddenPlayers.isChecked())
			hiddenPlayerFinder.onRender(matrixStack);
	}
	
	// =================================================================
	// 1 & 2: tablist vanish detection + gamemode change detection
	// =================================================================
	
	@Override
	public void onUpdate()
	{
		tickCounter++;
		if(MC.player == null || MC.player.connection == null)
			return;
		
		if(findHiddenPlayers.isChecked())
			hiddenPlayerFinder.onUpdate();
		else
			hiddenPlayerFinder.clearSightings();
		
		// everyone from the last server is gone, but hasn't vanished
		if(connection != MC.player.connection)
		{
			resetPlayers();
			connection = MC.player.connection;
		}
		
		checkPatterns();
		leaveMessages.removeIf(this::isTooOld);
		joinMessages.removeIf(this::isTooOld);
		
		for(PlayerInfo info : connection.getOnlinePlayers())
			updatePlayer(info);
		
		tracked.entrySet()
			.removeIf(e -> connection.getPlayerInfo(e.getKey()) == null
				&& shouldForget(e.getKey(), e.getValue()));
	}
	
	private void updatePlayer(PlayerInfo info)
	{
		UUID uuid = info.getProfile().id();
		String name = info.getProfile().name();
		GameType gameMode = info.getGameMode();
		
		TrackedPlayer player = tracked.get(uuid);
		if(player == null)
		{
			if(!vanished.containsKey(uuid) && isNpc(info))
				return;
			
			tracked.put(uuid, new TrackedPlayer(name, gameMode, tickCounter));
			leaveMessages.removeIf(m -> m.isAbout(name));
			
			// otherwise they left without a message and joined again
			if(vanished.remove(uuid) != null
				&& joinMessages.stream().noneMatch(m -> m.isAbout(name)))
				ChatUtils.message(name + " has unvanished.");
			
			return;
		}
		
		player.missingSince = -1;
		if(detectGamemodeChanges.isChecked() && player.gameMode != gameMode)
			ChatUtils.message(name + " changed their gamemode from "
				+ formatGameMode(player.gameMode) + " to "
				+ formatGameMode(gameMode) + ".");
		
		player.gameMode = gameMode;
	}
	
	/**
	 * NPC plugins add their NPCs to the tab list too, since the game needs that
	 * to show their skins. Many take them off again after a while, which would
	 * look like a player vanishing.
	 */
	private boolean isNpc(PlayerInfo info)
	{
		if(AntiBotHack.isNpcProfile(info.getProfile()))
			return true;
			
		// Most NPCs are marked as hidden, so you don't see them when you open
		// the tab list. Some servers hide everyone to show a custom list, but
		// then you're hidden too.
		Collection<PlayerInfo> listed = connection.getListedOnlinePlayers();
		PlayerInfo self = connection.getPlayerInfo(MC.player.getUUID());
		return self != null && listed.contains(self) && !listed.contains(info);
	}
	
	/**
	 * Called every tick for players who are missing from the tab list.
	 * Returns true if there's nothing left to find out about them.
	 */
	private boolean shouldForget(UUID uuid, TrackedPlayer player)
	{
		if(player.missingSince == -1)
		{
			// Hasn't been present long enough to count as a real player -
			// most likely a fake/NPC player briefly flickering in the tab
			// list. Drop it silently, no message, no vanish tracking.
			if(tickCounter - player.firstSeen < minPresence.getValueI())
				return true;
			
			player.missingSince = tickCounter;
		}
		
		if(leaveMessages.removeIf(m -> m.isAbout(player.name)))
			return true;
		
		if(tickCounter - player.missingSince < vanishDelay.getValueI())
			return false;
			
		// A vanished player disappears from the world too. NPCs stay where
		// they are.
		if(MC.level.getPlayerByUUID(uuid) != null)
			return true;
		
		vanished.put(uuid, player.name);
		ChatUtils.message(player.name + " has vanished.");
		return true;
	}
	
	private void resetPlayers()
	{
		tracked.clear();
		vanished.clear();
		leaveMessages.clear();
		joinMessages.clear();
	}
	
	private String formatGameMode(GameType gm)
	{
		return gm == null ? "unknown" : gm.getShortDisplayName().getString();
	}
	
	// =================================================================
	// Join/leave message matching
	// =================================================================
	
	@Override
	public void onReceivedMessage(ChatInputEvent event)
	{
		Component message = event.getComponent();
		
		String left = findPlayer(message, "multiplayer.player.left",
			"{player} left the game", leavePattern);
		if(left != null)
			leaveMessages.add(new NameMessage(left, tickCounter));
		
		String joined = findPlayer(message, "multiplayer.player.joined",
			"{player} joined the game", joinPattern);
		if(joined != null)
			joinMessages.add(new NameMessage(joined, tickCounter));
	}
	
	/**
	 * Returns who the join or leave message is about, or null if it's a
	 * different message.
	 */
	private String findPlayer(Component message, String vanillaKey,
		String vanillaPattern, TextFieldSetting customPattern)
	{
		// vanilla's message, which is shown in the language of your game
		String name = findTranslatedPlayer(message, vanillaKey);
		if(name != null)
			return name;
		
		// servers with plugins can send the same message as normal text
		String text = ChatFormatting.stripFormatting(message.getString());
		name = matchPattern(vanillaPattern, text);
		if(name != null || !customJoinLeaveMessages.isChecked())
			return name;
		
		return matchPattern(customPattern.getValue(), text);
	}
	
	private String findTranslatedPlayer(Component message, String key)
	{
		// there's also "multiplayer.player.joined.renamed"
		if(message.getContents() instanceof TranslatableContents contents
			&& contents.getKey().startsWith(key)
			&& contents.getArgs().length > 0)
			return contents.getArgs()[0] instanceof Component name
				? name.getString() : String.valueOf(contents.getArgs()[0]);
		
		// other hacks can add text around the message
		for(Component sibling : message.getSiblings())
		{
			String name = findTranslatedPlayer(sibling, key);
			if(name != null)
				return name;
		}
		
		return null;
	}
	
	private String matchPattern(String pattern, String text)
	{
		// can't tell who the message is about
		if(!pattern.contains(PLACEHOLDER))
			return null;
		
		String regex =
			Arrays.stream(pattern.split(Pattern.quote(PLACEHOLDER), -1))
				.map(Pattern::quote).collect(Collectors.joining("(.+)"));
		Matcher matcher = Pattern.compile(regex).matcher(text);
		return matcher.matches() ? matcher.group(1) : null;
	}
	
	/**
	 * Warns you once about patterns that can't work.
	 */
	private void checkPatterns()
	{
		String patterns = customJoinLeaveMessages.isChecked()
			? leavePattern.getValue() + "\n" + joinPattern.getValue() : null;
		if(Objects.equals(patterns, checkedPatterns))
			return;
		
		checkedPatterns = patterns;
		if(patterns == null)
			return;
		
		if(!leavePattern.getValue().contains(PLACEHOLDER)
			|| !joinPattern.getValue().contains(PLACEHOLDER))
			ChatUtils.warning("Detector's join and leave message patterns only"
				+ " work with " + PLACEHOLDER + " in them.");
	}
	
	private boolean isTooOld(NameMessage message)
	{
		return tickCounter - message.tick > MESSAGE_LIFETIME;
	}
	
	private static final class TrackedPlayer
	{
		private final String name;
		private final int firstSeen;
		private GameType gameMode;
		
		// -1 while they're in the tab list
		private int missingSince = -1;
		
		private TrackedPlayer(String name, GameType gameMode, int firstSeen)
		{
			this.name = name;
			this.gameMode = gameMode;
			this.firstSeen = firstSeen;
		}
	}
	
	/**
	 * A join or leave message, with the name the way it was shown.
	 */
	private record NameMessage(String shownName, int tick)
	{
		private NameMessage
		{
			shownName = ChatFormatting.stripFormatting(shownName);
		}
		
		/**
		 * The shown name can also have a rank or team prefix.
		 */
		private boolean isAbout(String name)
		{
			return Pattern
				.compile("(?<![A-Za-z0-9_])" + Pattern.quote(name)
					+ "(?![A-Za-z0-9_])", Pattern.CASE_INSENSITIVE)
				.matcher(shownName).find();
		}
	}
}
