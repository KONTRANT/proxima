package com.kontrant.proxima.gui;

import com.kontrant.proxima.account.AccountEntry;
import com.kontrant.proxima.account.AccountManager;
import com.kontrant.proxima.account.ProxyEntry;
import com.kontrant.proxima.account.ProxyProbe;
import com.kontrant.proxima.account.ProxyRoute;
import com.kontrant.proxima.gui.ui.Anim;
import com.kontrant.proxima.gui.ui.Draw;
import com.kontrant.proxima.gui.ui.Fonts;
import com.kontrant.proxima.gui.ui.Palette;
import com.kontrant.proxima.gui.ui.Ui;
import com.kontrant.proxima.gui.ui.UiInput;
import com.kontrant.proxima.gui.ui.UiScale;
import com.kontrant.proxima.gui.ui.Widgets;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Account manager drawn with the mod's own UI toolkit: Overview (account cards, click to copy, drag to reorder), Accounts,
 * Proxies and Matching (drag an account onto a proxy; links are animated curves).
 */
public final class AccountsScreen extends Screen {
    private static final int GOOD = 0xFF34C759;
    private static final int WARN = 0xFFFFB020;
    private static final int DANGER = 0xFF5A2328;
    private static final float OPEN_MS = 260.0F;
    private static final float VIEW_MS = 240.0F;
    private static final float TOAST_MS = 2600.0F;
    private static final float LINK_GROW_MS = 520.0F;
    private static final String DIRECT = "Direct";

    private enum Tab {
        OVERVIEW("Overview"), ACCOUNTS("Accounts"), PROXIES("Proxies"), MATCHING("Matching");

        final String label;

        Tab(String label) {
            this.label = label;
        }
    }

