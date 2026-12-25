package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.terrain.Sol;
import fr.kodistan.interregne.terrain.Terrassier;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ce que {@link Terrassier} écrit dans le monde (chantier terraformation v2, T2 ; conception 2.1 et 2.3) : herbe en
 * surface et terre dessous en remblai comme en déblai, plante haute retirée entière sans objet au sol, souche recouverte,
 * escarpement habillé de plusieurs roches au pied décalé, écrivain qui permet de tout remettre bloc pour bloc, travail
 * étalé sans jamais dépasser son plafond, colonnes occupées pendant le travail. Chaque test fabrique son terrain (le monde
 * de GameTest est vide), dans son propre lot car il déborde de sa boîte, et le retire à la fin.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class TerrassierTests
{
    /** Demi-côté du terrain fabriqué. */
    private static final int R = 20;
    private static final int BAS = 12;
    private static final int HAUT = 30;
    private static final int DRAPEAUX = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private TerrassierTests()
    {
    }

    /**
     * Une butte de 6 en pierre coiffée de terre stérile, rabotée, et un creux de 6 comblé : dans les deux cas de l'herbe en
     * surface, trois blocs de terre dessous, aucune case vide sous le sol.
     */
    @GameTest(template = "empty", batch = "terrassier_peau", timeoutTicks = 100)
    public static void herbeEtTerreEnRemblaiEtEnDeblai(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        final int h = o.getY();
        try
        {
            terrain(level, o, (dx, dz) -> butte(dx, dz) ? h + 6 : creux(dx, dz) ? h - 6 : h);
            // La butte : de la pierre jusqu'en haut, de la terre stérile en peau (aucune herbe à recopier)
            for (int dx = -12; dx <= -6; dx++)
            {
                for (int dz = -3; dz <= 3; dz++)
                {
                    for (int y = h - 3; y <= h + 6; y++)
                    {
                        level.setBlock(new BlockPos(o.getX() + dx, y, o.getZ() + dz), (y == h + 6 ? Blocks.COARSE_DIRT : Blocks.STONE).defaultBlockState(),
                          DRAPEAUX);
                    }
                }
            }
            final List<Sol.Cible> cibles = new ArrayList<>();
            for (int dz = -3; dz <= 3; dz++)
            {
                for (int dx = -12; dx <= -6; dx++)
                {
                    cibles.add(new Sol.Cible(o.getX() + dx, o.getZ() + dz, h + 6, h, Sol.Nature.TALUS, false));
                }
                for (int dx = 6; dx <= 12; dx++)
                {
                    cibles.add(new Sol.Cible(o.getX() + dx, o.getZ() + dz, h - 6, h, Sol.Nature.TALUS, false));
                }
            }
            Terrassier.appliquer(level, cibles, Integer.MIN_VALUE);
            for (final Sol.Cible c : cibles)
            {
                final String ou = (c.sol() > h ? "déblai" : "remblai") + " en " + (c.x() - o.getX()) + "," + (c.z() - o.getZ());
                final BlockPos sol = new BlockPos(c.x(), h, c.z());
                check(level.getBlockState(sol).is(Blocks.GRASS_BLOCK), ou + " : surface " + level.getBlockState(sol) + ", de l'herbe attendue");
                check(level.getBlockState(sol.above()).isAir(), ou + " : la case du dessus n'est pas vide");
                for (int d = 1; d <= 3; d++)
                {
                    check(level.getBlockState(sol.below(d)).is(Blocks.DIRT), ou + " : " + level.getBlockState(sol.below(d)) + " à " + d
                      + " sous la surface, de la terre attendue");
                }
                for (int d = 4; d <= 8; d++)
                {
                    check(!level.getBlockState(sol.below(d)).isAir(), ou + " : vide à " + d + " sous la surface");
                }
            }
            helper.succeed();
        }
        finally
        {
            vider(level, o);
        }
    }

    private static boolean butte(final int dx, final int dz)
    {
        return dx >= -12 && dx <= -6 && Math.abs(dz) <= 3;
    }

    private static boolean creux(final int dx, final int dz)
    {
        return dx >= 6 && dx <= 12 && Math.abs(dz) <= 3;
    }

    /**
     * Un bambou de 5 sur une colonne relevée d'un bloc, un autre sur une colonne abaissée, une grande herbe : tout part
     * en entier, et rien ne traîne au sol une seconde plus tard.
     */
    @GameTest(template = "empty", batch = "terrassier_plantes", timeoutTicks = 100)
    public static void bambouRetireEntierSansObjet(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        final int h = o.getY();
        try
        {
            terrain(level, o, (dx, dz) -> h);
            final BlockPos monte = o.offset(2, 0, 0);
            final BlockPos descend = o.offset(-2, 0, 0);
            final BlockPos herbe = o.offset(0, 0, 3);
            for (int dy = 1; dy <= 5; dy++)
            {
                level.setBlock(monte.above(dy), Blocks.BAMBOO.defaultBlockState(), DRAPEAUX);
                level.setBlock(descend.above(dy), Blocks.BAMBOO.defaultBlockState(), DRAPEAUX);
            }
            level.setBlock(herbe.above(), Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER), DRAPEAUX);
            level.setBlock(herbe.above(2), Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER), DRAPEAUX);
            final List<Sol.Cible> cibles = List.of(
              new Sol.Cible(monte.getX(), monte.getZ(), h, h + 1, Sol.Nature.TALUS, false),
              new Sol.Cible(descend.getX(), descend.getZ(), h, h - 1, Sol.Nature.TALUS, false),
              new Sol.Cible(herbe.getX(), herbe.getZ(), h, h + 1, Sol.Nature.TALUS, false));
            // Étalé, trois blocs par tick : une plante coupée en deux entre deux ticks ne doit rien lâcher non plus
            final Terrassier.Travail travail = new Terrassier.Travail(level, cibles, Integer.MIN_VALUE, -1, null);
            helper.onEachTick(() -> travail.avancer(3));
            helper.runAfterDelay(40, () -> {
                try
                {
                    check(travail.fini(), "le travail étalé n'a pas fini en 40 ticks");
                    for (final BlockPos pied : List.of(monte, descend, herbe))
                    {
                        for (int dy = -1; dy <= 8; dy++)
                        {
                            final BlockState s = level.getBlockState(pied.above(dy));
                            check(!s.is(Blocks.BAMBOO) && !s.is(Blocks.TALL_GRASS), "plante restée à " + dy + " en " + pied.toShortString() + " : " + s);
                        }
                    }
                    check(level.getBlockState(monte.above()).is(Blocks.GRASS_BLOCK) && level.getBlockState(monte.above(2)).isAir(),
                      "colonne relevée : " + level.getBlockState(monte.above()) + " puis " + level.getBlockState(monte.above(2)));
                    check(level.getBlockState(descend.below()).is(Blocks.GRASS_BLOCK) && level.getBlockState(descend).isAir(),
                      "colonne abaissée : " + level.getBlockState(descend.below()) + " puis " + level.getBlockState(descend));
                    final List<ItemEntity> objets = level.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(R, HAUT, R));
                    check(objets.isEmpty(), objets.size() + " objets au sol, dont " + (objets.isEmpty() ? "" : objets.get(0).getItem()));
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
     * Un arbre abattu sans que le sol bouge : la terre nue laissée sous le tronc est recouverte d'herbe. L'abattage
     * s'avance de 7 blocs à la fois, n'en écrit jamais plus, et rend le compte exact.
     */
    @GameTest(template = "empty", batch = "terrassier_souche", timeoutTicks = 100)
    public static void soucheRecouverteAbattageCompte(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        final int h = o.getY();
        try
        {
            terrain(level, o, (dx, dz) -> h);
            final BlockPos pied = o.offset(0, 1, 0);
            arbre(level, pied);
            level.setBlock(pied.below(), Blocks.DIRT.defaultBlockState(), DRAPEAUX);
            final int arbre = compter(level, pied);
            final int[] ecrits = {0};
            final Terrassier.Abattage abattage = new Terrassier.Abattage(level,
              List.of(new Sol.Cible(pied.getX(), pied.getZ(), h, h, Sol.Nature.TALUS, true)), (pos, avant, apres, entite) -> ecrits[0]++);
            final int premier = abattage.avancer(7);
            check(premier == 7 && ecrits[0] == 7, "premier appel : " + premier + " blocs rendus, " + ecrits[0] + " écrits, 7 attendus");
            check(compter(level, pied) == arbre - 7 && !abattage.fini(), "après 7 blocs il doit rester " + (arbre - 7) + " blocs d'arbre : "
              + compter(level, pied));
            int somme = premier;
            int appels = 1;
            while (!abattage.fini() && appels++ < 1000)
            {
                final int avant = ecrits[0];
                final int n = abattage.avancer(7);
                check(n <= 7 && ecrits[0] - avant == n, "un appel a écrit " + (ecrits[0] - avant) + " blocs et en a rendu " + n);
                somme += n;
            }
            check(abattage.fini() && compter(level, pied) == 0, "arbre pas abattu entier : " + compter(level, pied) + " blocs restants");
            check(somme == arbre + 1 && abattage.ecrits() == somme, "compte rendu " + somme + " (" + abattage.ecrits() + "), pour " + arbre
              + " blocs d'arbre et une souche");
            check(level.getBlockState(pied.below()).is(Blocks.GRASS_BLOCK), "souche pas recouverte : " + level.getBlockState(pied.below()));
            helper.succeed();
        }
        finally
        {
            vider(level, o);
        }
    }

    /**
     * Une terrasse relevée de 5 dont un bord bute sur du terrain hors du plan : la face n'est pas d'un seul bloc, jamais
     * en pavé, coiffée d'herbe, et son pied ne dessine pas une ligne droite.
     */
    @GameTest(template = "empty", batch = "terrassier_escarpement", timeoutTicks = 100)
    public static void escarpementMeleAuPiedDecale(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        final int h = o.getY();
        try
        {
            terrain(level, o, (dx, dz) -> h);
            final List<Sol.Cible> cibles = new ArrayList<>();
            for (int dz = -15; dz <= 15; dz++)
            {
                for (int dx = -6; dx <= 0; dx++)
                {
                    cibles.add(new Sol.Cible(o.getX() + dx, o.getZ() + dz, h, h + 5, dx == 0 ? Sol.Nature.SOUTENEMENT : Sol.Nature.TALUS, false));
                }
            }
            Terrassier.appliquer(level, cibles, Integer.MIN_VALUE);

            final Set<Integer> pieds = new HashSet<>();
            final Map<Block, Integer> roches = new HashMap<>();
            for (int dz = -12; dz <= 12; dz++)
            {
                // Le pied : la première colonne haute en venant de l'extérieur
                int pied = 1;
                while (pied > -6 && level.getBlockState(o.offset(pied, 5, dz)).isAir())
                {
                    pied--;
                }
                check(pied <= 0 && pied >= -2, "pied de l'escarpement en " + pied + " pour dz " + dz + " : 0 à 2 colonnes de recul attendues");
                pieds.add(pied);
                check(level.getBlockState(o.offset(pied, 5, dz)).is(Blocks.GRASS_BLOCK), "haut de la face en dz " + dz + " : "
                  + level.getBlockState(o.offset(pied, 5, dz)));
                for (int k = pied + 1; k <= 1; k++)
                {
                    check(level.getBlockState(o.offset(k, 0, dz)).is(Blocks.GRASS_BLOCK) && level.getBlockState(o.offset(k, 1, dz)).isAir(),
                      "devant le pied, en " + k + "," + dz + ", le sol devait rester tel quel : " + level.getBlockState(o.offset(k, 0, dz)));
                }
                for (int dy = 1; dy <= 4; dy++)
                {
                    final BlockState s = level.getBlockState(o.offset(pied, dy, dz));
                    check(s.is(Blocks.STONE) || s.is(Blocks.ANDESITE) || s.is(Blocks.MOSSY_COBBLESTONE) || s.is(Blocks.COARSE_DIRT),
                      "face en " + pied + "," + dz + " à " + dy + " : " + s);
                    roches.merge(s.getBlock(), 1, Integer::sum);
                }
            }
            check(pieds.size() >= 2, "le pied de l'escarpement est une ligne droite : recul " + pieds);
            check(roches.size() >= 2, "la face n'est pas mêlée : " + roches);
            helper.succeed();
        }
        finally
        {
            vider(level, o);
        }
    }

    /**
     * Un arbre avec son nid d'abeilles, des fleurs, un déblai et un remblai : tout ce que le travail écrit passe par
     * l'écrivain, et rejouer son journal à l'envers rend le monde d'avant, bloc pour bloc.
     */
    @GameTest(template = "empty", batch = "terrassier_ecrivain", timeoutTicks = 100)
    public static void ecrivainRemetLArbreBlocPourBloc(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        final int h = o.getY();
        try
        {
            terrain(level, o, (dx, dz) -> dx >= 3 && dx <= 5 ? h + 2 : dx <= -3 && dx >= -5 ? h - 2 : h);
            final BlockPos pied = o.offset(0, 1, 0);
            arbre(level, pied);
            level.setBlock(pied.below(), Blocks.DIRT.defaultBlockState(), DRAPEAUX);
            final BlockPos nid = pied.above(2).north();
            level.setBlock(nid, Blocks.BEE_NEST.defaultBlockState(), DRAPEAUX);
            level.setBlock(o.offset(4, 3, 1), Blocks.POPPY.defaultBlockState(), DRAPEAUX);
            level.setBlock(o.offset(-4, -1, 1), Blocks.DANDELION.defaultBlockState(), DRAPEAUX);
            final Map<BlockPos, BlockState> avant = photo(level, o);

            final List<Sol.Cible> cibles = new ArrayList<>();
            cibles.add(new Sol.Cible(pied.getX(), pied.getZ(), h, h, Sol.Nature.TALUS, true));
            for (int dz = -2; dz <= 2; dz++)
            {
                for (int dx = 3; dx <= 5; dx++)
                {
                    cibles.add(new Sol.Cible(o.getX() + dx, o.getZ() + dz, h + 2, h, Sol.Nature.TALUS, false));
                    cibles.add(new Sol.Cible(o.getX() - dx, o.getZ() + dz, h - 2, h, Sol.Nature.TALUS, false));
                }
            }
            record Ecrit(BlockPos pos, BlockState avant, BlockState apres, CompoundTag entite)
            {
            }
            final List<Ecrit> journal = new ArrayList<>();
            Terrassier.appliquer(level, cibles, Integer.MIN_VALUE, -1, null, (pos, a, b, e) -> journal.add(new Ecrit(pos.immutable(), a, b, e)));

            check(compter(level, pied) == 0 && !level.getBlockState(nid).is(Blocks.BEE_NEST), "arbre ou nid encore là après le travail");
            final Map<BlockPos, BlockState> apres = photo(level, o);
            final Set<BlockPos> ecrites = new HashSet<>();
            for (final Ecrit e : journal)
            {
                ecrites.add(e.pos());
            }
            int changes = 0;
            for (final Map.Entry<BlockPos, BlockState> e : avant.entrySet())
            {
                if (apres.get(e.getKey()) != e.getValue())
                {
                    changes++;
                    check(ecrites.contains(e.getKey()), "bloc changé sans passer par l'écrivain en " + e.getKey().toShortString() + " : " + e.getValue()
                      + " devenu " + apres.get(e.getKey()));
                }
            }
            check(changes > 100, "seulement " + changes + " blocs changés : le test ne prouve rien");
            check(journal.stream().anyMatch(e -> e.avant().is(Blocks.BEE_NEST) && e.entite() != null), "le nid d'abeilles est passé sans son entité de bloc");
            check(journal.stream().anyMatch(e -> e.avant().is(BlockTags.LOGS)) && journal.stream().anyMatch(e -> e.avant().getBlock() instanceof LeavesBlock)
                    && journal.stream().anyMatch(e -> e.avant().is(Blocks.POPPY)), "bûches, feuilles ou fleur absentes du journal");

            for (int i = journal.size() - 1; i >= 0; i--)
            {
                level.setBlock(journal.get(i).pos(), journal.get(i).avant(), DRAPEAUX);
            }
            final Map<BlockPos, BlockState> rendu = photo(level, o);
            for (final Map.Entry<BlockPos, BlockState> e : avant.entrySet())
            {
                check(rendu.get(e.getKey()) == e.getValue(), "après le journal rejoué à l'envers, " + rendu.get(e.getKey()) + " en "
                  + e.getKey().toShortString() + " au lieu de " + e.getValue());
            }
            helper.succeed();
        }
        finally
        {
            vider(level, o);
        }
    }

    /**
     * Un remblai de 13 × 13 avec deux arbres, avancé de 40 unités à la fois : rien n'est écrit à la création, aucun appel
     * n'écrit plus de 40 blocs, et les colonnes du plan sont occupées de la création à la fin, pas les autres.
     */
    @GameTest(template = "empty", batch = "terrassier_etale", timeoutTicks = 100)
    public static void travailEtaleEtColonnesOccupees(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        final int h = o.getY();
        try
        {
            terrain(level, o, (dx, dz) -> h);
            final BlockPos[] pieds = {o.offset(-3, 1, -3), o.offset(3, 1, 3)};
            final List<Sol.Cible> cibles = new ArrayList<>();
            for (int dz = -6; dz <= 6; dz++)
            {
                for (int dx = -6; dx <= 6; dx++)
                {
                    cibles.add(new Sol.Cible(o.getX() + dx, o.getZ() + dz, h, h + 3, Sol.Nature.TALUS, Math.abs(dx) == 3 && dx == dz));
                }
            }
            for (final BlockPos pied : pieds)
            {
                arbre(level, pied);
            }
            final int arbres = compter(level, pieds[0]) + compter(level, pieds[1]);
            final Map<BlockPos, BlockState> avant = photo(level, o);
            final int[] ecrits = {0};
            final Terrassier.Travail travail = new Terrassier.Travail(level, cibles, Integer.MIN_VALUE, -1, null, (pos, a, b, e) -> ecrits[0]++);

            check(ecrits[0] == 0 && photo(level, o).equals(avant), "la création du travail a déjà écrit dans le monde");
            check(Terrassier.occupe(level, o.getX(), o.getZ()) && Terrassier.occupe(level, o.getX() + 6, o.getZ() - 6),
              "les colonnes du plan ne sont pas occupées dès la création");
            check(!Terrassier.occupe(level, o.getX() + 7, o.getZ()) && !Terrassier.occupe(level, o.getX(), o.getZ() - 9),
              "une colonne hors du plan est dite occupée");
            check(travail.total() > 0, "aucune estimation avant le premier appel");

            int appels = 0;
            int pire = 0;
            boolean fini = false;
            while (!fini && appels < 10_000)
            {
                final int debut = ecrits[0];
                fini = travail.avancer(40);
                appels++;
                pire = Math.max(pire, ecrits[0] - debut);
                check(ecrits[0] - debut <= 40, "l'appel " + appels + " a écrit " + (ecrits[0] - debut) + " blocs pour un plafond de 40");
                if (appels == 2)
                {
                    check(compter(level, pieds[0]) + compter(level, pieds[1]) == arbres - 80, "après 2 appels, 80 blocs d'arbre devaient être partis : "
                      + (arbres - compter(level, pieds[0]) - compter(level, pieds[1])));
                }
                if (!fini)
                {
                    check(Terrassier.occupe(level, o.getX(), o.getZ()) && Terrassier.occupe(level, o.getX() - 6, o.getZ() + 6),
                      "colonnes plus occupées à l'appel " + appels + ", avant la fin");
                }
            }
            check(fini && travail.fini(), "le travail n'a pas fini");
            check(appels >= ecrits[0] / 40 && pire == 40, appels + " appels pour " + ecrits[0] + " blocs, plus gros appel " + pire);
            check(!Terrassier.occupe(level, o.getX(), o.getZ()) && !Terrassier.occupe(level, o.getX() + 6, o.getZ() - 6),
              "colonnes encore occupées une fois le travail fini");
            check(travail.ecrits() == ecrits[0] && travail.total() == ecrits[0], "compte du travail " + travail.ecrits() + " / " + travail.total()
              + " pour " + ecrits[0] + " blocs passés par l'écrivain");
            check(compter(level, pieds[0]) + compter(level, pieds[1]) == 0, "arbres pas abattus");
            for (final Sol.Cible c : cibles)
            {
                final BlockPos sol = new BlockPos(c.x(), h + 3, c.z());
                check(level.getBlockState(sol).is(Blocks.GRASS_BLOCK) && level.getBlockState(sol.above()).isAir()
                        && level.getBlockState(sol.below()).is(Blocks.DIRT), "colonne " + sol.toShortString() + " : " + level.getBlockState(sol));
            }
            helper.succeed();
        }
        finally
        {
            vider(level, o);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    @FunctionalInterface
    private interface Hauteur
    {
        int at(int dx, int dz);
    }

    /** Pierre, trois de terre, herbe à la hauteur donnée ; air au-dessus. */
    private static void terrain(final ServerLevel level, final BlockPos o, final Hauteur hauteur)
    {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -R; dx <= R; dx++)
        {
            for (int dz = -R; dz <= R; dz++)
            {
                final int h = hauteur.at(dx, dz);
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

    private static void vider(final ServerLevel level, final BlockPos o)
    {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -R - 1; dx <= R + 1; dx++)
        {
            for (int dz = -R - 1; dz <= R + 1; dz++)
            {
                for (int y = o.getY() - BAS; y < o.getY() + HAUT; y++)
                {
                    pos.set(o.getX() + dx, y, o.getZ() + dz);
                    if (!level.getBlockState(pos).isAir())
                    {
                        level.removeBlockEntity(pos);
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    }
                }
            }
        }
    }

    /** Un chêne : tronc de 5, couronne de rayon 2 (feuilles naturelles). */
    private static void arbre(final ServerLevel level, final BlockPos pied)
    {
        final BlockState feuille = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
        for (int dy = 0; dy < 5; dy++)
        {
            level.setBlock(pied.above(dy), Blocks.OAK_LOG.defaultBlockState(), DRAPEAUX);
        }
        final BlockPos centre = pied.above(5);
        for (final BlockPos at : BlockPos.betweenClosed(centre.offset(-2, -2, -2), centre.offset(2, 2, 2)))
        {
            if (at.distSqr(centre) <= 5 && level.getBlockState(at).isAir())
            {
                level.setBlock(at, feuille, DRAPEAUX);
            }
        }
    }

    /** Bûches et feuilles autour d'un pied d'arbre. */
    private static int compter(final ServerLevel level, final BlockPos pied)
    {
        int n = 0;
        for (final BlockPos at : BlockPos.betweenClosed(pied.offset(-3, 0, -3), pied.offset(3, 8, 3)))
        {
            final BlockState s = level.getBlockState(at);
            n += s.is(BlockTags.LOGS) || s.getBlock() instanceof LeavesBlock ? 1 : 0;
        }
        return n;
    }

    /** Tous les blocs du terrain fabriqué. */
    private static Map<BlockPos, BlockState> photo(final ServerLevel level, final BlockPos o)
    {
        final Map<BlockPos, BlockState> blocs = new HashMap<>();
        for (final BlockPos at : BlockPos.betweenClosed(o.offset(-R, -BAS, -R), o.offset(R, HAUT - 1, R)))
        {
            blocs.put(at.immutable(), level.getBlockState(at));
        }
        return blocs;
    }

    private static void check(final boolean ok, final String message)
    {
        if (!ok)
        {
            throw new GameTestAssertException(message);
        }
    }
}
