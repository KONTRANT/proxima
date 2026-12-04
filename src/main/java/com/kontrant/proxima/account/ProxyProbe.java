package com.kontrant.proxima.account;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Proxy test: a normal Server List Ping (status request, like the multiplayer list) to the test server through the
 * SOCKS5 proxy. Latency is the ping/pong round trip; the exit IP is BND.ADDR of the SOCKS5 CONNECT reply. No other
 * service is contacted.
 */
public final class ProxyProbe {
    private static final int TIMEOUT_MILLIS = 8_000;
    /** Any number works for a status request; the server answers with its own version. */
    private static final int STATUS_PROTOCOL = 774;

    /** exitIp is null when BND.ADDR is 0.0.0.0 or a private address; the proxy still works then. */
    public record Result(boolean ok, String exitIp, long pingMillis, String error) {
    }

    private ProxyProbe() {
    }

    /**
     * {@code host}/{@code port}: the server after its SRV record, as the game connects. With {@code ipv4} the proxy
     * gets that address (IPv4-only proxies fail on names that resolve to IPv6), otherwise the name.
     */
    public static Result test(ProxyEntry proxy, String host, Inet4Address ipv4, int port) {
        // Explicitly no proxy: the socket goes straight to the SOCKS5 proxy, not through any global proxy setting.
        try (Socket socket = new Socket(Proxy.NO_PROXY)) {
            try {
                socket.connect(new InetSocketAddress(proxy.host, proxy.port), TIMEOUT_MILLIS);
            } catch (IOException error) {
                return new Result(false, null, 0L, "Could not connect to the proxy (" + error.getClass().getSimpleName() + ").");
            }
            socket.setSoTimeout(TIMEOUT_MILLIS);
            DataInputStream in = new DataInputStream(socket.getInputStream());
            OutputStream out = socket.getOutputStream();
            String failure = greet(proxy, in, out);
            if (failure != null) return new Result(false, null, 0L, failure);
            byte[] bound = connect(host, ipv4, port, in, out);
            long ping = serverListPing(host, port, in, out);
            return new Result(true, exitIp(bound), ping, null);
        } catch (SocksRefused error) {
            return new Result(false, null, 0L, error.getMessage());
        } catch (IOException error) {
            return new Result(false, null, 0L, "The proxy works but the server did not answer ("
                    + error.getClass().getSimpleName() + ").");
        }
    }

    /** The proxy refused the CONNECT; the message is the shown reason. */
    private static final class SocksRefused extends IOException {
        SocksRefused(String message) {
            super(message);
        }
    }

    private static String greet(ProxyEntry proxy, DataInputStream in, OutputStream out) throws IOException {
        boolean login = proxy.hasLogin();
        out.write(login ? new byte[]{5, 2, 0, 2} : new byte[]{5, 1, 0});
        out.flush();
        int version = in.readUnsignedByte();
        int method = in.readUnsignedByte();
        if (version != 5) return "This is not a SOCKS5 proxy.";
        if (method == 0) return null;
        if (method != 2 || !login) return "The proxy refused this login method (it may need a username and password).";
        byte[] user = proxy.username.getBytes(StandardCharsets.UTF_8);
        byte[] pass = proxy.password.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream auth = new ByteArrayOutputStream();
        auth.write(1);
        auth.write(user.length);
        auth.write(user);
        auth.write(pass.length);
        auth.write(pass);
        out.write(auth.toByteArray());
        out.flush();
        in.readUnsignedByte();
        return in.readUnsignedByte() == 0 ? null : "The proxy rejected the username or password.";
    }

