package fr.kodistan.interregne.dev;

import com.ldtteam.structurize.blocks.ModBlocks;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.PlacementOverlap;
import fr.kodistan.interregne.terrain.Sol;
import fr.kodistan.interregne.terrain.SondeSol;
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
 *   bâtiment (le bloc de terrain sur lequel le plan est posé) : nombre et dépassement max ;</li>
 *   <li>(d) la plus haute marche créée au bord de l'emprise et dans la marge : entre deux colonnes voisines (au moins une hors
 *   de l'emprise au niveau max), dont l'une a changé et dont l'écart a grandi, l'écart final (une eau compte par sa surface) ;</li>
 *   <li>(e) les colonnes de la marge (au-delà de la marge plate et du tablier) montées de plus de {@code ravinProfondeur} : le sol laisse
 *   un ravin plus profond plutôt que de le combler (un déblai, lui, peut descendre autant que le relief le demande) ;</li>
 *   <li>(f) les blocs de terre nue en surface ({@link #terreNue}) dans la boîte du plan, sauf là où le plan nomme lui-même de
 *   la terre, et sur le sol des {@value #TERRE_MARGE} colonnes autour (la plus large marge qu'un talus puisse prendre, pour
 *   que la mesure compte les mêmes colonnes d'une version du sol à l'autre).</li>
 * </ul>
 * (d) et (e) demandent le terrain d'avant la pose ({@link Avant}, lu par {@link #avant}) : sans lui, ils ne sont pas mesurés.
 * Une seule fonction pour tout le monde : {@link #mesurer(ServerLevel, String, Blueprint, BlockPos, int)} (plan déjà tourné,
 * utilisable en GameTest sans ville), {@link #mesurer(ServerLevel, IBuilding)} pour un bâtiment d'une ville, et la commande
 * d'op {@code /controlebati} pour tous les bâtiments de la ville où l'on se tient.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ControleBati
{
    /** Bandeau du pourtour contrôlé autour de la boîte du plan. */
    public static final int POURTOUR = 3;
    /** Bandeau autour de la boîte du plan où la terre nue est comptée, et le terrain d'avant lu pour (d) quand on le demande large. */
    public static final int TERRE_MARGE = 25;
    private static final int VIDE_MAX = 64;
    /** Plus haute marche créée admise par {@link Mesure#sain} : un escarpement contre un obstacle (voisin, bord de ville, chemin). */
    public static final int MARCHE_MAX = 10;
    private static final int EXEMPLES = 6;

    private ControleBati()
    {
    }

    /**
     * @param solY y du bloc de terrain sur lequel le plan est posé (l'ancre moins son décalage de niveau du sol)
     */
    /** Le terrain lu avant la pose, sur l'emprise au niveau max et sa marge ; {@code hauteur} = P. */
    public record Avant(Sol.Emprise emprise, int hauteur, Sol.Carte carte)
    {
    }

    /** (d) et (e), ou -1 quand l'état d'avant manque. */
    public record Marges(int marcheMax, String marcheOu, int margeTrop, int margeTropMax)
    {
        static final Marges NON_MESURE = new Marges(-1, "", -1, -1);
    }

    public record Mesure(String nom, BlockPos ancre, int solY, int planBlocs, int absents, int differents, int terreDansPlan, int emprise,
                         int colonnesVide, int videMax, int videTotal, int videSurEau, int pourtour, int pourtourEnterre, int enterreMax,
                         List<String> exemples, Marges marges, int terreNue, int terreNueEmprise)
    {
        public boolean sain()
        {
            return absents == 0 && differents == 0 && terreDansPlan == 0 && colonnesVide == 0 && pourtourEnterre == 0
                     && marges.marcheMax() <= MARCHE_MAX && marges.margeTrop() <= 0 && terreNue == 0;
        }

        public String ligne()
        {
            return String.format(Locale.ROOT,
              "%s en %s (sol Y %d) : (a) plan %d blocs, %d absents, %d différents, %d cases d'air du plan prises par le terrain ; "
                + "(b) emprise %d colonnes, %d sans sol dessous (vide max %d, total %d, dont %d sur l'eau) ; "
                + "(c) pourtour 1-%d : %d colonnes, %d où le terrain dépasse le sol de plus de 1 (max +%d)%s",
              nom, ancre.toShortString(), solY, planBlocs, absents, differents, terreDansPlan, emprise, colonnesVide, videMax, videTotal, videSurEau,
              POURTOUR, pourtour, pourtourEnterre, enterreMax, exemples.isEmpty() ? "" : " ; exemples : " + String.join(", ", exemples))
                     + (marges.marcheMax() < 0 ? " ; (d)(e) non mesurés (pas de terrain d'avant)"
                          : String.format(Locale.ROOT, " ; (d) marche créée la plus haute %d%s ; (e) marge : %d colonnes montées de plus de %d (max %d)",
                            marges.marcheMax(), marges.marcheOu(), marges.margeTrop(), Config.TERRA_RAVIN_PROFONDEUR.get(), marges.margeTropMax()))
                     + String.format(Locale.ROOT, " ; (f) terre nue en surface : %d blocs, dont %d dans la boîte du plan", terreNue, terreNueEmprise);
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
        return mesurer(level, building, null);
    }

    /** Pareil, avec (d) et (e) mesurés contre le terrain d'avant la pose. */
    @Nullable
    public static Mesure mesurer(final ServerLevel level, final IBuilding building, @Nullable final Avant avant)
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
        final Mesure m = mesurer(level, building.getBuildingType().getRegistryName().getPath() + " niv " + niveau, plan, ancre, ancre.getY() - decalage);
        return avant == null ? m : avecMarges(m, marges(level, avant));
    }

    /**
     * Pareil, avec (d) et (e) déjà mesurés ({@link #marges}) : quand plusieurs bâtiments se suivent, chacun se mesure à la fin
     * de son propre chantier, sinon le sol refait par un voisin compterait pour lui.
     */
    @Nullable
    public static Mesure mesurerAvec(final ServerLevel level, final IBuilding building, @Nullable final Marges marges)
    {
        final Mesure m = mesurer(level, building, null);
        return m == null || marges == null ? m : avecMarges(m, marges);
    }

    private static Mesure avecMarges(final Mesure m, final Marges marges)
    {
        return new Mesure(m.nom(), m.ancre(), m.solY(), m.planBlocs(), m.absents(), m.differents(), m.terreDansPlan(), m.emprise(), m.colonnesVide(),
          m.videMax(), m.videTotal(), m.videSurEau(), m.pourtour(), m.pourtourEnterre(), m.enterreMax(), m.exemples(), marges, m.terreNue(),
          m.terreNueEmprise());
    }

    /**
     * Terre nue en surface : un bloc de terre, de terre stérile ou de terre racinaire dont le dessus est à l'air ou sous une
     * plante (ni sous un bloc plein, un tronc ou des feuilles, ni sous la neige, ni sous l'eau).
     */
    public static boolean terreNue(final ServerLevel level, final BlockPos pos)
    {
        if (!terre(level.getBlockState(pos)))
        {
            return false;
        }
        final BlockState dessus = level.getBlockState(pos.above());
        return !dessus.blocksMotion() && dessus.getFluidState().isEmpty() && !dessus.is(Blocks.SNOW);
    }

    private static boolean terre(final BlockState state)
    {
        return state.is(Blocks.DIRT) || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.ROOTED_DIRT);
    }

    /** Le terrain avant la pose : l'emprise au niveau max de ce plan à cette ancre, sa marge et une colonne de plus. */
    public static Avant avant(final ServerLevel level, final Sol.Emprise emprise, final int hauteur)
    {
        return avant(level, emprise, hauteur, TERRE_MARGE);
    }

    /** Pareil, lu sur {@code bord} colonnes autour de l'emprise ({@link #TERRE_MARGE} : assez pour le plus large talus). */
    public static Avant avant(final ServerLevel level, final Sol.Emprise emprise, final int hauteur, final int bord)
    {
        return new Avant(emprise, hauteur, SondeSol.lire(level, emprise.minX() - bord, emprise.minZ() - bord, emprise.maxX() + bord, emprise.maxZ() + bord,
          (x, z) -> false, null));
    }

    /** (d) et (e) : le terrain d'avant contre celui de maintenant, l'emprise comptée à P. */
    public static Marges marges(final ServerLevel level, final Avant avant)
    {
        final Sol.Carte a = avant.carte();
        final Sol.Carte n = SondeSol.lire(level, a.minX(), a.minZ(), a.minX() + a.largeur() - 1, a.minZ() + a.profondeur() - 1, (x, z) -> false, null);
        final Sol.Emprise e = avant.emprise();
        final int ravin = Config.TERRA_RAVIN_PROFONDEUR.get();
        int marche = 0;
        String ou = "";
        int trop = 0;
        int tropMax = 0;
        for (int z = a.minZ(); z < a.minZ() + a.profondeur(); z++)
        {
            for (int x = a.minX(); x < a.minX() + a.largeur(); x++)
            {
                final Integer av = lisible(a.en(x, z), e, x, z, avant.hauteur(), true);
                final Integer ap = lisible(n.en(x, z), e, x, z, avant.hauteur(), false);
                if (av == null || ap == null)
                {
                    continue;
                }
                // Le tablier se remplit jusqu'à la profondeur d'une faille (Sol.remblaiTablier) : seul le reste de la marge compte
                if (e.distance(x, z) > 1 && !Sol.dansLeTablier(e, x, z) && ap - av > ravin)
                {
                    trop++;
                    tropMax = Math.max(tropMax, ap - av);
                }
                for (final int[] d : new int[][] {{1, 0}, {0, 1}})
                {
                    final int vx = x + d[0];
                    final int vz = z + d[1];
                    if (!a.contient(vx, vz) || e.contient(x, z) && e.contient(vx, vz))
                    {
                        continue;
                    }
                    final Integer vav = lisible(a.en(vx, vz), e, vx, vz, avant.hauteur(), true);
                    final Integer vap = lisible(n.en(vx, vz), e, vx, vz, avant.hauteur(), false);
                    if (vav == null || vap == null || ap.equals(av) && vap.equals(vav))
                    {
                        continue;
                    }
                    final int ecart = Math.abs(ap - vap);
                    if (ecart > Math.abs(av - vav) && ecart > marche)
                    {
                        marche = ecart;
                        ou = " (" + x + " " + z + " / " + vx + " " + vz + ")";
                    }
                }
            }
        }
        return new Marges(marche, ou, trop, tropMax);
    }

    /** Le sol d'une colonne pour (d) et (e) : P dans l'emprise après la pose, rien pour une colonne sans sol lisible ou bâtie. */
    @Nullable
    private static Integer lisible(final Sol.Colonne c, final Sol.Emprise e, final int x, final int z, final int p, final boolean avant)
    {
        if (!avant && e.contient(x, z))
        {
            return p;
        }
        return c.a(Sol.INTOUCHABLE) || c.a(Sol.INCONNU) || c.a(Sol.BATI) ? null : c.sol();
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
        int nue = 0;
        int nueEmprise = 0;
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
                    if (terre(monde) && !terre(voulu) && terreNue(level, cur))
                    {
                        nue++;
                        nueEmprise++;
                        exemple(exemples, "terre nue " + nomDe(monde) + " " + cur.toShortString());
                    }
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
                    if (vide > 4)
                    {
                        exemple(exemples, "vide de " + vide + " sous " + (origine.getX() + x) + " " + (origine.getY() + bas) + " " + (origine.getZ() + z));
                    }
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
        for (int x = -TERRE_MARGE; x < sx + TERRE_MARGE; x++)
        {
            for (int z = -TERRE_MARGE; z < sz + TERRE_MARGE; z++)
            {
                if (x >= 0 && x < sx && z >= 0 && z < sz)
                {
                    continue;
                }
                final Terrain.Probe sonde = Terrain.probe(level, origine.getX() + x, origine.getZ() + z);
                if (sonde.loaded() && terreNue(level, cur.set(origine.getX() + x, sonde.ground(), origine.getZ() + z)))
                {
                    nue++;
                }
            }
        }
        return new Mesure(nom, ancre, solY, planBlocs, absents, differents, terre, sx * sz, colonnesVide, videMax, videTotal, surEau, pourtour, enterre,
          enterreMax, exemples, Marges.NON_MESURE, nue, nueEmprise);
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
        final int nue = mesures.stream().mapToInt(Mesure::terreNue).sum();
        InterregneMod.LOGGER.info("controlebati : {} sain(s) sur {}, terre nue en surface {} blocs", total, mesures.size(), nue);
        source.sendSuccess(() -> Component.literal(total + " bâtiment(s) sain(s) sur " + mesures.size() + ", " + nue
                                                     + " bloc(s) de terre nue en surface autour d'eux."), false);
        return mesures.size();
    }
}