    private record Rect(float x, float y, float w, float h) {
        boolean contains(float px, float py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    private final Screen parent;
    private final AccountManager manager = AccountManager.get();
    private final UiInput input = new UiInput();
    private final Ui ui = new Ui();
    private final long openedAt = System.nanoTime();
    private long lastFrameNanos;
    private Tab tab = Tab.OVERVIEW;
    private long tabChangedAt = openedAt;
    private float tabIndicatorX = -1.0F;
    private float tabIndicatorW;
    private String toast = "";
    private boolean toastError;
    private long toastAt;
    private final Map<String, Long> flashes = new HashMap<>();
    private GuiGraphics g;

    // Overview
    private final float[] overviewScroll = new float[2];
    private UUID dragAccount;
    private float dragOffsetX;
    private float dragOffsetY;
    private float dragStartX;
    private float dragStartY;
    private boolean dragMoved;
    private int dragTarget;
    // Accounts
    private final float[] accountScroll = new float[2];
    private boolean addingAccount;
    private String loginProxy = "";
    private AccountManager.LoginTask login;
    /** The add panel takes a pasted session token instead of a Microsoft device-code login. */
    private boolean tokenMode;
    /** The add panel takes a pasted Microsoft refresh token instead of a device-code login. */
    private boolean refreshMode;
    private final StringBuilder fieldToken = new StringBuilder();
    private final StringBuilder fieldRefresh = new StringBuilder();
    private UUID confirmDelete;
    private UUID switching;
    // Proxies
    private final float[] proxyScroll = new float[2];
    private boolean formOpen;
    private String editingProxy;
    private final StringBuilder fieldName = new StringBuilder();
    private final StringBuilder fieldHost = new StringBuilder();
    private final StringBuilder fieldPort = new StringBuilder();
    private final StringBuilder fieldUser = new StringBuilder();
    private final StringBuilder fieldPass = new StringBuilder();
    private String confirmProxyDelete;
    private boolean formLocalDns;
    // Matching
    private final float[] matchLeftScroll = new float[2];
    private final float[] matchRightScroll = new float[2];
    private final Set<UUID> selection = new LinkedHashSet<>();
    private final Map<UUID, String> linkTarget = new HashMap<>();
    private final Map<UUID, Long> linkSince = new HashMap<>();
    private UUID linkDrag;
    private float linkDragStartX;
    private float linkDragStartY;

    public AccountsScreen(Screen parent) {
        super(Component.literal("Accounts"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        input.releaseAll();
        lastFrameNanos = 0L;
    }

    @Override
    public void onClose() {
        if (login != null && !login.finished) login.cancel();
        minecraft.setScreen(parent);
    }

    // ---- frame -------------------------------------------------------------------------------------

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        g = graphics;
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
        pollLogin();

        g.pose().pushMatrix();
        g.pose().scale(pose, pose);
        ui.begin(g, input, dt, sw, sh);
        float open = Anim.easeOut(Anim.elapsed(openedAt, OPEN_MS, now));
        float view = Anim.easeOut(Anim.elapsed(tabChangedAt, VIEW_MS, now));
        Draw.rect(g, 0, 0, sw, sh, Palette.withAlpha(0xFF000000, 0.45F * open));

        float w = Math.min(sw - 80.0F, 1180.0F);
        float h = Math.min(sh - 100.0F, 800.0F);
        float x = (sw - w) * 0.5F;
        float y = (sh - h) * 0.5F + 22.0F * (1.0F - open);
        Draw.shadow(g, x, y, w, h, 24.0F, 7);
        Draw.roundRect(g, x, y, w, h, 24.0F, Palette.withAlpha(0xF20B0C10, Math.max(0.05F, open)));
        Draw.roundStroke(g, x, y, w, h, 24.0F, 1.0F, 0x16FFFFFF);
        ui.region("card", x, y, w, h);

        renderHeader(x, y, w, open);
        float cx = x + 28.0F;
        float cw = w - 56.0F;
        float cy = y + 96.0F + 14.0F * (1.0F - view);
        float ch = y + h - 24.0F - cy;
        switch (tab) {
            case OVERVIEW -> renderOverview(cx, cy, cw, ch);
            case ACCOUNTS -> renderAccounts(cx, cy, cw, ch);
            case PROXIES -> renderProxies(cx, cy, cw, ch);
            case MATCHING -> renderMatching(cx, cy, cw, ch);
        }
        if (formOpen) renderProxyForm(sw, sh);
        renderToast(x + w * 0.5F, y + h - 18.0F, now);
        ui.end();
        g.pose().popMatrix();
        input.endFrame();
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        if (minecraft.level != null) renderBlurredBackground(graphics);
        else super.renderBackground(graphics, mouseX, mouseY, delta);
    }

    private void renderHeader(float x, float y, float w, float open) {
        float hx = x + 28.0F;
        Fonts.draw(g, Fonts.Role.ACC_HERO, "Accounts", hx, y + 22.0F, Palette.TEXT);
        ProxyRoute route = manager.route();
        int dot = switch (route.kind()) {
            case PROXY -> GOOD;
            case BLOCKED -> Palette.ERROR;
            case DIRECT -> Palette.TEXT_MUTED;
        };
        String proxy = switch (route.kind()) {
            case PROXY -> route.proxy().name;
            case BLOCKED -> "blocked";
            case DIRECT -> "direct";
        };
        float sy = y + 22.0F + Fonts.lineHeight(Fonts.Role.ACC_HERO) + 6.0F;
        float pulse = route.kind() == ProxyRoute.Kind.PROXY ? 0.65F + 0.35F * (float) Math.sin(System.nanoTime() / 3.0E8) : 1.0F;
        Draw.circle(g, hx + 4.0F, sy + 7.0F, 4.0F, Palette.withAlpha(dot, pulse));
        Fonts.draw(g, Fonts.Role.ACC_SMALL, minecraft.getUser().getName() + "  ·  " + proxy, hx + 14.0F, sy, Palette.TEXT_MUTED);

        // Segmented tabs with a sliding indicator.
        Tab[] tabs = Tab.values();
        float pad = 4.0F;
        float tabH = 40.0F;
        float[] widths = new float[tabs.length];
        float total = pad * 2.0F;
        for (int i = 0; i < tabs.length; i++) {
            widths[i] = Fonts.width(Fonts.Role.ACC_BODY, tabs[i].label) + 40.0F;
            total += widths[i];
        }
        float closeSize = 36.0F;
        float tx = x + w - 28.0F - closeSize - 16.0F - total;
        float ty = y + 26.0F;
        Draw.roundRect(g, tx, ty, total, tabH, tabH * 0.5F, 0xFF1A1D24);
        float targetX = pad;
        for (int i = 0; i < tab.ordinal(); i++) targetX += widths[i];
        if (tabIndicatorX < 0.0F) {
            tabIndicatorX = targetX;
            tabIndicatorW = widths[tab.ordinal()];
        }
        tabIndicatorX = Anim.smooth(tabIndicatorX, targetX, ui.dt(), 16.0F);
        tabIndicatorW = Anim.smooth(tabIndicatorW, widths[tab.ordinal()], ui.dt(), 16.0F);
        float pillH = tabH - pad * 2.0F;
        Draw.roundRect(g, tx + tabIndicatorX, ty + pad, tabIndicatorW, pillH, pillH * 0.5F, Palette.ACCENT);
        float cursor = tx + pad;
        for (int i = 0; i < tabs.length; i++) {
            String id = "tab#" + tabs[i].name();
            if (ui.button(id, cursor, ty + pad, widths[i], pillH) && tabs[i] != tab) switchTab(tabs[i]);
            float hover = ui.animate(id + "#h", ui.hovered(id), 18.0F);
            float centre = cursor + widths[i] * 0.5F;
            float cover = Math.max(0.0F, 1.0F - Math.abs(centre - (tx + tabIndicatorX + tabIndicatorW * 0.5F)) / (widths[i] * 0.5F));
            int color = Palette.lerp(Palette.lerp(Palette.TEXT_MUTED, Palette.TEXT, hover), Palette.WHITE, cover);
            float lw = Fonts.width(Fonts.Role.ACC_BODY, tabs[i].label);
            Fonts.draw(g, Fonts.Role.ACC_BODY, tabs[i].label, centre - lw * 0.5F, ty + (tabH - Fonts.lineHeight(Fonts.Role.ACC_BODY)) * 0.5F, color);
            cursor += widths[i];
        }
        // Close button.
        float bx = x + w - 28.0F - closeSize;
        float by = ty + (tabH - closeSize) * 0.5F;
        if (ui.button("close", bx, by, closeSize, closeSize)) onClose();
        float hover = ui.animate("close#h", ui.hovered("close"), 18.0F);
        Draw.circle(g, bx + closeSize * 0.5F, by + closeSize * 0.5F, closeSize * 0.5F, Palette.lerp(0xFF1A1D24, 0xFF3A2026, hover));
        float c = 6.0F;
        int xColor = Palette.lerp(Palette.TEXT_MUTED, Palette.ERROR, hover);
        Draw.line(g, bx + closeSize * 0.5F - c, by + closeSize * 0.5F - c, bx + closeSize * 0.5F + c, by + closeSize * 0.5F + c, 1.6F, xColor);
        Draw.line(g, bx + closeSize * 0.5F - c, by + closeSize * 0.5F + c, bx + closeSize * 0.5F + c, by + closeSize * 0.5F - c, 1.6F, xColor);
        Draw.rect(g, x + 28.0F, y + 84.0F, w - 56.0F, 1.0F, 0x0FFFFFFF);
    }

    private void switchTab(Tab next) {
        tab = next;
        tabChangedAt = System.nanoTime();
        confirmDelete = null;
        confirmProxyDelete = null;
        formOpen = false;
        selection.clear();
        linkSince.clear();
        linkTarget.clear();
        ui.clearFocus();
    }

    // ---- Overview ----------------------------------------------------------------------------------

    private void renderOverview(float x, float y, float w, float h) {
        List<AccountEntry> accounts = manager.accounts();
        if (accounts.isEmpty()) {
            emptyState(x, y, w, h, "No accounts yet", "Add account", () -> {
                switchTab(Tab.ACCOUNTS);
                addingAccount = true;
            });
            return;
        }
        int cols = w >= 900.0F ? 2 : 1;
        float gap = 16.0F;
        float cardW = (w - 12.0F - gap * (cols - 1)) / cols;
        float cardH = 120.0F;
        int rows = (accounts.size() + cols - 1) / cols;
        float contentH = rows * (cardH + gap) - gap;
        float offset = Widgets.scrollbar(ui, "ov#scroll", overviewScroll, x, y, w, h, contentH);

        // Reorder by dragging a card.
        if (dragAccount != null && input.down(0)) {
            float mx = ui.mouseX();
            float my = ui.mouseY();
            if (!dragMoved && Math.hypot(mx - dragStartX, my - dragStartY) > 5.0) dragMoved = true;
            int col = (int) Math.max(0, Math.min(cols - 1, Math.floor((mx - x) / (cardW + gap))));
            int row = (int) Math.max(0, Math.floor((my - y + offset) / (cardH + gap)));
            dragTarget = Math.max(0, Math.min(accounts.size() - 1, row * cols + col));
            float edge = 60.0F;
            if (my < y + edge) overviewScroll[1] -= 900.0F * ui.dt();
            if (my > y + h - edge) overviewScroll[1] += 900.0F * ui.dt();
        }
        List<AccountEntry> order = new ArrayList<>(accounts);
        AccountEntry dragged = null;
        if (dragAccount != null && dragMoved) {
            for (int i = 0; i < order.size(); i++) {
                if (order.get(i).uuid.equals(dragAccount)) dragged = order.remove(i);
            }
            if (dragged != null) order.add(Math.min(dragTarget, order.size()), dragged);
        }

        ui.pushClip(x - 8.0F, y - 4.0F, w + 16.0F, h + 8.0F);
        for (int i = 0; i < order.size(); i++) {
            AccountEntry account = order.get(i);
            float slotX = x + (i % cols) * (cardW + gap);
            float slotY = y + (i / cols) * (cardH + gap);
            String key = "ov#pos#" + account.uuid;
            if (account == dragged) {
                // Keep the eased position on the card so it glides into its slot after the drop.
                ui.ease(key + "x", ui.mouseX() - dragOffsetX, 1000.0F);
                ui.ease(key + "y", ui.mouseY() - dragOffsetY + offset, 1000.0F);
                continue;
            }
            float ax = ui.ease(key + "x", slotX, 14.0F);
            float ay = ui.ease(key + "y", slotY, 14.0F) - offset;
            if (ay + cardH < y - 8.0F || ay > y + h + 8.0F) continue;
            accountCard(account, ax, ay, cardW, cardH, false);
        }
        if (dragged != null) {
            accountCard(dragged, ui.mouseX() - dragOffsetX, ui.mouseY() - dragOffsetY, cardW, cardH, true);
        }
        ui.popClip();

        if (dragAccount != null && !input.down(0)) {
            if (dragMoved) {
                manager.moveAccount(dragAccount, dragTarget);
            }
            dragAccount = null;
            dragMoved = false;
        }
    }

    private void accountCard(AccountEntry account, float x, float y, float w, float h, boolean lifted) {
        String id = "ov#card#" + account.uuid;
        // One click on the card logs in with this account and its proxy; dragging reorders.
        if (!lifted && ui.button(id, x, y, w, h) && !dragMoved) loginFromCard(account);
        if (!lifted && ui.pressed(id) && dragAccount == null) {
            dragAccount = account.uuid;
            dragOffsetX = ui.mouseX() - x;
            dragOffsetY = ui.mouseY() - y;
            dragStartX = ui.mouseX();
            dragStartY = ui.mouseY();
            dragMoved = false;
        }
        boolean current = account.uuid.equals(minecraft.getUser().getProfileId());
        float hover = lifted ? 1.0F : ui.animate(id + "#h", ui.mouseIn(x, y, w, h), 14.0F);
        float lift = lifted ? 1.0F : 0.0F;
        Draw.shadow(g, x, y, w, h, 18.0F, lifted ? 6 : 2);
        Draw.roundRect(g, x, y, w, h, 18.0F, Palette.lerp(0xFF16191F, 0xFF1F232B, Math.max(hover, lift)));
        Draw.roundStroke(g, x, y, w, h, 18.0F, current ? 1.4F : 1.0F,
                current ? Palette.withAlpha(GOOD, 0.75F) : Palette.lerp(0x14FFFFFF, Palette.withAlpha(Palette.ACCENT, 0.6F), lift));

        float pad = 14.0F;
        float size = h - pad * 2.0F;
        float hx = x + pad;
        float hy = y + pad;
        Draw.roundRect(g, hx - 2.0F, hy - 2.0F, size + 4.0F, size + 4.0F, 10.0F, 0x66000000);
        face(account.uuid, hx, hy, size);
        if (current) {
            Draw.circle(g, hx + size - 2.0F, hy + 2.0F, 7.0F, 0xFF16191F);
            Draw.circle(g, hx + size - 2.0F, hy + 2.0F, 5.0F, GOOD);
        }

        float infoX = hx + size + 18.0F;
        float right = x + w - 18.0F;
        // Proxy block, top right.
        float proxyLeft = right;
        ProxyEntry proxy = account.direct() ? null : manager.proxy(account.proxy);
        if (account.direct()) {
            float pw = Fonts.width(Fonts.Role.ACC_SMALL, DIRECT);
            proxyLeft = right - pw;
            Fonts.draw(g, Fonts.Role.ACC_SMALL, DIRECT, proxyLeft, y + 20.0F, Palette.TEXT_MUTED);
        } else if (proxy == null) {
            String missing = account.proxy + " (missing)";
            float pw = Fonts.width(Fonts.Role.ACC_SMALL, missing);
            proxyLeft = right - pw;
            Fonts.draw(g, Fonts.Role.ACC_SMALL, missing, proxyLeft, y + 20.0F, Palette.ERROR);
        } else {
            String address = proxy.address();
            float nameW = Fonts.width(Fonts.Role.ACC_BODY, proxy.name) + 14.0F;
            float blockW = Math.max(nameW, Fonts.width(Fonts.Role.ACC_SMALL, address));
            proxyLeft = right - blockW;
            float blockH = Fonts.lineHeight(Fonts.Role.ACC_BODY) + Fonts.lineHeight(Fonts.Role.ACC_SMALL) + 4.0F;
            String pid = "ov#proxy#" + account.uuid;
            boolean click = !lifted && ui.button(pid, proxyLeft - 8.0F, y + 12.0F, blockW + 16.0F, blockH + 12.0F);
            float ph = ui.animate(pid + "#h", ui.hovered(pid), 18.0F);
            float flash = flash(pid);
            if (ph > 0.01F || flash > 0.0F) {
                Draw.roundRect(g, proxyLeft - 8.0F, y + 12.0F, blockW + 16.0F, blockH + 12.0F, 10.0F,
                        Palette.withAlpha(Palette.ACCENT, 0.10F * ph + 0.25F * flash));
            }
            Draw.circle(g, right - nameW + 4.0F, y + 18.0F + Fonts.lineHeight(Fonts.Role.ACC_BODY) * 0.5F, 3.5F, proxyDot(proxy));
            Fonts.draw(g, Fonts.Role.ACC_BODY, proxy.name, right - nameW + 14.0F, y + 18.0F, Palette.lerp(Palette.ACCENT_HOVER, Palette.WHITE, flash));
            Fonts.draw(g, Fonts.Role.ACC_SMALL, address, right - Fonts.width(Fonts.Role.ACC_SMALL, address),
                    y + 22.0F + Fonts.lineHeight(Fonts.Role.ACC_BODY), Palette.TEXT_MUTED);
            if (click) {
                minecraft.keyboardHandler.setClipboard(proxyLine(proxy));
                flashes.put(pid, System.nanoTime());
                show("Proxy copied · " + proxy.name, false);
            }
        }
        // Name, large.
        float sessionW = account.session() ? Fonts.width(Fonts.Role.ACC_SMALL, "SESSION") + 24.0F : 0.0F;
        String name = Fonts.ellipsize(Fonts.Role.ACC_HERO, account.name, (int) Math.max(40.0F, proxyLeft - infoX - 20.0F - sessionW));
        copyText(lifted ? null : "ov#name#" + account.uuid, Fonts.Role.ACC_HERO, name, infoX, y + 14.0F, Palette.TEXT,
                account.name, "Name copied · " + account.name);
        if (account.session()) {
            float by = y + 13.0F + (Fonts.lineHeight(Fonts.Role.ACC_HERO) - Fonts.lineHeight(Fonts.Role.ACC_SMALL) - 4.0F) * 0.5F;
            badge(infoX + Fonts.width(Fonts.Role.ACC_HERO, name) + 10.0F, by, "SESSION", Palette.ACCENT);
        }
        // UUID, bottom, centred under the name and the proxy.
        String uuid = Fonts.ellipsize(Fonts.Role.ACC_SMALL, account.uuid.toString(), (int) (right - infoX));
        copyText(lifted ? null : "ov#uuid#" + account.uuid, Fonts.Role.ACC_SMALL, uuid, infoX,
                y + h - pad - Fonts.lineHeight(Fonts.Role.ACC_SMALL) - 2.0F, 0xFF8E97A8, account.uuid.toString(), "UUID copied");
        if (manager.busy() && account.uuid.equals(switching)) {
            Draw.roundRect(g, x, y, w, h, 18.0F, 0x99000000);
            String label = "Logging in" + dots();
            Fonts.draw(g, Fonts.Role.ACC_BODY, label, x + (w - Fonts.width(Fonts.Role.ACC_BODY, "Logging in...")) * 0.5F,
                    y + (h - Fonts.lineHeight(Fonts.Role.ACC_BODY)) * 0.5F, Palette.WHITE);
        }
    }

    private void loginFromCard(AccountEntry account) {
        if (account.uuid.equals(minecraft.getUser().getProfileId())) {
            show("Already playing as " + account.name, false);
            return;
        }
        if (minecraft.level != null) {
            show("Leave the server first", true);
            return;
        }
        if (manager.busy()) return;
        switching = account.uuid;
        manager.switchTo(account, reason -> {
            switching = null;
            show(reason == null ? "Now playing as " + account.name : reason, reason != null);
        });
    }

    // ---- Accounts ----------------------------------------------------------------------------------

    private void renderAccounts(float x, float y, float w, float h) {
        if (pill("acc#add", addingAccount ? "Close" : "+ Add account", x, y, 0.0F, 38.0F, addingAccount ? 0 : 1)) {
            addingAccount = !addingAccount;
            if (!addingAccount && login != null && !login.finished) login.cancel();
            if (!addingAccount) {
                login = null;
                fieldToken.setLength(0);
                fieldRefresh.setLength(0);
            }
        }
        float cy = y + 52.0F;
        float panelH = ui.ease("acc#panelH", addingAccount ? 172.0F : 0.0F, 14.0F);
        if (panelH > 1.0F) {
            ui.pushClip(x, cy, w, panelH);
            renderLoginPanel(x, cy, w);
            ui.popClip();
            cy += panelH + 14.0F;
        }
        List<AccountEntry> accounts = manager.accounts();
        float listH = y + h - cy;
        if (accounts.isEmpty()) {
            if (!addingAccount) emptyState(x, cy, w, listH, "No accounts yet", null, null);
            return;
        }
        float rowH = 80.0F;
        float gap = 10.0F;
        float offset = Widgets.scrollbar(ui, "acc#scroll", accountScroll, x, cy, w, listH, accounts.size() * (rowH + gap) - gap);
        boolean inWorld = minecraft.level != null;
        UUID current = minecraft.getUser().getProfileId();
        ui.pushClip(x - 6.0F, cy, w + 12.0F, listH);
        for (int i = 0; i < accounts.size(); i++) {
            AccountEntry account = accounts.get(i);
            float ry = cy + i * (rowH + gap) - offset;
            if (ry + rowH < cy || ry > cy + listH) continue;
            float rw = w - 14.0F;
            String id = "acc#row#" + account.uuid;
            ui.region(id, x, ry, rw, rowH);
            float hover = ui.animate(id + "#h", ui.mouseIn(x, ry, rw, rowH), 14.0F);
            Draw.roundRect(g, x, ry, rw, rowH, 16.0F, Palette.lerp(0xFF16191F, 0xFF1D2129, hover));
            boolean isCurrent = account.uuid.equals(current);
            Draw.roundStroke(g, x, ry, rw, rowH, 16.0F, 1.0F, isCurrent ? Palette.withAlpha(GOOD, 0.6F) : 0x12FFFFFF);
            float size = 48.0F;
            face(account.uuid, x + 14.0F, ry + (rowH - size) * 0.5F, size);
            float tx = x + 14.0F + size + 16.0F;
            Fonts.draw(g, Fonts.Role.ACC_BODY, account.name, tx, ry + 20.0F, Palette.TEXT);
            int stateColor = !account.canLogin() ? Palette.ERROR : account.tokenValid() ? GOOD : account.session() ? Palette.ERROR : WARN;
            String state = account.session()
                    ? "session token   ·   " + (!account.canLogin() ? "add it again" : account.sessionExpired() ? "expired" : "valid")
                    : !account.canLogin() ? "sign in again" : account.tokenValid() ? "ready" : "token will refresh";
            boolean blocked = manager.route(account).kind() == ProxyRoute.Kind.BLOCKED;
            float sy = ry + 24.0F + Fonts.lineHeight(Fonts.Role.ACC_BODY);
            Draw.circle(g, tx + 4.0F, sy + 7.0F, 3.5F, stateColor);
            String detail = state + "   ·   " + (account.direct() ? DIRECT : account.proxy);
            Fonts.draw(g, Fonts.Role.ACC_SMALL, detail, tx + 14.0F, sy, blocked ? Palette.ERROR : Palette.TEXT_MUTED);
            if (isCurrent) {
                float nw = Fonts.width(Fonts.Role.ACC_BODY, account.name);
                badge(tx + nw + 10.0F, ry + 20.0F, "ACTIVE", GOOD);
            }

            float bh = 34.0F;
            float by = ry + (rowH - bh) * 0.5F;
            float bx = x + rw - 14.0F;
            boolean deleting = account.uuid.equals(confirmDelete);
            float dw = pillWidth(deleting ? "Sure?" : "Delete");
            bx -= dw;
            if (pill("acc#del#" + account.uuid, deleting ? "Sure?" : "Delete", bx, by, dw, bh, 2)) {
                if (deleting) {
                    manager.removeAccount(account);
                    confirmDelete = null;
                    show(account.name + " deleted", false);
                } else {
                    confirmDelete = account.uuid;
                }
            }
            float rfw = pillWidth("Refresh");
            bx -= rfw + 8.0F;
            if (pill("acc#ref#" + account.uuid, "Refresh", bx, by, rfw, bh, 0) && !manager.busy()) {
                switching = account.uuid;
                manager.refresh(account, reason -> {
                    switching = null;
                    show(reason == null ? account.name + (account.session() ? " · session token valid" : " · token refreshed") : reason,
                            reason != null);
                });
            }
            boolean thisBusy = manager.busy() && account.uuid.equals(switching);
            String loginLabel = thisBusy ? "Logging in" + dots() : isCurrent ? "Log in again" : "Log in";
            float gw = Math.max(pillWidth("Logging in..."), pillWidth(loginLabel));
            bx -= gw + 8.0F;
            if (pill("acc#login#" + account.uuid, loginLabel, bx, by, gw, bh, inWorld ? 0 : 1)) {
                confirmDelete = null;
                if (inWorld) {
                    show("Leave the server first", true);
                } else if (!manager.busy()) {
                    switching = account.uuid;
                    manager.switchTo(account, reason -> {
                        switching = null;
                        show(reason == null ? "Now playing as " + account.name : reason, reason != null);
                    });
                }
            }
        }
        ui.popClip();
    }

    private void renderLoginPanel(float x, float y, float w) {
        float h = 172.0F;
        Draw.roundRect(g, x, y, w - 14.0F, h, 16.0F, 0xFF14171D);
        Draw.roundStroke(g, x, y, w - 14.0F, h, 16.0F, 1.0F, Palette.withAlpha(Palette.ACCENT, 0.35F));
        AccountManager.LoginTask task = login;
        float px = x + 20.0F;
        if (task == null || task.finished) {
            float mw = pillWidth("Microsoft");
            boolean pasteMode = tokenMode || refreshMode;
            if (pill("acc#mode#ms", "Microsoft", px, y + 20.0F, mw, 30.0F, pasteMode ? 0 : 1) && pasteMode) {
                tokenMode = false;
                refreshMode = false;
                login = null;
            }
            float sw = pillWidth("Session token");
            if (pill("acc#mode#token", "Session token", px + mw + 8.0F, y + 20.0F, sw, 30.0F,
                    tokenMode ? 1 : 0) && !tokenMode) {
                tokenMode = true;
                refreshMode = false;
                login = null;
            }
            if (pill("acc#mode#refresh", "Refresh token", px + mw + 8.0F + sw + 8.0F, y + 20.0F,
                    pillWidth("Refresh token"), 30.0F, refreshMode ? 1 : 0) && !refreshMode) {
                refreshMode = true;
                tokenMode = false;
                login = null;
            }
            task = login;
            float ry = y + 40.0F;
            Fonts.draw(g, Fonts.Role.ACC_SMALL, "Proxy", px, ry + 22.0F, Palette.TEXT_MUTED);
            List<String> options = proxyOptions();
            int picked = Widgets.dropdown(ui, "acc#loginproxy", px, ry + 42.0F, 280.0F, 38.0F,
                    loginProxy.isEmpty() ? DIRECT : loginProxy, options);
            if (picked >= 0) loginProxy = picked == 0 ? "" : options.get(picked);
            boolean failed = task != null && task.error != null;
            if (tokenMode) {
                float tx = px + 296.0F;
                float aw = pillWidth("Add");
                float tw = x + w - 14.0F - 20.0F - aw - 12.0F - tx;
                Fonts.draw(g, Fonts.Role.ACC_SMALL, "Session token", tx, ry + 22.0F, Palette.TEXT_MUTED);
                Widgets.textField(ui, "acc#token", tx, ry + 42.0F, tw, 38.0F, fieldToken, 8192, c -> c > ' ', "Paste with Ctrl+V", true);
                if (pill("acc#addtoken", "Add", tx + tw + 12.0F, ry + 42.0F, aw, 38.0F, 1)) {
                    login = manager.addSession(fieldToken.toString(), loginProxy);
                }
            } else if (refreshMode) {
                float tx = px + 296.0F;
                float aw = pillWidth("Add");
                float tw = x + w - 14.0F - 20.0F - aw - 12.0F - tx;
                Fonts.draw(g, Fonts.Role.ACC_SMALL, "Refresh token", tx, ry + 22.0F, Palette.TEXT_MUTED);
                Widgets.textField(ui, "acc#refresh", tx, ry + 42.0F, tw, 38.0F, fieldRefresh, 8192, c -> c > ' ', "Paste with Ctrl+V", true);
                if (pill("acc#addrefresh", "Add", tx + tw + 12.0F, ry + 42.0F, aw, 38.0F, 1)) {
                    login = manager.addRefreshToken(fieldRefresh.toString(), loginProxy);
                }
            } else if (pill("acc#getcode", failed ? "New code" : "Get code", px + 296.0F, ry + 42.0F, 0.0F, 38.0F, 1)) {
                login = manager.startLogin(loginProxy);
            }
            if (failed) {
                Fonts.draw(g, Fonts.Role.ACC_SMALL, Fonts.ellipsize(Fonts.Role.ACC_SMALL, task.error, (int) (w - 60.0F)), px, ry + 94.0F, Palette.ERROR);
            }
            return;
        }
        if (task.link == null) {
            Fonts.draw(g, Fonts.Role.ACC_BODY, (tokenMode || refreshMode ? "Checking token" : "Getting code") + dots(), px, y + 52.0F, Palette.TEXT_MUTED);
        } else {
            // The code, large, in its own box; the link below it copies on click.
            String code = task.code == null ? "" : task.code;
            float codeW = Fonts.width(Fonts.Role.ACC_HERO, code) + 40.0F;
            Draw.roundRect(g, px, y + 20.0F, codeW, 50.0F, 12.0F, 0xFF1D2230);
            copyText("acc#code", Fonts.Role.ACC_HERO, code, px + 20.0F, y + 20.0F + (50.0F - Fonts.lineHeight(Fonts.Role.ACC_HERO)) * 0.5F,
                    Palette.WHITE, code, "Code copied");
            String link = Fonts.ellipsize(Fonts.Role.ACC_BODY, task.link, (int) (w - 260.0F));
            copyText("acc#link", Fonts.Role.ACC_BODY, link, px, y + 88.0F, Palette.ACCENT_HOVER, task.link, "Link copied · open it in a private window");
            Fonts.draw(g, Fonts.Role.ACC_SMALL, "waiting" + dots(), px + codeW + 18.0F, y + 38.0F, Palette.TEXT_MUTED);
        }
        float cw = pillWidth("Cancel");
        if (pill("acc#abort", "Cancel", x + w - 14.0F - 20.0F - cw, y + h - 20.0F - 36.0F, cw, 36.0F, 0)) {
            task.cancel();
            login = null;
        }
    }

    private void pollLogin() {
        AccountManager.LoginTask task = login;
        if (task == null || !task.finished || task.added == null) return;
        login = null;
        addingAccount = false;
        fieldToken.setLength(0);
        fieldRefresh.setLength(0);
        show(task.added.name + (task.added.session() ? " added (session)" : " added"), false);
    }

    // ---- Proxies -----------------------------------------------------------------------------------

    private void renderProxies(float x, float y, float w, float h) {
        if (pill("px#add", "+ Add proxy", x, y, 0.0F, 38.0F, 1)) openForm(null);
        float tw = pillWidth("Test all");
        if (pill("px#testall", "Test all", x + pillWidth("+ Add proxy") + 10.0F, y, tw, 38.0F, 0)) {
            for (ProxyEntry proxy : manager.proxies()) manager.test(proxy.name);
        }
        List<ProxyEntry> proxies = manager.proxies();
        float cy = y + 52.0F;
        float listH = y + h - cy;
        if (proxies.isEmpty()) {
            emptyState(x, cy, w, listH, "No proxies yet", null, null);
            return;
        }
        float rowH = 80.0F;
        float gap = 10.0F;
        float offset = Widgets.scrollbar(ui, "px#scroll", proxyScroll, x, cy, w, listH, proxies.size() * (rowH + gap) - gap);
        ui.pushClip(x - 6.0F, cy, w + 12.0F, listH);
        for (int i = 0; i < proxies.size(); i++) {
            ProxyEntry proxy = proxies.get(i);
            float ry = cy + i * (rowH + gap) - offset;
            if (ry + rowH < cy || ry > cy + listH) continue;
            float rw = w - 14.0F;
            String id = "px#row#" + proxy.name;
            ui.region(id, x, ry, rw, rowH);
            float hover = ui.animate(id + "#h", ui.mouseIn(x, ry, rw, rowH), 14.0F);
            Draw.roundRect(g, x, ry, rw, rowH, 16.0F, Palette.lerp(0xFF16191F, 0xFF1D2129, hover));
            Draw.roundStroke(g, x, ry, rw, rowH, 16.0F, 1.0F, 0x12FFFFFF);

            boolean testing = manager.testing(proxy.name);
            float dotAlpha = testing ? 0.35F + 0.65F * (0.5F + 0.5F * (float) Math.sin(System.nanoTime() / 1.2E8)) : 1.0F;
            float dx = x + 26.0F;
            float midY = ry + rowH * 0.5F;
            Draw.circle(g, dx, midY, 7.0F, Palette.withAlpha(proxyDot(proxy), 0.18F * dotAlpha));
            Draw.circle(g, dx, midY, 4.0F, Palette.withAlpha(proxyDot(proxy), dotAlpha));
            float tx = x + 48.0F;
            Fonts.draw(g, Fonts.Role.ACC_BODY, proxy.name, tx, ry + 20.0F, Palette.TEXT);
            int used = manager.accountsUsing(proxy.name);
            badge(tx + Fonts.width(Fonts.Role.ACC_BODY, proxy.name) + 10.0F, ry + 20.0F, used + (used == 1 ? " account" : " accounts"), Palette.ACCENT);
            String result;
            int color;
            ProxyProbe.Result probe = manager.testResult(proxy.name);
            if (testing) {
                result = "testing" + dots();
                color = Palette.TEXT_MUTED;
            } else if (probe == null) {
                result = proxy.address();
                color = Palette.TEXT_MUTED;
            } else if (probe.ok()) {
                result = proxy.address() + "   ·   exit " + (probe.exitIp() == null ? "unreadable" : probe.exitIp()) + "   ·   " + probe.pingMillis() + " ms";
                color = GOOD;
            } else {
                result = proxy.address() + "   ·   " + probe.error();
                color = Palette.ERROR;
            }
            float bh = 34.0F;
            float by = ry + (rowH - bh) * 0.5F;
            float bx = x + rw - 14.0F;
            boolean deleting = proxy.name.equals(confirmProxyDelete);
            String deleteLabel = deleting ? (used > 0 ? "Delete (" + used + " in use)" : "Sure?") : "Delete";
            float dw = pillWidth(deleteLabel);
            bx -= dw;
            if (pill("px#del#" + proxy.name, deleteLabel, bx, by, dw, bh, 2)) {
                if (deleting) {
                    manager.removeProxy(proxy.name);
                    confirmProxyDelete = null;
                    show(proxy.name + " deleted", used > 0);
                } else {
                    confirmProxyDelete = proxy.name;
                }
            }
            float ew = pillWidth("Edit");
            bx -= ew + 8.0F;
            if (pill("px#edit#" + proxy.name, "Edit", bx, by, ew, bh, 0)) openForm(proxy);
            float tw2 = pillWidth("Test");
            bx -= tw2 + 8.0F;
            if (pill("px#test#" + proxy.name, "Test", bx, by, tw2, bh, 1)) manager.test(proxy.name);
            Fonts.draw(g, Fonts.Role.ACC_SMALL, Fonts.ellipsize(Fonts.Role.ACC_SMALL, result, (int) (bx - tx - 16.0F)), tx,
                    ry + 24.0F + Fonts.lineHeight(Fonts.Role.ACC_BODY), color);
        }
        ui.popClip();
    }

    private void openForm(ProxyEntry proxy) {
        formOpen = true;
        editingProxy = proxy == null ? null : proxy.name;
        set(fieldName, proxy == null ? "" : proxy.name);
        set(fieldHost, proxy == null ? "" : proxy.host);
        set(fieldPort, proxy == null ? "" : Integer.toString(proxy.port));
        set(fieldUser, proxy == null ? "" : proxy.username);
        set(fieldPass, proxy == null ? "" : proxy.password);
        formLocalDns = proxy != null && proxy.localDns;
        ui.focus("pf#name");
    }

    private void renderProxyForm(float sw, float sh) {
        ui.region("pf#block", 0, 0, sw, sh);
        Draw.rect(g, 0, 0, sw, sh, 0x8C000000);
        float w = 520.0F;
        float h = 480.0F;
        float x = (sw - w) * 0.5F;
        float y = (sh - h) * 0.5F;
        Draw.shadow(g, x, y, w, h, 22.0F, 6);
        Draw.roundRect(g, x, y, w, h, 22.0F, 0xFF101217);
        Draw.roundStroke(g, x, y, w, h, 22.0F, 1.0F, Palette.withAlpha(Palette.ACCENT, 0.4F));
        ui.region("pf#card", x, y, w, h);
        Fonts.draw(g, Fonts.Role.ACC_BODY, editingProxy == null ? "New proxy" : editingProxy, x + 28.0F, y + 26.0F, Palette.TEXT);
        float fy = y + 70.0F;
        float fieldX = x + 28.0F;
        float fieldW = w - 56.0F;
        fy = formField("pf#name", "Name", fieldName, 24, null, false, fieldX, fy, fieldW);
        float half = (fieldW - 12.0F) * 0.68F;
        Fonts.draw(g, Fonts.Role.ACC_SMALL, "IP", fieldX, fy, Palette.TEXT_MUTED);
        Fonts.draw(g, Fonts.Role.ACC_SMALL, "Port", fieldX + half + 12.0F, fy, Palette.TEXT_MUTED);
        float iy = fy + Fonts.lineHeight(Fonts.Role.ACC_SMALL) + 6.0F;
        Widgets.textField(ui, "pf#host", fieldX, iy, half, 38.0F, fieldHost, 64, c -> c != ' ', "1.2.3.4");
        Widgets.textField(ui, "pf#port", fieldX + half + 12.0F, iy, fieldW - half - 12.0F, 38.0F, fieldPort, 5, Character::isDigit, "1080");
        fy = iy + 38.0F + 14.0F;
        fy = formField("pf#user", "Username", fieldUser, 64, null, false, fieldX, fy, fieldW);
        fy = formField("pf#pass", "Password", fieldPass, 128, null, true, fieldX, fy, fieldW);
        if (Widgets.switchToggle(ui, "pf#localdns", fieldX, fy, 44.0F, 24.0F, formLocalDns)) formLocalDns = !formLocalDns;
        Fonts.draw(g, Fonts.Role.ACC_SMALL, "Resolve server names on this PC (only for IPv4-only proxies)",
                fieldX + 56.0F, fy + (24.0F - Fonts.lineHeight(Fonts.Role.ACC_SMALL)) * 0.5F, Palette.TEXT_MUTED);
        float by = y + h - 28.0F - 40.0F;
        float sw2 = pillWidth("Save") + 20.0F;
        if (pill("pf#save", "Save", x + w - 28.0F - sw2, by, sw2, 40.0F, 1)) saveProxy();
        float cw = pillWidth("Cancel");
        if (pill("pf#cancel", "Cancel", x + w - 28.0F - sw2 - 10.0F - cw, by, cw, 40.0F, 0)) formOpen = false;
        for (KeyEvent key : input.keys()) {
            if (key.key() == GLFW.GLFW_KEY_ENTER || key.key() == GLFW.GLFW_KEY_KP_ENTER) {
                if (ui.focused("pf#pass") || !ui.anyTextFocused()) saveProxy();
            } else if (key.key() == GLFW.GLFW_KEY_TAB) {
                String[] order = {"pf#name", "pf#host", "pf#port", "pf#user", "pf#pass"};
                for (int i = 0; i < order.length; i++) {
                    if (ui.focused(order[i])) {
                        ui.focus(order[(i + 1) % order.length]);
                        break;
                    }
                }
            }
        }
    }

    private float formField(String id, String label, StringBuilder value, int max, java.util.function.Predicate<Character> filter,
                            boolean masked, float x, float y, float w) {
        Fonts.draw(g, Fonts.Role.ACC_SMALL, label, x, y, Palette.TEXT_MUTED);
        float iy = y + Fonts.lineHeight(Fonts.Role.ACC_SMALL) + 6.0F;
        Widgets.textField(ui, id, x, iy, w, 38.0F, value, max, filter, null, masked);
        return iy + 38.0F + 14.0F;
    }

    private void saveProxy() {
        if (!formOpen) return;
        String name = fieldName.toString().trim();
        String host = fieldHost.toString().trim();
        int port;
        try {
            port = fieldPort.isEmpty() ? 1080 : Integer.parseInt(fieldPort.toString());
        } catch (NumberFormatException error) {
            port = -1;
        }
        if (name.isEmpty()) {
            show("A name is required", true);
            return;
        }
        if (!name.equals(editingProxy) && manager.proxy(name) != null) {
            show(name + " already exists", true);
            return;
        }
        if (host.isEmpty() || port < 1 || port > 65535) {
            show("IP and port are required", true);
            return;
        }
        ProxyEntry proxy = new ProxyEntry();
        proxy.name = name;
        proxy.host = host;
        proxy.port = port;
        proxy.username = fieldUser.toString().trim();
        proxy.password = fieldPass.toString();
        proxy.localDns = formLocalDns;
        manager.putProxy(editingProxy, proxy);
        formOpen = false;
        ui.clearFocus();
        show(name + " saved", false);
        manager.test(name);
    }

    // ---- Matching ----------------------------------------------------------------------------------

    private void renderMatching(float x, float y, float w, float h) {
        List<AccountEntry> accounts = manager.accounts();
        List<ProxyEntry> proxies = manager.proxies();
        float colW = Math.min(360.0F, w * 0.36F);
        float leftX = x;
        float rightX = x + w - colW;
        float rowH = 64.0F;
        float gap = 10.0F;
        long now = System.nanoTime();

        float leftOffset = Widgets.scrollbar(ui, "m#left", matchLeftScroll, leftX, y, colW + 14.0F, h, accounts.size() * (rowH + gap) - gap);
        float rightOffset = Widgets.scrollbar(ui, "m#right", matchRightScroll, rightX - 14.0F, y, colW + 14.0F, h,
                (proxies.size() + 1) * (rowH + gap) - gap);

        Map<UUID, Rect> accountRects = new HashMap<>();
        for (int i = 0; i < accounts.size(); i++) {
            accountRects.put(accounts.get(i).uuid, new Rect(leftX, y + i * (rowH + gap) - leftOffset, colW, rowH));
        }
        Map<String, Rect> proxyRects = new HashMap<>();
        proxyRects.put("", new Rect(rightX, y - rightOffset, colW, rowH));
        for (int i = 0; i < proxies.size(); i++) {
            proxyRects.put(proxies.get(i).name, new Rect(rightX, y + (i + 1) * (rowH + gap) - rightOffset, colW, rowH));
        }
        String hoveredProxy = null;
        for (Map.Entry<String, Rect> entry : proxyRects.entrySet()) {
            if (entry.getValue().contains(ui.mouseX(), ui.mouseY()) && ui.mouseY() >= y && ui.mouseY() < y + h) hoveredProxy = entry.getKey();
        }
        UUID hoveredAccount = null;
        for (Map.Entry<UUID, Rect> entry : accountRects.entrySet()) {
            if (entry.getValue().contains(ui.mouseX(), ui.mouseY()) && ui.mouseY() >= y && ui.mouseY() < y + h) hoveredAccount = entry.getKey();
        }

        // Links: thin curves that grow in when made, with a small pulse running along them.
        ui.pushClip(x - 8.0F, y, w + 16.0F, h);
        for (AccountEntry account : accounts) {
            String target = account.direct() ? "" : account.proxy;
            Rect from = accountRects.get(account.uuid);
            Rect to = proxyRects.get(target);
            if (!target.equals(linkTarget.get(account.uuid))) {
                linkTarget.put(account.uuid, target);
                linkSince.put(account.uuid, now);
            }
            if (to == null || (account.uuid.equals(linkDrag))) continue;
            float grow = Anim.easeOut(Anim.elapsed(linkSince.getOrDefault(account.uuid, now), LINK_GROW_MS, now));
            boolean hot = target.equals(hoveredProxy) || account.uuid.equals(hoveredAccount);
            int color = target.isEmpty() ? Palette.withAlpha(Palette.TEXT_MUTED, hot ? 0.75F : 0.30F)
                    : Palette.withAlpha(Palette.ACCENT_HOVER, hot ? 0.95F : 0.50F);
            float ax = from.x + from.w;
            float ay = from.y + from.h * 0.5F;
            float bx = to.x;
            float by = to.y + to.h * 0.5F;
            curve(ax, ay, bx, by, grow, hot ? 1.8F : 1.2F, color, true);
            if (grow >= 1.0F && !target.isEmpty()) {
                float t = (float) ((now / 1.6E9 + (account.uuid.hashCode() & 0xFFFF) / 65535.0) % 1.0);
                float[] p = bezier(ax, ay, bx, by, t);
                Draw.circle(g, p[0], p[1], hot ? 3.0F : 2.2F, Palette.withAlpha(Palette.WHITE, hot ? 0.95F : 0.6F));
            }
        }
        // Live link while dragging from an account.
        if (linkDrag != null && accountRects.containsKey(linkDrag)) {
            Rect from = accountRects.get(linkDrag);
            Rect over = hoveredProxy == null ? null : proxyRects.get(hoveredProxy);
            float ex = over == null ? ui.mouseX() : over.x;
            float ey = over == null ? ui.mouseY() : over.y + over.h * 0.5F;
            curve(from.x + from.w, from.y + from.h * 0.5F, ex, ey, 1.0F, 1.8F, Palette.withAlpha(Palette.ACCENT_HOVER, 0.95F), false);
            Draw.circle(g, ex, ey, 4.0F, Palette.ACCENT_HOVER);
        }

        // Account column.
        for (AccountEntry account : accounts) {
            Rect r = accountRects.get(account.uuid);
            if (r.y + r.h < y || r.y > y + h) continue;
            String id = "m#acc#" + account.uuid;
            ui.button(id, r.x, r.y, r.w, r.h);
            if (ui.pressed(id)) {
                linkDrag = account.uuid;
                linkDragStartX = ui.mouseX();
                linkDragStartY = ui.mouseY();
            }
            boolean selected = selection.contains(account.uuid);
            float hover = ui.animate(id + "#h", account.uuid.equals(hoveredAccount) || account.uuid.equals(linkDrag), 14.0F);
            float sel = ui.animate(id + "#s", selected, 14.0F);
            Draw.roundRect(g, r.x, r.y, r.w, r.h, 14.0F, Palette.lerp(Palette.lerp(0xFF16191F, 0xFF1D2129, hover), 0xFF1B2A44, sel));
            Draw.roundStroke(g, r.x, r.y, r.w, r.h, 14.0F, 1.0F, Palette.lerp(0x12FFFFFF, Palette.ACCENT, sel));
            float size = 36.0F;
            face(account.uuid, r.x + 12.0F, r.y + (r.h - size) * 0.5F, size);
            Fonts.draw(g, Fonts.Role.ACC_BODY, Fonts.ellipsize(Fonts.Role.ACC_BODY, account.name, (int) (r.w - 80.0F)), r.x + 60.0F,
                    r.y + (r.h - Fonts.lineHeight(Fonts.Role.ACC_BODY)) * 0.5F, Palette.TEXT);
            boolean linked = !account.direct() && manager.proxy(account.proxy) != null;
            float kx = r.x + r.w;
            float ky = r.y + r.h * 0.5F;
            Draw.circle(g, kx, ky, 6.0F, 0xFF0B0C10);
            Draw.circle(g, kx, ky, 4.0F, linked ? Palette.ACCENT_HOVER : account.direct() ? Palette.TEXT_MUTED : Palette.ERROR);
        }

        // Proxy column ("Direct" first).
        for (int i = -1; i < proxies.size(); i++) {
            ProxyEntry proxy = i < 0 ? null : proxies.get(i);
            String name = proxy == null ? "" : proxy.name;
            Rect r = proxyRects.get(name);
            if (r.y + r.h < y || r.y > y + h) continue;
            String id = "m#px#" + name;
            boolean click = ui.button(id, r.x, r.y, r.w, r.h);
            boolean target = name.equals(hoveredProxy) && linkDrag != null;
            float hover = ui.animate(id + "#h", name.equals(hoveredProxy), 14.0F);
            float glow = ui.animate(id + "#t", target, 18.0F);
            Draw.roundRect(g, r.x, r.y, r.w, r.h, 14.0F, Palette.lerp(Palette.lerp(0xFF16191F, 0xFF1D2129, hover), 0xFF1B2A44, glow));
            Draw.roundStroke(g, r.x, r.y, r.w, r.h, 14.0F, 1.0F, Palette.lerp(0x12FFFFFF, Palette.ACCENT, glow));
            int count = 0;
            for (AccountEntry account : accounts) {
                if (name.equals(account.direct() ? "" : account.proxy)) count++;
            }
            float tx = r.x + 22.0F;
            if (proxy == null) {
                Fonts.draw(g, Fonts.Role.ACC_BODY, DIRECT, tx, r.y + (r.h - Fonts.lineHeight(Fonts.Role.ACC_BODY)) * 0.5F, Palette.TEXT_MUTED);
            } else {
                Fonts.draw(g, Fonts.Role.ACC_BODY, Fonts.ellipsize(Fonts.Role.ACC_BODY, proxy.name, (int) (r.w - 90.0F)), tx, r.y + 10.0F, Palette.TEXT);
                Fonts.draw(g, Fonts.Role.ACC_SMALL, proxy.address(), tx, r.y + 14.0F + Fonts.lineHeight(Fonts.Role.ACC_BODY), Palette.TEXT_MUTED);
            }
            if (count > 0) {
                String c = Integer.toString(count);
                float bw = Math.max(26.0F, Fonts.width(Fonts.Role.ACC_SMALL, c) + 16.0F);
                Draw.roundRect(g, r.x + r.w - 16.0F - bw, r.y + (r.h - 22.0F) * 0.5F, bw, 22.0F, 11.0F,
                        proxy == null ? 0xFF262A33 : Palette.withAlpha(Palette.ACCENT, 0.25F));
                Fonts.draw(g, Fonts.Role.ACC_SMALL, c, r.x + r.w - 16.0F - bw + (bw - Fonts.width(Fonts.Role.ACC_SMALL, c)) * 0.5F,
                        r.y + (r.h - Fonts.lineHeight(Fonts.Role.ACC_SMALL)) * 0.5F, Palette.TEXT);
            }
            Draw.circle(g, r.x, r.y + r.h * 0.5F, 6.0F, 0xFF0B0C10);
            Draw.circle(g, r.x, r.y + r.h * 0.5F, 4.0F, count > 0 ? (proxy == null ? Palette.TEXT_MUTED : Palette.ACCENT_HOVER) : 0xFF3A3F4A);
            if (click && linkDrag == null && !selection.isEmpty()) assign(new ArrayList<>(selection), name);
        }
        ui.popClip();

        if (accounts.isEmpty()) {
            Fonts.draw(g, Fonts.Role.ACC_BODY, "No accounts yet", leftX + 8.0F, y + 8.0F, Palette.TEXT_MUTED);
        }

        // Drop the drag line: on a proxy assigns, on the same account without moving toggles the selection.
        if (linkDrag != null && !input.down(0)) {
            UUID dragged = linkDrag;
            linkDrag = null;
            boolean moved = Math.hypot(ui.mouseX() - linkDragStartX, ui.mouseY() - linkDragStartY) > 6.0;
            if (hoveredProxy != null) {
                List<UUID> targets = new ArrayList<>(selection);
                if (!targets.contains(dragged)) targets = List.of(dragged);
                assign(targets, hoveredProxy);
            } else if (!moved) {
                if (!selection.remove(dragged)) selection.add(dragged);
            }
        }
    }

    private void assign(List<UUID> uuids, String proxyName) {
        List<String> names = new ArrayList<>();
        for (AccountEntry account : manager.accounts()) {
            if (uuids.contains(account.uuid)) {
                manager.setProxy(account, proxyName);
                names.add(account.name);
            }
        }
        selection.clear();
        if (!names.isEmpty()) show(String.join(", ", names) + "  →  " + (proxyName.isEmpty() ? DIRECT : proxyName), false);
    }

    private void curve(float ax, float ay, float bx, float by, float progress, float thickness, int color, boolean cached) {
        if (progress <= 0.0F) return;
        int steps = 40;
        Draw.Coverage coverage = new Draw.Coverage();
        float[] previous = bezier(ax, ay, bx, by, 0.0F);
        int last = Math.max(1, Math.round(steps * progress));
        for (int i = 1; i <= last; i++) {
            float[] point = bezier(ax, ay, bx, by, i / (float) steps);
            coverage.segment(previous[0], previous[1], point[0], point[1], thickness);
            previous = point;
        }
        if (cached) coverage.fill(g, color);
        else coverage.fillUncached(g, color);
    }

    private static float[] bezier(float ax, float ay, float bx, float by, float t) {
        float dx = Math.max(60.0F, (bx - ax) * 0.5F);
        float c1x = ax + dx;
        float c2x = bx - dx;
        float u = 1.0F - t;
        float px = u * u * u * ax + 3 * u * u * t * c1x + 3 * u * t * t * c2x + t * t * t * bx;
        float py = u * u * u * ay + 3 * u * u * t * ay + 3 * u * t * t * by + t * t * t * by;
        return new float[]{px, py};
    }

    // ---- shared pieces -----------------------------------------------------------------------------

    /** Pill button; style 0 neutral, 1 accent, 2 danger. A width of 0 sizes it to the label. */
    private boolean pill(String id, String label, float x, float y, float w, float h, int style) {
        if (w <= 0.0F) w = pillWidth(label);
        boolean click = ui.button(id, x, y, w, h);
        float hover = ui.animate(id + "#h", ui.hovered(id), 18.0F);
        float press = ui.animate(id + "#p", ui.active(id), 30.0F);
        int base = switch (style) {
            case 1 -> Palette.lerp(Palette.ACCENT, Palette.ACCENT_HOVER, hover);
            case 2 -> Palette.lerp(0xFF2A1A1E, DANGER, hover);
            default -> Palette.lerp(0xFF20242C, 0xFF2C313B, hover);
        };
        float inset = press * 1.5F;
        Draw.roundRect(g, x + inset, y + inset, w - inset * 2.0F, h - inset * 2.0F, (h - inset * 2.0F) * 0.5F, base);
        Fonts.Role role = h < 36.0F ? Fonts.Role.ACC_SMALL : Fonts.Role.ACC_BODY;
        int textColor = style == 2 ? Palette.lerp(0xFFFF8A8F, Palette.WHITE, hover) : style == 1 ? Palette.WHITE : Palette.TEXT;
        Fonts.draw(g, role, label, x + (w - Fonts.width(role, label)) * 0.5F, y + (h - Fonts.lineHeight(role)) * 0.5F, textColor);
        return click;
    }

    private static float pillWidth(String label) {
        return Fonts.width(Fonts.Role.ACC_BODY, label) + 36.0F;
    }

    private void badge(float x, float y, String text, int color) {
        float w = Fonts.width(Fonts.Role.ACC_SMALL, text) + 14.0F;
        float h = Fonts.lineHeight(Fonts.Role.ACC_SMALL) + 4.0F;
        Draw.roundRect(g, x, y + 1.0F, w, h, h * 0.5F, Palette.withAlpha(color, 0.18F));
        Fonts.draw(g, Fonts.Role.ACC_SMALL, text, x + 7.0F, y + 3.0F, color);
    }

    /** Text that copies {@code copied} on click, with a hover tint and a short flash. A null id is display only. */
    private void copyText(String id, Fonts.Role role, String shown, float x, float y, int color, String copied, String done) {
        float w = Fonts.width(role, shown);
        float lh = Fonts.lineHeight(role);
        if (id == null) {
            Fonts.draw(g, role, shown, x, y, color);
            return;
        }
        boolean click = ui.button(id, x - 6.0F, y - 3.0F, w + 12.0F, lh + 6.0F);
        float hover = ui.animate(id + "#h", ui.hovered(id), 18.0F);
        float flash = flash(id);
        if (hover > 0.01F || flash > 0.0F) {
            Draw.roundRect(g, x - 6.0F, y - 3.0F, w + 12.0F, lh + 6.0F, 7.0F,
                    Palette.withAlpha(Palette.ACCENT, 0.10F * hover + 0.28F * flash));
        }
        Fonts.draw(g, role, shown, x, y, Palette.lerp(color, Palette.ACCENT_HOVER, Math.max(hover * 0.5F, flash)));
        if (click) {
            minecraft.keyboardHandler.setClipboard(copied);
            flashes.put(id, System.nanoTime());
            show(done, false);
        }
    }

    private float flash(String id) {
        Long at = flashes.get(id);
        if (at == null) return 0.0F;
        float t = Anim.elapsed(at, 700.0F, System.nanoTime());
        return 1.0F - t;
    }

    private void emptyState(float x, float y, float w, float h, String text, String action, Runnable onAction) {
        float tw = Fonts.width(Fonts.Role.ACC_BODY, text);
        float cy = y + h * 0.4F;
        Fonts.draw(g, Fonts.Role.ACC_BODY, text, x + (w - tw) * 0.5F, cy, Palette.TEXT_MUTED);
        if (action != null && pill("empty#action", action, x + (w - pillWidth(action)) * 0.5F, cy + 40.0F, 0.0F, 40.0F, 1)) {
            onAction.run();
        }
    }

    private void renderToast(float centreX, float bottomY, long now) {
        if (toast.isEmpty()) return;
        float t = (now - toastAt) / 1_000_000.0F;
        if (t > TOAST_MS) {
            toast = "";
            return;
        }
        float in = Math.min(1.0F, t / 180.0F);
        float out = Math.min(1.0F, (TOAST_MS - t) / 300.0F);
        float a = Anim.easeOut(Math.min(in, out));
        String text = Fonts.ellipsize(Fonts.Role.ACC_BODY, toast, 700);
        float w = Fonts.width(Fonts.Role.ACC_BODY, text) + 54.0F;
        float h = 40.0F;
        float x = centreX - w * 0.5F;
        float y = bottomY - h + 10.0F * (1.0F - a);
        Draw.shadow(g, x, y, w, h, h * 0.5F, 3);
        Draw.roundRect(g, x, y, w, h, h * 0.5F, Palette.withAlpha(0xFF1E2129, Math.max(0.05F, a)));
        Draw.circle(g, x + 22.0F, y + h * 0.5F, 4.5F, Palette.withAlpha(toastError ? Palette.ERROR : GOOD, a));
        Fonts.draw(g, Fonts.Role.ACC_BODY, text, x + 36.0F, y + (h - Fonts.lineHeight(Fonts.Role.ACC_BODY)) * 0.5F,
                Palette.withAlpha(Palette.TEXT, Math.max(0.05F, a)));
    }

    private void show(String text, boolean error) {
        toast = text;
        toastError = error;
        toastAt = System.nanoTime();
    }

    private int proxyDot(ProxyEntry proxy) {
        ProxyProbe.Result probe = manager.testResult(proxy.name);
        if (probe == null) return Palette.TEXT_MUTED;
        return probe.ok() ? GOOD : Palette.ERROR;
    }

    private static String dots() {
        int n = (int) (System.currentTimeMillis() / 350L % 4L);
        return ".".repeat(n);
    }

    private List<String> proxyOptions() {
        List<String> options = new ArrayList<>();
        options.add(DIRECT);
        for (ProxyEntry proxy : manager.proxies()) options.add(proxy.name);
        return options;
    }

    private static String proxyLine(ProxyEntry proxy) {
        return proxy.host + ":" + proxy.port + ":" + (proxy.username == null ? "" : proxy.username) + ":"
                + (proxy.password == null ? "" : proxy.password);
    }

    private static void set(StringBuilder target, String value) {
        target.setLength(0);
        target.append(value == null ? "" : value);
    }

    private void face(UUID uuid, float x, float y, float size) {
        SkinFaces.draw(g, uuid, Math.round(x), Math.round(y), Math.round(size));
    }

    // ---- input -------------------------------------------------------------------------------------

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
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        input.scroll(verticalAmount);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
            if (ui.closePopups()) return true;
            if (ui.anyTextFocused() && !formOpen) {
                ui.clearFocus();
                return true;
            }
            if (formOpen) {
                formOpen = false;
                ui.clearFocus();
                return true;
            }
            onClose();
            return true;
        }
        input.key(event);
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (event.isAllowedChatCharacter()) input.type(event.codepointAsString());
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
