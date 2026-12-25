package fr.kodistan.interregne.client.build;

import com.ldtteam.structurize.blockentities.BlockEntityTagSubstitution;
import com.ldtteam.structurize.blocks.ModBlocks;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintUtils;
import com.ldtteam.structurize.client.BlueprintBlockInfoTransformHandler;
import com.ldtteam.structurize.client.ChunkOffsetBufferBuilderWrapper;
import com.ldtteam.structurize.client.fakelevel.BlueprintBlockAccess;
import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.storage.rendering.types.BlueprintPreviewData;
import com.ldtteam.structurize.util.BlockInfo;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import fr.kodistan.interregne.InterregneMod;
import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.slf4j.Logger;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * A ghost built without holding the frame. Structurize meshes a whole building in the frame that first shows it, once per
 * orientation: 280 ms for a warehouse on Duncan's machine, the worst jolt of the placing tool (retour R8). Here the block
 * entities, which any mod may tie to the game's thread, are made there a slice per frame; the blocks are meshed on a thread
 * of our own, as the game meshes its chunks; only the upload is left to the frame.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class FantomeEnFond
{
    private static final Logger LOGGER = LogUtils.getLogger();
    /** Per frame, all ghosts together. */
    private static final long BUDGET_NS = 1_500_000L;
    private static final ExecutorService FIL = Executors.newSingleThreadExecutor(r -> {
        final Thread t = new Thread(r, "Interregne-fantome");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });

    /** Grown on demand: the chunks' own sizes reserve 10 MB per ghost, and variants are flicked through. */
    private static final int MEMOIRE = 64 * 1024;
    /** Not drawn for this long: the player went on to another variant or side, the thread skips it. */
    private static final long OUBLI_NS = 500_000_000L;

    /** Quads of the biggest ghosts, times six. */
    private static final int INDICES = 1_500_000;

    private static long resteNs;

    /** What the renderer takes once ready. */
    public record Pret(BlueprintBlockAccess acces, List<Entity> entites, List<BlockEntity> objets, Map<RenderType, VertexBuffer> tampons)
    {
    }

    private final Blueprint source;
    private final RotationMirror rotation;
    private final BlueprintPreviewData apercu;
    private final BlueprintBlockAccess acces;
    private final List<BlockInfo> blocs;
    private final BlockState[] etats;
    private final Map<BlockPos, ModelData> donnees = new HashMap<>();
    private final Map<BlockPos, BlockEntity> objets = new HashMap<>();
    private int objet;
    private int etat;
    private List<Entity> entites;
    private CompletableFuture<Map<RenderType, MeshData>> maillage;
    private Map<RenderType, ByteBufferBuilder> memoires;
    /** The layers already on the graphics card, and those still to send; null while the blocks are meshed. */
    private Map<RenderType, VertexBuffer> tampons;
    private ArrayDeque<Map.Entry<RenderType, MeshData>> couches;
    private volatile long vuA;

    public FantomeEnFond(final BlueprintPreviewData apercu, final BlockPos coin)
    {
        this.apercu = apercu;
        source = apercu.getBlueprint();
        rotation = source.getRotationMirror();
        blocs = source.getBlockInfoAsList();
        etats = new BlockState[blocs.size()];
        acces = new BlueprintBlockAccess(source);
        acces.setWorldPos(coin);
        acces.setSolidSubstitutionOverride(apercu.getSolidSubstitutionOverride());
        acces.setRenderBlocksNiceOverride(apercu.getRenderBlocksNice());
    }

    /**
     * The game writes one table of indices for all its big meshes, and writes it whole again each time a bigger one comes:
     * wide enough at once, on the way into the world, rather than when a castle's ghost shows.
     */
    @SubscribeEvent
    public static void entree(final ClientPlayerNetworkEvent.LoggingIn event)
    {
        RenderSystem.recordRenderCall(() -> {
            RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS).bind(INDICES);
            VertexBuffer.unbind();
        });
    }

    @SubscribeEvent
    public static void nouvelleImage(final RenderFrameEvent.Pre event)
    {
        resteNs = BUDGET_NS;
    }

    /** The plan was turned under the work, in place: what was read of it no longer holds. */
    public boolean perime(final BlueprintPreviewData actuel)
    {
        return maillage == null && (actuel.getBlueprint() != source || source.getRotationMirror() != rotation);
    }

    /**
     * Goes on with the work.
     *
     * @return the ghost once it is ready, or null
     * @throws RuntimeException when a block refused: Structurize's own way, which names the block, takes over
     */
    public Pret avancer()
    {
        vuA = System.nanoTime();
        if (maillage == null)
        {
            final long debut = System.nanoTime();
            preparer(debut + resteNs);
            resteNs = Math.max(0, resteNs - (System.nanoTime() - debut));
            return null;
        }
        if (!maillage.isDone())
        {
            return null;
        }
        if (tampons == null)
        {
            final Map<RenderType, MeshData> pretes;
            try
            {
                pretes = maillage.join();
            }
            catch (final RuntimeException e)
            {
                liberer();
                throw e;
            }
            if (pretes == null)
            {
                // Skipped while it was not shown, and shown again: the thread takes it back at the next frame
                liberer();
                maillage = null;
                return null;
            }
            tampons = new Reference2ObjectArrayMap<>(RenderType.chunkBufferLayers().size());
            couches = new ArrayDeque<>(pretes.entrySet());
        }
        // One layer at a time: sending a town hall whole showed up in the slowest frames
        while (!couches.isEmpty())
        {
            if (resteNs <= 0)
            {
                return null;
            }
            final long debut = System.nanoTime();
            final Map.Entry<RenderType, MeshData> couche = couches.poll();
            final int indices = couche.getValue().drawState().indexCount();
            final VertexBuffer tampon = new VertexBuffer(VertexBuffer.Usage.STATIC);
            tampons.put(couche.getKey(), tampon);
            tampon.bind();
            tampon.upload(couche.getValue());
            VertexBuffer.unbind();
            final long duree = System.nanoTime() - debut;
            resteNs -= duree;
            LOGGER.debug("Ghost of {}: {} indices sent in {} ms", source.getName(), indices, duree / 1e6);
        }
        liberer();
        final Pret pret = new Pret(acces, entites, new ArrayList<>(objets.values()), tampons);
        tampons = null;
        return pret;
    }

    /** The work is dropped; its memory goes once the thread is done with it. */
    public void abandonner()
    {
        if (tampons != null)
        {
            tampons.values().forEach(VertexBuffer::close);
            tampons = null;
        }
        if (maillage != null)
        {
            maillage.whenComplete((m, e) -> Minecraft.getInstance().execute(this::liberer));
        }
    }

    private void liberer()
    {
        if (memoires != null)
        {
            memoires.values().forEach(ByteBufferBuilder::close);
            memoires = null;
        }
    }

    private void preparer(final long fin)
    {
        while (objet < blocs.size())
        {
            if (System.nanoTime() > fin)
            {
                return;
            }
            final BlockInfo info = BlueprintBlockInfoTransformHandler.getInstance().Transform(blocs.get(objet++));
            if (info.hasTileEntityData())
            {
                final BlockEntity be = BlueprintUtils.constructTileEntity(info, acces, source.getRegistryAccess());
                if (be != null)
                {
                    ajouter(info.getPos(), be);
                }
            }
        }
        if (entites == null)
        {
            entites = BlueprintUtils.instantiateEntities(source, acces);
            acces.setBlockEntities(objets);
            acces.setEntities(entites);
        }
        while (etat < blocs.size())
        {
            if (System.nanoTime() > fin)
            {
                return;
            }
            final BlockInfo info = blocs.get(etat);
            etats[etat++] = etat(info);
        }
        lancer();
    }

    private void ajouter(final BlockPos pos, final BlockEntity be)
    {
        donnees.put(pos, be.getModelData());
        objets.put(pos, be);
    }

    /** What stands for a block of the plan (a placeholder gives the block it is for), as Structurize reads it. */
    private BlockState etat(final BlockInfo info)
    {
        final BlockPos pos = info.getPos();
        if (!apercu.getRenderBlocksNice() || info.getState().getBlock() != ModBlocks.blockTagSubstitution.get())
        {
            return acces.prepareBlockStateForRendering(info.getState(), pos);
        }
        if (!(objets.remove(pos) instanceof final BlockEntityTagSubstitution tag))
        {
            return Blocks.AIR.defaultBlockState();
        }
        final var remplacement = tag.getReplacement();
        remplacement.serializedBE()
          .map(nbt -> BlockEntity.loadStatic(pos, remplacement.blockState(), nbt, source.getRegistryAccess()))
          .ifPresent(be -> {
              be.setLevel(acces);
              ajouter(pos, be);
          });
        return remplacement.blockState();
    }

    private void lancer()
    {
        // Our own copy, its placeholders already replaced: the player goes on turning the plan while the thread reads
        final Blueprint copie = copie();
        final Map<RenderType, BufferBuilder> tampons = new Reference2ObjectArrayMap<>(RenderType.chunkBufferLayers().size());
        memoires = new Reference2ObjectArrayMap<>(RenderType.chunkBufferLayers().size());
        for (final RenderType type : RenderType.chunkBufferLayers())
        {
            // Opened on the frame's thread: Iris picks the vertex format there
            final ByteBufferBuilder memoire = new ByteBufferBuilder(MEMOIRE);
            memoires.put(type, memoire);
            tampons.put(type, new BufferBuilder(memoire, type.mode(), type.format()));
        }
        acces.setLevelSource(copie);
        maillage = CompletableFuture.supplyAsync(() -> mailler(tampons), FIL);
    }

    private Blueprint copie()
    {
        final Map<BlockState, Short> numeros = new IdentityHashMap<>();
        final List<BlockState> palette = new ArrayList<>();
        final short[][][] structure = new short[source.getSizeY()][source.getSizeZ()][source.getSizeX()];
        for (int i = 0; i < etats.length; i++)
        {
            final BlockPos p = blocs.get(i).getPos();
            structure[p.getY()][p.getZ()][p.getX()] = numeros.computeIfAbsent(etats[i], s -> {
                palette.add(s);
                return (short) (palette.size() - 1);
            });
        }
        return new Blueprint((short) source.getSizeX(), source.getSizeY(), (short) source.getSizeZ(), (short) palette.size(), palette, structure,
          new CompoundTag[0], source.getRequiredMods(), source.getRegistryAccess());
    }

    private Map<RenderType, MeshData> mailler(final Map<RenderType, BufferBuilder> tampons)
    {
        if (System.nanoTime() - vuA > OUBLI_NS)
        {
            return null;
        }
        final BlockRenderDispatcher rendu = Minecraft.getInstance().getBlockRenderer();
        final RandomSource hasard = RandomSource.create();
        final PoseStack pose = new PoseStack();
        pose.translate(0.001, 0.001, 0.001);
        final ChunkOffsetBufferBuilderWrapper liquide = new ChunkOffsetBufferBuilderWrapper();
        for (int i = 0; i < etats.length; i++)
        {
            final BlockPos pos = blocs.get(i).getPos();
            final BlockState state = etats[i];
            final FluidState fluide = state.getFluidState();
            if (!fluide.isEmpty())
            {
                liquide.setOffset(tampons.get(ItemBlockRenderTypes.getRenderLayer(fluide)), pos.getX() & ~15, pos.getY() & ~15, pos.getZ() & ~15);
                rendu.renderLiquid(pos, acces, liquide, state, fluide);
            }
            if (state.getRenderShape() == RenderShape.INVISIBLE)
            {
                continue;
            }
            final BakedModel modele = rendu.getBlockModel(state);
            final ModelData donnee = modele.getModelData(acces, pos, state, donnees.getOrDefault(pos, ModelData.EMPTY));
            pose.pushPose();
            pose.translate(pos.getX(), pos.getY(), pos.getZ());
            for (final RenderType type : modele.getRenderTypes(state, hasard, donnee))
            {
                rendu.renderBatched(state, pos, acces, pose, tampons.get(type), true, hasard, donnee, type);
            }
            pose.popPose();
        }
        final Map<RenderType, MeshData> maillages = new Reference2ObjectArrayMap<>(tampons.size());
        tampons.forEach((type, tampon) -> {
            final MeshData mesh = tampon.build();
            if (mesh != null)
            {
                maillages.put(type, mesh);
            }
        });
        return maillages;
    }

    public static void signaler(final RuntimeException e, final Blueprint plan)
    {
        LOGGER.warn("Ghost of {} not built in the background, Structurize builds it", plan.getName(), e);
    }
}
