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
        // Les plans des bâtiments se lisent sur un autre fil : les délais comptés en ticks partent d'une ville prête
        script.etapes.add(0, () -> Terraformation.plansPrets(s.level, s.ville));
        final int[] i = {0};
        final boolean[] fini = {false};
        s.helper.onEachTick(() -> {
            if (fini[0])
            {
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
                s.helper.succeed();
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

    // ---------------------------------------------------------------------------------------------------------------
    // Gestes

    private static void passe(final Scene s, final ServerPlayer j, final int geste, final boolean debut, final Brosse.Mode mode, final int bouton,
      final int d, final int x, final int z)
    {
        Terraformation.recevoirPasse(j, new TerraPassePayload(s.ville.getID(), geste, debut, mode.ordinal(), d, bouton, false, x, z));
    }

    /** Un geste entier : une passe par tick sur ces centres (coordonnées relatives à o), la fin, puis l'attente qu'il soit écrit. */
    private static Script geste(final Script sc, final Scene s, final ServerPlayer j, final Brosse.Mode mode, final int bouton, final int d,
      final int[]... centres)
    {
        final int id = prochainGeste++;
        for (int k = 0; k < centres.length; k++)
        {
            final boolean debut = k == 0;
            final int[] c = centres[k];
            sc.faire(() -> passe(s, j, id, debut, mode, bouton, d, s.x(c[0]), s.z(c[1]))).attendre(1);
        }
        return sc.faire(() -> Terraformation.recevoirFin(j, new TerraFinPayload(id))).jusqua(() -> !Terraformation.actif(j));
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
    @GameTest(template = "empty", batch = "terra_temps_reel", timeoutTicks = 400)
    public static void passeEcriteEnDeuxTicks(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_temps_reel", R, R, (dx, dz) -> 0, false);
        final int h = s.h;
        final int petit = prochainGeste++;
        final int grand = prochainGeste++;
        final Script sc = new Script();
        sc.faire(() -> passe(s, s.joueur(), petit, true, Brosse.Mode.ELEVER, 0, 9, s.x(0), s.z(0))).attendre(2)
          .faire(() -> check(sol(s, 0, 0) == h + 1 && s.level.getBlockState(s.o.atY(h + 1)).is(Blocks.GRASS_BLOCK),
            "pinceau 9 : la passe n'est pas écrite 2 ticks après (sol " + sol(s, 0, 0) + " au lieu de " + (h + 1) + ")"))
          .faire(() -> Terraformation.recevoirFin(s.joueur(), new TerraFinPayload(petit))).jusqua(() -> !Terraformation.actif(s.joueur()))
          .faire(() -> passe(s, s.joueur(), grand, true, Brosse.Mode.ELEVER, 0, 21, s.x(0), s.z(0))).attendre(5)
          .faire(() -> check(sol(s, 0, 0) == h + 2 && sol(s, 6, 0) == h + 1,
            "pinceau 21 : la passe n'est pas écrite 5 ticks après (centre " + sol(s, 0, 0) + ", à 6 colonnes " + sol(s, 6, 0) + ")"))
          .faire(() -> Terraformation.recevoirFin(s.joueur(), new TerraFinPayload(grand))).jusqua(() -> !Terraformation.actif(s.joueur()))
          .faire(() -> check(Terraformation.etat(s.joueur()).annulables() == 2, "deux gestes annulables attendus : " + Terraformation.etat(s.joueur())));
        jouer(s, sc);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // A4 : annuler, rétablir

    /**
     * 20 gestes de modes mêlés sur un terrain avec arbres, neige, bambou et nid d'abeilles ; 20 annulations rendent le
     * monde d'origine bloc pour bloc (le nid avec son entité) ; 20 rétablissements rendent l'état d'après les gestes.
     */
    @GameTest(template = "empty", batch = "terra_historique", timeoutTicks = 1500)
    public static void vingtGestesAnnulesPuisRetablis(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_historique", R, R, (dx, dz) -> 0, false);
        final GameRules.IntegerValue tick = s.level.getGameRules().getRule(GameRules.RULE_RANDOMTICKING);
        final int vitesse = tick.get();
        // Le monde ne doit changer que par les gestes : pas d'herbe qui pousse ni de feuille qui tombe pendant le test
        tick.set(0, s.level.getServer());
        s.menage.add(() -> tick.set(vitesse, s.level.getServer()));
        final int h = s.h;
        final int[][] arbres = {{-12, -14}, {10, -14}, {-12, 6}, {10, 6}, {-1, -4}};
        for (final int[] a : arbres)
        {
            check(arbre(s.level, new BlockPos(s.x(a[0]), h + 1, s.z(a[1]))), "mise en place : arbre non posé en " + a[0] + "," + a[1]);
        }
        final BlockPos nid = new BlockPos(s.x(arbres[0][0] + 1), h + 2, s.z(arbres[0][1]));
        s.level.setBlock(nid, Blocks.BEE_NEST.defaultBlockState(), Block.UPDATE_ALL);
        check(s.level.getBlockEntity(nid) instanceof BeehiveBlockEntity, "mise en place : nid sans entité");
        for (int y = 1; y <= 5; y++)
        {
            s.level.setBlock(new BlockPos(s.x(arbres[1][0] + 3), h + y, s.z(arbres[1][1] + 1)), Blocks.BAMBOO.defaultBlockState(), DRAPEAUX);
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
            geste(sc, s, s.joueur(), Brosse.Mode.ELEVER, 0, 5, new int[] {x, z}, new int[] {x, z}, new int[] {x, z}, new int[] {x, z});
            geste(sc, s, s.joueur(), Brosse.Mode.APLANIR, 0, 7, new int[] {x, z}, new int[] {x + 2, z}, new int[] {x + 3, z + 1}, new int[] {x + 5, z});
            geste(sc, s, s.joueur(), Brosse.Mode.ELEVER, 1, 3, new int[] {x, z + 5}, new int[] {x, z + 5}, new int[] {x, z + 5}, new int[] {x, z + 5});
            geste(sc, s, s.joueur(), Brosse.Mode.LISSER, 0, 5, new int[] {x, z + 5}, new int[] {x + 1, z + 5}, new int[] {x, z + 6}, new int[] {x, z + 5});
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

    /**
     * Un geste, puis on bâtit dessus : un bâtiment, un chemin, un bloc de joueur. L'annulation garde ces colonnes telles
     * quelles et rend les autres.
     */
    @GameTest(template = "empty", batch = "terra_annuler_garde", timeoutTicks = 600)
    public static void annulationGardeLesColonnesBaties(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_annuler_garde", R, R, (dx, dz) -> 0, false);
        final int h = s.h;
        final int[] c = {0, 0};
        final int[][] tenu = new int[12][];
        java.util.Arrays.fill(tenu, c);
        final BoundingBox[] boite = new BoundingBox[1];
        final int[] temoin = new int[1];
        final Script sc = new Script();
        geste(sc, s, s.joueur(), Brosse.Mode.ELEVER, 0, 15, tenu);
        sc.faire(() -> {
            check(sol(s, 0, 0) >= h + 3, "mise en place : le geste n'a pas monté le centre de 3 (" + (sol(s, 0, 0) - h) + ")");
            check(sol(s, -3, 3) > h && sol(s, -3, -3) > h && sol(s, -4, 0) > h, "mise en place : colonnes témoins non montées");
            // Chemin, bloc de joueur, bâtiment, chacun sur sa colonne montée
            final BlockPos chemin = new BlockPos(s.x(-3), sol(s, -3, 3), s.z(3));
            s.level.setBlock(chemin, Blocks.DIRT_PATH.defaultBlockState(), Block.UPDATE_ALL);
            s.level.setBlock(new BlockPos(s.x(-3), sol(s, -3, -3) + 1, s.z(-3)), Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_ALL);
            final IBuilding maison = hutte(s.level, s.ville, new BlockPos(s.x(9), sol(s, 9, 0) + 1, s.z(0)), MAISON);
            boite[0] = PlacementOverlap.existingBox(s.level, maison, new BoundingBox(s.x(-R), s.level.getMinBuildHeight(), s.z(-R), s.x(R),
              s.level.getMaxBuildHeight(), s.z(R)));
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
    @GameTest(template = "empty", batch = "terra_hors_ville", timeoutTicks = 300)
    public static void horsVilleIgnore(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_hors_ville", R, R, (dx, dz) -> 0, false);
        final int loin = 150;
        check(!s.ville.isCoordInColony(s.level, new BlockPos(s.x(0), 0, s.z(loin))), "mise en place : le centre lointain est dans la ville");
        final Script sc = new Script();
        final int id = prochainGeste++;
        sc.faire(() -> passe(s, s.joueur(), id, true, Brosse.Mode.ELEVER, 0, 9, s.x(0), s.z(loin))).attendre(1)
          .faire(() -> passe(s, s.joueur(), id, false, Brosse.Mode.ELEVER, 0, 9, s.x(0), s.z(0))).attendre(3)
          .faire(() -> {
              check(!Terraformation.actif(s.joueur()) && Terraformation.etat(s.joueur()).annulables() == 0, "passe hors ville acceptée");
              check(sol(s, 0, 0) == s.h, "la suite d'un geste refusé a écrit");
          });
        jouer(s, sc);
    }

    /** Un bloc de joueur posé sur le sol : sa colonne ne bouge pas, les voisines montent. */
    @GameTest(template = "empty", batch = "terra_bloc_joueur", timeoutTicks = 300)
    public static void blocDeJoueurIntact(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_bloc_joueur", R, R, (dx, dz) -> 0, false);
        final BlockPos planche = new BlockPos(s.x(1), s.h + 1, s.z(0));
        s.level.setBlock(planche, Blocks.OAK_PLANKS.defaultBlockState(), DRAPEAUX);
        final Script sc = new Script();
        geste(sc, s, s.joueur(), Brosse.Mode.ELEVER, 0, 7, new int[] {0, 0}, new int[] {0, 0});
        sc.faire(() -> {
            check(s.level.getBlockState(planche).is(Blocks.OAK_PLANKS) && s.level.getBlockState(planche.below()).is(Blocks.GRASS_BLOCK)
                    && s.level.getBlockState(planche.above()).isAir(), "le bloc de joueur ou son sol a changé");
            check(sol(s, -1, 0) == s.h + 1, "la colonne libre n'est pas montée");
        });
        jouer(s, sc);
    }

    /** Un bassin de 4 de fond dans le pinceau : ni comblé ni creusé. */
    @GameTest(template = "empty", batch = "terra_eau_profonde", timeoutTicks = 300)
    public static void eauProfondeLaissee(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_eau_profonde", R, R, (dx, dz) -> 0, false);
        for (int dx = 1; dx <= 3; dx++)
        {
            for (int dz = -1; dz <= 1; dz++)
            {
                for (int y = s.h - 3; y <= s.h; y++)
                {
                    s.level.setBlock(new BlockPos(s.x(dx), y, s.z(dz)), Blocks.WATER.defaultBlockState(), DRAPEAUX);
                }
            }
        }
        final Script sc = new Script();
        geste(sc, s, s.joueur(), Brosse.Mode.ELEVER, 0, 9, new int[] {0, 0}, new int[] {0, 0});
        geste(sc, s, s.joueur(), Brosse.Mode.ELEVER, 1, 9, new int[] {2, 0}, new int[] {2, 0});
        sc.faire(() -> {
            for (int dx = 1; dx <= 3; dx++)
            {
                for (int dz = -1; dz <= 1; dz++)
                {
                    final BlockPos p = new BlockPos(s.x(dx), s.h, s.z(dz));
                    check(s.level.getBlockState(p).is(Blocks.WATER) && s.level.getBlockState(p.below(3)).is(Blocks.WATER)
                            && s.level.getBlockState(p.above()).isAir(), "eau profonde touchée en " + dx + "," + dz);
                }
            }
        });
        jouer(s, sc);
    }

    /** L'emprise d'une maison (au niveau max, + 1) reste telle quelle ; la colonne libre d'à côté monte. */
    @GameTest(template = "empty", batch = "terra_emprise", timeoutTicks = 300)
    public static void empriseDeBatimentIntacte(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_emprise", R, R, (dx, dz) -> 0, false);
        final int h = s.h;
        final IBuilding maison = hutte(s.level, s.ville, s.o.atY(h + 1), MAISON);
        final BoundingBox boite = PlacementOverlap.existingBox(s.level, maison, new BoundingBox(s.x(-R), s.level.getMinBuildHeight(), s.z(-R), s.x(R),
          s.level.getMaxBuildHeight(), s.z(R)));
        check(boite.getXSpan() >= 5 && boite.maxX() + 10 < s.x(R), "mise en place : boîte de la maison " + boite);
        final int cx = boite.maxX() + 1 - s.o.getX();
        final Script sc = new Script();
        geste(sc, s, s.joueur(), Brosse.Mode.ELEVER, 0, 15, new int[] {cx, 0}, new int[] {cx, 0});
        sc.faire(() -> {
            for (final int x : new int[] {boite.maxX(), boite.maxX() + 1})
            {
                check(Terrain.probe(s.level, x, s.z(0)).ground() == h, "colonne " + x + " de l'emprise (+1) touchée");
            }
            check(sol(s, cx + 3, 0) == h + 1, "la colonne libre n'est pas montée");
        });
        jouer(s, sc);
    }

    /** Les colonnes d'un terrassement en cours (un chantier) sont intouchables pour la brosse. */
    @GameTest(template = "empty", batch = "terra_chantier", timeoutTicks = 300)
    public static void colonneDeChantierIntacte(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_chantier", R, R, (dx, dz) -> 0, false);
        final List<Sol.Cible> cibles = List.of(new Sol.Cible(s.x(1), s.z(0), s.h, s.h - 2, Sol.Nature.PLATEFORME, false),
          new Sol.Cible(s.x(2), s.z(0), s.h, s.h - 2, Sol.Nature.PLATEFORME, false));
        final Terrassier.Travail chantier = new Terrassier.Travail(s.level, cibles, s.h - 2, -1, null);
        s.menage.add(() -> chantier.avancer(Integer.MAX_VALUE));
        check(Terrassier.occupe(s.level, s.x(1), s.z(0)), "mise en place : la colonne du chantier n'est pas occupée");
        final Script sc = new Script();
        geste(sc, s, s.joueur(), Brosse.Mode.ELEVER, 0, 9, new int[] {0, 0}, new int[] {0, 0});
        sc.faire(() -> {
            check(sol(s, 1, 0) == s.h && sol(s, 2, 0) == s.h, "une colonne du chantier a bougé");
            check(sol(s, -1, 0) == s.h + 1, "la colonne libre n'est pas montée");
        });
        jouer(s, sc);
    }

    /** Herbes et fleurs retirées sans rien lâcher ; une vache et le joueur posés sur le pinceau finissent sur le nouveau sol. */
    @GameTest(template = "empty", batch = "terra_vivants", timeoutTicks = 400)
    public static void aucunObjetEtPersonneEnseveli(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_vivants", R, R, (dx, dz) -> 0, false);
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
        geste(sc, s, s.joueur(), Brosse.Mode.ELEVER, 0, 9, new int[] {0, 0}, new int[] {0, 0}, new int[] {0, 0}, new int[] {0, 0}, new int[] {0, 0},
          new int[] {0, 0}, new int[] {0, 0}, new int[] {0, 0}, new int[] {0, 0});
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

    /**
     * Un geste coupé par une déconnexion : ce qui était commencé est écrit, le remblai est noté façonné ; revenu, le joueur
     * ne dépasse pas le sol d'origine + 12, et le journal garde ce sol d'origine.
     */
    @GameTest(template = "empty", batch = "terra_deconnexion", timeoutTicks = 600)
    public static void faconnageEtLimiteMalgreDeconnexion(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_deconnexion", R, R, (dx, dz) -> 0, false);
        final int h = s.h;
        final GameProfile profil = s.joueur().getGameProfile();
        final int premier = prochainGeste++;
        final Script sc = new Script();
        for (int k = 0; k < 20; k++)
        {
            final boolean debut = k == 0;
            sc.faire(() -> passe(s, s.joueur(), premier, debut, Brosse.Mode.ELEVER, 0, 3, s.x(0), s.z(0))).attendre(1);
        }
        final int[] coupe = new int[1];
        sc.faire(() -> {
            // Encore deux passes en file au moment de partir
            passe(s, s.joueur(), premier, false, Brosse.Mode.ELEVER, 0, 3, s.x(0), s.z(0));
            passe(s, s.joueur(), premier, false, Brosse.Mode.ELEVER, 0, 3, s.x(0), s.z(0));
            ArenaSessionTests.leave(s.joueur());
            coupe[0] = sol(s, 0, 0);
            check(coupe[0] > h + 2, "mise en place : le centre n'est monté que de " + (coupe[0] - h));
            check(Faconnage.get(s.level).estFaconne(new BlockPos(s.x(0), coupe[0], s.z(0))), "le remblai d'un geste coupé n'est pas noté façonné");
            check(Faconnage.get(s.level).origine(s.ville.getID(), s.x(0), s.z(0), -999) == h, "sol d'origine du journal faux");
            check(Terraformation.etat(s.joueur()).annulables() == 0, "l'historique a survécu à la déconnexion");
            final ServerPlayer revenu = ArenaSessionTests.join(helper, profil);
            revenu.moveTo(s.o.getX() + 0.5, h + 30, s.o.getZ() + 0.5);
            s.joueurs.set(0, revenu);
        });
        final int second = prochainGeste++;
        for (int k = 0; k < 60; k++)
        {
            final boolean debut = k == 0;
            sc.faire(() -> passe(s, s.joueur(), second, debut, Brosse.Mode.ELEVER, 0, 3, s.x(0), s.z(0))).attendre(1);
        }
        sc.faire(() -> Terraformation.recevoirFin(s.joueur(), new TerraFinPayload(second))).jusqua(() -> !Terraformation.actif(s.joueur()))
          .faire(() -> {
              check(sol(s, 0, 0) == h + 12, "le centre est à origine + " + (sol(s, 0, 0) - h) + " au lieu de + 12");
              check(Faconnage.get(s.level).origine(s.ville.getID(), s.x(0), s.z(0), -999) == h, "le journal a perdu le sol d'origine");
          });
        jouer(s, sc);
    }

    /** Un pinceau 3 tenu atteint origine + 12 et s'y arrête : les passes suivantes portent le bit {@code bloque}, sans message. */
    @GameTest(template = "empty", batch = "terra_bloque", timeoutTicks = 400)
    public static void limiteEtBitBloque(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_bloque", R, R, (dx, dz) -> 0, false);
        final int h = s.h;
        final int id = prochainGeste++;
        final boolean[] vuBloque = {false};
        final Script sc = new Script();
        for (int k = 0; k < 60; k++)
        {
            final boolean debut = k == 0;
            sc.faire(() -> passe(s, s.joueur(), id, debut, Brosse.Mode.ELEVER, 0, 3, s.x(0), s.z(0))).attendre(1)
              .faire(() -> vuBloque[0] |= sol(s, 0, 0) == h + 12 && Terraformation.etat(s.joueur()).bloque());
        }
        sc.faire(() -> {
            check(sol(s, 0, 0) == h + 12, "le centre est à + " + (sol(s, 0, 0) - h) + " au lieu de + 12");
            check(vuBloque[0], "le bit bloque n'a jamais été levé à la limite");
        }).faire(() -> Terraformation.recevoirFin(s.joueur(), new TerraFinPayload(id))).jusqua(() -> !Terraformation.actif(s.joueur()));
        jouer(s, sc);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // E1 : tuto

    /** La première passe acceptée valide l'étape du tuto, même sur un sol déjà plat où elle ne change rien. */
    @GameTest(template = "empty", batch = "terra_tuto", timeoutTicks = 300)
    public static void tutoValideALaPremierePasse(final GameTestHelper helper)
    {
        final Scene s = scene(helper, "terra_tuto", R, R, (dx, dz) -> 0, true);
        final int id = prochainGeste++;
        final Script sc = new Script();
        sc.faire(() -> check(!Tutorial.entry(s.level.getServer(), s.ville).actions().contains(Parcours.TERRASSEMENT), "mise en place : étape déjà faite"))
          .faire(() -> passe(s, s.joueur(), id, true, Brosse.Mode.APLANIR, 0, 5, s.x(0), s.z(0))).attendre(2)
          .faire(() -> check(Tutorial.entry(s.level.getServer(), s.ville).actions().contains(Parcours.TERRASSEMENT), "l'étape n'est pas validée par la première passe"))
          .faire(() -> Terraformation.recevoirFin(s.joueur(), new TerraFinPayload(id))).jusqua(() -> !Terraformation.actif(s.joueur()))
          .faire(() -> check(Terraformation.etat(s.joueur()).annulables() == 0 && sol(s, 0, 0) == s.h, "un geste sans effet a été empilé ou a écrit"));
        jouer(s, sc);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // A6 : charge

    /** Le plus gros pinceau tenu 30 s par deux joueurs sur de l'herbe : temps maximal d'un tick de l'outil dans le journal du serveur. */
    @GameTest(template = "empty", batch = "terra_tenu_herbe", timeoutTicks = 1400)
    public static void pinceau21TenuTrenteSecondesSurHerbe(final GameTestHelper helper)
    {
        tenu(helper, "terra_tenu_herbe", false);
    }

    /** Le même, en forêt : les arbres abattus passent par le même budget. */
    @GameTest(template = "empty", batch = "terra_tenu_foret", timeoutTicks = 1400)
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
        final Scene s = scene(helper, nom, 44, R, (dx, dz) -> 0, false);
        final ServerPlayer b = membre(s, nom + "_b");
        int arbres = 0;
        if (foret)
        {
            for (int dx = -40; dx <= 40; dx += 6)
            {
                for (int dz = -21; dz <= 21; dz += 6)
                {
                    arbres += arbre(s.level, new BlockPos(s.x(dx + (dz / 6 & 1) * 3), s.h + 1, s.z(dz))) ? 1 : 0;
                }
            }
            check(arbres > 80, "mise en place : " + arbres + " arbres seulement");
        }
        final int nArbres = arbres;
        final int idA = prochainGeste++;
        final int idB = prochainGeste++;
        final int duree = 600;
        final Script sc = new Script();
        // Le premier geste lit les plans des bâtiments, comme au démarrage du serveur : ces ticks-là sont mesurés aussi
        sc.attendre(5).faire(Terraformation::remettreMesure).faire(Terraformation::oublierPlans);
        for (int t = 0; t < duree; t++)
        {
            final boolean debut = t == 0;
            final double angle = t * 2 * Math.PI / 80;
            final int ox = (int) Math.round(3 * Math.cos(angle));
            final int oz = (int) Math.round(3 * Math.sin(angle));
            sc.faire(() -> {
                passe(s, s.joueur(), idA, debut, Brosse.Mode.ELEVER, 0, 21, s.x(-16 + ox), s.z(oz));
                passe(s, b, idB, debut, Brosse.Mode.ELEVER, 1, 21, s.x(16 - ox), s.z(-oz));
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
            check(sol(s, -16, 0) > s.h + 6 && sol(s, 16, 0) < s.h - 6, "les gestes tenus n'ont presque rien fait : " + (sol(s, -16, 0) - s.h) + ", "
                                                                     + (sol(s, 16, 0) - s.h));
        });
        jouer(s, sc);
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
