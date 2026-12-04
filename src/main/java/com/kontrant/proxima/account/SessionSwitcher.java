package com.kontrant.proxima.account;

import com.kontrant.proxima.mixin.MinecraftSessionAccessor;
import com.mojang.authlib.exceptions.AuthenticationException;
import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.chat.report.ReportEnvironment;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;
import net.minecraft.client.telemetry.ClientTelemetryManager;
import net.minecraft.server.Services;
import net.minecraft.util.Util;

import java.net.InetSocketAddress;
import java.net.Proxy;
import java.util.concurrent.CompletableFuture;

/**
 * Puts a session into the running game without a restart. Every Mojang service (session/join, profile keys, user API)
 * is rebuilt on the route's proxy, so the join request leaves through the same proxy as the game connection.
 */
final class SessionSwitcher {
    private SessionSwitcher() {
    }

    /** Render thread only, outside a world. A BLOCKED route must never get here. */
    static void apply(Minecraft client, User user, ProxyRoute route) {
        Proxy proxy = route.kind() == ProxyRoute.Kind.PROXY
                ? new Proxy(Proxy.Type.SOCKS, new InetSocketAddress(route.proxy().host, route.proxy().port))
                : client.getProxy();
        YggdrasilAuthenticationService authentication = new YggdrasilAuthenticationService(proxy);
        Services services = Services.create(authentication, client.gameDirectory);
        UserApiService userApi = authentication.createUserApiService(user.getAccessToken());
        MinecraftSessionAccessor session = (MinecraftSessionAccessor) client;
        session.proxima$setServices(services);
        session.proxima$setUser(user);
        session.proxima$setProfileFuture(CompletableFuture.supplyAsync(
                () -> services.sessionService().fetchProfile(user.getProfileId(), true), Util.nonCriticalIoPool()));
        session.proxima$setUserApiService(userApi);
        session.proxima$setUserPropertiesFuture(CompletableFuture.supplyAsync(() -> {
            try {
                return userApi.fetchProperties();
            } catch (AuthenticationException error) {
                return UserApiService.OFFLINE_PROPERTIES;
            }
        }, Util.nonCriticalIoPool()));
        session.proxima$setPlayerSocialManager(new PlayerSocialManager(client, userApi));
        session.proxima$getTelemetryManager().close();
        session.proxima$setTelemetryManager(new ClientTelemetryManager(client, userApi, user));
        session.proxima$setProfileKeyPairManager(ProfileKeyPairManager.create(userApi, user, client.gameDirectory.toPath()));
        session.proxima$setReportingContext(ReportingContext.create(ReportEnvironment.local(), userApi));
    }
}
