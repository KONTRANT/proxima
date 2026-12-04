package com.kontrant.proxima.account;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.lenni0451.commons.httpclient.HttpResponse;

import java.io.IOException;
import java.util.UUID;

/**
 * A pasted Minecraft access token: checked against the profile endpoint through the account's proxy (never directly
 * when a proxy is set). The token and the response body never go into a message or the log.
 */
final class SessionToken {
    private static final String PROFILE_URL = "https://api.minecraftservices.com/minecraft/profile";

    /** Name and UUID the token belongs to. */
    record Profile(String name, UUID uuid) {
    }

    /** The services answered but refused the token; the message is shown as is. */
    static final class Refused extends IOException {
        final int status;

        Refused(int status) {
            super(statusMessage(status));
            this.status = status;
        }
    }

    private SessionToken() {
    }

    /** Blocks; {@code proxy} null means direct. */
    static Profile check(String token, ProxyEntry proxy) throws IOException {
        ProxyEntry before = ProxyAuth.push(proxy);
        try {
            HttpResponse response = MicrosoftLogin.httpClient(proxy).get(PROFILE_URL)
                    .setHeader("Authorization", "Bearer " + token).execute();
            if (response.getStatusCode() != 200) throw new Refused(response.getStatusCode());
            return parseProfile(response.getContent().getAsString());
        } finally {
            ProxyAuth.pop(before);
        }
    }

    static String statusMessage(int status) {
        return switch (status) {
            case 401 -> "Session token is invalid or expired.";
            case 404 -> "This account does not own Minecraft.";
            default -> "Minecraft services refused the token (HTTP " + status + ").";
        };
    }

    /** Reads {@code id} (32 hex digits, no dashes) and {@code name}; the body is never put into the message. */
    static Profile parseProfile(String body) throws IOException {
        try {
            JsonObject json = JsonParser.parseString(body).getAsJsonObject();
            JsonElement id = json.get("id");
            JsonElement name = json.get("name");
            if (id == null || name == null) throw new IllegalStateException("profile without id or name");
            return new Profile(name.getAsString(), dashless(id.getAsString()));
        } catch (RuntimeException error) {
            throw new IOException("unreadable profile");
        }
    }

    static UUID dashless(String id) {
        if (id.length() != 32) throw new IllegalArgumentException("not a dashless UUID");
        return UUID.fromString(id.substring(0, 8) + "-" + id.substring(8, 12) + "-" + id.substring(12, 16) + "-"
                + id.substring(16, 20) + "-" + id.substring(20));
    }

    /** A short reason; never the raw exception message. */
    static String describe(Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null && !(cause instanceof Refused)) cause = cause.getCause();
        if (cause instanceof Refused) return cause.getMessage();
        if (cause instanceof IOException && "unreadable profile".equals(cause.getMessage())) {
            return "Minecraft services sent an unreadable profile.";
        }
        return "Could not reach the proxy or Minecraft services (" + cause.getClass().getSimpleName() + ").";
    }
}
