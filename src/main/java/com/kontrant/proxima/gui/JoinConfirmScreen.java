package com.kontrant.proxima.gui;

import com.kontrant.proxima.account.AccountManager;
import com.kontrant.proxima.gui.ui.Anim;
import com.kontrant.proxima.gui.ui.Draw;
import com.kontrant.proxima.gui.ui.Fonts;
import com.kontrant.proxima.gui.ui.Palette;
import com.kontrant.proxima.gui.ui.Ui;
import com.kontrant.proxima.gui.ui.UiInput;
import com.kontrant.proxima.gui.ui.UiScale;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Shown before the first join of an account/proxy pair: server, account and proxy, then Continue or Back. */
public final class JoinConfirmScreen extends Screen {
    private static final float OPEN_MS = 220.0F;

    private final JoinMultiplayerScreen parent;
    private final ServerData server;
    private final UiInput input = new UiInput();
    private final Ui ui = new Ui();
    private final long openedAt = System.nanoTime();
    private long lastFrameNanos;

    public JoinConfirmScreen(JoinMultiplayerScreen parent, ServerData server) {
        super(Component.literal("You are joining"));
        this.parent = parent;
        this.server = server;
    }

    @Override
    protected void init() {
        input.releaseAll();
        lastFrameNanos = 0L;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        Window window = minecraft.getWindow();
        int fbW = Math.max(1, window.getWidth());
        int fbH = Math.max(1, window.getHeight());
        float pose = UiScale.poseScale(fbH, window.getGuiScale());
        Draw.pixelScale(UiScale.physical(fbH));
        float sw = UiScale.virtualWidth(fbW, fbH);
        float sh = UiScale.virtualHeight(fbH);
        input.moveTo((float) (minecraft.mouseHandler.getScaledXPos(window) / pose),
                (float) (minecraft.mouseHandler.getScaledYPos(window) / pose));
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.0F : (now - lastFrameNanos) / 1.0E9F;
        lastFrameNanos = now;

        g.pose().pushMatrix();
        g.pose().scale(pose, pose);
        ui.begin(g, input, dt, sw, sh);
        float open = Anim.easeOut(Anim.elapsed(openedAt, OPEN_MS, now));
        Draw.rect(g, 0, 0, sw, sh, Palette.withAlpha(0xFF000000, 0.5F * open));

        AccountManager manager = AccountManager.get();
        String[][] rows = {
                {"You are joining to", server.ip},
                {"with acc", minecraft.getUser().getName()},
                {"with using", manager.usingLine()},
        };
        float labelW = 0.0F;
        float valueW = 0.0F;
        for (String[] row : rows) {
            labelW = Math.max(labelW, Fonts.width(Fonts.Role.ACC_SMALL, row[0]));
            valueW = Math.max(valueW, Fonts.width(Fonts.Role.ACC_BODY, row[1]));
        }
        float face = 96.0F;
        float w = Math.max(560.0F, 40.0F + face + 28.0F + labelW + 24.0F + valueW + 40.0F);
        float h = 270.0F;
        float x = (sw - w) * 0.5F;
        float y = (sh - h) * 0.5F + 18.0F * (1.0F - open);
        Draw.shadow(g, x, y, w, h, 22.0F, 6);
        Draw.roundRect(g, x, y, w, h, 22.0F, Palette.withAlpha(0xF40B0C10, Math.max(0.05F, open)));
        Draw.roundStroke(g, x, y, w, h, 22.0F, 1.0F, Palette.withAlpha(Palette.ACCENT, 0.45F));
        ui.region("card", x, y, w, h);

        float fx = x + 40.0F;
        float fy = y + 40.0F;
        Draw.roundRect(g, fx - 3.0F, fy - 3.0F, face + 6.0F, face + 6.0F, 12.0F, 0x66000000);
        SkinFaces.draw(g, minecraft.getUser().getProfileId(), Math.round(fx), Math.round(fy), Math.round(face));
        float lx = fx + face + 28.0F;
        float vx = lx + labelW + 24.0F;
        float ry = fy + 6.0F;
        for (int i = 0; i < rows.length; i++) {
            float rowY = ry + i * 32.0F;
            Fonts.draw(g, Fonts.Role.ACC_SMALL, rows[i][0], lx, rowY + 2.0F, Palette.TEXT_MUTED);
            Fonts.draw(g, Fonts.Role.ACC_BODY, rows[i][1], vx, rowY, i == 2 ? Palette.ACCENT_HOVER : Palette.TEXT);
        }

        float bh = 44.0F;
        float by = y + h - 32.0F - bh;
        float continueW = Fonts.width(Fonts.Role.ACC_BODY, "Continue") + 64.0F;
        float backW = Fonts.width(Fonts.Role.ACC_BODY, "Back") + 56.0F;
        if (pill("continue", "Continue", x + w - 40.0F - continueW, by, continueW, bh, true)) proceed();
        if (pill("back", "Back", x + w - 40.0F - continueW - 12.0F - backW, by, backW, bh, false)) onClose();
        ui.end();
        g.pose().popMatrix();
        input.endFrame();
    }

    private boolean pill(String id, String label, float x, float y, float w, float h, boolean accent) {
        boolean click = ui.button(id, x, y, w, h);
        float hover = ui.animate(id + "#h", ui.hovered(id), 18.0F);
        float press = ui.animate(id + "#p", ui.active(id), 30.0F);
        int color = accent ? Palette.lerp(Palette.ACCENT, Palette.ACCENT_HOVER, hover) : Palette.lerp(0xFF20242C, 0xFF2C313B, hover);
        float inset = press * 1.5F;
        Draw.roundRect(ui.g(), x + inset, y + inset, w - inset * 2.0F, h - inset * 2.0F, (h - inset * 2.0F) * 0.5F, color);
        Fonts.draw(ui.g(), Fonts.Role.ACC_BODY, label, x + (w - Fonts.width(Fonts.Role.ACC_BODY, label)) * 0.5F,
                y + (h - Fonts.lineHeight(Fonts.Role.ACC_BODY)) * 0.5F, Palette.WHITE);
        return click;
    }

    private void proceed() {
        AccountManager.get().confirmJoin();
        parent.join(server);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        if (minecraft.level != null) renderBlurredBackground(g);
        else super.renderBackground(g, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        input.press(event.button());
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        input.release(event.button());
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER) {
            proceed();
            return true;
        }
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        return true;
    }
}
