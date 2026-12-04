package com.kontrant.proxima.account;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class SkinLookupTest {
    private static String profile(String texturesJson) {
        String value = Base64.getEncoder().encodeToString(texturesJson.getBytes(StandardCharsets.UTF_8));
        return "{\"id\":\"00000000000000000000000000000001\",\"name\":\"Player123\","
                + "\"properties\":[{\"name\":\"textures\",\"value\":\"" + value + "\"}]}";
    }

    @Test
    void readsTheSkinUrlFromMojangsTextureHost() {
        String url = "http://textures.minecraft.net/texture/abc123";
        assertEquals(url, SkinLookup.skinUrl(profile("{\"textures\":{\"SKIN\":{\"url\":\"" + url + "\"}}}")));
    }

    @Test
    void refusesAnyOtherHost() {
        assertNull(SkinLookup.skinUrl(profile("{\"textures\":{\"SKIN\":{\"url\":\"http://example.com/skin.png\"}}}")));
        assertNull(SkinLookup.skinUrl(profile("{\"textures\":{\"SKIN\":{\"url\":\"file:///etc/passwd\"}}}")));
    }

    @Test
    void noSkinOrBrokenProfileGivesNull() {
        assertNull(SkinLookup.skinUrl(profile("{\"textures\":{}}")));
        assertNull(SkinLookup.skinUrl("not json"));
    }
}
