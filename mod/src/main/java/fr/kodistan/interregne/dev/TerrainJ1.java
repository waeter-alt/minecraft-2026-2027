package fr.kodistan.interregne.dev;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import com.ldtteam.structurize.storage.StructurePackMeta;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.core.network.messages.server.CreateColonyMessage;
import com.minecolonies.core.placementhandlers.main.SurvivalHandler;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.mixin.CreateColonyMessageInvoker;
import fr.kodistan.interregne.terrain.RegleSol;
import fr.kodistan.interregne.terrain.Sol;
import fr.kodistan.interregne.terrain.SolAuto;
import fr.kodistan.interregne.terrain.TerritoireLisse;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Scénario {@code terrain-j1} (chantier terraformation, correction 3) : rejoue sur une copie neuve de Terrain_accidente les
 * 4 poses du joueur naïf j1 (style Forteresse, mêmes ancres en x z, rotation d'origine, la hauteur que le serveur conseille
 * maintenant), avec le lissage du territoire actif comme en vrai. Une pose à la fois : le terrain est lu avant la pose, le
 * bâtiment construit, puis mesuré par {@link ControleBati} (a) à (e).
 * <p>
 * Revue en plus : tous les plans de niveau 1 des packs présents, ceux que {@link RegleSol#pourLEau} classe « faits pour
 * l'eau », et ceux qui ont seulement un peu d'eau à P ou dessous (classés « pour l'eau » par l'ancienne règle).
 */
final class TerrainJ1 implements ScenarioRunner.WithoutColony
{
    private record Pose(String nom, String pack, String path, int x, int z)
    {
    }

    /** Les poses de la partie j1 (journal et monde archivé {@code run/joueur/archives/j1_20261221-235834}, rotMir 0). */
    private static final List<Pose> POSES = List.of(
      new Pose("hôtel de ville", "Fortress", "fundamentals/townhall1.blueprint", -372, 222),
      new Pose("entrepôt", "Fortress", "craftsmanship/storage/altwarehouse1.blueprint", -398, 222),
      new Pose("bûcheron", "Fortress", "fundamentals/lumberjack1.blueprint", -379, 249),
      new Pose("mine", "Couronne Vacante", "mine/mine1.blueprint", -359, 190));
    private static final long TIMEOUT = 30000;
    private static final long LISSAGE_MAX = 4000;

    private final List<String> lines = new ArrayList<>();
    private final List<Object> recus = new ArrayList<>();
    private ServerPlayer joueur;
    @Nullable
    private IColony colony;
    private int next;
    @Nullable
    private BlockPos enCours;
    @Nullable
    private ControleBati.Avant avant;
    private String nomEnCours = "";
    private boolean lissageAttendu;
    private long lissageDepuis = -1;
    private boolean done;

    @Override
    public List<String> setup(final IColony ignored, final ServerLevel level)
    {
        final MinecraftServer server = level.getServer();
        for (final String command : List.of("gamerule doDaylightCycle false", "time set 6000", "gamerule doWeatherCycle false", "weather clear",
          "gamerule doMobSpawning false", "gamerule doPatrolSpawning false", "gamerule doTraderSpawning false", "gamerule doInsomnia false",
          "gamerule spawnChunkRadius 6"))
        {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPermission(4).withSuppressedOutput(), command);
        }
        StructurePacks.waitUntilFinishedLoading();
        revueEau(level);
        TerritoireLisse.forcer(true);
        joueur = TerrainAvant.joueur(level, recus);
        joueur.setGameMode(GameType.CREATIVE);
        joueur.moveTo(-373.5, 72, 201.5);
        poser(level);
        return List.of();
    }

    /** Pose la suivante comme la baguette : hauteur conseillée par le serveur, terrain lu avant. */
    private void poser(final ServerLevel level)
    {
        final Pose pose = POSES.get(next);
        final Blueprint plan = StructurePacks.getBlueprint(pose.pack(), pose.path(), true, level.registryAccess());
        if (plan == null)
        {
            lines.add("FAIL plan introuvable : " + pose.pack() + " / " + pose.path());
            done = true;
            return;
        }
        final int decalage = BlueprintTagUtils.getGroundAnchorOffset(plan, 1);
        final BlockPos provisoire = new BlockPos(pose.x(), 71, pose.z());
        final int p = SolAuto.hauteurConseillee(level, colony, plan, pose.pack(), pose.path(), provisoire, RotationMirror.NONE);
        final BlockPos ancre = new BlockPos(pose.x(), (p == Sol.SANS_HAUTEUR ? 70 : p) + decalage, pose.z());
        final SolAuto.Etude etude = SolAuto.etudier(level, colony, plan, pose.pack(), pose.path(), ancre, RotationMirror.NONE);
        final Sol.Plan sol = etude.plan();
        avant = ControleBati.avant(level, etude.emprise(), etude.hauteur());
        recus.clear();
        new SurvivalHandler().handle(plan, pose.pack(), pose.path(), false, level, joueur, ancre, RotationMirror.NONE);
        if (next == 0)
        {
            ((CreateColonyMessageInvoker) new CreateColonyMessage(ancre, false, "Pentecolline", pose.pack(), pose.path())).interregne$execute(null, joueur);
            colony = IColonyManager.getInstance().getColonyByPosFromWorld(level, ancre);
            if (colony == null)
            {
                lines.add("FAIL aucune ville fondée en " + ancre.toShortString() + " ; reçu : " + recus);
                done = true;
                return;
            }
            fr.kodistan.interregne.tutorial.Tutorial.exempt(colony);
        }
        final IBuilding building = colony.getBuildingManager().getBuilding(ancre);
        lines.add("pose " + pose.nom() + " (" + pose.pack() + " " + pose.path() + ") en " + ancre.toShortString() + ", P " + etude.hauteur()
                    + (etude.pourLEau() ? ", plan pour l'eau" : "") + ", sol prévu " + sol.verdict() + " " + sol.blocs() + " blocs"
                    + (sol.refus() ? " (« " + sol.raison() + " »)" : "") + " : " + (building == null ? "REFUSÉE" : "acceptée")
                    + (recus.isEmpty() ? "" : ", reçu : " + recus));
        nomEnCours = pose.nom();
        enCours = building == null ? null : ancre;
        if (building == null)
        {
            suivante(level);
        }
    }

    private void suivante(final ServerLevel level)
    {
        enCours = null;
        avant = null;
        if (++next < POSES.size())
        {
            if (next == 1)
            {
                lissageAttendu = true;
                return;
            }
            poser(level);
        }
        else
        {
            done = true;
        }
    }

    @Override
    public void tick(final IColony ignored, final ServerLevel level, final long tick)
    {
        if (done || colony == null || tick % 20 != 0)
        {
            return;
        }
        if (lissageAttendu)
        {
            // Comme en vrai : le joueur pose la suite une fois le territoire lissé
            if (lissageDepuis < 0)
            {
                lissageDepuis = tick;
            }
            final boolean fini = TerritoireLisse.de(colony.getID()) != null && !TerritoireLisse.occupe();
            if (fini || tick - lissageDepuis > LISSAGE_MAX)
            {
                lines.add(fini ? "territoire lissé au tick " + tick : "FAIL lissage du territoire non fini après " + LISSAGE_MAX + " ticks");
                lissageAttendu = false;
                poser(level);
            }
            return;
        }
        if (enCours == null)
        {
            return;
        }
        final IBuilding building = colony.getBuildingManager().getBuilding(enCours);
        if (building != null && building.getBuildingLevel() >= 1 && !ConstructionManager.siteAt(enCours))
        {
            final ControleBati.Mesure mesure = ControleBati.mesurer(level, building, avant);
            lines.add("MESURE " + nomEnCours + " : " + (mesure == null ? "rien à mesurer" : (mesure.sain() ? "SAIN " : "DÉFAUT ") + mesure.ligne()));
            suivante(level);
        }
    }

    /** Les plans de niveau 1 de tous les packs : part d'eau à P ou dessous, et le classement de la règle. */
    private void revueEau(final ServerLevel level)
    {
        int lus = 0;
        final List<String> pourLEau = new ArrayList<>();
        final List<String> unPeu = new ArrayList<>();
        final List<String> fermes = new ArrayList<>();
        for (final StructurePackMeta meta : StructurePacks.getPackMetas())
        {
            final Path racine = meta.getPath();
            final List<Path> fichiers;
            try (Stream<Path> s = Files.walk(racine))
            {
                fichiers = s.filter(f -> f.getFileName() != null && f.getFileName().toString().endsWith("1.blueprint")
                                           && !f.getFileName().toString().endsWith("11.blueprint")).sorted().toList();
            }
            catch (final IOException | RuntimeException e)
            {
                lines.add("revue : pack " + meta.getName() + " illisible (" + e + ")");
                continue;
            }
            for (final Path f : fichiers)
            {
                final String chemin = racine.relativize(f).toString().replace('\\', '/');
                final Blueprint plan;
                try
                {
                    plan = StructurePacks.getBlueprint(meta.getName(), chemin, true, level.registryAccess());
                }
                catch (final RuntimeException e)
                {
                    continue;
                }
                if (plan == null)
                {
                    continue;
                }
                lus++;
                final int couche = plan.getPrimaryBlockOffset().getY() - BlueprintTagUtils.getGroundAnchorOffset(plan, 1);
                final int part = RegleSol.partEau(plan, couche);
                if (RegleSol.pourLEau(plan, couche))
                {
                    pourLEau.add(meta.getName() + " " + chemin + " " + part + " %");
                }
                else if (part >= RegleSol.EAU_DU_PLAN_POUR_CENT)
                {
                    fermes.add(meta.getName() + " " + chemin + " " + part + " %");
                }
                else if (hasWater(plan, couche))
                {
                    unPeu.add(meta.getName() + " " + chemin + " " + part + " %");
                }
            }
        }
        lines.add("REVUE eau : " + lus + " plans de niveau 1 dans " + StructurePacks.getPackMetas().size() + " packs ; " + pourLEau.size()
                    + " « pour l'eau » (" + RegleSol.EAU_DU_PLAN_POUR_CENT + " % ou plus des colonnes, eau reliée au bord) ; " + fermes.size()
                    + " à bassin fermé de " + RegleSol.EAU_DU_PLAN_POUR_CENT + " % ou plus, sol automatique fait ; " + unPeu.size()
                    + " avec un peu d'eau à P ou dessous, sol automatique fait (l'ancienne règle les sautait)");
        pourLEau.forEach(l -> lines.add("REVUE pour l'eau : " + l));
        fermes.forEach(l -> lines.add("REVUE bassin fermé : " + l));
        unPeu.forEach(l -> lines.add("REVUE un peu d'eau : " + l));
    }

    private static boolean hasWater(final Blueprint plan, final int couche)
    {
        final short[][][] structure = plan.getStructure();
        for (int y = 0; y <= Math.min(couche, structure.length - 1); y++)
        {
            for (final short[] rang : structure[y])
            {
                for (final short id : rang)
                {
                    if (plan.getPalette()[id].getFluidState().is(net.minecraft.tags.FluidTags.WATER))
                    {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    public boolean finished(final ServerLevel level, final long tick)
    {
        return done || tick > TIMEOUT;
    }

    @Override
    public String snapshot(final IColony ignored, final ServerLevel level)
    {
        return "pose " + next + "/" + POSES.size() + (lissageAttendu ? ", attente du lissage" : "") + (enCours == null ? "" : ", chantier " + nomEnCours);
    }

    @Override
    public List<String> verdict(final IColony ignored, final ServerLevel level)
    {
        final List<String> out = new ArrayList<>(lines);
        out.add((done ? "PASS " : "FAIL ") + "poses rejouées (" + next + "/" + POSES.size() + ")");
        TerritoireLisse.forcer(false);
        level.getServer().saveEverything(true, true, true);
        return out;
    }
}
