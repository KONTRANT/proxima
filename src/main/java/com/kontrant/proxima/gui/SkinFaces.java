package com.kontrant.proxima.gui;

import com.kontrant.proxima.ProximaClient;
import com.kontrant.proxima.account.AccountManager;
import com.kontrant.proxima.account.SkinLookup;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Account faces for the lists. The default face shows until the real skin is downloaded through the account's own route
 * ({@link AccountManager#skinRoute}); an account whose proxy cannot be used keeps the default face.
 */
public final class SkinFaces {
    private static final Map<UUID, Identifier[]> FACES = new ConcurrentHashMap<>();

    private SkinFaces() {
    }

    public static void draw(GuiGraphics g, UUID uuid, int x, int y, int size) {
        PlayerFaceRenderer.draw(g, texture(uuid), x, y, size, true, false, -1);
    }

    private static Identifier texture(UUID uuid) {
        return FACES.computeIfAbsent(uuid, SkinFaces::load)[0];
    }

    private static Identifier[] load(UUID uuid) {
        Identifier[] slot = {DefaultPlayerSkin.get(uuid).body().texturePath()};
        SkinLookup.Route route = AccountManager.get().skinRoute(uuid);
        if (route == null) return slot;
        Minecraft minecraft = Minecraft.getInstance();
        CompletableFuture.supplyAsync(() -> {
                    try {
                        return SkinLookup.download(uuid, route);
                    } catch (java.io.IOException error) {
                        return null;
                    }
                }, Util.nonCriticalIoPool())
                .thenAccept(png -> {
                    if (png == null) return;
                    minecraft.execute(() -> {
                        try {
                            NativeImage image = NativeImage.read(png);
                            if (image.getWidth() != 64 || image.getHeight() != 64) { // legacy 64x32 skins keep the default face
                                image.close();
                                return;
                            }
                            Identifier id = Identifier.fromNamespaceAndPath(ProximaClient.MOD_ID, "face/" + uuid);
                            minecraft.getTextureManager().register(id, new DynamicTexture(() -> "proxima-face", image));
                            slot[0] = id;
                        } catch (java.io.IOException | RuntimeException error) {
                            // Unreadable image: keep the default face.
                        }
                    });
                })
                .exceptionally(error -> null);
        return slot;
    }
}
