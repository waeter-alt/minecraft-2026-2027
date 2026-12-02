package fr.kodistan.interregne.cite;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.palais.ImperialHoard;
import fr.kodistan.interregne.cite.shop.ShopEntities;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.economy.VaultHoardBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The city's living markers ("pnj" layer): vendors, animals, working blocks. Each vendor and animal carries its
 * marker's key, and this registry remembers which entity is the current one for each key; regenerating the layer
 * replaces it instead of adding a second, and an older copy that loads later with its chunk is turned away.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class CiteSpawns extends SavedData
{
    public static final String TAG = "interregne_cite";

    private static final String NAME = "interregne_cite_spawns";

    private final Map<String, UUID> current = new HashMap<>();

    public static CiteSpawns get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(CiteSpawns::new, CiteSpawns::load, null), NAME);
    }

    /**
     * Brings a marker to life at this world position; returns what it made, or null when it could not (unknown id).
     */
    @Nullable
    public Object apply(final ServerLevel level, final Marker marker, final BlockPos pos)
    {
        level.getChunk(pos);
        if (marker.kind() == Marker.Kind.COMPTOIR)
        {
            final Optional<Block> block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.tryParse(marker.id()));
            if (block.isEmpty())
            {
                InterregneMod.LOGGER.warn("Cité : comptoir inconnu {} ({})", marker.id(), marker.key());
                return null;
            }
            BlockState state = block.get().defaultBlockState();
            if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING))
            {
                state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, marker.facing());
            }
            level.setBlock(pos, state, Block.UPDATE_ALL);
            // As if a player had just placed it: a multi-block (a casino table, a slot machine and its stool) builds its other parts
            block.get().setPlacedBy(level, pos, state, null, ItemStack.EMPTY);
            if (block.get() instanceof VaultHoardBlock)
            {
                // The imperial treasury's mound: it follows the Empire's treasury from now on
                ImperialHoard.get(level.getServer()).register(level, pos, marker.facing());
            }
            return state;
        }

        final Entity entity;
        if (marker.kind() == Marker.Kind.PNJ)
        {
            final ShopkeeperEntity vendor = ShopEntities.VENDEUR.get().create(level);
            if (vendor == null)
            {
                return null;
            }
            vendor.setVendor(marker.id());
            entity = vendor;
        }
        else
        {
            final Optional<EntityType<?>> type = EntityType.byString(marker.id());
            entity = type.map(t -> t.create(level)).orElse(null);
            if (entity == null)
            {
                InterregneMod.LOGGER.warn("Cité : animal inconnu {} ({})", marker.id(), marker.key());
                return null;
            }
            if (entity instanceof Mob mob)
            {
                mob.setPersistenceRequired();
            }
        }
        remove(level, marker.key(), pos);
        final float yaw = marker.facing().toYRot();
        entity.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0);
        entity.setYHeadRot(yaw);
        entity.setYBodyRot(yaw);
        entity.getPersistentData().putString(TAG, marker.key());
        current.put(marker.key(), entity.getUUID());
        setDirty();
        level.addFreshEntity(entity);
        return entity;
    }

    private void remove(final ServerLevel level, final String key, final BlockPos pos)
    {
        final UUID old = current.remove(key);
        if (old != null)
        {
            final Entity known = level.getEntity(old);
            if (known != null)
            {
                known.discard();
            }
        }
        for (final Entity near : level.getEntitiesOfClass(Entity.class, new AABB(pos).inflate(16), e -> key.equals(e.getPersistentData().getString(TAG))))
        {
            near.discard();
        }
    }

    @SubscribeEvent
    public static void onJoin(final EntityJoinLevelEvent event)
    {
        if (event.getLevel().isClientSide() || !event.getEntity().getPersistentData().contains(TAG))
        {
            return;
        }
        final MinecraftServer server = event.getLevel().getServer();
        final UUID wanted = server == null ? null : get(server).current.get(event.getEntity().getPersistentData().getString(TAG));
        if (wanted != null && !wanted.equals(event.getEntity().getUUID()))
        {
            event.setCanceled(true);
        }
    }

    private static CiteSpawns load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final CiteSpawns spawns = new CiteSpawns();
        for (final String key : tag.getAllKeys())
        {
            spawns.current.put(key, tag.getUUID(key));
        }
        return spawns;
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        current.forEach(tag::putUUID);
        return tag;
    }
}
