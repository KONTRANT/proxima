# Changelog

## 1.0.0 - 2026-12-04

First release.

- Accounts screen, opened from the title screen and the multiplayer screen.
- Microsoft device-code login (MinecraftAuth), plus adding a pasted session token or refresh token.
- Automatic token refresh; account switching without a restart (refused while in a world).
- SOCKS5 proxy list with add / edit / delete and a test showing exit IP and latency.
- Per-account proxy, fail-closed: game connection, server list pings, the Mojang join request and token refreshes use
  only that proxy.
- Server names are resolved by the proxy (remote DNS); a per-proxy "resolve server names on this PC" switch for
  IPv4-only proxies.
- Account faces are downloaded through each account's own proxy.
- Local storage in `%APPDATA%\Proxima` (macOS: `~/Library/Application Support/Proxima`,
  Linux: `~/.config/proxima`). Tokens and proxy passwords are encrypted with DPAPI on Windows and
  AES-256-GCM with an owner-only key file elsewhere.
- Robust storage: a damaged or temporarily unreadable file no longer empties the account list, a wrongly typed field no
  longer stops the game from starting, and failed saves leave no temporary files behind.
- Cancelling a Microsoft login at the moment it finishes no longer adds the account.
- Proxies that share one address with different usernames get the right SOCKS login.
- CI on Linux and Windows, release workflow with optional Modrinth upload, issue templates.
