package com.kontrant.proxima.mixin;

import com.kontrant.proxima.account.AccountManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Before joining: refuse when the account's proxy cannot be used, otherwise put the Mojang services on that proxy. */
@Mixin(ConnectScreen.class)
public abstract class ConnectScreenProxyMixin {
    @Inject(method = "startConnecting", at = @At("HEAD"), cancellable = true)
    private static void proxima$checkAccountProxy(Screen parent, Minecraft client, ServerAddress address, ServerData data,
                                                boolean quickPlay, TransferState transfer, CallbackInfo ci) {
        String refused = AccountManager.get().prepareConnect(client);
        if (refused == null) return;
        com.kontrant.proxima.ProximaClient.LOGGER.warn("Accounts: connection refused. {}", refused);
        client.setScreen(new DisconnectedScreen(parent, Component.literal("Not connected"), Component.literal(refused)));
        ci.cancel();
    }
}
