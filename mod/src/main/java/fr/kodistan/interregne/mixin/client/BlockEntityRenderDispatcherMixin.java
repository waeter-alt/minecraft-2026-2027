package fr.kodistan.interregne.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.kodistan.interregne.client.cite.CasinoVisible;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The casino's machines are not drawn where they cannot be seen ({@link CasinoVisible}). */
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityRenderDispatcherMixin
{
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void interregne$casinoHorsDeVue(final BlockEntity objet, final float partialTick, final PoseStack pose, final MultiBufferSource buffers,
      final CallbackInfo ci)
    {
        if (CasinoVisible.cache(objet))
        {
            ci.cancel();
        }
    }
}
