// [claude-build] Les blocs de decor du Donjon de la Station (station de pompage steampunk) : pompe, chaudiere, cadran mural.
// Modeles : atelier/modeles/station/*.bbmodel (atelier/scripts/station_decor_3d.py), exportes par station_decor_modeles.sh.
package fr.atelier.grappin;

import java.util.List;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

public final class StationBlocs {
    private StationBlocs() {
    }

    public static final DeferredBlock<PompeStation> POMPE = Grappin.BLOCS.register("pompe_station",
            () -> new PompeStation(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).noOcclusion().strength(3.5F)
                    .sound(SoundType.COPPER).lightLevel(e -> e.getValue(PompeStation.EN_MARCHE) ? 7 : 0)));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PompeEntite>> POMPE_ENTITE = DonjonBlocs.BLOCS_ENTITES.register(
            "pompe_station", () -> BlockEntityType.Builder.of(PompeEntite::new, POMPE.get()).build(null));

    public static final DeferredBlock<ChaudiereStation> CHAUDIERE = Grappin.BLOCS.register("chaudiere",
            () -> new ChaudiereStation(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).noOcclusion().strength(3.5F)
                    .sound(SoundType.COPPER).lightLevel(e -> e.getValue(ChaudiereStation.ALLUMEE) ? 13 : 0)));

    public static final DeferredBlock<DecorStation> CADRAN = Grappin.BLOCS.register("cadran",
            () -> new DecorStation(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).noOcclusion().noCollission().strength(1.0F)
                    .sound(SoundType.COPPER), new double[][] {{3, 0, 12.5, 13, 13.5, 16}}, true));

    // Le Vestiaire (atelier/scripts/vestiaire_3d.py) : douche murale qui coule au clic droit, lavabo, banc qui se raccorde a ses voisins.
    public static final DeferredBlock<DoucheStation> DOUCHE = Grappin.BLOCS.register("douche",
            () -> new DoucheStation(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).noOcclusion().noCollission().strength(1.0F)
                    .sound(SoundType.METAL)));

    public static final DeferredBlock<DecorStation> LAVABO = Grappin.BLOCS.register("lavabo",
            () -> new DecorStation(BlockBehaviour.Properties.of().mapColor(MapColor.QUARTZ).noOcclusion().strength(1.5F)
                    .sound(SoundType.STONE), new double[][] {{2, 8, 5, 14, 12, 15}, {6, 0, 10, 10, 8, 14}}, true));

    public static final DeferredBlock<BancStation> BANC = Grappin.BLOCS.register("banc",
            () -> new BancStation(BlockBehaviour.Properties.of().mapColor(MapColor.SAND).noOcclusion().strength(1.5F)
                    .sound(SoundType.WOOD)));

    /** Le levier de commande du Poste (ouvre la bonde) : un levier de Minecraft (memes etats, meme signal) redessine ; voyant vert tire. */
    public static final DeferredBlock<LevierStation> LEVIER = Grappin.BLOCS.register("levier_station",
            () -> new LevierStation(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).noCollission().noOcclusion().strength(0.8F)
                    .sound(SoundType.METAL).pushReaction(PushReaction.DESTROY).lightLevel(e -> e.getValue(LeverBlock.POWERED) ? 4 : 0)));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LevierStationEntite>> LEVIER_ENTITE = DonjonBlocs.BLOCS_ENTITES.register(
            "levier_station", () -> BlockEntityType.Builder.of(LevierStationEntite::new, LEVIER.get()).build(null));

    /** La porte de la Station (Vestiaire, Sas) : immobile, posee dans le passage par les fonctions du donjon, qui l'ouvrent en changeant sa donnee Ouverte. */
    public static final net.neoforged.neoforge.registries.DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<PorteStation>> PORTE = Grappin.ENTITES.register("porte_station",
            () -> net.minecraft.world.entity.EntityType.Builder.<PorteStation>of(PorteStation::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(1.0F, 1.0F)
                    .fireImmune()
                    .clientTrackingRange(10)
                    .updateInterval(20)
                    .build("porte_station"));

    /** La plaque lestee (secteur B) : enfoncee (`active`) par un joueur leste debout dessus. */
    public static final DeferredBlock<PlaqueStation> PLAQUE_PRESSION = Grappin.BLOCS.register("plaque_station",
            () -> new PlaqueStation(BlockBehaviour.Properties.of().mapColor(MapColor.GOLD).noOcclusion().strength(-1.0F, 3600000.0F)
                    .sound(SoundType.COPPER).pushReaction(PushReaction.BLOCK).lightLevel(e -> e.getValue(PlaqueStation.ACTIVE) ? 7 : 0)));

    /** Un courant (invisible, garde l'eau de sa case) : sens et vitesse ; la poussee est calculee chez le joueur (CourantClient). */
    public static final DeferredBlock<CourantStation> COURANT = Grappin.BLOCS.register("courant_station",
            () -> new CourantStation(BlockBehaviour.Properties.of().mapColor(MapColor.WATER).noOcclusion().noCollission().strength(-1.0F, 3600000.0F)
                    .pushReaction(PushReaction.BLOCK).replaceable()));

    /** La valve de la piscine (Hall des Bassins) : un clic droit la tourne a fond ; c'est la propriete `tournee` que lit le datapack. */
    public static final DeferredBlock<ValveStation> VALVE = Grappin.BLOCS.register("valve_station",
            () -> new ValveStation(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).noOcclusion().strength(-1.0F, 3600000.0F)
                    .sound(SoundType.METAL).pushReaction(PushReaction.BLOCK).lightLevel(e -> e.getValue(ValveStation.TOURNEE) ? 3 : 0)));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ValveStationEntite>> VALVE_ENTITE = DonjonBlocs.BLOCS_ENTITES.register(
            "valve_station", () -> BlockEntityType.Builder.of(ValveStationEntite::new, VALVE.get()).build(null));

    /** La vanne de la Station (plus de grille vanilla) : incassable, retiree par le datapack pour ouvrir. */
    public static final DeferredBlock<VanneStation> VANNE = Grappin.BLOCS.register("vanne_station",
            () -> new VanneStation(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).noOcclusion().strength(-1.0F, 3600000.0F)
                    .sound(SoundType.COPPER).pushReaction(PushReaction.BLOCK)));

    /** Le barrage de planches (tag donjon:cassable) : la Cape lestee le brise d'un coup de tourbillon. */
    public static final DeferredBlock<BarrageStation> PLANCHE = Grappin.BLOCS.register("planche_station",
            () -> new BarrageStation(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).noOcclusion().strength(-1.0F, 3600000.0F)
                    .sound(SoundType.WOOD).pushReaction(PushReaction.BLOCK)));

    /** L'echelle de service : elle remonte la Grande Cuve a cote des bouches A et C (tag minecraft:climbable). */
    public static final DeferredBlock<EchelleStation> ECHELLE = Grappin.BLOCS.register("echelle_station",
            () -> new EchelleStation(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).noOcclusion().forceSolidOff().strength(-1.0F, 3600000.0F)
                    .sound(SoundType.COPPER).pushReaction(PushReaction.BLOCK)));

    // La refonte de la piscine (zone 1 : Hall et Vestiaire). Modeles : atelier/modeles/piscine (atelier/scripts/piscine_blocs.py).
    private static BlockBehaviour.Properties piscine(MapColor couleur, SoundType son, boolean collision) {
        BlockBehaviour.Properties p = BlockBehaviour.Properties.of().mapColor(couleur).noOcclusion().strength(1.0F).sound(son);
        return collision ? p : p.noCollission();
    }

    public static final DeferredBlock<DecorStation> PLONGEOIR_PLANCHE = Grappin.BLOCS.register("plongeoir_planche",
            () -> new DecorStation(piscine(MapColor.QUARTZ, SoundType.STONE, true), new double[][] {{2, 12, 0, 14, 14.2, 16}}, false));
    public static final DeferredBlock<DecorStation> PLONGEOIR_PIED = Grappin.BLOCS.register("plongeoir_pied",
            () -> new DecorStation(piscine(MapColor.STONE, SoundType.STONE, true), new double[][] {{1, 0, 0, 15, 14, 16}}, false));
    public static final DeferredBlock<DecorStation> LIGNE_EAU = Grappin.BLOCS.register("ligne_eau",
            () -> new DecorStation(piscine(MapColor.COLOR_BLUE, SoundType.WOOL, false), new double[][] {{0, 6.5, 6, 16, 10.5, 10}}, false));
    public static final DeferredBlock<EchelleStation> ECHELLE_BASSIN = Grappin.BLOCS.register("echelle_bassin",
            () -> new EchelleStation(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).noOcclusion().forceSolidOff().strength(1.0F)
                    .sound(SoundType.METAL)));
    public static final DeferredBlock<DecorStation> BOUEE = Grappin.BLOCS.register("bouee",
            () -> new DecorStation(piscine(MapColor.COLOR_RED, SoundType.WOOL, false), new double[][] {{1.2, 0, 13, 14.8, 16, 16}}, true));
    public static final DeferredBlock<DecorStation> TRANSAT_TETE = Grappin.BLOCS.register("transat_tete",
            () -> new DecorStation(piscine(MapColor.COLOR_BLUE, SoundType.WOOD, true), new double[][] {{1, 0, 0, 15, 7, 16}}, false));
    public static final DeferredBlock<DecorStation> TRANSAT_PIED = Grappin.BLOCS.register("transat_pied",
            () -> new DecorStation(piscine(MapColor.COLOR_BLUE, SoundType.WOOD, true), new double[][] {{1, 0, 0, 15, 6.5, 16}}, false));
    public static final DeferredBlock<DecorStation> CHRONO_MURAL = Grappin.BLOCS.register("chrono_mural",
            () -> new DecorStation(piscine(MapColor.QUARTZ, SoundType.METAL, false), new double[][] {{1, 1, 13.2, 15, 15, 16}}, true));
    public static final DeferredBlock<DecorStation> GRILLE_BONDE = Grappin.BLOCS.register("grille_bonde",
            () -> new DecorStation(piscine(MapColor.METAL, SoundType.METAL, false), new double[][] {{0, 0, 0, 16, 1, 16}}, false));
    public static final DeferredBlock<CabineStation> CABINE = Grappin.BLOCS.register("cabine",
            () -> new CabineStation(piscine(MapColor.QUARTZ, SoundType.WOOD, true), new double[][] {{0, 0, 0, 16, 16, 1.5}}, false));
    public static final DeferredBlock<LampeStation> LAMPE_CAGE = Grappin.BLOCS.register("lampe_cage",
            () -> new LampeStation(piscine(MapColor.METAL, SoundType.LANTERN, false).lightLevel(e -> e.getValue(LampeStation.ALLUMEE) ? 12 : 0),
                    new double[][] {{5, 6.5, 5, 11, 16, 11}}, false));

    // zones 2 a 6 : la station de pompage (atelier/modeles/piscine/, piscine_blocs.py)
    public static final DeferredBlock<DecorStation> CONDUITE_DROIT = Grappin.BLOCS.register("conduite_droit",
            () -> new DecorStation(piscine(MapColor.COLOR_GRAY, SoundType.METAL, true), new double[][] {{3, 3, 0, 13, 13, 16}}, false));
    public static final DeferredBlock<DecorStation> CONDUITE_COUDE = Grappin.BLOCS.register("conduite_coude",
            () -> new DecorStation(piscine(MapColor.COLOR_GRAY, SoundType.METAL, true), new double[][] {{3, 3, 0, 16, 13, 13}}, false));
    public static final DeferredBlock<DecorStation> CONDUITE_JONCTION = Grappin.BLOCS.register("conduite_jonction",
            () -> new DecorStation(piscine(MapColor.COLOR_GRAY, SoundType.METAL, true), new double[][] {{3, 3, 0, 16, 13, 16}}, false));
    public static final DeferredBlock<DecorStation> CONDUITE_BRIDE = Grappin.BLOCS.register("conduite_bride",
            () -> new DecorStation(piscine(MapColor.COLOR_GRAY, SoundType.METAL, true), new double[][] {{2, 2, 0, 14, 14, 16}}, false));
    public static final DeferredBlock<DecorStation> FILTRE_SABLE = Grappin.BLOCS.register("filtre_sable",
            () -> new DecorStation(piscine(MapColor.SAND, SoundType.GLASS, true), new double[][] {{0, 0, 0, 16, 16, 16}}, false));
    public static final DeferredBlock<LampeStation> ARMOIRE_ELEC = Grappin.BLOCS.register("armoire_elec",
            () -> new LampeStation(piscine(MapColor.COLOR_GRAY, SoundType.METAL, true).lightLevel(e -> e.getValue(LampeStation.ALLUMEE) ? 7 : 0),
                    new double[][] {{1, 0, 7, 15, 16, 16}}, false));
    public static final DeferredBlock<DecorStation> CAILLEBOTIS = Grappin.BLOCS.register("caillebotis",
            () -> new DecorStation(piscine(MapColor.METAL, SoundType.METAL, true), FormesStation.CAILLEBOTIS, false));
    public static final DeferredBlock<DecorStation> HUBLOT = Grappin.BLOCS.register("hublot",
            () -> new DecorStation(piscine(MapColor.COLOR_GRAY, SoundType.METAL, true), new double[][] {{0, 0, 0, 16, 16, 16}}, false));
    public static final DeferredBlock<RotorStation> ROTOR_TURBINE = Grappin.BLOCS.register("rotor_turbine",
            () -> new RotorStation(piscine(MapColor.COLOR_ORANGE, SoundType.METAL, true), new double[][] {{0, 0, 6, 16, 16, 10}}, false));

    public static final List<DeferredItem<BlockItem>> BLOCS_OBJETS = List.of(
            Grappin.ITEMS.registerSimpleBlockItem("pompe_station", POMPE),
            Grappin.ITEMS.registerSimpleBlockItem("chaudiere", CHAUDIERE),
            Grappin.ITEMS.registerSimpleBlockItem("cadran", CADRAN),
            Grappin.ITEMS.registerSimpleBlockItem("douche", DOUCHE),
            Grappin.ITEMS.registerSimpleBlockItem("lavabo", LAVABO),
            Grappin.ITEMS.registerSimpleBlockItem("banc", BANC),
            Grappin.ITEMS.registerSimpleBlockItem("levier_station", LEVIER),
            Grappin.ITEMS.registerSimpleBlockItem("valve_station", VALVE),
            Grappin.ITEMS.registerSimpleBlockItem("vanne_station", VANNE),
            Grappin.ITEMS.registerSimpleBlockItem("echelle_station", ECHELLE),
            Grappin.ITEMS.registerSimpleBlockItem("planche_station", PLANCHE),
            Grappin.ITEMS.registerSimpleBlockItem("plaque_station", PLAQUE_PRESSION),
            Grappin.ITEMS.registerSimpleBlockItem("plongeoir_planche", PLONGEOIR_PLANCHE),
            Grappin.ITEMS.registerSimpleBlockItem("plongeoir_pied", PLONGEOIR_PIED),
            Grappin.ITEMS.registerSimpleBlockItem("ligne_eau", LIGNE_EAU),
            Grappin.ITEMS.registerSimpleBlockItem("echelle_bassin", ECHELLE_BASSIN),
            Grappin.ITEMS.registerSimpleBlockItem("bouee", BOUEE),
            Grappin.ITEMS.registerSimpleBlockItem("transat_tete", TRANSAT_TETE),
            Grappin.ITEMS.registerSimpleBlockItem("transat_pied", TRANSAT_PIED),
            Grappin.ITEMS.registerSimpleBlockItem("chrono_mural", CHRONO_MURAL),
            Grappin.ITEMS.registerSimpleBlockItem("grille_bonde", GRILLE_BONDE),
            Grappin.ITEMS.registerSimpleBlockItem("cabine", CABINE),
            Grappin.ITEMS.registerSimpleBlockItem("lampe_cage", LAMPE_CAGE),
            Grappin.ITEMS.registerSimpleBlockItem("conduite_droit", CONDUITE_DROIT),
            Grappin.ITEMS.registerSimpleBlockItem("conduite_coude", CONDUITE_COUDE),
            Grappin.ITEMS.registerSimpleBlockItem("conduite_jonction", CONDUITE_JONCTION),
            Grappin.ITEMS.registerSimpleBlockItem("conduite_bride", CONDUITE_BRIDE),
            Grappin.ITEMS.registerSimpleBlockItem("filtre_sable", FILTRE_SABLE),
            Grappin.ITEMS.registerSimpleBlockItem("armoire_elec", ARMOIRE_ELEC),
            Grappin.ITEMS.registerSimpleBlockItem("caillebotis", CAILLEBOTIS),
            Grappin.ITEMS.registerSimpleBlockItem("hublot", HUBLOT),
            Grappin.ITEMS.registerSimpleBlockItem("rotor_turbine", ROTOR_TURBINE));

    /** Charge la classe (donc les inscriptions ci-dessus) avant que les registres du mod soient branches. */
    static void charger() {
    }
}
