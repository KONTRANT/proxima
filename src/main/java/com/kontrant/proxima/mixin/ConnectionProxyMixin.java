package com.kontrant.proxima.mixin;

import com.kontrant.proxima.account.AccountManager;
import com.kontrant.proxima.account.ProxyEntry;
import com.kontrant.proxima.account.ProxyRoute;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelInitializer;
import io.netty.handler.proxy.Socks5ProxyHandler;
import io.netty.resolver.NoopAddressResolverGroup;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.net.InetAddress;
import java.net.InetSocketAddress;

/**
 * Game connections (joins and server list pings) of an account with a proxy go only through its SOCKS5 proxy. A proxy
 * failure fails the connection; there is no fallback to a direct connection.
 */
@Mixin(Connection.class)
public abstract class ConnectionProxyMixin {
    @WrapOperation(method = "connect", at = @At(value = "INVOKE",
            target = "Lio/netty/bootstrap/Bootstrap;connect(Ljava/net/InetAddress;I)Lio/netty/channel/ChannelFuture;"))
    private static ChannelFuture proxima$connectThroughProxy(Bootstrap bootstrap, InetAddress host, int port,
                                                           Operation<ChannelFuture> original,
                                                           @Local(argsOnly = true) InetSocketAddress address) {
        ProxyRoute route = AccountManager.get().route();
        if (route.kind() == ProxyRoute.Kind.DIRECT) return original.call(bootstrap, host, port);
        if (route.kind() == ProxyRoute.Kind.BLOCKED) throw new IllegalStateException(route.error());
        ProxyEntry proxy = route.proxy();
        ChannelHandler vanilla = bootstrap.config().handler();
        bootstrap.handler(new ChannelInitializer<Channel>() {
            @Override
            protected void initChannel(Channel channel) {
                channel.pipeline().addLast(vanilla);
                Socks5ProxyHandler socks = new Socks5ProxyHandler(new InetSocketAddress(proxy.host, proxy.port),
                        proxy.hasLogin() ? proxy.username : null, proxy.hasLogin() ? proxy.password : null);
                socks.setConnectTimeoutMillis(10_000L);
                channel.pipeline().addFirst("proxima_socks5", socks);
            }
        });
        // The target stays a host name when it was not resolved locally; the proxy resolves it.
        bootstrap.resolver(NoopAddressResolverGroup.INSTANCE);
        return bootstrap.connect(address);
    }
}
