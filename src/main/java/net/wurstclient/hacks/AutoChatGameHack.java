/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.regex.Pattern;

import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.ChatInputListener;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.hacks.autochatgame.ChatGameSolver;
import net.wurstclient.hacks.autochatgame.ChatGameSolver.GameType;
import net.wurstclient.hacks.autochatgame.ChatGameSolver.Solution;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;
import net.wurstclient.util.ChatUtils;

/**
 * Answers chat games that look like this, one chat message per line:
 *
 * <pre>
 *                CHAT GAME
 *
 *   The first to unreverse 'sriatS aicacA'
 *       back to the right order wins!
 *
 * </pre>
 *
 * The question can be wrapped over several lines, so the lines between the
 * "CHAT GAME" header and the next empty line are joined back together.
 * Players can't fake the header, since their messages always start with
 * their name.
 *
 * <p>
 * The answer is sent after a delay that's meant to look like a human
 * reading, thinking and typing. If someone else posts the answer first (or
 * the server announces the winner, which also contains it), the answer is
 * dropped.
 */
@SearchTags({"auto chat game", "AutoChatGames", "chat games", "ChatGameSolver",
	"chat game solver"})
public final class AutoChatGameHack extends Hack
	implements ChatInputListener, UpdateListener
{
	private static final int MAX_QUESTION_LINES = 4;
	private static final int MAX_MESSAGE_LENGTH = 256;
	
	private final SliderSetting reactionTime = new SliderSetting(
		"Reaction time", "description.wurst.setting.autochatgame.reaction_time",
		1.5, 0, 5, 0.05, ValueDisplay.DECIMAL.withSuffix("s"));
	
	private final SliderSetting thinkingTime = new SliderSetting(
		"Thinking time", "description.wurst.setting.autochatgame.thinking_time",
		1.5, 0, 10, 0.1, ValueDisplay.DECIMAL.withSuffix("s"));
	
	private final SliderSetting typingSpeed = new SliderSetting("Typing speed",
		"description.wurst.setting.autochatgame.typing_speed", 7, 1, 20, 0.5,
		ValueDisplay.DECIMAL.withSuffix(" chars/s"));
	
	private final SliderSetting skipChance = new SliderSetting("Skip chance",
		"description.wurst.setting.autochatgame.skip_chance", 0.15, 0, 1, 0.01,
		ValueDisplay.PERCENTAGE);
	
	private final Random random = new Random();
	private final ChatGameSolver solver = new ChatGameSolver();
	
	// null while not between a header and the end of its question
	private ArrayList<String> questionLines;
	private ClientPacketListener questionConnection;
	private PendingAnswer pendingAnswer;
	
	// printed in the next tick, since printing to chat from inside a chat
	// event would fire another chat event
	private Runnable deferredMessage;
	
	public AutoChatGameHack()
	{
		super("AutoChatGame");
		setCategory(Category.CHAT);
		addSetting(reactionTime);
		addSetting(thinkingTime);
		addSetting(typingSpeed);
		addSetting(skipChance);
	}
	
	@Override
	protected void onEnable()
	{
		EVENTS.add(ChatInputListener.class, this);
		EVENTS.add(UpdateListener.class, this);
	}
	
	@Override
	protected void onDisable()
	{
		EVENTS.remove(ChatInputListener.class, this);
		EVENTS.remove(UpdateListener.class, this);
		questionLines = null;
		pendingAnswer = null;
		deferredMessage = null;
	}
	
	@Override
	public void onReceivedMessage(ChatInputEvent event)
	{
		String text =
			ChatFormatting.stripFormatting(event.getComponent().getString());
		// AntiSpam adds this to repeated lines, like the empty ones
		text = text.replaceFirst("\\s*\\[x\\d+\\]$", "").strip();
		
		if(text.equalsIgnoreCase("CHAT GAME"))
		{
			questionLines = new ArrayList<>();
			questionConnection = MC.getConnection();
			pendingAnswer = null;
			return;
		}
		
		// don't mix the rest of a question with the chat of another server
		if(MC.getConnection() != questionConnection)
			questionLines = null;
		
		if(questionLines != null)
		{
			// skip the empty line(s) between the header and the question
			if(text.isEmpty() && questionLines.isEmpty())
				return;
			
			if(!text.isEmpty())
				questionLines.add(text);
			
			if(text.isEmpty() || questionLines.size() >= MAX_QUESTION_LINES)
			{
				String question = String.join(" ", questionLines);
				questionLines = null;
				onQuestion(question);
			}
			
			return;
		}
		
		if(pendingAnswer != null && pendingAnswer.isMentionedIn(text))
			pendingAnswer = null;
	}
	
	private void onQuestion(String question)
	{
		Solution solution = solver.solve(question);
		if(solution == null || solution.type() == GameType.UNKNOWN)
		{
			deferredMessage =
				() -> ChatUtils.message("Unknown chat game: " + question);
			return;
		}
		
		// trying to send a message that's too long would disconnect you
		String answer = solution.answer();
		if(answer == null || answer.length() > MAX_MESSAGE_LENGTH)
		{
			deferredMessage =
				() -> ChatUtils.warning("Couldn't solve: " + question);
			return;
		}
		
		// Spigot runs chat messages that start with a slash as commands
		if(answer.isBlank() || answer.startsWith("/"))
			return;
		
		if(random.nextDouble() < skipChance.getValue())
			return;
		
		double seconds = Math.max(0, reactionTime.getValue()) * vary(0.3)
			+ Math.max(0, thinkingTime.getValue()) * solution.type().thinking
				* vary(0.5)
			+ answer.length() / Math.max(0.1, typingSpeed.getValue())
				* vary(0.15);
		
		List<Pattern> mentions = new ArrayList<>();
		mentions.add(wordPattern(answer));
		if(solution.solution() != null)
			mentions.add(wordPattern(solution.solution()));
		
		pendingAnswer = new PendingAnswer(answer, mentions,
			System.nanoTime() + (long)(seconds * 1e9), MC.getConnection());
	}
	
	@Override
	public void onUpdate()
	{
		if(deferredMessage != null)
		{
			deferredMessage.run();
			deferredMessage = null;
		}
		
		if(pendingAnswer == null || System.nanoTime() < pendingAnswer.sendTime)
			return;
		
		// drop the answer if you've joined another server in the meantime
		ClientPacketListener connection = MC.getConnection();
		if(connection != null && connection == pendingAnswer.connection)
			connection.sendChat(pendingAnswer.answer);
		pendingAnswer = null;
	}
	
	/**
	 * A random factor between 1 - spread and 1 + spread.
	 */
	private double vary(double spread)
	{
		return 1 + (random.nextDouble() * 2 - 1) * spread;
	}
	
	/**
	 * Matches the text as a whole word, so that an answer of "17" isn't
	 * found in "117".
	 */
	private static Pattern wordPattern(String text)
	{
		return Pattern.compile(
			"(?<![\\p{L}\\p{N}])" + Pattern.quote(text) + "(?![\\p{L}\\p{N}])",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	}
	
	private record PendingAnswer(String answer, List<Pattern> mentions,
		long sendTime, ClientPacketListener connection)
	{
		private boolean isMentionedIn(String message)
		{
			return mentions.stream().anyMatch(p -> p.matcher(message).find());
		}
	}
}
