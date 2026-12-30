package fr.kodistan.interregne.deplacement;

import com.google.common.collect.BiMap;
import com.google.common.collect.ImmutableCollection;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.ICivilianData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildingextensions.IBuildingExtension;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.location.ILocation;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.api.colony.workorders.IWorkOrder;
import com.minecolonies.api.configuration.ServerConfiguration;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.core.MineColonies;
import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.colony.buildingextensions.FarmField;
import com.minecolonies.core.colony.buildings.AbstractBuilding;
import com.minecolonies.core.colony.buildings.AbstractBuildingContainer;
import com.minecolonies.core.colony.buildings.AbstractBuildingGuards;
import com.minecolonies.core.colony.buildings.AbstractBuildingStructureBuilder;
import com.minecolonies.core.colony.buildings.AbstractSchematicProvider;
import com.minecolonies.core.colony.buildings.modules.MinerLevelManagementModule;
import com.minecolonies.core.colony.buildings.modules.QuarryModule;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingFarmer;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingLumberjack;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingMiner;
import com.minecolonies.core.colony.jobs.AbstractJobStructure;
import com.minecolonies.core.colony.managers.RegisteredStructureManager;
import com.minecolonies.core.colony.requestsystem.locations.StaticLocation;
import com.minecolonies.core.colony.workorders.AbstractWorkOrder;
import com.minecolonies.core.colony.workorders.WorkOrderMiner;
import com.minecolonies.core.entity.ai.workers.util.MinerLevel;
import com.minecolonies.core.network.messages.client.colony.ColonyViewRemoveBuildingMessage;
import com.minecolonies.core.util.ChunkDataHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Les positions que MineColonies garde en mémoire suivent le bâtiment.
 *
 * <p>MineColonies identifie une hutte par sa position, qu'il recopie partout : demandes, lits, métiers, autres huttes. Une liste
 * de champs écrite à la main oublierait en silence le prochain module ; on parcourt donc par réflexion tout ce qui est
 * atteignable depuis des racines choisies, sans jamais suivre un lien vers le monde, la colonie, une entité ou un autre bâtiment.
 */
public final class RemappageColonie
{
    /** Ceux-là ne sont pas des positions du monde, ou demandent une règle à eux, appliquée plus bas. */
    private static final Set<String> A_PART = Set.of(
      AbstractBuildingStructureBuilder.class.getName() + ".progressPos",
      BuildingFarmer.class.getName() + ".workingOffset",
      BuildingLumberjack.class.getName() + ".startRestriction",
      BuildingLumberjack.class.getName() + ".endRestriction",
      AbstractSchematicProvider.class.getName() + ".lowerCorner",
      AbstractSchematicProvider.class.getName() + ".higherCorner");

    private static final Map<Class<?>, List<Field>> CHAMPS = new HashMap<>();

    /**
     * Ce qui a bougé.
     *
     * @param huttes   anciennes positions des huttes déplacées
     * @param reprises celles où arrive autre chose du bâtiment, un coffre ou un lit : le bâtiment décalé d'un bloc
     */
    public record Bilan(List<BlockPos> huttes, Set<BlockPos> reprises)
    {
    }

    private RemappageColonie()
    {
    }

