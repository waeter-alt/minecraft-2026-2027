// [claude-build] La porte de cabine du Vestiaire (refonte de la piscine) : voyant vert libre, rouge occupee ; posee par le generateur, sans clic.
// Modeles : atelier/modeles/piscine/*.bbmodel (atelier/scripts/piscine_blocs.py).
package fr.atelier.grappin;

import com.mojang.serialization.MapCodec;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

public class CabineStation extends DecorStation {
    public static final BooleanProperty OCCUPEE = BooleanProperty.create("occupee");
    private final MapCodec<CabineStation> codec;

    public CabineStation(Properties proprietes, double[][] formeNord, boolean mural) {
        super(proprietes, formeNord, mural);
        this.codec = simpleCodec(p -> new CabineStation(p, formeNord, mural));
        registerDefaultState(defaultBlockState().setValue(OCCUPEE, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return codec;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> constructeur) {
        super.createBlockStateDefinition(constructeur);
        constructeur.add(OCCUPEE);
    }
}
