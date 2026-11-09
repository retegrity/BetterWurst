/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks.autochatgame;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jetbrains.annotations.Nullable;

/**
 * Solves questions like "The first to solve '30 - 13' wins!" or "The first
 * to unreverse 'sriatS aicacA' back to the right order wins!".
 */
public final class ChatGameSolver
{
	// lazy verb, so it stops at the first quote; greedy text, so it goes up
	// to the last quote, in case the text has an apostrophe in it
	private static final Pattern QUESTION = Pattern
		.compile("The first to (.+?) '(.+)'.*wins!?", Pattern.CASE_INSENSITIVE);
	
	private final ChatGameDictionary dictionary = new ChatGameDictionary();
	
	/**
	 * Returns null if the question doesn't look like a chat game at all.
	 */
	@Nullable
	public Solution solve(String question)
	{
		Matcher m = QUESTION.matcher(question);
		if(!m.find())
			return null;
		
		String verb = m.group(1).toLowerCase(Locale.ROOT);
		String text = m.group(2);
		GameType type = getType(verb, text);
		
		return switch(type)
		{
			case TYPE -> new Solution(type, text, text);
			case UNREVERSE ->
			{
				String answer = new StringBuilder(text).reverse().toString();
				yield new Solution(type, answer, answer);
			}
			case UNSHUFFLE ->
			{
				// reversing the whole text also reverses the word order, but
				// that doesn't matter here, since the words are shuffled
				String words = verb.contains("reverse")
					? new StringBuilder(text).reverse().toString() : text;
				String answer = dictionary.unshuffle(words);
				yield new Solution(type, answer, answer);
			}
			case SOLVE ->
			{
				String answer = solveMath(text);
				yield new Solution(type, answer, answer);
			}
			case UNSCRAMBLE ->
			{
				String answer = dictionary.unscramble(text);
				yield new Solution(type, answer, answer);
			}
			case MISSING_LETTERS ->
			{
				String name = dictionary.fillIn(text);
				yield new Solution(type,
					name == null ? null : getMissingLetters(text, name), name);
			}
			case UNKNOWN -> new Solution(type, null, null);
		};
	}
	
	private static GameType getType(String verb, String text)
	{
		// first, since the verb could also be something like "type the
		// missing letters in"
		if(text.chars().anyMatch(c -> ChatGameDictionary.isBlank((char)c))
			|| verb.contains("missing") || verb.contains("fill"))
			return GameType.MISSING_LETTERS;
		
		// before "reverse", since there's "unshuffle & unreverse"
		if(verb.contains("shuffle"))
			return GameType.UNSHUFFLE;
		if(verb.contains("reverse"))
			return GameType.UNREVERSE;
		if(verb.contains("scramble"))
			return GameType.UNSCRAMBLE;
		if(verb.contains("solve") || verb.contains("calculate"))
			return GameType.SOLVE;
		if(verb.contains("type"))
			return GameType.TYPE;
		
		return GameType.UNKNOWN;
	}
	
	/**
	 * Only the letters that were left out, with a space between the words,
	 * so "D__mo_d S__r_" and "Diamond Sword" give "ian wod".
	 */
	private static String getMissingLetters(String pattern, String name)
	{
		ArrayList<String> words = new ArrayList<>();
		StringBuilder word = new StringBuilder();
		for(int i = 0; i < pattern.length(); i++)
		{
			char c = pattern.charAt(i);
			if(ChatGameDictionary.isBlank(c))
				word.append(name.charAt(i));
			else if(Character.isWhitespace(c) && !word.isEmpty())
			{
				words.add(word.toString());
				word.setLength(0);
			}
		}
		
		if(!word.isEmpty())
			words.add(word.toString());
		
		return String.join(" ", words);
	}
	
	@Nullable
	static String solveMath(String text)
	{
		String expression = text.replaceAll("=\\s*\\??\\s*$", "")
			.replaceAll("(?<=\\d),(?=\\d{3})", "").replaceAll("[xX×·]", "*")
			.replace('÷', '/').replace('−', '-');
		
		double result;
		try
		{
			result = new MathParser(expression).parse();
			
		}catch(IllegalArgumentException e)
		{
			return null;
		}
		
		if(!Double.isFinite(result))
			return null;
		
		double rounded = Math.rint(result);
		if(Math.abs(result - rounded) < 1e-9 && Math.abs(rounded) < 1e15)
			return Long.toString((long)rounded);
		
		return new BigDecimal(result).setScale(2, RoundingMode.HALF_UP)
			.stripTrailingZeros().toPlainString();
	}
	
	public static enum GameType
	{
		TYPE(0),
		UNREVERSE(1),
		UNSHUFFLE(1.5),
		SOLVE(1),
		UNSCRAMBLE(2),
		MISSING_LETTERS(1.5),
		UNKNOWN(0);
		
		/**
		 * How much harder than average this game is to solve in your head,
		 * as a multiplier for the thinking time.
		 */
		public final double thinking;
		
		private GameType(double thinking)
		{
			this.thinking = thinking;
		}
	}
	
	/**
	 * @param answer
	 *            What to send, or null if it couldn't be solved.
	 * @param solution
	 *            The full solution, which the server and the other players
	 *            will probably mention once someone has solved it. Differs
	 *            from the answer for missing letters.
	 */
	public record Solution(GameType type, @Nullable String answer,
		@Nullable String solution)
	{}
	
	/**
	 * A small recursive descent parser for + - * / % ^ and brackets. No eval,
	 * since the text comes from the server.
	 */
	private static final class MathParser
	{
		private final String s;
		private int pos;
		
		private MathParser(String s)
		{
			this.s = s;
		}
		
		private double parse()
		{
			double value = expression();
			skipSpaces();
			if(pos < s.length())
				throw new IllegalArgumentException();
			return value;
		}
		
		private double expression()
		{
			double value = term();
			while(true)
				if(eat('+'))
					value += term();
				else if(eat('-'))
					value -= term();
				else
					return value;
		}
		
		private double term()
		{
			double value = unary();
			while(true)
				if(eat('*'))
					value *= unary();
				else if(eat('/'))
					value /= unary();
				else if(eat('%'))
					value %= unary();
				else
					return value;
		}
		
		private double unary()
		{
			if(eat('-'))
				return -unary();
			if(eat('+'))
				return unary();
			return power();
		}
		
		private double power()
		{
			double base = primary();
			if(eat('^'))
				return Math.pow(base, unary());
			return base;
		}
		
		private double primary()
		{
			if(eat('('))
			{
				double value = expression();
				if(!eat(')'))
					throw new IllegalArgumentException();
				return value;
			}
			
			skipSpaces();
			int start = pos;
			while(pos < s.length()
				&& (Character.isDigit(s.charAt(pos)) || s.charAt(pos) == '.'))
				pos++;
			
			if(start == pos)
				throw new IllegalArgumentException();
			
			try
			{
				return Double.parseDouble(s.substring(start, pos));
				
			}catch(NumberFormatException e)
			{
				throw new IllegalArgumentException(e);
			}
		}
		
		private boolean eat(char c)
		{
			skipSpaces();
			if(pos < s.length() && s.charAt(pos) == c)
			{
				pos++;
				return true;
			}
			
			return false;
		}
		
		private void skipSpaces()
		{
			while(pos < s.length() && Character.isWhitespace(s.charAt(pos)))
				pos++;
		}
	}
}
