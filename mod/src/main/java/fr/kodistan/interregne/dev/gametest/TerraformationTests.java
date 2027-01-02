package fr.kodistan.interregne.dev.gametest;

import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.PlacementOverlap;
import fr.kodistan.interregne.terrain.Brosse;
import fr.kodistan.interregne.terrain.RegleBrosse;
import fr.kodistan.interregne.terrain.Faconnage;
import fr.kodistan.interregne.terrain.Sol;
import fr.kodistan.interregne.terrain.TerraFinPayload;
import fr.kodistan.interregne.terrain.TerraHistoirePayload;
import fr.kodistan.interregne.terrain.TerraPassePayload;
import fr.kodistan.interregne.terrain.Terraformation;
import fr.kodistan.interregne.terrain.Terrassier;
import fr.kodistan.interregne.tutorial.Parcours;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowyDirtBlock;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.IntBinaryOperator;

/**
 * La brosse côté serveur (terraformation v2, T4 ; conception 2.5) : passes écrites en quelques ticks, annuler et
 * rétablir exacts bloc pour bloc (arbres, neige, bambou, nid d'abeilles), colonnes bâties gardées, règles A6 une par
 * test, journal de façonnage et limite tenus malgré une déconnexion, bit {@code bloque}, tuto à la première passe, et la
 * charge du plus gros pinceau tenu 30 s par deux joueurs (temps maximal d'un tick écrit dans le journal du serveur).
 * Chaque test fabrique son terrain et sa ville, dans son propre lot, et les retire à la fin.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class TerraformationTests
{
    private static final String PACK = "Medieval Spruce";
    private static final String MAISON = "fundamentals/residence1.blueprint";
    private static final String HOTEL = "fundamentals/townhall1.blueprint";
    private static final int R = 24;
    private static final int BAS = 8;
    private static final int HAUT = 30;
    private static final int DRAPEAUX = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private static int prochainGeste = 1;

    private TerraformationTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Mise en scène

    private static final class Scene
    {
        final GameTestHelper helper;
        final ServerLevel level;
        final BlockPos o;
        final int h;
        final int rx;
        final int rz;
        final BlockPos hall;
        final List<ServerPlayer> joueurs = new ArrayList<>();
        final List<Runnable> menage = new ArrayList<>();
        IColony ville;

        Scene(final GameTestHelper helper, final BlockPos o, final int rx, final int rz)
        {
            this.helper = helper;
            this.level = helper.getLevel();
            this.o = o;
            this.h = o.getY() + 4;
            this.rx = rx;
            this.rz = rz;
            this.hall = o.offset(0, 4, -(rz + 14));
        }

        ServerPlayer joueur()
        {
            return joueurs.get(0);
        }

        int x(final int dx)
        {
            return o.getX() + dx;
        }

        int z(final int dz)
        {
            return o.getZ() + dz;
        }
    }

    /** Une suite d'étapes jouée un tick après l'autre : une étape rend vrai quand elle est faite. */
    private static final class Script
    {
        final List<BooleanSupplier> etapes = new ArrayList<>();

        Script faire(final Runnable r)
        {
            etapes.add(() -> {
                r.run();
                return true;
            });
            return this;
        }

        /** L'étape suivante se joue {@code ticks} ticks plus tard. */
        Script attendre(final int ticks)
        {
            final int[] n = {0};
            etapes.add(() -> n[0]++ >= ticks);
            return this;
        }

        Script jusqua(final BooleanSupplier condition)
        {
            etapes.add(condition);
            return this;
        }
    }

    private static Scene scene(final GameTestHelper helper, final String nom, final int rx, final int rz, final IntBinaryOperator hauteur, final boolean tuto)
    {
        final Scene s = new Scene(helper, helper.absolutePos(new BlockPos(1, BAS, 1)), rx, rz);
        StructurePacks.waitUntilFinishedLoading();
        terrain(s.level, s.o, rx, rz, hauteur);
        final ServerPlayer joueur = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), nom));
        joueur.moveTo(s.o.getX() + 0.5, s.h + 20, s.o.getZ() + 0.5);
        s.joueurs.add(joueur);
        s.ville = ville(s.level, joueur, s.hall, nom);
        Faconnage.get(s.level).oublier(s.ville.getID());
        if (!tuto)
        {
            Tutorial.exempt(s.ville);
        }
        for (final int[] coin : new int[][] {{-rx, -rz}, {rx, -rz}, {-rx, rz}, {rx, rz}})
        {
            if (!s.ville.isCoordInColony(s.level, new BlockPos(s.x(coin[0]), 0, s.z(coin[1]))))
            {
                nettoyer(s);
                throw new GameTestAssertException("mise en place : le coin " + coin[0] + "," + coin[1] + " est hors de la ville");
            }
        }
        return s;
    }

    private static void jouer(final Scene s, final Script script)
    {
        final int[] i = {0};
        final boolean[] fini = {false};
        final java.util.concurrent.CompletableFuture<?>[] lumiere = {null};
        s.helper.onEachTick(() -> {
            if (fini[0])
            {
                // La lumière en retard ferait tomber les tests d'éclairage qui suivent (la salle de tir)
                if (lumiere[0] != null && lumiere[0].isDone())
                {
                    s.helper.succeed();
                }
                // The test server ticks far faster than real time: 1200 empty ticks went by before the light was done
                java.util.concurrent.locks.LockSupport.parkNanos(5_000_000L);
                return;
            }
            try
            {
                while (i[0] < script.etapes.size() && script.etapes.get(i[0]).getAsBoolean())
                {
                    i[0]++;
                }
            }
            catch (final RuntimeException e)
            {
                fini[0] = true;
                nettoyer(s);
                throw e;
            }
            if (i[0] >= script.etapes.size())
            {
                fini[0] = true;
                nettoyer(s);
                lumiere[0] = s.level.getChunkSource().getLightEngine().waitForPendingTasks(s.o.getX() >> 4, s.o.getZ() >> 4);
            }
        });
    }

    private static void nettoyer(final Scene s)
    {
        for (final ServerPlayer j : s.joueurs)
        {
            if (s.level.getServer().getPlayerList().getPlayer(j.getUUID()) == j)
            {
                ArenaSessionTests.leave(j);
            }
        }
        for (final Runnable r : s.menage)
        {
            r.run();
        }
        if (s.ville != null)
        {
            IColonyManager.getInstance().deleteColonyByWorld(s.ville.getID(), false, s.level);
        }
        vider(s.level, s.o, s.rx, s.rz);
        vider(s.level, s.hall.offset(0, -4, 0), 4, 4);
    }

    private static ServerPlayer membre(final Scene s, final String nom)
    {
        final ServerPlayer j = ArenaSessionTests.join(s.helper, new GameProfile(UUID.randomUUID(), nom));
        j.moveTo(s.o.getX() + 0.5, s.h + 20, s.o.getZ() + 0.5);
        s.ville.getPermissions().addPlayer(j.getGameProfile(), s.ville.getPermissions().getRankOfficer());
        s.joueurs.add(j);
        return j;
    }

    /** Une marche à l'ouest, plus haute de {@code haut} : Aplanir pris là-haut puis glissé vers l'est monte le terrain plat. */
    private static IntBinaryOperator marche(final int bord, final int haut)
    {
        return (dx, dz) -> dx <= bord ? haut : 0;
    }

    /** Une colonne plus haute d'un bloc : Aplanir pris dessus monte le terrain plat autour. */
    private static void butte(final Scene s, final int dx, final int dz)
    {
        s.level.setBlock(new BlockPos(s.x(dx), s.h, s.z(dz)), Blocks.DIRT.defaultBlockState(), DRAPEAUX);
        s.level.setBlock(new BlockPos(s.x(dx), s.h + 1, s.z(dz)), Blocks.GRASS_BLOCK.defaultBlockState(), DRAPEAUX);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Gestes

    private static void passe(final Scene s, final ServerPlayer j, final int geste, final boolean debut, final Brosse.Mode mode, final int d,
      final int x, final int z)
    {
        Terraformation.recevoirPasse(j, new TerraPassePayload(s.ville.getID(), geste, debut, mode.ordinal(), d, false, x, z));
    }

    /** Attend que les plans des bâtiments soient lus : sinon le geste s'ouvre quelques ticks plus tard, et un délai compté le manque. */
    private static Script plansLus(final Script sc, final Scene s)
    {
        return sc.jusqua(() -> PlacementOverlap.plateauxLus(s.level, s.ville.getBuildingManager().getBuildings().values()));
    }

    /** Un geste entier : une passe par tick sur ces centres (coordonnées relatives à o), la fin, puis l'attente qu'il soit écrit. */
    private static Script geste(final Script sc, final Scene s, final ServerPlayer j, final Brosse.Mode mode, final int d,
      final int[]... centres)
    {
        final int id = prochainGeste++;
        for (int k = 0; k < centres.length; k++)
        {
            final boolean debut = k == 0;
            final int[] c = centres[k];
            sc.faire(() -> passe(s, j == null ? s.joueur() : j, id, debut, mode, d, s.x(c[0]), s.z(c[1]))).attendre(1);
        }
        return sc.faire(() -> Terraformation.recevoirFin(j == null ? s.joueur() : j, new TerraFinPayload(id))).jusqua(() -> !Terraformation.actif(j == null ? s.joueur() : j));
    }

    private static Script histoire(final Script sc, final Scene s, final ServerPlayer j, final boolean retablir)
    {
        return sc.faire(() -> Terraformation.recevoirHistoire(j, new TerraHistoirePayload(s.ville.getID(), retablir))).jusqua(() -> !Terraformation.actif(j));
    }

    private static int sol(final Scene s, final int dx, final int dz)
    {
        return Terrain.probe(s.level, s.x(dx), s.z(dz)).ground();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // A1 : temps réel

    /** Une passe du pinceau 9 est écrite dans le monde en 2 ticks ; une du pinceau 21, en 5. */
    @GameTest(template = "empty", batch = "terra_temps_reel", timeoutTicks = 1200)
    public static void passeEcriteEnDeuxTicks(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_temps_reel", R, R, (dx, dz) -> dx == 0 && dz == 0 ? 1 : 0, false);
        final int h = s.h;
        final int petit = prochainGeste++;
        final int grand = prochainGeste++;
        final Script sc = new Script();
        plansLus(sc, s).faire(() -> passe(s, s.joueur(), petit, true, Brosse.Mode.APLANIR, 9, s.x(0), s.z(0))).attendre(2)
          .faire(() -> check(sol(s, 3, 0) == h + 1 && s.level.getBlockState(new BlockPos(s.x(3), h + 1, s.z(0))).is(Blocks.GRASS_BLOCK),
            "pinceau 9 : la passe n'est pas écrite 2 ticks après (sol " + sol(s, 3, 0) + " au lieu de " + (h + 1) + ")"))
          .faire(() -> Terraformation.recevoirFin(s.joueur(), new TerraFinPayload(petit))).jusqua(() -> !Terraformation.actif(s.joueur()))
          .faire(() -> passe(s, s.joueur(), grand, true, Brosse.Mode.APLANIR, 21, s.x(0), s.z(0))).attendre(5)
          .faire(() -> check(sol(s, 0, 0) == h + 1 && sol(s, 8, 0) == h + 1 && sol(s, 0, -8) == h + 1,
            "pinceau 21 : la passe n'est pas écrite 5 ticks après (centre " + sol(s, 0, 0) + ", à 8 colonnes " + sol(s, 8, 0) + ")"))
          .faire(() -> Terraformation.recevoirFin(s.joueur(), new TerraFinPayload(grand))).jusqua(() -> !Terraformation.actif(s.joueur()))
          .faire(() -> check(Terraformation.etat(s.joueur()).annulables() == 2, "deux gestes annulables attendus : " + Terraformation.etat(s.joueur())));
        jouer(s, sc);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // A4 : annuler, rétablir

    /** Où sont les arbres du test, chacun sur une butte d'un bloc. */
    private static final int[][] ARBRES = {{-12, -14}, {10, -14}, {-12, 6}, {10, 6}, {-1, -4}};

    /** Des rangées de bosses et de creux de 2 blocs, et une butte sous chaque arbre : chaque geste a de quoi changer. */
    private static int bosses(final int dx, final int dz)
    {
        for (final int[] a : ARBRES)
        {
            if (Math.abs(dx - a[0]) <= 3 && Math.abs(dz - a[1]) <= 2)
            {
                return 1;
            }
        }
        return (Math.floorMod(dx, 11) == 3 ? 2 : 0) - (Math.floorMod(dz, 10) == 4 ? 2 : 0);
    }

    /**
     * 20 gestes de modes mêlés sur un terrain avec arbres, neige, bambou et nid d'abeilles ; 20 annulations rendent le
     * monde d'origine bloc pour bloc (le nid avec son entité) ; 20 rétablissements rendent l'état d'après les gestes.
     */
    @GameTest(template = "empty", batch = "terra_historique", timeoutTicks = 1500)
    public static void vingtGestesAnnulesPuisRetablis(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_historique", R, R, TerraformationTests::bosses, false);
        final GameRules.IntegerValue tick = s.level.getGameRules().getRule(GameRules.RULE_RANDOMTICKING);
        final int vitesse = tick.get();
        // Le monde ne doit changer que par les gestes : pas d'herbe qui pousse ni de feuille qui tombe pendant le test
        tick.set(0, s.level.getServer());
        s.menage.add(() -> tick.set(vitesse, s.level.getServer()));
        final int h = s.h;
        final int[][] arbres = ARBRES;
        for (final int[] a : arbres)
        {
            check(arbre(s.level, new BlockPos(s.x(a[0]), h + 2, s.z(a[1]))), "mise en place : arbre non posé en " + a[0] + "," + a[1]);
        }
        final BlockPos nid = new BlockPos(s.x(arbres[0][0] + 1), h + 3, s.z(arbres[0][1]));
        s.level.setBlock(nid, Blocks.BEE_NEST.defaultBlockState(), Block.UPDATE_ALL);
        check(s.level.getBlockEntity(nid) instanceof BeehiveBlockEntity, "mise en place : nid sans entité");
        for (int y = 1; y <= 5; y++)
        {
            s.level.setBlock(new BlockPos(s.x(arbres[1][0] + 3), h + 1 + y, s.z(arbres[1][1] + 1)), Blocks.BAMBOO.defaultBlockState(), DRAPEAUX);
        }
        for (final int[] a : arbres)
        {
            for (int dx = -2; dx <= 2; dx++)
            {
                for (int dz = 3; dz <= 7; dz++)
                {
                    final BlockPos herbe = new BlockPos(s.x(a[0] + dx), h, s.z(a[1] + dz));
                    if (s.level.getBlockState(herbe).is(Blocks.GRASS_BLOCK) && s.level.getBlockState(herbe.above()).isAir())
                    {
                        s.level.setBlock(herbe, Blocks.GRASS_BLOCK.defaultBlockState().setValue(SnowyDirtBlock.SNOWY, true), DRAPEAUX);
                        s.level.setBlock(herbe.above(), Blocks.SNOW.defaultBlockState(), DRAPEAUX);
                    }
                }
            }
        }
        final List<BlockState> origine = new ArrayList<>();
        final List<BlockState> apres = new ArrayList<>();
        final Script sc = new Script();
        // Les arbres posés finissent leurs mises à jour avant la photo
        sc.attendre(20).faire(() -> origine.addAll(cliche(s)));
        for (final int[] a : arbres)
        {
            final int x = a[0];
            final int z = a[1];
            geste(sc, s, s.joueur(), Brosse.Mode.APLANIR, 7, new int[] {x + 5, z}, new int[] {x + 3, z + 1}, new int[] {x + 2, z}, new int[] {x, z});
            geste(sc, s, s.joueur(), Brosse.Mode.APLANIR, 3, new int[] {x, z + 8}, new int[] {x, z + 7}, new int[] {x, z + 6}, new int[] {x, z + 5});
            geste(sc, s, s.joueur(), Brosse.Mode.LISSER, 5, new int[] {x, z + 5}, new int[] {x + 1, z + 5}, new int[] {x, z + 6}, new int[] {x, z + 5});
            geste(sc, s, s.joueur(), Brosse.Mode.LISSER, 7, new int[] {x, z + 8}, new int[] {x, z + 8}, new int[] {x, z + 8}, new int[] {x, z + 8});
        }
        sc.faire(() -> {
            check(Terraformation.etat(s.joueur()).annulables() == 20, "20 gestes annulables attendus : " + Terraformation.etat(s.joueur()));
            check(!s.level.getBlockState(nid).is(Blocks.BEE_NEST), "le nid n'a pas été retiré par les gestes");
            check(diff(origine, cliche(s)) > 0, "les gestes n'ont rien changé");
            apres.addAll(cliche(s));
            InterregneMod.LOGGER.info("[Terraformation] 20 gestes en forêt : {} positions dans l'historique", Terraformation.positions(s.joueur()));
        });
        for (int k = 0; k < 20; k++)
        {
            histoire(sc, s, s.joueur(), false);
        }
        // Comme pour la photo d'origine : les feuilles finissent de recalculer leur distance (ticks programmés) avant la comparaison
        sc.attendre(20).faire(() -> {
            final int d = diff(origine, cliche(s));
            check(d == 0, d + " blocs différents du monde d'origine après 20 annulations : " + premiers(s, origine));
            check(s.level.getBlockEntity(nid) instanceof BeehiveBlockEntity, "le nid est revenu sans son entité");
            check(Terraformation.etat(s.joueur()).annulables() == 0 && Terraformation.etat(s.joueur()).retablissables() == 20,
              "piles après 20 annulations : " + Terraformation.etat(s.joueur()));
            check(Terraformation.etat(s.joueur()).gardees() == 0, "colonnes gardées sans raison : " + Terraformation.etat(s.joueur()));
        });
        for (int k = 0; k < 20; k++)
        {
            histoire(sc, s, s.joueur(), true);
        }
        sc.attendre(20).faire(() -> {
            final int d = diff(apres, cliche(s));
            check(d == 0, d + " blocs différents de l'état d'après les gestes après 20 rétablissements : " + premiers(s, apres));
            check(Terraformation.etat(s.joueur()).annulables() == 20 && Terraformation.etat(s.joueur()).retablissables() == 0,
              "piles après 20 rétablissements : " + Terraformation.etat(s.joueur()));
        });
        jouer(s, sc);
    }

    /** L'herbe meurt, la neige tombe, l'eau arrive sur un sol façonné : ce n'est pas du bâti, l'annulation rend tout. */
    @GameTest(template = "empty", batch = "terra_annuler_nature", timeoutTicks = 1200)
    public static void annulationMalgreLaNature(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_annuler_nature", R, R, marche(-6, 2), false);
        final Script sc = new Script();
        geste(sc, s, s.joueur(), Brosse.Mode.APLANIR, 9, new int[] {-6, 0}, new int[] {0, 0});
        sc.faire(() -> {
            check(sol(s, 0, 0) > s.h && sol(s, 1, 0) > s.h && sol(s, 0, 1) > s.h, "mise en place : sol non monté");
            s.level.setBlock(new BlockPos(s.x(0), sol(s, 0, 0), s.z(0)), Blocks.DIRT.defaultBlockState(), DRAPEAUX);
            s.level.setBlock(new BlockPos(s.x(1), sol(s, 1, 0) + 1, s.z(0)), Blocks.SNOW.defaultBlockState(), DRAPEAUX);
            s.level.setBlock(new BlockPos(s.x(0), sol(s, 0, 1) + 1, s.z(1)), Blocks.SHORT_GRASS.defaultBlockState(), DRAPEAUX);
        });
        histoire(sc, s, s.joueur(), false);
        sc.faire(() -> {
            check(Terraformation.etat(s.joueur()).gardees() == 0, "colonnes gardées sans raison : " + Terraformation.etat(s.joueur()));
            check(sol(s, 0, 0) == s.h && sol(s, 1, 0) == s.h && sol(s, 0, 1) == s.h, "le sol n'est pas revenu");
        });
        jouer(s, sc);
    }

    /** Un tronc d'acacia oblique d'un cran en montant : c'est un arbre, pas un poteau de joueur. */
    @GameTest(template = "empty", batch = "terra_acacia", timeoutTicks = 1200)
    public static void unAcaciaPencheEstUnArbre(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_acacia", R, R, (dx, dz) -> 0, false);
        final BlockPos pied = new BlockPos(s.x(0), s.h + 1, s.z(0));
        for (int k = 0; k < 8; k++)
        {
            s.level.setBlock(pied.offset(k < 4 ? 0 : k - 3, k, 0), Blocks.ACACIA_LOG.defaultBlockState(), DRAPEAUX);
        }
        s.level.setBlock(pied.offset(4, 8, 0), Blocks.ACACIA_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE, 1), DRAPEAUX);
        final BlockPos poteau = pied.offset(0, 0, 6);
        s.level.setBlock(poteau, Blocks.ACACIA_LOG.defaultBlockState(), DRAPEAUX);
        check(fr.kodistan.interregne.walls.Terrain.treeLog(s.level, pied), "l'acacia passe pour une construction");
        check(!fr.kodistan.interregne.walls.Terrain.treeLog(s.level, poteau), "un poteau seul passe pour un arbre");
        jouer(s, new Script());
    }

    /** Le pavé né d'une lave qui touche l'eau est du terrain ; le même pavé sans lave est à quelqu'un. */
    @GameTest(template = "empty", batch = "terra_coulee", timeoutTicks = 1200)
    public static void lePaveDUneCouleeEstDuSol(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_coulee", R, R, (dx, dz) -> 0, false);
        for (final int dx : new int[] {-6, 6})
        {
            s.level.setBlock(new BlockPos(s.x(dx), s.h, s.z(0)), Blocks.COBBLESTONE.defaultBlockState(), DRAPEAUX);
            s.level.setBlock(new BlockPos(s.x(dx), s.h, s.z(1)), Blocks.WATER.defaultBlockState(), DRAPEAUX);
        }
        s.level.setBlock(new BlockPos(s.x(-6), s.h - 1, s.z(-2)), Blocks.LAVA.defaultBlockState(), DRAPEAUX);
        check(!RegleBrosse.lire(s.level, s.x(-6), s.z(0), List.of(), (x, z) -> Brosse.Raison.AUCUNE).a(Sol.BATI), "la coulée passe pour une construction");
        check(RegleBrosse.lire(s.level, s.x(6), s.z(0), List.of(), (x, z) -> Brosse.Raison.AUCUNE).a(Sol.BATI), "un pavé posé passe pour du sol");
        jouer(s, new Script());
    }

    /** Une dalle de pierre au ras d'un pré, déjà à la hauteur visée : Aplanir lui rend son herbe, Annuler sa pierre. */
    @GameTest(template = "empty", batch = "terra_dalle", timeoutTicks = 1200)
    public static void aplanirRendLHerbeALaDalle(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_dalle", R, R, (dx, dz) -> 0, false);
        final Script sc = new Script();
        sc.faire(() -> {
            for (int dx = -2; dx <= 2; dx++)
            {
                for (int dz = -2; dz <= 2; dz++)
                {
                    s.level.setBlock(new BlockPos(s.x(dx), s.h, s.z(dz)), Blocks.STONE.defaultBlockState(), DRAPEAUX);
                }
            }
            s.level.setBlock(new BlockPos(s.x(0), s.h, s.z(0)), Blocks.IRON_ORE.defaultBlockState(), DRAPEAUX);
        });
        geste(sc, s, s.joueur(), Brosse.Mode.APLANIR, 9, new int[] {0, 0}, new int[] {0, 0});
        sc.faire(() -> check(s.level.getBlockState(new BlockPos(s.x(1), s.h, s.z(1))).is(Blocks.GRASS_BLOCK), "la dalle est restée en pierre"));
        sc.faire(() -> check(s.level.getBlockState(new BlockPos(s.x(0), s.h, s.z(0))).is(Blocks.GRASS_BLOCK), "un minerai est resté à nu dans l'herbe"));
        histoire(sc, s, s.joueur(), false);
        sc.faire(() -> check(s.level.getBlockState(new BlockPos(s.x(1), s.h, s.z(1))).is(Blocks.STONE), "Annuler n'a pas rendu la pierre"));
        jouer(s, sc);
    }

    /**
     * Un geste, puis on bâtit dessus : un bâtiment, un chemin, un bloc de joueur. L'annulation garde ces colonnes telles
     * quelles et rend les autres.
     */
    @GameTest(template = "empty", batch = "terra_annuler_garde", timeoutTicks = 1200)
    public static void annulationGardeLesColonnesBaties(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_annuler_garde", R, R, marche(-8, 4), false);
        final int h = s.h;
        final BoundingBox[] boite = new BoundingBox[1];
        final int[] temoin = new int[1];
        final Script sc = new Script();
        geste(sc, s, s.joueur(), Brosse.Mode.APLANIR, 15, new int[] {-8, 0}, new int[] {-4, 0}, new int[] {0, 0});
        sc.faire(() -> {
            check(sol(s, 0, 0) >= h + 3, "mise en place : le geste n'a pas monté le centre de 3 (" + (sol(s, 0, 0) - h) + ")");
            check(sol(s, -3, 3) > h && sol(s, -3, -3) > h && sol(s, -4, 0) > h, "mise en place : colonnes témoins non montées");
            // Chemin, bloc de joueur, bâtiment, chacun sur sa colonne montée
            final BlockPos chemin = new BlockPos(s.x(-3), sol(s, -3, 3), s.z(3));
            s.level.setBlock(chemin, Blocks.DIRT_PATH.defaultBlockState(), Block.UPDATE_ALL);
            s.level.setBlock(new BlockPos(s.x(-3), sol(s, -3, -3) + 1, s.z(-3)), Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_ALL);
            final IBuilding maison = hutte(s.level, s.ville, new BlockPos(s.x(9), sol(s, 9, 0) + 1, s.z(0)), MAISON);
            boite[0] = BoundingBox.fromCorners(maison.getCorners().getA(), maison.getCorners().getB());
            // Témoin de la maison : la colonne au bord de son emprise élargie d'un bloc, montée par le geste
            temoin[0] = boite[0].minX() - 1 - s.o.getX();
            check(boite[0].minZ() - 1 <= s.z(0) && boite[0].maxZ() + 1 >= s.z(0) && sol(s, temoin[0], 0) > h,
              "mise en place : le bord de la maison n'est pas sur une colonne montée : " + boite[0]);
            check(temoin[0] > -2, "mise en place : la maison couvre les autres témoins : " + boite[0]);
        });
        final int[] hauteurs = new int[3];
        sc.faire(() -> {
            hauteurs[0] = sol(s, -3, 3);
            hauteurs[1] = sol(s, -3, -3);
            hauteurs[2] = sol(s, temoin[0], 0);
        });
        histoire(sc, s, s.joueur(), false);
        sc.faire(() -> {
            check(s.level.getBlockState(new BlockPos(s.x(-3), hauteurs[0], s.z(3))).is(Blocks.DIRT_PATH), "le chemin a bougé");
            // Le sondage s'arrête sur le bloc de joueur : sa hauteur est celle de la planche
            check(s.level.getBlockState(new BlockPos(s.x(-3), hauteurs[1], s.z(-3))).is(Blocks.OAK_PLANKS) && sol(s, -3, -3) == hauteurs[1]
                    && s.level.getBlockState(new BlockPos(s.x(-3), hauteurs[1] - 1, s.z(-3))).is(Blocks.GRASS_BLOCK), "le bloc de joueur ou son sol a bougé");
            check(sol(s, temoin[0], 0) == hauteurs[2], "une colonne de la maison a bougé");
            check(sol(s, -4, 0) == h && sol(s, -2, -5) == h, "une colonne libre n'est pas rendue (" + (sol(s, -4, 0) - h) + ", " + (sol(s, -2, -5) - h) + ")");
            check(Terraformation.etat(s.joueur()).gardees() >= 3, "colonnes gardées attendues : " + Terraformation.etat(s.joueur()));
            check(Terraformation.etat(s.joueur()).retablissables() == 1, "le geste rendu en partie doit être rétablissable");
        });
        jouer(s, sc);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // A6 : une règle par test

    /** Un centre hors de la ville : la passe est ignorée, rien n'est empilé. */
    @GameTest(template = "empty", batch = "terra_hors_ville", timeoutTicks = 1200)
    public static void horsVilleIgnore(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_hors_ville", R, R, (dx, dz) -> dx == 0 && dz == 0 ? 0 : 1, false);
        final int loin = 150;
        check(!s.ville.isCoordInColony(s.level, new BlockPos(s.x(0), 0, s.z(loin))), "mise en place : le centre lointain est dans la ville");
        final Script sc = new Script();
        final int id = prochainGeste++;
        plansLus(sc, s).faire(() -> passe(s, s.joueur(), id, true, Brosse.Mode.APLANIR, 9, s.x(0), s.z(loin))).attendre(1)
          .faire(() -> passe(s, s.joueur(), id, false, Brosse.Mode.APLANIR, 9, s.x(0), s.z(0))).attendre(3)
          .faire(() -> {
              check(!Terraformation.actif(s.joueur()) && Terraformation.etat(s.joueur()).annulables() == 0, "passe hors ville acceptée");
              check(sol(s, 0, 0) == s.h && sol(s, 1, 0) == s.h + 1, "la suite d'un geste refusé a écrit");
          });
        jouer(s, sc);
    }

    /** Un bloc de joueur posé sur le sol : sa colonne ne bouge pas, les voisines montent. */
    @GameTest(template = "empty", batch = "terra_bloc_joueur", timeoutTicks = 1200)
    public static void blocDeJoueurIntact(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_bloc_joueur", R, R, marche(-5, 1), false);
        final BlockPos planche = new BlockPos(s.x(1), s.h + 1, s.z(0));
        s.level.setBlock(planche, Blocks.OAK_PLANKS.defaultBlockState(), DRAPEAUX);
        final Script sc = new Script();
        geste(sc, s, s.joueur(), Brosse.Mode.APLANIR, 7, new int[] {-5, 0}, new int[] {0, 0});
        sc.faire(() -> {
            check(s.level.getBlockState(planche).is(Blocks.OAK_PLANKS) && s.level.getBlockState(planche.below()).is(Blocks.GRASS_BLOCK)
                    && s.level.getBlockState(planche.above()).isAir(), "le bloc de joueur ou son sol a changé");
            check(sol(s, -1, 0) == s.h + 1, "la colonne libre n'est pas montée");
        });
        jouer(s, sc);
    }

    /** Un bassin de 4 de fond se comble, et l'eau ne déborde nulle part. */
    @GameTest(template = "empty", batch = "terra_eau_profonde", timeoutTicks = 1200)
    public static void bassinComble(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_eau_profonde", R, R, (dx, dz) -> 0, false);
        for (int dx = -3; dx <= 3; dx++)
        {
            for (int dz = -3; dz <= 3; dz++)
            {
                for (int y = s.h - 4; y <= s.h - 1; y++)
                {
                    s.level.setBlock(new BlockPos(s.x(dx), y, s.z(dz)), Blocks.WATER.defaultBlockState(), DRAPEAUX);
                }
                s.level.setBlock(new BlockPos(s.x(dx), s.h, s.z(dz)), Blocks.AIR.defaultBlockState(), DRAPEAUX);
            }
        }
        final Script sc = new Script();
        // La moitié d'abord : l'eau qui reste doit tenir
        geste(sc, s, s.joueur(), Brosse.Mode.APLANIR, 7, new int[] {-6, 0}, new int[] {-3, 0});
        sc.attendre(30).faire(() -> check(horsBassin(s) == 0, horsBassin(s) + " blocs d'eau hors du bassin"));
        geste(sc, s, s.joueur(), Brosse.Mode.APLANIR, 13, new int[] {-8, 0}, new int[] {0, 0});
        sc.attendre(30).faire(() -> {
            for (int dx = -4; dx <= 4; dx++)
            {
                for (int dz = -4; dz <= 4; dz++)
                {
                    check(sol(s, dx, dz) == s.h && s.level.getFluidState(new BlockPos(s.x(dx), s.h - 2, s.z(dz))).isEmpty(),
                      "bassin pas comblé en " + dx + "," + dz + " : sol " + (sol(s, dx, dz) - s.h));
                }
            }
            check(horsBassin(s) == 0, horsBassin(s) + " blocs d'eau hors du bassin");
        });
        jouer(s, sc);
    }

    private static int horsBassin(final Scene s)
    {
        int n = 0;
        for (final BlockPos p : BlockPos.betweenClosed(s.x(-R), s.h - 8, s.z(-R), s.x(R), s.h + 4, s.z(R)))
        {
            final boolean dedans = Math.abs(p.getX() - s.x(0)) <= 3 && Math.abs(p.getZ() - s.z(0)) <= 3 && p.getY() < s.h;
            n += !dedans && !s.level.getFluidState(p).isEmpty() ? 1 : 0;
        }
        return n;
    }

    /** « Boucher un trou gênant » : 10 blocs de fond (le plus que la scène permet), un geste depuis son bord, à fleur et plein jusqu'en bas. */
    @GameTest(template = "empty", batch = "terra_trou", timeoutTicks = 1200)
    public static void trouBoucheEnUnGeste(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_trou", R, R, (dx, dz) -> dx * dx + dz * dz <= 25 ? -10 : 0, false);
        final Script sc = new Script();
        geste(sc, s, s.joueur(), Brosse.Mode.APLANIR, 13, new int[] {-9, 0}, new int[] {-4, 0}, new int[] {0, 0}, new int[] {4, 0});
        sc.faire(() -> {
            for (int dx = -10; dx <= 10; dx++)
            {
                for (int dz = -10; dz <= 10; dz++)
                {
                    check(sol(s, dx, dz) == s.h, "pas à fleur en " + dx + "," + dz + " : " + (sol(s, dx, dz) - s.h));
                    for (int y = s.h - 10; y < s.h; y++)
                    {
                        check(!s.level.getBlockState(new BlockPos(s.x(dx), y, s.z(dz))).isAir(), "vide sous le trou bouché");
                    }
                }
            }
        });
        jouer(s, sc);
    }

    /** Une montagne très raide redevient plate avec Aplanir pris à son pied ; aucune colonne ne reste dressée. */
    @GameTest(template = "empty", batch = "terra_montagne", timeoutTicks = 1200)
    public static void montagneRaideAplanie(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_montagne", R, R, (dx, dz) -> Math.max(0, 15 - 3 * Math.max(Math.abs(dx), Math.abs(dz))), false);
        final Script sc = new Script();
        sc.faire(() -> check(sol(s, 0, 0) == s.h + 15, "mise en place : montagne de " + (sol(s, 0, 0) - s.h)));
        final List<int[]> balayage = new ArrayList<>();
        for (int dz = -16; dz <= 16; dz += 8)
        {
            for (int dx = -16; dx <= 16; dx += 8)
            {
                balayage.add(new int[] {dx, dz});
            }
        }
        geste(sc, s, s.joueur(), Brosse.Mode.APLANIR, 13, balayage.toArray(new int[0][]));
        sc.faire(() -> {
            for (int dx = -16; dx <= 16; dx++)
            {
                for (int dz = -16; dz <= 16; dz++)
                {
                    check(sol(s, dx, dz) == s.h, "pas plat en " + dx + "," + dz + " : " + (sol(s, dx, dz) - s.h));
                }
            }
        });
        jouer(s, sc);
    }

    /**
     * Un bâtiment debout : ses blocs et la colonne qui les touche ne bougent pas, sa cour et le terrain que son niveau
     * suivant prendra, si ; en chantier, tout son plan est interdit.
     */
    @GameTest(template = "empty", batch = "terra_emprise", timeoutTicks = 1200)
    public static void batimentIntactCourLibre(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_emprise", R, R, (dx, dz) -> 0, false);
        final int h = s.h;
        final IBuilding maison = hutte(s.level, s.ville, s.o.atY(h + 1), MAISON);
        final BoundingBox boite = BoundingBox.fromCorners(maison.getCorners().getA(), maison.getCorners().getB());
        final int bord = boite.maxX() - s.o.getX();
        check(bord >= 2 && bord + 6 < R, "mise en place : boîte de la maison " + boite);
        final Script sc = new Script();
        // Niveau 0 : en chantier
        butte(s, bord + 2, 0);
        geste(sc, s, s.joueur(), Brosse.Mode.APLANIR, 9, new int[] {bord + 2, 0}, new int[] {bord + 2, 0});
        sc.faire(() -> {
            check(sol(s, bord, 0) == h, "le plan d'un bâtiment en chantier a bougé");
            check(sol(s, bord + 3, 0) == h + 1, "le terrain à côté du chantier n'est pas monté : " + (sol(s, bord + 3, 0) - h));
        });
        histoire(sc, s, s.joueur(), false);
        sc.faire(() -> {
            maison.setBuildingLevel(1);
            butte(s, 3, 3);
        });
        geste(sc, s, s.joueur(), Brosse.Mode.APLANIR, 15, new int[] {3, 3}, new int[] {0, 0});
        sc.faire(() -> {
            for (final int[] c : new int[][] {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}})
            {
                check(s.level.getBlockState(new BlockPos(s.x(c[0]), h, s.z(c[1]))).is(Blocks.GRASS_BLOCK) && sol(s, c[0], c[1]) <= h + 1,
                  "la colonne " + c[0] + "," + c[1] + " du bâtiment a bougé");
            }
            check(s.level.getBlockState(s.o.atY(h + 1)).is(ModBlocks.blockHutHome), "la hutte a disparu");
            check(sol(s, 2, 2) == h + 1, "la cour du bâtiment n'est pas à la brosse");
        });
        jouer(s, sc);
    }

    /** Les colonnes d'un terrassement en cours (un chantier) sont intouchables pour la brosse. */
    @GameTest(template = "empty", batch = "terra_chantier", timeoutTicks = 1200)
    public static void colonneDeChantierIntacte(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_chantier", R, R, marche(-6, 1), false);
        final List<Sol.Cible> cibles = List.of(new Sol.Cible(s.x(1), s.z(0), s.h, s.h - 2, Sol.Nature.PLATEFORME, false),
          new Sol.Cible(s.x(2), s.z(0), s.h, s.h - 2, Sol.Nature.PLATEFORME, false));
        final Terrassier.Travail chantier = new Terrassier.Travail(s.level, cibles, s.h - 2, -1, null);
        s.menage.add(() -> chantier.avancer(Integer.MAX_VALUE));
        check(Terrassier.occupe(s.level, s.x(1), s.z(0)), "mise en place : la colonne du chantier n'est pas occupée");
        final Script sc = new Script();
        geste(sc, s, s.joueur(), Brosse.Mode.APLANIR, 9, new int[] {-6, 0}, new int[] {0, 0});
        sc.faire(() -> {
            check(sol(s, 1, 0) == s.h && sol(s, 2, 0) == s.h, "une colonne du chantier a bougé");
            check(sol(s, -1, 0) == s.h + 1, "la colonne libre n'est pas montée");
        });
        jouer(s, sc);
    }

    /** Herbes et fleurs retirées sans rien lâcher ; une vache et le joueur posés sur le pinceau finissent sur le nouveau sol. */
    @GameTest(template = "empty", batch = "terra_vivants", timeoutTicks = 1200)
    public static void aucunObjetEtPersonneEnseveli(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_vivants", R, R, marche(-8, 3), false);
        final int h = s.h;
        for (int dx = -4; dx <= 4; dx++)
        {
            for (int dz = -4; dz <= 4; dz++)
            {
                s.level.setBlock(new BlockPos(s.x(dx), h + 1, s.z(dz)), ((dx + dz) & 1) == 0 ? Blocks.SHORT_GRASS.defaultBlockState()
                                                                                              : Blocks.POPPY.defaultBlockState(), DRAPEAUX);
            }
        }
        final Cow vache = EntityType.COW.create(s.level);
        check(vache != null, "mise en place : pas de vache");
        vache.setNoAi(true);
        vache.moveTo(s.x(1) + 0.5, h + 1, s.z(1) + 0.5);
        s.level.addFreshEntity(vache);
        s.menage.add(vache::discard);
        s.joueur().teleportTo(s.x(-1) + 0.5, h + 1, s.z(0) + 0.5);
        final Script sc = new Script();
        geste(sc, s, s.joueur(), Brosse.Mode.APLANIR, 9, new int[] {-8, 0}, new int[] {0, 0});
        sc.faire(() -> {
            check(sol(s, 0, 0) >= h + 2, "mise en place : le centre n'est pas monté de 2");
            check(vache.getY() >= sol(s, 1, 1) + 1 - 0.01, "vache ensevelie : y " + vache.getY() + ", sol " + sol(s, 1, 1));
            check(s.joueur().getY() >= sol(s, -1, 0) + 1 - 0.01, "joueur enseveli : y " + s.joueur().getY() + ", sol " + sol(s, -1, 0));
            final List<ItemEntity> objets = s.level.getEntitiesOfClass(ItemEntity.class, new AABB(s.x(-R), h - 10, s.z(-R), s.x(R), h + 20, s.z(R)));
            check(objets.isEmpty(), objets.size() + " objets lâchés au sol");
        });
        jouer(s, sc);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // A6 / A7 : façonnage, limite, bit bloque

    /** Un geste coupé par une déconnexion : ce qui était commencé est écrit, l'historique part ; revenu, le joueur continue. */
    @GameTest(template = "empty", batch = "terra_deconnexion", timeoutTicks = 1200)
    public static void gesteCoupeParUneDeconnexion(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_deconnexion", R, R, marche(-6, 3), false);
        final int h = s.h;
        final GameProfile profil = s.joueur().getGameProfile();
        final int premier = prochainGeste++;
        final Script sc = new Script();
        for (int k = 0; k < 7; k++)
        {
            final int dx = k - 6;
            sc.faire(() -> passe(s, s.joueur(), premier, dx == -6, Brosse.Mode.APLANIR, 3, s.x(dx), s.z(0))).attendre(1);
        }
        final int[] coupe = new int[1];
        sc.faire(() -> {
            // Encore deux passes en file au moment de partir
            passe(s, s.joueur(), premier, false, Brosse.Mode.APLANIR, 3, s.x(2), s.z(0));
            passe(s, s.joueur(), premier, false, Brosse.Mode.APLANIR, 3, s.x(4), s.z(0));
            ArenaSessionTests.leave(s.joueur());
            coupe[0] = sol(s, 0, 0);
            check(coupe[0] > h + 2, "mise en place : le centre n'est monté que de " + (coupe[0] - h));
            check(Faconnage.get(s.level).estFaconne(new BlockPos(s.x(0), coupe[0], s.z(0))), "le remblai d'un geste coupé n'est pas noté façonné");
            check(Terraformation.etat(s.joueur()).annulables() == 0, "l'historique a survécu à la déconnexion");
            final ServerPlayer revenu = ArenaSessionTests.join(helper, profil);
            revenu.moveTo(s.o.getX() + 0.5, h + 30, s.o.getZ() + 0.5);
            s.joueurs.set(0, revenu);
        });
        geste(sc, s, null, Brosse.Mode.APLANIR, 3, new int[] {-6, 0}, new int[] {10, 0});
        sc.faire(() -> check(sol(s, 10, 0) == h + 3, "le joueur revenu ne peut plus rien changer"));
        jouer(s, sc);
    }

    /** Rien à changer sous le pinceau : le bit {@code bloque} est levé avec la vraie raison. */
    @GameTest(template = "empty", batch = "terra_bloque", timeoutTicks = 1200)
    public static void interditAnnonceAvecSaRaison(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_bloque", R, R, (dx, dz) -> 0, false);
        for (int dx = -8; dx <= 8; dx++)
        {
            for (int dz = -8; dz <= 8; dz++)
            {
                s.level.setBlock(new BlockPos(s.x(dx), s.h, s.z(dz)), Blocks.OAK_PLANKS.defaultBlockState(), DRAPEAUX);
            }
        }
        final int id = prochainGeste++;
        final Script sc = new Script();
        plansLus(sc, s).faire(() -> passe(s, s.joueur(), id, true, Brosse.Mode.APLANIR, 3, s.x(0), s.z(0))).attendre(3).faire(() -> {
            check(Terraformation.etat(s.joueur()).bloque(), "le bit bloque n'est pas levé");
            check(Terraformation.etat(s.joueur()).raison() == Brosse.Raison.CONSTRUCTION.ordinal(), "raison " + Terraformation.etat(s.joueur()).raison());
        }).faire(() -> Terraformation.recevoirFin(s.joueur(), new TerraFinPayload(id))).jusqua(() -> !Terraformation.actif(s.joueur()));
        jouer(s, sc);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // E1 : tuto

    /** La première passe acceptée valide l'étape du tuto, même sur un sol déjà plat où elle ne change rien. */
    @GameTest(template = "empty", batch = "terra_tuto", timeoutTicks = 1200)
    public static void tutoValideALaPremierePasse(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_tuto", R, R, (dx, dz) -> 0, true);
        final int id = prochainGeste++;
        final Script sc = new Script();
        plansLus(sc, s).faire(() -> check(!Tutorial.entry(s.level.getServer(), s.ville).actions().contains(Parcours.TERRASSEMENT), "mise en place : étape déjà faite"))
          .faire(() -> passe(s, s.joueur(), id, true, Brosse.Mode.APLANIR, 5, s.x(0), s.z(0))).attendre(2)
          .faire(() -> check(Tutorial.entry(s.level.getServer(), s.ville).actions().contains(Parcours.TERRASSEMENT), "l'étape n'est pas validée par la première passe"))
          .faire(() -> Terraformation.recevoirFin(s.joueur(), new TerraFinPayload(id))).jusqua(() -> !Terraformation.actif(s.joueur()))
          .faire(() -> check(Terraformation.etat(s.joueur()).annulables() == 0 && sol(s, 0, 0) == s.h, "un geste sans effet a été empilé ou a écrit"));
        jouer(s, sc);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // A6 : charge

    /** Le pinceau 21 tenu 30 s par deux joueurs, l'un en Aplanir, l'autre en Lisser, sur des bosses : temps maximal d'un tick de l'outil dans le journal du serveur. */
    @GameTest(template = "empty", batch = "terra_tenu_herbe", timeoutTicks = 4000)
    public static void pinceau21TenuTrenteSecondesSurHerbe(final GameTestHelper helper)
    {
        tenu(helper, "terra_tenu_herbe", false);
    }

    /** Le même, en forêt : les arbres abattus passent par le même budget. */
    @GameTest(template = "empty", batch = "terra_tenu_foret", timeoutTicks = 4000)
    public static void pinceau21TenuTrenteSecondesEnForet(final GameTestHelper helper)
    {
        tenu(helper, "terra_tenu_foret", true);
    }

    /**
     * Charge : au plus {@value #LENTS_TOLERES} ticks sur 600 au-delà de la cible de 15 ms (conception 2.5), et aucun au-delà
     * de {@value #GEL_NS} ns (un tick entier, le gel). La tolérance couvre la machine partagée : un tick y est parfois ralenti
     * dix fois d'un coup, toutes étapes confondues (lecture, brosse), sans ramasse-miettes (journal du tick lent).
     */
    private static final int LENTS_TOLERES = 2;
    private static final long GEL_NS = 50_000_000L;

    private static void tenu(final GameTestHelper helper, final String nom, final boolean foret)
    {
        // Des bosses de 6 tous les 8 blocs : sur du plat, ni Aplanir ni Lisser n'auraient rien à faire
        final Scene s = scene(helper, nom, 44, R, (dx, dz) -> (int) Math.round(3 + 3 * Math.sin(dx * Math.PI / 4) * Math.cos(dz * Math.PI / 4)), false);
        final ServerPlayer b = membre(s, nom + "_b");
        int arbres = 0;
        if (foret)
        {
            // Un arbre au sommet de chaque bosse : dans un creux, la pente d'à côté l'empêche de pousser
            for (int dz = -20; dz <= 20; dz += 4)
            {
                for (int dx = (dz & 4) == 0 ? -38 : -34; dx <= 40; dx += 8)
                {
                    arbres += arbre(s.level, new BlockPos(s.x(dx), sol(s, dx, dz) + 1, s.z(dz))) ? 1 : 0;
                }
            }
            if (arbres <= 80)
            {
                // Sans ménage, la ville laissée là fait échouer les tests d'à côté
                nettoyer(s);
                throw new GameTestAssertException("mise en place : " + arbres + " arbres seulement");
            }
        }
        final int nArbres = arbres;
        final int idA = prochainGeste++;
        final int idB = prochainGeste++;
        final int duree = 600;
        final Script sc = new Script();
        sc.attendre(5).faire(Terraformation::remettreMesure);
        for (int t = 0; t < duree; t++)
        {
            final boolean debut = t == 0;
            final double angle = t * 2 * Math.PI / 80;
            // Le cercle avance pendant les 30 s : il reste toujours du relief neuf à façonner
            final int ox = (int) Math.round(3 * Math.cos(angle)) + t * 10 / duree;
            final int oz = (int) Math.round(3 * Math.sin(angle));
            sc.faire(() -> {
                passe(s, s.joueur(), idA, debut, Brosse.Mode.APLANIR, 21, s.x(-22 + ox), s.z(oz));
                passe(s, b, idB, debut, Brosse.Mode.LISSER, 21, s.x(22 - ox), s.z(-oz));
            }).attendre(1);
        }
        sc.faire(() -> {
            Terraformation.recevoirFin(s.joueur(), new TerraFinPayload(idA));
            Terraformation.recevoirFin(b, new TerraFinPayload(idB));
        }).jusqua(() -> !Terraformation.actif(s.joueur()) && !Terraformation.actif(b)).faire(() -> {
            final long[] m = Terraformation.mesure();
            InterregneMod.LOGGER.info("[Terraformation] mesure {} : pinceau 21 tenu 30 s par 2 joueurs, {} arbres ; temps max de l'outil en un tick {} ms, moyenne {} ms sur {} ticks, {} au-delà de 15 ms ; historique {} + {} positions",
              foret ? "forêt" : "herbe", nArbres, String.format(java.util.Locale.ROOT, "%.2f", m[0] / 1e6), String.format(java.util.Locale.ROOT, "%.2f", m[1] / 1e6),
              m[2], m[3], Terraformation.positions(s.joueur()), Terraformation.positions(b));
            check(m[3] <= LENTS_TOLERES, m[3] + " ticks au-delà de 15 ms, " + LENTS_TOLERES + " au plus (conception 2.5)");
            check(m[0] < GEL_NS, "l'outil a pris " + String.format(java.util.Locale.ROOT, "%.1f", m[0] / 1e6) + " ms en un tick : gel");
            check(Terraformation.etat(s.joueur()).annulables() == 1 && Terraformation.etat(b).annulables() == 1, "les deux gestes tenus doivent être annulables");
            check(ecart(s, -26, -10) == 0 && ecart(s, 10, 26) <= 3, "les gestes tenus n'ont presque rien fait : relief restant " + ecart(s, -26, -10)
                                                                      + " (Aplanir), " + ecart(s, 10, 26) + " (Lisser), 6 au départ");
        });
        jouer(s, sc);
    }

    /** Du plus bas au plus haut sol, sur la bande du milieu entre ces deux colonnes. */
    private static int ecart(final Scene s, final int de, final int a)
    {
        int bas = Integer.MAX_VALUE;
        int haut = Integer.MIN_VALUE;
        for (int dx = de; dx <= a; dx++)
        {
            for (int dz = -8; dz <= 8; dz++)
            {
                bas = Math.min(bas, sol(s, dx, dz));
                haut = Math.max(haut, sol(s, dx, dz));
            }
        }
        return haut - bas;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Outils

    /** Un chêne posé par la génération du monde (feuilles à la bonne distance), au pied {@code pied}. */
    private static boolean arbre(final ServerLevel level, final BlockPos pied)
    {
        final var feature = level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getHolder(TreeFeatures.OAK);
        if (feature.isEmpty())
        {
            return false;
        }
        final ConfiguredFeature<?, ?> f = feature.get().value();
        return f.place(level, level.getChunkSource().getGenerator(), RandomSource.create(pied.asLong()), pied);
    }

    /** Tous les états de la scène, de o − BAS à o + HAUT. */
    private static List<BlockState> cliche(final Scene s)
    {
        final List<BlockState> etats = new ArrayList<>();
        final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -s.rx; dx <= s.rx; dx++)
        {
            for (int dz = -s.rz; dz <= s.rz; dz++)
            {
                for (int y = s.o.getY() - BAS; y < s.o.getY() + HAUT; y++)
                {
                    etats.add(s.level.getBlockState(p.set(s.x(dx), y, s.z(dz))));
                }
            }
        }
        return etats;
    }

    private static int diff(final List<BlockState> a, final List<BlockState> b)
    {
        int n = 0;
        for (int i = 0; i < a.size(); i++)
        {
            n += a.get(i) == b.get(i) ? 0 : 1;
        }
        return n;
    }

    /** Les cinq premières différences avec la photo, pour le message d'échec. */
    private static String premiers(final Scene s, final List<BlockState> photo)
    {
        final StringBuilder sb = new StringBuilder();
        final List<BlockState> maintenant = cliche(s);
        final int hauteur = BAS + HAUT;
        int n = 0;
        for (int i = 0; i < photo.size() && n < 5; i++)
        {
            if (photo.get(i) != maintenant.get(i))
            {
                final int y = i % hauteur - BAS;
                final int dz = i / hauteur % (2 * s.rz + 1) - s.rz;
                final int dx = i / hauteur / (2 * s.rz + 1) - s.rx;
                sb.append(dx).append(',').append(y).append(',').append(dz).append(' ').append(photo.get(i)).append(" → ").append(maintenant.get(i)).append("; ");
                n++;
            }
        }
        return sb.toString();
    }

    private static void terrain(final ServerLevel level, final BlockPos o, final int rx, final int rz, final IntBinaryOperator hauteur)
    {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -rx; dx <= rx; dx++)
        {
            for (int dz = -rz; dz <= rz; dz++)
            {
                final int h = o.getY() + 4 + hauteur.applyAsInt(dx, dz);
                for (int y = o.getY() - BAS; y < o.getY() + HAUT; y++)
                {
                    final Block b = y > h ? Blocks.AIR : y == h ? Blocks.GRASS_BLOCK : y >= h - 3 ? Blocks.DIRT : Blocks.STONE;
                    pos.set(o.getX() + dx, y, o.getZ() + dz);
                    if (level.getBlockState(pos) != b.defaultBlockState())
                    {
                        level.setBlock(pos, b.defaultBlockState(), DRAPEAUX);
                    }
                }
            }
        }
    }

    private static void vider(final ServerLevel level, final BlockPos o, final int rx, final int rz)
    {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -rx; dx <= rx; dx++)
        {
            for (int dz = -rz; dz <= rz; dz++)
            {
                for (int y = o.getY() - BAS; y < o.getY() + HAUT; y++)
                {
                    pos.set(o.getX() + dx, y, o.getZ() + dz);
                    if (!level.getBlockState(pos).isAir())
                    {
                        if (level.getBlockEntity(pos) != null)
                        {
                            level.removeBlockEntity(pos);
                        }
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
    }

    /** Une ville fondée sur un hôtel de ville posé à la main sur une dalle. */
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

    /** Une maison de la ville posée à la main, au niveau 0, avec son plan. */
    private static IBuilding hutte(final ServerLevel level, final IColony ville, final BlockPos pos, final String chemin)
    {
        final BlockState etat = ModBlocks.blockHutHome.defaultBlockState();
        level.setBlock(pos, etat, Block.UPDATE_ALL);
        etat.getBlock().setPlacedBy(level, pos, etat, null, ItemStack.EMPTY);
        if (!(level.getBlockEntity(pos) instanceof AbstractTileEntityColonyBuilding hut))
        {
            throw new GameTestAssertException("pas d'entité de hutte en " + pos.toShortString());
        }
        hut.setStructurePack(StructurePacks.getStructurePack(PACK));
        hut.setBlueprintPath(chemin);
        // setPlacedBy l'a déjà enregistrée quand elle est dans la ville : addNewBuilding rendrait alors null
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
        ((com.minecolonies.core.colony.buildings.AbstractBuilding) b).calculateCorners();
        return b;
    }

    private static void check(final boolean ok, final String message)
    {
        if (!ok)
        {
            throw new GameTestAssertException(message);
        }
    }
}
