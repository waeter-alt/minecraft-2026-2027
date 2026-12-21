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
 * Le verdict donne pour chaque bâtiment les chiffres de {@link ControleBati} (la mesure « avant »), et le scénario écrit dans
 * {@code scenario/terrain-avant-shots.txt} les poses RouteShot de chaque bâtiment (trois vues, puis une coupe de profil faite
 * par {@code cmd fill ... air}).
 */
final class TerrainAvant implements ScenarioRunner.WithoutColony
{
    static final String PACK = "Medieval Spruce";
    private static final String TOWNHALL = "fundamentals/townhall1.blueprint";
    /** Le joueur Dev du client de test : la ville est la sienne, le client l'ouvre en propriétaire. */
    private static final GameProfile DEV = new GameProfile(UUID.fromString("380df991-f603-344c-a090-369bad2a924a"), "Dev");
    /** Quel bâtiment sur quel emplacement : ceux que le niveau 1 de l'hôtel de ville débloque. */
    private static final String[][] POSES = {
      {"forte", "fundamentals/residence1.blueprint"},
      {"foret", "craftsmanship/storage/warehouse1.blueprint"},
      {"creux", "fundamentals/cook1.blueprint"},
      {"rive", "fundamentals/lumberjack1.blueprint"},
      {"douce", "fundamentals/residence1.blueprint"}};
    private static final long TIMEOUT = 30000;

    private enum Phase
    {
        HOTEL, POSES, CHANTIERS, FINI
    }

    private record Pose(String spot, String path, BlockPos anchor, int sol, Blueprint plan)
    {
    }

    private final List<String> lines = new ArrayList<>();
    private final List<Object> recus = new ArrayList<>();
    private final List<Pose> poses = new ArrayList<>();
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