    /** SOCKS5 CONNECT to the IPv4 address, or to the host name; returns BND.ADDR (empty for a domain reply). */
    private static byte[] connect(String host, Inet4Address ipv4, int port, DataInputStream in, OutputStream out)
            throws IOException {
        ByteArrayOutputStream request = new ByteArrayOutputStream();
        if (ipv4 != null) {
            request.write(new byte[]{5, 1, 0, 1});
            request.write(ipv4.getAddress());
        } else {
            byte[] name = host.getBytes(StandardCharsets.US_ASCII);
            request.write(new byte[]{5, 1, 0, 3});
            request.write(name.length);
            request.write(name);
        }
        request.write(port >> 8);
        request.write(port & 0xFF);
        out.write(request.toByteArray());
        out.flush();
        in.readUnsignedByte();
        int reply = in.readUnsignedByte();
        in.readUnsignedByte();
        int type = in.readUnsignedByte();
        byte[] address = switch (type) {
            case 1 -> new byte[4];
            case 4 -> new byte[16];
            case 3 -> new byte[in.readUnsignedByte()];
            default -> throw new IOException("bad SOCKS5 reply");
        };
        in.readFully(address);
        in.readUnsignedShort();
        if (reply != 0) throw new SocksRefused("The proxy could not reach the server (" + socksReply(reply) + ").");
        return type == 3 ? new byte[0] : address;
    }

    /** Handshake + status request, then times ping/pong. */
    private static long serverListPing(String host, int port, DataInputStream in, OutputStream out) throws IOException {
        ByteArrayOutputStream handshake = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(handshake);
        writeVarInt(data, 0x00);
        writeVarInt(data, STATUS_PROTOCOL);
        byte[] hostBytes = host.getBytes(StandardCharsets.UTF_8);
        writeVarInt(data, hostBytes.length);
        data.write(hostBytes);
        data.writeShort(port);
        writeVarInt(data, 1);
        writePacket(out, handshake.toByteArray());
        writePacket(out, new byte[]{0x00});
        int length = readVarInt(in);
        in.skipNBytes(length);

        ByteArrayOutputStream ping = new ByteArrayOutputStream();
        DataOutputStream pingData = new DataOutputStream(ping);
        writeVarInt(pingData, 0x01);
        long sent = System.nanoTime();
        pingData.writeLong(sent);
        writePacket(out, ping.toByteArray());
        readVarInt(in);
        if (readVarInt(in) != 0x01) throw new IOException("unexpected pong");
        in.readLong();
        return Math.max(1L, (System.nanoTime() - sent) / 1_000_000L);
    }

    static String exitIp(byte[] address) {
        if (address.length != 4 && address.length != 16) return null;
        try {
            InetAddress inet = InetAddress.getByAddress(address);
            if (inet.isAnyLocalAddress() || inet.isSiteLocalAddress() || inet.isLoopbackAddress()
                    || inet.isLinkLocalAddress() || isUniqueLocal(address)) {
                return null;
            }
            return inet.getHostAddress();
        } catch (IOException error) {
            return null;
        }
    }

    /** IPv6 fc00::/7, the IPv6 counterpart of 10.x / 192.168.x. */
    private static boolean isUniqueLocal(byte[] address) {
        return address.length == 16 && (address[0] & 0xFE) == 0xFC;
    }

    private static String socksReply(int code) {
        return switch (code) {
            case 1 -> "general failure";
            case 2 -> "not allowed by its rules";
            case 3 -> "network unreachable";
            case 4 -> "host unreachable";
            case 5 -> "connection refused";
            case 6 -> "timed out";
            default -> "code " + code;
        };
    }

    private static void writePacket(OutputStream out, byte[] body) throws IOException {
        ByteArrayOutputStream packet = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(packet);
        writeVarInt(data, body.length);
        data.write(body);
        out.write(packet.toByteArray());
        out.flush();
    }

    static void writeVarInt(DataOutputStream out, int value) throws IOException {
        while ((value & ~0x7F) != 0) {
            out.writeByte((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.writeByte(value);
    }

    static int readVarInt(InputStream in) throws IOException {
        int value = 0;
        for (int shift = 0; shift < 35; shift += 7) {
            int b = in.read();
            if (b < 0) throw new IOException("connection closed");
            value |= (b & 0x7F) << shift;
            if ((b & 0x80) == 0) return value;
        }
        throw new IOException("VarInt too long");
    }
}
