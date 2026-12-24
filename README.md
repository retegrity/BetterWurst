<img width="1050" height="285" alt="image" src="https://github.com/user-attachments/assets/6ff8ef52-7b01-4029-b5b7-86efa3f292e7" />
<img width="1500" height="380" alt="wurst_src" src="https://github.com/user-attachments/assets/1bd9cc3d-4afd-4e2b-908e-0b58c6cc5dff" />

# BetterWurst Client v7 (by retegrity and Claude)

this is a fork of Wurst Client (created by Alexander01998) that i made using Anthropic's Claude which adds a ton of new hacks, settings and features to Wurst. it also features 50+ bugfixes!

# Currently supported Minecraft versions

- 26.1.2
- 26.2
- 26.4.1

## Installation

my fork can be downloaded by cloning the repository and building the fabric mod jar from source. needs Java 25, check out the branch for your minecraft version and run `./gradlew build`; the mod jar will then be in build/libs.

# Hack Additions

## Combat

- Backtrack
- Hitboxes
- JumpReset
- KeepSprint (stops you from losing sprint when hitting an entity.)
- MultiActions (lets you use 2 items at once, such as hitting while blocking with a shield, or mining while eating from the offhand.)
- TPS-Sync (makes combat hacks whose speed is set to 'auto' hit slower if the server is running slower so that your hits won't be faster than the speed the server runs at)
- WTap

## Movement

- AirJump
- AirStuck (freezes you mid-air while keeping your velocity, resuming your fall/movement without interfering with it once you disable the hack)
- ElytraRecast
- FastLunge (can lunge with a spear multiple times in 1 tick)
- LongFirework (extends the length of fireworks)
- MovementFix (simulates correct movement input for hacks that change your rotation server-side, to make your movement not flag anticheats)
- NoJumpDelay (removes the delay between jumps when holding down the jump key)

## Blocks

- AirBreak (removes the slowdown when breaking blocks mid-air by telling the server you are on the ground. does not work while gliding or if you fell from a high enough distance)
- Clutch (automatically places blocks under you when you are about to fall into the void or from a certain height)
- GhostBlocks (lets you place and break blocks client-side without actually doing so, and the changes revert once the hack is disabled)
- SafeBrittleIce (26.4.1-only; prevents brittle ice from breaking when standing on it)

## Items

- XCarry (lets you put items into your crafting grid and keep the items there after closing the inventory for as long as you don't respawn or change servers)

## Render

- Detector (aka. AntiVanish. shows messages in chat whenever a player vanishes from the tablist without a leave message and can also show messages when a player changes their gamemode)
- NoBlockRotation
- Rotations (shows the server-sided rotations by hacks, in 3rd person)
- SmoothHandBob

## Chat

- AutoChatGame
- AutoGG

## Retro (1.8-only hacks, ported from Wurst6)

- AntiFire
- AntiPotion
- BlockHit
- FastBow
- FastEat
- ForcePush
- Regen

## Other

- AntiBot (prevents combat hacks from targeting bots)
- AntiExploit
- DiscordRPC
- NoControl (prevents certain server actions from controlling your client, e.g. changing rotation, changing the slot)
- PacketLogger

## Other Features

- Font (change wurst client's font)
- NoModDetection (simply put, ExploitPreventer built into Wurst, that also prevents ViaFabricPlus from being detected, which ExploitPreventer does not cover.)
- PacksBypass (adds a 4th mode to the vanilla 'Server Resource Packs' setting in the settings menu of servers, which tells the server that your client has downloaded and applied the resource pack, without your client doing so.)

## Commands

- .fakegm
- .seed (to set the seed for the commands below. supports datapacks that are put into the '.seed folder', but only for the version your client is running)
- .locate (locates a structure from the set seed)
- .highlight (finds any ore from the set seed)

# UI Improvements

- the Wurst Navigator looks and has animations the same way they were in Wurst6, thinner and smoother.

# Feature Credits
the following hacks have been inspired by other clients/mods:

- nojumpdelay from NoJumpDelay Enhanced
- improved .vclip mechanic from Autism Client
- speedhack's "strafe" and linear killaura rotations from LiquidBounce
- fastlunge from Clarity Client
- antiexploit from LiquidBounce
- clutch from Vape Client
- antihunger's nosprint from Autism Client
- criticals rewrite from LiquidBounce
- nofall rewrite from LiquidBounce
- multiactions from LiquidBounce

# License

This code is licensed under the GNU General Public License v3. **You can only use this code in open-source clients that you release under the same license! Using it in closed-source/proprietary clients is not allowed!**
