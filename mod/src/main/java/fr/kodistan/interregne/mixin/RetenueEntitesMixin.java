package fr.kodistan.interregne.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.kodistan.interregne.deplacement.Retenue;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.EntityStorage;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import net.minecraft.world.level.entity.ChunkEntities;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.CompletableFuture;

/** Les entités d'un chunk retenu n'arrivent pas au disque, sauf sur la photo du journal : voir {@link Retenue}. */
@Mixin(EntityStorage.class)
public abstract class RetenueEntitesMixin
{
    @Shadow
    @Final
    private ServerLevel level;

    @Inject(method = "storeEntities", at = @At("HEAD"), cancellable = true)
    private void interregne$retenir(final ChunkEntities<Entity> entites, final CallbackInfo ci)
    {
        if (Retenue.entitesRetenues(level, entites.getPos()))
        {
            ci.cancel();
        }
    }

    @WrapOperation(method = "storeEntities", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/level/chunk/storage/SimpleRegionStorage;write(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/nbt/CompoundTag;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<Void> interregne$marquer(final SimpleRegionStorage disque, final ChunkPos pos, final CompoundTag tag, final Operation<CompletableFuture<Void>> ecrire)
    {
        if (tag != null)
        {
            tag.putInt(Retenue.MARQUE, Retenue.marque(level.getServer()));
        }
        return Retenue.photographiees(level, pos, tag) ? CompletableFuture.completedFuture(null) : ecrire.call(disque, pos, tag);
    }
}
