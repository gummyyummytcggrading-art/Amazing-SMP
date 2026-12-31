package net.lifesmp.donutprofit;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.DecimalFormat;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DonutProfitTracker implements ClientModInitializer {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type LIST_TYPE = new TypeToken<List<Transaction>>() {}.getType();
    private static final DecimalFormat MONEY = new DecimalFormat("#,##0.##");
    private static final Pattern[] SPENT = {
        Pattern.compile("(?i)(?:you )?(?:bought|purchased|paid|spent) .{0,100}?(?:for|cost|at)\\s*\\$?([\\d,]+(?:\\.\\d+)?)"),
        Pattern.compile("(?i)(?:-$|-)\\s*\\$?([\\d,]+(?:\\.\\d+)?)\\s*(?:for|on)\\b"),
        Pattern.compile("(?i)(?:you paid|payment of|purchase):?\\s*\\$?([\\d,]+(?:\\.\\d+)?)")
    };
    private static final Pattern[] EARNED = {
        Pattern.compile("(?i)(?:you )?(?:sold|earned|received|made) .{0,100}?(?:for|worth|and got)\\s*\\$?([\\d,]+(?:\\.\\d+)?)"),
        Pattern.compile("(?i)(?:\\+$|\\+)\\s*\\$?([\\d,]+(?:\\.\\d+)?)\\s*(?:for|from)\\b"),
        Pattern.compile("(?i)(?:you received|sale payout|sold for):?\\s*\\$?([\\d,]+(?:\\.\\d+)?)")
    };

    private final List<Transaction> transactions = new ArrayList<>();
    private Path saveFile;
    private boolean keyWasDown;
    private boolean open;
    private double spent;
    private double earned;

    @Override
    public void onInitializeClient() {
        saveFile = Minecraft.getInstance().gameDirectory.toPath().resolve("config/donut-profit-tracker.json");
        load();
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> inspect(message.getString()));
        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receptionTimestamp) -> inspect(message.getString()));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.getWindow() == null) return;
            boolean down = GLFW.glfwGetKey(client.getWindow().getWindow(), GLFW.GLFW_KEY_KP_7) == GLFW.GLFW_PRESS;
            if (down && !keyWasDown) {
                open = !open;
                if (open) client.setScreen(new TrackerScreen());
                else if (client.screen instanceof TrackerScreen) client.setScreen(null);
            }
            keyWasDown = down;
        });
    }

    private void inspect(String raw) {
        if (raw == null || raw.isBlank()) return;
        String line = raw.replaceAll("§[0-9A-FK-ORa-fk-or]", "").replaceAll("\\s+", " ").trim();
        if (line.length() > 300) return;
        Double amount = match(line, SPENT);
        boolean isSpent = amount != null;
        if (amount == null) amount = match(line, EARNED);
        if (amount == null || amount <= 0 || amount > 1.0e15) return;
        // Avoid counting ordinary balance displays or unrelated numeric chat.
        String lower = line.toLowerCase();
        if (!(lower.contains("buy") || lower.contains("purchas") || lower.contains("paid") ||
              lower.contains("spent") || lower.contains("sold") || lower.contains("earn") ||
              lower.contains("receiv") || lower.contains("payout") || lower.contains("payment"))) return;
        Transaction tx = new Transaction(isSpent ? "SPENT" : "EARNED", amount, line, Instant.now().toString());
        synchronized (transactions) {
            transactions.add(0, tx);
            if (transactions.size() > 100) transactions.remove(transactions.size() - 1);
            if (isSpent) spent += amount; else earned += amount;
        }
        save();
    }

    private Double match(String line, Pattern[] patterns) {
        for (Pattern p : patterns) {
            Matcher m = p.matcher(line);
            if (m.find()) {
                try { return Double.parseDouble(m.group(1).replace(",", "")); }
                catch (NumberFormatException ignored) { }
            }
        }
        return null;
    }

    private void load() {
        try {
            Files.createDirectories(saveFile.getParent());
            if (!Files.exists(saveFile)) return;
            try (Reader r = Files.newBufferedReader(saveFile)) {
                SaveData data = GSON.fromJson(r, SaveData.class);
                if (data != null) {
                    spent = data.spent;
                    earned = data.earned;
                    if (data.transactions != null) transactions.addAll(data.transactions);
                }
            }
        } catch (Exception e) { System.err.println("[Donut Profit Tracker] Could not load stats: " + e); }
    }

    private void save() {
        try {
            Files.createDirectories(saveFile.getParent());
            SaveData data = new SaveData();
            data.spent = spent;
            data.earned = earned;
            synchronized (transactions) { data.transactions = new ArrayList<>(transactions); }
            try (Writer w = Files.newBufferedWriter(saveFile)) { GSON.toJson(data, w); }
        } catch (Exception e) { System.err.println("[Donut Profit Tracker] Could not save stats: " + e); }
    }

    private static String money(double value) { return "$" + MONEY.format(value); }

    private class TrackerScreen extends Screen {
        protected TrackerScreen() { super(Component.literal("Donut Profit Tracker")); }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            renderBackground(g, mouseX, mouseY, delta);
            int left = Math.max(12, width / 2 - 145);
            int top = Math.max(12, height / 2 - 115);
            int right = Math.min(width - 12, left + 290);
            g.fill(left, top, right, top + 230, 0xEE151923);
            g.fill(left, top, right, top + 27, 0xFF283A55);
            g.drawCenteredString(font, "DONUT PROFIT TRACKER", width / 2, top + 9, 0xFFFFFFFF);
            g.drawString(font, "Total spent: " + money(spent), left + 14, top + 42, 0xFFFF7777);
            g.drawString(font, "Total earned: " + money(earned), left + 14, top + 59, 0xFF70E090);
            double net = earned - spent;
            g.drawString(font, "Net: " + money(net), left + 14, top + 76, net >= 0 ? 0xFF70E090 : 0xFFFF7777);
            g.drawString(font, "Recent transactions:", left + 14, top + 101, 0xFFFFFFFF);
            int y = top + 117;
            synchronized (transactions) {
                for (int i = 0; i < Math.min(5, transactions.size()); i++) {
                    Transaction t = transactions.get(i);
                    String label = t.kind.equals("SPENT") ? "- " : "+ ";
                    int color = t.kind.equals("SPENT") ? 0xFFFF8888 : 0xFF88EEA0;
                    g.drawString(font, label + money(t.amount) + "  " + trim(t.message, 33), left + 14, y, color);
                    y += 15;
                }
            }
            g.drawString(font, "R: reset stats     ESC: close     Numpad 7: toggle", left + 14, top + 211, 0xFFB9C5D6);
            super.render(g, mouseX, mouseY, delta);
        }

        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            if (keyCode == GLFW.GLFW_KEY_R) {
                spent = 0;
                earned = 0;
                transactions.clear();
                save();
                return true;
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }

        @Override
        public boolean isPauseScreen() { return false; }
    }

    private String trim(String s, int max) { return s.length() <= max ? s : s.substring(0, max - 1) + "…"; }

    private static class SaveData {
        double spent;
        double earned;
        List<Transaction> transactions = new ArrayList<>();
    }

    private static class Transaction {
        String kind;
        double amount;
        String message;
        String time;
        Transaction(String kind, double amount, String message, String time) {
            this.kind = kind; this.amount = amount; this.message = message; this.time = time;
        }
    }
}
