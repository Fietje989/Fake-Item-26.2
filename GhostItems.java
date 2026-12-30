package de.fakeitem;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

import java.util.ArrayList;
import java.util.List;

/** Merkt sich alle Fake-Items. Sie existieren nur auf deinem Client. */
public final class GhostItems {
    /** Ort einer Truhe. Enderkiste: dim und pos sind null. */
    record Place(ResourceKey<Level> dim, BlockPos pos) {}

    static final class Ghost {
        Place place; // null = eigenes Inventar
        int slot;
        final ItemStack stack;
        final int count;

        Ghost(int slot, ItemStack stack) {
            this.slot = slot;
            this.stack = stack;
            this.count = stack.getCount();
        }
    }

    static final List<Ghost> LIST = new ArrayList<>();

    private static Ghost held;                    // haengt gerade an der Maus
    private static AbstractContainerMenu heldMenu;
    private static int dragSlot = -1;

    private static BlockPos clickedPos;           // zuletzt angeklickte Truhe
    private static int clickedAge;
    private static AbstractContainerMenu openMenu;
    private static Place openPlace;

    /** Vergleicht das Objekt selbst, damit echte Items nie betroffen sind. */
    public static boolean isGhost(ItemStack stack) {
        return find(stack) != null;
    }

    private static Ghost find(ItemStack stack) {
        for (Ghost ghost : LIST) {
            if (ghost.stack == stack) return ghost;
        }
        return null;
    }

    static boolean isStorage(Block block) {
        return block instanceof ChestBlock || block instanceof BarrelBlock
                || block instanceof ShulkerBoxBlock || block instanceof EnderChestBlock;
    }

    static void clicked(BlockPos pos) {
        clickedPos = pos;
        clickedAge = 0;
    }

    static void clear() {
        LIST.clear();
        held = null;
        dragSlot = -1;
        clickedPos = null;
        openMenu = null;
        openPlace = null;
    }

    static boolean add(Player player, ItemStack stack) {
        Inventory inventory = player.getInventory();
        int slot = freeSlot(inventory);
        if (slot < 0) return false;
        LIST.add(new Ghost(slot, stack));
        inventory.setItem(slot, stack);
        return true;
    }

    static void removeAll(Player player) {
        strip(player);
        if (held != null) heldMenu.setCarried(ItemStack.EMPTY);
        held = null;
        LIST.clear();
    }

    /** Maus-Item zurueck an seinen alten Platz (Inventar wurde geschlossen). */
    static void release() {
        if (held == null) return;
        heldMenu.setCarried(ItemStack.EMPTY);
        held = null;
        dragSlot = -1;
    }

    static void tick(Player player) {
        Level level = player.level();
        if (clickedPos != null && ++clickedAge > 100) clickedPos = null;
        updateOpenPlace(player);
        if (held != null && player.containerMenu != heldMenu) release();

        // Abgebaute Truhen: Fake-Items wandern zurueck ins Inventar
        for (Ghost ghost : LIST) {
            Place place = ghost.place;
            if (place == null || place.pos() == null || !place.dim().equals(level.dimension())) continue;
            if (level.isLoaded(place.pos()) && !isStorage(level.getBlockState(place.pos()).getBlock())) {
                toInventory(player, ghost);
            }
        }
        show(player);
    }

