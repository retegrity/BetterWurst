/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.serverfinder;

import java.net.UnknownHostException;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.EventLoopGroupHolder;
import net.minecraft.util.Util;
import net.wurstclient.WurstClient;

public class WurstServerPinger
{
	private static final AtomicInteger threadNumber = new AtomicInteger(0);
	private static final int RESPONSE_TIMEOUT = 5000;
	
	private ServerData server;
	private volatile boolean done;
	private volatile boolean working;
	
	public void ping(String ip)
	{
		ping(ip, 25565);
	}
	
	public void ping(String ip, int port)
	{
		server = new ServerData("", ip + ":" + port, Type.OTHER);
		
		new Thread(() -> pingInCurrentThread(ip, port),
			"BetterWurst Server Pinger #" + threadNumber.incrementAndGet())
				.start();
	}
	
	private void pingInCurrentThread(String ip, int port)
	{
		ServerStatusPinger pinger = new ServerStatusPinger();
		System.out.println("Pinging " + ip + ":" + port + "...");
		
		try
		{
			pinger.pingServer(server, () -> {}, () -> {}, EventLoopGroupHolder
				.remote(WurstClient.MC.options.useNativeTransport()));
			working = waitForResponse(pinger);
			System.out.println("Ping " + (working ? "successful" : "failed")
				+ ": " + ip + ":" + port);
			
		}catch(UnknownHostException e)
		{
			System.out.println("Unknown host: " + ip + ":" + port);
			
		}catch(Exception e2)
		{
			System.out.println("Ping failed: " + ip + ":" + port);
		}
		
		pinger.removeAll();
		done = true;
	}
	
	/**
	 * Being able to connect only means that something is using that port. It's
	 * only a Minecraft server if it also responds to the ping.
	 */
	private boolean waitForResponse(ServerStatusPinger pinger)
		throws InterruptedException
	{
		long timeout = Util.getMillis() + RESPONSE_TIMEOUT;
		while(Util.getMillis() < timeout)
		{
			// notices when the server has closed the connection
			pinger.tick();
			
			// the player count if the server responded, or empty if it failed
			Component status = server.status;
			if(status != null)
				return !status.getString().isEmpty();
			
			Thread.sleep(50);
		}
		
		return false;
	}
	
	public boolean isStillPinging()
	{
		return !done;
	}
	
	public boolean isWorking()
	{
		return working;
	}
	
	public String getServerIP()
	{
		return server.ip;
	}
}
