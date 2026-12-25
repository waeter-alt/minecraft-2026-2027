package fr.kodistan.interregne.dev.gametest;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import com.ldtteam.structurize.operations.PlaceStructureOperation;
import com.ldtteam.structurize.placement.StructurePlacer;
import com.ldtteam.structurize.placement.structure.CreativeStructureHandler;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.core.colony.workorders.WorkOrderBuilding;
import com.minecolonies.core.placementhandlers.main.SurvivalHandler;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.ConstructionSite;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.colony.InstantBuildHandler;
import fr.kodistan.interregne.colony.PlacementOverlap;
import fr.kodistan.interregne.dev.ControleBati;
import fr.kodistan.interregne.colony.ArbresEmprise;
import fr.kodistan.interregne.terrain.RegleSol;
import fr.kodistan.interregne.terrain.Sol;
import fr.kodistan.interregne.terrain.SolAuto;
import fr.kodistan.interregne.terrain.SondeSol;
import fr.kodistan.interregne.terrain.Terrassier;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.IntBinaryOperator;

/**
 * Le sol automatique sous un bâtiment (terraformation v1 T2, v2 T5) : sur une pente, un creux, une forêt, une mare, plus
 * aucun vide sous le plan ni bloc du plan manquant ; poses sur 16 et 24 blocs de dénivelé sans refus ; amélioration qui ne
 * touche pas au talus ; la cause de la « vieille terre » (B1) et sa correction ; un test par refus restant ; hôtel de
 * ville sans ville. Chaque test fabrique son propre terrain (le monde de GameTest est vide), dans son propre lot car il
 * déborde de sa boîte, et le retire à la fin.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class SolAutoTests
{
    private static final String PACK = "Medieval Spruce";
    private static final String MAISON = "fundamentals/residence1.blueprint";
    private static final String MAISON2 = "fundamentals/residence2.blueprint";
    private static final String HOTEL = "fundamentals/townhall1.blueprint";
    private static final String CARRIERE = "infrastructure/mineshafts/simplequarryshaft1.blueprint";
    /** Demi-côté du terrain fabriqué : l'emprise au niveau max, le talus et un peu plus. */
    private static final int R = 30;
    /** Demi-côté du terrain des grands dénivelés : l'emprise et le plus large talus ({@link Sol#MARGE_MAX}) tiennent dedans. */
    private static final int GRAND = 44;
    private static final int BAS = 8;
    private static final int HAUT = 44;
    /** Hauteur du grand terrain, et de combien il est monté au-dessus des autres tests (il déborde chez eux sinon). */
    private static final int HAUT_CIEL = 72;
    private static final int CIEL = 100;
    /**
     * Et de combien il est écarté de la grille des tests : même monté au ciel, son ombre sur 89 × 89 colonnes tient le temps
     * que la lumière se recalcule, et le maïs des tests qui tournent en même temps dessous tombait (muraille, caravane).
     */
    private static final int LOIN = 4096;
    private static final int DRAPEAUX = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private SolAutoTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Chaîne complète : ville, hutte, ordre, ConstructionSite

    /**
     * Une maison sur une pente, par le vrai chantier : sol plein à P − 1 sous toute l'emprise, aucun bloc du plan manquant,
     * aucun vide sous le plan, et le cochon qui broutait en contrebas est relevé au-dessus du nouveau sol.
     */
    @GameTest(template = "empty", batch = "solauto_pente", timeoutTicks = 400)
    public static void penteSansVideNiBlocManquant(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        StructurePacks.waitUntilFinishedLoading();
        final Blueprint plan = plan(level, MAISON);
        terrain(level, o, (dx, dz) -> o.getY() + Math.floorDiv(dx + R, 3));
        IColony ville = null;
        ServerPlayer proprio = null;
        try
        {
            proprio = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), "solauto_pente"));
            // L'hôtel de ville loin de la maison, sur une dalle : la ville existe, son territoire couvre le terrain
            ville = ville(level, proprio, o.offset(0, 0, -R - 16), "Sol auto pente");
            final BlockPos provisoire = ancre(o, plan, o.getY());
            final int p = SolAuto.etudier(level, ville, plan, PACK, MAISON, provisoire, RotationMirror.NONE).conseillee();
            final BlockPos ancre = ancre(o, plan, p + BlueprintTagUtils.getGroundAnchorOffset(plan, 1));
            final Sol.Emprise emprise = SolAuto.emprise(level, plan, PACK, MAISON, ancre, RotationMirror.NONE);

            // Un habitant en contrebas, dans une colonne qui sera remblayée
            final int bx = emprise.minX() + 1;
            final int bz = (emprise.minZ() + emprise.maxZ()) / 2;
            final int solBas = sol(o, bx - o.getX(), bz - o.getZ(), (dx, dz) -> o.getY() + Math.floorDiv(dx + R, 3));
            check(solBas < p, "mise en place : la colonne du cochon (" + solBas + ") n'est pas sous P " + p);
            final Pig cochon = EntityType.PIG.create(level);
            cochon.setNoAi(true);
            cochon.moveTo(bx + 0.5, solBas + 1, bz + 0.5);
            level.addFreshEntity(cochon);

            final IBuilding maison = hutte(level, ville, ancre, ModBlocks.blockHutHome.defaultBlockState(), MAISON);
            final WorkOrderBuilding ordre = WorkOrderBuilding.create(WorkOrderType.BUILD, maison);
            final ConstructionSite chantier = new ConstructionSite(level, ville, ordre, maison, plan(level, MAISON), null);
            // Comme en jeu : la baguette étudie le sol (pas de refus) et le chantier qui démarre dans le même tick reprend
            // cette étude par la clé de l'ordre de travail (journal : « étude de la baguette reprise »)
            check(SolAuto.refus(level, ville, plan, PACK, MAISON, ancre, RotationMirror.NONE) == null, "la baguette refuse la maison sur la pente");
            chantier.start();
            check(SolAuto.reprise(level, ville, ordre.getStructurePack(), ordre.getStructurePath(), ordre.getLocation(), ordre.getRotationMirror()) == null,
              "l'étude de la baguette est restée gardée : le chantier ne l'a pas reprise (clé " + ordre.getStructurePack() + " " + ordre.getStructurePath() + ")");
            chantier.finishNow();

            check(cochon.getY() >= p + 1 - 0.01, "le cochon est resté enterré : Y " + cochon.getY() + ", nouveau sol " + p);
            solPlein(level, emprise, p);
            final ControleBati.Mesure m = ControleBati.mesurer(level, "maison", plan(level, MAISON), ancre, p);
            check(m.absents() == 0 && m.colonnesVide() <= encorbellements(plan), "contrôle : " + m.ligne() + " ; encorbellements du plan : " + encorbellements(plan));
            helper.succeed();
        }
        finally
        {
            if (ville != null)
            {
                IColonyManager.getInstance().deleteColonyByWorld(ville.getID(), false, level);
            }
            if (proprio != null)
            {
                ArenaSessionTests.leave(proprio);
            }
            vider(level, o);
            vider(level, o.offset(0, 0, -R - 16), 4);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Terrassier + pose du plan, sans ville

    /** Un creux de 5 blocs sous la maison : comblé, plus aucun vide sous le plan, aucun bloc manquant. */
    @GameTest(template = "empty", batch = "solauto_creux", timeoutTicks = 200)
    public static void creuxComble(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        StructurePacks.waitUntilFinishedLoading();
        final IntBinaryOperator creux = (dx, dz) -> {
            final double d = Math.sqrt(dx * dx + dz * dz);
            return o.getY() + 6 - (d < 8 ? (int) Math.round(5 * (1 - d / 8)) : 0);
        };
        terrain(level, o, creux);
        try
        {
            final Blueprint plan = plan(level, MAISON);
            final BlockPos ancre = ancre(o, plan, o.getY() + 6 + BlueprintTagUtils.getGroundAnchorOffset(plan, 1));
            final Sol.Plan sol = SolAuto.plan(level, null, plan, PACK, MAISON, ancre, RotationMirror.NONE);
            check(sol.verdict() == Sol.Verdict.APLANIR, "le creux devait être aplani : " + sol.verdict() + " " + sol.raison());
            Terrassier.appliquer(level, sol.cibles(), sol.hauteur(), -1, ancre);
            check(sol(o, 0, 0, null, level) >= sol.hauteur(), "le fond du creux n'est pas comblé");
            poser(level, plan, ancre);
            solPlein(level, SolAuto.emprise(level, plan, PACK, MAISON, ancre, RotationMirror.NONE), sol.hauteur());
            final ControleBati.Mesure m = ControleBati.mesurer(level, "maison", plan, ancre, sol.hauteur());
            check(m.absents() == 0 && m.colonnesVide() <= encorbellements(plan), "contrôle : " + m.ligne() + " ; encorbellements du plan : " + encorbellements(plan));
            helper.succeed();
        }
        finally
        {
            vider(level, o);
        }
    }

    /**
     * Un grand arbre (tronc de 2 × 2 sur 26 blocs, plus d'une centaine de bûches, une branche) dans l'emprise d'un terrain
     * plat : abattu entier, feuilles comprises, alors qu'aucun bloc de sol ne bouge.
     */
    @GameTest(template = "empty", batch = "solauto_arbre", timeoutTicks = 200)
    public static void arbreEntierParti(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        StructurePacks.waitUntilFinishedLoading();
        final int h = o.getY() + 4;
        terrain(level, o, (dx, dz) -> h);
        try
        {
            final Blueprint plan = plan(level, MAISON);
            final BlockPos ancre = ancre(o, plan, h + BlueprintTagUtils.getGroundAnchorOffset(plan, 1));
            final BlockPos pied = new BlockPos(o.getX() + 2, h + 1, o.getZ() + 2);
            final BoundingBox arbre = grandArbre(level, pied);
            final Sol.Plan sol = SolAuto.plan(level, null, plan, PACK, MAISON, ancre, RotationMirror.NONE);
            check(sol.blocs() == 0, "terrain plat : " + sol.blocs() + " blocs de sol");
            check(sol.cibles().stream().anyMatch(Sol.Cible::abattage), "l'arbre n'est pas marqué pour l'abattage");
            Terrassier.appliquer(level, sol.cibles(), sol.hauteur(), -1, ancre);
            int restes = 0;
            for (final BlockPos at : BlockPos.betweenClosed(arbre.minX(), arbre.minY(), arbre.minZ(), arbre.maxX(), arbre.maxY(), arbre.maxZ()))
            {
                final BlockState s = level.getBlockState(at);
                if (s.is(BlockTags.LOGS) || s.getBlock() instanceof LeavesBlock)
                {
                    restes++;
                }
            }
            check(restes == 0, restes + " blocs de l'arbre restent (bûches ou feuilles)");
            helper.succeed();
        }
        finally
        {
            vider(level, o);
        }
    }

    /**
     * Le puits d'une carrière (un aménagement, donc sans sol automatique) creusé sous un grand arbre : l'arbre part entier au lieu
     * de rester en l'air, et une cabane en rondins à côté ne bouge pas.
     */
    @GameTest(template = "empty", batch = "solauto_carriere", timeoutTicks = 200)
    public static void carriereSansArbreFlottant(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        StructurePacks.waitUntilFinishedLoading();
        final int h = o.getY() + 4;
        terrain(level, o, (dx, dz) -> h);
        final BlockPos rondin = new BlockPos(o.getX() + 1, h + 1, o.getZ() + 1);
        try
        {
            final Blueprint plan = StructurePacks.getBlueprint("Minecolonies Original", CARRIERE, true, level.registryAccess());
            check(plan != null, "plan du puits introuvable");
            final BlockPos origine = new BlockPos(o.getX(), h - BlueprintTagUtils.getGroundAnchorOffset(plan, 1), o.getZ());
            final BoundingBox arbre = grandArbre(level, new BlockPos(o.getX() + 5, h + 1, o.getZ() + 5));
            level.setBlock(rondin, Blocks.SPRUCE_LOG.defaultBlockState(), Block.UPDATE_ALL);
            final List<Sol.Cible> cibles = ArbresEmprise.aAbattre(level, plan, origine.offset(plan.getPrimaryBlockOffset()));
            check(!cibles.isEmpty(), "aucun tronc trouvé sur le puits");
            Terrassier.abattre(level, cibles);
            int restes = 0;
            for (final BlockPos at : BlockPos.betweenClosed(arbre.minX(), arbre.minY(), arbre.minZ(), arbre.maxX(), arbre.maxY(), arbre.maxZ()))
            {
                final BlockState s = level.getBlockState(at);
                if (s.is(Blocks.OAK_LOG) || s.getBlock() instanceof LeavesBlock)
                {
                    restes++;
                }
            }
            check(restes == 0, restes + " blocs de l'arbre flottent (bûches ou feuilles)");
            check(level.getBlockState(rondin).is(Blocks.SPRUCE_LOG), "un rondin posé par un joueur a été abattu");
            helper.succeed();
        }
        finally
        {
            level.setBlock(rondin, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            vider(level, o);
        }
    }

    /**
     * Une mare dont un peu moins du dixième est sous l'emprise et le reste dans la marge : la part sous l'emprise est
     * comblée, la marge garde son eau, et 40 ticks plus tard aucune eau ne coule.
     */
    @GameTest(template = "empty", batch = "solauto_mare", timeoutTicks = 200)
    public static void mareCombleeSansEauQuiCoule(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        StructurePacks.waitUntilFinishedLoading();
        final int h = o.getY() + 4;
        terrain(level, o, (dx, dz) -> h);
        final Blueprint plan = plan(level, MAISON);
        final BlockPos ancre = ancre(o, plan, h + BlueprintTagUtils.getGroundAnchorOffset(plan, 1));
        final Sol.Emprise emprise = SolAuto.emprise(level, plan, PACK, MAISON, ancre, RotationMirror.NONE);
        // La mare : 3 rangées sous l'emprise, 4 dans la marge, surface un bloc sous l'herbe
        final int x0 = (emprise.minX() + emprise.maxX()) / 2 - 3;
        final List<BlockPos> marge = new ArrayList<>();
        for (int z = emprise.minZ() - 4; z <= emprise.minZ() + 2; z++)
        {
            for (int x = x0; x <= x0 + 6; x++)
            {
                for (int y = h - 3; y <= h; y++)
                {
                    level.setBlock(new BlockPos(x, y, z), (y == h ? Blocks.AIR : Blocks.WATER).defaultBlockState(), DRAPEAUX);
                }
                if (z < emprise.minZ() - 1)
                {
                    marge.add(new BlockPos(x, h - 1, z));
                }
            }
        }
        try
        {
            final Sol.Plan sol = SolAuto.plan(level, null, plan, PACK, MAISON, ancre, RotationMirror.NONE);
            check(sol.verdict() == Sol.Verdict.APLANIR, "la mare devait être comblée : " + sol.verdict() + " " + sol.raison());
            Terrassier.appliquer(level, sol.cibles(), sol.hauteur(), -1, ancre);
            solPlein(level, emprise, sol.hauteur());
            helper.runAfterDelay(40, () -> {
                try
                {
                    int coule = 0;
                    for (int x = emprise.minX() - Sol.MARGE_MAX - 1; x <= emprise.maxX() + Sol.MARGE_MAX + 1; x++)
                    {
                        for (int z = emprise.minZ() - Sol.MARGE_MAX - 1; z <= emprise.maxZ() + Sol.MARGE_MAX + 1; z++)
                        {
                            for (int y = h - 4; y <= h + 2; y++)
                            {
                                final BlockState s = level.getBlockState(new BlockPos(x, y, z));
                                if (!s.getFluidState().isEmpty() && !s.getFluidState().isSource())
                                {
                                    coule++;
                                }
                            }
                        }
                    }
                    check(coule == 0, coule + " cases d'eau qui coule 40 ticks après");
                    check(marge.stream().allMatch(p -> level.getBlockState(p).getFluidState().isSource()), "la mare de la marge a perdu son eau");
                    solPlein(level, emprise, sol.hauteur());
                    helper.succeed();
                }
                finally
                {
                    vider(level, o);
                }
            });
        }
        catch (final RuntimeException e)
        {
            vider(level, o);
            throw e;
        }
    }

    /**
     * Le bloc d'un autre bâtiment (dans sa boîte, élargie d'un bloc par la règle commune) reste intact, même quand le talus
     * l'aurait raboté.
     */
    @GameTest(template = "empty", batch = "solauto_voisin", timeoutTicks = 200)
    public static void blocDUnAutreBatimentIntact(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        StructurePacks.waitUntilFinishedLoading();
        final IntBinaryOperator pente = (dx, dz) -> o.getY() + Math.floorDiv(dx + R, 3);
        terrain(level, o, pente);
        try
        {
            final Blueprint plan = plan(level, MAISON);
            final int p = sol(o, 0, 0, pente);
            final BlockPos ancre = ancre(o, plan, p + BlueprintTagUtils.getGroundAnchorOffset(plan, 1));
            final Sol.Emprise emprise = SolAuto.emprise(level, plan, PACK, MAISON, ancre, RotationMirror.NONE);
            // En amont, à 3 colonnes de l'emprise : là où le talus creuse
            final int vx = emprise.maxX() + 3;
            final int vz = (emprise.minZ() + emprise.maxZ()) / 2;
            final int vy = sol(o, vx - o.getX(), vz - o.getZ(), pente);
            final BlockPos bloc = new BlockPos(vx, vy, vz);
            level.setBlock(bloc, Blocks.GRASS_BLOCK.defaultBlockState(), DRAPEAUX);
            final BoundingBox voisin = new BoundingBox(vx, vy, vz, vx + 6, vy + 6, vz + 6);
            final Sol.Carte carte = SondeSol.lire(level, emprise, Sol.MARGE_MAX, RegleSol.intouchable(null, List.of(voisin)), ancre);
            final Sol.Plan sans = Sol.plan(SondeSol.lire(level, carte.minX(), carte.minZ(), carte.minX() + carte.largeur() - 1,
              carte.minZ() + carte.profondeur() - 1, RegleSol.intouchable(null, List.of()), ancre), emprise, p, Sol.Reglages.config());
            check(sans.cibles().stream().anyMatch(c -> c.x() == vx && c.z() == vz && c.cible() < c.sol()),
              "mise en place : sans voisin, le talus ne creusait pas la colonne " + bloc.toShortString());
            final Sol.Plan sol = Sol.plan(carte, emprise, p, Sol.Reglages.config());
            Terrassier.appliquer(level, sol.cibles(), sol.hauteur(), -1, ancre);
            check(level.getBlockState(bloc).is(Blocks.GRASS_BLOCK) && level.getBlockState(bloc.below()).is(Blocks.DIRT),
              "le bloc du voisin a changé : " + level.getBlockState(bloc));
            helper.succeed();
        }
        finally
        {
            vider(level, o);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Refus et hôtel de ville sans ville, par la vraie baguette (SurvivalHandler)

    /**
     * Les refus qui restent (conception 2.2), un par un par la vraie baguette : lac de plus de 2 blocs de fond sous tout le
     * bâtiment, lave sous l'emprise, faille de plus de 32 blocs sous le tiers de l'emprise, hutte posée 4 blocs trop haut.
     * Refusés avant la pose avec la raison exacte ; aucune hutte, aucun chantier. Et la pente de 1 sur 1 qui était refusée
     * (« Terrain trop raide ») ne l'est plus.
     */
    @GameTest(template = "empty", batch = "solauto_refus", timeoutTicks = 300)
    public static void refusAvantPoseEtPaiement(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        StructurePacks.waitUntilFinishedLoading();
        final List<String> recus = new ArrayList<>();
        final ServerPlayer joueur = joueur(level, "solauto_refus", recus);
        joueur.moveTo(o.getX() + 0.5, o.getY() + 60, o.getZ() + 0.5);
        try
        {
            final Blueprint hotel = plan(level, HOTEL);
            // Plus refusé : la pente de 1 sur 1 du test v1
            final IntBinaryOperator raide = (dx, dz) -> o.getY() + Math.clamp(dx + 12, 0, 24);
            terrain(level, o, raide);
            final BlockPos provisoire = ancre(o, hotel, o.getY());
            final int pRaide = SolAuto.etudier(level, null, hotel, PACK, HOTEL, provisoire, RotationMirror.NONE).conseillee();
            final BlockPos ancreRaide = ancre(o, hotel, pRaide + BlueprintTagUtils.getGroundAnchorOffset(hotel, 1));
            final net.minecraft.network.chat.Component raideRefus = SolAuto.refus(level, null, hotel, PACK, HOTEL, ancreRaide, RotationMirror.NONE);
            check(raideRefus == null, "la pente de 1 sur 1 est encore refusée : " + (raideRefus == null ? "" : raideRefus.getString()));

            // Eau profonde
            vider(level, o);
            final int h = o.getY() + 4;
            terrain(level, o, (dx, dz) -> h);
            for (int dx = -R; dx <= R; dx++)
            {
                for (int dz = -R; dz <= R; dz++)
                {
                    for (int y = h - 2; y <= h; y++)
                    {
                        level.setBlock(o.offset(dx, 0, dz).atY(y), Blocks.WATER.defaultBlockState(), DRAPEAUX);
                    }
                }
            }
            refuse(level, joueur, recus, o, "Trop d'eau profonde sous le bâtiment", 0);

            // Lave sous l'emprise
            vider(level, o);
            terrain(level, o, (dx, dz) -> h);
            for (int dx = -1; dx <= 1; dx++)
            {
                for (int dz = -1; dz <= 1; dz++)
                {
                    level.setBlock(o.offset(dx, 0, dz).atY(h), Blocks.LAVA.defaultBlockState(), DRAPEAUX);
                }
            }
            refuse(level, joueur, recus, o, "De la lave sous le bâtiment", 0);

            // Faille : le tiers ouest de l'emprise 36 blocs sous le reste
            vider(level, o);
            final Sol.Emprise e = SolAuto.emprise(level, hotel, PACK, HOTEL, provisoire, RotationMirror.NONE);
            final int bord = e.minX() + (int) Math.ceil(0.35 * (e.maxX() - e.minX() + 1)) - o.getX();
            terrain(level, o, R, (dx, dz) -> dx < bord ? o.getY() + 4 : o.getY() + 40, false);
            refuse(level, joueur, recus, o, "Faille trop profonde sous le bâtiment", 0);

            helper.succeed();
        }
        finally
        {
            vider(level, o);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Terraformation v2, T5 : cause de la vieille terre, poses sans refus, amélioration

    /**
     * B1, la « vieille terre » : l'hôtel de ville posé sur un déblai de 2 blocs. On lit le bloc exact laissé en surface
     * dans la boîte du plan, avec le placeur de Structurize tel que nos chantiers l'utilisaient (avant) puis avec la
     * correction d'{@link InstantBuildHandler} (après), sur un déblai brut (sans peau) et derrière le terrassier. Le relevé
     * est écrit dans le journal du serveur (ligne {@code CAUSE-B1}) ; après correction, aucune terre nue.
     */
    @GameTest(template = "empty", batch = "solauto_terre", timeoutTicks = 600)
    public static void causeVieilleTerre(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        StructurePacks.waitUntilFinishedLoading();
        final int h = o.getY() + 6;
        final int p = h - 2;
        final List<String> rapport = new ArrayList<>();
        try
        {
            final Blueprint plan = plan(level, HOTEL);
            final BlockPos ancre = ancre(o, plan, p + BlueprintTagUtils.getGroundAnchorOffset(plan, 1));
            rapport.add("P " + p + ", couche de sol du plan : " + couches(plan));

            // 1. Déblai brut de 2 (la terre à nu), placeur de Structurize : ce qu'il laisse
            terrain(level, o, (dx, dz) -> h);
            deblaiBrut(level, plan, ancre, p);
            poser(level, plan, ancre);
            final Releve brutAvant = releve(level, plan, ancre);
            rapport.add("déblai brut, avant : " + brutAvant);

            // 2. Même déblai, placeur corrigé
            vider(level, o);
            terrain(level, o, (dx, dz) -> h);
            deblaiBrut(level, plan, ancre, p);
            poserV2(level, plan, ancre);
            final Releve brutApres = releve(level, plan, ancre);
            rapport.add("déblai brut, après : " + brutApres);

            // 3. La chaîne des chantiers : terrassier puis placeur, avant et après
            vider(level, o);
            terrain(level, o, (dx, dz) -> h);
            Sol.Plan sol = SolAuto.plan(level, null, plan, PACK, HOTEL, ancre, RotationMirror.NONE);
            Terrassier.appliquer(level, sol.cibles(), sol.hauteur(), -1, ancre);
            poser(level, plan, ancre);
            final Releve chaineAvant = releve(level, plan, ancre);
            rapport.add("terrassier + placeur, avant : " + chaineAvant);

            vider(level, o);
            terrain(level, o, (dx, dz) -> h);
            sol = SolAuto.plan(level, null, plan, PACK, HOTEL, ancre, RotationMirror.NONE);
            Terrassier.appliquer(level, sol.cibles(), sol.hauteur(), -1, ancre);
            poserV2(level, plan, ancre);
            final Releve chaineApres = releve(level, plan, ancre);
            final ControleBati.Mesure m = ControleBati.mesurer(level, "hôtel de ville", plan, ancre, p);
            rapport.add("terrassier + placeur, après : " + chaineApres + " ; terre nue à 25 colonnes : " + m.terreNue());
            InterregneMod.LOGGER.info("CAUSE-B1 {}", String.join(" | ", rapport));

            // Le déblai brut (sans peau, que le terrassier pose toujours) n'existe pas en jeu : il montre la cause, la
            // correction doit seulement y rhabiller le sol du plan
            check(brutApres.sol().getOrDefault("dirt", 0) < brutAvant.sol().getOrDefault("dirt", 0) && brutApres.nues() < brutAvant.nues(),
              "déblai brut, la correction doit rhabiller le sol du plan : " + brutAvant + " → " + brutApres);
            check(chaineAvant.surface().getOrDefault("dirt", 0) > 0 && chaineApres.surface().getOrDefault("grass_block", 0) > 0,
              "la cause doit se voir : terre avant, herbe après : " + chaineAvant + " → " + chaineApres);
            check(chaineApres.nues() == 0 && m.terreNue() == 0, "chantier, après correction : " + chaineApres + " ; " + m.ligne());
            check(m.absents() == 0, "contrôle : " + m.ligne());
            helper.succeed();
        }
        finally
        {
            vider(level, o);
        }
    }

    /** D1 : une maison posée sur une pente de 16 blocs de dénivelé sous son emprise, sans refus, sol complet. */
    @GameTest(template = "empty", batch = "solauto_raide16", timeoutTicks = 600)
    public static void poseSur16(final GameTestHelper helper)
    {
        poseSurDenivele(helper, 16, false);
    }

    /** D1 : sur 24 blocs de dénivelé, en forêt ; le temps du tick de pose (lecture et création du travail) est écrit. */
    @GameTest(template = "empty", batch = "solauto_creux24", timeoutTicks = 600)
    public static void poseSur24Boise(final GameTestHelper helper)
    {
        poseSurDenivele(helper, 24, true);
    }

    private static void poseSurDenivele(final GameTestHelper helper, final int cible, final boolean boise)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1)).above(CIEL).offset(LOIN, 0, LOIN);
        StructurePacks.waitUntilFinishedLoading();
        final Blueprint plan = plan(level, MAISON);
        final int base = o.getY() + 34;
        final BlockPos provisoire = ancre(o, plan, base);
        final Sol.Emprise e0 = SolAuto.emprise(level, plan, PACK, MAISON, provisoire, RotationMirror.NONE);
        final int w = e0.maxX() - e0.minX() + 1;
        final int centre = (e0.minX() + e0.maxX()) / 2 - o.getX();
        final double k = (cible + 2.0) / (0.9 * (w - 1));
        final int a = w / 2 + 4;
        final IntBinaryOperator pente = (dx, dz) -> base + (int) Math.floor(k * Math.clamp(dx - centre, -a, a));
        terrain(level, o, GRAND, pente, true);
        if (boise)
        {
            arbres(level, o, GRAND, pente);
        }
        try
        {
            final int p = SolAuto.etudier(level, null, plan, PACK, MAISON, provisoire, RotationMirror.NONE).conseillee();
            final BlockPos ancre = ancre(o, plan, p + BlueprintTagUtils.getGroundAnchorOffset(plan, 1));

            // Le tick de pose comme en jeu, dans l'ordre et à froid (aucun plan lu depuis le démarrage) : le refus de la
            // baguette lit le terrain, puis le chantier qui démarre dans le même tick reprend son étude, planifie et crée
            // le travail (son premier pas attend le tick suivant)
            PlacementOverlap.oublierPlans();
            final long t0 = System.nanoTime();
            final net.minecraft.network.chat.Component refus = SolAuto.refus(level, null, plan, PACK, MAISON, ancre, RotationMirror.NONE);
            final long t1 = System.nanoTime();
            check(refus == null, "pose refusée sur " + cible + " de dénivelé : " + (refus == null ? "" : refus.getString()));
            final SolAuto.Etude etude = SolAuto.reprise(level, null, PACK, MAISON, ancre, RotationMirror.NONE);
            check(etude != null, "le chantier n'a pas repris l'étude de la baguette");
            final Sol.Plan sol = etude.plan();
            final Terrassier.Travail travail = new Terrassier.Travail(level, sol.cibles(), sol.hauteur(), -1, ancre);
            final long t2 = System.nanoTime();
            // La même étude à chaud (plans déjà lus), pour séparer le coût des plans de celui du terrain
            final long t4 = System.nanoTime();
            SolAuto.etudier(level, null, plan, PACK, MAISON, ancre, RotationMirror.NONE).plan();
            final long t5 = System.nanoTime();
            final long t6 = System.nanoTime();
            boolean fini = travail.avancer(Terrassier.PAR_TICK);
            final long t3 = System.nanoTime();
            check(sol.denivele() >= cible, "mise en place : dénivelé " + sol.denivele() + " sous l'emprise, " + cible + " voulus");
            check(sol.verdict() == Sol.Verdict.APLANIR, "verdict " + sol.verdict() + " " + sol.raison());
            int ticks = 1;
            while (!fini)
            {
                check(++ticks < 100_000, "le terrassement ne finit pas");
                fini = travail.avancer(Terrassier.PAR_TICK);
            }
            poserV2(level, plan, ancre);
            final ControleBati.Mesure m = ControleBati.mesurer(level, "maison", plan, ancre, p);
            InterregneMod.LOGGER.info(String.format(Locale.ROOT,
              "POSE-DENIVELE %d%s : dénivelé %d, P %d, marge %d, pente %d %%, %d blocs de sol, %d colonnes, %d blocs écrits en %d ticks ; "
                + "tick de pose à froid %.1f ms (refus de la baguette %.1f ms, chantier sur l'étude de la baguette reprise %.1f ms) ; "
                + "tick suivant, premier pas de %d blocs %.1f ms ; étude + plan à chaud %.1f ms ; %s",
              cible, boise ? " boisé" : "", sol.denivele(), p, sol.marge(), sol.pente(), sol.blocs(), sol.cibles().size(), travail.ecrits(), ticks,
              (t2 - t0) / 1e6, (t1 - t0) / 1e6, (t2 - t1) / 1e6, Terrassier.PAR_TICK, (t3 - t6) / 1e6, (t5 - t4) / 1e6, m.ligne()));
            check(m.absents() == 0 && m.colonnesVide() <= encorbellements(plan) && m.terreNue() == 0,
              "contrôle : " + m.ligne() + " ; encorbellements du plan : " + encorbellements(plan));
        }
        finally
        {
            vider(level, o, GRAND);
        }
        helper.succeed();
    }

    /**
     * Amélioration au niveau 2 (mode {@link Sol.Mode#ENTRETIEN}) d'une maison construite sur une pente par le vrai chantier :
     * la colonne creusée au bord de la plateforme est remise à P, et pas une colonne du talus ne bouge.
     */
    @GameTest(template = "empty", batch = "solauto_niveau2", timeoutTicks = 600)
    public static void niveau2SansToucherAuTalus(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        StructurePacks.waitUntilFinishedLoading();
        final Blueprint plan = plan(level, MAISON);
        final IntBinaryOperator pente = (dx, dz) -> o.getY() + Math.floorDiv(dx + R, 3);
        terrain(level, o, pente);
        IColony ville = null;
        ServerPlayer proprio = null;
        try
        {
            proprio = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), "solauto_niveau2"));
            ville = ville(level, proprio, o.offset(0, 0, -R - 16), "Sol auto niveau 2");
            final BlockPos provisoire = ancre(o, plan, o.getY());
            final int p = SolAuto.etudier(level, ville, plan, PACK, MAISON, provisoire, RotationMirror.NONE).conseillee();
            final BlockPos ancre = ancre(o, plan, p + BlueprintTagUtils.getGroundAnchorOffset(plan, 1));
            final Sol.Emprise emprise = SolAuto.emprise(level, plan, PACK, MAISON, ancre, RotationMirror.NONE);

            final IBuilding maison = hutte(level, ville, ancre, ModBlocks.blockHutHome.defaultBlockState(), MAISON);
            final ConstructionSite niveau1 = new ConstructionSite(level, ville, WorkOrderBuilding.create(WorkOrderType.BUILD, maison), maison, plan(level, MAISON), null);
            niveau1.start();
            niveau1.finishNow();
            if (maison.getBuildingLevel() < 1)
            {
                maison.setBuildingLevel(1);
            }
            check(SolAuto.mode(ville, ancre) == Sol.Mode.ENTRETIEN, "la maison de niveau " + maison.getBuildingLevel() + " n'est pas vue en entretien");

            // Le relief de tout ce qui est hors de la plateforme, sur le terrain fabriqué
            final Map<BlockPos, Integer> talus = new HashMap<>();
            for (int x = Math.max(emprise.minX() - Sol.MARGE_MAX - 1, o.getX() - R); x <= Math.min(emprise.maxX() + Sol.MARGE_MAX + 1, o.getX() + R); x++)
            {
                for (int z = Math.max(emprise.minZ() - Sol.MARGE_MAX - 1, o.getZ() - R); z <= Math.min(emprise.maxZ() + Sol.MARGE_MAX + 1, o.getZ() + R); z++)
                {
                    if (emprise.distance(x, z) > 4)
                    {
                        talus.put(new BlockPos(x, 0, z), sol(o, x - o.getX(), z - o.getZ(), null, level));
                    }
                }
            }
            // Un bloc creusé dans la plateforme, contre l'emprise
            final int cx = emprise.minX() - 1;
            final int cz = (emprise.minZ() + emprise.maxZ()) / 2;
            final int avant = sol(o, cx - o.getX(), cz - o.getZ(), null, level);
            check(avant == p, "mise en place : la colonne " + cx + " " + cz + " est à " + avant + ", pas à P " + p);
            level.setBlock(new BlockPos(cx, p, cz), Blocks.AIR.defaultBlockState(), DRAPEAUX);

            final ConstructionSite niveau2 = new ConstructionSite(level, ville, WorkOrderBuilding.create(WorkOrderType.UPGRADE, maison), maison, plan(level, MAISON2),
              null);
            niveau2.start();
            niveau2.finishNow();

            final int remis = sol(o, cx - o.getX(), cz - o.getZ(), null, level);
            check(remis == p, "la colonne creusée n'est pas remise à P " + p + " : " + remis);
            final List<String> bouges = new ArrayList<>();
            talus.forEach((c, y) -> {
                final int maintenant = sol(o, c.getX() - o.getX(), c.getZ() - o.getZ(), null, level);
                if (maintenant != y)
                {
                    bouges.add(c.getX() + " " + c.getZ() + " " + y + "→" + maintenant);
                }
            });
            check(bouges.isEmpty(), bouges.size() + " colonnes du talus ont bougé à l'amélioration : " + bouges.subList(0, Math.min(6, bouges.size())));
            helper.succeed();
        }
        finally
        {
            if (ville != null)
            {
                IColonyManager.getInstance().deleteColonyByWorld(ville.getID(), false, level);
            }
            if (proprio != null)
            {
                ArenaSessionTests.leave(proprio);
            }
            vider(level, o);
            vider(level, o.offset(0, 0, -R - 16), 4);
        }
    }

    /** Ce qu'on lit dans la boîte du plan après sa pose : la surface de chaque colonne, et les cases de sol du plan. */
    private record Releve(int nues, Map<String, Integer> surface, Map<String, Integer> sol, List<String> exemples)
    {
        @Override
        public String toString()
        {
            return nues + " terre nue en surface " + exemples + ", surface " + surface + ", cases de sol du plan " + sol;
        }
    }

    private static Releve releve(final ServerLevel level, final Blueprint plan, final BlockPos ancre)
    {
        final BlockPos origine = ancre.subtract(plan.getPrimaryBlockOffset());
        final BlockState[] palette = plan.getPalette();
        final short[][][] structure = plan.getStructure();
        final Block substitution = com.ldtteam.structurize.blocks.ModBlocks.blockSolidSubstitution.get();
        final Map<String, Integer> surface = new TreeMap<>();
        final Map<String, Integer> sol = new TreeMap<>();
        final List<String> exemples = new ArrayList<>();
        int nues = 0;
        for (int x = 0; x < plan.getSizeX(); x++)
        {
            for (int z = 0; z < plan.getSizeZ(); z++)
            {
                for (int y = 0; y < plan.getSizeY(); y++)
                {
                    if (palette[structure[y][z][x]].is(substitution))
                    {
                        sol.merge(nom(level.getBlockState(origine.offset(x, y, z))), 1, Integer::sum);
                    }
                }
                // La surface de la colonne : le plus haut bloc plein sous le premier bloc non naturel du plan
                for (int y = origine.getY() + plan.getSizeY(); y > origine.getY() - 4; y--)
                {
                    final BlockPos at = new BlockPos(origine.getX() + x, y, origine.getZ() + z);
                    final BlockState s = level.getBlockState(at);
                    if (s.isAir() || !s.blocksMotion())
                    {
                        continue;
                    }
                    if (fr.kodistan.interregne.walls.Terrain.natural(s))
                    {
                        // La terre que le plan nomme lui-même reste la sienne : comptée à part
                        final int py = y - origine.getY();
                        final boolean duPlan = py >= 0 && py < plan.getSizeY() && palette[structure[py][z][x]].getBlock() == s.getBlock();
                        surface.merge(nom(s) + (duPlan ? " du plan" : ""), 1, Integer::sum);
                        if (!duPlan && ControleBati.terreNue(level, at))
                        {
                            nues++;
                            if (exemples.size() < 4)
                            {
                                exemples.add(nom(s) + " " + at.toShortString());
                            }
                        }
                    }
                    break;
                }
            }
        }
        return new Releve(nues, surface, sol, exemples);
    }

    /** Les couches du plan qui ont du sol de substitution, et la part de ses cases à l'air libre (rien au-dessus dans le plan). */
    private static String couches(final Blueprint plan)
    {
        final BlockState[] palette = plan.getPalette();
        final short[][][] structure = plan.getStructure();
        final Block substitution = com.ldtteam.structurize.blocks.ModBlocks.blockSolidSubstitution.get();
        final StringBuilder s = new StringBuilder("ancre de sol " + BlueprintTagUtils.getGroundAnchorOffset(plan, 1) + ", bloc principal y "
                                                  + plan.getPrimaryBlockOffset().getY());
        for (int y = 0; y < plan.getSizeY(); y++)
        {
            int n = 0;
            int ouvertes = 0;
            int air = 0;
            for (int z = 0; z < plan.getSizeZ(); z++)
            {
                for (int x = 0; x < plan.getSizeX(); x++)
                {
                    final BlockState c = palette[structure[y][z][x]];
                    air += c.isAir() ? 1 : 0;
                    if (c.is(substitution))
                    {
                        n++;
                        ouvertes += y + 1 >= plan.getSizeY() || palette[structure[y + 1][z][x]].isAir() ? 1 : 0;
                    }
                }
            }
            if (n > 0 || y <= 2)
            {
                s.append(String.format(Locale.ROOT, " ; couche %d : %d de sol (%d à l'air), %d d'air", y, n, ouvertes, air));
            }
        }
        return s.toString();
    }

    /** Retire les 2 blocs du dessus dans la boîte du plan et 3 colonnes autour : la terre à nu à P, sans peau. */
    private static void deblaiBrut(final ServerLevel level, final Blueprint plan, final BlockPos ancre, final int p)
    {
        final BlockPos origine = ancre.subtract(plan.getPrimaryBlockOffset());
        for (int x = -3; x < plan.getSizeX() + 3; x++)
        {
            for (int z = -3; z < plan.getSizeZ() + 3; z++)
            {
                for (int y = p + 1; y <= p + 2; y++)
                {
                    level.setBlock(new BlockPos(origine.getX() + x, y, origine.getZ() + z), Blocks.AIR.defaultBlockState(), DRAPEAUX);
                }
            }
        }
    }

    private static String nom(final BlockState s)
    {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
    }

    /** Pose le plan comme nos chantiers depuis la v2 : le sol du plan par {@link InstantBuildHandler#solPour}. */
    private static void poserV2(final ServerLevel level, final Blueprint plan, final BlockPos ancre)
    {
        final PlaceStructureOperation operation = new PlaceStructureOperation(new StructurePlacer(new PlaceurV2(level, ancre, plan)), null);
        int appels = 0;
        while (!operation.apply(level))
        {
            if (++appels > 1_000_000)
            {
                throw new GameTestAssertException("la pose du plan ne finit pas");
            }
        }
    }

    /** Le placeur de Structurize avec les règles de sol d'{@link InstantBuildHandler}, sans ordre de travail ni chantier. */
    private static final class PlaceurV2 extends CreativeStructureHandler
    {
        private final Map<Long, BlockState> peaux = new HashMap<>();

        PlaceurV2(final ServerLevel level, final BlockPos ancre, final Blueprint plan)
        {
            super(level, ancre, plan, RotationMirror.NONE, true);
        }

        @Override
        public BlockState getSolidBlockForPos(final BlockPos pos, final Function<BlockPos, BlockState> virtuel)
        {
            return InstantBuildHandler.solPour(getWorld(), pos, virtuel, peaux);
        }

        @Override
        public boolean shouldBlocksBeConsideredEqual(final BlockState a, final BlockState b)
        {
            return InstantBuildHandler.memeBloc(a, b, () -> super.shouldBlocksBeConsideredEqual(a, b));
        }

        @Override
        public void onCompletion()
        {
            super.onCompletion();
            InstantBuildHandler.habiller(getWorld(), getBluePrint(), this::getProgressPosInWorld, peaux);
        }
    }

    /** Chênes de 5 blocs tous les 6 colonnes, couronne de rayon 2. */
    private static void arbres(final ServerLevel level, final BlockPos o, final int r, final IntBinaryOperator hauteur)
    {
        final BlockState buche = Blocks.OAK_LOG.defaultBlockState();
        final BlockState feuille = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
        for (int dx = -r + 4; dx <= r - 4; dx += 6)
        {
            for (int dz = -r + 4; dz <= r - 4; dz += 6)
            {
                final BlockPos pied = o.offset(dx, 0, dz).atY(hauteur.applyAsInt(dx, dz) + 1);
                for (int dy = 0; dy < 5; dy++)
                {
                    level.setBlock(pied.above(dy), buche, DRAPEAUX);
                }
                boule(level, pied.above(5), 2, feuille);
            }
        }
    }

    /**
     * Hôtel de ville sur une pente douce, la ville n'existant pas encore : le plan aplanit (aucune colonne intouchable sous
     * l'emprise), la baguette ne refuse rien pour le sol, et le bâtiment posé n'a ni vide dessous ni bloc manquant.
     */
    @GameTest(template = "empty", batch = "solauto_hotel", timeoutTicks = 300)
    public static void hotelDeVilleSansVille(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        StructurePacks.waitUntilFinishedLoading();
        final IntBinaryOperator douce = (dx, dz) -> o.getY() + Math.floorDiv(dx + dz + 2 * R, 6);
        terrain(level, o, douce);
        try
        {
            final Blueprint plan = plan(level, HOTEL);
            final BlockPos provisoire = ancre(o, plan, o.getY());
            final int p = SolAuto.etudier(level, null, plan, PACK, HOTEL, provisoire, RotationMirror.NONE).conseillee();
            final BlockPos ancre = ancre(o, plan, p + BlueprintTagUtils.getGroundAnchorOffset(plan, 1));
            check(IColonyManager.getInstance().getColonyByPosFromWorld(level, ancre) == null, "mise en place : une ville existe déjà ici");
            final SolAuto.Etude etude = SolAuto.etudier(level, null, plan, PACK, HOTEL, ancre, RotationMirror.NONE);
            final Sol.Emprise emprise = etude.emprise();
            int dures = 0;
            for (int x = emprise.minX(); x <= emprise.maxX(); x++)
            {
                for (int z = emprise.minZ(); z <= emprise.maxZ(); z++)
                {
                    dures += etude.carte().en(x, z).a(Sol.INTOUCHABLE) ? 1 : 0;
                }
            }
            check(dures == 0, dures + " colonnes intouchables sous l'hôtel de ville sans ville");
            final Sol.Plan sol = etude.plan();
            check(sol.verdict() == Sol.Verdict.APLANIR, "pente douce : " + sol.verdict() + " " + sol.raison());
            check(SolAuto.refus(level, null, plan, PACK, HOTEL, ancre, RotationMirror.NONE) == null, "la baguette refuse le sol de l'hôtel de ville");
            // La baguette pose sans prendre de bloc : y renoncer n'en rend aucun, même inventaire plein
            final ServerPlayer joueur = joueur(level, "solauto_hotel", new ArrayList<>());
            joueur.moveTo(o.getX() + 0.5, o.getY() + 60, o.getZ() + 0.5);
            final net.minecraft.world.item.Item bloc = plan.getBlockState(plan.getPrimaryBlockOffset()).getBlock().asItem();
            for (int i = 0; i < 36; i++)
            {
                joueur.getInventory().setItem(i, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIRT, 64));
            }
            new SurvivalHandler().handle(plan, PACK, HOTEL, false, level, joueur, ancre, RotationMirror.NONE);
            check(level.getBlockState(ancre).getBlock().asItem() == bloc, "la baguette n'a pas posé l'hôtel de ville");
            renoncer(joueur, ancre);
            check(level.getBlockState(ancre).isAir(), "renoncer laisse l'hôtel de ville posé");
            joueur.getInventory().clearContent();
            new SurvivalHandler().handle(plan, PACK, HOTEL, false, level, joueur, ancre, RotationMirror.NONE);
            check(level.getBlockState(ancre).getBlock().asItem() == bloc, "la seconde pose n'a pas posé l'hôtel de ville");
            renoncer(joueur, ancre);
            check(level.getBlockState(ancre).isAir() && joueur.getInventory().countItem(bloc) == 0, "renoncer donne un bloc d'hôtel de ville");
            Terrassier.appliquer(level, sol.cibles(), sol.hauteur(), -1, ancre);
            poser(level, plan, ancre);
            solPlein(level, emprise, sol.hauteur());
            final ControleBati.Mesure m = ControleBati.mesurer(level, "hôtel de ville", plan, ancre, sol.hauteur());
            check(m.absents() == 0 && m.colonnesVide() <= encorbellements(plan), "contrôle : " + m.ligne() + " ; encorbellements du plan : " + encorbellements(plan));
            helper.succeed();
        }
        finally
        {
            vider(level, o);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Outils

    /** Ce que le serveur fait quand le joueur renonce à fonder. */
    private static void renoncer(final ServerPlayer joueur, final BlockPos ancre)
    {
        try
        {
            final var message = com.minecolonies.core.network.messages.server.PickupBlockMessage.class;
            final var recu = message.getDeclaredMethod("onExecute", net.neoforged.neoforge.network.handling.IPayloadContext.class, ServerPlayer.class);
            recu.setAccessible(true);
            recu.invoke(new com.minecolonies.core.network.messages.server.PickupBlockMessage(ancre), null, joueur);
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException(e);
        }
    }

    private static void refuse(final ServerLevel level, final ServerPlayer joueur, final List<String> recus, final BlockPos o, final String raison,
      final int decalage)
    {
        final Blueprint plan = plan(level, HOTEL);
        final BlockPos provisoire = ancre(o, plan, o.getY());
        final int p = SolAuto.etudier(level, null, plan, PACK, HOTEL, provisoire, RotationMirror.NONE).conseillee();
        final BlockPos ancre = ancre(o, plan, p + decalage + BlueprintTagUtils.getGroundAnchorOffset(plan, 1));
        recus.clear();
        new SurvivalHandler().handle(plan, PACK, HOTEL, false, level, joueur, ancre, RotationMirror.NONE);
        check(recus.stream().anyMatch(m -> m.startsWith(raison)), "refus attendu « " + raison + " », reçu : " + recus);
        check(!(level.getBlockState(ancre).getBlock() instanceof com.minecolonies.core.blocks.huts.BlockHutTownHall), "la hutte a été posée malgré « " + raison + " »");
        check(!ConstructionManager.siteAt(ancre), "un chantier a démarré malgré « " + raison + " »");
        check(IColonyManager.getInstance().getColonyByPosFromWorld(level, ancre) == null, "une ville a été fondée malgré « " + raison + " »");
    }

    /**
     * Colonnes où le plan lui-même met de l'air sous son plus bas bloc (un étage en encorbellement, une galerie) : ce vide est
     * celui du plan, sur terrain plat comme ailleurs (mesure « avant » : 5 pour la résidence, 1 pour l'hôtel de ville), et
     * {@link ControleBati} le compte en (b).
     */
    private static int encorbellements(final Blueprint plan)
    {
        final BlockState[] palette = plan.getPalette();
        final short[][][] structure = plan.getStructure();
        int n = 0;
        for (int z = 0; z < plan.getSizeZ(); z++)
        {
            for (int x = 0; x < plan.getSizeX(); x++)
            {
                for (int y = 0; y < plan.getSizeY(); y++)
                {
                    final BlockState s = palette[structure[y][z][x]];
                    final boolean placeholder = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals("structurize")
                                                  && !s.is(com.ldtteam.structurize.blocks.ModBlocks.blockSolidSubstitution.get());
                    if (s.isAir() || placeholder)
                    {
                        continue;
                    }
                    n += y > 0 && palette[structure[y - 1][z][x]].isAir() ? 1 : 0;
                    break;
                }
            }
        }
        return n;
    }

    /** Sous toute l'emprise, la case P − 1 est pleine (ni air ni fluide). */
    private static void solPlein(final ServerLevel level, final Sol.Emprise emprise, final int p)
    {
        final List<String> vides = new ArrayList<>();
        for (int x = emprise.minX(); x <= emprise.maxX(); x++)
        {
            for (int z = emprise.minZ(); z <= emprise.maxZ(); z++)
            {
                final BlockState s = level.getBlockState(new BlockPos(x, p - 1, z));
                if (s.isAir() || !s.getFluidState().isEmpty())
                {
                    vides.add(x + " " + z + " " + s.getBlock());
                }
            }
        }
        check(vides.isEmpty(), vides.size() + " colonnes sans sol plein à P − 1 = " + (p - 1) + " : " + vides.subList(0, Math.min(6, vides.size())));
    }

    private static Blueprint plan(final ServerLevel level, final String path)
    {
        final Blueprint plan = StructurePacks.getBlueprint(PACK, path, true, level.registryAccess());
        if (plan == null)
        {
            throw new GameTestAssertException("plan introuvable : " + PACK + " / " + path);
        }
        return plan;
    }

    /** L'ancre du plan centré sur o, à la hauteur y. */
    private static BlockPos ancre(final BlockPos o, final Blueprint plan, final int y)
    {
        final BlockPos offset = plan.getPrimaryBlockOffset();
        return new BlockPos(o.getX() - plan.getSizeX() / 2 + offset.getX(), y, o.getZ() - plan.getSizeZ() / 2 + offset.getZ());
    }

    /** Pose le plan comme nos chantiers, avec le placeur créatif de Structurize. */
    private static void poser(final ServerLevel level, final Blueprint plan, final BlockPos ancre)
    {
        final PlaceStructureOperation operation = new PlaceStructureOperation(
          new StructurePlacer(new CreativeStructureHandler(level, ancre, plan, RotationMirror.NONE, true)), null);
        int appels = 0;
        while (!operation.apply(level))
        {
            if (++appels > 1_000_000)
            {
                throw new GameTestAssertException("la pose du plan ne finit pas");
            }
        }
    }

    private static int sol(final BlockPos o, final int dx, final int dz, final IntBinaryOperator hauteur)
    {
        return hauteur.applyAsInt(dx, dz);
    }

    private static int sol(final BlockPos o, final int dx, final int dz, @Nullable final IntBinaryOperator hauteur, final ServerLevel level)
    {
        return fr.kodistan.interregne.walls.Terrain.probe(level, o.getX() + dx, o.getZ() + dz).ground();
    }

    /** Pierre, trois de terre, herbe à la hauteur donnée ; air au-dessus. */
    private static void terrain(final ServerLevel level, final BlockPos o, final IntBinaryOperator hauteur)
    {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -R; dx <= R; dx++)
        {
            for (int dz = -R; dz <= R; dz++)
            {
                final int h = hauteur.applyAsInt(dx, dz);
                for (int y = o.getY() - BAS; y < o.getY() + HAUT; y++)
                {
                    final Block b = y > h ? Blocks.AIR : y == h ? Blocks.GRASS_BLOCK : y >= h - 3 ? Blocks.DIRT : Blocks.STONE;
                    pos.set(o.getX() + dx, y, o.getZ() + dz);
                    if (!level.getBlockState(pos).is(b))
                    {
                        level.setBlock(pos, b.defaultBlockState(), DRAPEAUX);
                    }
                }
            }
        }
    }

    /**
     * Pierre, trois de terre, herbe à la hauteur donnée, sur un demi-côté {@code r}, dans un espace déjà vide : plein depuis
     * le bas du terrain, ou seulement une croûte de 5 blocs (pour les refus, où rien n'est terrassé).
     */
    private static void terrain(final ServerLevel level, final BlockPos o, final int r, final IntBinaryOperator hauteur, final boolean plein)
    {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++)
        {
            for (int dz = -r; dz <= r; dz++)
            {
                final int h = Math.min(hauteur.applyAsInt(dx, dz), o.getY() + (r == GRAND ? HAUT_CIEL : HAUT) - 1);
                for (int y = plein ? o.getY() - BAS : Math.max(o.getY() - BAS, h - 4); y <= h; y++)
                {
                    final Block b = y == h ? Blocks.GRASS_BLOCK : y >= h - 3 ? Blocks.DIRT : Blocks.STONE;
                    level.setBlock(pos.set(o.getX() + dx, y, o.getZ() + dz), b.defaultBlockState(), DRAPEAUX);
                }
            }
        }
    }

    private static void vider(final ServerLevel level, final BlockPos o)
    {
        vider(level, o, R);
    }

    /** Le grand terrain ({@link #GRAND}) est vidé jusqu'à {@link #HAUT_CIEL} : il est posé en l'air, loin des autres tests. */
    private static void vider(final ServerLevel level, final BlockPos o, final int r)
    {
        // Les arbres dépassent le terrain de 8 : un reste dans le ciel fait de l'ombre aux tests posés dessous ensuite
        final int haut = r == GRAND ? HAUT_CIEL + 10 : HAUT;
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++)
        {
            for (int dz = -r; dz <= r; dz++)
            {
                for (int y = o.getY() - BAS; y < o.getY() + haut; y++)
                {
                    pos.set(o.getX() + dx, y, o.getZ() + dz);
                    if (!level.getBlockState(pos).isAir())
                    {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), DRAPEAUX);
                    }
                }
            }
        }
        // Rien ne doit traîner pour le test suivant (une porte cassée laisse son objet)
        level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class,
          new net.minecraft.world.phys.AABB(o.getX() - r, o.getY() - BAS, o.getZ() - r, o.getX() + r + 1, o.getY() + haut, o.getZ() + r + 1),
          e -> !(e instanceof ServerPlayer)).forEach(net.minecraft.world.entity.Entity::discard);
    }

    /** Tronc de 2 × 2 sur 26 blocs, couronne de rayon 3, une branche à mi-hauteur avec ses feuilles. */
    private static BoundingBox grandArbre(final ServerLevel level, final BlockPos pied)
    {
        final BlockState buche = Blocks.OAK_LOG.defaultBlockState();
        final BlockState feuille = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
        final int haut = 26;
        for (int dy = 0; dy < haut; dy++)
        {
            for (int dx = 0; dx <= 1; dx++)
            {
                for (int dz = 0; dz <= 1; dz++)
                {
                    level.setBlock(pied.offset(dx, dy, dz), buche, DRAPEAUX);
                }
            }
        }
        final BlockState branche = buche.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
        for (int dx = 2; dx <= 5; dx++)
        {
            level.setBlock(pied.offset(dx, 14, 0), branche, DRAPEAUX);
        }
        boule(level, pied.offset(6, 14, 0), 2, feuille);
        boule(level, pied.offset(0, haut, 0), 3, feuille);
        return new BoundingBox(pied.getX() - 4, pied.getY(), pied.getZ() - 4, pied.getX() + 9, pied.getY() + haut + 4, pied.getZ() + 5);
    }

    private static void boule(final ServerLevel level, final BlockPos centre, final int r, final BlockState feuille)
    {
        for (final BlockPos at : BlockPos.betweenClosed(centre.offset(-r, -r, -r), centre.offset(r, r, r)))
        {
            if (at.distSqr(centre) <= r * r + 1 && level.getBlockState(at).isAir())
            {
                level.setBlock(at, feuille, DRAPEAUX);
            }
        }
    }

    /** Une vraie ville (hôtel de ville seul, sur une dalle de pierre), sans l'événement de fondation (aucun lissage du territoire). */
    private static IColony ville(final ServerLevel level, final ServerPlayer proprio, final BlockPos hall, final String nom)
    {
        for (int dx = -2; dx <= 2; dx++)
        {
            for (int dz = -2; dz <= 2; dz++)
            {
                level.setBlock(hall.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        final BlockState etat = ModBlocks.blockHutTownHall.defaultBlockState();
        level.setBlock(hall, etat, Block.UPDATE_ALL);
        ModBlocks.blockHutTownHall.setPlacedBy(level, hall, etat, null, ItemStack.EMPTY);
        if (!(level.getBlockEntity(hall) instanceof AbstractTileEntityColonyBuilding hut))
        {
            throw new GameTestAssertException("pas d'entité de hutte d'hôtel de ville");
        }
        hut.setStructurePack(StructurePacks.getStructurePack(PACK));
        hut.setBlueprintPath(HOTEL);
        final IColony ville = IColonyManager.getInstance().createColony(level, hall, proprio, nom, PACK);
        if (ville == null)
        {
            throw new GameTestAssertException("la ville n'a pas pu être fondée");
        }
        ville.getBuildingManager().addNewBuilding(hut, level);
        return ville;
    }

    /** Une hutte de la ville posée à la main, au niveau 0, avec son plan. */
    private static IBuilding hutte(final ServerLevel level, final IColony ville, final BlockPos pos, final BlockState etat, final String chemin)
    {
        level.setBlock(pos, etat, Block.UPDATE_ALL);
        etat.getBlock().setPlacedBy(level, pos, etat, null, ItemStack.EMPTY);
        if (!(level.getBlockEntity(pos) instanceof AbstractTileEntityColonyBuilding hut))
        {
            throw new GameTestAssertException("pas d'entité de hutte en " + pos.toShortString());
        }
        hut.setStructurePack(StructurePacks.getStructurePack(PACK));
        hut.setBlueprintPath(chemin);
        // Le bloc de hutte s'enregistre déjà dans la ville qui couvre sa position (setPlacedBy)
        IBuilding b = ville.getBuildingManager().getBuilding(pos);
        if (b == null)
        {
            b = ville.getBuildingManager().addNewBuilding(hut, level);
        }
        if (b == null)
        {
            throw new GameTestAssertException("la hutte n'a pas été enregistrée");
        }
        b.setStructurePack(PACK);
        b.setBlueprintPath(chemin);
        return b;
    }

    private static ServerPlayer joueur(final ServerLevel level, final String nom, final List<String> recus)
    {
        final CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), nom), false);
        final ServerPlayer player = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        new ServerGamePacketListenerImpl(level.getServer(), connection, player, cookie)
        {
            @Override
            public void send(final Packet<?> packet, @Nullable final PacketSendListener listener)
            {
                if (packet instanceof final ClientboundSystemChatPacket chat)
                {
                    recus.add(chat.content().getString());
                }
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
}
