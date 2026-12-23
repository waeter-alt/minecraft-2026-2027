package fr.kodistan.interregne.rpg.niveau;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.MonteeNiveauPayload;
import fr.kodistan.interregne.network.Net;
import fr.kodistan.interregne.network.PointsCompetencePayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.puffish.skillsmod.api.SkillsAPI;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiPredicate;

/**
 * Detects skill tree level-ups and tells the player's client to play the level-up screen (docs/rpg-niveau.md). Only
 * wired when Pufferfish's Skills is loaded (RpgCompat): this class names Puffish types.
 * <p>
 * The levels of each player are cached at login and compared every second, and at the end of any tick in which Puffish
 * fired NewPoint for them. NewPoint is only a "look now" signal: it carries no count and also fires on refunds.
 */
public final class MonteeNiveauServeur
{
    /** Puffish's game rule: when true, its client writes its own "new point" chat line, a double of ours. */
    public static final String REGLE_ANNONCE_PUFFISH = "puffish_skills:announceNewPoints";

    private static final int PERIODE = 20;

    private static final MonteesEnAttente CACHE = new MonteesEnAttente();
    /** Last unspent-point count sent to each player's badge. */
    private static final Map<UUID, Integer> PASTILLES = new HashMap<>();
    /** Players Puffish signalled during this tick. Kept by reference: GameTest fake players are not in the player list. */
    private static final Map<UUID, ServerPlayer> SIGNALES = new ConcurrentHashMap<>();

    private static int ticks;

    /**
     * Test hook: when set, sees every payload this class sends; a payload it answers true for is not sent at all.
     */
    public static volatile BiPredicate<ServerPlayer, CustomPacketPayload> envoiPourTest;

    /** Test hook: number of NewPoint signals received since startup. */
    public static final AtomicInteger SIGNAUX = new AtomicInteger();

    private MonteeNiveauServeur()
    {
    }

    public static void register(final IEventBus modBus)
    {
        SkillsAPI.registerNewPointEvent((player, category) -> {
            SIGNAUX.incrementAndGet();
            SIGNALES.put(player.getUUID(), player);
        });
        NeoForge.EVENT_BUS.addListener(MonteeNiveauServeur::onServerStarted);
        NeoForge.EVENT_BUS.addListener(MonteeNiveauServeur::onLogin);
        NeoForge.EVENT_BUS.addListener(MonteeNiveauServeur::onLogout);
        NeoForge.EVENT_BUS.addListener(MonteeNiveauServeur::onTick);
    }

    public static void registerPayloads(final PayloadRegistrar registrar)
    {
        Net.toClientDelegated(registrar, MonteeNiveauPayload.TYPE, MonteeNiveauPayload.STREAM_CODEC);
        Net.toClientDelegated(registrar, PointsCompetencePayload.TYPE, PointsCompetencePayload.STREAM_CODEC);
    }

    private static void onServerStarted(final ServerStartedEvent event)
    {
        final MinecraftServer server = event.getServer();
        final Optional<GameRules.Key<GameRules.BooleanValue>> cle = cleRegleAnnonce();
        if (cle.isEmpty())
        {
            InterregneMod.LOGGER.warn("L'Interregne RPG: règle {} introuvable, la ligne de chat de Puffish restera en double avec la nôtre", REGLE_ANNONCE_PUFFISH);
            return;
        }
        server.getGameRules().getRule(cle.get()).set(false, server);
    }

    /** Puffish's announce rule, found by its name: Puffish keeps its key in an internal class. */
    public static Optional<GameRules.Key<GameRules.BooleanValue>> cleRegleAnnonce()
    {
        final GameRules.Key<?>[] trouvee = new GameRules.Key<?>[1];
        GameRules.visitGameRuleTypes(new GameRules.GameRuleTypeVisitor()
        {
            @Override
            public void visitBoolean(final GameRules.Key<GameRules.BooleanValue> key, final GameRules.Type<GameRules.BooleanValue> type)
            {
                if (key.getId().equals(REGLE_ANNONCE_PUFFISH))
                {
                    trouvee[0] = key;
                }
            }
        });
        @SuppressWarnings("unchecked")
        final GameRules.Key<GameRules.BooleanValue> cle = (GameRules.Key<GameRules.BooleanValue>) trouvee[0];
        return Optional.ofNullable(cle);
    }

