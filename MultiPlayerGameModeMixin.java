package de.fakeitem.mixin;

import de.fakeitem.GhostItems;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fake-Items verschieben, ohne dass der Server etwas mitbekommt. */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    @Inject(method = "handleContainerInput", at = @At("HEAD"), cancellable = true)
    private void fakeitem$click(int containerId, int slot, int button, ContainerInput input,
                                Player player, CallbackInfo ci) {
        if (GhostItems.click(player, slot, button, input)) {
            GhostItems.show(player);
            ci.cancel();
        }
    }

    @Inject(method = "handleContainerInput", at = @At("RETURN"))
    private void fakeitem$afterClick(int containerId, int slot, int button, ContainerInput input,
                                     Player player, CallbackInfo ci) {
        GhostItems.show(player);
    }

    @Inject(method = "handleCreativeModeItemAdd", at = @At("HEAD"), cancellable = true)
    private void fakeitem$creativeAdd(ItemStack stack, int slot, CallbackInfo ci) {
        if (GhostItems.isGhost(stack)) ci.cancel();
    }

    @Inject(method = "handleCreativeModeItemDrop", at = @At("HEAD"), cancellable = true)
    private void fakeitem$creativeDrop(ItemStack stack, CallbackInfo ci) {
        if (GhostItems.isGhost(stack)) ci.cancel();
    }
}
