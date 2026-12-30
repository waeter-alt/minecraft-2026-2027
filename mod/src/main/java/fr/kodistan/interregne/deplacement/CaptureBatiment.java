package fr.kodistan.interregne.deplacement;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blockentities.BlockEntityTagSubstitution;
import com.ldtteam.structurize.blockentities.interfaces.IBlueprintDataProviderBE;
import com.ldtteam.structurize.blocks.ModBlocks;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintUtil;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.tag.ModTags;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.tileentities.AbstractTileEntityRack;
import com.minecolonies.api.util.BlockPosUtil;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.InstantBuildHandler;
import fr.kodistan.interregne.colony.PlacementOverlap;
import fr.kodistan.interregne.region.BuildingDepotRegional;
import fr.kodistan.interregne.region.DepotDecor;
import fr.kodistan.interregne.terrain.AncreSol;
import fr.kodistan.interregne.walls.Terrain;
import fr.kodistan.interregne.terrain.RegleBrosse;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Tuple;
import net.minecraft.world.Container;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.UUID;

/**
 * Les vrais blocs d'un bâtiment (contenu des coffres et retouches du joueur compris) et ce qui y est accroché, pris à
 * l'ancienne place et remis tournés à la nouvelle.
 *
 * <p>Ordre, dans un seul tick : {@link #preparer}, {@link Occupants#relever}, {@link #lire}, {@link #retirer}, l'ancien sol,
 * le nouveau sol, {@link #poser} (qui vérifie). Rien n'est écrit dans le monde avant {@link #retirer}, sauf par
 * {@link #preparer}. Une exception après {@link #retirer} laisse le monde à moitié déplacé : l'appelant doit couper net.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class CaptureBatiment
{
    /** Sans prévenir les voisins : rien ne tombe, rien ne coule pendant qu'on écrit. */
    static final int DRAPEAUX = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    /** Jusqu'où on suit ce que le joueur a bâti au-dessus du plan. */
    private static final int RALLONGE = 48;
    /** Portée des feuilles autour d'une bûche, comme leur chute. */
    private static final int FEUILLAGE = 6;

    /** Le plan du bâtiment n'est pas lisible : on ne sait pas ce qui lui appartient, le déplacement est refusé. */
    public static final class PlanIntrouvable extends RuntimeException
    {
        PlanIntrouvable(final IBuilding building)
        {
            super("plan introuvable : " + building.getStructurePack() + " / " + building.getBlueprintPath());
        }
    }

    /** Un bloc à déplacer, déjà tourné. {@code suite} : un tick programmé (bouton enfoncé, répéteur) à reprendre. */
    record Cellule(BlockPos de, BlockPos vers, BlockState etat, @Nullable CompoundTag nbt, boolean suite)
    {
    }

    /** Un objet et ses composants, pour compter sans tenir compte des piles. */
    public record Objet(Item objet, DataComponentPatch composants)
    {
    }

    /** Aussi loin qu'une structure mobile peut s'écarter de sa machine. */
    private static final int PORTEE_MACHINE = 64;

    private record Fixe(UUID id, Entity entite, CompoundTag nbt)
    {
    }

    private final Masque masque;
    private final Transformation t;
    private final BoundingBox boite;
    private final List<Cellule> cellules;
    private final Set<BlockPos> prises;
    private final List<Fixe> fixes;
    private final Map<Objet, Long> avant;

    private CaptureBatiment(final Masque masque, final Transformation t, final BoundingBox boite, final List<Cellule> cellules, final Set<BlockPos> prises,
      final List<Fixe> fixes, final Map<Objet, Long> avant)
    {
        this.masque = masque;
        this.t = t;
        this.boite = boite;
        this.cellules = cellules;
        this.prises = prises;
        this.fixes = fixes;
        this.avant = avant;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Ce qui appartient au bâtiment

    /** Le bâtiment et ceux qui lui sont liés (annexes d'un plan, tours d'une caserne), la racine en premier. */
    public static List<IBuilding> ensemble(final IBuilding building)
    {
        final var tous = building.getColony().getBuildingManager();
        final IBuilding parent = building.hasParent() ? tous.getBuilding(building.getParent()) : null;
        final IBuilding racine = parent == null ? building : parent;
        final List<IBuilding> ensemble = new ArrayList<>(List.of(racine));
        racine.getChildren().stream().sorted().map(tous::getBuilding).filter(b -> b != null && b != racine).forEach(ensemble::add);
        return ensemble;
    }

    /** Vrai pour une hutte qui n'a ni niveau ni plan (boîte postale, réserve) : elle tient en un bloc. */
    public static boolean seulBloc(final IBuilding building)
    {
        return building.getMaxBuildingLevel() == 0;
    }

    /**
     * L'emprise à donner à {@link Transformation} : les plans au niveau actuel, et ce que le joueur a bâti dessus.
     *
     * @throws PlanIntrouvable si un plan manque
     */
    public static BoundingBox emprise(final ServerLevel level, final List<IBuilding> ensemble)
    {
        return Masque.lire(level, ensemble).emprise;
    }

    /** Les plans du bâtiment au niveau actuel, posés dans le monde : quelle case est à lui. */
    static final class Masque
    {
        private record Pose(Blueprint plan, BlockPos origine)
        {
            @Nullable
            BlockState en(final BlockPos pos)
            {
                final BlockPos p = pos.subtract(origine);
                return p.getX() < 0 || p.getY() < 0 || p.getZ() < 0 || p.getX() >= plan.getSizeX() || p.getY() >= plan.getSizeY()
                         || p.getZ() >= plan.getSizeZ() ? null : plan.getBlockState(p);
            }
        }

        final ServerLevel level;
        final List<IBuilding> ensemble;
        final List<Pose> poses = new ArrayList<>();
        /** Les plans des niveaux d'avant, lus à la première question. */
        @Nullable
        private List<Pose> avant;
        final Set<BlockPos> huttes = new HashSet<>();
        /** Hauteur du sol du bâtiment. */
        final int plateau;
        BoundingBox emprise;

        private Masque(final ServerLevel level, final List<IBuilding> ensemble)
        {
            this.level = level;
            this.ensemble = ensemble;
            final IBuilding racine = ensemble.getFirst();
            BoundingBox boite = new BoundingBox(racine.getPosition());
            int sol = racine.getPosition().getY() - 1;
            for (final IBuilding b : ensemble)
            {
                huttes.add(b.getPosition().immutable());
                boite = union(boite, new BoundingBox(b.getPosition()));
                if (seulBloc(b))
                {
                    continue;
                }
                final Blueprint plan = plan(level, b);
                if (plan == null)
                {
                    // Une annexe est déjà dans le plan de sa racine
                    if (b == racine)
                    {
                        throw new PlanIntrouvable(b);
                    }
                    continue;
                }
                if (b == racine)
                {
                    sol = b.getPosition().getY() - AncreSol.decalage(plan);
                }
                final BlockPos origine = b.getPosition().subtract(plan.getPrimaryBlockOffset());
                poses.add(new Pose(plan, origine));
                boite = union(boite, BoundingBox.fromCorners(origine, origine.offset(plan.getSizeX() - 1, plan.getSizeY() - 1, plan.getSizeZ() - 1)));
            }
            plateau = sol;
            emprise = boite;
        }

        static Masque lire(final ServerLevel level, final List<IBuilding> ensemble)
        {
            final Masque m = new Masque(level, ensemble);
            if (!m.poses.isEmpty())
            {
                m.rallonger();
            }
            return m;
        }

        /** Ce que le joueur a bâti au-dessus du plan, d'un seul tenant avec le bâtiment, flotterait si on le laissait. */
        private void rallonger()
        {
            final int haut = emprise.maxY();
            final Deque<BlockPos> file = new ArrayDeque<>();
            final Set<BlockPos> vus = new HashSet<>();
            for (final BlockPos p : BlockPos.betweenClosed(emprise.minX(), haut, emprise.minZ(), emprise.maxX(), haut, emprise.maxZ()))
            {
                if (!level.getBlockState(p).isAir())
                {
                    file.add(p.immutable());
                }
            }
            int max = haut;
            while (!file.isEmpty())
            {
                Tranches.souffler();
                final BlockPos p = file.poll();
                for (final Direction d : Direction.values())
                {
                    final BlockPos q = p.relative(d);
                    if (q.getY() <= haut || q.getY() > haut + RALLONGE || q.getX() < emprise.minX() || q.getX() > emprise.maxX()
                          || q.getZ() < emprise.minZ() || q.getZ() > emprise.maxZ() || vus.contains(q) || Terrain.clearable(level, q, level.getBlockState(q)))
                    {
                        continue;
                    }
                    vus.add(q);
                    file.add(q);
                    max = Math.max(max, q.getY());
                }
            }
            emprise = new BoundingBox(emprise.minX(), emprise.minY(), emprise.minZ(), emprise.maxX(), max, emprise.maxZ());
        }

        /** Le bloc du plan à cette place, ou null hors des plans. Un vrai bloc d'un des plans prime sur « garder ». */
        @Nullable
        BlockState prevu(final BlockPos pos)
        {
            BlockState trouve = null;
            for (final Pose p : poses)
            {
                final BlockState s = p.en(pos);
                if (s != null && (trouve == null || laisse(trouve)))
                {
                    trouve = s;
                }
            }
            return trouve;
        }

        /**
         * Là où le plan garde ce qu'il trouve, un bloc posé par un niveau d'avant est resté : quatre barrières d'un entrepôt passé au
         * niveau 2 étaient annoncées comme des blocs du joueur.
         */
        boolean resteDAvant(final BlockPos pos, final Predicate<BlockState> pareil)
        {
            final BlockState maintenant = prevu(pos);
            if (maintenant != null && !laisse(maintenant))
            {
                return false;
            }
            if (avant == null)
            {
                avant = new ArrayList<>();
                for (final IBuilding b : ensemble)
                {
                    for (int n = 1; n < b.getBuildingLevel() && !seulBloc(b) && b.getStructurePack() != null && b.getBlueprintPath() != null; n++)
                    {
                        final String chemin = PlacementOverlap.cheminNiveau(b.getBlueprintPath(), n);
                        final Blueprint plan = chemin == null ? null : PlansLus.lire(level, b.getStructurePack(), chemin, sens(b));
                        if (plan != null)
                        {
                            avant.add(new Pose(plan, b.getPosition().subtract(plan.getPrimaryBlockOffset())));
                        }
                    }
                }
            }
            return avant.stream().map(p -> reel(p, pos)).anyMatch(s -> s != null && pareil.test(s));
        }

        /** Le bloc que Structurize pose vraiment pour cette case : un repère étiqueté cache un autre bloc. */
        @Nullable
        BlockState prevuReel(final BlockPos pos)
        {
            for (final Pose p : poses)
            {
                final BlockState s = reel(p, pos);
                if (s != null)
                {
                    return s;
                }
            }
            return prevu(pos);
        }

        /** Null si ce plan garde ce qu'il trouve là, ou n'y va pas. */
        @Nullable
        private BlockState reel(final Pose p, final BlockPos pos)
        {
            final BlockState s = p.en(pos);
            if (s == null || laisse(s))
            {
                return null;
            }
            if (!s.is(ModBlocks.blockTagSubstitution.get()))
            {
                return s;
            }
            final BlockPos c = pos.subtract(p.origine);
            final CompoundTag tag = p.plan.getTileEntities()[c.getY()][c.getZ()][c.getX()];
            return tag == null ? Blocks.AIR.defaultBlockState()
                     : BlockEntityTagSubstitution.deserializeReplacement(tag, level.registryAccess().createSerializationContext(NbtOps.INSTANCE)).blockState();
        }

        /** Les cases du bâtiment dans son emprise, et ce qui y est accroché dehors. */
        Set<BlockPos> prises()
        {
            final Set<BlockPos> prises = new HashSet<>(huttes);
            if (poses.isEmpty())
            {
                return prises;
            }
            final List<BlockPos> buches = new ArrayList<>();
            final List<BlockPos> feuilles = new ArrayList<>();
            for (final BlockPos m : BlockPos.betweenClosed(emprise.minX(), emprise.minY(), emprise.minZ(), emprise.maxX(), emprise.maxY(), emprise.maxZ()))
            {
                Tranches.souffler();
                final BlockState prevu = prevu(m);
                final BlockState monde = level.getBlockState(m);
                if (prevu != null && !laisse(prevu))
                {
                    if (prevu.isAir() && monde.getBlock() instanceof LeavesBlock && !monde.getValue(LeavesBlock.PERSISTENT))
                    {
                        feuilles.add(m.immutable());
                        continue;
                    }
                    if (monde.is(BlockTags.LOGS))
                    {
                        buches.add(m.immutable());
                    }
                    prises.add(m.immutable());
                }
                else if (aEmporter(m, monde))
                {
                    prises.add(m.immutable());
                }
            }
            // Un arbre du dehors qui passe au-dessus de la cour reste chez lui ; celui de la cour part avec elle
            for (final BlockPos f : feuilles)
            {
                if (buches.stream().anyMatch(b -> b.distManhattan(f) <= FEUILLAGE))
                {
                    prises.add(f);
                }
            }
            prises.addAll(accroches(prises));
            return prises;
        }

        /** Hors du plan : tout sauf le sol et la végétation sauvage. */
        private boolean aEmporter(final BlockPos pos, final BlockState monde)
        {
            if (Terrain.clearable(level, pos, monde))
            {
                return false;
            }
            if (!Terrain.natural(monde))
            {
                return true;
            }
            // De la terre posée sur le bâtiment (jardin sur un toit) n'est pas le sol : elle flotterait
            if (pos.getY() <= plateau || !monde.getFluidState().isEmpty())
            {
                return false;
            }
            for (BlockPos p = pos.below(); p.getY() >= plateau; p = p.below())
            {
                final BlockState s = level.getBlockState(p);
                if (s.isAir() || !Terrain.natural(s))
                {
                    return true;
                }
            }
            return false;
        }

        /** Torches, échelles, panneaux posés sur l'extérieur des murs : sans le bâtiment ils ne tiendraient plus. */
        private Set<BlockPos> accroches(final Set<BlockPos> prises)
        {
            final Set<BlockPos> parties = new HashSet<>(prises);
            final LevelReader sans = sans(level, parties);
            final Set<BlockPos> trouves = new HashSet<>();
            final Deque<BlockPos> file = new ArrayDeque<>(prises);
            while (!file.isEmpty())
            {
                Tranches.souffler();
                final BlockPos p = file.poll();
                for (final Direction d : Direction.values())
                {
                    final BlockPos q = p.relative(d);
                    if (parties.contains(q))
                    {
                        continue;
                    }
                    final BlockState s = level.getBlockState(q);
                    if (s.isAir() || Terrain.natural(s) || Terrain.clearable(level, q, s) || !s.canSurvive(level, q) || s.canSurvive(sans, q))
                    {
                        continue;
                    }
                    parties.add(q);
                    trouves.add(q);
                    file.add(q);
                }
            }
            return trouves;
        }

        /** « Garder ce qui est là » et « sol » : ces cases-là sont au terrain. */
        static boolean laisse(final BlockState s)
        {
            return s.is(ModBlocks.blockSubstitution.get()) || s.is(ModBlocks.blockSolidSubstitution.get());
        }
    }

    /** Le monde comme si ces cases étaient vides. */
    private static LevelReader sans(final ServerLevel level, final Set<BlockPos> vides)
    {
        return (LevelReader) Proxy.newProxyInstance(CaptureBatiment.class.getClassLoader(), new Class<?>[] {LevelReader.class}, (proxy, methode, args) -> {
            if (args != null && args.length == 1 && args[0] instanceof BlockPos p && vides.contains(p))
            {
                switch (methode.getName())
                {
                    case "getBlockState" ->
                    {
                        return Blocks.AIR.defaultBlockState();
                    }
                    case "getFluidState" ->
                    {
                        return Blocks.AIR.defaultBlockState().getFluidState();
                    }
                    case "getBlockEntity" ->
                    {
                        return null;
                    }
                    case "isEmptyBlock" ->
                    {
                        return true;
                    }
                    default ->
                    {
                    }
                }
            }
            try
            {
                return methode.invoke(level, args);
            }
            catch (final InvocationTargetException e)
            {
                throw e.getCause();
            }
        });
    }

    /** Le plan d'un bâtiment à son niveau actuel, tourné comme lui, ou null. */
    @Nullable
    static Blueprint plan(final ServerLevel level, final IBuilding building)
    {
        return plan(level, building, sens(building));
    }

    /** Le même, tourné autrement. Le plan est partagé : ne jamais le retourner. */
    @Nullable
    static Blueprint plan(final ServerLevel level, final IBuilding building, final RotationMirror sens)
    {
        final String pack = building.getStructurePack();
        final String chemin = building.getBlueprintPath();
        if (pack == null || chemin == null)
        {
            return null;
        }
        final String auNiveau = PlacementOverlap.cheminNiveau(chemin, Math.max(1, building.getBuildingLevel()));
        Blueprint plan = auNiveau == null ? null : PlansLus.lire(level, pack, auNiveau, sens);
        if (plan == null)
        {
            plan = PlansLus.lire(level, pack, chemin, sens);
        }
        return plan;
    }

    static RotationMirror sens(final IBuilding building)
    {
        final RotationMirror sens = building.getRotationMirror();
        return sens == null ? RotationMirror.NONE : sens;
    }

    static BoundingBox union(final BoundingBox a, final BoundingBox b)
    {
        return new BoundingBox(Math.min(a.minX(), b.minX()), Math.min(a.minY(), b.minY()), Math.min(a.minZ(), b.minZ()),
          Math.max(a.maxX(), b.maxX()), Math.max(a.maxY(), b.maxY()), Math.max(a.maxZ(), b.maxZ()));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Prendre

    /**
     * Remet en blocs ce qui est devenu une structure mobile de Create (ailes de moulin), pour que la capture le voie. Le décor
     * du Dépôt régional est retiré : {@link DepotDecor#refresh} le remonte à la nouvelle place.
     */
    public static List<BlockPos> preparer(final ServerLevel level, final List<IBuilding> ensemble, final BoundingBox emprise)
    {
        for (final IBuilding b : ensemble)
        {
            if (b instanceof BuildingDepotRegional depot)
            {
                DepotDecor.retirer(level, depot);
            }
        }
        final List<BlockEntity> pieces = new ArrayList<>();
        for (final BlockPos p : BlockPos.betweenClosed(emprise.minX(), emprise.minY(), emprise.minZ(), emprise.maxX(), emprise.maxY(), emprise.maxZ()))
        {
            Tranches.souffler();
            final BlockState s = level.getBlockState(p);
            if (s.hasBlockEntity() && create(s) && level.getBlockEntity(p) instanceof BlockEntity be)
            {
                pieces.add(be);
            }
        }
        final List<BlockPos> tournaient = pieces.stream().filter(be -> Boolean.TRUE.equals(champ(be, "running", null))).map(be -> be.getBlockPos().immutable()).toList();
        sansButin(() -> pieces.stream().filter(be -> !be.isRemoved()).forEach(CaptureBatiment::demonter));
        // Un moulin démonté se remonterait de lui-même deux ticks plus tard, en pleine étude
        pieces.stream().filter(be -> !be.isRemoved()).forEach(be -> {
            champ(be, "queuedReassembly", false);
            champ(be, "assembleNextTick", false);
        });
        return tournaient;
    }

    /** Une machine de Create démontée par {@link #preparer} se remonte d'elle-même au tick suivant. */
    static void relancer(final ServerLevel level, final BlockPos p)
    {
        if (level.getBlockEntity(p) instanceof BlockEntity be)
        {
            champ(be, "assembleNextTick", true);
        }
    }

    /** Lit un champ de Create, ou l'écrit si une valeur est donnée ; null s'il n'existe pas. */
    @Nullable
    private static Object champ(final Object be, final String nom, @Nullable final Object valeur)
    {
        for (Class<?> c = be.getClass(); c != null; c = c.getSuperclass())
        {
            try
            {
                final java.lang.reflect.Field f = c.getDeclaredField(nom);
                f.setAccessible(true);
                if (valeur != null)
                {
                    f.set(be, valeur);
                }
                return f.get(be);
            }
            catch (final NoSuchFieldException e)
            {
                // Dans une classe parente, peut-être
            }
            catch (final ReflectiveOperationException e)
            {
                throw new IllegalStateException(e);
            }
        }
        return null;
    }

    /** Les structures mobiles de Create (ailes, pistons, poulies) dont la machine est dans l'emprise. */
    static List<Entity> structuresMobiles(final ServerLevel level, final BoundingBox emprise)
    {
        final List<Entity> mobiles = new ArrayList<>();
        for (final Entity e : level.getEntities((Entity) null, AABB.of(emprise).inflate(PORTEE_MACHINE), Entity::isAlive))
        {
            if (BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals("create")
                  && champ(e, "controllerPos", null) instanceof BlockPos machine && emprise.isInside(machine))
            {
                mobiles.add(e);
            }
        }
        return mobiles;
    }

    /** Une machine du joueur tourne hors des murs : démontée, elle laisserait ses pièces sur place. Le moulin du Dépôt suit à part. */
    static boolean machineDepasse(final ServerLevel level, final List<IBuilding> ensemble, final BoundingBox emprise)
    {
        final Set<BlockPos> decor = new HashSet<>();
        ensemble.forEach(b -> {
            if (b instanceof BuildingDepotRegional depot)
            {
                decor.addAll(DepotDecor.positions(level, depot));
            }
        });
        final AABB dedans = AABB.of(emprise).inflate(0.01);
        return structuresMobiles(level, emprise).stream().filter(e -> !decor.contains((BlockPos) champ(e, "controllerPos", null)))
                 .map(Entity::getBoundingBox).anyMatch(b -> !dedans.intersect(b).equals(b));
    }

    /** Create n'est pas une dépendance du mod : ses paliers sont démontés par leur méthode publique, si elle existe. */
    private static void demonter(final BlockEntity be)
    {
        for (final String nom : List.of("disassembleForMovement", "disassemble"))
        {
            try
            {
                be.getClass().getMethod(nom).invoke(be);
                return;
            }
            catch (final NoSuchMethodException e)
            {
                // Pas un palier, ou un palier qui ne connaît que l'autre nom
            }
            catch (final ReflectiveOperationException e)
            {
                throw new IllegalStateException("structure mobile impossible à démonter en " + be.getBlockPos().toShortString(), e);
            }
        }
    }

    private static boolean create(final BlockState s)
    {
        return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals("create");
    }

    /**
     * Lit tout ce qui partira, sans rien changer au monde.
     *
     * @throws PlanIntrouvable si le plan manque
     */
    public static CaptureBatiment lire(final ServerLevel level, final List<IBuilding> ensemble, final Transformation t)
    {
        final Masque masque = Masque.lire(level, ensemble);
        final Set<BlockPos> prises = masque.prises();
        final RotationMirror tour = RotationMirror.of(t.rotation(), Mirror.NONE);

        BoundingBox boite = new BoundingBox(t.ancienneAncre());
        for (final BlockPos p : prises)
        {
            boite = union(boite, new BoundingBox(p));
        }
        final BlockPos coin = new BlockPos(boite.minX(), boite.minY(), boite.minZ());
        final Blueprint blocs = photographier(level, coin, boite, t.ancienneAncre());
        blocs.setRotationMirrorRelative(tour, level);
        final BlockPos origine = t.nouvelleAncre().subtract(blocs.getPrimaryBlockOffset());

        final List<Cellule> cellules = new ArrayList<>(prises.size());
        for (final BlockPos de : prises)
        {
            Tranches.souffler();
            final BlockState monde = level.getBlockState(de);
            final BlockPos vers = t.deplacer(de);
            if (monde.is(Blocks.STRUCTURE_VOID) || monde.is(ModTags.BLUEPRINT_BLACKLIST))
            {
                // Structurize les perd
                cellules.add(saisir(level, de, vers, tour, t, masque.huttes));
                continue;
            }
            final BlockPos c = vers.subtract(origine);
            final CompoundTag nbt = blocs.getTileEntities()[c.getY()][c.getZ()][c.getX()];
            cellules.add(new Cellule(de, vers, blocs.getBlockState(c), nbt == null ? null : adapter(nbt.copy(), t, tour, masque.huttes),
              level.getBlockTicks().hasScheduledTick(de, monde.getBlock())));
        }
        cellules.sort(Comparator.comparingInt((Cellule c) -> c.vers().getY()).thenComparing(Cellule::vers));

        final CaptureBatiment capture = new CaptureBatiment(masque, t, boite, cellules, prises, new ArrayList<>(), new LinkedHashMap<>());
        capture.avant.putAll(compter(level, prises, List.of()));
        capture.releverFixes(level);
        capture.fixes.forEach(f -> compter(f.entite(), capture.avant));
        return capture;
    }

    /** Cadres et supports tels qu'ils sont maintenant : un joueur a pu y toucher depuis la lecture. */
    void releverFixes(final ServerLevel level)
    {
        fixes.clear();
        for (final Entity e : Ombre.vrai(level).getEntities((Entity) null, AABB.of(boite).inflate(1.5), CaptureBatiment::fixe))
        {
            if (tient(e, prises))
            {
                final CompoundTag nbt = new CompoundTag();
                if (!e.save(nbt))
                {
                    throw new IllegalStateException("entité impossible à enregistrer : " + e);
                }
                fixes.add(new Fixe(e.getUUID(), e, nbt));
            }
        }
    }

    /** Une case du bâtiment qui a changé depuis la lecture, ou null si elle n'est pas à lui. */
    @Nullable
    Cellule relire(final ServerLevel level, final BlockPos de)
    {
        if (!prises.contains(de))
        {
            return null;
        }
        final RotationMirror tour = RotationMirror.of(t.rotation(), Mirror.NONE);
        final BlockState monde = level.getBlockState(de);
        if (monde.is(Blocks.STRUCTURE_VOID) || monde.is(ModTags.BLUEPRINT_BLACKLIST))
        {
            return saisir(level, de, t.deplacer(de), tour, t, masque.huttes);
        }
        final Blueprint bloc = photographier(level, de, new BoundingBox(de), de);
        bloc.setRotationMirrorRelative(tour, level);
        final CompoundTag nbt = bloc.getTileEntities()[0][0][0];
        return new Cellule(de, t.deplacer(de), bloc.getBlockState(BlockPos.ZERO), nbt == null ? null : adapter(nbt.copy(), t, tour, masque.huttes),
          level.getBlockTicks().hasScheduledTick(de, monde.getBlock()));
    }

    /** La photo de Structurize, sans qu'il change la hutte : il réécrit les coins de l'entité de bloc qu'il photographie. */
    private static Blueprint photographier(final ServerLevel level, final BlockPos coin, final BoundingBox boite, final BlockPos ancre)
    {
        final IBlueprintDataProviderBE hutte = level.getBlockEntity(ancre) instanceof IBlueprintDataProviderBE be ? be : null;
        final Tuple<BlockPos, BlockPos> coins = hutte == null ? null : hutte.getSchematicCorners();
        final CompoundTag vrai = hutte == null ? null : ((BlockEntity) hutte).saveWithFullMetadata(level.registryAccess()).getCompound("blueprintDataProvider");
        final Blueprint blocs;
        try
        {
            blocs = BlueprintUtil.createBlueprint(level, coin, false, (short) boite.getXSpan(), (short) boite.getYSpan(), (short) boite.getZSpan(), null,
              Optional.of(ancre));
        }
        finally
        {
            if (hutte != null)
            {
                hutte.setSchematicCorners(coins.getA(), coins.getB());
            }
        }
        if (hutte != null)
        {
            final BlockPos c = ancre.subtract(coin);
            blocs.getTileEntities()[c.getY()][c.getZ()][c.getX()].put("blueprintDataProvider", vrai);
        }
        return blocs;
    }

    /** Une case hors de la photo de Structurize (sous-sol). */
    static Cellule saisir(final ServerLevel level, final BlockPos de, final BlockPos vers, final RotationMirror tour, final Transformation t,
      final Set<BlockPos> huttes)
    {
        final BlockState monde = level.getBlockState(de);
        final BlockEntity be = level.getBlockEntity(de);
        return new Cellule(de.immutable(), vers, tour.applyToBlockState(monde),
          be == null ? null : adapter(be.saveWithFullMetadata(level.registryAccess()), t, tour, huttes),
          level.getBlockTicks().hasScheduledTick(de, monde.getBlock()));
    }

    /** Ce qu'une entité de bloc écrit en absolu : le bâtiment d'un casier, le sens d'une hutte, les liens de Create. */
    private static CompoundTag adapter(final CompoundTag nbt, final Transformation t, final RotationMirror tour, final Set<BlockPos> huttes)
    {
        final String id = nbt.getString("id");
        if (id.startsWith("minecolonies:") || id.startsWith("interregne:"))
        {
            if (nbt.contains("rotMir", Tag.TAG_BYTE))
            {
                nbt.putByte("rotMir", (byte) RotationMirror.values()[nbt.getByte("rotMir")].add(tour).ordinal());
            }
            if (nbt.contains("pos", Tag.TAG_COMPOUND))
            {
                final BlockPos batiment = BlockPosUtil.read(nbt, "pos");
                if (huttes.contains(batiment))
                {
                    BlockPosUtil.write(nbt, "pos", t.deplacer(batiment));
                }
            }
        }
        else if (id.startsWith("create:"))
        {
            // Le réseau de rotation se refait seul au premier tick ; l'ancien ferait tourner les pièces dans le vide
            List.of("Speed", "Sequence", "Source", "Network").forEach(nbt::remove);
            for (final String cle : List.of("Controller", "LastKnownPos"))
            {
                NbtUtils.readBlockPos(nbt, cle).ifPresent(p -> nbt.put(cle, NbtUtils.writeBlockPos(t.appliquer(p))));
            }
        }
        return nbt;
    }

    /** Cadres, tableaux et supports d'armure : recréés tournés, avec leur identifiant. Le reste se déplace tel quel. */
    static boolean fixe(final Entity e)
    {
        return e instanceof HangingEntity || e instanceof ArmorStand;
    }

    private static boolean tient(final Entity e, final Set<BlockPos> prises)
    {
        final BlockPos pos = e instanceof HangingEntity h ? h.getPos() : e.blockPosition();
        return prises.contains(pos) || prises.contains(e instanceof HangingEntity h ? pos.relative(h.getDirection().getOpposite()) : pos.below());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Retirer, poser

    /** Les cases que le bâtiment quitte. */
    public Set<BlockPos> prises()
    {
        return Set.copyOf(prises);
    }

    /** Les objets relevés avant, un par un. */
    public Map<Objet, Long> objets()
    {
        return Map.copyOf(avant);
    }

    public int entitesFixes()
    {
        return fixes.size();
    }

    /** La hauteur du sol du bâtiment, à l'ancienne place. */
    public int plateau()
    {
        return masque.plateau;
    }

    /**
     * Les cases d'arrivée où il y a autre chose que du terrain ou de la végétation sauvage, sans compter le bâtiment lui-même.
     * Comprend ce qui dépasse de l'emprise (torche sur un mur extérieur). Vide : rien ne sera écrasé.
     */
    public List<BlockPos> occupees(final ServerLevel level)
    {
        final List<BlockPos> occupees = new ArrayList<>();
        for (final Cellule c : cellules)
        {
            final BlockState s = level.getBlockState(c.vers());
            final BlockPos v = c.vers();
            if (!prises.contains(v) && !Terrain.natural(s) && !Terrain.clearable(level, v, s) && !RegleBrosse.rocher(level, v.getX(), v.getY(), v.getZ(), s))
            {
                occupees.add(c.vers());
            }
        }
        return occupees;
    }

    /** Enlève le bâtiment sans rien lâcher. Il reste un trou : {@link SolAncien#rendre} le comble. */
    public void retirer(final ServerLevel level)
    {
        decrocher();
        effacer(level, prises);
    }

    List<net.minecraft.world.level.ChunkPos> chunksDesFixes()
    {
        return fixes.stream().map(f -> f.entite().chunkPosition()).toList();
    }

    void decrocher()
    {
        fixes.forEach(f -> f.entite().discard());
    }

    static void effacer(final ServerLevel level, final Collection<BlockPos> cases)
    {
        final List<BlockPos> duHaut = cases.stream().sorted(Comparator.comparingInt((BlockPos p) -> p.getY()).reversed()).toList();
        sansButin(level, () -> {
            // Toutes les entités de bloc d'abord : une courroie ou un coffre retiré vide ses voisins par terre
            duHaut.forEach(level::removeBlockEntity);
            duHaut.forEach(p -> {
                Tranches.souffler();
                level.removeBlockEntity(p);
                level.setBlock(p, Blocks.AIR.defaultBlockState(), DRAPEAUX);
            });
        });
    }

    /**
     * Pose le bâtiment à sa nouvelle place, sur un sol déjà prêt, puis vérifie chaque bloc, chaque objet et chaque cadre.
     *
     * @throws IllegalStateException s'il manque quelque chose
     */
    public void poser(final ServerLevel level)
    {
        poserBlocs(level);
        final Map<Objet, Long> apres = compter(level, cellules.stream().map(Cellule::vers).toList(), accrocher(level));
        exiger(ecarts(avant, apres));
    }

    private void exiger(final List<String> manques)
    {
        if (!manques.isEmpty())
        {
            throw new IllegalStateException("bâtiment mal reposé en " + t.nouvelleAncre().toShortString() + " : " + manques.size() + " écarts, "
                                              + manques.subList(0, Math.min(8, manques.size())));
        }
    }

    /** Sans les cadres ni les supports, ni le compte des objets. */
    void poserBlocs(final ServerLevel level)
    {
        final Map<Long, BlockState> peaux = new HashMap<>();
        final Transformation retour = t.inverse();
        solDuPlan(level, retour, peaux);
        ecrire(level, cellules);
        exiger(verifier(level, cellules));
        for (final Masque.Pose p : masque.poses)
        {
            InstantBuildHandler.habiller(level, p.plan(), c -> t.deplacer(p.origine().offset(c)), peaux);
        }
    }

    /** Les cases « sol » du plan n'ont pas voyagé : le terrain du lieu les remplit, comme à une pose. */
    private void solDuPlan(final ServerLevel level, final Transformation retour, final Map<Long, BlockState> peaux)
    {
        for (final Masque.Pose pose : masque.poses)
        {
            final Blueprint plan = pose.plan();
            for (int y = 0; y < plan.getSizeY(); y++)
            {
                for (int z = 0; z < plan.getSizeZ(); z++)
                {
                    Tranches.souffler();
                    for (int x = 0; x < plan.getSizeX(); x++)
                    {
                        final BlockPos de = pose.origine().offset(x, y, z);
                        if (prises.contains(de) || !masque.prevu(de).is(ModBlocks.blockSolidSubstitution.get()))
                        {
                            continue;
                        }
                        final BlockPos vers = t.deplacer(de);
                        final BlockState sol = InstantBuildHandler.solPour(level, vers, p -> masque.prevu(retour.deplacer(p)), peaux);
                        if (!level.getBlockState(vers).equals(sol))
                        {
                            level.removeBlockEntity(vers);
                            level.setBlock(vers, sol, DRAPEAUX);
                        }
                    }
                }
            }
        }
    }

    static void ecrire(final ServerLevel level, final List<Cellule> cellules)
    {
        sansButin(level, () -> {
            cellules.forEach(c -> {
                Tranches.souffler();
                ecrire(level, c);
            });
            // Certains blocs regardent leurs voisins en arrivant (rail, redstone) : on remet ce qu'ils ont changé
            for (final Cellule c : cellules)
            {
                if (level.getBlockState(c.vers()) != c.etat())
                {
                    ecrire(level, c);
                }
            }
        });
        for (final Cellule c : cellules)
        {
            if (c.suite())
            {
                level.scheduleTick(c.vers(), c.etat().getBlock(), 2);
            }
        }
    }

    private static void ecrire(final ServerLevel level, final Cellule c)
    {
        level.removeBlockEntity(c.vers());
        level.setBlock(c.vers(), c.etat(), DRAPEAUX);
        if (c.nbt() == null)
        {
            return;
        }
        final BlockEntity be = level.getBlockEntity(c.vers());
        if (be == null)
        {
            throw new IllegalStateException("pas d'entité de bloc pour " + c.etat() + " en " + c.vers().toShortString());
        }
        remplir(be, c, level.registryAccess());
        be.setChanged();
        level.sendBlockUpdated(c.vers(), c.etat(), c.etat(), Block.UPDATE_CLIENTS);
    }

    static void remplir(final BlockEntity be, final Cellule c, final HolderLookup.Provider registres)
    {
        final CompoundTag nbt = c.nbt().copy();
        nbt.putInt("x", c.vers().getX());
        nbt.putInt("y", c.vers().getY());
        nbt.putInt("z", c.vers().getZ());
        be.loadWithComponents(nbt, registres);
    }

    /** Un bloc absent est une perte ; un simple réglage recalculé par le jeu (courant d'un fil) ne l'est pas. */
    static List<String> verifier(final ServerLevel level, final List<Cellule> cellules)
    {
        final List<String> manques = new ArrayList<>();
        for (final Cellule c : cellules)
        {
            Tranches.souffler();
            final BlockState s = level.getBlockState(c.vers());
            if (!s.is(c.etat().getBlock()))
            {
                manques.add(c.vers().toShortString() + " " + c.etat() + " devenu " + s);
            }
            else if (c.nbt() != null && level.getBlockEntity(c.vers()) == null)
            {
                manques.add(c.vers().toShortString() + " " + c.etat() + " sans son entité de bloc");
            }
            else if (s != c.etat())
            {
                InterregneMod.LOGGER.warn("Déplacement : {} posé en {}, attendu {}", s, c.vers().toShortString(), c.etat());
            }
        }
        return manques;
    }

    List<Entity> accrocher(final ServerLevel level)
    {
        final List<Entity> remises = new ArrayList<>();
        for (final Fixe f : fixes)
        {
            final Entity e = EntityType.create(f.nbt(), level).orElseThrow(() -> new IllegalStateException("entité illisible : " + f.nbt()));
            if (e instanceof HangingEntity h)
            {
                final BlockPos vers = t.deplacer(h.getPos());
                h.rotate(t.rotation());
                final float angle = h.getDirection().getAxis() == Direction.Axis.Y ? h.getYRot() : h.getDirection().toYRot();
                h.setPos(vers.getX() + 0.5, vers.getY() + 0.5, vers.getZ() + 0.5);
                h.setYRot(angle);
                h.yRotO = angle;
                if (h instanceof ItemFrame cadre && cadre.getDirection().getAxis() == Direction.Axis.Y)
                {
                    // À plat, c'est l'objet qui tourne ; vu de dessous il tourne dans l'autre sens
                    final int quarts = t.rotation().ordinal() * (cadre.getDirection() == Direction.UP ? 1 : -1);
                    cadre.setRotation(Math.floorMod(cadre.getRotation() + 2 * quarts, 8));
                }
            }
            else
            {
                final Vec3 vers = t.deplacer(e.position());
                final float angle = t.tourner(e.getYRot());
                e.moveTo(vers.x, vers.y, vers.z, angle, e.getXRot());
                e.setYHeadRot(angle);
                e.setYBodyRot(angle);
            }
            if (!level.addFreshEntity(e) || !e.getUUID().equals(f.id()))
            {
                throw new IllegalStateException("entité non remise : " + f.nbt());
            }
            remises.add(e);
        }
        return remises;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Compter

    /** Tout ce que ces blocs et ces entités contiennent, sans rien ouvrir (un coffre de donjon non fouillé reste scellé). */
    public static Map<Objet, Long> compter(final ServerLevel level, final Collection<BlockPos> blocs, final Collection<? extends Entity> entites)
    {
        final Map<Objet, Long> total = new LinkedHashMap<>();
        for (final BlockPos p : blocs)
        {
            compter(level, p, level.getBlockEntity(p), total);
        }
        entites.forEach(e -> compter(e, total));
        return total;
    }

    /** @param be peut ne pas être encore dans le monde */
    static void compter(final ServerLevel level, final BlockPos p, @Nullable final BlockEntity be, final Map<Objet, Long> total)
    {
        if (be instanceof AbstractTileEntityRack casier)
        {
            compter(casier.getInventory(), total);
        }
        else if (be == null || be instanceof RandomizableContainer scelle && scelle.getLootTable() != null)
        {
            return;
        }
        else if (be instanceof Container coffre)
        {
            for (int i = 0; i < coffre.getContainerSize(); i++)
            {
                ajouter(coffre.getItem(i), total);
            }
        }
        else if (be instanceof CampfireBlockEntity feu)
        {
            feu.getItems().forEach(s -> ajouter(s, total));
        }
        else if (be instanceof LecternBlockEntity pupitre)
        {
            ajouter(pupitre.getBook(), total);
        }
        else if (!(be instanceof IBlueprintDataProviderBE))
        {
            final IItemHandler contenu = level.getCapability(Capabilities.ItemHandler.BLOCK, p, be.getBlockState(), be, null);
            if (contenu != null)
            {
                compter(contenu, total);
            }
        }
    }

    private static void compter(final Entity e, final Map<Objet, Long> total)
    {
        if (e instanceof ItemFrame cadre)
        {
            ajouter(cadre.getItem(), total);
        }
        else if (e instanceof ArmorStand support)
        {
            support.getAllSlots().forEach(s -> ajouter(s, total));
        }
        else if (e instanceof ItemEntity objet)
        {
            ajouter(objet.getItem(), total);
        }
    }

    private static void compter(final IItemHandler contenu, final Map<Objet, Long> total)
    {
        for (int i = 0; i < contenu.getSlots(); i++)
        {
            ajouter(contenu.getStackInSlot(i), total);
        }
    }

    private static void ajouter(final ItemStack pile, final Map<Objet, Long> total)
    {
        if (!pile.isEmpty())
        {
            total.merge(new Objet(pile.getItem(), pile.getComponentsPatch()), (long) pile.getCount(), Long::sum);
        }
    }

    /** Une ligne par objet dont le compte a changé. */
    public static List<String> ecarts(final Map<Objet, Long> avant, final Map<Objet, Long> apres)
    {
        final Set<Objet> tous = new HashSet<>(avant.keySet());
        tous.addAll(apres.keySet());
        final List<String> ecarts = new ArrayList<>();
        for (final Objet o : tous)
        {
            final long a = avant.getOrDefault(o, 0L);
            final long b = apres.getOrDefault(o, 0L);
            if (a != b)
            {
                ecarts.add(o.objet() + " : " + a + " avant, " + b + " après");
            }
        }
        return ecarts;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Sans butin

    private static int sansButin;

    /** Pendant cette action, aucun objet ni orbe d'expérience n'apparaît : tout ce qui tomberait est déjà dans la capture. */
    public static void sansButin(final Runnable action)
    {
        sansButin++;
        try
        {
            action.run();
        }
        finally
        {
            sansButin--;
        }
    }

    /** Dans une ombre rien ne tombe, et le calcul y rend la main au jeu : le reste du monde garderait son butin. */
    static void sansButin(final ServerLevel level, final Runnable action)
    {
        if (level instanceof Ombre)
        {
            action.run();
        }
        else
        {
            sansButin(action);
        }
    }

    @SubscribeEvent
    public static void onJoin(final EntityJoinLevelEvent event)
    {
        if (sansButin > 0 && !event.getLevel().isClientSide() && (event.getEntity() instanceof ItemEntity || event.getEntity() instanceof ExperienceOrb))
        {
            event.setCanceled(true);
        }
    }
}
