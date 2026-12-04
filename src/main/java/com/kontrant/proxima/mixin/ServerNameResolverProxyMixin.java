package com.kontrant.proxima.mixin;

import com.kontrant.proxima.account.AccountManager;
import com.kontrant.proxima.account.ProxyRoute;
import com.kontrant.proxima.account.ProxyServerAddress;
import net.minecraft.client.multiplayer.resolver.AddressCheck;
import net.minecraft.client.multiplayer.resolver.ResolvedServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerNameResolver;
import net.minecraft.client.multiplayer.resolver.ServerRedirectHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/**
 * With a proxy the SRV record is followed here (SOCKS5 cannot look up SRV records) and the target name goes to the
 * proxy, which resolves it (remote DNS). Proxies marked "resolve locally" get an IPv4 address instead.
 */
@Mixin(ServerNameResolver.class)
public abstract class ServerNameResolverProxyMixin {
    @Shadow
    @Final
    private ServerRedirectHandler redirectHandler;

    @Shadow
    @Final
    private AddressCheck addressCheck;

    @Inject(method = "resolveAddress", at = @At("HEAD"), cancellable = true)
    private void proxima$resolveOnProxy(ServerAddress address, CallbackInfoReturnable<Optional<ResolvedServerAddress>> cir) {
        ProxyRoute route = AccountManager.get().route();
        if (route.kind() != ProxyRoute.Kind.PROXY) return;
        if (!addressCheck.isAllowed(address)) {
            cir.setReturnValue(Optional.empty());
            return;
        }
        ServerAddress target = redirectHandler.lookupRedirect(address).orElse(address);
        cir.setReturnValue(Optional.of(ProxyServerAddress.forProxy(target.getHost(), target.getPort(), route.proxy())));
    }
}
