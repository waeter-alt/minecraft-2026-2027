package fr.kodistan.interregne.deplacement;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.workerbuildings.ITownHall;
import com.minecolonies.api.colony.managers.interfaces.IRegisteredStructureManager;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.colony.workorders.IServerWorkOrder;
import com.minecolonies.core.blocks.decorative.BlockConstructionTape;
import com.minecolonies.core.colony.workorders.WorkOrderMiner;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.colony.InstantBuilder;
import fr.kodistan.interregne.colony.PlacementOverlap;
import fr.kodistan.interregne.garrison.Caserne;
import fr.kodistan.interregne.region.MarketSites;
import fr.kodistan.interregne.routes.PosteCommercialBlock;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.routes.plan.RoutePlan;
import fr.kodistan.interregne.terrain.SolAuto;
import fr.kodistan.interregne.walls.Terrain;
import fr.kodistan.interregne.walls.WallFootprint;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.walls.WallTrace;
import fr.kodistan.interregne.war.WarAssaults;
import fr.kodistan.interregne.terrain.RegleBrosse;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Ce qui empêche de déplacer un bâtiment (conception, § 5), une méthode par famille de refus. Le serveur décide : appelé à
 * l'ouverture ({@link #refusDepart}), au contrôle et à l'exécution ({@link #examiner}). Rien n'est modifié ici.
 */
public final class DeplacementRegles
{
    /** Un accotement de route va jusque-là de sa ligne ; au-delà ce ne sont que des arbres coupés. */
    private static final int ACCOTEMENT_D2 = 42;
    /** Un chemin tracé à la main fait trois blocs de large. */
    private static final int LARGEUR_CHEMIN = 3;
    /** Un chantier dont le plan n'est pas encore lu gêne jusque-là de son ancre. */
    private static final int PORTEE_CHANTIER = 32;

    /**
     * Ce que le relevé des blocs a trouvé.
     *
     * @param interieur les blocs du joueur dans le bâtiment : ils suivront, il faut l'en avertir
     * @param occupees  les cases d'arrivée où un bloc serait détruit ; null si le relevé n'est pas fait : toute l'emprise est alors
     *                  regardée
     * @param sousSol   pourquoi le puits ou la fosse ne peut pas suivre, null si rien ne gêne
     * @param partent   les blocs qui s'en vont avec le bâtiment : à l'arrivée ils ne gênent pas
     */
    public record Releve(List<BlockPos> interieur, @Nullable List<BlockPos> occupees, @Nullable Component sousSol, Predicate<BlockPos> partent)
    {
        /** Rien de relevé : toute l'emprise de départ est supposée partir. */
        public static Releve vide(final Transformation transformation)
        {
            return new Releve(List.of(), null, null, transformation::contient);
        }
    }

    public enum Issue
    {
        ACCORD, REFUS,
        /** Des blocs du joueur suivront et il n'en a pas été averti. */
        AVERTISSEMENT,
        /** Même place, même sens : rien à faire. */
        SUR_PLACE
    }

    /**
     * @param raison  vide sauf pour un refus
     * @param genants les blocs qui causent ce refus, s'il en vient
     */
    public record Verdict(Issue issue, Component raison, List<BlockPos> genants)
    {
        Verdict(final Issue issue, final Component raison)
        {
            this(issue, raison, List.of());
        }

        private static Verdict de(final Issue issue)
        {
            return new Verdict(issue, Component.empty());
        }
    }

    private DeplacementRegles()
    {
    }

    /**
     * @param joueur  null pour une vérification sans joueur (droits non regardés)
     * @param famille le bâtiment puis ses annexes ({@link CaptureBatiment#ensemble})
     * @param averti  le joueur a vu l'avertissement sur ses blocs
     */
    public static Verdict examiner(final ServerLevel level, @Nullable final ServerPlayer joueur, final IColony ville, final List<IBuilding> famille,
      final Transformation transformation, final Releve releve, final boolean averti)
    {
        Component refus = refusDepart(level, joueur, ville, famille);
        if (refus != null)
        {
            return new Verdict(Issue.REFUS, refus);
        }
        if (transformation.rotation() == Rotation.NONE && transformation.ancienneAncre().equals(transformation.nouvelleAncre()))
        {
            return Verdict.de(Issue.SUR_PLACE);
        }
        final Arrivee arrivee = Arrivee.de(level, famille, transformation);
        final TerresFutures terres = TerresFutures.de(level, ville, famille, transformation);
        refus = horsDeLaVille(level, ville, famille, arrivee, terres);
        refus = refus != null ? refus : surUnBatiment(level, ville, famille, arrivee);
        refus = refus != null ? refus : surUneMuraille(level, ville, arrivee);
        refus = refus != null ? refus : surUneRoute(level, arrivee, transformation);
        refus = refus != null ? refus : surUnChemin(level, arrivee, releve);
        if (refus == null)
        {
            final List<BlockPos> genants = surDesBlocs(level, arrivee, releve);
            if (!genants.isEmpty())
            {
                return new Verdict(Issue.REFUS, Component.literal("Des blocs posés ici seraient détruits."), genants);
            }
        }
        refus = refus != null ? refus : terres.routeGenee() ? Component.literal("Ta ville s'étendrait sur une route.") : null;
        refus = refus != null ? refus : perte(terres, famille, transformation);
        refus = refus != null ? refus : releve.sousSol();
        refus = refus != null ? refus : sol(level, ville, famille, transformation);
        if (refus != null)
        {
            return new Verdict(Issue.REFUS, refus);
        }
        return Verdict.de(!averti && !releve.interieur().isEmpty() ? Issue.AVERTISSEMENT : Issue.ACCORD);
    }

    // --- Le bâtiment là où il est ---

    /** Pourquoi ce bâtiment ne peut aller nulle part, ou null. */
    @Nullable
    public static Component refusDepart(final ServerLevel level, @Nullable final ServerPlayer joueur, final IColony ville, final List<IBuilding> famille)
    {
        if (famille.stream().anyMatch(ITownHall.class::isInstance))
        {
            return Component.literal("L'hôtel de ville ne se déplace pas.");
        }
        if (WarAssaults.hasAssault(ville))
        {
            return Component.literal("Impossible de déplacer pendant une bataille.");
        }
        if (joueur != null && !ville.getPermissions().hasPermission(joueur, Action.MANAGE_HUTS))
        {
            return Component.literal("Tu n'as pas le droit de déplacer ce bâtiment.");
        }
        for (final IBuilding batiment : famille)
        {
            if (enChantier(level, ville, batiment))
            {
                return Component.literal("Ce bâtiment est en chantier.");
            }
        }
        // Le bâtiment lui-même : une annexe au niveau 0 suit son plan parent
        if (jamaisConstruit(famille.getFirst()))
        {
            return Component.literal("Ce bâtiment n'est pas encore construit.");
        }
        if (famille.stream().anyMatch(batiment -> WarAssaults.isRuined(level, batiment.getPosition())))
        {
            return Component.literal("Répare d'abord ce bâtiment.");
        }
        for (final IBuilding batiment : famille)
        {
            final BoundingBox emprise = TerresFutures.emprise(batiment);
            if (routeDans(level, emprise))
            {
                return Component.literal("Une route traverse ce bâtiment.");
            }
            if (posteDans(level, emprise))
            {
                return Component.literal("Un poste commercial est dans ce bâtiment.");
            }
        }
        return null;
    }

    /** Une hutte d'un seul bloc (boîte postale, réserve) a pour niveau maximum 0 : elle est toujours construite. */
    static boolean jamaisConstruit(final IBuilding batiment)
    {
        return batiment.getMaxBuildingLevel() > 0 && batiment.getBuildingLevel() == 0;
    }

    private static boolean enChantier(final ServerLevel level, final IColony ville, final IBuilding batiment)
    {
        return ConstructionManager.siteLevel(batiment) != null || InstantBuilder.busy(level, batiment.getPosition())
                 || ville.getWorkManager().getWorkOrders().values().stream().anyMatch(ordre -> chantier(ordre) && ordre.getLocation().equals(batiment.getPosition()));
    }

    /** Une galerie ou une carrière au travail n'est pas un chantier : sinon une carrière occupée serait toujours refusée. */
    private static boolean chantier(final IServerWorkOrder ordre)
    {
        return !(ordre instanceof WorkOrderMiner);
    }

    private static boolean routeDans(final ServerLevel level, final BoundingBox emprise)
    {
        final RouteRegistry routes = RouteRegistry.get(level.getServer());
        for (int x = emprise.minX(); x <= emprise.maxX(); x++)
        {
            for (int z = emprise.minZ(); z <= emprise.maxZ(); z++)
            {
                if (routes.inBand(x, z) || routes.onRoad(WallRegistry.cell(x, z)))
                {
                    return true;
                }
            }
        }
        return blocDeRoute(level, routes, emprise);
    }

    private static boolean blocDeRoute(final ServerLevel level, final RouteRegistry routes, final BoundingBox boite)
    {
        return BlockPos.betweenClosedStream(boite).anyMatch(pos -> routes.roadBlock(pos, level.getBlockState(pos)));
    }

    /** Un poste ou un marché se désigne par sa position dans d'autres registres, qui ne suivraient pas. */
    private static boolean posteDans(final ServerLevel level, final BoundingBox emprise)
    {
        return MarketSites.get(level.getServer()).all().stream().anyMatch(emprise::isInside)
                 || BlockPos.betweenClosedStream(emprise).anyMatch(pos -> level.getBlockState(pos).getBlock() instanceof PosteCommercialBlock);
    }

    // --- Là où il irait ---

    /**
     * @param emprise l'emprise au niveau actuel
     * @param max     la même, étendue à ce que le niveau maximum couvrira
     */
    private record Arrivee(BoundingBox emprise, BoundingBox max)
    {
        static Arrivee de(final ServerLevel level, final List<IBuilding> famille, final Transformation transformation)
        {
            BoundingBox emprise = transformation.empriseArrivee();
            BoundingBox max = emprise;
            for (final IBuilding batiment : famille)
            {
                final BoundingBox actuelle = transformation.deplacer(TerresFutures.emprise(batiment));
                emprise = union(emprise, actuelle);
                max = union(max, actuelle);
                if (batiment.getBuildingLevel() < batiment.getMaxBuildingLevel() && batiment.getStructurePack() != null && batiment.getBlueprintPath() != null)
                {
                    max = union(max, PlacementOverlap.maxLevelBox(level, actuelle, batiment.getStructurePack(), batiment.getBlueprintPath(),
                      transformation.deplacer(batiment.getPosition()), sens(batiment, transformation), (pack, chemin) -> PlansLus.lire(level, pack, chemin, sens(batiment, transformation))));
                }
            }
            return new Arrivee(emprise, max);
        }

        private static BoundingBox union(final BoundingBox a, final BoundingBox b)
        {
            return BoundingBox.encapsulatingBoxes(List.of(a, b)).orElseThrow();
        }
    }

    private static RotationMirror sens(final IBuilding batiment, final Transformation transformation)
    {
        return batiment.getRotationMirror().rotate(transformation.rotation());
    }

    @Nullable
    private static Component horsDeLaVille(final ServerLevel level, final IColony ville, final List<IBuilding> famille, final Arrivee arrivee, final TerresFutures terres)
    {
        final BoundingBox b = arrivee.emprise();
        boolean dedans = terres.tient(b);
        for (int cx = b.minX() >> 4; cx <= b.maxX() >> 4 && dedans; cx++)
        {
            for (int cz = b.minZ() >> 4; cz <= b.maxZ() >> 4 && dedans; cz++)
            {
                dedans = terres.avant().de(cx << 4, cz << 4) == ville.getID();
            }
        }
        if (dedans)
        {
            return null;
        }
        return Component.literal(Caserne.is(famille.getFirst()) ? "La caserne et ses quatre tours doivent tenir entièrement dans ta ville : rapproche-la du centre."
                                   : "Hors de ta ville.");
    }

    @Nullable
    private static Component surUnBatiment(final ServerLevel level, final IColony ville, final List<IBuilding> famille, final Arrivee arrivee)
    {
        for (final IBuilding autre : ville.getBuildingManager().getBuildings().values())
        {
            if (!famille.contains(autre) && PlacementOverlap.memesColonnes(arrivee.max(), PlacementOverlap.existingBox(level, autre, arrivee.max())))
            {
                return touche(Component.translatable(autre.getBuildingDisplayName()));
            }
        }
        final boolean chantier = ville.getWorkManager().getWorkOrders().values().stream()
                                   .anyMatch(ordre -> chantier(ordre) && dansLesColonnes(arrivee.max(), ordre.getLocation()));
        if (chantier)
        {
            return touche(Component.literal("un chantier"));
        }
        return chantierPres(level, ville, arrivee.max()) ? Component.literal("Un chantier est en cours tout près : attends qu'il soit fini.") : null;
    }

    /**
     * Une décoration qui se bâtit n'est ni un bâtiment ni un ordre de travail : {@link InstantBuilder} garde l'ordre pour lui.
     * Tant que son plan n'est pas lu on n'en connaît que l'ancre : un refus de trop, quelques instants, vaut mieux qu'un coffre écrasé.
     */
    private static boolean chantierPres(final ServerLevel level, final IColony ville, final BoundingBox boite)
    {
        // Ceux-là se jugent sur leur emprise, connue
        final Set<BlockPos> connus = new HashSet<>(ville.getBuildingManager().getBuildings().keySet());
        ConstructionManager.sitesOf(ville).forEach(site -> connus.add(site.anchor()));
        return ConstructionManager.siteSur(boite, PORTEE_CHANTIER, connus::contains)
                 || InstantBuilder.enPreparation(level, boite.inflatedBy(PORTEE_CHANTIER), connus::contains);
    }

    private static boolean dansLesColonnes(final BoundingBox boite, final BlockPos pos)
    {
        return boite.intersects(pos.getX(), pos.getZ(), pos.getX(), pos.getZ());
    }

    /** La phrase de {@link PlacementOverlap#refusal}. */
    private static MutableComponent touche(final Component quoi)
    {
        return Component.literal("Impossible de construire ici : l'emprise touche ").append(quoi).append(".");
    }

    @Nullable
    private static Component surUneMuraille(final ServerLevel level, final IColony ville, final Arrivee arrivee)
    {
        final BoundingBox b = arrivee.max();
        final WallRegistry murs = WallRegistry.get(level.getServer());
        final WallRegistry.Wall mur = murs.of(ville);
        boolean touche = mur != null && WallTrace.touche(mur.points(), mur.closed(), b.minX(), b.minZ(), b.maxX(), b.maxZ());
        final WallFootprint emprise = murs.emprise(level);
        for (int x = b.minX(); x <= b.maxX() && !touche; x++)
        {
            for (int z = b.minZ(); z <= b.maxZ() && !touche; z++)
            {
                touche = emprise.mur(x, z);
            }
        }
        return touche ? touche(Component.literal("ta muraille")) : null;
    }

    @Nullable
    private static Component surUneRoute(final ServerLevel level, final Arrivee arrivee, final Transformation transformation)
    {
        final RouteRegistry routes = RouteRegistry.get(level.getServer());
        return routeDans(level, arrivee.max()) || accotementDans(routes, arrivee.max()) || blocDeRoute(level, routes, transformation.empriseArrivee())
                 ? Component.literal("Une route passe ici.") : null;
    }

    private static boolean accotementDans(final RouteRegistry routes, final BoundingBox boite)
    {
        final int portee = (int) Math.sqrt(ACCOTEMENT_D2);
        for (int route = 0; route < routes.roadCount(); route++)
        {
            if (!routes.standing(route))
            {
                continue;
            }
            final int[][] cellules = routes.cells(route);
            boolean pres = false;
            for (int i = 0; i < cellules[0].length && !pres; i++)
            {
                pres = boite.intersects(cellules[0][i] - portee, cellules[1][i] - portee, cellules[0][i] + portee, cellules[1][i] + portee);
            }
            // Le plan ne se relit que pour une route voisine : il est long à refaire
            final RoutePlan plan = pres ? routes.plan(route) : null;
            for (int x = boite.minX(); plan != null && x <= boite.maxX(); x++)
            {
                for (int z = boite.minZ(); z <= boite.maxZ(); z++)
                {
                    final int cellule = plan.footprint.owner(x, z);
                    if (cellule >= 0 && plan.mode[cellule] != RoutePlan.TUNNEL && plan.footprint.distanceSq(x, z) <= ACCOTEMENT_D2)
                    {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Un chemin tracé à la main n'est noté nulle part : on le reconnaît à son sol. */
    @Nullable
    private static Component surUnChemin(final ServerLevel level, final Arrivee arrivee, final Releve releve)
    {
        final BoundingBox b = arrivee.max();
        final Map<Long, BlockState> sols = new HashMap<>();
        for (int x = b.minX(); x <= b.maxX(); x++)
        {
            for (int z = b.minZ(); z <= b.maxZ(); z++)
            {
                final BlockState sol = sol(level, sols, x, z);
                final boolean chemin = sol.is(Blocks.DIRT_PATH) || sol.is(Blocks.GRAVEL) && gravierEtroit(level, sols, x, z);
                if (chemin && !releve.partent().test(new BlockPos(x, Terrain.probe(level, x, z).ground(), z)))
                {
                    return Component.literal("Un chemin passe ici.");
                }
            }
        }
        return null;
    }

    /**
     * Sur la pierre, un chemin est en gravier, comme le gravier naturel. Une bande de la largeur d'un chemin entre deux autres sols
     * compte pour un chemin : un refus de trop vaut mieux qu'un chemin coupé.
     */
    private static boolean gravierEtroit(final ServerLevel level, final Map<Long, BlockState> sols, final int x, final int z)
    {
        return largeur(level, sols, x, z, 1, 0) <= LARGEUR_CHEMIN || largeur(level, sols, x, z, 0, 1) <= LARGEUR_CHEMIN;
    }

    private static int largeur(final ServerLevel level, final Map<Long, BlockState> sols, final int x, final int z, final int dx, final int dz)
    {
        int largeur = 1;
        for (final int sens : new int[] {-1, 1})
        {
            for (int i = 1; i <= LARGEUR_CHEMIN && sol(level, sols, x + sens * i * dx, z + sens * i * dz).is(Blocks.GRAVEL); i++)
            {
                largeur++;
            }
        }
        return largeur;
    }

    private static BlockState sol(final ServerLevel level, final Map<Long, BlockState> sols, final int x, final int z)
    {
        return sols.computeIfAbsent(WallRegistry.cell(x, z), k -> level.getBlockState(new BlockPos(x, Terrain.probe(level, x, z).ground(), z)));
    }

    private static List<BlockPos> surDesBlocs(final ServerLevel level, final Arrivee arrivee, final Releve releve)
    {
        return releve.occupees() != null ? releve.occupees()
                 : BlockPos.betweenClosedStream(arrivee.emprise()).filter(pos -> !releve.partent().test(pos) && deJoueur(level, pos)).map(BlockPos::immutable).toList();
    }

    private static boolean deJoueur(final ServerLevel level, final BlockPos pos)
    {
        final BlockState state = level.getBlockState(pos);
        return !Terrain.natural(state) && !Terrain.clearable(level, pos, state) && !(state.getBlock() instanceof BlockConstructionTape)
                 && !RegleBrosse.rocher(level, pos.getX(), pos.getY(), pos.getZ(), state);
    }

    @Nullable
    private static Component perte(final TerresFutures terres, final List<IBuilding> famille, final Transformation transformation)
    {
        final Set<BlockPos> partent = new HashSet<>();
        famille.forEach(batiment -> partent.add(batiment.getPosition()));
        final String perte = terres.perte(partent, transformation);
        return perte == null ? null : Component.literal(perte);
    }

    @Nullable
    private static Component sol(final ServerLevel level, final IColony ville, final List<IBuilding> famille, final Transformation transformation)
    {
        final IBuilding racine = famille.getFirst();
        if (racine.getMaxBuildingLevel() == 0)
        {
            return null;
        }
        final Blueprint plan = CaptureBatiment.plan(level, racine, sens(racine, transformation));
        if (plan == null)
        {
            return Component.literal("Le plan de ce bâtiment est introuvable.");
        }
        return SolAuto.refus(EtudesGardees.etudier(level, ville, sans(ville, famille), famille, plan, transformation.deplacer(racine.getPosition()),
          sens(racine, transformation)));
    }

    /** La même ville sans ce bâtiment : le sol se juge comme s'il était déjà parti, sinon il gênerait sa propre arrivée. */
    private static IColony sans(final IColony ville, final List<IBuilding> famille)
    {
        final Map<BlockPos, IBuilding> autres = new HashMap<>(ville.getBuildingManager().getBuildings());
        autres.values().removeAll(famille);
        final IRegisteredStructureManager batiments = remplacer(IRegisteredStructureManager.class, ville.getBuildingManager(), (nom, args) -> switch (nom)
        {
            case "getBuildings" -> autres;
            case "getBuilding" -> args.length == 1 ? autres.get((BlockPos) args[0]) : INCHANGE;
            default -> INCHANGE;
        });
        return remplacer(IColony.class, ville, (nom, args) -> nom.equals("getBuildingManager") ? batiments : INCHANGE);
    }

    private static final Object INCHANGE = new Object();

    @FunctionalInterface
    private interface Reponse
    {
        @Nullable
        Object a(String methode, Object[] args);
    }

    private static <T> T remplacer(final Class<T> type, final T vrai, final Reponse reponse)
    {
        return type.cast(Proxy.newProxyInstance(DeplacementRegles.class.getClassLoader(), new Class<?>[] {type}, (proxy, methode, args) -> {
            final Object autre = reponse.a(methode.getName(), args == null ? new Object[0] : args);
            if (autre != INCHANGE)
            {
                return autre;
            }
            try
            {
                return methode.invoke(vrai, args);
            }
            catch (final InvocationTargetException e)
            {
                throw e.getCause();
            }
        }));
    }
}
