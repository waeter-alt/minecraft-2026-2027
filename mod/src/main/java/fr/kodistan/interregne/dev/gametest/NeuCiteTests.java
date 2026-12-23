package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.politics.Empire;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.inventory.LecternMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Second review of pretest-complet (NEU) in the city's lands: the decor's anvils last, a lectern reads but keeps its book,
 * a player's own boat is his to break. Same set-up as CiteGardeTests: a small city far from everything, set and put back
 * within the tick.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class NeuCiteTests
{
    private static final String OW = "minecraft:overworld";
    private static final BlockPos B = new BlockPos(12_000, 200, -12_600);
    private static final int HALF = 8;
    private static final BlockPos DEHORS = B.offset(400, 0, 0);

    private NeuCiteTests()
    {
    }

    private interface Check
    {
        void run(ServerLevel level);
    }

    private static void avecCite(final GameTestHelper helper, final Check check)
    {
        final Empire empire = Empire.get(helper.getLevel().getServer());
        final CityZone avant = empire.cityZone();
        empire.setCityZone(CityZone.square(OW, B.getX(), B.getZ(), HALF));
        try
        {
            check.run(helper.getLevel());
        }
        finally
        {
            empire.setCityZone(avant);
        }
        helper.succeed();
    }

    /** A real server player on a connection that drops what it is sent, in no player list. */
    private static ServerPlayer joueur(final ServerLevel level, final String name)
    {
        final CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
        final ServerPlayer player = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        new ServerGamePacketListenerImpl(level.getServer(), connection, player, cookie)
        {
            @Override
            public void send(final Packet<?> packet, @Nullable final PacketSendListener listener)
            {
            }
        };
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static void check(final boolean ok, final String message)
    {
        if (!ok)
        {
            throw new GameTestAssertException(message);
        }
    }

    /** NEU-03: an anvil of the decor never wears out under a visitor; outside the lands it wears as usual. */
    @GameTest(template = "empty")
    public static void theDecorAnvilsNeverWearOut(final GameTestHelper helper)
    {
        avecCite(helper, level -> {
            final ServerPlayer forgeron = joueur(level, "forgeron");
            final ItemStack epee = new ItemStack(Items.IRON_SWORD);
            forgeron.moveTo(B.getX() + 0.5, B.getY(), B.getZ() + 0.5);
            check(CommonHooks.onAnvilRepair(forgeron, epee, epee, ItemStack.EMPTY) == 0f, "une enclume de la cité s'use");
            forgeron.moveTo(DEHORS.getX() + 0.5, DEHORS.getY(), DEHORS.getZ() + 0.5);
            check(CommonHooks.onAnvilRepair(forgeron, epee, epee, ItemStack.EMPTY) > 0f, "une enclume hors de la cité ne s'use plus");
        });
    }

    /** NEU-04: a lectern of the city opens for reading, but its book stays on it. */
    @GameTest(template = "empty")
    public static void aLecternReadsButKeepsItsBook(final GameTestHelper helper)
    {
        avecCite(helper, level -> {
            final BlockPos pupitre = B.offset(1, 0, 0);
            level.setBlock(pupitre.below(), Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(pupitre, Blocks.LECTERN.defaultBlockState(), 3);
            final LecternBlockEntity lectern = (LecternBlockEntity) level.getBlockEntity(pupitre);
            LecternBlock.tryPlaceBook(null, level, pupitre, level.getBlockState(pupitre), new ItemStack(Items.WRITABLE_BOOK));
            check(lectern.hasBook(), "set-up: le livre est posé");

            final ServerPlayer lecteur = joueur(level, "lecteur");
            lecteur.moveTo(B.getX() + 0.5, B.getY(), B.getZ() + 0.5);
            lecteur.gameMode.useItemOn(lecteur, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND,
              new BlockHitResult(Vec3.atCenterOf(pupitre).add(0, 0.5, 0), Direction.UP, pupitre, false));
            check(lecteur.containerMenu instanceof LecternMenu, "un pupitre de la cité ne se lit pas");
            check(!lecteur.containerMenu.clickMenuButton(lecteur, 3) && lectern.hasBook(), "le livre d'un pupitre de la cité se prend");
            lecteur.closeContainer();
            level.removeBlock(pupitre, false);
        });
    }

    /** NEU-05: a boat its owner rode into the lands is still his to break; the decor's and another's are not. */
    @GameTest(template = "empty")
    public static void aPlayersOwnBoatIsHisToBreak(final GameTestHelper helper)
    {
        avecCite(helper, level -> {
            final ServerPlayer marin = joueur(level, "marin");
            final Boat sien = new Boat(level, DEHORS.getX() + 0.5, DEHORS.getY(), DEHORS.getZ() + 0.5);
            level.addFreshEntity(sien);
            marin.moveTo(DEHORS.getX() + 0.5, DEHORS.getY(), DEHORS.getZ() + 0.5);
            check(marin.startRiding(sien), "set-up: le marin monte dans son bateau");
            marin.stopRiding();
            sien.moveTo(B.getX() + 0.5, B.getY(), B.getZ() + 0.5);
            marin.moveTo(B.getX() + 1.5, B.getY(), B.getZ() + 0.5);

            final Boat decor = new Boat(level, B.getX() - 1.5, B.getY(), B.getZ() + 0.5);
            level.addFreshEntity(decor);
            marin.attack(decor);
            check(decor.getDamage() == 0, "un bateau du décor s'abîme");

            final ServerPlayer autre = joueur(level, "voleur");
            autre.moveTo(B.getX() + 0.5, B.getY(), B.getZ() + 1.5);
            autre.attack(sien);
            check(sien.getDamage() == 0, "le bateau d'un autre s'abîme dans la cité");

            marin.attack(sien);
            check(sien.getDamage() > 0 || sien.isRemoved(), "son propre bateau ne se casse plus dans la cité");
            sien.discard();
            decor.discard();
        });
    }
}