    /**
     * Déplace en mémoire toutes les huttes dont le bloc est dans l'emprise (le bâtiment, les tours d'une caserne…), et tout ce qui
     * cite une position de l'emprise. À appeler une fois les blocs à leur nouvelle place.
     */
    public static Bilan appliquer(final Colony colony, final Transformation t)
    {
        final RegisteredStructureManager gestion = (RegisteredStructureManager) colony.getBuildingManager();
        final List<IBuilding> batiments = List.copyOf(gestion.getBuildings().values());
        final Map<BlockPos, IBuilding> deplaces = new LinkedHashMap<>();
        batiments.stream().filter(b -> t.contient(b.getID())).forEach(b -> deplaces.put(b.getID(), b));

        final Map<BlockPos, Set<ChunkPos>> terres = terres(colony, deplaces.keySet());
        annulerGaleries(colony, t, deplaces);
        final Map<AbstractWorkOrder, BlockPos> ordres = ordresDeplaces(colony, t, deplaces);

        final List<IBuildingExtension> champs = gestion.getBuildingExtensions(e -> e instanceof FarmField && t.contient(e.getPosition()));

        final Marcheur marcheur = new Marcheur(t, false);
        final Set<IBuilding> touches = new LinkedHashSet<>(deplaces.values());
        batiments.stream().filter(marcheur::change).forEach(touches::add);
        marcheur.racine(gestion);
        marcheur.racine(colony.getRequestManager().getDataStoreManager());
        final Set<ICivilianData> gens = new HashSet<>();
        colony.getCitizenManager().getCitizens().stream()
          .filter(h -> marcheur.change(h) || touches.contains(h.getHomeBuilding()) || touches.contains(h.getWorkBuilding())).forEach(gens::add);
        colony.getVisitorManager().getCivilianDataMap().values().stream().filter(marcheur::change).forEach(gens::add);
        marcheur.racine(colony.getWorkManager());
        marcheur.racine(colony.getTravelingManager());
        marcheur.racine(colony.getGraveManager());
        marcheur.racine(colony.getRaiderManager());
        marcheur.champ(colony, "wayPoints");
        marcheur.champ(colony, "freePositions");

        batiments.stream().filter(BuildingLumberjack.class::isInstance).filter(b -> deplacerCoupe((BuildingLumberjack) b, marcheur)).forEach(touches::add);
        deplaces.values().forEach(b -> replacer((AbstractBuilding) b, marcheur));
        champs.forEach(champ -> tournerChamp(champ, t));
        recalculerBornes(gestion, colony);
        ordres.forEach((ordre, position) -> deplacerOrdre(ordre, position, marcheur));
        deplaces.values().stream().filter(BuildingMiner.class::isInstance).forEach(b -> refaireNiveaux((BuildingMiner) b, marcheur));
        revendiquer(colony, terres, deplaces);
        batiments.forEach(b -> purger((AbstractBuilding) b));
        final Set<Integer> chantiers = new HashSet<>();
        ordres.keySet().forEach(o -> chantiers.add(o.getID()));
        final List<ICitizenData> aRefaire = colony.getCitizenManager().getCitizens().stream()
          .filter(h -> gens.contains(h) || h.getJob() instanceof AbstractJobStructure<?, ?> m && chantiers.contains(m.getWorkOrderId()) || iaConcernee(h, t)).toList();
        marquer(colony, touches, gens, aRefaire);
        final Set<BlockPos> reprises = new HashSet<>(deplaces.keySet());
        reprises.retainAll(marcheur.arrivees);
        return new Bilan(List.copyOf(deplaces.keySet()), Set.copyOf(reprises));
    }

    /**
     * Le même parcours sans rien changer, étalé sur plusieurs ticks : au premier déplacement après le démarrage, reconnaître les
     * classes de MineColonies coûte à lui seul plus qu'un tick.
     */
    static void parcourirABlanc(final Colony colony, final Transformation t)
    {
        final Marcheur marcheur = new Marcheur(t, true);
        final List<Object> racines = new ArrayList<>(colony.getBuildingManager().getBuildings().values());
        racines.addAll(colony.getCitizenManager().getCitizens());
        racines.addAll(colony.getVisitorManager().getCivilianDataMap().values());
        racines.addAll(List.of(colony.getBuildingManager(), colony.getRequestManager().getDataStoreManager(), colony.getWorkManager(), colony.getTravelingManager(),
          colony.getGraveManager(), colony.getRaiderManager()));
        for (final Object racine : racines)
        {
            Tranches.souffler();
            marcheur.racine(racine);
        }
    }

    /**
     * Relit ce que MineColonies enregistrerait maintenant. Une exception qu'il avale lui ferait rendre l'ancienne version : elle se
     * voit ici.
     *
     * @return ce qui ne va pas ; vide si la colonie est prête à être enregistrée
     */
    public static List<String> controler(final Colony colony, final Transformation t, final Bilan bilan)
    {
        final CompoundTag tag = colony.getColonyTag();
        final List<String> ecarts = new ArrayList<>();
        final Set<BlockPos> enregistrees = new HashSet<>();
        for (final Tag batiment : tag.getCompound("buildingManager").getList("buildings", Tag.TAG_COMPOUND))
        {
            enregistrees.add(position(((CompoundTag) batiment).getCompound("location")));
        }
        final Set<BlockPos> nouvelles = new HashSet<>();
        bilan.huttes().forEach(ancienne -> nouvelles.add(t.deplacer(ancienne)));
        final Set<BlockPos> perimees = new HashSet<>(bilan.huttes());
        perimees.removeAll(nouvelles);
        nouvelles.stream().filter(nouvelle -> !enregistrees.contains(nouvelle))
          .forEach(nouvelle -> ecarts.add("bâtiment absent en " + nouvelle.toShortString()));
        perimees.stream().filter(enregistrees::contains)
          .forEach(ancienne -> ecarts.add("bâtiment encore en " + ancienne.toShortString()));
        // Un coffre arrivé là s'écrit comme la hutte qui y était : plus rien ne les distingue, seule la place des bâtiments compte
        perimees.removeAll(bilan.reprises());
        chercher(tag, "", perimees, ecarts);
        return ecarts;
    }

