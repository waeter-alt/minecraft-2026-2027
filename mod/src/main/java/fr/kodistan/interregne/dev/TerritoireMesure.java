package fr.kodistan.interregne.dev;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.core.network.messages.server.CreateColonyMessage;
import com.minecolonies.core.placementhandlers.main.SurvivalHandler;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.mixin.CreateColonyMessageInvoker;
import fr.kodistan.interregne.terrain.TerritoireLisse;
import fr.kodistan.interregne.walls.Terrain;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Scénario {@code territoire-mesure} (chantier terraformation, T8) : sur le monde Terrain_accidente, une ville est fondée
 * sur l'emplacement plat par le vrai chemin de la baguette (comme {@code terrain-avant}), lissage du territoire forcé
 * (les scénarios le coupent sinon), et le lissage est mesuré : colonnes lues / fixes / modifiées, blocs, arbres par
 * anneau, durée, temps serveur par tick, marches et colonnes seules créées, sol final comparé à la cible, blocs de terre
 * nue en surface ({@link ControleBati#terreNue}) sur tout le territoire avant et après, et plus haute marche créée.
 * <p>
 * Commande de dev {@code /territoire_mesure} (client de captures) : même fondation avec le premier joueur connecté, puis le
 * lissage fini d'un coup, pour photographier avant et après dans un seul lancement. {@code /fonder_ici} : la même fondation
 * là où se tient le joueur, le territoire préparé à son rythme normal.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
final class TerritoireMesure implements ScenarioRunner.WithoutColony
{
    private static final String TOWNHALL = "fundamentals/townhall1.blueprint";
    private static final GameProfile DEV = new GameProfile(UUID.fromString("380df991-f603-344c-a090-369bad2a924a"), "Dev");
    private static final long TIMEOUT = 12000;

    private final List<String> lines = new ArrayList<>();
    private final List<Object> recus = new ArrayList<>();
    private IColony colony;
    @Nullable
    private TerritoireLisse.Chantier chantier;
    private String terreAvant = "";
    private long tickDebut = -1;
    private double maxServeurMs;
    private double sommeServeurMs;
    private int ticksMesures;
    private boolean done;

    @Override
    public List<String> setup(final IColony ignored, final ServerLevel level)
    {
        final MinecraftServer server = level.getServer();
        for (final String command : List.of("gamerule doDaylightCycle false", "time set 6000", "gamerule doWeatherCycle false", "weather clear",
          "gamerule doMobSpawning false", "gamerule spawnChunkRadius 6"))
        {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPermission(4).withSuppressedOutput(), command);
        }
        // Sans vrai joueur, seuls les chunks d'apparition sont chargés : 13 × 13 comme un joueur posté à l'hôtel de ville
        // (distance de vue 6 du serveur de mesure) ; un chunk encore en chargement est attendu par le lissage
        TerritoireLisse.forcer(true);
        final ServerPlayer joueur = joueur(level, recus);
        try
        {
            colony = fonder(level, joueur);
        }
        catch (final IOException | IllegalStateException e)
        {
            lines.add("FAIL " + e.getMessage());
            done = true;
            return List.of();
        }
        lines.add("ville fondée (id " + colony.getID() + "), hôtel de ville en " + colony.getBuildingManager().getTownHall().getPosition().toShortString());
        terreAvant = terreNue(level, TerritoireLisse.zone(level, colony), null, true);
        return List.of();
    }

    /** La ville fondée sur l'emplacement plat par ce joueur, comme à la baguette (rotation d'origine, Medieval Spruce). */
    static IColony fonder(final ServerLevel level, final ServerPlayer joueur) throws IOException
    {
        return fonder(level, joueur, TerrainAccidente.read(level.getServer()).get("plat"));
    }

    static IColony fonder(final ServerLevel level, final ServerPlayer joueur, @Nullable final BlockPos plat) throws IOException
    {
        StructurePacks.waitUntilFinishedLoading();
        final Blueprint plan = StructurePacks.getBlueprint(TerrainAvant.PACK, TOWNHALL, true, level.registryAccess());
        if (plat == null || plan == null)
        {
            throw new IllegalStateException("emplacement plat ou plan de l'hôtel de ville introuvable");
        }
        joueur.setGameMode(GameType.CREATIVE);
        joueur.moveTo(plat.getX() + 0.5, plat.getY() + 1, plat.getZ() + 0.5);
        final BlockPos offset = plan.getPrimaryBlockOffset();
        final int x = plat.getX() - plan.getSizeX() / 2 + offset.getX();
        final int z = plat.getZ() - plan.getSizeZ() / 2 + offset.getZ();
        final int sol = Terrain.probe(level, x, z).ground();
        final BlockPos anchor = new BlockPos(x, sol + BlueprintTagUtils.getGroundAnchorOffset(plan, 1), z);
        new SurvivalHandler().handle(plan, TerrainAvant.PACK, TOWNHALL, false, level, joueur, anchor, RotationMirror.NONE);
        ((CreateColonyMessageInvoker) new CreateColonyMessage(anchor, false, "Territoire lissé", TerrainAvant.PACK, TOWNHALL)).interregne$execute(null, joueur);
        final IColony colony = IColonyManager.getInstance().getColonyByPosFromWorld(level, anchor);
        if (colony == null || colony.getBuildingManager().getTownHall() == null)
        {
            throw new IllegalStateException("aucune ville avec hôtel de ville en " + anchor.toShortString());
        }
        fr.kodistan.interregne.tutorial.Tutorial.exempt(colony);
        return colony;
    }

    @Override
    public void tick(final IColony ignored, final ServerLevel level, final long tick)
    {
        if (done)
        {
            return;
        }
        if (chantier == null)
        {
            chantier = TerritoireLisse.de(colony.getID());
            if (chantier == null && tick > 100 && !TerritoireLisse.occupe())
            {
                lines.add("FAIL le lissage n'est pas parti tout seul après la fondation");
                done = true;
                return;
            }
            if (chantier != null)
            {
                lines.add("lissage parti au tick " + tick + " (événement de fondation, puis hôtel de ville trouvé)");
                tickDebut = tick;
            }
            return;
        }
        final MinecraftServer server = level.getServer();
        final double ms = server.getTickTimesNanos()[(server.getTickCount() + 99) % 100] / 1e6;
        maxServeurMs = Math.max(maxServeurMs, ms);
        sommeServeurMs += ms;
        ticksMesures++;
        if (chantier.fini())
        {
            done = true;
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
        return chantier == null ? "en attente du lissage" : chantier.fini() ? "lissage fini" : "lissage en cours";
    }

    @Override
    public List<String> verdict(final IColony ignored, final ServerLevel level)
    {
        TerritoireLisse.forcer(false);
        final List<String> out = new ArrayList<>(lines);
        if (chantier == null)
        {
            out.add("FAIL aucun lissage");
            return out;
        }
        out.add((chantier.fini() ? "PASS " : "FAIL ") + "lissage fini");
        out.add("MESURE " + chantier.ligne());
        out.add(String.format(java.util.Locale.ROOT, "MESURE serveur pendant le lissage : %d ticks mesurés, max %.1f ms, moyenne %.1f ms (tick de 50 ms)",
          ticksMesures, maxServeurMs, ticksMesures == 0 ? 0 : sommeServeurMs / ticksMesures));
        out.add("MESURE " + ecarts(level, chantier));
        out.add("MESURE terre nue en surface avant le lissage : " + terreAvant);
        out.add("MESURE terre nue en surface après le lissage : " + terreNue(level, chantier.zone(), chantier, false));
        out.add("MESURE " + marche(level, chantier));
        out.add("reçu par le fondateur : " + recus);
        level.getServer().saveEverything(true, true, true);
        return out;
    }

    /** Le sol réel comparé à la cible, colonne par colonne, sur tout ce que le lissage devait changer. */
    static String ecarts(final ServerLevel level, final TerritoireLisse.Chantier c)
    {
        final TerritoireLisse.Zone z = c.zone();
        int visees = 0;
        int justes = 0;
        int maxEcart = 0;
        for (int x = z.minX(); x <= z.maxX(); x++)
        {
            for (int zz = z.minZ(); zz <= z.maxZ(); zz++)
            {
                final int[] col = c.colonne(x, zz);
                if (col == null || col[0] == col[1])
                {
                    continue;
                }
                visees++;
                final int reel = Terrain.probe(level, x, zz).ground();
                if (reel == col[1])
                {
                    justes++;
                }
                maxEcart = Math.max(maxEcart, Math.abs(reel - col[1]));
            }
        }
        return "sol final : " + justes + " colonnes à leur cible sur " + visees + ", écart max " + maxEcart;
    }

    /**
     * Les blocs de terre nue en surface sur toutes les colonnes du territoire de la zone, et, lissage fait, sur les seules
     * colonnes qu'il a changées. {@code charger} : les chunks du territoire pas encore chargés le sont (avant le lissage, qui
     * les attend) ; sinon une colonne non chargée n'est pas comptée.
     */
    static String terreNue(final ServerLevel level, @Nullable final TerritoireLisse.Zone z, @Nullable final TerritoireLisse.Chantier c, final boolean charger)
    {
        if (z == null)
        {
            return "non mesurée (pas de zone)";
        }
        int colonnes = 0;
        int nues = 0;
        int changees = 0;
        int nuesChangees = 0;
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int cx = z.minX() >> 4; cx <= z.maxX() >> 4; cx++)
        {
            for (int cz = z.minZ() >> 4; cz <= z.maxZ() >> 4; cz++)
            {
                if (!z.dansZone().test(cx, cz))
                {
                    continue;
                }
                if (charger)
                {
                    level.getChunk(cx, cz);
                }
                for (int x = cx << 4; x < (cx << 4) + 16; x++)
                {
                    for (int zz = cz << 4; zz < (cz << 4) + 16; zz++)
                    {
                        final Terrain.Probe sonde = Terrain.probe(level, x, zz);
                        if (!sonde.loaded())
                        {
                            continue;
                        }
                        colonnes++;
                        final boolean nue = ControleBati.terreNue(level, pos.set(x, sonde.ground(), zz));
                        final int[] col = c == null ? null : c.colonne(x, zz);
                        final boolean changee = col != null && col[0] != col[1];
                        if (nue)
                        {
                            nues++;
                        }
                        if (changee)
                        {
                            changees++;
                            if (nue)
                            {
                                nuesChangees++;
                            }
                        }
                    }
                }
            }
        }
        return nues + " blocs sur " + colonnes + " colonnes du territoire" + (c == null ? "" : ", dont " + nuesChangees + " sur les " + changees
                                                                                                      + " colonnes changées par le lissage");
    }

    /** La plus haute marche créée par le lissage : deux colonnes voisines dont une a changé et dont l'écart a grandi. */
    static String marche(final ServerLevel level, final TerritoireLisse.Chantier c)
    {
        final TerritoireLisse.Zone z = c.zone();
        int marche = 0;
        String ou = "";
        for (int x = z.minX(); x <= z.maxX(); x++)
        {
            for (int zz = z.minZ(); zz <= z.maxZ(); zz++)
            {
                final int[] a = c.colonne(x, zz);
                if (a == null)
                {
                    continue;
                }
                for (final int[] d : new int[][] {{1, 0}, {0, 1}})
                {
                    final int[] b = c.colonne(x + d[0], zz + d[1]);
                    if (b == null || a[0] == a[1] && b[0] == b[1])
                    {
                        continue;
                    }
                    final Terrain.Probe pa = Terrain.probe(level, x, zz);
                    final Terrain.Probe pb = Terrain.probe(level, x + d[0], zz + d[1]);
                    if (!pa.loaded() || !pb.loaded())
                    {
                        continue;
                    }
                    final int ecart = Math.abs(pa.ground() - pb.ground());
                    if (ecart > Math.abs(a[0] - b[0]) && ecart > marche)
                    {
                        marche = ecart;
                        ou = " (" + x + " " + zz + " / " + (x + d[0]) + " " + (zz + d[1]) + ")";
                    }
                }
            }
        }
        return "plus haute marche créée par le lissage : " + marche + ou;
    }

    @SubscribeEvent
    public static void onCommands(final RegisterCommandsEvent event)
    {
        if (FMLEnvironment.production)
        {
            return;
        }
        // La fondation telle qu'un joueur la vit, là où il se tient : rien n'est forcé ni fini d'un coup
        event.getDispatcher().register(Commands.literal("fonder_ici").requires(s -> s.hasPermission(4)).executes(ctx -> {
            final ServerPlayer joueur = ctx.getSource().getPlayerOrException();
            try
            {
                final BlockPos hdv = fonder(joueur.serverLevel(), joueur, joueur.blockPosition().below()).getBuildingManager().getTownHall().getPosition();
                ctx.getSource().sendSuccess(() -> Component.literal("Ville fondée en " + hdv.toShortString()), false);
                return 1;
            }
            catch (final IOException | IllegalStateException e)
            {
                ctx.getSource().sendFailure(Component.literal("Échec : " + e.getMessage()));
                return 0;
            }
        }));
        event.getDispatcher().register(Commands.literal("territoire_mesure").requires(s -> s.hasPermission(4)).executes(ctx -> {
            final MinecraftServer server = ctx.getSource().getServer();
            final List<ServerPlayer> joueurs = server.getPlayerList().getPlayers();
            if (joueurs.isEmpty())
            {
                ctx.getSource().sendFailure(Component.literal("Aucun joueur connecté pour fonder la ville."));
                return 0;
            }
            final ServerLevel level = server.overworld();
            try
            {
                final IColony ville = fonder(level, joueurs.get(0));
                final String terreAvant = terreNue(level, TerritoireLisse.zone(level, ville), null, true);
                TerritoireLisse.Chantier c = TerritoireLisse.de(ville.getID());
                if (c == null)
                {
                    c = TerritoireLisse.lancer(level, ville);
                }
                c.finir(server.getTickCount(), false);
                ctx.getSource().sendSuccess(() -> Component.literal("Territoire lissé."), false);
                InterregneMod.LOGGER.info("territoire_mesure : {} ; {}", ctx.getSource().getServer().getTickCount(), ecarts(level, c));
                InterregneMod.LOGGER.info("territoire_mesure : terre nue en surface avant {} ; après {} ; {}", terreAvant,
                  terreNue(level, c.zone(), c, false), marche(level, c));
                return 1;
            }
            catch (final IOException | IllegalStateException e)
            {
                ctx.getSource().sendFailure(Component.literal("Échec : " + e.getMessage()));
                return 0;
            }
        }));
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
