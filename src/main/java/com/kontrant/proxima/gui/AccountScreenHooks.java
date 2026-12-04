package com.kontrant.proxima.gui;

import com.kontrant.proxima.account.AccountManager;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** "Accounts" button and the current account/proxy line on the title and multiplayer screens. */
public final class AccountScreenHooks {
    private AccountScreenHooks() {
    }

    public static void register(Consumer<Screen> openAccounts) {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            boolean title = screen instanceof TitleScreen;
            if (!title && !(screen instanceof JoinMultiplayerScreen)) return;
            // Title screen: top centre. Multiplayer: top left, its title sits in the middle.
            int buttonX = title ? width / 2 - 50 : 4;
            int buttonW = title ? 100 : 64;
            Screens.getButtons(screen).add(Button.builder(Component.literal("Accounts"), button -> openAccounts.accept(screen))
                    .bounds(buttonX, 4, buttonW, 20).build());
            int textX = buttonX + buttonW + 6;
            int textY = title ? 10 : 3;
            ScreenEvents.afterRender(screen).register((rendered, graphics, mouseX, mouseY, delta) ->
                    graphics.drawString(Minecraft.getInstance().font, AccountManager.get().statusLine(), textX, textY, 0xFFE0E0E0));
        });
    }
}
