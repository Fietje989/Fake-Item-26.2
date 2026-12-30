package de.fakeitem.mixin;

import de.fakeitem.GhostItems;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Fake-Werkzeuge bauen nicht schneller ab. */
@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
    @Inject(method = "getDestroySpeed", at = @At("HEAD"), cancellable = true)
    private void fakeitem$noSpeed(BlockState state, CallbackInfoReturnable<Float> cir) {
        if (GhostItems.isGhost((ItemStack) (Object) this)) cir.setReturnValue(1.0F);
    }
}