    /** Chez les joueurs, l'ancienne fiche s'en va ; la nouvelle part au prochain envoi, le bâtiment étant marqué. */
    public static void envoyerVues(final Colony colony, final Collection<BlockPos> anciennes)
    {
        final Set<ServerPlayer> joueurs = new LinkedHashSet<>(colony.getPackageManager().getCloseSubscribers());
        joueurs.addAll(colony.getPackageManager().getImportantColonyPlayers());
        for (final BlockPos ancienne : anciennes)
        {
            if (colony.getBuildingManager().getBuilding(ancienne) == null)
            {
                joueurs.forEach(joueur -> new ColonyViewRemoveBuildingMessage(colony, ancienne).sendToPlayer(joueur));
            }
        }
    }

    /** L'IA d'un habitant d'ailleurs vise-t-elle l'ancienne place ? Les autres gardent leur tâche en cours. */
    private static boolean iaConcernee(final ICitizenData habitant, final Transformation t)
    {
        final Object ia = habitant.getJob() == null ? null : habitant.getJob().getWorkerAI();
        if (ia == null)
        {
            return false;
        }
        for (final Field champ : champs(ia.getClass()))
        {
            try
            {
                final Object valeur = champ.get(ia);
                if (valeur instanceof BlockPos p && t.contient(p)
                      || valeur instanceof IBuilding b && t.empriseArrivee().isInside(b.getPosition())
                      || valeur instanceof Collection<?> c && c.stream().anyMatch(o -> o instanceof BlockPos p && t.contient(p)))
                {
                    return true;
                }
            }
            catch (final IllegalAccessException e)
            {
                throw new IllegalStateException(champ.toString(), e);
            }
        }
        return false;
    }

    private static void replacer(final AbstractBuilding batiment, final Marcheur marcheur)
    {
        final Transformation t = marcheur.t;
        batiment.setRotationMirror(batiment.getRotationMirror().rotate(t.rotation()));
        final BlockPos bas = lire(AbstractSchematicProvider.class, "lowerCorner", batiment);
        final BlockPos haut = lire(AbstractSchematicProvider.class, "higherCorner", batiment);
        if (!bas.equals(BlockPos.ZERO) && !haut.equals(BlockPos.ZERO))
        {
            final BoundingBox boite = t.deplacer(BoundingBox.fromCorners(bas, haut));
            ecrire(AbstractSchematicProvider.class, "lowerCorner", batiment, marcheur.arrivee(new BlockPos(boite.minX(), boite.minY(), boite.minZ())));
            ecrire(AbstractSchematicProvider.class, "higherCorner", batiment, marcheur.arrivee(new BlockPos(boite.maxX(), boite.maxY(), boite.maxZ())));
        }
        // Le plan gardé en mémoire est tourné à l'ancienne ; l'entité de bloc est celle de l'ancienne place. Les deux se retrouvent seuls
        ecrire(AbstractSchematicProvider.class, "blueprintFuture", batiment, null);
        ecrire(AbstractBuildingContainer.class, "tileEntity", batiment, null);
    }

    /** Un chemin déjà calculé ou une place debout déjà choisie visent peut-être l'ancienne place. */
    private static void purger(final AbstractBuilding batiment)
    {
        ecrire(AbstractBuilding.class, "cachedStandingPosition", batiment, null);
        batiment.resetGuardBuildingNear();
        if (batiment instanceof AbstractBuildingGuards)
        {
            ecrire(AbstractBuildingGuards.class, "pathResult", batiment, null);
        }
    }

    /** Une zone de coupe à moitié déplacée deviendrait immense : elle suit entière, ou pas du tout. */
    private static boolean deplacerCoupe(final BuildingLumberjack bucheron, final Marcheur marcheur)
    {
        final Transformation t = marcheur.t;
        final BlockPos debut = bucheron.getStartRestriction();
        final BlockPos fin = bucheron.getEndRestriction();
        if (debut != null && fin != null && t.contient(debut) && t.contient(fin))
        {
            ecrire(BuildingLumberjack.class, "startRestriction", bucheron, marcheur.arrivee(t.deplacer(debut)));
            ecrire(BuildingLumberjack.class, "endRestriction", bucheron, marcheur.arrivee(t.deplacer(fin)));
            return true;
        }
        return false;
    }

