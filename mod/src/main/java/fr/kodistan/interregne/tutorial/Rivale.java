package fr.kodistan.interregne.tutorial;

import fr.kodistan.interregne.terrain.AncreSol;
import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.eventbus.events.colony.ColonyCreatedModEvent;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.core.colony.workorders.WorkOrderBuilding;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.colony.Fondation;
import fr.kodistan.interregne.colony.FondationLimites;
import fr.kodistan.interregne.colony.InstantBuilder;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.network.BandeauPayload;
import fr.kodistan.interregne.network.RivaleSyncPayload;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Empire;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.walls.Terrain;
import fr.kodistan.interregne.walls.WallLayout;
import fr.kodistan.interregne.walls.WallLevels;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.walls.WallTrace;
import fr.kodistan.interregne.walls.Walls;
import fr.kodistan.interregne.network.WallBuildPayload;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The tutorial's war act (tutoriel-2): a rival town run by nobody, built once about 300 blocks from the player's town when
 * « Repousse l'assaut » opens. Its troops attack until one assault is repelled (a lost defence leaves real ruins: once they
 * are rebuilt, it attacks again); then the player declares war on it for free, launches an assault with offered troops,
 * and takes its town hall. The town is then deleted from MineColonies and falls into low ruins ({@link Effondrement}).
 * <p>
 * Everything is driven from saved state ({@link RivaleData}) every second, so a restart in the middle of a fight only
 * starts that assault again.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Rivale
{
    /** Distance from the player's town centre. */
    public static final int DISTANCE = 300;
    /** A member must be this close to his town centre for its rival to be built or to attack. */
    private static final int PRES = 160;
    /** Delay before an attack comes back. */
    private static final int APPROCHE_TICKS = 30 * 20;
    /** Before its messenger shows up in the player's town. */
    private static final int MESSAGER_TICKS = 10 * 20;
    /** A town used once, always the same: plans without a cellar, checked one by one (docs/tutoriel.md). */
    private static final String STYLE = "Nordic Spruce";
    private static final String HOTEL = "fundamentals/townhall1.blueprint";
    /** Ground made flat before its first building: its buildings and its wall stand on it, the slope begins beyond. */
    private static final int PLAT = 70;
    private static final int RAYON = 90;
    /** Free blocks between its town hall and the buildings around. */
    private static final int ECART = 5;
    private static final int TICK_EVERY = 20;
    /** The rival's assault: few, weak, level 1 (Duncan, 2026-12-11: the defence must be hard to lose). */
    public static final List<Integer> LEGION_ATTAQUE = Collections.nCopies(3, 1);
    public static final List<Integer> ARCHERES_ATTAQUE = List.of();

    /** Each defeat makes the next attack smaller (3, 2 then 1 legionnaire): it stays winnable. No archer, who hits from out of sight. */
    public static List<Integer> legionAttaque(final int defaites)
    {
        return Collections.nCopies(Math.max(1, LEGION_ATTAQUE.size() - defaites), 1);
    }

    public static List<Integer> archeresAttaque(final int defaites)
    {
        return ARCHERES_ATTAQUE;
    }
    /** Share of their health the rival's troops keep: at 0.35 a single legionnaire felled all three in five seconds, the player far away. */
    public static final double VIE = 0.7;
    /** Troops offered to the player's assault on it, on top of his own. */
    public static final List<Integer> RENFORTS_LEGION = Collections.nCopies(6, 2);
    public static final List<Integer> RENFORTS_ARCHERES = Collections.nCopies(3, 2);
    /**
     * Legionnaires waiting for the player's assault, between its gate and its town hall, without armour (GarrisonStats). The
     * nine offered troops beat them alone, at the cost of one to six of theirs (2026-12-29, VengeanceTests).
     */
    public static final int DEFENSEURS = 4;
    /** Their health, against troops as sturdy as a garrison's ({@link #equiper}): at 24 they fell in fifteen seconds. */
    public static final double VIE_DEFENSEUR = 40;
    /** How far in front of its town hall they stand. */
    private static final int DEFENSEURS_DEVANT = 20;
    /** Chunk radius forced around the rival while it is built and while the player's troops may fight there. */
    private static final int RAYON_FORCE = 6;

    private static final String[] NOMS = {"Morteval", "Grisemont", "Corbière", "Malbourg", "Noirval", "Sombreval"};

    /** Construction step waiting for a blueprint (game time), per rival id: memory only, a restart just retries. */
    private static final Map<Integer, Long> ATTENTE = new HashMap<>();
    /** Last phase sent to each player, to send only changes. */
    private static final Map<UUID, RivaleSyncPayload> ENVOYE = new HashMap<>();
    /** Rivals whose wall was already tried this session. */
    private static final java.util.Set<Integer> MUR_ESSAYE = new java.util.HashSet<>();
    /** The levelling under way, per rival id: memory only, a restart begins it again on ground already half done. */
    private static final Map<Integer, fr.kodistan.interregne.terrain.TerritoireLisse.Chantier> NIVELLEMENTS = new HashMap<>();
    /** The search for a spot, per town id: one direction a pass, its chunks prepared in the background. */
    private static final Map<Integer, Recherche> RECHERCHES = new HashMap<>();
    /** Test hook: when false, the driver does nothing on its own (GameTests drive each step). */
    public static volatile boolean auto = true;

    private static int ticks;

    private Rivale()
    {
    }

    // --- Queries used by the war code ---

    /** Whether {@code rival} is the tutorial rival of {@code ville} (still standing). */
    public static boolean estRivaleDe(final MinecraftServer server, final int ville, final int rival)
    {
        final RivaleData.Entree e = RivaleData.get(server).entreeSiPresente(ville);
        return e != null && e.rivale == rival && e.rivale >= 0 && e.phase != RivaleData.DETRUITE;
    }

    /** Why this town may not declare war on its rival yet, or null: its assault has to be repelled first. */
    @Nullable
    public static String refusDeclaration(final MinecraftServer server, final int ville)
    {
        final RivaleData.Entree e = RivaleData.get(server).entreeSiPresente(ville);
        return e == null || e.phase == RivaleData.VENGEANCE ? null : "Repousse d'abord l'assaut de " + e.nom + ".";
    }

    /**
     * {@code Diplomacy}: the war of {@code attacker} on {@code defender} ended without its town hall taken. Against the
     * rival, the declaration and the assault are to do again: the card asks for them again.
     */
    public static void onVengeanceManquee(final MinecraftServer server, final IColony attacker, final IColony defender)
    {
        final RivaleData.Entree e = RivaleData.get(server).entreeSiPresente(attacker.getID());
        if (e == null || e.rivale != defender.getID() || e.phase != RivaleData.VENGEANCE)
        {
            return;
        }
        Tutorial.aRefaire(attacker, List.of(Parcours.GUERRE, Parcours.ASSAUT));
        relacher(server.overworld(), e);
    }

    /** Whether this town is somebody's tutorial rival. */
    public static boolean estRivale(final MinecraftServer server, final int colony)
    {
        return RivaleData.get(server).deRivale(colony) != null;
    }

    /** The town whose rival this is, or -1. */
    public static int villeDe(final MinecraftServer server, final int rival)
    {
        final RivaleData.Entree e = RivaleData.get(server).deRivale(rival);
        return e == null ? -1 : e.ville;
    }

    /** Where the player's offered troops gather before the rival's walls, or null to keep the march's own spot. */
    @Nullable
    public static BlockPos ralliementAttaque(final ServerLevel level, final IColony ville, final IColony rival)
    {
        return ralliement(level, rival, ville.getCenter(), 55, 120);
    }

    // --- Hooks ---

    /** {@code Diplomacy.declareWar}: the player declared war on his rival (free, no notice). */
    public static void onDeclaration(final MinecraftServer server, final IColony ville, final IColony rival, @Nullable final ServerPlayer player)
    {
        final RivaleData.Entree e = RivaleData.get(server).entreeSiPresente(ville.getID());
        if (e == null || e.rivale != rival.getID())
        {
            return;
        }
        forcer(server.overworld(), e);
        Tutorial.onGuerre(ville, player, Parcours.GUERRE);
        envoyer(server, ville, e);
    }

    /** {@code WarMarches.start}: troops set off against the rival. */
    public static void onDepart(final MinecraftServer server, final IColony ville, final IColony rival)
    {
        if (estRivaleDe(server, ville.getID(), rival.getID()))
        {
            forcer(server.overworld(), RivaleData.get(server).entree(ville.getID()));
            Tutorial.onGuerre(ville, null, Parcours.ASSAUT);
        }
    }

    /** Blocks from the rival's centre at which a member of the town sets off the assault that waits for him. */
    public static final int DEVANT = 110;

    /** Whether a living member of the town stands before the rival. */
    public static boolean joueurDevant(final MinecraftServer server, final IColony ville, final IColony rival)
    {
        final RivaleData.Entree e = RivaleData.get(server).deRivale(rival.getID());
        if (e != null && !e.batie)
        {
            return false;
        }
        final BlockPos centre = rival.getCenter();
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            if (player.isAlive() && !player.isSpectator() && player.serverLevel() == server.overworld()
                  && ville.getPermissions().isColonyMember(player)
                  && Math.hypot(player.getX() - centre.getX(), player.getZ() - centre.getZ()) <= DEVANT)
            {
                return true;
            }
        }
        return false;
    }

    /** {@code WarMarches}: troops came home without a fight (called back, server stopped): the card asks for the assault again. */
    public static void onRetour(final MinecraftServer server, final IColony ville, final int rival)
    {
        final RivaleData.Entree e = RivaleData.get(server).entreeSiPresente(ville.getID());
        if (e != null && e.rivale == rival && e.phase == RivaleData.VENGEANCE)
        {
            Tutorial.aRefaire(ville, List.of(Parcours.ASSAUT));
        }
    }

    /** {@code WarAssaults.end}: an assault ended (not after a town's deletion). */
    public static void onAssautFini(final MinecraftServer server, final IColony attacker, final IColony defender, final boolean repelled)
    {
        final RivaleData data = RivaleData.get(server);
        final RivaleData.Entree e = data.entreeSiPresente(defender.getID());
        if (e == null || e.rivale != attacker.getID() || e.phase != RivaleData.DEFENSE)
        {
            return;
        }
        if (!repelled)
        {
            // Cut short (restart, admin stop): its messenger comes back
            e.pret = false;
            data.changer();
            return;
        }
        // Defence won: the war ends without a shield on anyone, the player's turn
        Wars.get(server).end(attacker.getID(), defender.getID());
        if (aDesRuines(server.overworld(), defender))
        {
            banniere(server, defender, "Assaut repoussé", "Tes bâtiments se relèvent, sans frais");
        }
        e.phase = RivaleData.VENGEANCE;
        data.changer();
        Tutorial.onGuerre(defender, null, Parcours.REPOUSSE);
        envoyer(server, defender, e);
    }

    /** {@code Diplomacy.victory}: a town hall fell. */
    public static void onVictoire(final MinecraftServer server, final IColony winner, final IColony loser)
    {
        final RivaleData data = RivaleData.get(server);
        final long now = server.overworld().getGameTime();
        final RivaleData.Entree perdue = data.entreeSiPresente(loser.getID());
        if (perdue != null && perdue.rivale == winner.getID() && perdue.phase == RivaleData.DEFENSE)
        {
            // The player lost: his ruins rise again for free (driver), then the messenger comes back
            perdue.pret = false;
            perdue.prochain = 0;
            perdue.defaites++;
            data.changer();
            envoyer(server, loser, perdue);
            return;
        }
        final RivaleData.Entree prise = data.deRivale(loser.getID());
        if (prise != null && prise.ville == winner.getID())
        {
            prise.phase = RivaleData.DETRUITE;
            prise.prochain = now;
            data.changer();
            // Whatever the way here (an admin's war), a rival gone attacks no more: its assault counts as repelled
            Tutorial.onGuerre(winner, null, Parcours.REPOUSSE);
            Tutorial.onGuerre(winner, null, Parcours.CONQUETE);
            envoyer(server, winner, prise);
        }
    }

    /** {@code AdminTutorial.skip}: the town leaves the tutorial, its rival goes the same way as a beaten one. */
    public static void abandonner(final MinecraftServer server, final IColony ville)
    {
        final RivaleData data = RivaleData.get(server);
        final RivaleData.Entree e = data.entreeSiPresente(ville.getID());
        if (e == null)
        {
            return;
        }
        if (e.rivale >= 0 && e.phase != RivaleData.DETRUITE)
        {
            Wars.get(server).end(e.rivale, ville.getID());
            Wars.get(server).end(ville.getID(), e.rivale);
            supprimer(server.overworld(), e);
        }
        Messager.partir(server.overworld(), e);
        relacher(server.overworld(), e);
        e.phase = RivaleData.DETRUITE;
        data.changer();
        envoyer(server, ville, e);
    }

    // --- Driver ---

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        if (++ticks % TICK_EVERY != 0 || !auto || !Tutorial.enabled())
        {
            return;
        }
        final MinecraftServer server = event.getServer();
        if (fr.kodistan.interregne.admin.Pause.active())
        {
            return;
        }
        try
        {
            piloter(server);
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.error("Rivale du tuto : échec du pilote", e);
        }
    }

    @SubscribeEvent
    public static void onLogin(final PlayerEvent.PlayerLoggedInEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player)
        {
            ENVOYE.remove(player.getUUID());
        }
    }

    /** One pass over every town: what the tick does, also called step by step by GameTests. */
    public static void piloter(final MinecraftServer server)
    {
        final ServerLevel level = server.overworld();
        final RivaleData data = RivaleData.get(server);
        for (final IColony ville : List.copyOf(IColonyManager.getInstance().getColonies(level)))
        {
            if (estRivale(server, ville.getID()))
            {
                continue;
            }
            final RivaleData.Entree e = data.entreeSiPresente(ville.getID());
            if (e == null)
            {
                if (doitCommencer(server, ville))
                {
                    piloter(server, level, ville, data.entree(ville.getID()));
                }
                continue;
            }
            try
            {
                piloter(server, level, ville, e);
            }
            catch (final RuntimeException ex)
            {
                // One town's trouble must not stop the others' rivals
                InterregneMod.LOGGER.error("Rivale du tuto : échec pour {}", ville.getName(), ex);
            }
        }
        // Rivals whose town is gone, beaten ones included: MineColonies hands the id to the next town founded
        for (final RivaleData.Entree e : data.toutes())
        {
            if (IColonyManager.getInstance().getColonyByWorld(e.ville, level) == null)
            {
                Messager.partir(level, e);
                if (e.rivale >= 0)
                {
                    supprimer(level, e);
                }
                relacher(level, e);
                data.oublier(e.ville);
            }
        }
    }

    /** One pass of the driver for one town (GameTests). */
    public static void etape(final MinecraftServer server, final IColony ville)
    {
        final RivaleData data = RivaleData.get(server);
        final RivaleData.Entree e = data.entreeSiPresente(ville.getID());
        piloter(server, server.overworld(), ville, e != null ? e : data.entree(ville.getID()));
    }

    /** Whether the war act starts for this town: « Repousse l'assaut » is open and the course not finished. */
    public static boolean doitCommencer(final MinecraftServer server, final IColony ville)
    {
        if (ville.getDimension() != Level.OVERWORLD)
        {
            return false;
        }
        final TutorialData.Colony entry = Tutorial.entry(server, ville);
        if (entry.horsTuto() || Parcours.termine(entry.payes()))
        {
            return false;
        }
        final Parcours.Objectif defense = Parcours.byId(Parcours.DEFENSE);
        return defense != null && Parcours.ouvert(defense, Tutorial.etat(server, ville, null));
    }

    private static void piloter(final MinecraftServer server, final ServerLevel level, final IColony ville, final RivaleData.Entree e)
    {
        final RivaleData data = RivaleData.get(server);
        final long now = level.getGameTime();
        if (e.rivale >= 0 && !e.batie && e.phase != RivaleData.DETRUITE)
        {
            continuer(level, ville, e);
        }
        switch (e.phase)
        {
            case RivaleData.A_BATIR ->
            {
                if (membreProche(server, ville) == null)
                {
                    envoyer(server, ville, e);
                    return;
                }
                if (e.rivale < 0)
                {
                    if (now < e.prochain)
                    {
                        return;
                    }
                    final BlockPos site = chercher(level, ville, e);
                    if (site == null || !fonder(level, ville, e, site))
                    {
                        envoyer(server, ville, e);
                        return;
                    }
                }
                // It is built while its messenger and its first troops keep the player busy at home
                e.phase = RivaleData.DEFENSE;
                e.pret = false;
                e.prochain = now + MESSAGER_TICKS;
                data.changer();
                envoyer(server, ville, e);
            }
            case RivaleData.DEFENSE ->
            {
                final IColony rival = colonie(level, e.rivale);
                if (rival == null)
                {
                    // Deleted by hand: rebuilt from scratch
                    e.rivale = -1;
                    e.phase = RivaleData.A_BATIR;
                    data.changer();
                    return;
                }
                envoyer(server, ville, e);
                if (WarAssaults.hasAssault(ville))
                {
                    return;
                }
                if (e.aRelever)
                {
                    relever(server, ville, e);
                    if (e.aRelever)
                    {
                        return;
                    }
                }
                final ServerPlayer present = membreProche(server, ville);
                if (present == null || now < e.prochain)
                {
                    return;
                }
                if (e.pret)
                {
                    Messager.partir(level, e);
                    attaquer(level, ville, rival, e);
                    return;
                }
                Messager.presenter(level, ville, e, present);
            }
            case RivaleData.VENGEANCE ->
            {
                envoyer(server, ville, e);
                relever(server, ville, e);
                if (colonie(level, e.rivale) == null)
                {
                    e.rivale = -1;
                    e.phase = RivaleData.DETRUITE;
                    relacher(level, e);
                    data.changer();
                }
            }
            case RivaleData.DETRUITE ->
            {
                envoyer(server, ville, e);
                final IColony rival = colonie(level, e.rivale);
                if (rival != null && !WarAssaults.hasAssault(rival))
                {
                    supprimer(level, e);
                    relacher(level, e);
                    data.changer();
                }
            }
            default ->
            {
            }
        }
    }

    // --- Founding ---

    /**
     * Creates the rival town (town hall only, level 0) on a spot about {@link #DISTANCE} blocks away, on the side away
     * from the imperial city.
     */
    public static boolean fonder(final ServerLevel level, final IColony ville, final RivaleData.Entree e)
    {
        final BlockPos site = emplacement(level, ville);
        return site != null && fonder(level, ville, e, site);
    }

    /** Same, on a spot already chosen, whose y is the ground's (the terrain bench, dev.RivaleSites). */
    public static boolean fonder(final ServerLevel level, final IColony ville, final RivaleData.Entree e, final BlockPos site)
    {
        final String nom = nom(ville);
        final String pack = STYLE;
        final String chemin = HOTEL;
        final Blueprint plan = StructurePacks.getBlueprint(pack, chemin, true, level.registryAccess());
        if (plan == null)
        {
            InterregneMod.LOGGER.error("Rivale du tuto : plan {} {} introuvable", pack, chemin);
            return false;
        }
        final BlockPos pos = ancre(site, plan);
        final BlockState state = com.minecolonies.api.blocks.ModBlocks.blockHutTownHall.defaultBlockState();
        level.setBlock(pos, state, Block.UPDATE_ALL);
        state.getBlock().setPlacedBy(level, pos, state, null, ItemStack.EMPTY);
        if (!(level.getBlockEntity(pos) instanceof AbstractTileEntityColonyBuilding hut))
        {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            return false;
        }
        hut.setStructurePack(StructurePacks.getStructurePack(pack));
        hut.setBlueprintPath(chemin);
        // Left unset, it is guessed from the hut's facing and the plan comes out turned round, against a house
        hut.setRotationMirror(RotationMirror.NONE);
        final IColony rival = IColonyManager.getInstance().createColony(level, pos, proprietaire(level, ville), nom, pack);
        if (rival == null)
        {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            return false;
        }
        final IBuilding hotel = rival.getBuildingManager().addNewBuilding(hut, level);
        if (hotel != null)
        {
            hotel.setRotationMirror(RotationMirror.NONE);
        }
        // Before the founding event: the tutorial would otherwise follow it as a town of its own
        e.rivale = rival.getID();
        e.centre = pos;
        e.nom = nom;
        e.nivele = false;
        e.batie = false;
        RivaleData.get(level.getServer()).changer();
        IMinecoloniesAPI.getInstance().getEventBus().post(new ColonyCreatedModEvent(rival));
        Tutorial.exempt(rival);
        InterregneMod.LOGGER.info("Rivale du tuto : {} fondée en {} pour {}", nom, pos.toShortString(), ville.getName());
        return true;
    }

    /** The stand-in owner: the same fake player for a given town, so lookups by owner stay stable. */
    private static FakePlayer proprietaire(final ServerLevel level, final IColony ville)
    {
        final UUID id = UUID.nameUUIDFromBytes(("interregne-rivale-" + ville.getID()).getBytes(StandardCharsets.UTF_8));
        final FakePlayer fake = FakePlayerFactory.get(level, new GameProfile(id, "Rivale" + ville.getID()));
        if (!fake.isCreative())
        {
            fake.setGameMode(GameType.CREATIVE);
        }
        return fake;
    }

    private static String nom(final IColony ville)
    {
        final List<String> pris = new ArrayList<>();
        for (final IColony c : IColonyManager.getInstance().getAllColonies())
        {
            pris.add(c.getName());
        }
        for (int i = 0; i < NOMS.length; i++)
        {
            final String nom = NOMS[Math.floorMod(ville.getID() + i, NOMS.length)];
            if (!pris.contains(nom))
            {
                return nom;
            }
        }
        return NOMS[Math.floorMod(ville.getID(), NOMS.length)] + " " + ville.getID();
    }

    /** What a direction is worth: how uneven and how wet its ground is. The lowest wins. */
    private record Note(BlockPos site, double defaut)
    {
    }

    private static final class Recherche
    {
        int essai;
        long depuis = -1;
        @Nullable
        Note moinsPire;
    }

    /** Rings tried one after the other, 18 directions each. */
    private static final int[] DISTANCES = {DISTANCE, DISTANCE + 60, DISTANCE - 50, DISTANCE + 120, DISTANCE + 200};
    private static final int DIRECTIONS = 18;
    /** Ground good enough to take at once. */
    private static final double BON = 3;
    /** Beyond it, the next ring is looked at too. */
    private static final double MAUVAIS = 15;
    /** Half side of the ground read, wall included, and its step (under a chunk: they are all loaded by it). */
    private static final int ETENDUE = 70;
    private static final int MAILLE = 14;
    private static final net.minecraft.server.level.TicketType<net.minecraft.world.level.ChunkPos> TICKET = net.minecraft.server.level.TicketType.create(
      "interregne_rivale", java.util.Comparator.comparingLong(net.minecraft.world.level.ChunkPos::toLong), 100);

    /**
     * A spot about {@link #DISTANCE} blocks from the town, turning by 20° from the direction that leads away from the city:
     * the first even, dry one, otherwise the least bad of the ring, which {@link #niveler} makes flat. Never on anything
     * built, in the city's margin, out of the Empire or near another town. All at once (GameTests).
     */
    @Nullable
    public static BlockPos emplacement(final ServerLevel level, final IColony ville)
    {
        final Recherche r = new Recherche();
        while (r.essai < DISTANCES.length * DIRECTIONS)
        {
            final BlockPos site = essayer(level, ville, r, true);
            if (site != null)
            {
                return site;
            }
        }
        return null;
    }

    /** One step of {@link #emplacement} a pass, without holding the server up while new chunks are made. */
    @Nullable
    private static BlockPos chercher(final ServerLevel level, final IColony ville, final RivaleData.Entree e)
    {
        final Recherche r = RECHERCHES.computeIfAbsent(ville.getID(), id -> new Recherche());
        final BlockPos site = essayer(level, ville, r, false);
        if (site != null)
        {
            RECHERCHES.remove(ville.getID());
        }
        else if (r.essai >= DISTANCES.length * DIRECTIONS)
        {
            InterregneMod.LOGGER.warn("Rivale du tuto : aucun emplacement autour de {}", ville.getName());
            RECHERCHES.remove(ville.getID());
            e.prochain = level.getGameTime() + 1200;
            RivaleData.get(level.getServer()).changer();
        }
        return site;
    }

    @Nullable
    private static BlockPos essayer(final ServerLevel level, final IColony ville, final Recherche r, final boolean toutDeSuite)
    {
        final BlockPos centre = ville.getCenter();
        final CityZone cite = Empire.get(level.getServer()).cityZone();
        double ox = level.getSharedSpawnPos().getX();
        double oz = level.getSharedSpawnPos().getZ();
        if (cite != null)
        {
            final double[] b = cite.bounds();
            ox = (b[0] + b[2]) / 2;
            oz = (b[1] + b[3]) / 2;
        }
        final double base = Math.abs(centre.getX() - ox) + Math.abs(centre.getZ() - oz) < 1 ? 0 : Math.atan2(centre.getZ() - oz, centre.getX() - ox);
        final String dim = level.dimension().location().toString();
        final int distance = DISTANCES[r.essai / DIRECTIONS];
        for (; r.essai < DISTANCES.length * DIRECTIONS && DISTANCES[r.essai / DIRECTIONS] == distance; r.essai++, r.depuis = -1)
        {
            final int k = r.essai % DIRECTIONS;
            final double angle = base + Math.toRadians(20 * ((k + 1) / 2 * (k % 2 == 0 ? -1 : 1)));
            final int x = centre.getX() + (int) Math.round(Math.cos(angle) * distance);
            final int z = centre.getZ() + (int) Math.round(Math.sin(angle) * distance);
            if (cite != null && FondationLimites.refus(cite, dim, x, z, List.of(), Fondation.limites()) != null || procheDUneVille(level, ville, x, z))
            {
                continue;
            }
            if (!toutDeSuite && !charge(level, x, z))
            {
                if (r.depuis < 0)
                {
                    r.depuis = level.getGameTime();
                }
                if (level.getGameTime() - r.depuis < 600)
                {
                    return null;
                }
                continue;
            }
            final Note note = noter(level, x, z);
            if (note != null && note.defaut() <= BON)
            {
                return note.site();
            }
            if (note != null && (r.moinsPire == null || note.defaut() < r.moinsPire.defaut()))
            {
                r.moinsPire = note;
            }
            if (!toutDeSuite && k < DIRECTIONS - 1)
            {
                r.essai++;
                r.depuis = -1;
                return null;
            }
        }
        // The ring is over: the best it had, unless it is mostly water or mountain and another ring is left
        return r.moinsPire != null && (r.moinsPire.defaut() <= MAUVAIS || r.essai >= DISTANCES.length * DIRECTIONS) ? r.moinsPire.site() : null;
    }

    /** Asks for the ground to read; true once it is all there. */
    private static boolean charge(final ServerLevel level, final int x, final int z)
    {
        final net.minecraft.world.level.ChunkPos chunk = new net.minecraft.world.level.ChunkPos(x >> 4, z >> 4);
        final int rayon = (ETENDUE >> 4) + 1;
        level.getChunkSource().addRegionTicket(TICKET, chunk, rayon, chunk);
        for (int cx = chunk.x - rayon; cx <= chunk.x + rayon; cx++)
        {
            for (int cz = chunk.z - rayon; cz <= chunk.z + rayon; cz++)
            {
                if (!level.hasChunk(cx, cz))
                {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean procheDUneVille(final ServerLevel level, final IColony ville, final int x, final int z)
    {
        for (final IColony other : IColonyManager.getInstance().getColonies(level))
        {
            if (other == ville || other.getCenter() == null)
            {
                continue;
            }
            final double dx = other.getCenter().getX() - x;
            final double dz = other.getCenter().getZ() - z;
            if (dx * dx + dz * dz < 200 * 200)
            {
                return true;
            }
        }
        for (final int[] c : new int[][] {{0, 0}, {-RAYON, 0}, {RAYON, 0}, {0, -RAYON}, {0, RAYON}})
        {
            if (IColonyManager.getInstance().getColonyByPosFromWorld(level, new BlockPos(x + c[0], 64, z + c[1])) != null)
            {
                return true;
            }
        }
        return false;
    }

    /** The spot at this column with the ground's height, whatever its worth; null when something is built there. */
    @Nullable
    public static BlockPos site(final ServerLevel level, final int x, final int z)
    {
        final Note note = noter(level, x, z);
        return note == null ? null : note.site();
    }

    /** How good the ground is around this spot, its height included; null when something is built there. */
    @Nullable
    private static Note noter(final ServerLevel level, final int x, final int z)
    {
        final List<Integer> hauteurs = new ArrayList<>();
        int eau = 0;
        for (int dx = -ETENDUE; dx <= ETENDUE; dx += MAILLE)
        {
            for (int dz = -ETENDUE; dz <= ETENDUE; dz += MAILLE)
            {
                level.getChunk(x + dx >> 4, z + dz >> 4);
                final Terrain.Probe probe = Terrain.probe(level, x + dx, z + dz);
                eau += probe.water() ? 1 : 0;
                hauteurs.add(probe.ground());
            }
        }
        for (int dx = -ETENDUE; dx <= ETENDUE; dx++)
        {
            for (int dz = -ETENDUE; dz <= ETENDUE; dz++)
            {
                if (Terrain.probe(level, x + dx, z + dz).blocked())
                {
                    return null;
                }
            }
        }
        hauteurs.sort(null);
        final int milieu = hauteurs.get(hauteurs.size() / 2);
        final double ecart = hauteurs.stream().mapToInt(h -> Math.abs(h - milieu)).average().orElse(0);
        final int pire = Math.max(hauteurs.getLast() - milieu, milieu - hauteurs.getFirst());
        return new Note(new BlockPos(x, milieu, z), ecart + Math.max(0, pire - 8) * 0.25 + eau * 0.25);
    }

    /** The hut's spot for a blueprint centred on {@code site}, whose y is the ground's. */
    private static BlockPos ancre(final BlockPos site, final Blueprint plan)
    {
        final BlockPos offset = plan.getPrimaryBlockOffset();
        return new BlockPos(site.getX() - plan.getSizeX() / 2 + offset.getX(), site.getY() + AncreSol.decalage(plan), site.getZ() - plan.getSizeZ() / 2 + offset.getZ());
    }

    /** A blueprint path at another level: « …/townhall2.blueprint » to « …/townhall1.blueprint ». */
    static String niveau(final String chemin, final int niveau)
    {
        return chemin.replaceFirst("\\d+(\\.blueprint)$", niveau + "$1");
    }

    // --- Building ---

    /** A building of the rival, on the side {@code (dx, dz)} of its town hall. */
    private record Plan(com.minecolonies.api.colony.buildings.registry.BuildingEntry type, String chemin, int dx, int dz)
    {
    }

    /** Its huts and wall stand out of the player's view distance: a site in an unloaded chunk would place nothing and never finish. */
    private static void continuer(final ServerLevel level, final IColony ville, final RivaleData.Entree e)
    {
        final IColony rival = colonie(level, e.rivale);
        if (rival == null)
        {
            return;
        }
        forcer(level, e);
        if (batir(level, ville, rival, e))
        {
            e.batie = true;
            RivaleData.get(level.getServer()).changer();
            if (e.phase == RivaleData.DEFENSE)
            {
                relacher(level, e);
            }
            InterregneMod.LOGGER.info("Rivale du tuto : {} bâtie", e.nom);
        }
    }

    /**
     * One step of the rival's building, a step a call (each site is finished at once): its ground made flat, then its town
     * hall up to level 2, three huts around it, then a free wall. The ground first: made flat afterwards, it left one house at
     * the bottom of a pit and another on a mound (Duncan, 2026-12-26). True once nothing is left to do.
     */
    public static boolean batir(final ServerLevel level, final IColony ville, final IColony rival, final RivaleData.Entree e)
    {
        final long now = level.getGameTime();
        final IBuilding hotel = rival.getBuildingManager().getTownHall();
        if (hotel == null)
        {
            return true;
        }
        if (!e.nivele && !niveler(level, rival, hotel, e))
        {
            return false;
        }
        boolean enCours = false;
        for (final ConstructionManager.SiteView site : ConstructionManager.sitesOf(rival))
        {
            ConstructionManager.finishNow(rival, site.anchor());
            enCours = true;
        }
        if (enCours)
        {
            ATTENTE.remove(rival.getID());
            return false;
        }
        final Long attente = ATTENTE.get(rival.getID());
        if (attente != null && now < attente)
        {
            return false;
        }
        ATTENTE.put(rival.getID(), now + 100);
        if (hotel.getBuildingLevel() < 2)
        {
            InstantBuilder.proceed(rival, WorkOrderBuilding.create(hotel.getBuildingLevel() == 0 ? WorkOrderType.BUILD : WorkOrderType.UPGRADE, hotel), null);
            return false;
        }
        final double[] front = front(ville, rival);
        for (final Plan plan : plans(front))
        {
            final Blueprint dessin = StructurePacks.getBlueprint(STYLE, plan.chemin(), true, level.registryAccess());
            if (dessin == null)
            {
                InterregneMod.LOGGER.error("Rivale du tuto : plan {} {} introuvable", STYLE, plan.chemin());
                continue;
            }
            final BlockPos pos = ancre(aCote(level, hotel, dessin, plan), dessin);
            final IBuilding deja = rival.getBuildingManager().getBuilding(pos);
            if (deja != null && deja.getBuildingLevel() > 0)
            {
                continue;
            }
            final IBuilding hutte = deja != null ? deja : hutte(level, rival, pos, plan);
            if (hutte != null)
            {
                InstantBuilder.proceed(rival, WorkOrderBuilding.create(WorkOrderType.BUILD, hutte), null);
                return false;
            }
        }
        if (WallRegistry.get(level.getServer()).of(rival) == null && MUR_ESSAYE.add(rival.getID()))
        {
            muraille(level, ville, rival, sol(level, hotel), front);
            return false;
        }
        for (final IBuilding b : rival.getBuildingManager().getBuildings().values())
        {
            // The merged barracks digs a trench one block deep along its edge
            final Blueprint dessin = StructurePacks.getBlueprint(STYLE, niveau(b.getBlueprintPath(), b.getBuildingLevel()), true, level.registryAccess());
            if (dessin != null)
            {
                fr.kodistan.interregne.colony.DemolitionSite.reboucher(level, b.getPosition(), dessin);
            }
        }
        // Raising the town hall to level 2 knocks its first torches off: they lay on the floor
        level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
          net.minecraft.world.phys.AABB.encapsulatingFullBlocks(hotel.getCorners().getA(), hotel.getCorners().getB()).inflate(3)).forEach(net.minecraft.world.entity.Entity::discard);
        ATTENTE.remove(rival.getID());
        return true;
    }

    /** Makes the town's ground flat at the height of its town hall, over several seconds; true once done. */
    private static boolean niveler(final ServerLevel level, final IColony rival, final IBuilding hotel, final RivaleData.Entree e)
    {
        if (hotel.getBuildingLevel() == 0 && fr.kodistan.interregne.terrain.TerritoireLisse.actif(level.getServer()))
        {
            final var chantier = NIVELLEMENTS.get(rival.getID());
            if (chantier == null)
            {
                final BlockPos sol = sol(level, hotel);
                final int cx = e.centre.getX() >> 4;
                final int cz = e.centre.getZ() >> 4;
                NIVELLEMENTS.put(rival.getID(), fr.kodistan.interregne.terrain.TerritoireLisse.lancer(level, new fr.kodistan.interregne.terrain.TerritoireLisse.Zone(
                  sol.getX(), sol.getZ(), sol.getY(), cx - RAYON_FORCE << 4, cz - RAYON_FORCE << 4, (cx + RAYON_FORCE << 4) + 15, (cz + RAYON_FORCE << 4) + 15,
                  (x, z) -> {
                      final IColony terre = IColonyManager.getInstance().getColonyByPosFromWorld(level, new BlockPos((x << 4) + 8, 64, (z << 4) + 8));
                      return (terre == null || terre.getID() == rival.getID()) && !fr.kodistan.interregne.cite.CiteGarde.chunkProtege(level, x, z);
                  }, List.of(), PLAT, RAYON, null, -1, true)));
                return false;
            }
            if (!chantier.fini())
            {
                return false;
            }
        }
        NIVELLEMENTS.remove(rival.getID());
        e.nivele = true;
        RivaleData.get(level.getServer()).changer();
        return true;
    }

    /** The middle of the town hall's plot, at the height of the ground it stands on. */
    private static BlockPos sol(final ServerLevel level, final IBuilding hotel)
    {
        final BlockPos p = hotel.getPosition();
        final Blueprint plan = StructurePacks.getBlueprint(STYLE, HOTEL, true, level.registryAccess());
        if (plan == null)
        {
            return p.below();
        }
        final BlockPos offset = plan.getPrimaryBlockOffset();
        return new BlockPos(p.getX() - offset.getX() + plan.getSizeX() / 2, p.getY() - AncreSol.decalage(plan), p.getZ() - offset.getZ() + plan.getSizeZ() / 2);
    }

    /** The middle of a building's plot, {@link #ECART} blocks away from the town hall's on its side. */
    private static BlockPos aCote(final ServerLevel level, final IBuilding hotel, final Blueprint dessin, final Plan plan)
    {
        final BlockPos centre = sol(level, hotel);
        final int ex = (hotel.getCorners().getB().getX() - hotel.getCorners().getA().getX() + 1 + dessin.getSizeX() + 1) / 2 + ECART;
        final int ez = (hotel.getCorners().getB().getZ() - hotel.getCorners().getA().getZ() + 1 + dessin.getSizeZ() + 1) / 2 + ECART;
        return centre.offset(plan.dx() * Math.abs(ex), 0, plan.dz() * Math.abs(ez));
    }

    /**
     * Posts the rival's defenders, back to {@link #DEFENSEURS} at every assault. Called as the player's troops arrive.
     *
     * @param assaillants where those troops gather: uneven ground may send them to the far side, and the guards posted on
     *                    the player's side never met anyone (verif12)
     */
    public static void garnir(final ServerLevel level, final IColony rival, final BlockPos assaillants)
    {
        final double[] f = vers(rival.getCenter(), assaillants);
        BlockPos devant = rival.getCenter();
        for (int d = DEFENSEURS_DEVANT; d == DEFENSEURS_DEVANT || d < 44 && surUnToit(rival, devant); d++)
        {
            devant = rival.getCenter().offset((int) Math.round(f[0] * d), 0, (int) Math.round(f[1] * d));
        }
        final BlockPos poste = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, devant);
        for (int i = Garrison.count(rival, Garrison.LEGIONNAIRE); i < DEFENSEURS; i++)
        {
            final com.minecolonies.api.colony.ICitizenData garde = Garrison.enlistGuest(level.getServer(), rival, Garrison.LEGIONNAIRE, 1);
            if (garde == null)
            {
                InterregneMod.LOGGER.warn("Rivale du tuto : {} n'a pas de caserne, aucun défenseur", rival.getName());
                return;
            }
            if (garde.getWorkBuilding() instanceof com.minecolonies.core.colony.buildings.AbstractBuildingGuards tour)
            {
                fr.kodistan.interregne.garrison.GarrisonStats.pretAuCombat(level.getServer(), rival, garde);
                tour.setGuardPos(poste);
                tour.getSetting(com.minecolonies.core.colony.buildings.AbstractBuildingGuards.GUARD_TASK)
                  .set(com.minecolonies.core.colony.buildings.modules.settings.GuardTaskSetting.GUARD);
            }
        }
        int rang = 0;
        for (final com.minecolonies.api.colony.ICitizenData garde : rival.getCitizenManager().getCitizens())
        {
            final BlockPos place = com.minecolonies.api.util.BlockPosUtil.findAround(level, poste.offset(rang % 2 * 3, 0, rang / 2 * 3), 6, 4,
              com.minecolonies.api.util.BlockPosUtil.SOLID_AIR_POS_SELECTOR);
            rang++;
            if (place != null)
            {
                garde.getEntity().ifPresent(e -> e.teleportTo(place.getX() + 0.5D, place.getY(), place.getZ() + 0.5D));
            }
        }
    }

    /**
     * A troop storming the rival gets the health and the armour of a garrison soldier of its level. MineColonies gives its
     * raiders 10 of health in normal and 5 in easy, where every blow of a guard killed: nine troops dead for no guard
     * (2026-12-29).
     */
    public static void equiper(final AssaultTroop troupe)
    {
        final int arme = troupe instanceof fr.kodistan.interregne.war.EntArcher ? Garrison.ARCHERE : Garrison.LEGIONNAIRE;
        troupe.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Garrison.health(arme, troupe.getTroopLevel()));
        troupe.getAttribute(Attributes.ARMOR).setBaseValue(Garrison.armor(arme, troupe.getTroopLevel()));
        troupe.setHealth(troupe.getMaxHealth());
    }

    private static boolean surUnToit(final IColony rival, final BlockPos pos)
    {
        return rival.getBuildingManager().getBuildings().values().stream().anyMatch(b -> pos.getX() >= b.getCorners().getA().getX() - 1
          && pos.getX() <= b.getCorners().getB().getX() + 1 && pos.getZ() >= b.getCorners().getA().getZ() - 1 && pos.getZ() <= b.getCorners().getB().getZ() + 1);
    }

    /** Unit vector from the rival towards the player's town. */
    private static double[] front(final IColony ville, final IColony rival)
    {
        return vers(rival.getCenter(), ville.getCenter());
    }

    private static double[] vers(final BlockPos de, final BlockPos a)
    {
        final double dx = a.getX() - de.getX();
        final double dz = a.getZ() - de.getZ();
        final double n = Math.max(1, Math.sqrt(dx * dx + dz * dz));
        return new double[] {dx / n, dz / n};
    }

    /** The barracks behind the town hall seen from the player's town, a house on each side: along the grid, never at an angle. */
    private static List<Plan> plans(final double[] f)
    {
        final boolean enX = Math.abs(f[0]) > Math.abs(f[1]);
        final int bx = enX ? -(int) Math.signum(f[0]) : 0;
        final int bz = enX ? 0 : f[1] < 0 ? 1 : -1;
        final var maison = com.minecolonies.api.colony.buildings.ModBuildings.home.get();
        return List.of(new Plan(com.minecolonies.api.colony.buildings.ModBuildings.barracks.get(), "military/barracks1.blueprint", bx, bz),
          new Plan(maison, "fundamentals/residence1.blueprint", bz, bx), new Plan(maison, "fundamentals/residence1.blueprint", -bz, -bx));
    }

    @Nullable
    private static IBuilding hutte(final ServerLevel level, final IColony rival, final BlockPos pos, final Plan plan)
    {
        final BlockState state = plan.type().getBuildingBlock().defaultBlockState();
        level.setBlock(pos, state, Block.UPDATE_ALL);
        state.getBlock().setPlacedBy(level, pos, state, null, ItemStack.EMPTY);
        if (!(level.getBlockEntity(pos) instanceof AbstractTileEntityColonyBuilding hut))
        {
            return null;
        }
        hut.setStructurePack(StructurePacks.getStructurePack(STYLE));
        hut.setBlueprintPath(plan.chemin());
        hut.setRotationMirror(RotationMirror.NONE);
        IBuilding building = rival.getBuildingManager().getBuilding(pos);
        if (building == null)
        {
            building = rival.getBuildingManager().addNewBuilding(hut, level);
        }
        if (building != null)
        {
            building.setStructurePack(STYLE);
            building.setBlueprintPath(plan.chemin());
            building.setRotationMirror(RotationMirror.NONE);
        }
        return building;
    }

    /** An eight-sided wall around the town, its gate on the side facing the player's town; skipped if the ground refuses it. */
    private static void muraille(final ServerLevel level, final IColony ville, final IColony rival, final BlockPos c, final double[] f)
    {
        // The barracks reaches past the smallest wall; a street is left between them
        int r = 46;
        for (final IBuilding b : rival.getBuildingManager().getBuildings().values())
        {
            final BlockPos p = b.getCorners().getA();
            final BlockPos q = b.getCorners().getB();
            for (final int d : new int[] {p.getX() - c.getX(), q.getX() - c.getX(), p.getZ() - c.getZ(), q.getZ() - c.getZ()})
            {
                r = Math.max(r, Math.abs(d) + WallLevels.WIDTH + 4);
            }
        }
        final int large = r + 12;
        for (; r <= large && WallRegistry.get(level.getServer()).of(rival) == null; r += 4)
        {
            // Its corners cut: a square's would stand on the slope around the flat ground
            final int k = r / 2;
            final List<WallTrace.Point> points = new ArrayList<>();
            for (final int[] p : new int[][] {{-k, -r}, {k, -r}, {r, -k}, {r, k}, {k, r}, {-k, r}, {-r, k}, {-r, -k}})
            {
                points.add(new WallTrace.Point(c.getX() + p[0], c.getZ() + p[1]));
            }
            final WallLayout layout = WallLayout.of(points, true, List.of(), WallLevels.of(1), (x, z) -> Terrain.probe(level, x, z), (x, z) -> true);
            final WallTrace.Point porte = porte(layout, c.getX(), c.getZ(), r, f);
            if (porte != null)
            {
                Walls.build(proprietaire(level, ville), rival, new WallBuildPayload(rival.getID(), WallTrace.flat(points), WallTrace.flat(List.of(porte)), true, 1));
            }
        }
        if (WallRegistry.get(level.getServer()).of(rival) == null)
        {
            InterregneMod.LOGGER.warn("Rivale du tuto : muraille refusée pour {}", rival.getName());
        }
    }

    /**
     * The gate on the side of the wall (centre cx, cz, half side r) facing f. A diagonal front lands on a corner,
     * where no gate fits: slide along that edge toward its middle. Null if no cell of that edge takes one.
     */
    static WallTrace.Point porte(final WallLayout layout, final int cx, final int cz, final int r, final double[] f)
    {
        final double k = r / Math.max(Math.abs(f[0]), Math.abs(f[1]));
        final int vx = cx + (int) Math.round(f[0] * k);
        final int vz = cz + (int) Math.round(f[1] * k);
        final boolean bordX = Math.abs(f[0]) >= Math.abs(f[1]);
        for (int pas = 0; pas <= r; pas += 2)
        {
            final WallTrace.Point essai = bordX
              ? new WallTrace.Point(vx, vz + Integer.signum(cz - vz) * Math.min(pas, Math.abs(cz - vz)))
              : new WallTrace.Point(vx + Integer.signum(cx - vx) * Math.min(pas, Math.abs(cx - vx)), vz);
            final WallTrace.Point porte = layout.gateSpot(essai, List.of());
            if (porte != null)
            {
                return porte;
            }
        }
        return null;
    }

    // --- War ---

    private static void declarer(final MinecraftServer server, final IColony rival, final IColony ville)
    {
        final Wars wars = Wars.get(server);
        if (!wars.declaredBy(rival.getID(), ville.getID()))
        {
            wars.end(ville.getID(), rival.getID());
            wars.declare(rival.getID(), ville.getID(), server.overworld().getGameTime() - Diplomacy.noticeTicks() - 1);
        }
    }

    /** The rival's assault on the player's town. */
    public static String attaquer(final ServerLevel level, final IColony ville, final IColony rival, final RivaleData.Entree e)
    {
        final MinecraftServer server = level.getServer();
        declarer(server, rival, ville);
        final BlockPos rally = ralliement(level, ville, rival.getCenter(), 70, 200);
        final String refus = WarAssaults.launch(level, rival, ville, null, legionAttaque(e.defaites), archeresAttaque(e.defaites), rally, false);
        if (refus != null)
        {
            InterregneMod.LOGGER.warn("Rivale du tuto : assaut de {} refusé : {}", rival.getName(), refus);
            e.prochain = level.getGameTime() + APPROCHE_TICKS;
            RivaleData.get(server).changer();
            return refus;
        }
        // Whatever ends it, even a restart: its damage is put right, then he is asked again
        e.pret = false;
        e.aRelever = true;
        RivaleData.get(server).changer();
        for (final AssaultTroop troop : WarAssaults.troopsOf(ville))
        {
            final var health = troop.getAttribute(Attributes.MAX_HEALTH);
            if (health != null)
            {
                health.setBaseValue(Math.max(2, health.getBaseValue() * VIE));
                troop.setHealth(troop.getMaxHealth());
            }
        }
        envoyer(server, ville, e);
        return null;
    }

    /**
     * A loaded, solid spot between {@code min} and {@code max} blocks from {@code town}'s centre towards {@code vers}, out
     * of the town's claim; null if none (the assault then picks its own). A spot no walkable
     * ground leads out of towards the town (a ravine's bottom) only if there is nothing else, and then the highest one:
     * troops that gather down there never climb out.
     */
    @Nullable
    private static BlockPos ralliement(final ServerLevel level, final IColony town, final BlockPos vers, final int min, final int max)
    {
        final BlockPos c = town.getCenter();
        final double dx = vers.getX() - c.getX();
        final double dz = vers.getZ() - c.getZ();
        final double n = Math.max(1, Math.sqrt(dx * dx + dz * dz));
        BlockPos creux = null;
        for (int d = min; d <= max; d += 8)
        {
            final int x = c.getX() + (int) Math.round(dx / n * d);
            final int z = c.getZ() + (int) Math.round(dz / n * d);
            if (!level.hasChunk(x >> 4, z >> 4))
            {
                return creux;
            }
            final BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            final IColony owner = IColonyManager.getInstance().getColonyByPosFromWorld(level, pos);
            if (owner == town || level.getBlockState(pos.below()).liquid())
            {
                continue;
            }
            if (menePlusPres(level, pos, dx / n, dz / n, 24))
            {
                return pos;
            }
            creux = creux == null || pos.getY() > creux.getY() ? pos : creux;
        }
        return creux;
    }

    /**
     * Whether troops can walk {@code avance} blocks from this spot back along {@code ux, uz} (from the town outwards): up one
     * block at a time, down three, no further than 40 blocks aside. A slope passes, the walls of a trench of any width do not.
     */
    private static boolean menePlusPres(final ServerLevel level, final BlockPos pos, final double ux, final double uz, final double avance)
    {
        final Set<Long> vus = new HashSet<>();
        final Deque<BlockPos> file = new ArrayDeque<>();
        vus.add(pos.asLong());
        file.add(pos);
        while (!file.isEmpty())
        {
            final BlockPos ici = file.poll();
            for (final Direction cote : Direction.Plane.HORIZONTAL)
            {
                final int x = ici.getX() + cote.getStepX();
                final int z = ici.getZ() + cote.getStepZ();
                final double fait = -((x - pos.getX()) * ux + (z - pos.getZ()) * uz);
                final double ecart = Math.abs((x - pos.getX()) * uz - (z - pos.getZ()) * ux);
                if (fait < -16 || ecart > 40 || !level.hasChunk(x >> 4, z >> 4))
                {
                    continue;
                }
                final int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (y > ici.getY() + 1 || y < ici.getY() - 3)
                {
                    continue;
                }
                if (fait >= avance)
                {
                    return true;
                }
                final BlockPos la = new BlockPos(x, y, z);
                if (vus.add(la.asLong()))
                {
                    file.add(la);
                }
            }
        }
        return false;
    }

    private static boolean aDesRuines(final ServerLevel level, final IColony ville)
    {
        for (final IBuilding b : ville.getBuildingManager().getBuildings().values())
        {
            if (WarAssaults.isRuined(level, b.getPosition()))
            {
                return true;
            }
        }
        return false;
    }

    /**
     * The tutorial's war costs nothing: what its assaults brought down rises again by itself (Duncan, 2026-12-24). Only
     * after its own assaults: the ruins of a real war are paid as ever.
     */
    private static void relever(final MinecraftServer server, final IColony ville, final RivaleData.Entree e)
    {
        final ServerPlayer present = e.aRelever ? membreProche(server, ville) : null;
        if (present == null || WarAssaults.sweeping() || WarAssaults.hasAssault(ville))
        {
            return;
        }
        WarAssaults.rebuildFree(present, ville);
        if (!aDesRuines(server.overworld(), ville))
        {
            e.aRelever = false;
            RivaleData.get(server).changer();
        }
    }

    /** Soldiers alive in this town. */
    static int soldats(final IColony ville)
    {
        return Garrison.count(ville, Garrison.LEGIONNAIRE) + Garrison.count(ville, Garrison.ARCHERE);
    }

    /** « Je suis prêt », said to the messenger by a member of the town, with a soldier alive. */
    public static void pret(final ServerPlayer player, @Nullable final IColony ville)
    {
        if (ville == null || !Membership.isMember(ville, player.getUUID()))
        {
            return;
        }
        final RivaleData.Entree e = RivaleData.get(player.server).entreeSiPresente(ville.getID());
        if (e == null || e.phase != RivaleData.DEFENSE || e.messager == null || soldats(ville) == 0 || e.aRelever
              || player.blockPosition().distSqr(e.messagerPos) > 16 * 16)
        {
            return;
        }
        e.pret = true;
        e.prochain = 0;
        RivaleData.get(player.server).changer();
        // Only the one who spoke to the messenger had his sword and armour: the others of the town fight too
        for (final ServerPlayer autre : player.serverLevel().players())
        {
            if (autre != player && Membership.isMember(ville, autre.getUUID()) && autre.blockPosition().distSqr(e.messagerPos) <= 64 * 64 && Messager.equiper(autre))
            {
                autre.sendSystemMessage(net.minecraft.network.chat.Component.literal("Le messager t'a donné une épée et une armure en fer."));
            }
        }
    }

    /**
     * Why the rival will not attack this town by itself, or null when its assault is on its way (test command).
     */
    @Nullable
    public static String pourquoiPasDAssaut(final MinecraftServer server, final IColony ville)
    {
        final RivaleData.Entree e = RivaleData.get(server).entreeSiPresente(ville.getID());
        if (Tutorial.entry(server, ville).horsTuto())
        {
            return "Cette ville est hors du tutoriel.";
        }
        if (e != null && e.phase == RivaleData.DETRUITE)
        {
            return "La rivale est déjà vaincue.";
        }
        if (e != null && e.phase == RivaleData.VENGEANCE)
        {
            return "Assaut déjà repoussé : déclare la guerre à " + e.nom + ".";
        }
        if (e == null && !doitCommencer(server, ville))
        {
            return "L'assaut n'est pas ouvert dans le tutoriel de cette ville.";
        }
        if (e != null && e.phase == RivaleData.DEFENSE && e.aRelever)
        {
            return "Ta ville se relève encore : la rivale attend.";
        }
        return membreProche(server, ville) != null ? null : "Rentre à moins de " + PRES + " blocs du centre de ta ville : la rivale t'y attend.";
    }

    @Nullable
    private static ServerPlayer membreProche(final MinecraftServer server, final IColony ville)
    {
        final BlockPos c = ville.getCenter();
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            if (player.level().dimension() == Level.OVERWORLD && Membership.isMember(ville, player.getUUID())
                  && player.blockPosition().distSqr(new BlockPos(c.getX(), player.getBlockY(), c.getZ())) < PRES * PRES)
            {
                return player;
            }
        }
        return null;
    }

    // --- Chunks and deletion ---

    /** Keeps the rival's chunks loaded while the player's troops may fight there with nobody around. */
    private static void forcer(final ServerLevel level, final RivaleData.Entree e)
    {
        if (!e.forces.isEmpty() || e.rivale < 0)
        {
            return;
        }
        final int cx = e.centre.getX() >> 4;
        final int cz = e.centre.getZ() >> 4;
        for (int x = cx - RAYON_FORCE; x <= cx + RAYON_FORCE; x++)
        {
            for (int z = cz - RAYON_FORCE; z <= cz + RAYON_FORCE; z++)
            {
                if (level.setChunkForced(x, z, true))
                {
                    e.forces.add(new long[] {x, z});
                }
            }
        }
        RivaleData.get(level.getServer()).changer();
    }

    private static void relacher(final ServerLevel level, final RivaleData.Entree e)
    {
        for (final long[] chunk : e.forces)
        {
            level.setChunkForced((int) chunk[0], (int) chunk[1], false);
        }
        e.forces.clear();
        RivaleData.get(level.getServer()).changer();
    }

    /**
     * Deletes the rival from MineColonies: no citizen, claim, right or war left. What it built then falls by itself.
     */
    private static void supprimer(final ServerLevel level, final RivaleData.Entree e)
    {
        final IColony rival = colonie(level, e.rivale);
        if (rival != null)
        {
            final MinecraftServer server = level.getServer();
            Wars.get(server).end(e.rivale, e.ville);
            Wars.get(server).end(e.ville, e.rivale);
            raser(level, rival);
            InterregneMod.LOGGER.info("Rivale du tuto : {} supprimée", e.nom);
        }
        ATTENTE.remove(e.rivale);
        MUR_ESSAYE.remove(e.rivale);
        NIVELLEMENTS.remove(e.rivale);
        e.rivale = -1;
    }

    /** The town is gone at once, what it built falls by itself. */
    public static void raser(final ServerLevel level, final IColony rival)
    {
        // A site still open would put its wall back in the registry after the town is gone
        for (final ConstructionManager.SiteView site : ConstructionManager.sitesOf(rival))
        {
            ConstructionManager.finishNow(rival, site.anchor());
        }
        Effondrement.lancer(level, rival);
        final List<BlockPos> huttes = new ArrayList<>(rival.getBuildingManager().getBuildings().keySet());
        IColonyManager.getInstance().deleteColonyByWorld(rival.getID(), false, level);
        for (final BlockPos pos : huttes)
        {
            if (level.getBlockEntity(pos) instanceof AbstractTileEntityColonyBuilding)
            {
                level.removeBlockEntity(pos);
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
    }

    @Nullable
    private static IColony colonie(final ServerLevel level, final int id)
    {
        return id < 0 ? null : IColonyManager.getInstance().getColonyByWorld(id, level);
    }

    // --- Client ---

    /** What the town's members see of their rival. */
    public static RivaleSyncPayload etat(final ServerLevel level, final IColony ville, @Nullable final RivaleData.Entree e)
    {
        if (e == null || e.nom.isEmpty())
        {
            return RivaleSyncPayload.VIDE;
        }
        final boolean attend = e.phase == RivaleData.A_BATIR
                                 || e.phase == RivaleData.DEFENSE && !WarAssaults.hasAssault(ville) && (e.aRelever || e.pret || e.messager == null);
        final int phase = attend && membreProche(level.getServer(), ville) == null
          // Nothing moves until a member stands in the town: the card and its arrow bring him home
          ? RivaleSyncPayload.AUCUNE : switch (e.phase)
        {
            case RivaleData.DEFENSE -> WarAssaults.hasAssault(ville) ? RivaleSyncPayload.ASSAUT
              : e.aRelever ? RivaleSyncPayload.RECONSTRUIRE
              : e.pret || e.messager == null ? RivaleSyncPayload.EN_ROUTE
              : soldats(ville) == 0 ? RivaleSyncPayload.SANS_SOLDAT : RivaleSyncPayload.APPROCHE;
            case RivaleData.VENGEANCE -> RivaleSyncPayload.VENGEANCE;
            case RivaleData.DETRUITE -> RivaleSyncPayload.DETRUITE;
            default -> RivaleSyncPayload.EN_ROUTE;
        };
        return new RivaleSyncPayload(e.nom, e.centre.asLong(), phase, e.messager == null ? 0L : e.messagerPos.asLong());
    }

    private static void envoyer(final MinecraftServer server, final IColony ville, final RivaleData.Entree e)
    {
        final RivaleSyncPayload payload = etat(server.overworld(), ville, e);
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            if (Membership.isMember(ville, player.getUUID()) && !payload.equals(ENVOYE.get(player.getUUID())))
            {
                ENVOYE.put(player.getUUID(), payload);
                PacketDistributor.sendToPlayer(player, payload);
            }
        }
    }

    private static void banniere(final MinecraftServer server, final IColony ville, final String titre, final String sousTitre)
    {
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            if (Membership.isMember(ville, player.getUUID()))
            {
                PacketDistributor.sendToPlayer(player, new BandeauPayload(titre, sousTitre, true));
            }
        }
    }

    /** Test hook: forgets what was sent, so the next pass sends again. */
    public static void oublierEnvois()
    {
        ENVOYE.clear();
        MUR_ESSAYE.clear();
        ATTENTE.clear();
        NIVELLEMENTS.clear();
        RECHERCHES.clear();
    }

    /** Another world opened by the same game has towns of the same ids: its rival had no wall. */
    @SubscribeEvent
    public static void onServerStopped(final net.neoforged.neoforge.event.server.ServerStoppedEvent event)
    {
        oublierEnvois();
    }
}
