/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks.autochatgame;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.resources.language.ClientLanguage;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.wurstclient.WurstClient;

/**
 * The words that chat games are made of: the English names of all items,
 * blocks and mobs. These always come from en_us, no matter which language
 * the client is set to, since that's what the server uses. Names made from
 * the IDs (like "Jack O Lantern") are included too, since that's how plugins
 * often turn Bukkit's material names into words.
 */
public final class ChatGameDictionary
{
	private List<String> names;
	private HashMap<String, List<String>> namesByLetters;
	
	/**
	 * Finds the name that has the same letters as the scrambled text. If more
	 * than one name fits, prefers the one whose words line up with the
	 * scrambled words, in case only the letters within each word were
	 * shuffled.
	 */
	@Nullable
	public String unscramble(String scrambled)
	{
		load();
		List<String> candidates = namesByLetters.get(letterKey(scrambled));
		if(candidates == null)
			return null;
		
		List<String> scrambledWords = wordKeys(scrambled);
		List<Integer> scrambledLengths = wordLengths(scrambled);
		String best = null;
		int bestScore = Integer.MIN_VALUE;
		for(String candidate : candidates)
		{
			int score = 0;
			if(wordKeys(candidate).equals(scrambledWords))
				score += 2;
			else if(wordLengths(candidate).equals(scrambledLengths))
				score += 1;
				
			// if it happens to be scrambled into itself, there's probably a
			// better match
			if(candidate.equalsIgnoreCase(scrambled))
				score -= 3;
			
			if(score > bestScore)
			{
				best = candidate;
				bestScore = score;
			}
		}
		
		return best;
	}
	
	/**
	 * Finds the name that has the same words as the shuffled text, in any
	 * order. Falls back to {@link #unscramble(String)} if no name has exactly
	 * these words.
	 */
	@Nullable
	public String unshuffle(String shuffled)
	{
		load();
		List<String> candidates = namesByLetters.get(letterKey(shuffled));
		if(candidates == null)
			return null;
		
		List<String> words = sortedWords(shuffled);
		for(String candidate : candidates)
			if(sortedWords(candidate).equals(words))
				return candidate;
			
		return unscramble(shuffled);
	}
	
	/**
	 * Finds the first name that fits the pattern, where '_' and '*' stand for
	 * any letter or digit.
	 */
	@Nullable
	public String fillIn(String pattern)
	{
		load();
		for(String name : names)
			if(fits(pattern, name))
				return name;
			
		return null;
	}
	
	public static boolean isBlank(char c)
	{
		return c == '_' || c == '*';
	}
	
	private static boolean fits(String pattern, String name)
	{
		if(pattern.length() != name.length())
			return false;
		
		for(int i = 0; i < pattern.length(); i++)
		{
			char p = pattern.charAt(i);
			char n = name.charAt(i);
			if(isBlank(p) ? !Character.isLetterOrDigit(n)
				: Character.toLowerCase(p) != Character.toLowerCase(n))
				return false;
		}
		
		return true;
	}
	
	private void load()
	{
		if(names != null)
			return;
		
		Language english = ClientLanguage.loadFrom(
			WurstClient.MC.getResourceManager(), List.of("en_us"), false);
		
		// in order of how likely they are to be the answer
		LinkedHashSet<String> set = new LinkedHashSet<>();
		for(Item item : BuiltInRegistries.ITEM)
			addTranslated(set, english, item.getDescriptionId());
		for(Block block : BuiltInRegistries.BLOCK)
			addTranslated(set, english, block.getDescriptionId());
		for(EntityType<?> type : BuiltInRegistries.ENTITY_TYPE)
			addTranslated(set, english, type.getDescriptionId());
		for(Identifier id : BuiltInRegistries.ITEM.keySet())
			set.add(nameFromId(id.getPath()));
		for(Identifier id : BuiltInRegistries.ENTITY_TYPE.keySet())
			set.add(nameFromId(id.getPath()));
		
		names = List.copyOf(set);
		namesByLetters = new HashMap<>();
		for(String name : names)
			namesByLetters
				.computeIfAbsent(letterKey(name), k -> new ArrayList<>())
				.add(name);
	}
	
	private static void addTranslated(LinkedHashSet<String> set,
		Language language, String key)
	{
		if(language.has(key))
			set.add(language.getOrDefault(key));
	}
	
	private static String nameFromId(String path)
	{
		StringBuilder sb = new StringBuilder();
		for(String word : path.split("_"))
		{
			if(word.isEmpty())
				continue;
			
			if(!sb.isEmpty())
				sb.append(' ');
			sb.append(Character.toUpperCase(word.charAt(0)))
				.append(word.substring(1));
		}
		
		return sb.toString();
	}
	
	/**
	 * The letters and digits of the text, in lowercase and sorted, so that
	 * all anagrams of a text have the same key.
	 */
	private static String letterKey(String text)
	{
		char[] chars = text.toLowerCase(Locale.ROOT).chars()
			.filter(Character::isLetterOrDigit).collect(StringBuilder::new,
				StringBuilder::appendCodePoint, StringBuilder::append)
			.toString().toCharArray();
		Arrays.sort(chars);
		return new String(chars);
	}
	
	private static List<String> wordKeys(String text)
	{
		return Arrays.stream(text.trim().split("\\s+"))
			.map(ChatGameDictionary::letterKey).toList();
	}
	
	private static List<String> sortedWords(String text)
	{
		return Arrays.stream(text.trim().split("\\s+"))
			.map(w -> w.toLowerCase(Locale.ROOT)).sorted().toList();
	}
	
	private static List<Integer> wordLengths(String text)
	{
		return Arrays.stream(text.trim().split("\\s+")).map(String::length)
			.toList();
	}
}