    /** Un champ à épouvantail a une largeur par point cardinal : elle tourne avec lui. */
    private static void tournerChamp(final IBuildingExtension champ, final Transformation t)
    {
        final int[] largeurs = lire(FarmField.class, "radii", champ);
        final int[] tournees = largeurs.clone();
        for (final Direction direction : Direction.Plane.HORIZONTAL)
        {
            tournees[t.tourner(direction).get2DDataValue()] = largeurs[direction.get2DDataValue()];
        }
        ecrire(FarmField.class, "radii", champ, tournees);
    }

    private static void recalculerBornes(final RegisteredStructureManager gestion, final Colony colony)
    {
        final int centreX = colony.getCenter().getX() >> 4;
        final int centreZ = colony.getCenter().getZ() >> 4;
        int minX = centreX;
        int maxX = centreX;
        int minZ = centreZ;
        int maxZ = centreZ;
        for (final BlockPos pos : gestion.getBuildings().keySet())
        {
            final int x = pos.getX() >> 4;
            final int z = pos.getZ() >> 4;
            maxX = x >= maxX ? x + 1 : maxX;
            minX = x <= minX ? x - 1 : minX;
            maxZ = z >= maxZ ? z + 1 : maxZ;
            minZ = z <= minZ ? z - 1 : minZ;
        }
        ecrire(RegisteredStructureManager.class, "minChunkX", gestion, minX);
        ecrire(RegisteredStructureManager.class, "maxChunkX", gestion, maxX);
        ecrire(RegisteredStructureManager.class, "minChunkZ", gestion, minZ);
        ecrire(RegisteredStructureManager.class, "maxChunkZ", gestion, maxZ);
    }

    // ---- Ordres de travail et mines

    /** La fosse d'une carrière est creusée par un ouvrier de la mine : son ordre est posé deux blocs sous la carrière. */
    private static boolean estOrdreDeCarriere(final Colony colony, final WorkOrderMiner ordre)
    {
        final IBuilding carriere = colony.getBuildingManager().getBuilding(ordre.getLocation().above(2));
        return carriere != null && !carriere.getModulesByType(QuarryModule.class).isEmpty();
    }

    /** Les galeries en cours sont sous l'ancienne place : elles s'arrêtent, la mine en rouvrira sous la nouvelle. */
    private static void annulerGaleries(final Colony colony, final Transformation t, final Map<BlockPos, IBuilding> deplaces)
    {
        final Set<BlockPos> occupees = new HashSet<>();
        final Map<Integer, BlockPos> annules = new HashMap<>();
        for (final IWorkOrder ordre : List.copyOf(colony.getWorkManager().getWorkOrders().values()))
        {
            if (ordre instanceof WorkOrderMiner mineur && deplaces.containsKey(mineur.getMinerBuilding()))
            {
                if (estOrdreDeCarriere(colony, mineur))
                {
                    occupees.add(mineur.getMinerBuilding());
                }
                else
                {
                    annules.put(mineur.getID(), mineur.getMinerBuilding());
                }
            }
        }
        for (final ICitizenData habitant : colony.getCitizenManager().getCitizens())
        {
            if (habitant.getJob() instanceof AbstractJobStructure<?, ?> metier && annules.containsKey(metier.getWorkOrderId()))
            {
                metier.setWorkOrder(null);
                habitant.setStatusPosition(null);
            }
        }
        annules.forEach((ordre, mine) -> {
            colony.getWorkManager().removeWorkOrder(ordre);
            // L'avancement est commun au mineur et au carrier de la mine : celui d'une fosse en cours ne s'efface pas
            if (!occupees.contains(mine) && deplaces.get(mine) instanceof AbstractBuildingStructureBuilder batiment)
            {
                batiment.setProgressPos(null, null);
                batiment.getFluidsToRemove().clear();
            }
        });
    }

    /** Les ordres qui suivent le bâtiment, avec leur position d'avant : la fosse d'une carrière peut être sous l'emprise. */
    private static Map<AbstractWorkOrder, BlockPos> ordresDeplaces(final Colony colony, final Transformation t, final Map<BlockPos, IBuilding> deplaces)
    {
        final Map<AbstractWorkOrder, BlockPos> ordres = new IdentityHashMap<>();
        for (final IWorkOrder ordre : colony.getWorkManager().getWorkOrders().values())
        {
            final BlockPos position = ordre.getLocation();
            final boolean suit = ordre instanceof WorkOrderMiner mineur && estOrdreDeCarriere(colony, mineur)
              ? deplaces.containsKey(position.above(2))
              : t.contient(position);
            if (suit && ordre instanceof AbstractWorkOrder travail)
            {
                ordres.put(travail, position);
            }
        }
        return ordres;
    }

