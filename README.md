# Proxima

Proxima is an in-game Minecraft account switcher with a fail-closed SOCKS5 proxy per account (client-side Fabric mod).

[![CI](https://github.com/KONTRANTCXN/proxima/actions/workflows/ci.yml/badge.svg)](https://github.com/KONTRANTCXN/proxima/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/KONTRANTCXN/proxima)](https://github.com/KONTRANTCXN/proxima/releases/latest)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue)](LICENSE)
[![Minecraft 1.21.11](https://img.shields.io/badge/Minecraft-1.21.11-62B47A)](https://minecraft.net)
[![Fabric](https://img.shields.io/badge/loader-Fabric-DBD0B4)](https://fabricmc.net)

Requires Minecraft 1.21.11, Fabric Loader 0.18.1+, Fabric API and Java 21.

## Features

- **Several Microsoft accounts** in one list, added with the Microsoft device-code login
  (via [MinecraftAuth](https://github.com/RaphiMC/MinecraftAuth)) or from a pasted session token or refresh token.
  Tokens are refreshed automatically.
- **Switch accounts without restarting the game** from the title screen or the multiplayer screen. Switching is
  refused while you are in a world.
- **A SOCKS5 proxy per account** (with username and password). Several accounts can share one proxy.
- **Fail-closed:** an account with a proxy only connects through it: game connection, server list pings, the Mojang
  join request and token refreshes. If the proxy cannot be used, the connection is refused instead of falling back to
  your own IP.
- **Remote DNS:** server names are resolved by the proxy. IPv4-only proxies can switch to resolving on your PC.
- **Proxy test** showing the exit IP and the latency in ms.
- **Encrypted local storage:** tokens and proxy passwords are encrypted with DPAPI on Windows and AES-256-GCM on
  macOS and Linux. Tokens and passwords are never written to the log.
- **No telemetry.** The mod only talks to Microsoft/Xbox/Mojang services, your proxies and the servers you join.
- Shows the active account and proxy next to the Accounts button, and asks once before the first join with a new
  account/proxy pair.

## Download

Get the latest jar from [Releases](https://github.com/KONTRANTCXN/proxima/releases/latest).

## Screenshots

<!--
  Real in-game captures only (see docs/images/README.md). When the files exist, replace this comment with:
  ![Accounts screen](docs/images/accounts-screen.png)
  ![Proxies tab with test results](docs/images/proxies-tab.png)
  ![Matching tab](docs/images/matching-tab.png)
  ![Device-code login](docs/images/login.png)
-->
_Screenshots coming soon._

## Installation

1. Install [Fabric Loader](https://fabricmc.net/use/) 0.18.1 or newer for Minecraft 1.21.11.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for 1.21.11 into your `mods` folder.
3. Put `proxima-accounts-<version>.jar` into the same `mods` folder and start the game.

Client only; servers do not need it. Java 21 or newer.

## Usage

**Opening the screen.** Click **Accounts** at the top of the title screen or the multiplayer screen. The line next to
the button shows the active account and proxy. The screen has four tabs: Overview, Accounts, Proxies and Matching.

**Adding a Microsoft account.** Accounts > **+ Add account**, pick the proxy the login should go through (or Direct),
then **Get code**. A code and a link are shown; click them to copy. Open the link in a browser (a private window helps
when you have several Microsoft accounts), sign in, and the account appears in the list with its name and skin.
Clear messages are shown when the code expired (get a new one), the Microsoft account has no Xbox profile, or it does
not own Minecraft. Tokens are refreshed automatically afterwards. A session token or a Microsoft refresh token can be
pasted instead (Session token / Refresh token buttons).

**Proxies.** Proxies > **+ Add proxy**: name, IP or host, port, and optionally username and password (SOCKS5).
**Test** connects through the proxy to a public Minecraft server (a normal server list ping) and shows the exit IP and
the latency in ms. **Test all** tests every proxy.

**Assigning a proxy.** In **Matching**, link accounts to a proxy or to Direct. One proxy can be used by several
accounts.

**Switching.** Click **Log in** next to an account. The session changes without restarting the game. Switching is
refused while you are in a world; leave the server first. The first manual join with an account/proxy pair asks once
for confirmation and shows which proxy will be used.

**Fail-closed.** An account with a proxy only connects through that proxy: the game connection, server list pings,
the Mojang join request and token refreshes. If the proxy is missing, has an invalid address, or another proxy mod
(ProxyServerUpdated) is switched on, the connection is refused with a message. It never falls back to your own IP.
A proxy that is down makes the connection fail, it is not retried directly.

**DNS and skins.** With a proxy, server names are resolved by the proxy (remote DNS); only the Minecraft SRV record is
looked up on your PC, since SOCKS5 cannot do that. For proxies that only support IPv4 and fail on servers with IPv6
addresses, turn on **Resolve server names on this PC** in the proxy's settings. The faces in the account list are
downloaded through each account's own proxy (an account whose proxy cannot be used shows the default face).

## Storage

Accounts and proxies are saved locally in `accounts.json` and `proxies.json`, in one folder shared by every
game instance on the PC:

- Windows: `%APPDATA%\Proxima`
- macOS: `~/Library/Application Support/Proxima`
- Linux and others: `$XDG_CONFIG_HOME/proxima` (default `~/.config/proxima`)
Tokens and proxy passwords are encrypted:

- **Windows:** with DPAPI. Only your Windows user on this PC can read them back.
- **macOS / Linux:** with AES-256-GCM. The key is a random 256-bit key in `secret.key` in the same folder, readable
  only by your user (file mode 600). This keeps the data files safe when they are copied, backed up or shared on
  their own, but it does **not** protect against a program running as your user, which can read the key as well.
  Keep `secret.key` private and do not share the folder.

Values saved by older versions in plain base64 are encrypted again automatically on the next start. If no key can be
created, the mod falls back to plain text and writes a warning to the log.
Nothing is sent anywhere except Microsoft/Xbox/Mojang login services, your proxies and the game server.
Never commit or share these files.

## Build

```
./gradlew build
```

The mod jar is written to `build/libs/`. Unit tests run with `./gradlew test`.

## Releases

Every push and pull request is built and tested on Linux and Windows (`.github/workflows/ci.yml`).

To publish a version:

1. Set `mod_version` in `gradle.properties` and add a `## <version>` section to `CHANGELOG.md`.
2. Push a tag `v<version>`, for example `git tag v1.0.0 && git push origin v1.0.0`.
3. `.github/workflows/release.yml` builds the jar, checks that the tag matches `mod_version`, and creates a GitHub
   release with the jar and the changelog section.

**Modrinth upload (optional).** The release workflow also uploads to Modrinth once both of these exist in the
repository settings (Settings > Secrets and variables > Actions):

- Secret `MODRINTH_TOKEN`: a Modrinth personal access token with the *Create versions* scope
  (modrinth.com > Settings > PATs).
- Variable `MODRINTH_PROJECT_ID`: the ID of the Modrinth project (shown on the project page, or its slug).

Without them the Modrinth step is skipped and only the GitHub release is made.

## License

Copyright (c) 2026 KONTRANT. Licensed under the [MIT License](LICENSE).

You may use, copy, modify and distribute this mod freely, also commercially, as long as the copyright notice and the
license text are kept (credit to the author).

The libraries bundled in the jar keep their own licenses: MinecraftAuth (LGPL-3.0), Netty (Apache-2.0) and
lenni0451 commons httpclient/gson (see https://github.com/Lenni0451/commons).
The bundled Geist font is licensed under the SIL Open Font License 1.1 (`assets/proxima-accounts/font/OFL.txt`).
