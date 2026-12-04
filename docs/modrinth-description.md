# Modrinth listing: Proxima

## Summary (one sentence)

Switch Minecraft accounts in game and give each account its own SOCKS5 proxy, without ever falling back to your own IP.

## Suggested settings

- **Name:** Proxima. **Slug:** `proxima-accounts` (the slug `proxima` is already taken on Modrinth by an
  unrelated modpack). The mod id is also `proxima-accounts`.
- **Categories:** Utility. Additional: Management.
- **Tags/keywords:** account switcher, alt manager, proxy, socks5, microsoft login.
- **Environment:** Client: required. Server: unsupported.
- **Loader:** Fabric.
- **Game version:** 1.21.11.
- **Dependencies:** Fabric API (required). Fabric Loader 0.18.1+. Java 21+.
- **Source:** link to the GitHub repository. **License:** MIT.

---

## Description

Proxima adds an **Accounts** screen to the title screen and the multiplayer screen. You can keep several
Minecraft accounts, switch between them without restarting the game, and route each account through its own SOCKS5
proxy.

### Why

If you play on more than one account, or some accounts must always connect from a specific server (a VPS proxy), this
keeps the accounts and their connections in one place, and makes sure an account that is meant to use a proxy cannot
accidentally connect from your home IP.

### Features

- **Microsoft login with a device code**: a code and a link are shown, you sign in in your browser. Uses the
  [MinecraftAuth](https://github.com/RaphiMC/MinecraftAuth) library. Clear messages for an expired code, a Microsoft
  account without an Xbox profile, or an account without Minecraft. Tokens are refreshed automatically.
- Adding an account from a pasted session token or Microsoft refresh token.
- **Switch accounts in game** without a restart. Switching is refused while you are in a world.
- **SOCKS5 proxies** with username/password. A test button shows the exit IP and the latency.
- **Proxy per account, fail-closed**: the game connection, server list pings, the Mojang join request and token
  refreshes of that account go only through its proxy. If the proxy cannot be used, the connection is refused with a
  message; there is no direct fallback.
- The active account and proxy are shown next to the Accounts button, and the first join with an account/proxy pair
  asks once for confirmation.
- Accounts and proxies are shared by all game instances on the PC.

### Storage and privacy

Data is stored only on your PC, in `%APPDATA%\Proxima` on Windows, `~/Library/Application Support/Proxima` on macOS and `~/.config/proxima` on Linux. Tokens and proxy
passwords are encrypted: with DPAPI on Windows (readable only by your Windows user on that PC), with AES-256-GCM and an owner-only key file on macOS and Linux. Tokens and passwords are never
written to the log. The mod has no telemetry and sends nothing to its author.

### Remote servers this mod connects to (Modrinth rule 1.11)

Only when you use the related feature, and through the account's proxy when it has one:

- **Microsoft account login and refresh:** `login.live.com`, `login.microsoftonline.com`.
- **Xbox Live authentication:** `user.auth.xboxlive.com`, `xsts.auth.xboxlive.com`.
- **Minecraft services** (Minecraft token, profile, session token check): `api.minecraftservices.com`.
- **Mojang session and skins:** `sessionserver.mojang.com` (profiles, and the game's own session services rebuilt
  after a switch) and `textures.minecraft.net` (skin images for the faces in the list). Faces are downloaded through
  each account's own proxy; an account whose proxy cannot be used keeps the default face.
- **Proxy test:** a normal server list ping to `hypixel.net` through the proxy being tested (only the SRV
  record is looked up locally; the name itself is resolved by the proxy). No other test service is used.
- **Your own proxies and the game servers you join.**

### License

Open source under the MIT License: free to use, modify and redistribute as long as the copyright notice is kept.
Bundled libraries keep their own licenses: MinecraftAuth (LGPL-3.0), Netty (Apache-2.0), lenni0451 commons.

### Requirements

- Minecraft 1.21.11, Fabric Loader 0.18.1 or newer, Fabric API, Java 21 or newer.
- Client side only.

### Known limitations

- **On macOS and Linux the encryption key is a file next to the data** (owner-only). It protects copies of the data
  files, not against other programs running as your user.
- Only SOCKS5 proxies are supported (no HTTP proxies).
- Server names are resolved by the proxy (remote DNS). Only the Minecraft SRV record lookup (`_minecraft._tcp.<host>`)
  happens on your PC, because SOCKS5 cannot do SRV lookups. Proxies that only support IPv4 can be switched to
  "resolve server names on this PC".
- Legacy 64x32 skins show the default face in the list.
- English interface only.