    private static void deplacerOrdre(final AbstractWorkOrder ordre, final BlockPos position, final Marcheur marcheur)
    {
        final Transformation t = marcheur.t;
        ecrire(AbstractWorkOrder.class, "location", ordre, marcheur.arrivee(t.deplacer(position)));
        ecrire(AbstractWorkOrder.class, "rotationMirror", ordre, ordre.getRotationMirror().rotate(t.rotation()));
        final AABB boite = lire(AbstractWorkOrder.class, "box", ordre);
        if (boite != Constants.EMPTY_AABB)
        {
            final BoundingBox arrivee = t.deplacer(BoundingBox.fromCorners(
              BlockPos.containing(boite.minX, boite.minY, boite.minZ),
              BlockPos.containing(boite.maxX, boite.maxY, boite.maxZ)));
            ecrire(AbstractWorkOrder.class, "box", ordre, new AABB(
              Vec3.atBottomCenterOf(new BlockPos(arrivee.minX(), arrivee.minY(), arrivee.minZ())),
              Vec3.atBottomCenterOf(new BlockPos(arrivee.maxX(), arrivee.maxY(), arrivee.maxZ()))));
        }
        ordre.clearBlueprint();
        ecrire(AbstractWorkOrder.class, "changed", ordre, true);
    }

    /**
     * Les galeries restent sous l'ancienne place : chaque niveau repart à neuf autour du nouveau puits, à la même altitude, qui
     * décide du minerai. Appelé une fois l'échelle et le pilier remappés.
     */
    private static void refaireNiveaux(final BuildingMiner mine, final Marcheur marcheur)
    {
        for (final MinerLevelManagementModule module : mine.getModulesByType(MinerLevelManagementModule.class))
        {
            final List<MinerLevel> niveaux = lire(MinerLevelManagementModule.class, "levels", module);
            final int courant = lire(MinerLevelManagementModule.class, "currentLevel", module);
            niveaux.replaceAll(niveau -> {
                final BlockPos panneau = lire(MinerLevel.class, "levelSign", niveau);
                return new MinerLevel(mine, niveau.getDepth(), panneau == null ? null : marcheur.arrivee(marcheur.t.deplacer(panneau).atY(panneau.getY())));
            });
            module.setCurrentLevel(courant);
        }
    }

    // ---- Terres

    /**
     * Les chunks que chaque hutte revendique aujourd'hui. Lus dans la carte du monde : celle de la colonie ignore un chunk qu'une
     * autre ville a tenu avant elle, et l'ancienne place y resterait revendiquée.
     */
    private static Map<BlockPos, Set<ChunkPos>> terres(final Colony colony, final Set<BlockPos> huttes)
    {
        final Map<BlockPos, Set<ChunkPos>> terres = new HashMap<>();
        IColonyManager.getInstance().getClaimData(colony.getDimension()).forEach((chunk, terre) ->
          terre.getAllClaimingBuildings().getOrDefault(colony.getID(), Set.of()).forEach(hutte -> {
            if (huttes.contains(hutte))
            {
                terres.computeIfAbsent(hutte, h -> new HashSet<>()).add(chunk);
            }
        }));
        return terres;
    }

    /**
     * Mêmes règles que MineColonies, sans son message « la ville s'agrandit ». Les nouvelles terres d'abord : un chunk commun aux
     * deux places ne passe pas un instant à un voisin.
     */
    private static void revendiquer(final Colony colony, final Map<BlockPos, Set<ChunkPos>> avant, final Map<BlockPos, IBuilding> deplaces)
    {
        final ServerLevel level = colony.getWorld();
        final Map<BlockPos, Set<ChunkPos>> apres = new HashMap<>();
        for (final BlockPos ancienne : avant.keySet())
        {
            final IBuilding batiment = deplaces.get(ancienne);
            apres.put(batiment.getID(), terresVoulues(colony, batiment));
        }
        apres.forEach((hutte, chunks) -> chunks.forEach(chunk ->
          ChunkDataHelper.tryClaimBuilding(level, chunk.getWorldPosition(), true, colony, hutte)));
        avant.forEach((hutte, chunks) -> chunks.stream()
          .filter(chunk -> !apres.getOrDefault(hutte, Set.of()).contains(chunk))
          .forEach(chunk -> ChunkDataHelper.tryClaimBuilding(level, chunk.getWorldPosition(), false, colony, hutte)));
    }

