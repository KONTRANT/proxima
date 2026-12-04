package com.kontrant.proxima;

import com.kontrant.proxima.account.AccountManager;
import com.kontrant.proxima.gui.AccountScreenHooks;
import com.kontrant.proxima.gui.AccountsScreen;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ProximaClient implements ClientModInitializer {
    public static final String MOD_ID = "proxima-accounts";
    public static final Logger LOGGER = LoggerFactory.getLogger("Proxima");

    @Override
    public void onInitializeClient() {
        AccountManager.init();
        AccountScreenHooks.register(parent -> Minecraft.getInstance().setScreen(new AccountsScreen(parent)));
    }
}
