package fr.kodistan.interregne.tutorial;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.mojang.math.Transformation;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.ConstructionSite;
import fr.kodistan.interregne.network.WarRecapPayload;
import fr.kodistan.interregne.politics.WarRules;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.terrain.AncreSol;
import fr.kodistan.interregne.walls.Terrain;
import fr.kodistan.interregne.walls.WallBlocks;
import fr.kodistan.interregne.walls.WallRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The end of a rival town ({@link Rivale}): its buildings and its wall come down before the player's eyes, a few blocks a
 * tick from the roofs down, and leave low ruins on closed ground. The town itself is already deleted: the land is free.
 * <p>
 * Every step is decided at the start and saved with the block it expects to find: a block a player put there, before or
 * during the fall, is never the one expected and stays. A restart picks up where it was, and the chunks are kept loaded, so
 * nobody has to be there.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Effondrement extends SavedData
{
    private static final String NOM = "interregne_effondrements";
    /** From the first block to the last, in ticks. */
    public static final int DUREE = 24 * 20;
    /** A breath between the victory and the first stone. */
    private static final int ATTENTE = 40;
    /** Nobody is hurt by a floor that gives way, a little after the last block too. */
    private static final int SURSIS = 100;
    /** How long a player back in the world settles before the recap opens. */
    private static final int PRESENT = 60;
    /** Recaps kept for a player who is away. */
    private static final int GARDES = 3;
    private static final int CHUTES_MAX = 32;
    private static final int CHUTE_TICKS = 14;
    private static final double VUE = 160;
    private static final int NUAGES = 4;
    private static final Block[] GRAVATS = {Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE_SLAB, Blocks.COBBLESTONE_SLAB};

    /** One step: at {@code tick}, the block {@code attendu} standing at {@code pos} becomes {@code apres}. */
    private record Pas(int tick, long pos, Block attendu, Block apres)
    {
    }

    private record Chute(Display.BlockDisplay bloc, BlockState etat, int finie, double sol)
    {
    }

    public static final class Chantier
    {
        private final String nom;
        private final BoundingBox boite;
        private final List<Pas> pas;
        private final List<long[]> chunks;
        private int age;
        private int fait;

        private Chantier(final String nom, final BoundingBox boite, final List<Pas> pas, final List<long[]> chunks)
        {
            this.nom = nom;
            this.boite = boite;
            this.pas = pas;
            this.chunks = chunks;
        }

        public boolean fini()
        {
            return fait >= pas.size();
        }

        public int total()
        {
            return pas.size();
        }
    }

    private final List<Chantier> chantiers = new ArrayList<>();
    private static final List<Chute> CHUTES = new ArrayList<>();

    public static Effondrement get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Effondrement::new, Effondrement::load, null), NOM);
    }

    public List<Chantier> enCours()
    {
        return List.copyOf(chantiers);
    }

    // --- What falls ---

    /** Works out the fall of this town and starts it. To call while the town still exists: it knows its plans and its wall. */
    static void lancer(final ServerLevel level, final IColony ville)
    {
        final List<Pas> pas = new ArrayList<>();
        final List<BoundingBox> boites = new ArrayList<>();
        final IBuilding hotel = ville.getBuildingManager().getTownHall();
        final List<IBuilding> batiments = new ArrayList<>(ville.getBuildingManager().getBuildings().values());
        batiments.sort(Comparator.comparingDouble(b -> b.getPosition().distSqr(ville.getCenter())));
        double debut = 0.12;
        for (final IBuilding b : batiments)
        {
            if (b.getBuildingLevel() < 1)
            {
                continue;
            }
            if (b instanceof fr.kodistan.interregne.region.BuildingDepotRegional depot)
            {
                // Its hidden motor is in no plan: nothing below would take it down
                fr.kodistan.interregne.region.DepotDecor.retirer(level, depot);
            }
            final BoundingBox boite = batiment(level, b, b == hotel ? 0 : debut, pas);
            if (boite != null)
            {
                boites.add(boite);
            }
            debut += b == hotel ? 0 : 0.12;
        }
        final WallRegistry.Wall mur = WallRegistry.get(level.getServer()).of(ville);
        if (mur != null)
        {
            boites.add(muraille(level, mur, ville.getCenter(), pas));
        }
        if (pas.isEmpty())
        {
            return;
        }
        pas.sort(Comparator.comparingInt(Pas::tick));
        final BoundingBox boite = BoundingBox.encapsulatingBoxes(boites).orElseThrow();
        final List<long[]> chunks = new ArrayList<>();
        for (int x = boite.minX() - 16 >> 4; x <= boite.maxX() + 16 >> 4; x++)
        {
            for (int z = boite.minZ() - 16 >> 4; z <= boite.maxZ() + 16 >> 4; z++)
            {
                if (level.setChunkForced(x, z, true))
                {
                    chunks.add(new long[] {x, z});
                }
            }
        }
        final Effondrement data = get(level.getServer());
        data.chantiers.add(new Chantier(ville.getName(), boite, pas, chunks));
        data.setDirty();
        InterregneMod.LOGGER.info("Effondrement de {} : {} blocs en {} s", ville.getName(), pas.size(), DUREE / 20);
    }

    private static BoundingBox batiment(final ServerLevel level, final IBuilding b, final double debut, final List<Pas> pas)
    {
        final Blueprint plan = StructurePacks.getBlueprint(b.getStructurePack(), Rivale.niveau(b.getBlueprintPath(), b.getBuildingLevel()), true, level.registryAccess());
        if (plan == null)
        {
            InterregneMod.LOGGER.warn("Effondrement : plan introuvable, {} {}", b.getStructurePack(), b.getBlueprintPath());
            return null;
        }
        final int sol = b.getPosition().getY() - AncreSol.decalage(plan);
        plan.setRotationMirror(b.getRotationMirror(), level);
        final BlockState[] palette = plan.getPalette();
        final short[][][] structure = plan.getStructure();
        final BlockPos origine = b.getPosition().subtract(plan.getPrimaryBlockOffset());
        // The roof is where the plan's last block is: the empty layers above would delay the first stone
        int faite = structure.length;
        while (faite > 1 && java.util.Arrays.stream(structure[faite - 1]).allMatch(rangee -> vide(rangee, palette)))
        {
            faite--;
        }
        final int haut = faite;
        final double duree = 0.45;
        for (int y = 0; y < haut; y++)
        {
            for (int z = 0; z < structure[y].length; z++)
            {
                for (int x = 0; x < structure[y][z].length; x++)
                {
                    final BlockState prevu = palette[structure[y][z][x]];
                    if (BuiltInRegistries.BLOCK.getKey(prevu.getBlock()).getNamespace().equals("structurize")
                          || prevu.getBlock() instanceof com.minecolonies.api.blocks.AbstractBlockHut<?>)
                    {
                        continue;
                    }
                    final BlockPos pos = origine.offset(x, y, z);
                    final BlockState la = level.getBlockState(pos);
                    if (la.getBlock() != prevu.getBlock() && !la.isAir())
                    {
                        continue;
                    }
                    if (pos.getY() <= sol)
                    {
                        // The floor stays, closed: whatever does not carry a step is earth again
                        if (!la.isCollisionShapeFullBlock(level, pos))
                        {
                            pas.add(new Pas(tick(debut + duree), pos.asLong(), la.getBlock(), pos.getY() == sol ? Blocks.GRASS_BLOCK : Blocks.DIRT));
                        }
                        continue;
                    }
                    final Block apres = reste(level, pos, la, sol) ? la.getBlock() : pos.getY() == sol + 1 ? gravats(level, pos) : Blocks.AIR;
                    if (apres != la.getBlock())
                    {
                        final double rang = accroche(la) ? 0 : 0.08 + 0.92 * (haut - y) / haut;
                        pas.add(new Pas(tick(debut + duree * rang + 0.02 * hasard(pos, 5)), pos.asLong(), la.getBlock(), apres));
                    }
                }
            }
        }
        return new BoundingBox(origine.getX(), origine.getY(), origine.getZ(), origine.getX() + plan.getSizeX() - 1, origine.getY() + haut - 1,
          origine.getZ() + plan.getSizeZ() - 1);
    }

    private static boolean vide(final short[] rangee, final BlockState[] palette)
    {
        for (final short numero : rangee)
        {
            final BlockState etat = palette[numero];
            if (!etat.isAir() && !BuiltInRegistries.BLOCK.getKey(etat.getBlock()).getNamespace().equals("structurize"))
            {
                return false;
            }
        }
        return true;
    }

    /** The wall gives way from the side facing east, both ways round, each stretch from its top down. */
    private static BoundingBox muraille(final ServerLevel level, final WallRegistry.Wall mur, final BlockPos centre, final List<Pas> pas)
    {
        BoundingBox boite = null;
        for (final long serre : mur.placed())
        {
            final BlockPos pos = BlockPos.of(serre);
            boite = boite == null ? new BoundingBox(pos) : boite.encapsulate(pos);
            final BlockState la = level.getBlockState(pos);
            if (la.isAir() || !WallBlocks.isWallBlock(la))
            {
                continue;
            }
            final Terrain.Probe dessous = mur.ground().get(WallRegistry.cell(pos.getX(), pos.getZ()));
            final int sol = dessous == null ? pos.getY() - 1 : dessous.ground();
            final double tour = Math.abs(Math.atan2(pos.getZ() - centre.getZ(), pos.getX() - centre.getX())) / Math.PI;
            if (pos.getY() <= sol)
            {
                if (pos.getY() == sol && !dessous.water() && hasard(pos, 2) < 0.5)
                {
                    pas.add(new Pas(tick(0.28 + 0.7 * tour), serre, la.getBlock(), Blocks.GRASS_BLOCK));
                }
                continue;
            }
            if (dessous != null && !dessous.water() && reste(level, pos, la, sol))
            {
                continue;
            }
            final double rang = accroche(la) ? 0 : Math.max(0.2, 1 - (pos.getY() - sol) / 16.0);
            pas.add(new Pas(tick(0.18 + 0.7 * tour + 0.1 * rang), serre, la.getBlock(), Blocks.AIR));
        }
        return boite;
    }

    private static int tick(final double part)
    {
        return ATTENTE + (int) Math.round(Math.min(1, part) * DUREE);
    }

    /** Stumps of wall, one or two blocks high, by small groups: solid blocks only, each on another. */
    private static boolean reste(final ServerLevel level, final BlockPos pos, final BlockState etat, final int sol)
    {
        final double tirage = hasard(new BlockPos(pos.getX() >> 1, 0, pos.getZ() >> 1), 3);
        final int hauteur = tirage < 0.45 ? 0 : tirage < 0.8 ? 1 : 2;
        if (pos.getY() - sol > hauteur || !muret(level, pos, etat))
        {
            return false;
        }
        final BlockPos dessous = pos.below();
        return pos.getY() == sol + 1 ? level.getBlockState(dessous).isCollisionShapeFullBlock(level, dessous) : muret(level, dessous, level.getBlockState(dessous));
    }

    private static boolean muret(final ServerLevel level, final BlockPos pos, final BlockState etat)
    {
        return etat.isCollisionShapeFullBlock(level, pos) && etat.canOcclude() && !etat.hasBlockEntity() && !etat.is(Blocks.CRAFTING_TABLE)
                 && !(etat.getBlock() instanceof net.minecraft.world.level.block.FallingBlock);
    }

    /** What now and then lies on the floor once the roof is down. */
    private static Block gravats(final ServerLevel level, final BlockPos pos)
    {
        final BlockPos dessous = pos.below();
        return hasard(pos, 7) < 0.05 && level.getBlockState(dessous).isCollisionShapeFullBlock(level, dessous)
                 ? GRAVATS[(int) (hasard(pos, 11) * GRAVATS.length)] : Blocks.AIR;
    }

    /** Between 0 and 1, always the same for a place. */
    private static double hasard(final BlockPos pos, final int sel)
    {
        return (net.minecraft.util.Mth.getSeed(pos.getX() + 31 * sel, pos.getY(), pos.getZ() - 17 * sel) >>> 12 & 0xFFFFF) / (double) 0x100000;
    }

    /** What only holds on another block, or in two halves: it goes first and without waking the other half, or it drops as an item. */
    private static boolean accroche(final BlockState state)
    {
        return state.getPistonPushReaction() == PushReaction.DESTROY || state.getBlock() instanceof SignBlock
                 || state.getBlock() instanceof AbstractBannerBlock || state.getBlock() instanceof LanternBlock;
    }

    // --- The fall ---

    /**
     * A recap that waits, saved: the taken rival's, for each winner, until there is nothing left to watch fall; any other war's,
     * for a member who was away when it ended.
     */
    private static final class Bilan
    {
        private final UUID joueur;
        private final WarRecapPayload recap;
        private int reste;
        /** The town whose shield the recap tells, to say what is left of it when it opens; {@link WarRules#PERSONNE} for none. */
        private final int abri;
        /** Ticks since the player is there and alive: a screen sent during the join is closed by the loading one. */
        private int present;

        private Bilan(final UUID joueur, final WarRecapPayload recap, final int reste, final int abri)
        {
            this.abri = abri;
            this.joueur = joueur;
            this.recap = recap;
            this.reste = reste;
        }
    }

    private final List<Bilan> bilans = new ArrayList<>();
    /** « Tutoriel terminé », with the town's name, for the players who still have a recap to read before. */
    private final Map<UUID, String> fins = new HashMap<>();

    public static void finApresBilan(final MinecraftServer server, final ServerPlayer joueur, final String ville)
    {
        final Effondrement data = get(server);
        data.fins.put(joueur.getUUID(), ville);
        data.setDirty();
    }

    /** « Tutoriel terminé » is still to be told to this player, after the recap he has to read. */
    public static boolean finAttendue(final MinecraftServer server, final UUID joueur)
    {
        return get(server).fins.containsKey(joueur);
    }

    private void annoncerFins(final MinecraftServer server)
    {
        final List<ServerPlayer> annonces = new ArrayList<>();
        fins.entrySet().removeIf(fin -> {
            final ServerPlayer joueur = server.getPlayerList().getPlayer(fin.getKey());
            if (joueur == null || bilans.stream().anyMatch(b -> b.joueur.equals(fin.getKey())))
            {
                return false;
            }
            Tutorial.banner(joueur, "Tutoriel terminé", fin.getValue() + " tient debout ! La suite est facultative.", true);
            annonces.add(joueur);
            setDirty();
            return true;
        });
        annonces.forEach(Tutorial::sync);
    }

    public static void bilanApres(final MinecraftServer server, final ServerPlayer joueur, final WarRecapPayload recap)
    {
        final Effondrement data = get(server);
        data.bilans.add(new Bilan(joueur.getUUID(), recap, ATTENTE + DUREE + 40, WarRules.PERSONNE));
        data.setDirty();
    }

    /** This player is away: he reads it once back. Only his last {@link #GARDES} are kept. */
    public static void bilanAuRetour(final MinecraftServer server, final UUID joueur, final WarRecapPayload recap, final int abri)
    {
        final Effondrement data = get(server);
        data.bilans.add(new Bilan(joueur, recap, 0, abri));
        final List<Bilan> siens = data.bilans.stream().filter(b -> b.joueur.equals(joueur)).toList();
        data.bilans.removeAll(siens.subList(0, Math.max(0, siens.size() - GARDES)));
        data.setDirty();
    }

    /** The recaps this player has still to see (GameTests). */
    public List<WarRecapPayload> bilansDe(final UUID joueur)
    {
        return bilans.stream().filter(b -> b.joueur.equals(joueur)).map(b -> b.recap).toList();
    }

    private void ouvrirBilans(final MinecraftServer server)
    {
        if (bilans.isEmpty())
        {
            return;
        }
        setDirty();
        bilans.removeIf(b -> {
            final ServerPlayer joueur = server.getPlayerList().getPlayer(b.joueur);
            b.reste = Math.max(0, b.reste - 1);
            b.present = joueur == null || !joueur.isAlive() ? 0 : b.present + 1;
            if (b.reste > 0 || b.present < PRESENT)
            {
                return false;
            }
            PacketDistributor.sendToPlayer(joueur, b.abri == WarRules.PERSONNE ? b.recap
              : b.recap.abri(Wars.get(server).shieldLeft(b.abri, server.overworld().getGameTime())));
            return true;
        });
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final Effondrement data = get(event.getServer());
        final ServerLevel level = event.getServer().overworld();
        final int tick = event.getServer().getTickCount();
        CHUTES.removeIf(c -> {
            if (tick < c.finie())
            {
                return false;
            }
            poudre(level, new BlockParticleOption(ParticleTypes.BLOCK, c.etat()), c.bloc().getX() + 0.5, c.sol() + 0.3, c.bloc().getZ() + 0.5, 10, 0.4);
            c.bloc().discard();
            return true;
        });
        data.ouvrirBilans(event.getServer());
        data.annoncerFins(event.getServer());
        for (final Chantier c : List.copyOf(data.chantiers))
        {
            avancer(level, c, tick);
            data.setDirty();
            if (c.fini() && c.age > (c.pas.isEmpty() ? 0 : c.pas.getLast().tick()) + SURSIS)
            {
                c.chunks.forEach(chunk -> level.setChunkForced((int) chunk[0], (int) chunk[1], false));
                data.chantiers.remove(c);
                InterregneMod.LOGGER.info("Effondrement de {} terminé", c.nom);
            }
        }
    }

    private static void avancer(final ServerLevel level, final Chantier c, final int tick)
    {
        if (!c.fini())
        {
            final BlockPos pos = BlockPos.of(c.pas.get(c.fait).pos());
            if (!level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4))
            {
                // The assault held it when the fall began, and has let it go since
                if (level.setChunkForced(pos.getX() >> 4, pos.getZ() >> 4, true))
                {
                    c.chunks.add(new long[] {pos.getX() >> 4, pos.getZ() >> 4});
                }
                return;
            }
        }
        if (c.age == 0)
        {
            final BlockPos centre = c.boite.getCenter();
            level.playSound(null, centre, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 6F, 0.5F);
        }
        c.age++;
        int effets = 0;
        final List<BlockPos> tombes = new ArrayList<>();
        while (!c.fini() && c.pas.get(c.fait).tick() <= c.age)
        {
            final Pas p = c.pas.get(c.fait++);
            final BlockPos pos = BlockPos.of(p.pos());
            final BlockState la = level.getBlockState(pos);
            if (la.getBlock() != p.attendu())
            {
                continue;
            }
            poser(level, c, p, pos, la);
            if (!la.isAir() && pos.getY() > c.boite.minY() + 1)
            {
                tombes.add(pos);
                if (effets++ < 3)
                {
                    poudre(level, new BlockParticleOption(ParticleTypes.BLOCK, la), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 8, 0.5);
                }
                if (effets <= 2 && CHUTES.size() < CHUTES_MAX && la.isCollisionShapeFullBlock(level, pos) && !la.hasBlockEntity())
                {
                    tomber(level, pos, la, tick);
                }
            }
        }
        if (tombes.isEmpty())
        {
            return;
        }
        final BlockPos dernier = tombes.getLast();
        final double x = dernier.getX() + 0.5;
        final double y = dernier.getY() + 0.5;
        final double z = dernier.getZ() + 0.5;
        if (c.age % 2 == 0)
        {
            // Smoke wherever something falls at this moment, the wall as much as the houses
            for (int i = 0; i < NUAGES; i++)
            {
                final BlockPos ici = tombes.get(level.random.nextInt(tombes.size()));
                poudre(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, ici.getX() + 0.5, ici.getY() + 0.5, ici.getZ() + 0.5, 5, 2);
                poudre(level, ParticleTypes.POOF, ici.getX() + 0.5, ici.getY() - 1, ici.getZ() + 0.5, 12, 2.5);
            }
        }
        if (c.age % 12 == 0)
        {
            poudre(level, ParticleTypes.EXPLOSION, x, y, z, 1, 0);
            level.playSound(null, dernier, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 2F, 0.5F + level.random.nextFloat() * 0.3F);
        }
        else if (c.age % 4 == 0)
        {
            level.playSound(null, dernier, level.getBlockState(dernier.below()).getSoundType().getBreakSound(), SoundSource.BLOCKS, 2F, 0.6F);
        }
    }

    private static void poser(final ServerLevel level, final Chantier c, final Pas p, final BlockPos pos, final BlockState la)
    {
        BlockState apres = p.apres().defaultBlockState();
        if (!apres.isAir())
        {
            for (final LivingEntity vivant : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos)))
            {
                // Rubble never falls on anyone; the ground closes under his feet, not over his head
                if (pos.getY() > c.boite.minY() + 1 && apres.getBlock() != Blocks.GRASS_BLOCK && apres.getBlock() != Blocks.DIRT)
                {
                    apres = Blocks.AIR.defaultBlockState();
                    break;
                }
                vivant.teleportTo(vivant.getX(), pos.getY() + 1, vivant.getZ());
            }
            if (apres.is(Blocks.GRASS_BLOCK) && level.getBlockState(pos.above()).isSolidRender(level, pos.above()))
            {
                apres = Blocks.DIRT.defaultBlockState();
            }
        }
        if (apres.getBlock() != la.getBlock())
        {
            level.setBlock(pos, apres, accroche(la) ? Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE : Block.UPDATE_ALL);
        }
    }

    /** The block seen falling to the ground, spinning a little. */
    private static void tomber(final ServerLevel level, final BlockPos pos, final BlockState etat, final int tick)
    {
        BlockPos sol = pos.below();
        while (pos.getY() - sol.getY() < 24 && level.getBlockState(sol).getCollisionShape(level, sol).isEmpty())
        {
            sol = sol.below();
        }
        final int hauteur = pos.getY() - sol.getY() - 1;
        if (hauteur < 2)
        {
            return;
        }
        final Display.BlockDisplay bloc = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
        bloc.setBlockState(etat);
        bloc.moveTo(pos.getX(), pos.getY(), pos.getZ());
        bloc.addTag(ConstructionSite.FLYING_TAG);
        bloc.setTransformation(Transformation.identity());
        level.addFreshEntity(bloc);
        level.getServer().tell(new net.minecraft.server.TickTask(tick + 1, () -> {
            bloc.setTransformationInterpolationDelay(0);
            bloc.setTransformationInterpolationDuration(CHUTE_TICKS);
            bloc.setTransformation(new Transformation(new Vector3f(level.random.nextFloat() - 0.5F, -hauteur, level.random.nextFloat() - 0.5F),
              new Quaternionf().rotationXYZ(level.random.nextFloat() * 1.5F, 0, level.random.nextFloat() * 1.5F), new Vector3f(1, 1, 1), new Quaternionf()));
        }));
        CHUTES.add(new Chute(bloc, etat, tick + CHUTE_TICKS + 2, sol.getY() + 1));
    }

    private static void poudre(final ServerLevel level, final ParticleOptions grain, final double x, final double y, final double z, final int nombre, final double etendue)
    {
        for (final ServerPlayer joueur : level.players())
        {
            if (joueur.distanceToSqr(x, y, z) < VUE * VUE)
            {
                level.sendParticles(joueur, grain, true, x, y, z, nombre, etendue, etendue / 2, etendue, 0.02);
            }
        }
    }

    @SubscribeEvent
    public static void onChute(final LivingFallEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer joueur && joueur.serverLevel() == joueur.server.overworld()
              && get(joueur.server).chantiers.stream().anyMatch(c -> new AABB(c.boite.minX(), c.boite.minY() - 4, c.boite.minZ(), c.boite.maxX() + 1, c.boite.maxY() + 8,
                 c.boite.maxZ() + 1).contains(joueur.position())))
        {
            event.setDamageMultiplier(0);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        CHUTES.clear();
    }

    // --- Saved ---

    /** What a restart does to the falls under way (GameTests). */
    public static void relire(final MinecraftServer server)
    {
        final CompoundTag ecrit = get(server).save(new CompoundTag(), server.registryAccess());
        server.overworld().getDataStorage().set(NOM, load(ecrit, server.registryAccess()));
        CHUTES.forEach(c -> c.bloc().discard());
        CHUTES.clear();
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final ListTag liste = new ListTag();
        for (final Chantier c : chantiers)
        {
            final CompoundTag t = new CompoundTag();
            t.putString("nom", c.nom);
            t.putInt("age", c.age);
            t.putIntArray("boite", new int[] {c.boite.minX(), c.boite.minY(), c.boite.minZ(), c.boite.maxX(), c.boite.maxY(), c.boite.maxZ()});
            t.putLongArray("chunks", c.chunks.stream().flatMapToLong(java.util.Arrays::stream).toArray());
            final Map<Block, Integer> numeros = new HashMap<>();
            final ListTag blocs = new ListTag();
            final List<Pas> reste = c.pas.subList(c.fait, c.pas.size());
            final long[] ou = new long[reste.size()];
            final int[] pas = new int[reste.size() * 3];
            for (int i = 0; i < reste.size(); i++)
            {
                final Pas p = reste.get(i);
                ou[i] = p.pos();
                pas[3 * i] = p.tick();
                pas[3 * i + 1] = numero(p.attendu(), numeros, blocs);
                pas[3 * i + 2] = numero(p.apres(), numeros, blocs);
            }
            t.put("blocs", blocs);
            t.putLongArray("ou", ou);
            t.putIntArray("pas", pas);
            liste.add(t);
        }
        tag.put("chantiers", liste);
        final ListTag attendent = new ListTag();
        for (final Bilan b : bilans)
        {
            final CompoundTag t = new CompoundTag();
            t.putUUID("joueur", b.joueur);
            t.putInt("reste", b.reste);
            t.putInt("abri", b.abri);
            final RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), (RegistryAccess) provider);
            WarRecapPayload.STREAM_CODEC.encode(buf, b.recap);
            t.putByteArray("recap", ByteBufUtil.getBytes(buf));
            attendent.add(t);
        }
        tag.put("bilans", attendent);
        final CompoundTag termines = new CompoundTag();
        fins.forEach((joueur, ville) -> termines.putString(joueur.toString(), ville));
        tag.put("fins", termines);
        return tag;
    }

    private static int numero(final Block bloc, final Map<Block, Integer> numeros, final ListTag blocs)
    {
        return numeros.computeIfAbsent(bloc, b -> {
            blocs.add(StringTag.valueOf(BuiltInRegistries.BLOCK.getKey(b).toString()));
            return blocs.size() - 1;
        });
    }

    public static Effondrement load(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final Effondrement data = new Effondrement();
        final ListTag liste = tag.getList("chantiers", Tag.TAG_COMPOUND);
        for (int i = 0; i < liste.size(); i++)
        {
            final CompoundTag t = liste.getCompound(i);
            final ListTag noms = t.getList("blocs", Tag.TAG_STRING);
            final Block[] blocs = new Block[noms.size()];
            for (int j = 0; j < blocs.length; j++)
            {
                blocs[j] = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(noms.getString(j)));
            }
            final long[] ou = t.getLongArray("ou");
            final int[] p = t.getIntArray("pas");
            final List<Pas> pas = new ArrayList<>();
            for (int j = 0; j < ou.length; j++)
            {
                pas.add(new Pas(p[3 * j], ou[j], blocs[p[3 * j + 1]], blocs[p[3 * j + 2]]));
            }
            final long[] plats = t.getLongArray("chunks");
            final List<long[]> chunks = new ArrayList<>();
            for (int j = 0; j + 1 < plats.length; j += 2)
            {
                chunks.add(new long[] {plats[j], plats[j + 1]});
            }
            final int[] b = t.getIntArray("boite");
            final Chantier c = new Chantier(t.getString("nom"), new BoundingBox(b[0], b[1], b[2], b[3], b[4], b[5]), pas, chunks);
            c.age = t.getInt("age");
            data.chantiers.add(c);
        }
        final CompoundTag termines = tag.getCompound("fins");
        termines.getAllKeys().forEach(joueur -> data.fins.put(UUID.fromString(joueur), termines.getString(joueur)));
        final ListTag attendent = tag.getList("bilans", Tag.TAG_COMPOUND);
        for (int i = 0; i < attendent.size(); i++)
        {
            final CompoundTag t = attendent.getCompound(i);
            try
            {
                data.bilans.add(new Bilan(t.getUUID("joueur"), WarRecapPayload.STREAM_CODEC.decode(
                  new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(t.getByteArray("recap")), (RegistryAccess) provider)), t.getInt("reste"), t.getInt("abri")));
            }
            catch (final RuntimeException ex)
            {
                // Written by another version of the mod: a recap lost, never the falls above
                InterregneMod.LOGGER.warn("Bilan de guerre illisible", ex);
            }
        }
        return data;
    }
}
