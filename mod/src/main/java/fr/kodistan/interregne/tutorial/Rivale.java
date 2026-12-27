package fr.kodistan.interregne.tutorial;

import fr.kodistan.interregne.terrain.AncreSol;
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
 * and takes its town hall. The town is then deleted from MineColonies and its blocks stay as ruins.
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
    /** Delay between the town hall taken and the town's deletion (the ruins' sweep runs meanwhile). */
    private static final int SUPPRESSION_TICKS = 45 * 20;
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
     * Legionnaires waiting for the player's assault, between its gate and its town hall: guards of the first level without
     * armour (GarrisonStats). Measured on 60 simulated fights (2026-12-25): the nine offered troops lose alone and win with a
     * player who fights; with weaker guards they won without him, with an armour and a turret they lost with him.
     */
    public static final int DEFENSEURS = 4;
    /** How far in front of its town hall they stand. */
    private static final int DEFENSEURS_DEVANT = 20;
    /** Chunk radius forced around the rival while the player's troops may fight there. */
    private static final int RAYON_FORCE = 4;

    private static final String[] NOMS = {"Morteval", "Grisemont", "Corbière", "Malbourg", "Noirval", "Sombreval"};

    /** Construction step waiting for a blueprint (game time), per rival id: memory only, a restart just retries. */
    private static final Map<Integer, Long> ATTENTE = new HashMap<>();
    /** Last phase sent to each player, to send only changes. */
    private static final Map<UUID, RivaleSyncPayload> ENVOYE = new HashMap<>();
    /** Rivals whose wall was already tried this session. */
    private static final java.util.Set<Integer> MUR_ESSAYE = new java.util.HashSet<>();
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
            prise.prochain = now + SUPPRESSION_TICKS;
            data.changer();
            // Whatever the way here (an admin's war), a rival gone attacks no more: its assault counts as repelled
            Tutorial.onGuerre(winner, null, Parcours.REPOUSSE);
            Tutorial.onGuerre(winner, null, Parcours.CONQUETE);
            envoyer(server, winner, prise);
        }
    }

    /** {@code AdminTutorial.skip}: the town leaves the tutorial, its rival goes (blocks kept). */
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
                    if (!fonder(level, ville, e))
                    {
                        // No spot found: tried again in a minute
                        e.prochain = now + 1200;
                        data.changer();
                        return;
                    }
                }
                final IColony rival = colonie(level, e.rivale);
                if (rival == null)
                {
                    e.rivale = -1;
                    data.changer();
                    return;
                }
                // Its huts and wall stand up to 64 blocks from its town hall, out of the player's view distance: a site
                // in an unloaded chunk would place nothing and never finish
                forcer(level, e);
                if (batir(level, ville, rival, e))
                {
                    relacher(level, e);
                    e.phase = RivaleData.DEFENSE;
                    e.pret = false;
                    e.prochain = 0;
                    data.changer();
                }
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
                if (rival != null && now >= e.prochain && !WarAssaults.hasAssault(rival))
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
        final IBuilding hotel = ville.getBuildingManager().getTownHall();
        if (hotel == null)
        {
            return false;
        }
        final BlockPos site = emplacement(level, ville);
        if (site == null)
        {
            InterregneMod.LOGGER.warn("Rivale du tuto : aucun emplacement autour de {}", ville.getName());
            return false;
        }
        final String nom = nom(ville);
        final String pack = hotel.getStructurePack();
        final String chemin = niveau(hotel.getBlueprintPath(), 1);
        final Blueprint plan = StructurePacks.getBlueprint(pack, chemin, true, level.registryAccess());
        final BlockPos pos = plan == null ? site : ancre(level, site, plan);
        final BlockState state = hotel.getBuildingType().getBuildingBlock().defaultBlockState();
        level.setBlock(pos, state, Block.UPDATE_ALL);
        state.getBlock().setPlacedBy(level, pos, state, null, ItemStack.EMPTY);
        if (!(level.getBlockEntity(pos) instanceof AbstractTileEntityColonyBuilding hut))
        {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            return false;
        }
        hut.setStructurePack(StructurePacks.getStructurePack(pack));
        hut.setBlueprintPath(chemin);
        final IColony rival = IColonyManager.getInstance().createColony(level, pos, proprietaire(level, ville), nom, pack);
        if (rival == null)
        {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            return false;
        }
        rival.getBuildingManager().addNewBuilding(hut, level);
        // Before the founding event: the tutorial would otherwise follow it as a town of its own
        e.rivale = rival.getID();
        e.centre = pos;
        e.nom = nom;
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

    /**
     * A spot {@link #DISTANCE} blocks from the town, turning by 20° from the direction that leads away from the city until
     * the ground is dry, inside the Empire, out of the city's margin and of every town.
     */
    @Nullable
    public static BlockPos emplacement(final ServerLevel level, final IColony ville)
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
        double base = Math.atan2(centre.getZ() - oz, centre.getX() - ox);
        if (Math.abs(centre.getX() - ox) + Math.abs(centre.getZ() - oz) < 1)
        {
            base = 0;
        }
        final String dim = level.dimension().location().toString();
        for (int k = 0; k < 18; k++)
        {
            final int pas = (k + 1) / 2 * (k % 2 == 0 ? -1 : 1);
            final double angle = base + Math.toRadians(20 * pas);
            final int x = centre.getX() + (int) Math.round(Math.cos(angle) * DISTANCE);
            final int z = centre.getZ() + (int) Math.round(Math.sin(angle) * DISTANCE);
            if (cite != null && FondationLimites.refus(cite, dim, x, z, List.of(), Fondation.limites()) != null)
            {
                continue;
            }
            if (procheDUneVille(level, ville, x, z) || !solFerme(level, x, z))
            {
                continue;
            }
            return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
        }
        return null;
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
        return IColonyManager.getInstance().getColonyByPosFromWorld(level, new BlockPos(x, 64, z)) != null;
    }

    /** Dry and gentle ground on a 7 × 7 grid 64 blocks wide around the spot (generates the chunks). */
    private static boolean solFerme(final ServerLevel level, final int x, final int z)
    {
        int eau = 0;
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (int i = -3; i <= 3; i++)
        {
            for (int j = -3; j <= 3; j++)
            {
                final int px = x + i * 10;
                final int pz = z + j * 10;
                level.getChunk(px >> 4, pz >> 4);
                final Terrain.Probe probe = Terrain.probe(level, px, pz);
                if (probe.water())
                {
                    eau++;
                }
                min = Math.min(min, probe.ground());
                max = Math.max(max, probe.ground());
            }
        }
        return eau <= 4 && max - min <= 12;
    }

    /** The hut's spot for a blueprint centred on {@code site}, standing on the ground there. */
    private static BlockPos ancre(final ServerLevel level, final BlockPos site, final Blueprint plan)
    {
        final BlockPos offset = plan.getPrimaryBlockOffset();
        final int x = site.getX() - plan.getSizeX() / 2 + offset.getX();
        final int z = site.getZ() - plan.getSizeZ() / 2 + offset.getZ();
        level.getChunk(x >> 4, z >> 4);
        final int ground = Terrain.probe(level, site.getX(), site.getZ()).ground();
        return new BlockPos(x, ground + AncreSol.decalage(plan), z);
    }

    /** A blueprint path at another level: « …/townhall2.blueprint » to « …/townhall1.blueprint ». */
    static String niveau(final String chemin, final int niveau)
    {
        return chemin.replaceFirst("\\d+(\\.blueprint)$", niveau + "$1");
    }

    // --- Building ---

    private record Plan(String type, int dx, int dz, int niveau)
    {
    }

    /**
     * One step of the rival's building, a step a call (each site is finished at once): its town hall up to level 2, three
     * huts copied from the player's own town around it, then a free wall. True once nothing is left to do.
     */
    public static boolean batir(final ServerLevel level, final IColony ville, final IColony rival, final RivaleData.Entree e)
    {
        final long now = level.getGameTime();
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
        final IBuilding hotel = rival.getBuildingManager().getTownHall();
        if (hotel == null)
        {
            return true;
        }
        if (hotel.getBuildingLevel() < 2)
        {
            InstantBuilder.proceed(rival, WorkOrderBuilding.create(hotel.getBuildingLevel() == 0 ? WorkOrderType.BUILD : WorkOrderType.UPGRADE, hotel), null);
            return false;
        }
        final double[] front = front(ville, rival);
        for (final Plan plan : plans(front))
        {
            final IBuilding modele = modele(ville, plan.type());
            // Without a barracks it would have no defender: built from the town hall's style when the player has pulled his down
            final boolean sans = modele == null && "barracks".equals(plan.type());
            if (modele == null && !sans)
            {
                continue;
            }
            final com.minecolonies.api.colony.buildings.registry.BuildingEntry type = sans
              ? com.minecolonies.api.colony.buildings.ModBuildings.barracks.get() : modele.getBuildingType();
            final BlockPos site = rival.getCenter().offset(plan.dx(), 0, plan.dz());
            if (rival.getBuildingManager().getBuildings().values().stream().anyMatch(b -> b.getBuildingType() == type
                  && b.getPosition().distManhattan(site) < 40))
            {
                continue;
            }
            IBuilding hutte = hutte(level, rival, site, type, sans ? hotel.getStructurePack() : modele.getStructurePack(),
              sans ? "military/barracks1.blueprint" : modele.getBlueprintPath());
            if (hutte == null && sans)
            {
                hutte = hutte(level, rival, site, type, hotel.getStructurePack(), "military/alternative/barracks1.blueprint");
            }
            if (hutte != null)
            {
                InstantBuilder.proceed(rival, WorkOrderBuilding.create(WorkOrderType.BUILD, hutte), null);
                return false;
            }
        }
        if (WallRegistry.get(level.getServer()).of(rival) == null && MUR_ESSAYE.add(rival.getID()))
        {
            muraille(level, ville, rival, front);
            return false;
        }
        ATTENTE.remove(rival.getID());
        return true;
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
        final BlockPos devant = rival.getCenter().offset((int) Math.round(f[0] * DEFENSEURS_DEVANT), 0, (int) Math.round(f[1] * DEFENSEURS_DEVANT));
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

    /** The barracks behind the town hall, two houses on its sides. */
    private static List<Plan> plans(final double[] f)
    {
        final double[] s = {-f[1], f[0]};
        return List.of(new Plan("barracks", (int) Math.round(-f[0] * 30), (int) Math.round(-f[1] * 30), 1),
          new Plan("residence", (int) Math.round(s[0] * 30), (int) Math.round(s[1] * 30), 1),
          new Plan("residence", (int) Math.round(-s[0] * 30), (int) Math.round(-s[1] * 30), 1));
    }

    /** One of the player's buildings of this type, whose style and blueprint the rival copies. */
    @Nullable
    private static IBuilding modele(final IColony ville, final String type)
    {
        for (final IBuilding b : ville.getBuildingManager().getBuildings().values())
        {
            if (b.getBuildingType().getRegistryName().getPath().equals(type) && b.getStructurePack() != null && b.getBlueprintPath() != null)
            {
                return b;
            }
        }
        return null;
    }

    @Nullable
    private static IBuilding hutte(final ServerLevel level, final IColony rival, final BlockPos site,
      final com.minecolonies.api.colony.buildings.registry.BuildingEntry type, final String pack, final String modele)
    {
        final String chemin = niveau(modele, 1);
        final Blueprint plan = StructurePacks.getBlueprint(pack, chemin, true, level.registryAccess());
        if (plan == null)
        {
            return null;
        }
        final BlockPos pos = ancre(level, site, plan);
        final BlockState state = type.getBuildingBlock().defaultBlockState();
        level.setBlock(pos, state, Block.UPDATE_ALL);
        state.getBlock().setPlacedBy(level, pos, state, null, ItemStack.EMPTY);
        if (!(level.getBlockEntity(pos) instanceof AbstractTileEntityColonyBuilding hut))
        {
            return null;
        }
        hut.setStructurePack(StructurePacks.getStructurePack(pack));
        hut.setBlueprintPath(chemin);
        IBuilding building = rival.getBuildingManager().getBuilding(pos);
        if (building == null)
        {
            building = rival.getBuildingManager().addNewBuilding(hut, level);
        }
        if (building != null)
        {
            building.setStructurePack(pack);
            building.setBlueprintPath(chemin);
        }
        return building;
    }

    /** A square wall around the town, its gate on the side facing the player's town; skipped if the ground refuses it. */
    private static void muraille(final ServerLevel level, final IColony ville, final IColony rival, final double[] f)
    {
        final BlockPos c = rival.getCenter();
        // Its huts copy the player's: a large barracks reaches past the smallest square, which then crossed it and was refused
        int r = 46;
        for (final IBuilding b : rival.getBuildingManager().getBuildings().values())
        {
            final BlockPos p = b.getCorners().getA();
            final BlockPos q = b.getCorners().getB();
            for (final int d : new int[] {p.getX() - c.getX(), q.getX() - c.getX(), p.getZ() - c.getZ(), q.getZ() - c.getZ()})
            {
                r = Math.max(r, Math.abs(d) + WallLevels.WIDTH);
            }
        }
        final int large = r + 12;
        for (; r <= large && WallRegistry.get(level.getServer()).of(rival) == null; r += 4)
        {
            final List<WallTrace.Point> points = List.of(new WallTrace.Point(c.getX() - r, c.getZ() - r), new WallTrace.Point(c.getX() + r, c.getZ() - r),
              new WallTrace.Point(c.getX() + r, c.getZ() + r), new WallTrace.Point(c.getX() - r, c.getZ() + r));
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
     * The gate on the side of the square wall (centre cx, cz, half side r) facing f. A diagonal front lands on a corner,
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
     * Deletes the rival from MineColonies, its blocks kept: no citizen, claim or war left, only ruins. Its hut blocks
     * become cobblestone (a hut block with no town has no window to open).
     */
    private static void supprimer(final ServerLevel level, final RivaleData.Entree e)
    {
        final IColony rival = colonie(level, e.rivale);
        if (rival != null)
        {
            final List<BlockPos> huttes = new ArrayList<>(rival.getBuildingManager().getBuildings().keySet());
            final MinecraftServer server = level.getServer();
            Wars.get(server).end(e.rivale, e.ville);
            Wars.get(server).end(e.ville, e.rivale);
            IColonyManager.getInstance().deleteColonyByWorld(rival.getID(), false, level);
            // MineColonies takes its hut blocks with the town: a block of rubble stands in each one's place
            for (final BlockPos pos : huttes)
            {
                if (level.getBlockEntity(pos) instanceof AbstractTileEntityColonyBuilding)
                {
                    level.removeBlockEntity(pos);
                }
                if (level.getBlockEntity(pos) == null && (level.getBlockState(pos).isAir() || level.getBlockState(pos).getBlock()
                  instanceof com.minecolonies.api.blocks.AbstractBlockHut<?>))
                {
                    level.setBlock(pos, Blocks.MOSSY_COBBLESTONE.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
            InterregneMod.LOGGER.info("Rivale du tuto : {} supprimée, ruines gardées", e.nom);
        }
        ATTENTE.remove(e.rivale);
        MUR_ESSAYE.remove(e.rivale);
        e.rivale = -1;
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
    }
}
