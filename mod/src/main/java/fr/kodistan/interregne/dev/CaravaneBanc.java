package fr.kodistan.interregne.dev;

import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.commerce.Commerce;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.commerce.ImperialMarketSeed;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.region.Crate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.List;

/**
 * Dev-only: in the town the player stands in ({@code /herses_banc monter} on flat ground, walled or not), a Relais, a warehouse
 * and a house between the Relais and the south, the Empire's market 260 blocks south, and money. The caravans' way across a
 * town is then watched with {@code /commerce etat}.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class CaravaneBanc
{
    private static final String RACINE = "commerce";

    private CaravaneBanc()
    {
    }

    @SubscribeEvent
    public static void onRegister(final RegisterCommandsEvent event)
    {
        if (!FMLEnvironment.production)
        {
            event.getDispatcher().register(Commands.literal("caravane_banc").requires(source -> source.hasPermission(2)).executes(context -> monter(context.getSource()))
              .then(Commands.literal("route").executes(context -> pourChaque(context.getSource(), "route")))
              .then(Commands.literal("partir").executes(context -> pourChaque(context.getSource(), "vendre bois 4"))));
        }
    }

    private static int monter(final CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException
    {
        final ServerPlayer player = source.getPlayerOrException();
        final ServerLevel level = player.serverLevel();
        final IColony ville = IColonyManager.getInstance().getClosestColony(level, player.blockPosition());
        final BlockPos centre = ville.getCenter();
        poser(player, ville, Commerce.RELAIS_BLOCK.get(), "Couronne Vacante", "commerce/relais1.blueprint", centre.offset(-14, 0, -14));
        poser(player, ville, ModBlocks.blockHutWareHouse, "Minecolonies Original", "craftsmanship/storage/warehouse1.blueprint", centre.offset(14, 0, -12));
        poser(player, ville, ModBlocks.blockHutHome, "Minecolonies Original", "fundamentals/residence1.blueprint", centre.offset(-10, 0, 8));
        for (final ConstructionManager.SiteView site : List.copyOf(ConstructionManager.sitesOf(ville)))
        {
            ConstructionManager.finishNow(ville, site.anchor());
        }
        RegionalTreasury.get(source.getServer()).credit(ville, 20_000);
        final BlockPos marche = centre.offset(0, 0, 260);
        level.getChunk(marche);
        ImperialMarketSeed.place(level, level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, marche));
        for (final IBuilding batiment : ville.getBuildingManager().getBuildings().values())
        {
            InterregneMod.LOGGER.info("[caravane_banc] ville {} : {} niveau {} en {}, boîte {} {}", ville.getID(), batiment.getSchematicName(), batiment.getBuildingLevel(),
              batiment.getPosition().toShortString(), batiment.getCorners().getA().toShortString(), batiment.getCorners().getB().toShortString());
        }
        source.sendSuccess(() -> Component.literal("caravane : ville " + ville.getID() + " prête"), false);
        return 1;
    }

    /** Every town of the bench at once: the road to the Empire, or a caravan. */
    private static int pourChaque(final CommandSourceStack source, final String ordre)
    {
        for (final IColony ville : IColonyManager.getInstance().getColonies(source.getLevel()))
        {
            if (Contracts.relaisLevel(ville) > 0)
            {
                Contracts.store(ville, Crate.BOIS, 8);
                source.getServer().getCommands().performPrefixedCommand(source, RACINE + " empire " + ville.getID() + " " + ordre);
            }
        }
        return 1;
    }

    private static void poser(final ServerPlayer player, final IColony ville, final AbstractBlockHut<?> bloc, final String pack, final String plan, final BlockPos pos)
    {
        final ServerLevel level = player.serverLevel();
        level.setBlock(pos, bloc.defaultBlockState(), Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof AbstractTileEntityColonyBuilding hut)
        {
            hut.setStructurePack(StructurePacks.getStructurePack(pack));
            hut.setBlueprintPath(plan);
        }
        bloc.setPlacedBy(level, pos, bloc.defaultBlockState(), player, ItemStack.EMPTY);
        final IBuilding batiment = ville.getBuildingManager().getBuilding(pos);
        if (batiment == null)
        {
            InterregneMod.LOGGER.warn("[caravane_banc] {} non reconnu en {}", plan, pos.toShortString());
            return;
        }
        batiment.requestUpgrade(player, BlockPos.ZERO);
    }
}
