/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.util;

public enum MathUtils
{
	;
	
	public static boolean isInteger(String s)
	{
		try
		{
			Integer.parseInt(s);
			return true;
			
		}catch(NumberFormatException e)
		{
			return false;
		}
	}
	
	public static boolean isDouble(String s)
	{
		try
		{
			Double.parseDouble(s);
			return true;
			
		}catch(NumberFormatException e)
		{
			return false;
		}
	}
	
	/**
	 * Like the old {@code Mth.clamp()}, which 26.4 removed. Unlike
	 * {@link Math#clamp(float, float, float)}, this doesn't throw if min is
	 * bigger than max, which can happen with typed-in slider values.
	 */
	public static float clamp(float value, float min, float max)
	{
		return value < min ? min : Math.min(value, max);
	}
	
	public static double clamp(double value, double min, double max)
	{
		return value < min ? min : Math.min(value, max);
	}
}
