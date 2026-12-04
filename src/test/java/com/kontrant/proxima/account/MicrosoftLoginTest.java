package com.kontrant.proxima.account;

import net.lenni0451.commons.httpclient.HttpResponse;
import net.raphimc.minecraftauth.msa.exception.MsaRequestException;
import net.raphimc.minecraftauth.msa.model.MsaApplicationConfig;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class MicrosoftLoginTest {
    @Test
    void refreshTokenConfigUsesTheMbiSslConstants() {
        MsaApplicationConfig config = MicrosoftLogin.refreshTokenConfig();
        assertEquals("00000000402b5328", config.getClientId());
        assertEquals("service::user.auth.xboxlive.com::MBI_SSL", config.getScope());
        assertEquals("https://login.live.com/oauth20_desktop.srf", config.getRedirectUri());
    }

    @Test
    void badRefreshTokenMapsToAClearMessageWithoutLeakingTheBody() throws Exception {
        MsaRequestException refused = msaError("invalid_grant", "the refresh token is not valid: SECRET-TOKEN");
        assertEquals("Refresh token is invalid or expired.", MicrosoftLogin.describe(refused));
        // Still mapped when wrapped by the executor.
        assertEquals("Refresh token is invalid or expired.",
                MicrosoftLogin.describe(new RuntimeException(refused)));
        assertFalse(MicrosoftLogin.describe(refused).contains("SECRET-TOKEN"));
    }

    private static MsaRequestException msaError(String error, String message) throws Exception {
        HttpResponse response = new HttpResponse(
                java.net.URI.create("https://login.live.com/oauth20_token.srf").toURL(),
                400, new byte[0], Map.<String, List<String>>of());
        return new MsaRequestException(response, error, message);
    }
}
