// [claude-build] Les blocs des iles de la Tour des Souffles (donjon 3) : le decor d'apres les images de reference, la manche a air (le
// temoin d'un courant) et le levier-girouette. Textures et modeles : atelier/scripts/souffles_blocs.py (.bbmodel dans
// atelier/modeles/souffles), exportes par souffles_modeles.sh ; blockstates, objets et noms : souffles_ressources.py.
package fr.atelier.grappin;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

public final class IlesBlocs {
    private IlesBlocs() {
    }

    public static final List<DeferredItem<BlockItem>> BLOCS_OBJETS = new ArrayList<>();

    /** La cle de la porte d'etain des Soufflets : la chambre des rotors la donne (le coffre apparait quand les trois rotors tournent). */
    public static final DeferredItem<net.minecraft.world.item.Item> CLE_ETAIN = Grappin.ITEMS.registerSimpleItem("cle_etain",
            new net.minecraft.world.item.Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.UNCOMMON));

    /** La cle du Nid : le Carillon la donne (le coffre apparait quand les cinq fanions sont au vent). Elle ouvrira la porte du Nid. */
    public static final DeferredItem<net.minecraft.world.item.Item> CLE_NID = Grappin.ITEMS.registerSimpleItem("cle_nid",
            new net.minecraft.world.item.Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.UNCOMMON));

    /** Le courant du pertuis (invisible, garde l'eau de sa case, sans objet) : on ne le remonte que leste. */
    public static final DeferredBlock<CourantPertuis> PERTUIS = Grappin.BLOCS.register("courant_pertuis",
            () -> new CourantPertuis(BlockBehaviour.Properties.of().mapColor(MapColor.WATER).noOcclusion().noCollission()
                    .strength(-1.0F, 3600000.0F).pushReaction(PushReaction.BLOCK).replaceable()));

    private static <B extends Block> DeferredBlock<B> inscrire(String nom, java.util.function.Supplier<B> bloc) {
        DeferredBlock<B> inscrit = Grappin.BLOCS.register(nom, bloc);
        BLOCS_OBJETS.add(Grappin.ITEMS.registerSimpleBlockItem(nom, inscrit));
        return inscrit;
    }

    private static BlockBehaviour.Properties pierre(MapColor couleur) {
        return BlockBehaviour.Properties.of().mapColor(couleur).strength(1.5F, 6.0F).sound(SoundType.STONE);
    }

    /** Une touffe sans collision, qu'on arrache d'un coup. */
    private static BlockBehaviour.Properties plante(MapColor couleur, SoundType son) {
        return BlockBehaviour.Properties.of().mapColor(couleur).noCollission().noOcclusion().instabreak().sound(son)
                .pushReaction(PushReaction.DESTROY);
    }

    private static BlockBehaviour.Properties mecanisme(MapColor couleur, SoundType son) {
        return BlockBehaviour.Properties.of().mapColor(couleur).noOcclusion().strength(-1.0F, 3600000.0F).sound(son)
                .pushReaction(PushReaction.BLOCK);
    }

    static DeferredBlock<RotorVent> ROTOR_VENT;
    static DeferredBlock<CoffreSouffles> COFFRE_SOUFFLES;

    static {
        inscrire("pierre_blonde",() -> new Block(pierre(MapColor.SAND)));
        inscrire("colonne_blonde", () -> new ColonneBlonde(pierre(MapColor.SAND).noOcclusion()));
        inscrire("arc_blond", () -> new ArcBlond(pierre(MapColor.SAND).noOcclusion()));
        inscrire("margelle_blanche", () -> new SlabBlock(pierre(MapColor.QUARTZ)));
        inscrire("carreaux_bassin", () -> new Block(pierre(MapColor.COLOR_LIGHT_BLUE)));
        inscrire("enduit_ciel", () -> new Block(pierre(MapColor.COLOR_LIGHT_BLUE)));
        inscrire("dalle_lumineuse", () -> new Block(pierre(MapColor.SNOW).lightLevel(etat -> 15)));
        inscrire("plafond_lames", () -> new net.minecraft.world.level.block.RotatedPillarBlock(pierre(MapColor.STONE)));
        inscrire("coeur_bleu", () -> new Block(pierre(MapColor.COLOR_CYAN).sound(SoundType.AMETHYST).lightLevel(etat -> 15)));
        // le nuage ne porte personne : on passe au travers (le donjon rattrape les chutes)
        inscrire("nuage", () -> new HalfTransparentBlock(BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(0.2F).sound(SoundType.WOOL)
                .noCollission().noOcclusion().isViewBlocking((etat, niveau, pos) -> false).isSuffocating((etat, niveau, pos) -> false)) {
        });
        inscrire("garde_corps", () -> new IronBarsBlock(BlockBehaviour.Properties.of().mapColor(MapColor.QUARTZ).strength(0.5F).sound(SoundType.GLASS)
                .noOcclusion()) {
        });
        for (String couleur : List.of("mauve", "rose_bleu", "pastel", "flamboyant")) {
            inscrire("parterre_" + couleur, () -> new PlanteDecor(plante(MapColor.PLANT, SoundType.GRASS).offsetType(BlockBehaviour.OffsetType.XZ),
                    Block.box(2, 0, 2, 14, 10, 14)));
        }
        inscrire("cerisier_grappe", () -> new PlanteDecor(plante(MapColor.COLOR_PINK, SoundType.CHERRY_LEAVES), Block.box(1, 2, 1, 15, 16, 15)));
        inscrire("lierre_rideau", () -> new PlanteDecor(plante(MapColor.PLANT, SoundType.VINE), Block.box(2, 0, 2, 14, 16, 14)));
        inscrire("racines_pendantes", () -> new PlanteDecor(plante(MapColor.DIRT, SoundType.HANGING_ROOTS), Block.box(2, 0, 2, 14, 16, 14)));
        inscrire("manche_a_air", () -> new MancheAAir(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PINK).noOcclusion()
                .strength(-1.0F, 3600000.0F).sound(SoundType.WOOL).pushReaction(PushReaction.BLOCK)));
        inscrire("levier_girouette", () -> new LevierGirouette(BlockBehaviour.Properties.of().noCollission().noOcclusion().strength(0.5F)
                .sound(SoundType.COPPER).pushReaction(PushReaction.DESTROY)));
        // les mecanismes du pied de la Tour, incassables : le donjon s'en sert
        inscrire("roue_aubes", () -> new RoueAubes(mecanisme(MapColor.WOOD, SoundType.WOOD)));
        inscrire("soufflet", () -> new Soufflet(mecanisme(MapColor.COLOR_BROWN, SoundType.WOOD)));
        inscrire("tuyau_orgue", () -> new TuyauOrgue(mecanisme(MapColor.COLOR_ORANGE, SoundType.COPPER)));
        inscrire("bouton_carillon", () -> new BoutonCarillon(mecanisme(MapColor.GOLD, SoundType.COPPER).noCollission()));
        // la version 2 : l'anneau (un ancrage qui se tire), le deflecteur et le rotor de la chambre des rotors
        inscrire("anneau_traction", () -> new AnneauTraction(mecanisme(MapColor.COLOR_BLUE, SoundType.CHAIN)));
        inscrire("deflecteur", () -> new Deflecteur(mecanisme(MapColor.COLOR_ORANGE, SoundType.COPPER)));
        ROTOR_VENT = inscrire("rotor_vent", () -> new RotorVent(mecanisme(MapColor.WOOD, SoundType.WOOD)));
        // la version 4.15.0 : le nid de brindilles, un cube plein qu'on casse a la main (le Sanctuaire du Nid et l'Aire de la Bourrasque).
        // Sa collision reste celle d'un cube, mais ses branches depassent du cube : noOcclusion, comme les autres modeles qui ne sont pas un
        // cube_all, sinon la case est opaque (lumiere 0) et les branches, eclairees depuis leur propre case, s'affichent noires.
        inscrire("nid_brindilles", () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.5F)
                .sound(SoundType.MANGROVE_ROOTS).noOcclusion()));
        // la version 4.37.0 : le coffre de la Tour, a la place du coffre de Minecraft (Luca, 16/12 : un coffre dans la DA de chaque donjon)
        COFFRE_SOUFFLES = inscrire("coffre_souffles", () -> new CoffreSouffles(BlockBehaviour.Properties.of().mapColor(MapColor.QUARTZ)
                .strength(2.5F).sound(SoundType.STONE).noOcclusion()));
    }

    /** Le moulinet (4.33.0) : son entite ne sert qu'a faire tourner son helice (RotorVentRendu). */
    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RotorVentEntite>> ROTOR_VENT_ENTITE = DonjonBlocs.BLOCS_ENTITES.register(
            "rotor_vent", () -> BlockEntityType.Builder.of(RotorVentEntite::new, ROTOR_VENT.get()).build(null));

    /** Le coffre (4.37.0) : son inventaire, et le couvercle anime (CoffreSoufflesRendu). */
    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CoffreSoufflesEntite>> COFFRE_SOUFFLES_ENTITE =
            DonjonBlocs.BLOCS_ENTITES.register("coffre_souffles", () -> BlockEntityType.Builder.of(CoffreSoufflesEntite::new,
                    COFFRE_SOUFFLES.get()).build(null));

    /** Charge la classe (donc les inscriptions ci-dessus) avant que les registres du mod soient branches. */
    static void charger() {
    }
}