    /** Merkt sich, welche Truhe gerade offen ist. */
    private static void updateOpenPlace(Player player) {
        AbstractContainerMenu menu = player.containerMenu;
        if (menu == openMenu) return;
        openMenu = menu;
        openPlace = null;
        if (!(menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu) || clickedPos == null) return;

        Level level = player.level();
        BlockPos pos = clickedPos;
        clickedPos = null;
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof EnderChestBlock) {
            openPlace = new Place(null, null);
            return;
        }
        if (!isStorage(state.getBlock())) return;
        // Doppeltruhe: beide Haelften zaehlen als derselbe Ort
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
            if (other.asLong() < pos.asLong()) pos = other;
        }
        openPlace = new Place(level.dimension(), pos);
    }

    /** Ort eines Slots, oder null, wenn dort keine Fake-Items liegen duerfen. */
    private static Ghost target(Player player, Slot slot) {
        Ghost target = new Ghost(slot.getContainerSlot(), ItemStack.EMPTY);
        if (slot.container == player.getInventory()) {
            return slot.getContainerSlot() < 36 ? target : null;
        }
        if (openPlace == null || player.containerMenu != openMenu) return null;
        target.place = openPlace;
        return target;
    }

    private static boolean occupied(Ghost target, Ghost self) {
        for (Ghost ghost : LIST) {
            if (ghost != self && ghost.slot == target.slot
                    && java.util.Objects.equals(ghost.place, target.place)) return true;
        }
        return false;
    }

    private static boolean moveTo(Player player, Ghost ghost, Slot slot) {
        Ghost target = target(player, slot);
        if (target == null || !slot.getItem().isEmpty() || occupied(target, ghost)) return false;
        ghost.place = target.place;
        ghost.slot = target.slot;
        slot.set(ghost.stack);
        return true;
    }

    private static void place(Player player, int slotNum) {
        AbstractContainerMenu menu = player.containerMenu;
        if (slotNum < 0 || slotNum >= menu.slots.size()) return; // daneben = nicht droppen
        Ghost ghost = held;
        held = null;
        menu.setCarried(ItemStack.EMPTY);
        if (!moveTo(player, ghost, menu.slots.get(slotNum))) {
            held = ghost;
            menu.setCarried(ghost.stack);
        }
    }

    /** Wird vor jedem Klick im Inventar aufgerufen. true = nichts an den Server schicken. */
    public static boolean click(Player player, int slotNum, int button, ContainerInput input) {
        updateOpenPlace(player);
        AbstractContainerMenu menu = player.containerMenu;

        if (held != null) {
            if (input == ContainerInput.PICKUP) {
                place(player, slotNum);
            } else if (input == ContainerInput.QUICK_CRAFT) {
                // Klicken mit Item an der Maus kommt als "Ziehen" an: Start, Slot, Ende
                int step = button & 3;
                if (step == 0) dragSlot = -1;
                if (step == 1) dragSlot = slotNum;
                if (step == 2) {
                    place(player, dragSlot);
                    dragSlot = -1;
                }
            }
            return true;
        }

        boolean onSlot = slotNum >= 0 && slotNum < menu.slots.size();
        Ghost ghost = onSlot ? find(menu.slots.get(slotNum).getItem()) : null;
        if (ghost != null && menu.getCarried().isEmpty()) {
            Slot from = menu.slots.get(slotNum);
            if (input == ContainerInput.PICKUP) {
                from.set(ItemStack.EMPTY);
                held = ghost;
                heldMenu = menu;
                menu.setCarried(ghost.stack);
            } else if (input == ContainerInput.QUICK_MOVE) {
                quickMove(player, ghost, from);
            }
            return true; // Droppen, Tauschen usw. bleibt gesperrt
        }

        // Echtes Item: Fake-Items kurz ausblenden, damit der Klick normal ablaeuft
        strip(player);
        return false;
    }

    /** Shift-Klick: zwischen Truhe und Inventar, sonst zwischen Hotbar und Rest. */
    private static void quickMove(Player player, Ghost ghost, Slot from) {
        boolean fromInventory = from.container == player.getInventory();
        for (Slot to : player.containerMenu.slots) {
            boolean toInventory = to.container == player.getInventory();
            boolean fits = openPlace != null
                    ? toInventory != fromInventory
                    : toInventory && (to.getContainerSlot() < 9) != (from.getContainerSlot() < 9);
            if (!fits) continue;
            from.set(ItemStack.EMPTY);
            if (moveTo(player, ghost, to)) return;
            from.set(ghost.stack);
        }
    }

    private static void strip(Player player) {
        Inventory inventory = player.getInventory();
        for (int i = 0; i < 36; i++) {
            if (isGhost(inventory.getItem(i))) inventory.setItem(i, ItemStack.EMPTY);
        }
        for (Slot slot : player.containerMenu.slots) {
            if (isGhost(slot.getItem())) slot.set(ItemStack.EMPTY);
        }
    }

    /** Zeigt jedes Fake-Item an seinem Platz. Echte Items liegen immer darueber. */
    public static void show(Player player) {
        Inventory inventory = player.getInventory();
        for (Ghost ghost : LIST) {
            if (ghost.stack.getCount() != ghost.count) ghost.stack.setCount(ghost.count);
            if (ghost == held) {
                if (heldMenu.getCarried().isEmpty()) heldMenu.setCarried(ghost.stack);
            } else if (ghost.place == null) {
                if (inventory.getItem(ghost.slot).isEmpty()) inventory.setItem(ghost.slot, ghost.stack);
            } else if (ghost.place.equals(openPlace) && player.containerMenu == openMenu) {
                for (Slot slot : openMenu.slots) {
                    if (slot.container != inventory && slot.getContainerSlot() == ghost.slot
                            && slot.getItem().isEmpty()) {
                        slot.set(ghost.stack);
                    }
                }
            }
        }
    }

    private static void toInventory(Player player, Ghost ghost) {
        int free = freeSlot(player.getInventory());
        if (free < 0) return;
        ghost.place = null;
        ghost.slot = free;
    }

    /** Zuerst die Hand, dann Hotbar, dann restliches Inventar. */
    private static int freeSlot(Inventory inventory) {
        int selected = inventory.getSelectedSlot();
        for (int n = -1; n < 36; n++) {
            int i = n < 0 ? selected : n;
            Ghost target = new Ghost(i, ItemStack.EMPTY);
            if (inventory.getItem(i).isEmpty() && !occupied(target, null)) return i;
        }
        return -1;
    }
}
