package com.kontrant.proxima.mixin;

import com.kontrant.proxima.account.AccountManager;
import com.kontrant.proxima.gui.JoinConfirmScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Manual joins (server list, direct connect) ask once per account/proxy pair before connecting. Automatic reconnects
 * do not come through here, so they never wait for a click.
 */
@Mixin(JoinMultiplayerScreen.class)
public abstract class JoinMultiplayerScreenConfirmMixin {
    @Inject(method = "join", at = @At("HEAD"), cancellable = true)
    private void proxima$confirmFirstJoin(ServerData server, CallbackInfo ci) {
        if (!AccountManager.get().needsJoinConfirm()) return;
        Minecraft.getInstance().setScreen(new JoinConfirmScreen((JoinMultiplayerScreen) (Object) this, server));
        ci.cancel();
    }
}
