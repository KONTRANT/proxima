package com.kontrant.proxima.visual;

import com.kontrant.proxima.ProximaClient;
import com.kontrant.proxima.mixin.FontAccessor;
import com.kontrant.proxima.mixin.FontManagerAccessor;
import com.kontrant.proxima.mixin.MinecraftFontManagerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontManager;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/** Provides this mod's own fonts (Geist) to its screens only. */
public final class ModFont {
    private static final Map<String, Font> cached = new HashMap<>();
    private static FontManager cachedManager;

    private ModFont() {
    }

    /** A font from {@code assets/proxima-accounts/font/<fontName>.json}; falls back to the vanilla font. */
    public static Font get(String fontName) {
        Minecraft client = Minecraft.getInstance();
        try {
            FontManager manager = ((MinecraftFontManagerAccessor) client).proxima$getFontManager();
            if (cachedManager != manager) {
                cached.clear();
                cachedManager = manager;
            }
            Font font = cached.get(fontName);
            if (font == null) {
                FontSet fontSet = ((FontManagerAccessor) manager)
                        .proxima$getFontSetRaw(Identifier.fromNamespaceAndPath(ProximaClient.MOD_ID, fontName));
                Font.Provider fallbackEffects = ((FontAccessor) client.font).proxima$getProvider();
                if (fontSet == null || fallbackEffects == null) {
                    return client.font;
                }
                font = new Font(new Font.Provider() {
                    @Override
                    public net.minecraft.client.gui.GlyphSource glyphs(net.minecraft.network.chat.FontDescription ignored) {
                        return fontSet.source(false);
                    }

                    @Override
                    public net.minecraft.client.gui.font.glyphs.EffectGlyph effect() {
                        return fallbackEffects.effect();
                    }
                });
                cached.put(fontName, font);
            }
            return font;
        } catch (Throwable ignored) {
            return client.font;
        }
    }
}
