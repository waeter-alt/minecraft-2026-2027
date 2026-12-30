package fr.kodistan.interregne.deplacement;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.redstone.CollectingNeighborUpdater;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.ticks.LevelChunkTicks;
import org.jetbrains.annotations.Nullable;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Le monde comme il sera, sans toucher au vrai (conception sans arrêt, § 3) : les blocs écrits ici restent ici. Les sols, le sous-sol
 * et la pose y travaillent sans le savoir ; {@link #cases} dit ensuite quoi écrire dans le vrai monde. Les entités n'y sont pas.
 */
public final class Ombre extends ServerLevel
{
    private static final Unsafe UNSAFE = unsafe();

    private ServerLevel vrai;
    private Long2ObjectOpenHashMap<Morceau> morceaux;
    @Nullable
    private Morceau dernier;
    private Map<BlockPos, BlockState> cases;
    private Map<BlockPos, Suite> suites;

    /** Un tick demandé par un bloc écrit ici, à demander au vrai monde. */
    private record Suite(@Nullable Block bloc, @Nullable Fluid fluide, int delai)
    {
    }

    private Ombre()
    {
        super(null, null, null, null, null, null, null, false, 0, List.of(), false, null);
        throw new AssertionError("créée sans constructeur");
    }

    public static Ombre de(final ServerLevel level)
    {
        try
        {
            final Ombre o = (Ombre) UNSAFE.allocateInstance(Ombre.class);
            for (Class<?> c = ServerLevel.class; c != Object.class; c = c.getSuperclass())
            {
                for (final Field f : c.getDeclaredFields())
                {
                    if (!Modifier.isStatic(f.getModifiers()))
                    {
                        copier(f, level, o);
                    }
                }
            }
            o.vrai = level;
            o.morceaux = new Long2ObjectOpenHashMap<>();
            o.cases = new LinkedHashMap<>();
            o.suites = new HashMap<>();
            // Celui du vrai monde préviendrait les voisins dans le vrai monde
            UNSAFE.putObject(o, UNSAFE.objectFieldOffset(Level.class.getDeclaredField("neighborUpdater")), new CollectingNeighborUpdater(o, 1_000_000));
            return o;
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException(e);
        }
    }

    private static void copier(final Field f, final Object de, final Object vers)
    {
        final long ou = UNSAFE.objectFieldOffset(f);
        final Class<?> type = f.getType();
        if (!type.isPrimitive())
        {
            UNSAFE.putObject(vers, ou, UNSAFE.getObject(de, ou));
        }
        else if (type == boolean.class)
        {
            UNSAFE.putBoolean(vers, ou, UNSAFE.getBoolean(de, ou));
        }
        else if (type == int.class)
        {
            UNSAFE.putInt(vers, ou, UNSAFE.getInt(de, ou));
        }
        else if (type == long.class)
        {
            UNSAFE.putLong(vers, ou, UNSAFE.getLong(de, ou));
        }
        else if (type == float.class)
        {
            UNSAFE.putFloat(vers, ou, UNSAFE.getFloat(de, ou));
        }
        else if (type == double.class)
        {
            UNSAFE.putDouble(vers, ou, UNSAFE.getDouble(de, ou));
        }
        else
        {
            throw new IllegalStateException("champ d'un type inattendu : " + f);
        }
    }

    private static Unsafe unsafe()
    {
        try
        {
            final Field f = Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            return (Unsafe) f.get(null);
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException(e);
        }
    }

    /** Le vrai monde, que celui-ci soit une ombre ou non. */
    static ServerLevel vrai(final ServerLevel level)
    {
        return level instanceof Ombre o ? o.vrai : level;
    }

    public ServerLevel vrai()
    {
        return vrai;
    }

    /** Les cases écrites et leur état final, dans l'ordre de la première écriture. */
    public Map<BlockPos, BlockState> cases()
    {
        return cases;
    }

    /** L'entité de bloc construite ici pour cette case, sans monde, ou null. */
    @Nullable
    public BlockEntity neuve(final BlockPos pos)
    {
        final Morceau m = morceaux.get(ChunkPos.asLong(pos));
        return m == null ? null : m.neuves.get(pos);
    }

    /** Demande au vrai monde les ticks que les blocs écrits ici ont demandés. */
    public void programmer()
    {
        suites.forEach((pos, s) -> {
            if (s.bloc() != null)
            {
                vrai.scheduleTick(pos, s.bloc(), s.delai());
            }
            else
            {
                vrai.scheduleTick(pos, s.fluide(), s.delai());
            }
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Les blocs

    /** Une copie de chunk : les sections du vrai tant qu'on ne les écrit pas. */
    private static final class Morceau extends LevelChunk
    {
        private final LevelChunk vrai;
        private final boolean[] copiees;
        /** Null : il n'y en a plus à cette place. */
        private final Map<BlockPos, BlockEntity> neuves = new HashMap<>();

        Morceau(final Ombre ombre, final LevelChunk vrai)
        {
            super(ombre, vrai.getPos(), UpgradeData.EMPTY, new LevelChunkTicks<>(), new LevelChunkTicks<>(), 0L, vrai.getSections(), null, null);
            this.vrai = vrai;
            copiees = new boolean[vrai.getSections().length];
            vrai.getHeightmaps().forEach(e -> {
                if (ChunkStatus.FULL.heightmapsAfter().contains(e.getKey()))
                {
                    setHeightmap(e.getKey(), e.getValue().getRawData());
                }
            });
        }

        /** Pas par {@code copy()} : la palette copiée resterait liée à l'original, et l'agrandirait lui, dans le vrai monde. */
        private static PalettedContainer<BlockState> copier(final PalettedContainer<BlockState> de)
        {
            final PalettedContainer<BlockState> vers = de.recreate();
            for (int y = 0; y < 16; y++)
            {
                for (int z = 0; z < 16; z++)
                {
                    for (int x = 0; x < 16; x++)
                    {
                        vers.getAndSetUnchecked(x, y, z, de.get(x, y, z));
                    }
                }
            }
            return vers;
        }

        @Nullable
        BlockState ecrire(final BlockPos pos, final BlockState etat)
        {
            final int i = getSectionIndex(pos.getY());
            if (!copiees[i])
            {
                final LevelChunkSection s = getSection(i);
                getSections()[i] = new LevelChunkSection(copier(s.getStates()), s.getBiomes());
                copiees[i] = true;
            }
            final int x = pos.getX() & 15;
            final int z = pos.getZ() & 15;
            final BlockState avant = getSection(i).setBlockState(x, pos.getY() & 15, z, etat);
            if (avant == etat)
            {
                return null;
            }
            for (final Heightmap.Types type : ChunkStatus.FULL.heightmapsAfter())
            {
                getOrCreateHeightmapUnprimed(type).update(x, pos.getY(), z, etat);
            }
            return avant;
        }

        @Nullable
        @Override
        public BlockEntity getBlockEntity(final BlockPos pos, final EntityCreationType type)
        {
            return neuves == null ? null : neuves.containsKey(pos) ? neuves.get(pos) : vrai.getBlockEntity(pos, type);
        }

        @Override
        public void setBlockEntity(final BlockEntity be)
        {
            neuves.put(be.getBlockPos(), be);
        }

        @Override
        public void addAndRegisterBlockEntity(final BlockEntity be)
        {
            neuves.put(be.getBlockPos(), be);
        }

        @Override
        public void removeBlockEntity(final BlockPos pos)
        {
            neuves.put(pos.immutable(), null);
        }

        // Les terres de MineColonies sont accrochées au vrai chunk
        @Override
        public <T> T getData(final net.neoforged.neoforge.attachment.AttachmentType<T> type)
        {
            return vrai.getData(type);
        }

        @Override
        public boolean hasData(final net.neoforged.neoforge.attachment.AttachmentType<?> type)
        {
            return vrai.hasData(type);
        }
    }

    private Morceau morceau(final int x, final int z)
    {
        if (dernier != null && dernier.getPos().x == x && dernier.getPos().z == z)
        {
            return dernier;
        }
        Morceau m = morceaux.get(ChunkPos.asLong(x, z));
        if (m == null)
        {
            m = new Morceau(this, vrai.getChunk(x, z));
            morceaux.put(ChunkPos.asLong(x, z), m);
        }
        dernier = m;
        return m;
    }

    @Nullable
    @Override
    public ChunkAccess getChunk(final int x, final int z, final ChunkStatus status, final boolean exige)
    {
        // Toute lecture de bloc passe ici : les longues boucles du sol, des règles et de Structurize se découpent sans le savoir
        Tranches.souffler();
        return exige || vrai.getChunkSource().getChunkNow(x, z) != null ? morceau(x, z) : null;
    }

    @Nullable
    @Override
    public BlockEntity getBlockEntity(final BlockPos pos)
    {
        return isOutsideBuildHeight(pos) ? null : getChunkAt(pos).getBlockEntity(pos, LevelChunk.EntityCreationType.IMMEDIATE);
    }

    @Override
    public void setBlockEntity(final BlockEntity be)
    {
        morceau(be.getBlockPos().getX() >> 4, be.getBlockPos().getZ() >> 4).setBlockEntity(be);
    }

    @Override
    public boolean setBlock(final BlockPos ou, final BlockState etat, final int drapeaux, final int reste)
    {
        if (isOutsideBuildHeight(ou))
        {
            return false;
        }
        final BlockPos pos = ou.immutable();
        final Morceau m = morceau(pos.getX() >> 4, pos.getZ() >> 4);
        final BlockState avant = m.ecrire(pos, etat);
        if (etat.hasBlockEntity())
        {
            // Jamais celle du vrai monde : on va la remplir. Sans monde, comme quand le jeu relit un chunk
            if (avant != null || m.neuves.get(pos) == null)
            {
                m.neuves.put(pos, ((EntityBlock) etat.getBlock()).newBlockEntity(pos, etat));
            }
        }
        else if (avant != null && avant.hasBlockEntity())
        {
            m.neuves.put(pos, null);
        }
        cases.put(pos, etat);
        if (avant == null)
        {
            return false;
        }
        markAndNotifyBlock(pos, m, avant, etat, drapeaux & ~Block.UPDATE_NEIGHBORS, reste);
        return true;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Ce qui sortirait de l'ombre

    @Override
    public void sendBlockUpdated(final BlockPos pos, final BlockState avant, final BlockState apres, final int drapeaux)
    {
    }

    @Override
    public void onBlockStateChange(final BlockPos pos, final BlockState avant, final BlockState apres)
    {
    }

    @Override
    public void blockUpdated(final BlockPos pos, final Block bloc)
    {
    }

    @Override
    public void updateNeighborsAt(final BlockPos pos, final Block bloc)
    {
    }

    @Override
    public void updateNeighborsAtExceptFromFacing(final BlockPos pos, final Block bloc, final Direction sauf)
    {
    }

    @Override
    public void neighborChanged(final BlockPos pos, final Block bloc, final BlockPos de)
    {
    }

    @Override
    public void neighborChanged(final BlockState etat, final BlockPos pos, final Block bloc, final BlockPos de, final boolean pousse)
    {
    }

    @Override
    public void blockEntityChanged(final BlockPos pos)
    {
    }

    @Override
    public void invalidateCapabilities(final BlockPos pos)
    {
    }

    @Override
    public void blockEvent(final BlockPos pos, final Block bloc, final int id, final int valeur)
    {
    }

    @Override
    public void levelEvent(@Nullable final Player joueur, final int type, final BlockPos pos, final int valeur)
    {
    }

    @Override
    public void gameEvent(final Holder<GameEvent> quoi, final Vec3 ou, final GameEvent.Context contexte)
    {
    }

    @Override
    public void playSeededSound(@Nullable final Player joueur, final double x, final double y, final double z, final Holder<SoundEvent> son, final SoundSource source,
      final float volume, final float ton, final long graine)
    {
    }

    @Override
    public <P extends ParticleOptions> int sendParticles(final P type, final double x, final double y, final double z, final int nombre, final double dx,
      final double dy, final double dz, final double vitesse)
    {
        return 0;
    }

    @Override
    public boolean addFreshEntity(final Entity e)
    {
        return false;
    }

    @Override
    public void scheduleTick(final BlockPos pos, final Block bloc, final int delai)
    {
        suites.put(pos.immutable(), new Suite(bloc, null, delai));
    }

    @Override
    public void scheduleTick(final BlockPos pos, final Fluid fluide, final int delai)
    {
        suites.put(pos.immutable(), new Suite(null, fluide, delai));
    }

    @Override
    public List<Entity> getEntities(@Nullable final Entity sauf, final AABB zone, final Predicate<? super Entity> filtre)
    {
        return List.of();
    }

    @Override
    public <E extends Entity> List<E> getEntities(final EntityTypeTest<Entity, E> type, final AABB zone, final Predicate<? super E> filtre)
    {
        return List.of();
    }

    @Override
    public <E extends Entity> void getEntities(final EntityTypeTest<Entity, E> type, final AABB zone, final Predicate<? super E> filtre, final List<? super E> liste,
      final int max)
    {
    }
}
