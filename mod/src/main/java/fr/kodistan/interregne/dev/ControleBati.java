package fr.kodistan.interregne.dev;

import com.ldtteam.structurize.blocks.ModBlocks;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.PlacementOverlap;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Contrôle chiffré d'un bâtiment fini (chantier terraformation) : ce qui manque du plan, le vide sous le bâtiment, le terrain
 * qui le dépasse autour. Sert de mesure « avant » puis de preuve « après » : un bâtiment bien posé donne 0 partout.
 * <ul>
 *   <li>(a) blocs du plan absents (air ou fluide à leur place) ou différents (autre bloc), et cases d'air du plan occupées
 *   par du terrain naturel (le terrain traverse le bâtiment) ;</li>
 *   <li>(b) colonnes de l'emprise dont le plus bas bloc du plan n'a pas de sol dessous : nombre, profondeur max et totale du vide,
 *   dont celles au-dessus de l'eau ;</li>
 *   <li>(c) colonnes du pourtour (1 à 3 blocs autour de la boîte) où le sol naturel dépasse de plus de 1 bloc le niveau du sol du
 *   bâtiment (le bloc de terrain sur lequel le plan est posé) : nombre et dépassement max.</li>
 * </ul>
 * Une seule fonction pour tout le monde : {@link #mesurer(ServerLevel, String, Blueprint, BlockPos, int)} (plan déjà tourné,
 * utilisable en GameTest sans ville), {@link #mesurer(ServerLevel, IBuilding)} pour un bâtiment d'une ville, et la commande
 * d'op {@code /controlebati} pour tous les bâtiments de la ville où l'on se tient.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ControleBati
{
    /** Bandeau du pourtour contrôlé autour de la boîte du plan. */
    public static final int POURTOUR = 3;
    private static final int VIDE_MAX = 64;
    private static final int EXEMPLES = 6;

    private ControleBati()
    {
    }

    /**
     * @param solY y du bloc de terrain sur lequel le plan est posé (l'ancre moins son décalage de niveau du sol)
     */
    public record Mesure(String nom, BlockPos ancre, int solY, int planBlocs, int absents, int differents, int terreDansPlan, int emprise,
                         int colonnesVide, int videMax, int videTotal, int videSurEau, int pourtour, int pourtourEnterre, int enterreMax,
                         List<String> exemples)
    {
        public boolean sain()
        {
            return absents == 0 && differents == 0 && terreDansPlan == 0 && colonnesVide == 0 && pourtourEnterre == 0;
        }

        public String ligne()
        {
            return String.format(Locale.ROOT,
              "%s en %s (sol Y %d) : (a) plan %d blocs, %d absents, %d différents, %d cases d'air du plan prises par le terrain ; "
                + "(b) emprise %d colonnes, %d sans sol dessous (vide max %d, total %d, dont %d sur l'eau) ; "
                + "(c) pourtour 1-%d : %d colonnes, %d où le terrain dépasse le sol de plus de 1 (max +%d)%s",
              nom, ancre.toShortString(), solY, planBlocs, absents, differents, terreDansPlan, emprise, colonnesVide, videMax, videTotal, videSurEau,
              POURTOUR, pourtour, pourtourEnterre, enterreMax, exemples.isEmpty() ? "" : " ; exemples : " + String.join(", ", exemples));
        }
    }

    /**
     * Mesure un bâtiment d'une ville au niveau qu'il a : son plan est rechargé depuis son pack et tourné comme il a été posé.
     *
     * @return null pour un bâtiment au niveau 0 ou dont le plan est introuvable.
     */
    @Nullable
    public static Mesure mesurer(final ServerLevel level, final IBuilding building)
    {
        final int niveau = building.getBuildingLevel();
        final String chemin = PlacementOverlap.cheminNiveau(building.getBlueprintPath(), niveau);
        if (niveau < 1 || chemin == null)
        {
            return null;
        }
        final Blueprint plan;
        try
        {
            plan = StructurePacks.getBlueprint(building.getStructurePack(), chemin, true, level.registryAccess());
        }
        catch (final RuntimeException e)
        {
            return null;
        }
        if (plan == null)
        {
            return null;
        }
        final int decalage = BlueprintTagUtils.getGroundAnchorOffset(plan, 1);
        plan.setRotationMirror(building.getRotationMirror(), level);
        final BlockPos ancre = building.getPosition();
        return mesurer(level, building.getBuildingType().getRegistryName().getPath() + " niv " + niveau, plan, ancre, ancre.getY() - decalage);
    }

    /**
     * @param plan  le plan tel qu'il a été posé (déjà tourné)
     * @param ancre la position de son bloc principal dans le monde
     * @param solY  y du bloc de terrain sur lequel il est posé
     */
    public static Mesure mesurer(final ServerLevel level, final String nom, final Blueprint plan, final BlockPos ancre, final int solY)
    {
        final BlockState[] palette = plan.getPalette();
        final short[][][] structure = plan.getStructure();
        final BlockPos origine = ancre.subtract(plan.getPrimaryBlockOffset());
        final int sx = plan.getSizeX();
        final int sy = plan.getSizeY();
        final int sz = plan.getSizeZ();
        final List<String> exemples = new ArrayList<>();
        int planBlocs = 0;
        int absents = 0;
        int differents = 0;
        int terre = 0;
        int colonnesVide = 0;
        int videMax = 0;
        int videTotal = 0;
        int surEau = 0;
        final BlockPos.MutableBlockPos cur = new BlockPos.MutableBlockPos();
        for (int x = 0; x < sx; x++)
        {
            for (int z = 0; z < sz; z++)
            {
                int bas = -1;
                for (int y = 0; y < sy; y++)
                {
                    final BlockState voulu = palette[structure[y][z][x]];
                    cur.set(origine.getX() + x, origine.getY() + y, origine.getZ() + z);
                    final BlockState monde = level.getBlockState(cur);
                    if (voulu.isAir())
                    {
                        if (!monde.isAir() && !(monde.getBlock() instanceof LiquidBlock) && Terrain.natural(monde))
                        {
                            terre++;
                            exemple(exemples, "terrain " + nomDe(monde) + " " + cur.toShortString());
                        }
                        continue;
                    }
                    final boolean placeholder = BuiltInRegistries.BLOCK.getKey(voulu.getBlock()).getNamespace().equals("structurize");
                    if (placeholder && !voulu.is(ModBlocks.blockSolidSubstitution.get()))
                    {
                        continue;
                    }
                    if (bas < 0)
                    {
                        bas = y;
                    }
                    planBlocs++;
                    if (placeholder)
                    {
                        if (!solide(level, cur, monde))
                        {
                            absents++;
                            exemple(exemples, "sol du plan absent " + cur.toShortString());
                        }
                        continue;
                    }
                    if (pareil(voulu, monde))
                    {
                        continue;
                    }
                    if (monde.isAir() || monde.getBlock() instanceof LiquidBlock || monde.canBeReplaced())
                    {
                        absents++;
                        exemple(exemples, "absent " + nomDe(voulu) + " " + cur.toShortString() + (monde.isAir() ? "" : " (" + nomDe(monde) + ")"));
                    }
                    else
                    {
                        differents++;
                        exemple(exemples, nomDe(voulu) + " devenu " + nomDe(monde) + " " + cur.toShortString());
                    }
                }
                if (bas < 0)
                {
                    continue;
                }
                int vide = 0;
                boolean eau = false;
                cur.set(origine.getX() + x, origine.getY() + bas - 1, origine.getZ() + z);
                while (vide < VIDE_MAX && cur.getY() > level.getMinBuildHeight())
                {
                    final BlockState dessous = level.getBlockState(cur);
                    if (solide(level, cur, dessous))
                    {
                        break;
                    }
                    eau |= !dessous.getFluidState().isEmpty();
                    vide++;
                    cur.move(0, -1, 0);
                }
                if (vide > 0)
                {
                    colonnesVide++;
                    videMax = Math.max(videMax, vide);
                    videTotal += vide;
                    if (eau)
                    {
                        surEau++;
                    }
                }
            }
        }

        int pourtour = 0;
        int enterre = 0;
        int enterreMax = 0;
        for (int x = -POURTOUR; x < sx + POURTOUR; x++)
        {
            for (int z = -POURTOUR; z < sz + POURTOUR; z++)
            {
                if (x >= 0 && x < sx && z >= 0 && z < sz)
                {
                    continue;
                }
                pourtour++;
                final Terrain.Probe sonde = Terrain.probe(level, origine.getX() + x, origine.getZ() + z);
                final int depasse = sonde.ground() - solY;
                if (sonde.loaded() && depasse > 1)
                {
                    enterre++;
                    enterreMax = Math.max(enterreMax, depasse);
                }
            }
        }
        return new Mesure(nom, ancre, solY, planBlocs, absents, differents, terre, sx * sz, colonnesVide, videMax, videTotal, surEau, pourtour, enterre,
          enterreMax, exemples);
    }

    private static boolean solide(final ServerLevel level, final BlockPos pos, final BlockState state)
    {
        return !state.isAir() && state.getFluidState().isEmpty() && !state.canBeReplaced() && state.isCollisionShapeFullBlock(level, pos)
                 || !state.isAir() && state.getFluidState().isEmpty() && state.blocksMotion();
    }

    private static boolean pareil(final BlockState voulu, final BlockState monde)
    {
        final Block a = voulu.getBlock();
        final Block b = monde.getBlock();
        return a == b || (a == Blocks.GRASS_BLOCK || a == Blocks.DIRT || a == Blocks.DIRT_PATH) && (b == Blocks.GRASS_BLOCK || b == Blocks.DIRT || b == Blocks.DIRT_PATH);
    }

    private static String nomDe(final BlockState state)
    {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
    }

    private static void exemple(final List<String> exemples, final String texte)
    {
        if (exemples.size() < EXEMPLES)
        {
            exemples.add(texte);
        }
    }

    /** Toutes les mesures des bâtiments construits d'une ville. */
    public static List<Mesure> ville(final ServerLevel level, final IColony colony)
    {
        final List<Mesure> mesures = new ArrayList<>();
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            final Mesure mesure = mesurer(level, building);
            if (mesure != null)
            {
                mesures.add(mesure);
            }
        }
        return mesures;
    }

    @SubscribeEvent
    public static void onRegister(final RegisterCommandsEvent event)
    {
        event.getDispatcher().register(Commands.literal("controlebati").requires(source -> source.hasPermission(2))
          .executes(context -> commande(context.getSource())));
    }

    private static int commande(final CommandSourceStack source)
    {
        if (!(source.getEntity() instanceof final ServerPlayer player))
        {
            source.sendFailure(Component.literal("À lancer par un joueur, dans sa ville."));
            return 0;
        }
        final IColony colony = IColonyManager.getInstance().getColonyByPosFromWorld(player.serverLevel(), player.blockPosition());
        if (colony == null)
        {
            source.sendFailure(Component.literal("Tu n'es dans aucune ville."));
            return 0;
        }
        final List<Mesure> mesures = ville(player.serverLevel(), colony);
        int sains = 0;
        for (final Mesure mesure : mesures)
        {
            if (mesure.sain())
            {
                sains++;
            }
            InterregneMod.LOGGER.info("controlebati : {}", mesure.ligne());
            source.sendSuccess(() -> Component.literal(mesure.ligne()), false);
        }
        final int total = sains;
        source.sendSuccess(() -> Component.literal(total + " bâtiment(s) sain(s) sur " + mesures.size() + "."), false);
        return mesures.size();
    }
}
