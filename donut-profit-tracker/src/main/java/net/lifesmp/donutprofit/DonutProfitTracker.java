package net.lifesmp.donutprofit;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.io.Reader;
import java.io.Writer;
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
    private static final DecimalFormat MONEY = new DecimalFormat("#,##0.##");
    private static final KeyMapping.Category CATEGORY =
        KeyMapping.Category.register(Identifier.fromNamespaceAndPath("donut_profit_tracker", "main"));
    private static final KeyMapping OPEN_KEY =
        new KeyMapping("key.donut_profit_tracker.open", InputConstants.Type.KEYBOARD.getOrCreate(95), CATEGORY);
    private static final KeyMapping RESET_KEY =
        new KeyMapping("key.donut_profit_tracker.reset", InputConstants.Type.KEYBOARD.getOrCreate(96), CATEGORY);

    private static final Pattern[] SPENT = {
        Pattern.compile("(?i)(?:you )?(?:bought|purchased) .{0,120}?(?:for|cost|at)\\s*\\$?([\\d,]+(?:\\.\\d+)?)"),
        Pattern.compile("(?i)(?:you paid|payment of|purchase(?:d)? for):?\\s*\\$?([\\d,]+(?:\\.\\d+)?)"),
        Pattern.compile("(?i)spent\\s*\\$?([\\d,]+(?:\\.\\d+)?)")
    };
    private static final Pattern[] EARNED = {
        Pattern.compile("(?i)(?:you )?(?:sold|earned|received) .{0,120}?(?:for|worth|and got)\\s*\\$?([\\d,]+(?:\\.\\d+)?)"),
        Pattern.compile("(?i)(?:you received|sale payout|sold for):?\\s*\\$?([\\d,]+(?:\\.\\d+)?)"),
        Pattern.compile("(?i)earned\\s*\\$?([\\d,]+(?:\\.\\d+)?)")
    };

    private final List<Transaction> transactions = new ArrayList<>();
    private Path saveFile;
    private double spent;
    private double earned;

    @Override
    public void onInitializeClient() {
        saveFile = net.minecraft.client.Minecraft.getInstance().gameDirectory.toPath()
            .resolve("config/donut-profit-tracker.json");
        load();
        KeyMappingHelper.registerKeyMapping(OPEN_KEY);
        KeyMappingHelper.registerKeyMapping(RESET_KEY);

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> inspect(message.getString()));
        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receptionTimestamp) ->
            inspect(message.getString()));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (OPEN_KEY.consumeClick()) {
                if (client.player != null) showStats(client.player);
            }
            while (RESET_KEY.consumeClick()) {
                if (client.player != null) {
                    spent = 0;
                    earned = 0;
                    transactions.clear();
                    save();
                    client.gui.getChat().addMessage(Component.literal("[Profit Tracker] Stats reset."));
                }
            }
        });
    }

    private void showStats(net.minecraft.client.player.LocalPlayer player) {
        player.displayClientMessage(Component.literal("========== DONUT PROFIT TRACKER =========="), false);
        player.displayClientMessage(Component.literal("Total spent:  $" + MONEY.format(spent)), false);
        player.displayClientMessage(Component.literal("Total earned: $" + MONEY.format(earned)), false);
        double net = earned - spent;
        player.displayClientMessage(Component.literal("Net profit:   " + (net >= 0 ? "+$" : "-$") + MONEY.format(Math.abs(net))), false);
        player.displayClientMessage(Component.literal("Recent transactions:"), false);
        synchronized (transactions) {
            for (int i = 0; i < Math.min(8, transactions.size()); i++) {
                Transaction t = transactions.get(i);
                player.displayClientMessage(Component.literal(
                    (t.kind.equals("SPENT") ? "- $" : "+ $") + MONEY.format(t.amount) + " | " + trim(t.message, 70)), false);
            }
        }
        player.displayClientMessage(Component.literal("Numpad 8 resets stats. Numpad 7 opens this report."), false);
    }

    private void inspect(String raw) {
        if (raw == null || raw.isBlank()) return;
        String line = raw.replaceAll("§[0-9A-FK-ORa-fk-or]", "").replaceAll("\\s+", " ").trim();
        if (line.length() > 300) return;
        Double amount = match(line, SPENT);
        boolean isSpent = amount != null;
        if (amount == null) amount = match(line, EARNED);
        if (amount == null || amount <= 0 || amount > 1.0e15) return;
        String lower = line.toLowerCase();
        if (!(lower.contains("buy") || lower.contains("purchas") || lower.contains("paid") ||
              lower.contains("spent") || lower.contains("sold") || lower.contains("earn") ||
              lower.contains("receiv") || lower.contains("payout") || lower.contains("payment"))) return;
        synchronized (transactions) {
            transactions.add(0, new Transaction(isSpent ? "SPENT" : "EARNED", amount, line, Instant.now().toString()));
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
        } catch (Exception e) { System.err.println("[Donut Profit Tracker] Load failed: " + e); }
    }

    private void save() {
        try {
            Files.createDirectories(saveFile.getParent());
            SaveData data = new SaveData();
            data.spent = spent;
            data.earned = earned;
            synchronized (transactions) { data.transactions = new ArrayList<>(transactions); }
            try (Writer w = Files.newBufferedWriter(saveFile)) { GSON.toJson(data, w); }
        } catch (Exception e) { System.err.println("[Donut Profit Tracker] Save failed: " + e); }
    }

    private static String trim(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max - 1) + "…";
    }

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
            this.kind = kind;
            this.amount = amount;
            this.message = message;
            this.time = time;
        }
    }
}
