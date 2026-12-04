package com.kontrant.proxima.account;

import com.google.gson.JsonObject;
import net.lenni0451.commons.httpclient.HttpClient;
import net.lenni0451.commons.httpclient.executor.ExecutorType;
import net.lenni0451.commons.httpclient.proxy.ProxyHandler;
import net.lenni0451.commons.httpclient.proxy.ProxyType;
import net.minecraft.client.User;
import net.raphimc.minecraftauth.MinecraftAuth;
import net.raphimc.minecraftauth.java.JavaAuthManager;
import net.raphimc.minecraftauth.java.exception.MinecraftProfileNotFoundException;
import net.raphimc.minecraftauth.java.model.MinecraftProfile;
import net.raphimc.minecraftauth.java.model.MinecraftToken;
import net.raphimc.minecraftauth.msa.exception.MsaRequestException;
import net.raphimc.minecraftauth.msa.model.MsaApplicationConfig;
import net.raphimc.minecraftauth.msa.model.MsaDeviceCode;
import net.raphimc.minecraftauth.msa.model.MsaToken;
import net.raphimc.minecraftauth.msa.service.impl.DeviceCodeMsaAuthService;
import net.raphimc.minecraftauth.xbl.exception.XblRequestException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.util.Optional;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

/** Microsoft device-code login and token refresh through MinecraftAuth, sent through the account's proxy. */
final class MicrosoftLogin {
    /** Xbox: the Microsoft account has no Xbox profile. */
    private static final long XBOX_NO_PROFILE = 2148916233L;
    /** Xbox: child account that must be added to a family. */
    private static final long XBOX_CHILD = 2148916238L;
    /** The MBI_SSL desktop client (same as a Minecraft launcher refresh token), so a pasted refresh token logs in. */
    private static final String REFRESH_CLIENT_ID = "00000000402b5328";
    private static final String REFRESH_SCOPE = "service::user.auth.xboxlive.com::MBI_SSL";
    private static final String REFRESH_REDIRECT_URI = "https://login.live.com/oauth20_desktop.srf";

    private MicrosoftLogin() {
    }

    /**
     * The URLConnection executor is forced because Java's newer HttpClient silently ignores SOCKS proxies; the proxy
     * password is answered by {@link ProxyAuth}, so it is not handed to the library.
     */
    static HttpClient httpClient(ProxyEntry proxy) {
        HttpClient client = MinecraftAuth.createHttpClient();
        client.setExecutor(ExecutorType.URL_CONNECTION::makeExecutor);
        if (proxy != null) {
            client.setProxyHandler(new ProxyHandler(ProxyType.SOCKS5, new InetSocketAddress(proxy.host, proxy.port)));
        }
        return client;
    }

    /** Blocks until the browser login finishes, the code expires (TimeoutException) or the thread is interrupted. */
    static AccountEntry login(ProxyEntry proxy, Consumer<MsaDeviceCode> onCode)
            throws IOException, InterruptedException, TimeoutException {
        ProxyEntry before = ProxyAuth.push(proxy);
        try {
            JavaAuthManager manager = JavaAuthManager.create(httpClient(proxy))
                    .login(DeviceCodeMsaAuthService::new, onCode);
            MinecraftProfile profile = manager.getMinecraftProfile().getUpToDate();
            MinecraftToken token = manager.getMinecraftToken().getUpToDate();
            AccountEntry account = new AccountEntry();
            account.name = profile.getName();
            account.uuid = profile.getId();
            account.auth = JavaAuthManager.toJson(manager);
            account.tokenExpiresAt = token.getExpireTimeMs();
            return account;
        } finally {
            ProxyAuth.pop(before);
        }
    }

