/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.altmanager;

import java.io.IOException;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import com.google.gson.JsonObject;

import net.lenni0451.commons.httpclient.HttpClient;
import net.minecraft.client.User;
import net.raphimc.minecraftauth.MinecraftAuth;
import net.raphimc.minecraftauth.java.JavaAuthManager;
import net.raphimc.minecraftauth.java.model.MinecraftProfile;
import net.raphimc.minecraftauth.java.model.MinecraftToken;
import net.raphimc.minecraftauth.msa.data.MsaConstants;
import net.raphimc.minecraftauth.msa.model.MsaApplicationConfig;
import net.raphimc.minecraftauth.msa.model.MsaDeviceCode;
import net.raphimc.minecraftauth.msa.service.impl.DeviceCodeMsaAuthService;
import net.wurstclient.WurstClient;

/**
 * Logs in to Microsoft / premium accounts through a real browser, using the
 * <a href="https://github.com/RaphiMC/MinecraftAuth">MinecraftAuth</a> library
 * for the full Microsoft -&gt; Xbox Live -&gt; XSTS -&gt; Minecraft token
 * exchange. Unlike the old username/password scraper in
 * {@link MicrosoftLoginManager}, this supports 2FA, passkeys and Microsoft's
 * identity-verification challenges, because the user signs in in their own
 * browser.
 *
 * <p>
 * The whole {@link JavaAuthManager} state (the MSA refresh token plus the
 * cached Xbox/Minecraft tokens and the device identity) is serialized into the
 * alt so that the session can be restored later without signing in again.
 */
public enum BrowserLoginManager
{
	;
	
	// The official Minecraft (Java Edition) launcher application. Microsoft
	// accepts its device-code and browser flows for Minecraft authentication.
	private static final MsaApplicationConfig APPLICATION_CONFIG =
		new MsaApplicationConfig(MsaConstants.JAVA_TITLE_ID,
			MsaConstants.SCOPE_TITLE_AUTH);
	
	/**
	 * Starts a device-code login. {@code onDeviceCode} is called once with the
	 * verification link the user has to open; this method then blocks until the
	 * user finishes signing in, the code expires, or the thread is interrupted.
	 * Must not be called on the render thread.
	 */
	public static Session deviceCodeLogin(Consumer<MsaDeviceCode> onDeviceCode)
		throws LoginException
	{
		try
		{
			HttpClient http = MinecraftAuth.createHttpClient();
			JavaAuthManager authManager = JavaAuthManager.create(http)
				.msaApplicationConfig(APPLICATION_CONFIG)
				.login(DeviceCodeMsaAuthService::new, onDeviceCode);
			
			return resolve(authManager);
			
		}catch(InterruptedException e)
		{
			Thread.currentThread().interrupt();
			throw new LoginException("Login cancelled.", e);
			
		}catch(IOException | RuntimeException
			| java.util.concurrent.TimeoutException e)
		{
			throw new LoginException("Microsoft login failed: " + e, e);
		}
	}
	
	/**
	 * Restores a session from a previously saved {@link JavaAuthManager} state
	 * and refreshes its tokens. Must not be called on the render thread if the
	 * tokens have expired, since it may hit the network.
	 */
	public static Session loginFromJson(JsonObject authManagerJson)
		throws LoginException
	{
		try
		{
			HttpClient http = MinecraftAuth.createHttpClient();
			JavaAuthManager authManager =
				JavaAuthManager.fromJson(http, authManagerJson);
			
			return resolve(authManager);
			
		}catch(IOException | RuntimeException e)
		{
			throw new LoginException("Microsoft login failed: " + e, e);
		}
	}
	
	private static Session resolve(JavaAuthManager authManager)
		throws IOException
	{
		MinecraftToken token = authManager.getMinecraftToken().getUpToDate();
		MinecraftProfile profile =
			authManager.getMinecraftProfile().getUpToDate();
		JsonObject json = JavaAuthManager.toJson(authManager);
		
		return new Session(profile.getId(), profile.getName(), token.getToken(),
			json);
	}
	
	/**
	 * Applies the given session as the active Wurst user.
	 */
	public static void apply(Session session)
	{
		User user = new User(session.name(), session.uuid(), session.mcToken(),
			Optional.empty(), Optional.empty());
		
		WurstClient.IMC.setWurstUser(user);
	}
	
	/**
	 * The result of a successful login: the account's UUID, name, Minecraft
	 * access token, and the (possibly refreshed) auth-manager state to save.
	 */
	public record Session(UUID uuid, String name, String mcToken,
		JsonObject authManagerJson)
	{}
}
