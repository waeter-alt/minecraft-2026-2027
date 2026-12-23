package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.economy.RegionalBank;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.network.DiplomacyActionPayload;
import fr.kodistan.interregne.network.MembresAvisPayload;
import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Influence;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.politics.membres.Abandon;
import fr.kodistan.interregne.politics.membres.AbandonData;
import fr.kodistan.interregne.politics.membres.AbandonPaquets;
import fr.kodistan.interregne.politics.membres.Membres;
import fr.kodistan.interregne.politics.membres.MembresData;
import fr.kodistan.interregne.politics.membres.Regles;
import fr.kodistan.interregne.routes.RouteRegistry;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The abandoned town (politics/membres/Abandon, lot 4 of tuto-suite) on real towns and real players: the last member
 * leaves, the town keeps its id and its people, belongs to no one; a stranger opens its town hall (our screen), opens a
 * chest and takes from it, empties the treasury, but neither breaks nor leads; wars, alliances, contracts and Influence
 * are over, roads kept; no war may be declared on it; MineColonies' « fully abandoned » mode stays off; a player without
 * a town claims it (permissions back, huts closed again to others), the leaver may not before 24 h; our data survives
 * a restart. Never a chat line from us.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class AbandonTests
{
    private static final AtomicInteger NEXT = new AtomicInteger();
    private static final AtomicLong NOW = new AtomicLong();
    private static final Map<UUID, List<CustomPacketPayload>> RECUS = new ConcurrentHashMap<>();

    private AbandonTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Set-up (as MembresTests)

    private static MembresTests.Joueur entre(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final GameProfile profile = new GameProfile(UUID.randomUUID(), "abandon_" + NEXT.incrementAndGet());
        final CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        final MembresTests.Joueur player = new MembresTests.Joueur(server, helper.getLevel(), profile, cookie);
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        if (player.gameMode.getGameModeForPlayer() != GameType.SURVIVAL)
        {
            player.setGameMode(GameType.SURVIVAL);
        }
        return player;
    }

    private static void debut()
    {
        NOW.set(1_800_000_000_000L);
        Membres.horloge = NOW::get;
        RECUS.clear();
        Membres.envoiPourTest = (p, payload) -> {
            RECUS.computeIfAbsent(p.getUUID(), k -> new ArrayList<>()).add(payload);
            return true;
        };
    }

    private static void fin(final GameTestHelper helper, final List<MembresTests.Joueur> joueurs, final IColony... villes)
    {
        Membres.horloge = System::currentTimeMillis;
        Membres.envoiPourTest = null;
        final MinecraftServer server = helper.getLevel().getServer();
        for (final IColony ville : villes)
        {
            if (ville != null)
            {
                Wars.get(server).removeColony(ville.getID());
                RouteRegistry.get(server).forgetColony(ville.getID());
                Influence.forget(server, ville.getID());
                AbandonData.get(server).retirer(ville.getID());
                IColonyManager.getInstance().deleteColonyByWorld(ville.getID(), false, helper.getLevel());
            }
        }
        for (final MembresTests.Joueur j : joueurs)
        {
            if (j.server.getPlayerList().getPlayer(j.getUUID()) == j)
            {
                j.server.getPlayerList().remove(j);
            }
        }
    }

    private static IColony ville(final GameTestHelper helper, final MembresTests.Joueur owner, final String name, final int k)
    {
        final IColony colony = AdminTests.town(helper, owner, name, new BlockPos(2 + 18 * k, 2, 2 + 18 * k));
        owner.chat.clear();
        return colony;
    }

    private static void ok(final boolean condition, final String what)
    {
        if (!condition)
        {
            throw new GameTestAssertException(what);
        }
    }

    private static void egal(final Object attendu, final Object obtenu, final String what)
    {
        if (attendu == null ? obtenu != null : !attendu.equals(obtenu))
        {
            throw new GameTestAssertException(what + " : attendu « " + attendu + " », obtenu « " + obtenu + " »");
        }
    }

    private static void sansChat(final List<MembresTests.Joueur> joueurs)
    {
        for (final MembresTests.Joueur j : joueurs)
        {
            // Not messages of this feature: the refusal to a stranger who breaks (MineColonies' or our guard's), the bank's withdrawal line (it predates us)
            final List<net.minecraft.network.chat.Component> notres = j.chat.stream().filter(c -> !c.getString().contains("permission") && !c.getString().equals(Abandon.REFUS_ABANDONNEE) && !c.getString().startsWith("⚖")).toList();
            if (!notres.isEmpty())
            {
                throw new GameTestAssertException(j.getGameProfile().getName() + " a reçu un message dans le chat : " + notres.get(0).getString());
            }
        }
    }

    private static <T> List<T> recus(final ServerPlayer p, final Class<T> type)
    {
        return RECUS.getOrDefault(p.getUUID(), List.of()).stream().filter(type::isInstance).map(type::cast).toList();
    }

    private static BlockHitResult dessus(final BlockPos pos)
    {
        return new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
    }

    private static long porte(final ServerPlayer p)
    {
        return Wallet.value(new PlayerMainInvWrapper(p.getInventory()));
    }

    private static void retirer(final ServerPlayer p, final IColony ville, final long montant) throws ReflectiveOperationException
    {
        final Method withdraw = RegionalBank.class.getDeclaredMethod("withdraw", ServerPlayer.class, IColony.class, long.class);
        withdraw.setAccessible(true);
        withdraw.invoke(null, p, ville, montant);
    }

    private static boolean gerant(final Player p, final IColony ville) throws ReflectiveOperationException
    {
        final Method isManager = RegionalBank.class.getDeclaredMethod("isManager", IColony.class, Player.class);
        isManager.setAccessible(true);
        return (boolean) isManager.invoke(null, ville, p);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Tests

    /** The last member leaves: abandoned town, open to take, closed to break and to lead, its relations over. */
    @GameTest(template = "empty", batch = "abandon_pillage", timeoutTicks = 300)
    public static void abandonPuisPillage(final GameTestHelper helper) throws ReflectiveOperationException
    {
        debut();
        final MinecraftServer server = helper.getLevel().getServer();
        final ServerLevel level = helper.getLevel();
        final MembresTests.Joueur a = entre(helper);
        final MembresTests.Joueur b = entre(helper);
        final MembresTests.Joueur o = entre(helper);
        IColony ville = null;
        IColony autre = null;
        try
        {
            ville = ville(helper, a, "Abandon Pillage", 0);
            autre = ville(helper, o, "Abandon Voisine", 2);
            final int id = ville.getID();
            ville.getCitizenManager().createAndRegisterCivilianData();
            final int habitants = ville.getCitizenManager().getCurrentCitizenCount();
            ok(habitants >= 1, "un habitant inscrit avant l'abandon");
            RegionalTreasury.get(server).credit(ville, 500);
            final long tresor = RegionalTreasury.get(server).balance(ville);
            ok(tresor >= 500, "le trésor est garni");
            Influence.add(server, id, 120, "test abandon");
            Wars.get(server).declare(autre.getID(), id, level.getGameTime());
            Alliances.get(server).doPropose(id, autre.getID());
            Alliances.get(server).doAccept(autre.getID(), id);
            RouteRegistry.get(server).linkColonies(id, autre.getID());
            // A chest and a stone in the town; the test area's barrier ceiling is taken off above the chest (a chest
            // under a solid block does not open)
            final BlockPos coffre = helper.absolutePos(new BlockPos(5, 1, 2));
            final BlockPos pierre = pierre(helper);
            level.setBlock(coffre.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(coffre, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(pierre, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            ((ChestBlockEntity) level.getBlockEntity(coffre)).setItem(0, new ItemStack(Items.DIAMOND, 3));
            egal(id, IColonyManager.getInstance().getIColony(level, coffre) == null ? -1 : IColonyManager.getInstance().getIColony(level, coffre).getID(),
              "le coffre est dans la ville");

            // Before: the stranger is turned away
            ok(!ville.getPermissions().hasPermission(b, Action.ACCESS_HUTS), "avant l'abandon, un inconnu n'ouvre pas les huttes");
            // At war, a member may not leave (refused by Membres.quitter): the abandon itself is applied here, to check
            // that it ends the war
            egal(Regles.GUERRE, Membres.quitter(a), "pas de départ pendant une guerre");
            Abandon.abandonner(server, ville, a.getUUID());

            ok(Abandon.abandonnee(ville) && Membres.abandonnee(ville), "la ville est abandonnée");
            final IColony meme = IColonyManager.getInstance().getColonyByWorld(id, level);
            ok(meme != null && meme.getID() == id, "la ville garde son numéro");
            ok(meme.getCitizenManager().getCurrentCitizenCount() >= 1, "la population reste");
            egal(Membership.ABANDONED_OWNER, ville.getPermissions().getOwnerName(), "propriétaire technique");
            ok(Membership.members(ville).isEmpty(), "plus aucun membre");
            ok(Membership.colonyOf(server, a.getUUID()) == null, "A n'a plus de ville");
            ok(MembresData.get(server).attenteFin(a.getUUID()) == NOW.get() + Regles.ATTENTE, "A attend 24 h");
            ok(recus(a, MembresAvisPayload.class).stream().anyMatch(v -> v.titre().equals("Abandon Pillage est abandonnée")
                                                                        && v.detail().equals("Dans 24 h, tu pourras fonder ou rejoindre une ville.")), "avis à A");
            // Relations over, roads kept
            egal(0L, Influence.get(server, id), "Influence perdue");
            ok(Wars.get(server).all().stream().noneMatch(w -> w.attacker() == id || w.defender() == id), "plus de guerre");
            ok(!Alliances.get(server).areAllied(id, autre.getID()), "plus d'alliance");
            ok(!Contracts.get(server).colonyIds().contains(id), "plus de contrat");
            ok(RouteRegistry.get(server).colonyIds().contains(id), "les routes restent");
            // No war, no alliance with it
            final String guerre = Diplomacy.apply(o, autre, ville, DiplomacyActionPayload.DECLARE_WAR);
            ok(guerre != null && guerre.contains("abandonnée"), "déclaration de guerre refusée : " + guerre);
            ok(!Wars.get(server).between(id, autre.getID()), "aucune guerre déclarée");
            ok(Diplomacy.apply(o, autre, ville, DiplomacyActionPayload.PROPOSE) != null, "alliance refusée");

            // Permissions: take, never break nor lead
            final IPermissions perms = ville.getPermissions();
            for (final Action act : List.of(Action.ACCESS_HUTS, Action.OPEN_CONTAINER, Action.RIGHTCLICK_BLOCK, Action.PICKUP_ITEM))
            {
                ok(perms.hasPermission(b, act), "un inconnu peut " + act);
            }
            for (final Action act : List.of(Action.BREAK_HUTS, Action.BREAK_BLOCKS, Action.PLACE_BLOCKS, Action.PLACE_HUTS, Action.MANAGE_HUTS, Action.EDIT_PERMISSIONS))
            {
                ok(!perms.hasPermission(b, act), "un inconnu ne peut pas " + act);
            }
            ok(!perms.hasPermission(perms.getRankHostile(), Action.GUARDS_ATTACK), "les gardes n'attaquent plus les hostiles");
            ok(!Membership.isMember(ville, b.getUUID()), "B n'est pas membre");

            // The town hall: our screen, not MineColonies' refusal
            final BlockPos hdv = helper.absolutePos(new BlockPos(2, 2, 2));
            b.gameMode.useItemOn(b, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, dessus(hdv));
            final List<AbandonPaquets.Ouvrir> ecrans = recus(b, AbandonPaquets.Ouvrir.class);
            ok(!ecrans.isEmpty(), "l'hôtel de ville ouvre l'écran de la ville abandonnée");
            egal("", ecrans.get(0).refus(), "B sans ville peut revendiquer");
            egal(id, ecrans.get(0).ville(), "écran de la bonne ville");

            // A chest: opened, emptied. B logs in at the world spawn, millions of blocks from the test area: he is put
            // beside the chest, within reach, as a real player would be
            b.moveTo(coffre.getX() + 0.5, coffre.getY(), coffre.getZ() - 1.5, 0F, 0F);
            final InteractionResult clic = b.gameMode.useItemOn(b, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, dessus(coffre));
            ok(b.containerMenu instanceof ChestMenu, "le coffre s'ouvre pour un inconnu (" + clic + ", " + b.containerMenu.getClass().getSimpleName()
                                                      + ", au-dessus : " + level.getBlockState(coffre.above()) + ")");
            b.containerMenu.clicked(0, 0, ClickType.QUICK_MOVE, b);
            ok(b.getInventory().countItem(Items.DIAMOND) == 3, "B a pris les diamants");
            b.closeContainer();

            // A block: not broken
            ok(!b.gameMode.destroyBlock(pierre(helper)), "un inconnu ne casse rien");
            ok(level.getBlockState(pierre(helper)).is(Blocks.STONE), "la pierre est toujours là");
            ok(!b.gameMode.destroyBlock(hdv), "un inconnu ne casse pas l'hôtel de ville");

            // The treasury: anyone's to empty
            ok(gerant(b, ville), "B peut retirer le trésor");
            final long avant = porte(b);
            retirer(b, ville, 500);
            egal(avant + 500, porte(b), "B porte les 500 couronnes");
            egal(tresor - 500, RegionalTreasury.get(server).balance(ville), "trésor vidé d'autant");

            // MineColonies' « fully abandoned » mode, turned on by a removed player, is turned off again
            perms.addPlayer(UUID.randomUUID(), "ami_de_passage", perms.getRankFriend());
            perms.getPlayers().keySet().stream().filter(u -> !u.equals(perms.getOwner())).toList().forEach(perms::removePlayer);
            Abandon.verifier(server);
            ok(!perms.hasPermission(b, Action.BREAK_HUTS), "après vérification, toujours aucune casse de hutte");
            sansChat(List.of(a, b));
            helper.succeed();
        }
        finally
        {
            fin(helper, List.of(a, b, o), ville, autre);
        }
    }

    private static BlockPos pierre(final GameTestHelper helper)
    {
        return helper.absolutePos(new BlockPos(6, 1, 2));
    }

    /** Claiming: the leaver waits, a member of another town may not, a player without a town may; then it is his. */
    @GameTest(template = "empty", batch = "abandon_revendiquer", timeoutTicks = 300)
    public static void revendication(final GameTestHelper helper)
    {
        debut();
        final MinecraftServer server = helper.getLevel().getServer();
        final MembresTests.Joueur a = entre(helper);
        final MembresTests.Joueur b = entre(helper);
        final MembresTests.Joueur c = entre(helper);
        final MembresTests.Joueur o = entre(helper);
        IColony ville = null;
        IColony autre = null;
        try
        {
            ville = ville(helper, a, "Abandon Reprise", 0);
            autre = ville(helper, o, "Abandon Autre", 2);
            final int id = ville.getID();
            final IPermissions perms = ville.getPermissions();
            final long neutreAvant = perms.getRankNeutral().getPermissions();
            final long hostileAvant = perms.getRankHostile().getPermissions();
            ok(Membres.quitter(a) == null, "le dernier membre part");
            ok(Abandon.abandonnee(ville), "abandonnée");

            // The leaver: 24 h; the member of another town: no; a stranger without a town: yes
            final String attente = Abandon.revendiquer(a, id);
            ok(attente != null && attente.startsWith("Tu pourras fonder ou rejoindre une ville dans"), "A attend 24 h : " + attente);
            egal(Regles.DEJA_MEMBRE, Abandon.revendiquer(o, id), "O a déjà une ville");
            ok(Abandon.revendiquer(b, id) == null, "B revendique");

            ok(!Abandon.abandonnee(ville), "plus abandonnée");
            egal(id, Membership.colonyOf(server, b.getUUID()) == null ? -1 : Membership.colonyOf(server, b.getUUID()).getID(), "B dirige la ville");
            egal(List.of(b.getUUID()), Membership.members(ville).stream().map(m -> m.getID()).toList(), "B, seul membre");
            egal(b.getUUID(), perms.getOwner(), "B, propriétaire technique");
            egal(neutreAvant, perms.getRankNeutral().getPermissions(), "rang Neutre restauré");
            egal(hostileAvant, perms.getRankHostile().getPermissions(), "rang Hostile restauré");
            ok(!perms.hasPermission(c, Action.ACCESS_HUTS), "les huttes se referment aux autres");
            ok(!perms.hasPermission(c, Action.OPEN_CONTAINER) || !perms.hasPermission(c, Action.ACCESS_HUTS), "les coffres aussi");
            ok(recus(b, MembresAvisPayload.class).stream().anyMatch(v -> v.titre().equals("Abandon Reprise est à toi")), "avis à B");
            ok(!AbandonData.get(server).abandonnee(id), "nos données l'oublient");
            egal(Abandon.PAS_ABANDONNEE, Abandon.revendiquer(c, id), "C ne peut plus la revendiquer");

            // After 24 h, the leaver may found or join again
            NOW.addAndGet(Regles.ATTENTE + 1000);
            ok(Membres.refusFondation(a) == null, "A peut fonder après 24 h");
            sansChat(List.of(a, b, c));
            helper.succeed();
        }
        finally
        {
            fin(helper, List.of(a, b, c, o), ville, autre);
        }
    }

    /** Our data written and read back as a restart does: same towns, same saved flags. */
    /**
     * The 5 s gap (pré-test 2026-12-22): a player removed from the abandoned town turns MineColonies' « fully abandoned »
     * mode back on until the next check; a stranger who breaks a hut in that window is refused all the same.
     */
    @GameTest(template = "empty", batch = "abandon_trou", timeoutTicks = 300)
    public static void casseRefuseeJusteApresLeDepart(final GameTestHelper helper)
    {
        debut();
        final ServerLevel level = helper.getLevel();
        final MembresTests.Joueur a = entre(helper);
        final MembresTests.Joueur b = entre(helper);
        IColony ville = null;
        try
        {
            ville = ville(helper, a, "Abandon Trou", 3);
            final IPermissions perms = ville.getPermissions();
            ok(Membres.quitter(a) == null, "le dernier membre part");
            ok(Abandon.abandonnee(ville), "la ville est abandonnée");
            // MineColonies removes a player (a visitor given a rank, then taken off): its « fully abandoned » mode is back on, no check has run yet
            perms.addPlayer(UUID.randomUUID(), "visiteur_de_passage", perms.getRankFriend());
            perms.getPlayers().keySet().stream().filter(u -> !u.equals(perms.getOwner())).toList().forEach(perms::removePlayer);
            final BlockPos hdv = helper.absolutePos(new BlockPos(2 + 18 * 3, 2, 2 + 18 * 3));
            b.moveTo(hdv.getX() + 0.5, hdv.getY(), hdv.getZ() - 1.5, 0F, 0F);
            final BlockState hutte = level.getBlockState(hdv);
            final BlockPos bloc = hdv.offset(3, -1, 0);
            level.setBlock(bloc, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            final String droits = "BREAK_HUTS=" + perms.hasPermission(b, Action.BREAK_HUTS) + ", BREAK_BLOCKS=" + perms.hasPermission(b, Action.BREAK_BLOCKS);
            ok(!b.gameMode.destroyBlock(bloc), "un inconnu casse un bloc juste après le départ du dernier membre (" + droits + ")");
            ok(level.getBlockState(bloc).is(Blocks.STONE), "le bloc a disparu");
            ok(!b.gameMode.destroyBlock(hdv), "un inconnu casse l'hôtel de ville juste après le départ du dernier membre (" + droits + ")");
            egal(hutte.getBlock(), level.getBlockState(hdv).getBlock(), "l'hôtel de ville est toujours là");
            helper.succeed();
        }
        finally
        {
            fin(helper, List.of(a, b), ville);
        }
    }

    @GameTest(template = "empty", batch = "abandon_redemarrage", timeoutTicks = 300)
    public static void redemarrage(final GameTestHelper helper)
    {
        debut();
        final MinecraftServer server = helper.getLevel().getServer();
        final MembresTests.Joueur a = entre(helper);
        IColony ville = null;
        try
        {
            ville = ville(helper, a, "Abandon Relu", 1);
            ok(Membres.quitter(a) == null, "le dernier membre part");
            final AbandonData data = AbandonData.get(server);
            final AbandonData relue = AbandonData.relire(data);
            egal(data.ids(), relue.ids(), "mêmes villes abandonnées");
            egal(data.ville(ville.getID()), relue.ville(ville.getID()), "mêmes droits gardés");
            egal("Abandon Relu", relue.ville(ville.getID()).nom(), "nom gardé");
            helper.succeed();
        }
        finally
        {
            fin(helper, List.of(a), ville);
        }
    }
}
