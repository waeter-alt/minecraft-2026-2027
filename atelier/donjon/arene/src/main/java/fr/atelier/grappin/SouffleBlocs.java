// [claude-build] Les blocs de la Tour des Souffles (donjon 3) : le courant d'air invisible et les quatre bouches a vent.
// Modeles : atelier/modeles/souffles/*.bbmodel, exportes par atelier/scripts/souffles_modeles.sh.
package fr.atelier.grappin;

import java.util.List;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

public final class SouffleBlocs {
    private SouffleBlocs() {
    }

    /** Le courant d'air : invisible, pose devant une bouche par les scripts du donjon (pas d'objet). */
    public static final DeferredBlock<CourantAir> COURANT_AIR = Grappin.BLOCS.register("courant_air",
            () -> new CourantAir(BlockBehaviour.Properties.of().mapColor(MapColor.NONE).noOcclusion().noCollission().strength(-1.0F, 3600000.0F)
                    .pushReaction(PushReaction.BLOCK).replaceable()));

    private static BlockBehaviour.Properties bouche(MapColor couleur) {
        return BlockBehaviour.Properties.of().mapColor(couleur).noOcclusion().strength(-1.0F, 3600000.0F).sound(SoundType.COPPER)
                .pushReaction(PushReaction.BLOCK).lightLevel(etat -> etat.getValue(BoucheAir.ACTIF) ? 7 : 0);
    }

    /** La grille de sol d'ou monte le courant ascendant. */
    public static final DeferredBlock<BoucheAir> ASCENDANTE = Grappin.BLOCS.register("bouche_ascendante",
            () -> new BoucheAir(bouche(MapColor.STONE), Block.box(0, 0, 0, 16, 4, 16)));

    /** La hotte de plafond d'ou tombe le courant rabattant. */
    public static final DeferredBlock<BoucheAir> DESCENDANTE = Grappin.BLOCS.register("bouche_descendante",
            () -> new BoucheAir(bouche(MapColor.COLOR_ORANGE), Shapes.or(Block.box(0, 14, 0, 16, 16, 16), Block.box(1.5, 7, 1.5, 14.5, 14, 14.5))));

    public static final DeferredBlock<BoucheMurale> DROITE = Grappin.BLOCS.register("bouche_droite",
            () -> new BoucheMurale(bouche(MapColor.COLOR_CYAN)));

    public static final DeferredBlock<BoucheMurale> GAUCHE = Grappin.BLOCS.register("bouche_gauche",
            () -> new BoucheMurale(bouche(MapColor.COLOR_CYAN)));

    public static final List<DeferredItem<BlockItem>> BLOCS_OBJETS = List.of(
            Grappin.ITEMS.registerSimpleBlockItem("bouche_ascendante", ASCENDANTE),
            Grappin.ITEMS.registerSimpleBlockItem("bouche_descendante", DESCENDANTE),
            Grappin.ITEMS.registerSimpleBlockItem("bouche_droite", DROITE),
            Grappin.ITEMS.registerSimpleBlockItem("bouche_gauche", GAUCHE));

    /** Charge la classe (donc les inscriptions ci-dessus) avant que les registres du mod soient branches. */
    static void charger() {
    }
}
