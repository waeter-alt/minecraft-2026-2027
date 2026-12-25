package fr.kodistan.interregne.mixin;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.util.BlockInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Structurize goes over all the entities of a plan for each of its blocks, again after each turn: up to 50 ms for a warehouse,
 * a jolt of the placing tool. The entities are sorted by block once; the lists are the same.
 */
@Mixin(value = Blueprint.class, remap = false)
public abstract class BlueprintCachesMixin
{
    @Unique
    private static final CompoundTag[] INTERREGNE$AUCUNE = new CompoundTag[0];

    @Shadow
    private short sizeX;
    @Shadow
    private short sizeY;
    @Shadow
    private short sizeZ;
    @Shadow
    private List<BlockState> palette;
    @Shadow
    private short[][][] structure;
    @Shadow
    private CompoundTag[][][] tileEntities;
    @Shadow
    private CompoundTag[] entities;
    @Shadow
    private List<BlockInfo> cacheBlockInfo;
    @Shadow
    private Map<BlockPos, BlockInfo> cacheBlockInfoMap;
    @Shadow
    private Map<BlockPos, CompoundTag[]> cacheEntitiesMap;

    @Inject(method = "buildBlockInfoCaches", at = @At("HEAD"), cancellable = true)
    private void interregne$enUnPassage(final CallbackInfo ci)
    {
        final Map<BlockPos, List<CompoundTag>> parBloc = new HashMap<>();
        for (final CompoundTag entite : entities)
        {
            if (entite != null)
            {
                final ListTag pos = entite.getList("Pos", Tag.TAG_DOUBLE);
                parBloc.computeIfAbsent(new BlockPos((int) pos.getDouble(0), (int) pos.getDouble(1), (int) pos.getDouble(2)), k -> new ArrayList<>()).add(entite);
            }
        }
        final int volume = sizeX * sizeY * sizeZ;
        final List<BlockInfo> blocs = new ArrayList<>(volume);
        final Map<BlockPos, BlockInfo> parPos = HashMap.newHashMap(volume);
        final Map<BlockPos, CompoundTag[]> entitesParPos = HashMap.newHashMap(volume);
        for (short y = 0; y < sizeY; y++)
        {
            for (short z = 0; z < sizeZ; z++)
            {
                for (short x = 0; x < sizeX; x++)
                {
                    final BlockPos pos = new BlockPos(x, y, z);
                    final BlockInfo bloc = new BlockInfo(pos, palette.get(structure[y][z][x] & 0xFFFF), tileEntities[y][z][x]);
                    blocs.add(bloc);
                    parPos.put(pos, bloc);
                    final List<CompoundTag> ici = parBloc.isEmpty() ? null : parBloc.get(pos);
                    entitesParPos.put(pos, ici == null ? INTERREGNE$AUCUNE : ici.toArray(CompoundTag[]::new));
                }
            }
        }
        cacheBlockInfo = blocs;
        cacheBlockInfoMap = parPos;
        cacheEntitiesMap = entitesParPos;
        ci.cancel();
    }
}