        final Pose hotel = baguette(level, null, pose(level, "plat", TOWNHALL, plat));
        if (hotel == null)
        {
            done = true;
            return List.of();
        }
        poses.add(hotel);
        new SurvivalHandler().handle(plan(level, TOWNHALL), PACK, TOWNHALL, false, level, joueur, hotel.anchor(), RotationMirror.NONE);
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
        for (final String[] p : POSES)
        {
            final BlockPos spot = spots.get(p[0]);
            if (spot == null)
            {
                lines.add("FAIL emplacement " + p[0] + " absent de " + TerrainAccidente.FILE);
                continue;
            }
            final Pose pose = pose(level, p[0], p[1], spot);
            if (pose != null)
            {
                poses.add(pose);
            }
        }
        return List.of();
    }

    @Nullable
    private Blueprint plan(final ServerLevel level, final String path)
    {
        final Blueprint plan = StructurePacks.getBlueprint(PACK, path, true, level.registryAccess());
        if (plan == null)
        {
            lines.add("FAIL plan introuvable : " + PACK + " / " + path);
        }
        return plan;
    }

    /** Où la baguette pose ce plan quand on vise le sol au centre de cet emplacement (rotation d'origine). */
    @Nullable
    private Pose pose(final ServerLevel level, final String spot, final String path, final BlockPos centre)
    {
        final Blueprint plan = plan(level, path);
        if (plan == null)
        {
            return null;
        }
        final BlockPos offset = plan.getPrimaryBlockOffset();
        final int x = centre.getX() - plan.getSizeX() / 2 + offset.getX();
        final int z = centre.getZ() - plan.getSizeZ() / 2 + offset.getZ();
        final int sol = Terrain.probe(level, x, z).ground();
        final BlockPos anchor = new BlockPos(x, sol + BlueprintTagUtils.getGroundAnchorOffset(plan, 1), z);
        return new Pose(spot, path, anchor, sol, plan);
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
        final int p = fr.kodistan.interregne.terrain.SolAuto.hauteurConseillee(level, ville, pose.plan(), PACK, pose.path(), pose.anchor(),
          RotationMirror.NONE);
        if (p == fr.kodistan.interregne.terrain.Sol.SANS_HAUTEUR)
        {
            return pose;
        }
        final int decalage = pose.anchor().getY() - pose.sol();
        return new Pose(pose.spot(), pose.path(), pose.anchor().atY(p + decalage), p, pose.plan());
    }

    /** Pour un refus du sol : P, la hauteur conseillée et les colonnes de l'emprise les plus profondes sous P. */
    private String diagnostic(final ServerLevel level, final Pose pose)
    {
        final fr.kodistan.interregne.terrain.SolAuto.Etude etude = fr.kodistan.interregne.terrain.SolAuto.etudier(level, colony, pose.plan(), PACK,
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
                    phase = Phase.POSES;
                    next = 1;
                }
            }
            case POSES ->
            {
                if (next >= poses.size())
                {
                    phase = Phase.CHANTIERS;
                    return;
                }
                final Pose pose = baguette(level, colony, poses.get(next));
                poses.set(next++, pose);
                recus.clear();
                new SurvivalHandler().handle(plan(level, pose.path()), PACK, pose.path(), false, level, joueur, pose.anchor(), RotationMirror.NONE);
                final IBuilding building = colony.getBuildingManager().getBuilding(pose.anchor());
                lines.add("pose " + pose.path() + " sur " + pose.spot() + " en " + pose.anchor().toShortString() + " (sol visé Y " + pose.sol() + ") : "
                            + (building == null ? "REFUSÉE" : "acceptée") + (recus.isEmpty() ? "" : ", reçu : " + recus));
                if (building == null)
                {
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
        shots.add("# Poses RouteShot écrites par le scénario terrain-avant : trois vues par bâtiment, puis la coupe de profil");
        int finis = 0;
        for (final Pose pose : poses)
        {
            final IBuilding building = colony.getBuildingManager().getBuilding(pose.anchor());
            if (building == null)
            {
                out.add("MESURE " + pose.spot() + " : pas de bâtiment en " + pose.anchor().toShortString());
                continue;
            }
            final ControleBati.Mesure mesure = ControleBati.mesurer(level, building);
            if (mesure == null)
            {
                out.add("MESURE " + pose.spot() + " : " + pose.path() + " au niveau " + building.getBuildingLevel() + ", rien à mesurer");
                continue;
            }
            finis++;
            out.add("MESURE " + pose.spot() + " : " + mesure.ligne());
            poses(pose, shots, cuts);
        }
        out.add((finis == poses.size() ? "PASS " : "FAIL ") + finis + " bâtiment(s) construits et mesurés sur " + poses.size());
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

    /** Trois vues de biais autour du bâtiment, puis une coupe nord-sud par son milieu, vue du sud. */
    private static void poses(final Pose pose, final List<String> shots, final List<String> cuts)
    {
        final Blueprint plan = pose.plan();
        final BlockPos origin = pose.anchor().subtract(plan.getPrimaryBlockOffset());
        final double cx = origin.getX() + plan.getSizeX() / 2.0;
        final double cz = origin.getZ() + plan.getSizeZ() / 2.0;
        final double cy = pose.sol() + plan.getSizeY() / 3.0;
        final double d = Math.max(plan.getSizeX(), plan.getSizeZ()) * 1.3 + 8;
        final String name = "vague0-" + pose.spot();
        shots.add(look(name + "-sud-est", cx + d * 0.75, cy + d * 0.55, cz + d * 0.75, cx, cy, cz));
        shots.add(look(name + "-nord-ouest", cx - d * 0.75, cy + d * 0.55, cz - d * 0.75, cx, cy, cz));
        shots.add(look(name + "-ras-ouest", cx - d, pose.sol() + 2.5, cz + 0.5, cx, pose.sol() + 2.0, cz));

        // Coupe : tout ce qui est au sud du milieu du bâtiment part, terrain compris, sur une tranche un peu plus large que lui
        final int x0 = origin.getX() - 8;
        final int x1 = origin.getX() + plan.getSizeX() + 7;
        final int z0 = origin.getZ() + plan.getSizeZ() / 2 + 1;
        final int z1 = origin.getZ() + plan.getSizeZ() + 10;
        final int y0 = pose.sol() - 14;
        final int y1 = origin.getY() + plan.getSizeY() + 6;
        final int perLayer = (x1 - x0 + 1) * (z1 - z0 + 1);
        final int step = Math.max(1, 32000 / perLayer);
        for (int y = y0; y <= y1; y += step)
        {
            cuts.add(String.format(Locale.ROOT, "cmd fill %d %d %d %d %d %d minecraft:air", x0, y, z0, x1, Math.min(y1, y + step - 1), z1));
        }
        final double back = Math.max(plan.getSizeX(), plan.getSizeY()) * 1.25 + 6;
        cuts.add(look(name + "-coupe", cx, pose.sol() + plan.getSizeY() / 3.0, z0 + back, cx, pose.sol() + plan.getSizeY() / 3.0 - 2, z0 - 1));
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
    private static ServerPlayer joueur(final ServerLevel level, final List<Object> recus)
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