    private static Set<ChunkPos> terresVoulues(final Colony colony, final IBuilding batiment)
    {
        final ChunkPos centre = new ChunkPos(batiment.getID());
        final Set<ChunkPos> chunks = new LinkedHashSet<>();
        ChunkPos.rangeClosed(centre, batiment.getClaimRadius(batiment.getBuildingLevel())).forEach(chunks::add);
        ChunkPos.rangeClosed(new ChunkPos(batiment.getCorners().getA()), new ChunkPos(batiment.getCorners().getB())).forEach(chunks::add);
        final double portee = ((ServerConfiguration) MineColonies.getConfig().getServer()).maxColonySize.get() * 16.0;
        final BlockPos ville = colony.getCenter().atY(0);
        chunks.removeIf(chunk -> portee != 0 && chunk.getWorldPosition().distSqr(ville) > portee * portee);
        return chunks;
    }

    // ---- Marquage et contrôle

    /**
     * {@code getColonyTag} rend une version gardée en mémoire tant que rien n'est marqué.
     *
     * <p>{@code resetAI} ne remet que l'état : le mineur garderait sa galerie, le garde son poste, le carrier son plan. Une IA
     * neuve, comme au chargement de l'habitant, relit tout ; ce qui doit durer est dans le métier et le bâtiment.
     */
    /** Une fiche marquée repart chez tous les joueurs proches : seulement celles qui changent. */
    private static void marquer(final Colony colony, final Set<IBuilding> batiments, final Set<ICivilianData> gens, final List<ICitizenData> aRefaire)
    {
        batiments.forEach(IBuilding::markDirty);
        colony.getBuildingManager().markBuildingsDirty();
        ((RegisteredStructureManager) colony.getBuildingManager()).markBuildingExtensionsDirty();
        aRefaire.forEach(habitant -> {
            if (habitant.getJob() != null)
            {
                habitant.getJob().resetAI();
                if (habitant.getEntity().isPresent())
                {
                    habitant.getJob().createAI();
                }
            }
        });
        gens.forEach(quelquun -> quelquun.markDirty(0));
        colony.getCitizenManager().markDirty();
        colony.getVisitorManager().markDirty();
        colony.getWorkManager().setDirty(true);
        colony.getRequestManager().markDirty();
        colony.markDirty();
    }

    /** Le journal d'événements est de l'histoire, il garde ses positions ; un habitant peut passer à l'ancienne place. */
    private static void chercher(final Tag tag, final String chemin, final Set<BlockPos> perimees, final List<String> ecarts)
    {
        if (chemin.startsWith("/event_desc_manager") || chemin.startsWith("/citizenManager") && chemin.endsWith("/pos")
          || chemin.endsWith("/newProgressPos") || chemin.endsWith("/workingoffset"))
        {
            return;
        }
        final BlockPos trouvee = position(tag);
        if (trouvee != null && perimees.contains(trouvee))
        {
            ecarts.add("ancienne position en " + chemin);
        }
        if (tag instanceof CompoundTag compose)
        {
            compose.getAllKeys().forEach(cle -> chercher(compose.get(cle), chemin + "/" + cle, perimees, ecarts));
        }
        else if (tag instanceof ListTag liste)
        {
            liste.forEach(element -> chercher(element, chemin, perimees, ecarts));
        }
    }

    /** MineColonies écrit une position de trois façons : trois nombres nommés, un tableau, un entier long. */
    private static BlockPos position(final Tag tag)
    {
        if (tag instanceof CompoundTag c && c.size() == 3 && c.contains("x", Tag.TAG_INT) && c.contains("y", Tag.TAG_INT) && c.contains("z", Tag.TAG_INT))
        {
            return new BlockPos(c.getInt("x"), c.getInt("y"), c.getInt("z"));
        }
        if (tag instanceof IntArrayTag tableau && tableau.size() == 3)
        {
            return new BlockPos(tableau.get(0).getAsInt(), tableau.get(1).getAsInt(), tableau.get(2).getAsInt());
        }
        return tag instanceof LongTag nombre ? BlockPos.of(nombre.getAsLong()) : null;
    }

    // ---- Réflexion

    @SuppressWarnings("unchecked")
    private static <T> T lire(final Class<?> classe, final String nom, final Object objet)
    {
        try
        {
            return (T) champ(classe, nom).get(objet);
        }
        catch (final IllegalAccessException e)
        {
            throw new IllegalStateException(classe.getSimpleName() + "." + nom, e);
        }
    }

