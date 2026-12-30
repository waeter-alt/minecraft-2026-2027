package fr.kodistan.interregne.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import fr.kodistan.interregne.pvp.VueVille;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** The chunks a player is sent follow his view from above, not only his body: see {@link VueVille}. */
@Mixin(ChunkMap.class)
public abstract class VueVilleMixin
{
    @Shadow
    abstract int getPlayerViewDistance(ServerPlayer player);

    @ModifyExpressionValue(method = "updateChunkTracking",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;chunkPosition()Lnet/minecraft/world/level/ChunkPos;"))
    private ChunkPos interregne$vueVille(final ChunkPos corps, @Local(argsOnly = true) final ServerPlayer player)
    {
        return VueVille.centre(player, corps, getPlayerViewDistance(player));
    }
}
