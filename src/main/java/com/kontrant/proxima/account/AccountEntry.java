package com.kontrant.proxima.account;

import com.google.gson.JsonObject;

import java.util.UUID;

/**
 * One account: a Microsoft login ({@code auth} is MinecraftAuth's saved session) or a pasted session token. Secrets are
 * decrypted in memory only.
 */
public final class AccountEntry {
    static final String MICROSOFT = "microsoft";
    static final String SESSION = "session";

    public String name = "";
    public UUID uuid;
    /** Name of the assigned proxy; empty means direct. */
    public String proxy = "";
    /** Null when the saved tokens could not be read (e.g. the file came from another PC). */
    JsonObject auth;
    /** Expiry of the cached Minecraft token in epoch millis; 0 when unknown. */
    long tokenExpiresAt;
    /** "microsoft" or "session" (a pasted access token that cannot be refreshed). */
    String type = MICROSOFT;
    /** Access token of a session account; null when it could not be read. */
    String sessionToken;
    /** The last check of the session token was answered with 401. */
    boolean sessionExpired;

    public boolean session() {
        return SESSION.equals(type);
    }

    public boolean sessionExpired() {
        return sessionExpired;
    }

    public boolean canLogin() {
        if (session()) return sessionToken != null && !sessionToken.isEmpty();
        return auth != null;
    }

    public boolean tokenValid() {
        if (session()) return canLogin() && !sessionExpired;
        return auth != null && tokenExpiresAt > System.currentTimeMillis();
    }

    public boolean direct() {
        return proxy == null || proxy.isEmpty();
    }
}
