package com.kontrant.proxima.mixin;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.yggdrasil.ProfileResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;
import net.minecraft.client.telemetry.ClientTelemetryManager;
import net.minecraft.server.Services;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.concurrent.CompletableFuture;

/** Session fields replaced when the Accounts screen switches account or proxy. */
@Mixin(Minecraft.class)
public interface MinecraftSessionAccessor {
    @Mutable
    @Accessor("services")
    void proxima$setServices(Services services);

    @Mutable
    @Accessor("user")
    void proxima$setUser(User user);

    @Mutable
    @Accessor("profileFuture")
    void proxima$setProfileFuture(CompletableFuture<ProfileResult> future);

    @Mutable
    @Accessor("userApiService")
    void proxima$setUserApiService(UserApiService service);

    @Mutable
    @Accessor("userPropertiesFuture")
    void proxima$setUserPropertiesFuture(CompletableFuture<UserApiService.UserProperties> future);

    @Mutable
    @Accessor("playerSocialManager")
    void proxima$setPlayerSocialManager(PlayerSocialManager manager);

    @Accessor("telemetryManager")
    ClientTelemetryManager proxima$getTelemetryManager();

    @Mutable
    @Accessor("telemetryManager")
    void proxima$setTelemetryManager(ClientTelemetryManager manager);

    @Mutable
    @Accessor("profileKeyPairManager")
    void proxima$setProfileKeyPairManager(ProfileKeyPairManager manager);

    @Accessor("reportingContext")
    void proxima$setReportingContext(ReportingContext context);
}
