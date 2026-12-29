package fr.kodistan.interregne.dev;

import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.eventbus.events.colony.ColonyCreatedModEvent;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.network.BandeauPayload;
import fr.kodistan.interregne.network.WallBuildPayload;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.routes.WarRoad;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.tutorial.TutorialData;
import fr.kodistan.interregne.walls.Herses;
import fr.kodistan.interregne.walls.WallTrace;
import fr.kodistan.interregne.walls.Walls;
import fr.kodistan.interregne.war.WarMarches;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

/**
 * Dev-only scene of {@code tools/herses_captures.sh}: on flat ground, the player's own town inside a square wall with a gate
 * south (its wall along x) and a gate east (along z), and a second town to be at war with.
 * {@code /herses_banc monter}, {@code niveau 1-5}, {@code guerre}, {@code paix}, {@code tuto}, {@code bandeau}, {@code etranger},
 * {@code route} then {@code marche allie|ennemi} (troops of the player's town, or of the other one, coming up the war road).
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class HersesBanc
{
    /** On the flat test world, far from what it already holds: grass at -40. */
    private static final BlockPos HOTEL = new BlockPos(3000, -39, 3000);
    private static final BlockPos ENNEMI = HOTEL.offset(400, 0, 0);
    private static final int MUR = 28;

    private HersesBanc()
    {
    }

    @SubscribeEvent
    public static void onRegister(final RegisterCommandsEvent event)
    {
        if (FMLEnvironment.production)
        {
            return;
        }
        event.getDispatcher().register(Commands.literal("herses_banc").requires(source -> source.hasPermission(2))
          .then(Commands.literal("monter").executes(context -> monter(context.getSource())))
          .then(Commands.literal("niveau").then(Commands.argument("n", IntegerArgumentType.integer(1, 5))
            .executes(context -> niveau(context.getSource(), IntegerArgumentType.getInteger(context, "n")))))
          .then(Commands.literal("guerre").executes(context -> guerre(context.getSource(), true)))
          .then(Commands.literal("paix").executes(context -> guerre(context.getSource(), false)))
          .then(Commands.literal("route").executes(context -> route(context.getSource())))
          .then(Commands.literal("marche").then(Commands.literal("allie").executes(context -> marche(context.getSource(), true)))
            .then(Commands.literal("ennemi").executes(context -> marche(context.getSource(), false))))
          .then(Commands.literal("tuto").executes(context -> tuto(context.getSource())))
          .then(Commands.literal("bandeau").executes(context -> bandeau(context.getSource())))
          .then(Commands.literal("etranger").executes(context -> etranger(context.getSource()))));
    }

    private static int monter(final CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException
    {
        StructurePacks.waitUntilFinishedLoading();
        final ServerPlayer player = source.getPlayerOrException();
        ville(player, HOTEL, "Valmure");
        ville(player, ENNEMI, "Grisemont");
        return dire(source, "herses : villes fondées");
    }

    private static void ville(final ServerPlayer player, final BlockPos hall, final String nom)
    {
        final ServerLevel level = player.serverLevel();
        level.setBlock(hall.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        final BlockState state = ModBlocks.blockHutTownHall.defaultBlockState();
        level.setBlock(hall, state, Block.UPDATE_ALL);
        ModBlocks.blockHutTownHall.setPlacedBy(level, hall, state, null, ItemStack.EMPTY);
        final AbstractTileEntityColonyBuilding hut = (AbstractTileEntityColonyBuilding) level.getBlockEntity(hall);
        hut.setStructurePack(StructurePacks.getStructurePack("Minecolonies Original"));
        hut.setBlueprintPath("fundamentals/townhall1.blueprint");
        final IColony colony = IColonyManager.getInstance().createColony(level, hall, player, nom, "Minecolonies Original");
        colony.getBuildingManager().addNewBuilding(hut, level);
        IMinecoloniesAPI.getInstance().getEventBus().post(new ColonyCreatedModEvent(colony));
        colony.getBuildingManager().getTownHall().setBuildingLevel(5);
        Tutorial.exempt(colony);
    }

    private static int niveau(final CommandSourceStack source, final int niveau) throws com.mojang.brigadier.exceptions.CommandSyntaxException
    {
        final ServerPlayer player = source.getPlayerOrException();
        final IColony ville = IColonyManager.getInstance().getColonyByPosFromWorld(source.getLevel(), HOTEL);
        final int x = HOTEL.getX();
        final int z = HOTEL.getZ();
        final List<WallTrace.Point> carre = List.of(new WallTrace.Point(x - MUR, z - MUR), new WallTrace.Point(x + MUR, z - MUR),
          new WallTrace.Point(x + MUR, z + MUR), new WallTrace.Point(x - MUR, z + MUR));
        final List<WallTrace.Point> portes = List.of(new WallTrace.Point(x, z + MUR), new WallTrace.Point(x + MUR, z));
        Walls.build(player, new WallBuildPayload(ville.getID(), WallTrace.flat(carre), WallTrace.flat(portes), true, niveau));
        final ConstructionManager.SiteView site = ConstructionManager.sitesOf(ville).stream().filter(ConstructionManager.SiteView::wall).findFirst().orElse(null);
        if (site == null || !ConstructionManager.finishNow(ville, site.anchor()))
        {
            return dire(source, "herses : ÉCHEC niveau " + niveau + " : " + Walls.dernierRefus());
        }
        InterregneMod.LOGGER.info("[herses_banc] niveau {} : {}", niveau, Herses.toutes(source.getServer(), ville));
        return dire(source, "herses : muraille niveau " + niveau);
    }

    private static int guerre(final CommandSourceStack source, final boolean guerre)
    {
        final int ville = IColonyManager.getInstance().getColonyByPosFromWorld(source.getLevel(), HOTEL).getID();
        final int ennemi = IColonyManager.getInstance().getColonyByPosFromWorld(source.getLevel(), ENNEMI).getID();
        final Wars wars = Wars.get(source.getServer());
        if (guerre)
        {
            wars.declare(ennemi, ville, source.getServer().overworld().getGameTime());
        }
        else
        {
            wars.end(ennemi, ville);
        }
        return 1;
    }

    /** A war whose notice is over, and its road. */
    private static int route(final CommandSourceStack source)
    {
        final ServerLevel level = source.getLevel();
        final IColony ville = IColonyManager.getInstance().getColonyByPosFromWorld(level, HOTEL);
        final IColony ennemi = IColonyManager.getInstance().getColonyByPosFromWorld(level, ENNEMI);
        Wars.get(source.getServer()).declare(ennemi.getID(), ville.getID(), source.getServer().overworld().getGameTime() - Diplomacy.noticeTicks() - 1);
        // Declared by each: only the one who declares may march
        Wars.get(source.getServer()).declare(ville.getID(), ennemi.getID(), source.getServer().overworld().getGameTime() - Diplomacy.noticeTicks() - 1);
        WarRoad.start(level, ennemi, ville, null);
        return dire(source, "herses : route en chantier");
    }

    /** The player stands on the road, twenty blocks ahead of the troops, and looks at them. */
    private static int marche(final CommandSourceStack source, final boolean allie) throws com.mojang.brigadier.exceptions.CommandSyntaxException
    {
        final ServerLevel level = source.getLevel();
        final IColony ville = IColonyManager.getInstance().getColonyByPosFromWorld(level, HOTEL);
        final IColony ennemi = IColonyManager.getInstance().getColonyByPosFromWorld(level, ENNEMI);
        WarMarches.recallAll(source.getServer());
        final BlockPos[] route = RouteRegistry.get(source.getServer()).pathBetween((allie ? ville : ennemi).getID(), (allie ? ennemi : ville).getID());
        if (route == null || route.length < 40)
        {
            return dire(source, "herses : ÉCHEC pas de route de guerre");
        }
        WarMarches.lancerEssai(allie ? ville : ennemi, allie ? ennemi : ville, List.of(3, 3, 2, 2), List.of(3, 2));
        final BlockPos ici = route[30];
        final BlockPos la = route[10];
        source.getPlayerOrException().teleportTo(level, ici.getX() + 0.5, ici.getY() + 1, ici.getZ() + 0.5,
          (float) Math.toDegrees(Math.atan2(ici.getX() - la.getX(), la.getZ() - ici.getZ())), 5);
        return dire(source, "herses : en marche");
    }

    /** The tutorial runs in the town, its gesture, its card and its arrow are on screen. */
    private static int tuto(final CommandSourceStack source)
    {
        final IColony ville = IColonyManager.getInstance().getColonyByPosFromWorld(source.getLevel(), HOTEL);
        TutorialData.get(source.getServer()).setHorsTuto(Tutorial.entry(source.getServer(), ville), false);
        Tutorial.syncColony(source.getServer(), ville);
        return dire(source, "herses : tuto en cours");
    }

    /** A banner of the tutorial at the very moment the war shuts the gates. */
    private static int bandeau(final CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException
    {
        PacketDistributor.sendToPlayer(source.getPlayerOrException(), new BandeauPayload("Aldric est malade", "", false));
        return guerre(source, true);
    }

    /** The player is no longer of the town. */
    private static int etranger(final CommandSourceStack source)
    {
        IColonyManager.getInstance().getColonyByPosFromWorld(source.getLevel(), HOTEL).getPermissions()
          .setOwner(FakePlayerFactory.get(source.getLevel(), new GameProfile(UUID.nameUUIDFromBytes("herses_banc".getBytes(StandardCharsets.UTF_8)), "Aldric")));
        return dire(source, "herses : tu n'es plus de la ville");
    }

    /** Over the hotbar, where it is gone by the next picture: the chat would cover the hint. */
    private static int dire(final CommandSourceStack source, final String texte)
    {
        if (source.getPlayer() != null)
        {
            source.getPlayer().displayClientMessage(Component.literal(texte), true);
        }
        return 1;
    }
}