    private static void onLogin(final PlayerEvent.PlayerLoggedInEvent event)
    {
        if (event.getEntity() instanceof final ServerPlayer player)
        {
            suivre(player);
        }
    }

    private static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        oublier(event.getEntity().getUUID());
    }

    private static void onTick(final ServerTickEvent.Post event)
    {
        final Map<UUID, ServerPlayer> aVoir = new LinkedHashMap<>();
        if (++ticks % PERIODE == 0)
        {
            for (final ServerPlayer player : event.getServer().getPlayerList().getPlayers())
            {
                aVoir.put(player.getUUID(), player);
            }
        }
        for (final UUID id : SIGNALES.keySet())
        {
            final ServerPlayer player = SIGNALES.remove(id);
            if (player != null)
            {
                aVoir.put(id, player);
            }
        }
        for (final ServerPlayer player : aVoir.values())
        {
            if (!player.hasDisconnected())
            {
                verifier(player);
            }
        }
    }

    /**
     * Starts following a player: their current levels are never announced, and their badge gets its count. Called at
     * login; public for GameTests, whose fake players never log in.
     */
    public static void suivre(final ServerPlayer player)
    {
        final Lecture lecture = lire(player);
        CACHE.initialiser(player.getUUID(), lecture.niveaux(), lecture.pointsRestants());
        PASTILLES.put(player.getUUID(), lecture.pointsRestants());
        envoyer(player, new PointsCompetencePayload(lecture.pointsRestants()));
    }

    public static void oublier(final UUID joueur)
    {
        CACHE.oublier(joueur);
        PASTILLES.remove(joueur);
        SIGNALES.remove(joueur);
    }

    /** Compares the player's levels with the cache, announces a rise, refreshes the badge if its count changed. */
    public static void verifier(final ServerPlayer player)
    {
        final UUID id = player.getUUID();
        if (!CACHE.connait(id))
        {
            suivre(player);
            return;
        }
        final Lecture lecture = lire(player);
        CACHE.comparer(id, lecture.niveaux(), lecture.pointsRestants()).ifPresent(annonce -> envoyer(player, new MonteeNiveauPayload(
          annonce.montees().stream()
            .map(m -> new MonteeNiveauPayload.Montee(ResourceLocation.parse(m.categorie()), m.avant(), m.apres()))
            .toList(),
          annonce.pointsGagnes(),
          lecture.pointsRestants())));
        final Integer pastille = PASTILLES.put(id, lecture.pointsRestants());
        if (pastille == null || pastille != lecture.pointsRestants())
        {
            envoyer(player, new PointsCompetencePayload(lecture.pointsRestants()));
        }
    }

    private record Lecture(Map<String, Integer> niveaux, int pointsRestants)
    {
    }

    /** Level of every unlocked category that has experience, and the unspent points of all unlocked categories. */
    private static Lecture lire(final ServerPlayer player)
    {
        final Map<String, Integer> niveaux = new HashMap<>();
        final int[] points = {0};
        SkillsAPI.streamUnlockedCategories(player).forEach(categorie -> {
            categorie.getExperience().ifPresent(xp -> niveaux.put(categorie.getId().toString(), xp.getLevel(player)));
            points[0] += categorie.getPointsLeft(player);
        });
        return new Lecture(niveaux, points[0]);
    }

    private static void envoyer(final ServerPlayer player, final CustomPacketPayload payload)
    {
        final BiPredicate<ServerPlayer, CustomPacketPayload> test = envoiPourTest;
        if (test != null && test.test(player, payload))
        {
            return;
        }
        if (player instanceof FakePlayer || !player.connection.hasChannel(payload.type()))
        {
            return;
        }
        PacketDistributor.sendToPlayer(player, payload);
    }
}
