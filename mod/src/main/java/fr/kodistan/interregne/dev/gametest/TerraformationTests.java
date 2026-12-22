package fr.kodistan.interregne.dev.gametest;

import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.PlacementOverlap;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.terrain.Faconnage;
import fr.kodistan.interregne.terrain.Pinceau;
import fr.kodistan.interregne.terrain.TerraPayload;
import fr.kodistan.interregne.terrain.Terraformation;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.IntBinaryOperator;

/**
 * L'outil de terraformation côté serveur (chantier terraformation, T6 ; conception C4 et G, arbitrage 25, 26) : un geste
 * qui ne coûte rien (trésor et bourse intacts), refusé hors de la ville, qui laisse intacts les blocs de joueur et l'emprise des
 * bâtiments, borné à {@code origine ± TERRA_LIMITE} avec l'origine du journal, annulable (blocs revenus) sauf si une position
 * écrite a changé, et qui refuse un paquet hors bornes. Chaque test fabrique son terrain et sa ville, dans son propre lot
 * (la ville déborde de la boîte), et les retire à la fin.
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
    private static final long FONDS = 100_000;
    private static final long BOURSE = 1_000;
    private static final int DRAPEAUX = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private TerraformationTests()
    {
    }

    /** Ce qu'un test met en place : le terrain autour de o, une ville dont l'hôtel de ville est loin, un joueur au-dessus de o. */
    private record Scene(ServerLevel level, BlockPos o, IColony ville, ServerPlayer joueur)
    {
        long tresor()
        {
            return RegionalTreasury.get(level.getServer()).balance(ville);
        }

        long bourse()
        {
            return Wallet.value(new PlayerMainInvWrapper(joueur.getInventory()));
        }

        /** Trésor et bourse ensemble : ce qu'un geste ne doit jamais toucher. */
        long argent()
        {
            return tresor() + bourse();
        }

        TerraPayload geste(final Pinceau.Mode mode, final int cote, final int valeur, final Integer... centres)
        {
            return new TerraPayload(ville.getID(), mode.ordinal(), cote, valeur, List.of(centres));
        }
    }

    private interface Corps
    {
        void jouer(Scene s);
    }

    private static void scene(final GameTestHelper helper, final String nom, final IntBinaryOperator hauteur, final Corps corps)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        StructurePacks.waitUntilFinishedLoading();
        terrain(level, o, hauteur);
        IColony ville = null;
        ServerPlayer joueur = null;
        try
        {
            joueur = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), nom));
            joueur.moveTo(o.getX() + 0.5, o.getY() + 20, o.getZ() + 0.5);
            ville = ville(level, joueur, o.offset(0, 4, -45), nom);
            Faconnage.get(level).oublier(ville.getID());
            // Hors tutoriel, comme toute ville d'outil de test : sinon le premier geste paie l'objectif « terraformation »
            // (5 Couronnes au trésor) et fausse les comptes de ces tests
            fr.kodistan.interregne.tutorial.Tutorial.exempt(ville);
            RegionalTreasury.get(level.getServer()).credit(ville, FONDS);
            Wallet.give(new PlayerMainInvWrapper(joueur.getInventory()), BOURSE, stack -> { });
            corps.jouer(new Scene(level, o, ville, joueur));
            helper.succeed();
        }
        finally
        {
            if (ville != null)
            {
                IColonyManager.getInstance().deleteColonyByWorld(ville.getID(), false, level);
            }
            if (joueur != null)
            {
                ArenaSessionTests.leave(joueur);
            }
            vider(level, o, R);
            vider(level, o.offset(0, 4, -45), 4);
        }
    }

    /** Trois bandes : x ≤ −2 un bloc plus bas, −1..0 au niveau, x ≥ 1 deux blocs plus haut. */
    private static IntBinaryOperator marches(final BlockPos o)
    {
        final int h = o.getY() + 4;
        return (dx, dz) -> dx <= -2 ? h - 1 : dx <= 0 ? h : h + 2;
    }

    /**
     * Aplanir un carré de 7 sur trois bandes : 14 colonnes remblayées d'un bloc, 28 colonnes déblayées de deux, sans rien
     * coûter (trésor et bourse inchangés) ; nouveau sol à la hauteur visée ; journal écrit (origine, étendue posée,
     * colonne seulement creusée).
     */
    @GameTest(template = "empty", batch = "terra_aplanir", timeoutTicks = 300)
    public static void aplanirNeCouteRienEtJournalEcrit(final GameTestHelper helper)
    {
        final BlockPos o0 = helper.absolutePos(new BlockPos(1, BAS, 1));
        scene(helper, "terra_aplanir", marches(o0), s -> {
            final int h = s.o().getY() + 4;
            final long tresor = s.tresor();
            final long bourse = s.bourse();
            check(bourse == BOURSE, "mise en place : bourse de " + bourse + " au lieu de " + BOURSE);
            final String refus = Terraformation.geste(s.joueur(), s.geste(Pinceau.Mode.APLANIR, 7, h, s.o().getX(), s.o().getZ()));
            check(refus == null, "geste refusé : " + refus);
            check(s.tresor() == tresor, "trésor touché : " + s.tresor() + " au lieu de " + tresor);
            check(s.bourse() == bourse, "bourse touchée : " + s.bourse() + " au lieu de " + bourse);
            check(!Terraformation.enCours(s.ville().getID()) && Terraformation.annulable(s.ville().getID()), "le geste devait être fini et annulable");
            for (int dx = -3; dx <= 3; dx++)
            {
                for (int dz = -3; dz <= 3; dz++)
                {
                    final BlockPos sol = s.o().offset(dx, 0, dz).atY(h);
                    check(s.level().getBlockState(sol).is(Blocks.GRASS_BLOCK) && s.level().getBlockState(sol.above()).isAir()
                            && s.level().getBlockState(sol.below()).is(Blocks.DIRT), "colonne " + dx + "," + dz + " pas aplanie à " + h);
                }
            }
            // Hors zone : rien ne bouge
            check(s.level().getBlockState(s.o().offset(4, 0, 0).atY(h + 2)).is(Blocks.GRASS_BLOCK), "colonne hors zone touchée");
            final Faconnage journal = Faconnage.get(s.level());
            final int id = s.ville().getID();
            final int[] remblai = journal.entree(id, s.o().getX() - 3, s.o().getZ());
            check(remblai != null && Arrays.equals(remblai, new int[] {h - 1, h, h}), "journal du remblai : " + Arrays.toString(remblai));
            check(journal.estFaconne(s.o().offset(-3, 0, 0).atY(h)), "le remblai n'est pas noté façonné");
            final int[] deblai = journal.entree(id, s.o().getX() + 2, s.o().getZ());
            check(deblai != null && deblai[0] == h + 2 && deblai[1] > deblai[2], "journal du déblai : " + Arrays.toString(deblai));
            check(journal.entree(id, s.o().getX() + 4, s.o().getZ()) == null, "colonne hors zone notée au journal");
        });
    }

    /** Un centre hors de la ville : refusé, rien touché. */
    @GameTest(template = "empty", batch = "terra_hors_ville", timeoutTicks = 300)
    public static void horsVilleRefuse(final GameTestHelper helper)
    {
        final BlockPos o0 = helper.absolutePos(new BlockPos(1, BAS, 1));
        scene(helper, "terra_hors_ville", marches(o0), s -> {
            final int h = s.o().getY() + 4;
            final long avant = s.argent();
            final int loinZ = s.o().getZ() + 150;
            check(!s.ville().isCoordInColony(s.level(), new BlockPos(s.o().getX(), 0, loinZ)), "mise en place : le centre lointain est dans la ville");
            final String refus = Terraformation.geste(s.joueur(), s.geste(Pinceau.Mode.APLANIR, 7, h, s.o().getX(), s.o().getZ(), s.o().getX(), loinZ));
            check(Terraformation.HORS_VILLE.equals(refus), "refus attendu « " + Terraformation.HORS_VILLE + " », reçu " + refus);
            check(s.argent() == avant, "argent touché malgré le refus");
            check(s.level().getBlockState(s.o().offset(2, 0, 0).atY(h + 2)).is(Blocks.GRASS_BLOCK), "terrain touché malgré le refus");
        });
    }

    /**
     * Élever de 2 un grand carré à cheval sur l'emprise d'une maison (au niveau max, + 1) et sur un bloc de joueur : la
     * maison, sa bordure et le bloc de joueur sont intacts, le reste monte.
     */
    @GameTest(template = "empty", batch = "terra_intacts", timeoutTicks = 300)
    public static void blocDeJoueurEtEmpriseIntacts(final GameTestHelper helper)
    {
        final BlockPos o0 = helper.absolutePos(new BlockPos(1, BAS, 1));
        final int h = o0.getY() + 4;
        scene(helper, "terra_intacts", (dx, dz) -> h, s -> {
            final IBuilding maison = hutte(s.level(), s.ville(), s.o().atY(h + 1), MAISON);
            final BoundingBox pres = new BoundingBox(s.o().getX() - R, s.level().getMinBuildHeight(), s.o().getZ() - R, s.o().getX() + R,
              s.level().getMaxBuildHeight(), s.o().getZ() + R);
            final BoundingBox boite = PlacementOverlap.existingBox(s.level(), maison, pres);
            check(boite.getXSpan() >= 5 && boite.maxX() + 10 < s.o().getX() + R, "mise en place : boîte de la maison " + boite);
            final int cx = boite.maxX() + 1;
            final int cz = s.o().getZ();
            final BlockPos planche = new BlockPos(cx + 5, h + 1, cz + 2);
            s.level().setBlock(planche, Blocks.OAK_PLANKS.defaultBlockState(), DRAPEAUX);
            final String refus = Terraformation.geste(s.joueur(), s.geste(Pinceau.Mode.ELEVER, 15, 2, cx, cz));
            check(refus == null, "geste refusé : " + refus);
            for (final int x : new int[] {boite.maxX(), boite.maxX() + 1})
            {
                check(s.level().getBlockState(new BlockPos(x, h, cz)).is(Blocks.GRASS_BLOCK) && s.level().getBlockState(new BlockPos(x, h + 1, cz)).isAir(),
                  "colonne " + x + " de l'emprise (+1) touchée");
            }
            check(s.level().getBlockState(planche).is(Blocks.OAK_PLANKS) && s.level().getBlockState(planche.below()).is(Blocks.GRASS_BLOCK)
                    && s.level().getBlockState(planche.above()).isAir(), "le bloc de joueur ou son sol a changé");
            check(s.level().getBlockState(new BlockPos(cx + 3, h + 2, cz)).is(Blocks.GRASS_BLOCK), "la colonne libre n'est pas montée de 2");
        });
    }

    /** Élever de 3 puis encore de 3 : la seconde fois, la colonne s'arrête à origine + 4 (1 bloc), la troisième, rien. */
    @GameTest(template = "empty", batch = "terra_limite", timeoutTicks = 300)
    public static void limiteDeQuatreBlocs(final GameTestHelper helper)
    {
        final BlockPos o0 = helper.absolutePos(new BlockPos(1, BAS, 1));
        final int h = o0.getY() + 4;
        scene(helper, "terra_limite", (dx, dz) -> h, s -> {
            final int limite = Config.TERRA_LIMITE.get();
            check(limite == 4, "limite de config attendue 4 : " + limite);
            final int x = s.o().getX(), z = s.o().getZ();
            check(Terraformation.geste(s.joueur(), s.geste(Pinceau.Mode.ELEVER, 3, 3, x, z)) == null, "premier geste refusé");
            check(s.level().getBlockState(s.o().atY(h + 3)).is(Blocks.GRASS_BLOCK), "pas monté de 3");
            final long avant = s.argent();
            check(Terraformation.geste(s.joueur(), s.geste(Pinceau.Mode.ELEVER, 3, 3, x, z)) == null, "deuxième geste refusé");
            check(s.level().getBlockState(s.o().atY(h + 4)).is(Blocks.GRASS_BLOCK) && s.level().getBlockState(s.o().atY(h + 5)).isAir(),
              "la colonne dépasse origine + 4");
            check(s.argent() == avant, "argent touché par le deuxième geste");
            check(Terraformation.RIEN.equals(Terraformation.geste(s.joueur(), s.geste(Pinceau.Mode.ELEVER, 3, 1, x, z))), "troisième geste accepté");
        });
    }

    /** Aplanir puis annuler : chaque bloc de la zone revient, l'argent n'a bougé à aucun moment, le journal ne marque plus rien. */
    @GameTest(template = "empty", batch = "terra_annuler", timeoutTicks = 300)
    public static void annulationRendLesBlocsSansToucherArgent(final GameTestHelper helper)
    {
        final BlockPos o0 = helper.absolutePos(new BlockPos(1, BAS, 1));
        scene(helper, "terra_annuler", marches(o0), s -> {
            final int h = s.o().getY() + 4;
            final List<BlockState> avantBlocs = cliche(s.level(), s.o(), h);
            final long tresor = s.tresor();
            final long bourse = s.bourse();
            check(Terraformation.geste(s.joueur(), s.geste(Pinceau.Mode.APLANIR, 7, h, s.o().getX(), s.o().getZ())) == null, "geste refusé");
            final String refus = Terraformation.annuler(s.joueur(), s.ville().getID());
            check(refus == null, "annulation refusée : " + refus);
            check(s.tresor() == tresor && s.bourse() == bourse, "argent touché : trésor " + s.tresor() + " au lieu de " + tresor + ", bourse "
                                                                + s.bourse() + " au lieu de " + bourse);
            final List<BlockState> apres = cliche(s.level(), s.o(), h);
            int diff = 0;
            for (int i = 0; i < apres.size(); i++)
            {
                diff += apres.get(i) == avantBlocs.get(i) ? 0 : 1;
            }
            check(diff == 0, diff + " blocs différents après l'annulation");
            check(!Faconnage.get(s.level()).estFaconne(s.o().offset(-3, 0, 0).atY(h)), "le journal marque encore le remblai annulé");
            check(!Terraformation.annulable(s.ville().getID()), "encore annulable après l'annulation");
        });
    }

    /** Aplanir, miner un bloc du remblai, annuler : refusé, aucun bloc remis. */
    @GameTest(template = "empty", batch = "terra_annuler_refus", timeoutTicks = 300)
    public static void annulationRefuseeApresUnBlocMine(final GameTestHelper helper)
    {
        final BlockPos o0 = helper.absolutePos(new BlockPos(1, BAS, 1));
        scene(helper, "terra_annuler_refus", marches(o0), s -> {
            final int h = s.o().getY() + 4;
            check(Terraformation.geste(s.joueur(), s.geste(Pinceau.Mode.APLANIR, 7, h, s.o().getX(), s.o().getZ())) == null, "geste refusé");
            final long avant = s.argent();
            final BlockPos mine = s.o().offset(-3, 0, 0).atY(h);
            check(s.level().getBlockState(mine).is(Blocks.GRASS_BLOCK), "mise en place : pas de remblai en " + mine.toShortString());
            s.level().setBlock(mine, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            final String refus = Terraformation.annuler(s.joueur(), s.ville().getID());
            check(Terraformation.CHANGE.equals(refus), "refus attendu « " + Terraformation.CHANGE + " », reçu " + refus);
            check(s.argent() == avant, "argent touché par l'annulation refusée");
            check(s.level().getBlockState(s.o().offset(2, 0, 0).atY(h + 2)).isAir(), "des blocs sont revenus malgré le refus");
        });
    }

    /** Paquets hors bornes : pinceau inconnu, mode inconnu, pas hors limite ou nul, centres impairs, 17 zones, trop loin, hauteur absurde. */
    @GameTest(template = "empty", batch = "terra_paquet", timeoutTicks = 300)
    public static void paquetHorsBornesRefuse(final GameTestHelper helper)
    {
        final BlockPos o0 = helper.absolutePos(new BlockPos(1, BAS, 1));
        scene(helper, "terra_paquet", marches(o0), s -> {
            final int h = s.o().getY() + 4;
            final int x = s.o().getX(), z = s.o().getZ(), id = s.ville().getID();
            final List<Integer> dixSept = new ArrayList<>();
            for (int k = 0; k < Pinceau.MAX_ZONES + 1; k++)
            {
                dixSept.add(x);
                dixSept.add(z);
            }
            final List<TerraPayload> mauvais = List.of(
              new TerraPayload(id, Pinceau.Mode.APLANIR.ordinal(), 5, h, List.of(x, z)),
              new TerraPayload(id, Pinceau.Mode.values().length, 7, h, List.of(x, z)),
              new TerraPayload(id, -1, 7, h, List.of(x, z)),
              new TerraPayload(id, Pinceau.Mode.ELEVER.ordinal(), 7, 5, List.of(x, z)),
              new TerraPayload(id, Pinceau.Mode.ELEVER.ordinal(), 7, 0, List.of(x, z)),
              new TerraPayload(id, Pinceau.Mode.APLANIR.ordinal(), 7, h, List.of(x)),
              new TerraPayload(id, Pinceau.Mode.APLANIR.ordinal(), 7, h, List.of()),
              new TerraPayload(id, Pinceau.Mode.APLANIR.ordinal(), 7, h, dixSept),
              new TerraPayload(id, Pinceau.Mode.APLANIR.ordinal(), 7, h, List.of(x, z, x + 250, z)),
              new TerraPayload(id, Pinceau.Mode.APLANIR.ordinal(), 7, h + 10, List.of(x, z)),
              new TerraPayload(id + 1000, Pinceau.Mode.APLANIR.ordinal(), 7, h, List.of(x, z)));
            final long avant = s.argent();
            for (final TerraPayload p : mauvais)
            {
                final String refus = Terraformation.geste(s.joueur(), p);
                check(refus != null, "paquet accepté : " + p);
            }
            check(s.argent() == avant, "argent touché par un paquet refusé");
            check(s.level().getBlockState(s.o().offset(2, 0, 0).atY(h + 2)).is(Blocks.GRASS_BLOCK)
                    && s.level().getBlockState(s.o().offset(-3, 0, 0).atY(h - 1)).is(Blocks.GRASS_BLOCK), "terrain touché par un paquet refusé");
            // Témoin : le même geste, bien formé, passe
            check(Terraformation.geste(s.joueur(), new TerraPayload(id, Pinceau.Mode.APLANIR.ordinal(), 7, h, List.of(x, z))) == null, "le geste témoin est refusé");
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Outils

    /** Les états de la zone de 9 × 9 autour de o, de h − 4 à h + 6. */
    private static List<BlockState> cliche(final ServerLevel level, final BlockPos o, final int h)
    {
        final List<BlockState> etats = new ArrayList<>();
        for (int dx = -4; dx <= 4; dx++)
        {
            for (int dz = -4; dz <= 4; dz++)
            {
                for (int y = h - 4; y <= h + 6; y++)
                {
                    etats.add(level.getBlockState(new BlockPos(o.getX() + dx, y, o.getZ() + dz)));
                }
            }
        }
        return etats;
    }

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

    private static void vider(final ServerLevel level, final BlockPos o, final int r)
    {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++)
        {
            for (int dz = -r; dz <= r; dz++)
            {
                for (int y = o.getY() - BAS; y < o.getY() + HAUT; y++)
                {
                    pos.set(o.getX() + dx, y, o.getZ() + dz);
                    if (!level.getBlockState(pos).isAir())
                    {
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
