/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.util;

import java.io.IOException;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

public enum FileUtils
{
	;
	
	/**
	 * Same as {@link Path#resolve(String)}, but throws an
	 * {@link IOException} if the file name contains characters that aren't
	 * allowed, e.g. a question mark on Windows.
	 */
	public static Path resolve(Path folder, String fileName) throws IOException
	{
		try
		{
			return folder.resolve(fileName);
			
		}catch(InvalidPathException e)
		{
			throw new IOException("Invalid file name: " + e.getMessage(), e);
		}
	}
}