    private static void ecrire(final Class<?> classe, final String nom, final Object objet, final Object valeur)
    {
        try
        {
            champ(classe, nom).set(objet, valeur);
        }
        catch (final IllegalAccessException e)
        {
            throw new IllegalStateException(classe.getSimpleName() + "." + nom, e);
        }
    }

    private static Field champ(final Class<?> classe, final String nom)
    {
        try
        {
            final Field champ = classe.getDeclaredField(nom);
            champ.setAccessible(true);
            return champ;
        }
        catch (final NoSuchFieldException e)
        {
            throw new IllegalStateException("MineColonies a changé : " + classe.getSimpleName() + "." + nom, e);
        }
    }

    private static List<Field> champs(final Class<?> classe)
    {
        return CHAMPS.computeIfAbsent(classe, c -> {
            final List<Field> champs = new ArrayList<>();
            for (Class<?> parent = c; estMienne(parent); parent = parent.getSuperclass())
            {
                for (final Field champ : parent.getDeclaredFields())
                {
                    if (!Modifier.isStatic(champ.getModifiers()) && !champ.getType().isPrimitive()
                      && !A_PART.contains(parent.getName() + "." + champ.getName()))
                    {
                        champ.setAccessible(true);
                        champs.add(champ);
                    }
                }
            }
            return champs;
        });
    }

    private static boolean estMienne(final Class<?> classe)
    {
        return classe != null && (classe.getName().startsWith("com.minecolonies.") || classe.getName().startsWith("fr.kodistan.interregne."));
    }

    /** Un seul passage par objet et par collection : une position déjà déplacée peut retomber dans l'emprise de départ. */
    private static final class Marcheur
    {
        private final Transformation t;
        private final Set<Object> vus = Collections.newSetFromMap(new IdentityHashMap<>());
        private final Set<BlockPos> arrivees = new HashSet<>();
        private int changements;

        private final boolean aBlanc;

        private Marcheur(final Transformation t, final boolean aBlanc)
        {
            this.t = t;
            this.aBlanc = aBlanc;
        }

        /** Note où arrive une position suivie. */
        private BlockPos arrivee(final BlockPos pos)
        {
            arrivees.add(pos);
            changements++;
            return pos;
        }

        /** Suit cet objet. @return vrai s'il citait une position qui a bougé */
        private boolean change(final Object objet)
        {
            final int avant = changements;
            racine(objet);
            return changements != avant;
        }

        private void racine(final Object objet)
        {
            if (vus.add(objet))
            {
                champs(objet.getClass()).forEach(champ -> champ(objet, champ));
            }
        }

        private void champ(final Object objet, final String nom)
        {
            champ(objet, RemappageColonie.champ(objet.getClass(), nom));
        }

        private void champ(final Object objet, final Field champ)
        {
            try
            {
                final Object avant = champ.get(objet);
                final Object apres = valeur(avant);
                if (apres != avant)
                {
                    champ.set(objet, apres);
                }
            }
            catch (final IllegalAccessException e)
            {
                throw new IllegalStateException(champ.toString(), e);
            }
        }

        /** Ce qui doit remplacer cette valeur : elle-même si rien ne bouge ou si elle a été changée sur place. */
        private Object valeur(final Object avant)
        {
            if (avant instanceof BlockPos pos)
            {
                // Chez MineColonies, zéro veut dire « aucune »
                return aBlanc || pos.equals(BlockPos.ZERO) || !t.contient(pos) ? pos : arrivee(t.deplacer(pos));
            }
            if (avant instanceof StaticLocation lieu)
            {
                final Object pos = valeur(lieu.getInDimensionLocation());
                return pos == lieu.getInDimensionLocation() ? lieu : new StaticLocation((BlockPos) pos, lieu.getDimension());
            }
            if (avant instanceof IBuildingExtension.ExtensionId id)
            {
                final Object pos = valeur(id.pos());
                return pos == id.pos() ? id : new IBuildingExtension.ExtensionId((BlockPos) pos, id.entry());
            }
            if (avant instanceof com.minecolonies.api.util.Tuple<?, ?> couple)
            {
                final Object a = valeur(couple.getA());
                final Object b = second(couple.getA(), a, couple.getB());
                return a == couple.getA() && b == couple.getB() ? couple : new com.minecolonies.api.util.Tuple<>(a, b);
            }
            if (avant instanceof net.minecraft.util.Tuple<?, ?> couple)
            {
                final Object a = valeur(couple.getA());
                final Object b = second(couple.getA(), a, couple.getB());
                return a == couple.getA() && b == couple.getB() ? couple : new net.minecraft.util.Tuple<>(a, b);
            }
            if (avant instanceof Map<?, ?> table)
            {
                return vus.add(table) ? table(table) : table;
            }
            if (avant instanceof Collection<?> collection)
            {
                return vus.add(collection) ? collection(collection) : collection;
            }
            if (avant instanceof Object[] tableau)
            {
                if (vus.add(tableau))
                {
                    for (int i = 0; i < tableau.length; i++)
                    {
                        final Object apres = valeur(tableau[i]);
                        if (apres != tableau[i])
                        {
                            tableau[i] = apres;
                        }
                    }
                }
                return tableau;
            }
            if (aSuivre(avant))
            {
                racine(avant);
            }
            return avant;
        }

