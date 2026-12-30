package de.fakeitem;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Locale;

public class FakeItemMod implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            for (String name : List.of("FakeItem", "fakeitem", "Fakeitem")) {
                dispatcher.register(ClientCommands.literal(name)
                        .then(ClientCommands.literal("disable").executes(c -> disable(c.getSource())))
                        .then(ClientCommands.literal("Disable").executes(c -> disable(c.getSource())))
                        .then(ClientCommands.argument("item", StringArgumentType.greedyString())
                                .suggests((c, builder) ->
                                        SharedSuggestionProvider.suggestResource(BuiltInRegistries.ITEM.keySet(), builder))
                                .executes(c -> give(c.getSource(), StringArgumentType.getString(c, "item")))));
            }
        });

        ClientTickEvents.START_CLIENT_TICK.register(FakeItemMod::tick);

        // FAIL = nichts passiert und nichts wird an den Server geschickt
        UseItemCallback.EVENT.register((player, level, hand) ->
                GhostItems.isGhost(player.getItemInHand(hand)) ? InteractionResult.FAIL : InteractionResult.PASS);
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            boolean storage = GhostItems.isStorage(level.getBlockState(hit.getBlockPos()).getBlock());
            if (level.isClientSide() && storage) GhostItems.clicked(hit.getBlockPos());
            // Truhen lassen sich auch mit Fake-Item in der Hand oeffnen
            if (GhostItems.isGhost(player.getItemInHand(hand)) && !(storage && !player.isShiftKeyDown())) {
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });

        // Inventar geschlossen: Item an der Maus springt zurueck
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof AbstractContainerScreen<?>) {
                ScreenEvents.remove(screen).register(removed -> GhostItems.release());
            }
        });

        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
                GhostItems.isGhost(player.getItemInHand(hand)) ? InteractionResult.FAIL : InteractionResult.PASS);
    }

    private static void tick(Minecraft client) {
        if (client.player == null) {
            GhostItems.clear(); // Welt oder Server verlassen
            return;
        }
        Inventory inventory = client.player.getInventory();
        GhostItems.tick(client.player);

        // Droppen (Q) und Zweithand (F) blockieren
        if (GhostItems.isGhost(inventory.getItem(inventory.getSelectedSlot()))) {
            while (client.options.keyDrop.consumeClick()) { }
            while (client.options.keySwapOffhand.consumeClick()) { }
        }
    }

    private static int give(FabricClientCommandSource source, String input) {
        String text = input.trim().toLowerCase(Locale.ROOT);

        // Steht am Ende eine Zahl, ist das die Anzahl: "diamond 64"
        int amount = 1;
        int space = text.lastIndexOf(' ');
        if (space > 0 && text.substring(space + 1).matches("\\d{1,4}")) {
            amount = Integer.parseInt(text.substring(space + 1));
            text = text.substring(0, space).trim();
        }
        if (amount < 1 || amount > 2304) {
            source.sendError(Component.literal("Die Anzahl muss zwischen 1 und 2304 liegen."));
            return 0;
        }
        text = text.replace('-', '_').replace(' ', '_');
        Identifier id = Identifier.tryParse(text);
        Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
        if (item == Items.AIR) {
            source.sendError(Component.literal("Unbekanntes Item: " + input));
            return 0;
        }
        // Mehr als ein Stack wird auf mehrere Slots verteilt
        int left = amount;
        while (left > 0) {
            ItemStack stack = new ItemStack(item);
            stack.setCount(Math.min(left, stack.getMaxStackSize()));
            int count = stack.getCount();
            if (!GhostItems.add(source.getPlayer(), stack)) {
                source.sendError(Component.literal("Inventar voll, " + left + " Stueck passen nicht mehr rein."));
                return 0;
            }
            left -= count;
        }
        source.sendFeedback(Component.literal("Fake-Item erhalten: " + amount + "x " + id));
        return 1;
    }

    private static int disable(FabricClientCommandSource source) {
        GhostItems.removeAll(source.getPlayer());
        source.sendFeedback(Component.literal("Alle Fake-Items entfernt."));
        return 1;
    }
}
