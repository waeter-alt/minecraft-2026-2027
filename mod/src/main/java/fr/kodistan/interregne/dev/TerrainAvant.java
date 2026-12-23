package fr.kodistan.interregne.dev;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.core.network.messages.server.CreateColonyMessage;
import com.minecolonies.core.placementhandlers.main.SurvivalHandler;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.mixin.CreateColonyMessageInvoker;
import fr.kodistan.interregne.walls.Terrain;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.GameType;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Scenario {@code terrain-avant} (chantier terraformation, vague 0) : sur le monde Terrain_accidente, un joueur fonde une ville
 * sur l'emplacement plat puis pose ses premiers bâtiments sur les emplacements accidentés (pente forte, forêt, creux, rive,
 * pente douce), SANS préparer le sol, et on laisse les chantiers finir. Tout passe par le vrai chemin serveur d'une pose à la
 * baguette : {@link SurvivalHandler#handle} (nos mixins de refus, puis BuildNow qui commande le niveau 1), le message de
 * fondation de MineColonies pour l'hôtel de ville, puis InstantBuilder et ConstructionSite. La position est celle que donne
 * la baguette quand on vise le sol au centre de l'emplacement : l'ancre au-dessus du bloc de sol visé, à la hauteur du niveau
 * du sol du plan (BuildMode.applyPosition).
 * <p>
 * Le verdict donne pour chaque bâtiment les chiffres de {@link ControleBati}, (a) à (f), marche créée et terre nue comprises
 * (le terrain est lu avant chaque pose, sur {@link ControleBati#TERRE_MARGE} colonnes autour de l'emprise), et le scénario écrit
 * dans {@code scenario/terrain-avant-shots.txt} les poses RouteShot de chaque emplacement : trois vues à hauteur d'yeux, une vue
 * aérienne, deux vues aériennes de la ville, puis une coupe de profil par bâtiment faite par {@code cmd fill ... air}.
 * <p>
 * Terraformation v2 : les emplacements {@code raide16} et {@code creux24} s'ajoutent, et l'entrepôt va sur la pente forte
 * (la capture 3 de Duncan). Une pose refusée par le sol n'est pas un échec du scénario : elle est notée {@code REFUS}, avec
 * son diagnostic, et l'emplacement est photographié nu. C'est la mesure « avant » du refus de pente ; après, il n'en reste aucun.
 */
final class TerrainAvant implements ScenarioRunner.WithoutColony
{
    static final String PACK = "Medieval Spruce";
    private static final String TOWNHALL = "fundamentals/townhall1.blueprint";
    /** Le joueur Dev du client de test : la ville est la sienne, le client l'ouvre en propriétaire. */
    private static final GameProfile DEV = new GameProfile(UUID.fromString("380df991-f603-344c-a090-369bad2a924a"), "Dev");
    /** Quel bâtiment sur quel emplacement : ceux que le niveau 1 de l'hôtel de ville débloque. */
    private static final String[][] POSES = {
      {"forte", "craftsmanship/storage/warehouse1.blueprint"},
      {"foret", "fundamentals/residence1.blueprint"},
      {"creux", "fundamentals/cook1.blueprint"},
      {"rive", "fundamentals/lumberjack1.blueprint"},
      // L'habitation de La Comté (butte d'herbe montée par le plan lui-même) : le fossé à son pied de la partie j3
      {"douce", "fundamentals/house1.blueprint", "Shire"},
      {TerrainAccidente.RAIDE, "fundamentals/residence1.blueprint"},
      {TerrainAccidente.CREUX_BOISE, "fundamentals/residence1.blueprint"}};
    private static final long TIMEOUT = 30000;

    private enum Phase
    {
        HOTEL, POSES, CHANTIERS, FINI
    }

    private record Pose(String spot, String pack, String path, BlockPos anchor, int sol, Blueprint plan)
    {
    }

    private final List<String> lines = new ArrayList<>();
    private final List<Object> recus = new ArrayList<>();
    private final List<Pose> poses = new ArrayList<>();
    private final Map<String, ControleBati.Avant> avants = new java.util.HashMap<>();
    private final List<String> refus = new ArrayList<>();
    /** (d) et (e) de chaque bâtiment, mesurés à la fin de son chantier, avant la pose suivante. */
    private final Map<String, ControleBati.Marges> marges = new java.util.HashMap<>();
    private String terreAvant = "";
    @Nullable
    private String enCours;
    private ServerPlayer joueur;
    private IColony colony;
    private Phase phase = Phase.HOTEL;
    private int next;
    private long calme;
    private boolean done;

    @Override
    public List<String> setup(final IColony ignored, final ServerLevel level)
    {
        final MinecraftServer server = level.getServer();
        for (final String command : List.of("gamerule doDaylightCycle false", "time set 6000", "gamerule doWeatherCycle false", "weather clear",
          "gamerule doMobSpawning false", "gamerule doPatrolSpawning false", "gamerule doTraderSpawning false", "gamerule doInsomnia false"))
        {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPermission(4).withSuppressedOutput(), command);
        }
        final Map<String, BlockPos> spots;
        try
        {
            spots = TerrainAccidente.read(server);
        }
        catch (final IOException e)
        {
            lines.add("FAIL " + TerrainAccidente.FILE + " illisible (monde fait par tools/monde_accidente.sh ?) : " + e);
            done = true;
            return List.of();
        }
        StructurePacks.waitUntilFinishedLoading();
        final BlockPos plat = spots.get("plat");
        joueur = joueur(level, recus);
        joueur.setGameMode(GameType.CREATIVE);
        joueur.moveTo(plat.getX() + 0.5, plat.getY() + 1, plat.getZ() + 0.5);

        final Pose hotel = baguette(level, null, pose(level, "plat", PACK, TOWNHALL, plat));
        if (hotel == null)
        {
            done = true;
            return List.of();
        }
        poses.add(hotel);
        lire(level, hotel);
        new SurvivalHandler().handle(plan(level, PACK, TOWNHALL), PACK, TOWNHALL, false, level, joueur, hotel.anchor(), RotationMirror.NONE);
        ((CreateColonyMessageInvoker) new CreateColonyMessage(hotel.anchor(), false, "Terrain accidenté", PACK, TOWNHALL)).interregne$execute(null, joueur);
        colony = IColonyManager.getInstance().getColonyByPosFromWorld(level, hotel.anchor());
        if (colony == null)
        {
            lines.add("FAIL aucune ville fondée en " + hotel.anchor().toShortString() + " ; reçu : " + recus);
            done = true;
            return List.of();
        }
        fr.kodistan.interregne.tutorial.Tutorial.exempt(colony);
        lines.add("ville fondée en " + hotel.anchor().toShortString() + " (id " + colony.getID() + "), hôtel de ville commandé");
        terreAvant = TerritoireMesure.terreNue(level, fr.kodistan.interregne.terrain.TerritoireLisse.zone(level, colony), null, true);
        for (final String[] p : POSES)
        {
            final BlockPos spot = spots.get(p[0]);
            if (spot == null)
            {
                lines.add("FAIL emplacement " + p[0] + " absent de " + TerrainAccidente.FILE);
                continue;
            }
            final Pose pose = pose(level, p[0], p.length > 2 ? p[2] : PACK, p[1], spot);
            if (pose != null)
            {
                poses.add(pose);
            }
        }
        return List.of();
    }

    @Nullable
    private Blueprint plan(final ServerLevel level, final String pack, final String path)
    {
        final Blueprint plan = StructurePacks.getBlueprint(pack, path, true, level.registryAccess());
        if (plan == null)
        {
            lines.add("FAIL plan introuvable : " + pack + " / " + path);
        }
        return plan;
    }

    /** Le terrain d'avant cette pose, gardé pour (d) et (e). */
    private void lire(final ServerLevel level, final Pose pose)
    {
        final fr.kodistan.interregne.terrain.SolAuto.Etude etude = fr.kodistan.interregne.terrain.SolAuto.etudier(level, colony, pose.plan(), pose.pack(),
          pose.path(), pose.anchor(), RotationMirror.NONE);
        avants.put(pose.spot(), ControleBati.avant(level, etude.emprise(), etude.hauteur(), ControleBati.TERRE_MARGE));
    }

    /** Où la baguette pose ce plan quand on vise le sol au centre de cet emplacement (rotation d'origine). */
    @Nullable
    private Pose pose(final ServerLevel level, final String spot, final String pack, final String path, final BlockPos centre)
    {
        final Blueprint plan = plan(level, pack, path);
        if (plan == null)
        {
            return null;
        }
        final BlockPos offset = plan.getPrimaryBlockOffset();
        final int x = centre.getX() - plan.getSizeX() / 2 + offset.getX();
        final int z = centre.getZ() - plan.getSizeZ() / 2 + offset.getZ();
        final int sol = Terrain.probe(level, x, z).ground();
        final BlockPos anchor = new BlockPos(x, sol + BlueprintTagUtils.getGroundAnchorOffset(plan, 1), z);
        return new Pose(spot, pack, path, anchor, sol, plan);
    }

    /**
     * Avec le sol automatique (chantier terraformation), la baguette ne pose plus au Y du bloc visé mais à la hauteur conseillée
     * (médiane de l'emprise, calée sur un plateau voisin) : la mesure « après » pose comme le joueur le ferait.
     */
    @Nullable
    private static Pose baguette(final ServerLevel level, @Nullable final IColony ville, @Nullable final Pose pose)
    {
        if (pose == null || !fr.kodistan.interregne.Config.TERRA_SOL_AUTO.get())
        {
            return pose;
        }
        final int p = fr.kodistan.interregne.terrain.SolAuto.hauteurConseillee(level, ville, pose.plan(), pose.pack(), pose.path(), pose.anchor(),
          RotationMirror.NONE);
        if (p == fr.kodistan.interregne.terrain.Sol.SANS_HAUTEUR)
        {
            return pose;
        }
        final int decalage = pose.anchor().getY() - pose.sol();
        return new Pose(pose.spot(), pose.pack(), pose.path(), pose.anchor().atY(p + decalage), p, pose.plan());
    }

    /** Pour un refus du sol : P, la hauteur conseillée et les colonnes de l'emprise les plus profondes sous P. */
    private String diagnostic(final ServerLevel level, final Pose pose)
    {
        final fr.kodistan.interregne.terrain.SolAuto.Etude etude = fr.kodistan.interregne.terrain.SolAuto.etudier(level, colony, pose.plan(), pose.pack(),
          pose.path(), pose.anchor(), RotationMirror.NONE);
        final fr.kodistan.interregne.terrain.Sol.Emprise e = etude.emprise();
        final List<String> pires = new ArrayList<>();
        final List<int[]> cols = new ArrayList<>();
        for (int x = e.minX(); x <= e.maxX(); x++)
        {
            for (int z = e.minZ(); z <= e.maxZ(); z++)
            {
                final fr.kodistan.interregne.terrain.Sol.Colonne c = etude.carte().en(x, z);
                cols.add(new int[] {x, z, c.sol(), c.lit(), c.drapeaux()});
            }
        }
        cols.sort((a, b) -> Integer.compare(a[3], b[3]));
        for (int i = 0; i < Math.min(8, cols.size()); i++)
        {
            final int[] c = cols.get(i);
            pires.add(c[0] + " " + c[1] + " sol " + c[2] + " lit " + c[3] + " drapeaux " + c[4] + " ("
                        + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(new BlockPos(c[0], c[2], c[1])).getBlock()) + ")");
        }
        final fr.kodistan.interregne.terrain.Sol.Plan plan = etude.plan();
        return "DIAG " + pose.spot() + " : emprise " + e + ", P " + etude.hauteur() + ", conseillée " + etude.conseillee() + ", verdict " + plan.verdict()
                 + " dénivelé " + plan.denivele() + " ; plus profondes : " + pires;
    }

    @Override
    public void tick(final IColony ignored, final ServerLevel level, final long tick)
    {
        if (done || tick % 20 != 0)
        {
            return;
        }
        switch (phase)
        {
            case HOTEL ->
            {
                final IBuilding hotel = colony.getBuildingManager().getTownHall();
                if (hotel != null && hotel.getBuildingLevel() >= 1 && !ConstructionManager.siteAt(hotel.getPosition()))
                {
                    lines.add("hôtel de ville niveau 1 fini au tick " + tick);
                    marges.put("plat", ControleBati.marges(level, avants.get("plat")));
                    phase = Phase.POSES;
                    next = 1;
                }
            }
            case POSES ->
            {
                // Une pose à la fois : le terrain d'avant de chacune est celui que la précédente a laissé
                if (!ConstructionManager.sitesOf(colony).isEmpty())
                {
                    return;
                }
                if (enCours != null)
                {
                    marges.put(enCours, ControleBati.marges(level, avants.get(enCours)));
                    enCours = null;
                }
                if (next >= poses.size())
                {
                    phase = Phase.CHANTIERS;
                    return;
                }
                final Pose pose = baguette(level, colony, poses.get(next));
                poses.set(next++, pose);
                recus.clear();
                lire(level, pose);
                new SurvivalHandler().handle(plan(level, pose.pack(), pose.path()), pose.pack(), pose.path(), false, level, joueur, pose.anchor(), RotationMirror.NONE);
                final IBuilding building = colony.getBuildingManager().getBuilding(pose.anchor());
                lines.add("pose " + pose.path() + " sur " + pose.spot() + " en " + pose.anchor().toShortString() + " (sol visé Y " + pose.sol() + ") : "
                            + (building == null ? "REFUSÉE" : "acceptée") + (recus.isEmpty() ? "" : ", reçu : " + recus));
                enCours = building == null ? null : pose.spot();
                if (building == null)
                {
                    refus.add(pose.spot());
                    lines.add("REFUS " + pose.spot() + " : " + pose.path() + ", reçu : " + recus);
                    lines.add(diagnostic(level, pose));
                }
            }
            case CHANTIERS ->
            {
                if (ConstructionManager.sitesOf(colony).isEmpty())
                {
                    if (++calme >= 3)
                    {
                        phase = Phase.FINI;
                        done = true;
                    }
                }
                else
                {
                    calme = 0;
                }
            }
            default ->
            {
            }
        }
    }

    @Override
    public boolean finished(final ServerLevel level, final long tick)
    {
        return done || tick > TIMEOUT;
    }

    @Override
    public String snapshot(final IColony ignored, final ServerLevel level)
    {
        return "phase " + phase + (colony == null ? "" : ", chantiers " + ConstructionManager.sitesOf(colony).size());
    }

    @Override
    public List<String> verdict(final IColony ignored, final ServerLevel level)
    {
        final List<String> out = new ArrayList<>(lines);
        if (colony == null)
        {
            return out;
        }
        out.add((phase == Phase.FINI ? "PASS " : "FAIL ") + "chantiers terminés (phase " + phase + ")");
        final List<String> shots = new ArrayList<>();
        final List<String> cuts = new ArrayList<>();
        shots.add("# Poses RouteShot écrites par le scénario terrain-avant : par emplacement trois vues à hauteur d'yeux et une vue");
        shots.add("# aérienne, deux vues aériennes de la ville, puis les coupes de profil (cmd fill ... air)");
        int finis = 0;
        int nue = 0;
        for (final Pose pose : poses)
        {
            final IBuilding building = colony.getBuildingManager().getBuilding(pose.anchor());
            if (building == null)
            {
                out.add("MESURE " + pose.spot() + " : pas de bâtiment en " + pose.anchor().toShortString()
                          + (refus.contains(pose.spot()) ? " (pose refusée)" : ""));
                poses(level, pose, shots, null);
                continue;
            }
            final ControleBati.Mesure mesure = ControleBati.mesurerAvec(level, building, marges.get(pose.spot()));
            if (mesure == null)
            {
                out.add("MESURE " + pose.spot() + " : " + pose.path() + " au niveau " + building.getBuildingLevel() + ", rien à mesurer");
                continue;
            }
            finis++;
            nue += mesure.terreNue();
            out.add("MESURE " + pose.spot() + " : " + mesure.ligne());
            out.add("MESURE " + pose.spot() + " : " + fosse(level, pose));
            poses(level, pose, shots, cuts);
        }
        final int acceptes = poses.size() - refus.size();
        out.add((finis == acceptes ? "PASS " : "FAIL ") + finis + " bâtiment(s) construits et mesurés sur " + acceptes + " pose(s) acceptée(s), "
                  + refus.size() + " refusée(s) par le sol " + refus);
        out.add("MESURE total : terre nue en surface " + nue + " blocs autour des " + finis + " bâtiments (les bandeaux de deux voisins se recouvrent)");
        out.add("MESURE territoire, terre nue en surface avant toute pose : " + terreAvant);
        out.add("MESURE territoire, terre nue en surface après les chantiers : "
                  + TerritoireMesure.terreNue(level, fr.kodistan.interregne.terrain.TerritoireLisse.zone(level, colony), null, true));
        final Pose hotel = poses.get(0);
        final double hx = hotel.anchor().getX() + 0.5;
        final double hz = hotel.anchor().getZ() + 0.5;
        shots.add(look("sol-ville-aerienne", hx + 45, hotel.sol() + 60, hz + 45, hx, hotel.sol(), hz));
        shots.add(String.format(Locale.ROOT, "sol-ville-dessus %.1f %.1f %.1f 180.0 89.9", hx, hotel.sol() + 110.0, hz));
        shots.addAll(cuts);
        try
        {
            final Path file = level.getServer().getServerDirectory().resolve("scenario").resolve("terrain-avant-shots.txt");
            Files.write(file, shots, StandardCharsets.UTF_8);
            out.add("poses RouteShot : " + file.toAbsolutePath());
        }
        catch (final IOException e)
        {
            out.add("FAIL poses RouteShot non écrites : " + e);
        }
        level.getServer().saveEverything(true, true, true);
        return out;
    }

    /**
     * Trois vues à hauteur d'yeux autour de l'emplacement, une vue aérienne, puis, si {@code cuts} n'est pas null, une coupe
     * nord-sud par le milieu du bâtiment, vue du sud. Le client de test a un champ de vision large (96° en hauteur) : la caméra
     * se tient à 9 blocs des murs, sinon le bâtiment est minuscule dans l'image.
     */
    private void poses(final ServerLevel level, final Pose pose, final List<String> shots, @Nullable final List<String> cuts)
    {
        final Blueprint plan = pose.plan();
        final BlockPos origin = pose.anchor().subtract(plan.getPrimaryBlockOffset());
        final double cx = origin.getX() + plan.getSizeX() / 2.0;
        final double cz = origin.getZ() + plan.getSizeZ() / 2.0;
        final double cy = pose.sol() + plan.getSizeY() / 3.0;
        final double half = Math.max(plan.getSizeX(), plan.getSizeZ()) / 2.0;
        final double d = half + 9;
        final String name = "sol-" + pose.spot();
        final String[] noms = {"sud-est", "nord", "ouest"};
        final double[] caps = {45, 180, 270};
        for (int i = 0; i < noms.length; i++)
        {
            // Si un autre bâtiment occupe la place de la caméra, elle tourne autour de l'emplacement jusqu'à une place libre
            double x = cx;
            double z = cz;
            for (final double ecart : new double[] {0, 45, -45, 90, -90})
            {
                final double cap = Math.toRadians(caps[i] + ecart);
                x = cx + Math.sin(cap) * d;
                z = cz + Math.cos(cap) * d;
                if (!dansUnBatiment(x, z))
                {
                    break;
                }
            }
            shots.add(look(name + "-" + noms[i], x, yeux(level, x, z, pose.sol()), z, cx, cy, cz));
        }
        shots.add(look(name + "-aerienne", cx + (half + 8) * 0.75, pose.sol() + half + 14, cz + (half + 8) * 0.75, cx, pose.sol(), cz));
        if (cuts == null)
        {
            return;
        }

        // Coupe : tout ce qui est au sud du milieu du bâtiment part, terrain et arbres compris, jusque derrière la caméra
        final double back = Math.max(8, Math.max(0.6 * (plan.getSizeX() / 2.0 + 6), plan.getSizeY() * 0.5 + 2));
        final int x0 = origin.getX() - 10;
        final int x1 = origin.getX() + plan.getSizeX() + 9;
        final int z0 = origin.getZ() + plan.getSizeZ() / 2 + 1;
        final int z1 = z0 + (int) back + 3;
        final int y0 = pose.sol() - 10;
        final int y1 = pose.sol() + 40;
        final int perLayer = (x1 - x0 + 1) * (z1 - z0 + 1);
        final int step = Math.max(1, 32000 / perLayer);
        for (int y = y1; y >= y0; y -= step)
        {
            cuts.add(String.format(Locale.ROOT, "cmd fill %d %d %d %d %d %d minecraft:air", x0, Math.max(y0, y - step + 1), z0, x1, y, z1));
        }
        final double oeil = pose.sol() + plan.getSizeY() * 0.3;
        cuts.add(look(name + "-coupe", cx, oeil, z0 + back, cx, oeil - 1, z0 - 1));
    }

    /**
     * Le fossé au pied d'un plan qui monte lui-même son bord (butte de La Comté, partie j3) : colonnes qui touchent la boîte
     * du plan dont le sol finit plus bas que le haut du sol que le plan pose sur sa colonne de bord voisine.
     */
    private static String fosse(final ServerLevel level, final Pose pose)
    {
        final fr.kodistan.interregne.terrain.Sol.Bords bords = fr.kodistan.interregne.terrain.RegleSol.bords(pose.plan(), pose.anchor(), RotationMirror.NONE);
        final Blueprint plan = pose.plan();
        final BlockPos o = pose.anchor().subtract(plan.getPrimaryBlockOffset());
        final int x0 = o.getX();
        final int z0 = o.getZ();
        final int x1 = x0 + plan.getSizeX() - 1;
        final int z1 = z0 + plan.getSizeZ() - 1;
        int bord = 0;
        int fosse = 0;
        int max = 0;
        for (int z = z0 - 1; z <= z1 + 1; z++)
        {
            for (int x = x0 - 1; x <= x1 + 1; x++)
            {
                if (x >= x0 && x <= x1 && z >= z0 && z <= z1)
                {
                    continue;
                }
                final int haut = bords.en(Math.max(x0, Math.min(x1, x)), Math.max(z0, Math.min(z1, z)));
                if (haut == fr.kodistan.interregne.terrain.Sol.SANS_HAUTEUR)
                {
                    continue;
                }
                bord++;
                final int sol = Terrain.probe(level, x, z).ground();
                if (sol < haut)
                {
                    fosse++;
                    max = Math.max(max, haut - sol);
                }
            }
        }
        return String.format(Locale.ROOT, "(g) fossé : %d colonnes au pied d'un bord de plan en butte, %d plus basses que ce bord (max -%d)", bord, fosse, max);
    }

    /** Vrai si cette colonne est dans la boîte d'un plan posé (2 blocs de marge) : la caméra n'y verrait qu'un mur. */
    private boolean dansUnBatiment(final double x, final double z)
    {
        for (final Pose pose : poses)
        {
            if (refus.contains(pose.spot()))
            {
                continue;
            }
            final BlockPos o = pose.anchor().subtract(pose.plan().getPrimaryBlockOffset());
            if (x >= o.getX() - 2 && x <= o.getX() + pose.plan().getSizeX() + 2 && z >= o.getZ() - 2 && z <= o.getZ() + pose.plan().getSizeZ() + 2)
            {
                return true;
            }
        }
        return false;
    }

    /**
     * La hauteur des yeux d'un joueur debout sur le sol de cette colonne, remontée s'il a la tête dans un arbre ou un mur, et
     * jamais à plus de 3 blocs sous le sol de l'emplacement (au fond d'une faille, on ne verrait que ses parois).
     */
    private static double yeux(final ServerLevel level, final double x, final double z, final int cible)
    {
        final Terrain.Probe sonde = Terrain.probe(level, (int) Math.floor(x), (int) Math.floor(z));
        final int sol = Math.max(sonde.loaded() ? sonde.ground() : cible, cible - 5);
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = sol + 2; y < sol + 14; y++)
        {
            if (level.getBlockState(pos.set((int) Math.floor(x), y, (int) Math.floor(z))).isAir() && level.getBlockState(pos.move(0, 1, 0)).isAir())
            {
                return y + 0.6;
            }
        }
        return sol + 2.6;
    }

    private static String look(final String name, final double x, final double y, final double z, final double tx, final double ty, final double tz)
    {
        final double dx = tx - x;
        final double dy = ty - y;
        final double dz = tz - z;
        final float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        final float pitch = (float) Math.toDegrees(Math.atan2(-dy, Math.hypot(dx, dz)));
        return String.format(Locale.ROOT, "%s %.1f %.1f %.1f %.1f %.1f", name, x, y, z, yaw, pitch);
    }

    /** Un vrai joueur serveur sur une connexion qui garde ce qu'on lui envoie (lignes de chat), hors liste des joueurs. */
    static ServerPlayer joueur(final ServerLevel level, final List<Object> recus)
    {
        final CommonListenerCookie cookie = CommonListenerCookie.createInitial(DEV, false);
        final ServerPlayer player = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        new ServerGamePacketListenerImpl(level.getServer(), connection, player, cookie)
        {
            @Override
            public void send(final Packet<?> packet, @Nullable final PacketSendListener listener)
            {
                if (packet instanceof final ClientboundSystemChatPacket chat)
                {
                    recus.add(chat.content().getString());
                }
            }
        };
        return player;
    }
}