        /** Une tombe est rangée avec le côté où elle regarde. */
        private Object second(final Object premier, final Object premierApres, final Object second)
        {
            return second instanceof Direction direction && premier instanceof BlockPos && premier != premierApres ? t.tourner(direction) : valeur(second);
        }

        private static boolean aSuivre(final Object objet)
        {
            if (objet == null || !estMienne(objet.getClass()) || objet.getClass().isHidden() || objet.getClass().isRecord() || objet instanceof Enum<?>)
            {
                return false;
            }
            // Le reste de core.entity est l'IA, recréée par marquer, et les galeries de mine, refaites à part
            return !(objet instanceof IBuilding || objet instanceof ICivilianData || objet instanceof IColony || objet instanceof IColonyView
              || objet instanceof IRequestManager || objet instanceof Level || objet instanceof Entity || objet instanceof BlockEntity)
              && !objet.getClass().getName().startsWith("com.minecolonies.core.entity.")
              && !objet.getClass().getName().contains(".registry.");
        }

        @SuppressWarnings("unchecked")
        private Object table(final Map<?, ?> table)
        {
            final Map<Object, Object> apres = new LinkedHashMap<>();
            final List<Map.Entry<Object, Object>> entrees = new ArrayList<>();
            boolean change = false;
            for (final Map.Entry<?, ?> entree : table.entrySet())
            {
                final Object cleAvant = entree.getKey();
                final Object valeurAvant = entree.getValue();
                final Object cle = valeur(cleAvant);
                final Object valeur = valeur(valeurAvant);
                // Object2IntMap rend un Integer neuf à chaque lecture : seules les vraies positions comptent
                change |= cle != cleAvant || valeur != valeurAvant || seRange(table, cle);
                entrees.add(new java.util.AbstractMap.SimpleEntry<>(cle, valeur));
            }
            if (!change || aBlanc)
            {
                return table;
            }
            if (table instanceof ImmutableMap)
            {
                final ImmutableMap.Builder<Object, Object> copie = ImmutableMap.builder();
                entrees.forEach(entree -> copie.put(entree.getKey(), entree.getValue()));
                return copie.build();
            }
            entrees.forEach(entree -> apres.put(entree.getKey(), entree.getValue()));
            try
            {
                table.clear();
                ((Map<Object, Object>) table).putAll(apres);
                return table;
            }
            catch (final UnsupportedOperationException e)
            {
                return apres;
            }
        }

        @SuppressWarnings("unchecked")
        private Object collection(final Collection<?> collection)
        {
            final List<Object> apres = new ArrayList<>(collection.size());
            boolean change = false;
            for (final Object avant : collection)
            {
                final Object nouveau = valeur(avant);
                change |= nouveau != avant || seRange(collection, nouveau);
                apres.add(nouveau);
            }
            if (!change || aBlanc)
            {
                return collection;
            }
            if (collection instanceof ImmutableCollection)
            {
                return collection instanceof ImmutableSet ? ImmutableSet.copyOf(apres) : ImmutableList.copyOf(apres);
            }
            try
            {
                collection.clear();
                ((Collection<Object>) collection).addAll(apres);
                return collection;
            }
            catch (final UnsupportedOperationException e)
            {
                return collection instanceof Set ? new LinkedHashSet<>(apres) : apres;
            }
        }

        /** Rangé par un code qui dépend de sa position : à ranger de nouveau, sinon on ne le retrouve plus. */
        private static boolean seRange(final Object conteneur, final Object cle)
        {
            return !(conteneur instanceof List) && !(conteneur instanceof BiMap)
              && (cle instanceof IBuilding || cle instanceof IBuildingExtension || cle instanceof ILocation);
        }
    }
}
