package com.kontrant.proxima.account;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;

/**
 * Downloads an account's skin for the face in the list, through the same route the account plays on (its proxy, or
 * direct), instead of through whichever account happens to be active. Only Mojang's profile and texture hosts are
 * contacted.
 */
public final class SkinLookup {
    private static final String PROFILE = "https://sessionserver.mojang.com/session/minecraft/profile/";
    private static final String TEXTURE_HOST = "textures.minecraft.net";
    private static final int TIMEOUT_MILLIS = 8_000;
    private static final int MAX_BYTES = 1 << 20;

    /** How to reach Mojang for one account: its proxy (with the login answered for it) or direct. */
    public record Route(Proxy proxy, ProxyEntry login) {
    }

    private SkinLookup() {
    }

    /** The skin PNG, or null when the profile has no skin. Blocks; {@code proxy} is the account's route. */
    public static byte[] download(UUID uuid, Route route) throws IOException {
        Proxy proxy = route.proxy();
        return ProxyAuth.with(route.login(), () -> {
            String profile = new String(get(PROFILE + uuid.toString().replace("-", "") + "?unsigned=true", proxy),
                    StandardCharsets.UTF_8);
            String url = skinUrl(profile);
            return url == null ? null : get(url, proxy);
        });
    }

    /** The SKIN url of a session-server profile; null when there is none or it is not on Mojang's texture host. */
    static String skinUrl(String profileJson) {
        try {
            JsonObject profile = JsonParser.parseString(profileJson).getAsJsonObject();
            if (!(profile.get("properties") instanceof com.google.gson.JsonArray properties)) return null;
            for (JsonElement element : properties) {
                JsonObject property = element.getAsJsonObject();
                if (!"textures".equals(property.get("name").getAsString())) continue;
                String decoded = new String(Base64.getDecoder().decode(property.get("value").getAsString()), StandardCharsets.UTF_8);
                JsonObject textures = JsonParser.parseString(decoded).getAsJsonObject().getAsJsonObject("textures");
                if (textures == null || !textures.has("SKIN")) return null;
                String url = textures.getAsJsonObject("SKIN").get("url").getAsString();
                URI uri = URI.create(url);
                String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
                if (!(scheme.equals("http") || scheme.equals("https")) || !TEXTURE_HOST.equalsIgnoreCase(uri.getHost())) {
                    return null;
                }
                return url;
            }
            return null;
        } catch (RuntimeException error) {
            return null;
        }
    }

    private static byte[] get(String url, Proxy proxy) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) URI.create(url).toURL().openConnection(proxy);
        connection.setConnectTimeout(TIMEOUT_MILLIS);
        connection.setReadTimeout(TIMEOUT_MILLIS);
        connection.setInstanceFollowRedirects(false);
        try {
            int status = connection.getResponseCode();
            if (status != 200) throw new IOException("HTTP " + status);
            try (InputStream in = connection.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) >= 0) {
                    if (out.size() + read > MAX_BYTES) throw new IOException("response too large");
                    out.write(buffer, 0, read);
                }
                return out.toByteArray();
            }
        } finally {
            connection.disconnect();
        }
    }
}