    /** Logs in from a pasted Microsoft refresh token (MBI_SSL); the saved manager keeps auto-refreshing afterwards. */
    static AccountEntry loginWithRefreshToken(ProxyEntry proxy, String refreshToken) throws IOException {
        ProxyEntry before = ProxyAuth.push(proxy);
        try {
            JavaAuthManager manager = JavaAuthManager.create(httpClient(proxy))
                    .msaApplicationConfig(refreshTokenConfig())
                    .login(new MsaToken(0L, "", refreshToken));
            MinecraftProfile profile = manager.getMinecraftProfile().getUpToDate();
            MinecraftToken token = manager.getMinecraftToken().getUpToDate();
            AccountEntry account = new AccountEntry();
            account.name = profile.getName();
            account.uuid = profile.getId();
            account.auth = JavaAuthManager.toJson(manager);
            account.tokenExpiresAt = token.getExpireTimeMs();
            return account;
        } finally {
            ProxyAuth.pop(before);
        }
    }

    /** The MBI_SSL application config a pasted refresh token is redeemed against. */
    static MsaApplicationConfig refreshTokenConfig() {
        return new MsaApplicationConfig(REFRESH_CLIENT_ID, REFRESH_SCOPE).withRedirectUri(REFRESH_REDIRECT_URI);
    }

    /** Refreshes the tokens when needed (or always when {@code force}) and returns the session to log in with. */
    static User session(AccountEntry account, ProxyEntry proxy, boolean force) throws IOException {
        ProxyEntry before = ProxyAuth.push(proxy);
        try {
            if (account.auth == null) throw new IOException("no saved login");
            JavaAuthManager manager = JavaAuthManager.fromJson(httpClient(proxy), account.auth);
            MinecraftToken token = force ? manager.getMinecraftToken().refresh() : manager.getMinecraftToken().getUpToDate();
            MinecraftProfile profile = force ? manager.getMinecraftProfile().refresh() : manager.getMinecraftProfile().getUpToDate();
            account.name = profile.getName();
            account.auth = JavaAuthManager.toJson(manager);
            account.tokenExpiresAt = token.getExpireTimeMs();
            return new User(profile.getName(), profile.getId(), token.getToken(), Optional.empty(), Optional.empty());
        } finally {
            ProxyAuth.pop(before);
        }
    }

    /** Expiry of the saved Minecraft token without any network request; 0 when unknown. */
    static long tokenExpiry(JsonObject auth) {
        if (auth == null) return 0L;
        try {
            MinecraftToken token = JavaAuthManager.fromJson(httpClient(null), auth).getMinecraftToken().getCached();
            return token == null ? 0L : token.getExpireTimeMs();
        } catch (RuntimeException error) {
            return 0L;
        }
    }

    /** A short reason; never the raw exception message, which could carry request details. */
    static String describe(Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null && !(cause instanceof XblRequestException)
                && !(cause instanceof MinecraftProfileNotFoundException) && !(cause instanceof TimeoutException)
                && !(cause instanceof MsaRequestException)) {
            cause = cause.getCause();
        }
        if (cause instanceof TimeoutException) return "The code expired. Get a new code.";
        if (cause instanceof MinecraftProfileNotFoundException) return "This account does not own Minecraft.";
        if (cause instanceof MsaRequestException) return "Refresh token is invalid or expired.";
        if (cause instanceof XblRequestException xbox) {
            if (xbox.getErrorCode() == XBOX_NO_PROFILE) {
                return "This Microsoft account has no Xbox profile. You may have signed in with the wrong account; "
                        + "open the link in a private window and sign in with the right one.";
            }
            if (xbox.getErrorCode() == XBOX_CHILD) return "This is a child account; it must be added to an Xbox family.";
            return "Xbox sign-in was refused (code " + xbox.getErrorCode() + ").";
        }
        if (cause instanceof InterruptedException) return "Sign-in cancelled.";
        if (cause instanceof SocketException || cause instanceof java.net.UnknownHostException
                || cause instanceof java.net.SocketTimeoutException) {
            return "Could not reach the proxy or Microsoft (" + cause.getClass().getSimpleName() + ").";
        }
        return "Sign-in failed (" + cause.getClass().getSimpleName() + ").";
    }
}
