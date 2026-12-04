package com.kontrant.proxima.account;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProxyProbeTest {
    @Test
    void privateAndUnspecifiedBoundAddressesAreNotShown() throws IOException {
        assertNull(ProxyProbe.exitIp(new byte[]{0, 0, 0, 0}));
        assertNull(ProxyProbe.exitIp(new byte[]{10, 1, 2, 3}));
        assertNull(ProxyProbe.exitIp(new byte[]{(byte) 192, (byte) 168, 1, 5}));
        assertNull(ProxyProbe.exitIp(new byte[]{(byte) 172, 16, 0, 1}));
        assertNull(ProxyProbe.exitIp(new byte[]{(byte) 172, 31, (byte) 255, 1}));
        assertNull(ProxyProbe.exitIp(InetAddress.getByName("fd00::1").getAddress()));
        assertNull(ProxyProbe.exitIp(new byte[0]));
        assertEquals("172.32.0.1", ProxyProbe.exitIp(new byte[]{(byte) 172, 32, 0, 1}));
        assertEquals("45.1.2.3", ProxyProbe.exitIp(new byte[]{45, 1, 2, 3}));
    }

    @Test
    void pingsThroughFakeSocks5AndReadsExitIp() throws Exception {
        AtomicReference<String> seen = new AtomicReference<>();
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            Thread fake = new Thread(() -> serveOnce(server, new byte[]{45, 1, 2, 3}, seen));
            fake.start();
            ProxyProbe.Result result = ProxyProbe.test(proxy(server.getLocalPort(), "user", "secret"), "mc.example.net", null, 25566);
            fake.join(5_000L);
            assertTrue(result.ok(), String.valueOf(result.error()));
            assertEquals("45.1.2.3", result.exitIp());
            assertTrue(result.pingMillis() >= 1L);
            assertEquals("user/secret -> mc.example.net:25566 status host mc.example.net", seen.get());
        }
    }

    @Test
    void privateExitStillCountsAsWorking() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            AtomicReference<String> seen = new AtomicReference<>();
            Thread fake = new Thread(() -> serveOnce(server, new byte[]{10, 0, 0, 7}, seen));
            fake.start();
            ProxyProbe.Result result = ProxyProbe.test(proxy(server.getLocalPort(), "user", "secret"), "mc.example.net",
                    (java.net.Inet4Address) InetAddress.getByName("172.65.197.160"), 25565);
            fake.join(5_000L);
            assertTrue(result.ok());
            assertNull(result.exitIp());
            assertTrue(seen.get().contains("-> 172.65.197.160:25565 status host mc.example.net"), seen.get());
        }
    }

    @Test
    void wrongPasswordFails() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            Thread fake = new Thread(() -> serveOnce(server, new byte[]{45, 1, 2, 3}, new AtomicReference<>()));
            fake.start();
            ProxyProbe.Result result = ProxyProbe.test(proxy(server.getLocalPort(), "user", "wrong"), "mc.example.net", null, 25565);
            fake.join(5_000L);
            assertFalse(result.ok());
            assertTrue(result.error().contains("password"));
        }
    }

    @Test
    void closedProxyFails() throws Exception {
        int port;
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            port = server.getLocalPort();
        }
        ProxyProbe.Result result = ProxyProbe.test(proxy(port, "", ""), "mc.example.net", null, 25565);
        assertFalse(result.ok());
        assertTrue(result.error().startsWith("Could not connect to the proxy"));
    }

    private static ProxyEntry proxy(int port, String user, String pass) {
        ProxyEntry proxy = new ProxyEntry();
        proxy.name = "test";
        proxy.host = "127.0.0.1";
        proxy.port = port;
        proxy.username = user;
        proxy.password = pass;
        return proxy;
    }

    /** Minimal dante stand-in: user/pass auth ("user"/"secret"), CONNECT by domain, then a Minecraft status server. */
    private static void serveOnce(ServerSocket server, byte[] bound, AtomicReference<String> seen) {
        try (Socket socket = server.accept()) {
            DataInputStream in = new DataInputStream(socket.getInputStream());
            OutputStream out = socket.getOutputStream();
            in.readUnsignedByte();
            in.readFully(new byte[in.readUnsignedByte()]);
            out.write(new byte[]{5, 2});
            in.readUnsignedByte();
            String user = new String(in.readNBytes(in.readUnsignedByte()), StandardCharsets.UTF_8);
            String pass = new String(in.readNBytes(in.readUnsignedByte()), StandardCharsets.UTF_8);
            boolean ok = user.equals("user") && pass.equals("secret");
            out.write(new byte[]{1, (byte) (ok ? 0 : 1)});
            if (!ok) return;
            in.readUnsignedByte();
            in.readUnsignedByte();
            in.readUnsignedByte();
            int type = in.readUnsignedByte();
            String host = type == 1 ? InetAddress.getByAddress(in.readNBytes(4)).getHostAddress()
                    : new String(in.readNBytes(in.readUnsignedByte()), StandardCharsets.US_ASCII);
            int port = in.readUnsignedShort();
            out.write(new byte[]{5, 0, 0, 1, bound[0], bound[1], bound[2], bound[3], 0, 0});

            ProxyProbe.readVarInt(in);
            ProxyProbe.readVarInt(in);
            ProxyProbe.readVarInt(in);
            String statusHost = new String(in.readNBytes(ProxyProbe.readVarInt(in)), StandardCharsets.UTF_8);
            in.readUnsignedShort();
            ProxyProbe.readVarInt(in);
            ProxyProbe.readVarInt(in);
            ProxyProbe.readVarInt(in);
            byte[] json = "{\"version\":{\"name\":\"1.21.11\",\"protocol\":774}}".getBytes(StandardCharsets.UTF_8);
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            DataOutputStream data = new DataOutputStream(body);
            ProxyProbe.writeVarInt(data, 0);
            ProxyProbe.writeVarInt(data, json.length);
            data.write(json);
            send(out, body.toByteArray());
            ProxyProbe.readVarInt(in);
            ProxyProbe.readVarInt(in);
            long payload = in.readLong();
            ByteArrayOutputStream pong = new ByteArrayOutputStream();
            DataOutputStream pongData = new DataOutputStream(pong);
            ProxyProbe.writeVarInt(pongData, 1);
            pongData.writeLong(payload);
            send(out, pong.toByteArray());
            seen.set(user + "/" + pass + " -> " + host + ":" + port + " status host " + statusHost);
        } catch (IOException ignored) {
        }
    }

    private static void send(OutputStream out, byte[] body) throws IOException {
        ByteArrayOutputStream packet = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(packet);
        ProxyProbe.writeVarInt(data, body.length);
        data.write(body);
        out.write(packet.toByteArray());
        out.flush();
    }
}
