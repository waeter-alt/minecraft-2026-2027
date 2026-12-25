package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.RegionalBank;
import fr.kodistan.interregne.economy.RegionalBanks;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.network.OpenRegionalBankPayload;
import fr.kodistan.interregne.network.RegionalBankActionPayload;
import fr.kodistan.interregne.network.TreasurySyncPayload;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The regional bank's window as the playtest of 2026-12-20 met it: opened from where the tutorial opens a building (up to
 * 48 blocks), it is answered instead of « le serveur répond dans un instant » forever; full while its level 2 is being
 * built, it says when the bigger vault is there instead of « améliore la banque »; once built, the very next request
 * shows the bigger vault.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class BanqueRegionaleTests
{
    private static final AtomicInteger NEXT = new AtomicInteger();
    private static final BlockPos BANK = new BlockPos(8, 2, 8);

    private BanqueRegionaleTests()
    {
    }

    private record Ville(MembresTests.Joueur owner, IColony colony, IBuilding bank, List<OpenRegionalBankPayload> recus)
    {
    }

    private static MembresTests.Joueur entre(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final GameProfile profile = new GameProfile(UUID.randomUUID(), "banque_" + NEXT.incrementAndGet());
        final CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        final MembresTests.Joueur player = new MembresTests.Joueur(server, helper.getLevel(), profile, cookie);
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static Ville ville(final GameTestHelper helper, final String name)
    {
        final MembresTests.Joueur owner = entre(helper);
        final IColony colony = AdminTests.town(helper, owner, name, new BlockPos(2, 2, 2));
        final ServerLevel level = helper.getLevel();
        final BlockPos pos = helper.absolutePos(BANK);
        final BlockState state = RegionalBanks.BANK.get().defaultBlockState();
        level.setBlock(pos, state, Block.UPDATE_ALL);
        RegionalBanks.BANK.get().setPlacedBy(level, pos, state, null, ItemStack.EMPTY);
        IBuilding bank = colony.getBuildingManager().getBuilding(pos);
        if (bank == null && level.getBlockEntity(pos) instanceof AbstractTileEntityColonyBuilding entity)
        {
            bank = colony.getBuildingManager().addNewBuilding(entity, level);
        }
        if (bank == null)
        {
            throw new GameTestAssertException("banque non enregistrée");
        }
        bank.setBuildingLevel(1);
        RegionalTreasury.get(level.getServer()).setLevel(colony, 1);
        final List<OpenRegionalBankPayload> recus = new ArrayList<>();
        RegionalBank.envoiPourTest = (p, payload) -> {
            if (p == owner)
            {
                recus.add(payload);
            }
            return true;
        };
        owner.chat.clear();
        return new Ville(owner, colony, bank, recus);
    }

    private static void fin(final GameTestHelper helper, final Ville ville)
    {
        RegionalBank.envoiPourTest = null;
        RegionalBank.chantierPourTest = null;
        if (ville == null)
        {
            return;
        }
        RegionalTreasury.get(helper.getLevel().getServer()).credit(ville.colony(), -RegionalTreasury.get(helper.getLevel().getServer()).balance(ville.colony()));
        IColonyManager.getInstance().deleteColonyByWorld(ville.colony().getID(), false, helper.getLevel());
        if (ville.owner().server.getPlayerList().getPlayer(ville.owner().getUUID()) == ville.owner())
        {
            ville.owner().server.getPlayerList().remove(ville.owner());
        }
    }

    private static IPayloadContext from(final ServerPlayer player)
    {
        return (IPayloadContext) Proxy.newProxyInstance(BanqueRegionaleTests.class.getClassLoader(), new Class<?>[] {IPayloadContext.class}, (proxy, method, args) -> {
            if (method.getName().equals("player"))
            {
                return player;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }

    private static void act(final GameTestHelper helper, final Ville ville, final int action)
    {
        RegionalBank.onAction(new RegionalBankActionPayload(helper.absolutePos(BANK), action, 0), from(ville.owner()));
    }

    private static void loinDe(final GameTestHelper helper, final ServerPlayer player, final int blocs)
    {
        final BlockPos bank = helper.absolutePos(BANK);
        player.teleportTo(bank.getX() + 0.5 + blocs, bank.getY(), bank.getZ() + 0.5);
    }

    private static void ok(final boolean condition, final String what)
    {
        if (!condition)
        {
            throw new GameTestAssertException(what);
        }
    }

    private static String chat(final MembresTests.Joueur player)
    {
        return String.join(" | ", player.chat.stream().map(c -> c.getString()).toList());
    }

    /** Opened 30 blocks away (the tutorial opens a building aimed at up to 48): the window gets its state. */
    @GameTest(template = "empty", batch = "banque_regionale_loin", timeoutTicks = 200)
    public static void ouverteDeLoinRepond(final GameTestHelper helper)
    {
        Ville ville = null;
        try
        {
            ville = ville(helper, "Banque Loin");
            loinDe(helper, ville.owner(), 30);
            act(helper, ville, RegionalBankActionPayload.OPEN);
            ok(ville.recus().size() == 1, "la banque ouverte à 30 blocs répond (reçus : " + ville.recus().size() + ", chat : " + chat(ville.owner()) + ")");
            ok(ville.recus().get(0).upgradeTicks() == -1, "aucun agrandissement en cours");

            // Past 48 blocks: refused, but said
            ville.recus().clear();
            loinDe(helper, ville.owner(), 60);
            act(helper, ville, RegionalBankActionPayload.OPEN);
            ok(ville.recus().isEmpty(), "à 60 blocs, pas de fenêtre");
            ok(chat(ville.owner()).contains("plus de 48 blocs"), "à 60 blocs, le refus est dit : « " + chat(ville.owner()) + " »");
            fin(helper, ville);
            helper.succeed();
        }
        catch (final RuntimeException e)
        {
            fin(helper, ville);
            throw e;
        }
    }

    /** Full while level 2 is being built: the refusal says when the bigger vault comes, not « améliore la banque ». */
    @GameTest(template = "empty", batch = "banque_regionale_plein", timeoutTicks = 200)
    public static void pleinPendantLAgrandissement(final GameTestHelper helper)
    {
        Ville ville = null;
        try
        {
            ville = ville(helper, "Banque Pleine");
            final MinecraftServer server = helper.getLevel().getServer();
            final RegionalTreasury treasury = RegionalTreasury.get(server);
            treasury.credit(ville.colony(), treasury.capacity(ville.colony()));
            ok(treasury.room(ville.colony()) == 0, "le coffre est plein");
            Wallet.give(new PlayerMainInvWrapper(ville.owner().getInventory()), 500, s -> { });
            RegionalBank.chantierPourTest = b -> 600;
            loinDe(helper, ville.owner(), 3);
            act(helper, ville, RegionalBankActionPayload.DEPOSIT);
            final String dit = chat(ville.owner());
            ok(dit.contains("attends l'agrandissement") && dit.contains("30 s"), "le refus annonce l'agrandissement et son temps : « " + dit + " »");
            ok(!dit.contains("améliore la banque"), "pas de « améliore la banque » pendant le chantier : « " + dit + " »");
            ok(ville.recus().size() == 1 && ville.recus().get(0).upgradeTicks() == 600, "la fenêtre reçoit le temps restant du chantier");
            fin(helper, ville);
            helper.succeed();
        }
        catch (final RuntimeException e)
        {
            fin(helper, ville);
            throw e;
        }
    }

    /** The builder raises the bank: the very next request shows the bigger vault, without waiting for the server's tick. */
    @GameTest(template = "empty", batch = "banque_regionale_niveau", timeoutTicks = 200)
    public static void niveauAtteintSeVoitTout(final GameTestHelper helper)
    {
        Ville ville = null;
        try
        {
            ville = ville(helper, "Banque Niveau");
            loinDe(helper, ville.owner(), 3);
            act(helper, ville, RegionalBankActionPayload.OPEN);
            ok(ville.recus().size() == 1 && ville.recus().get(0).capacity() == RegionalTreasury.capacityFor(1), "niveau 1 d'abord");
            ville.bank().setBuildingLevel(2);
            act(helper, ville, RegionalBankActionPayload.OPEN);
            final OpenRegionalBankPayload apres = ville.recus().get(ville.recus().size() - 1);
            ok(apres.level() == 2 && apres.capacity() == RegionalTreasury.capacityFor(2),
              "juste après le chantier, la fenêtre montre le niveau 2 (" + apres.level() + ", " + apres.capacity() + ")");
            fin(helper, ville);
            helper.succeed();
        }
        catch (final RuntimeException e)
        {
            fin(helper, ville);
            throw e;
        }
    }

    /** Named officer in the middle of a session, a player receives the treasury at once, not at its next change. */
    @GameTest(template = "empty", batch = "banque_regionale_nouveau_membre", timeoutTicks = 200)
    public static void nouveauMembreRecoitLeTresor(final GameTestHelper helper)
    {
        final Ville ville = ville(helper, "Banque Membre");
        final MembresTests.Joueur luca = entre(helper);
        RegionalTreasury.get(luca.server).credit(ville.colony(), 500);
        helper.startSequence()
          .thenIdle(45)
          .thenExecute(() -> {
              ok(tresorsRecus(luca, ville.colony()).isEmpty(), "sans droit dans la ville, il ne reçoit rien");
              ville.colony().getPermissions().addPlayer(luca.getGameProfile(), ville.colony().getPermissions().getRankOfficer());
          })
          .thenIdle(45)
          .thenExecute(() -> {
              final List<Long> recus = tresorsRecus(luca, ville.colony());
              ok(recus.equals(List.of(500L)), "nommé officier, il reçoit le Trésor une seule fois : " + recus);
              luca.server.getPlayerList().remove(luca);
              fin(helper, ville);
          })
          .thenSucceed();
    }

    private static List<Long> tresorsRecus(final ServerPlayer player, final IColony colony)
    {
        final List<Long> soldes = new ArrayList<>();
        for (final Object message : ((EmbeddedChannel) player.connection.getConnection().channel()).outboundMessages())
        {
            if (message instanceof ClientboundCustomPayloadPacket packet && packet.payload() instanceof TreasurySyncPayload tresor
                  && tresor.colonyKey().equals(RegionalTreasury.keyOf(colony)))
            {
                soldes.add(tresor.balance());
            }
        }
        return soldes;
    }
}
