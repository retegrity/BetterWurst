/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.altmanager;

import java.util.Objects;
import java.util.UUID;

import com.google.gson.JsonObject;

/**
 * A premium account that was added through a browser login (see
 * {@link BrowserLoginManager}). Instead of an email and password, it stores the
 * serialized MinecraftAuth session (refresh token and cached tokens), so it can
 * silently log back in without asking the user to sign in again.
 */
public final class MicrosoftAlt extends Alt
{
	private final UUID uuid;
	private String name;
	private JsonObject authManagerJson;
	
	/**
	 * @param uuid
	 *            The account's UUID. Used as the stable storage key. Cannot be
	 *            null.
	 * @param name
	 *            The account's Minecraft name. Cannot be null or empty (a
	 *            browser-login alt is only created after a successful login).
	 * @param authManagerJson
	 *            The serialized MinecraftAuth session. Cannot be null.
	 * @param favorite
	 *            Whether or not the Alt is marked as a favorite.
	 */
	public MicrosoftAlt(UUID uuid, String name, JsonObject authManagerJson,
		boolean favorite)
	{
		super(favorite);
		
		if(name == null || name.isEmpty())
			throw new IllegalArgumentException();
		
		this.uuid = Objects.requireNonNull(uuid);
		this.name = name;
		this.authManagerJson = Objects.requireNonNull(authManagerJson);
	}
	
	@Override
	public void login() throws LoginException
	{
		BrowserLoginManager.Session session =
			BrowserLoginManager.loginFromJson(authManagerJson);
		
		BrowserLoginManager.apply(session);
		
		// Keep the name and the (possibly refreshed) session up to date so the
		// saved token doesn't go stale.
		name = session.name();
		authManagerJson = session.authManagerJson();
	}
	
	@Override
	public void exportAsJson(JsonObject json)
	{
		JsonObject jsonAlt = new JsonObject();
		jsonAlt.addProperty("name", name);
		jsonAlt.add("authManager", authManagerJson);
		jsonAlt.addProperty("starred", isFavorite());
		json.add(uuid.toString(), jsonAlt);
	}
	
	@Override
	public String exportAsTXT()
	{
		// Deliberately doesn't export the token, since the TXT file is not
		// encrypted. The account can only be re-added through a browser login.
		return name;
	}
	
	@Override
	public String getName()
	{
		return name;
	}
	
	@Override
	public String getDisplayName()
	{
		return name;
	}
	
	public UUID getUuid()
	{
		return uuid;
	}
	
	@Override
	public int hashCode()
	{
		return Objects.hash(uuid);
	}
	
	@Override
	public boolean equals(Object obj)
	{
		if(this == obj)
			return true;
		
		if(!(obj instanceof MicrosoftAlt other))
			return false;
		
		return Objects.equals(uuid, other.uuid);
	}
}
