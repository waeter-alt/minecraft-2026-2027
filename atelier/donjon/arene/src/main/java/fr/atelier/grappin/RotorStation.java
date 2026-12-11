// [claude-build] Le rotor de turbine (refonte de la Station) : a l arret ou en marche, pose par le generateur.
// Modeles : atelier/modeles/piscine/*.bbmodel (atelier/scripts/piscine_blocs.py).
package fr.atelier.grappin;

import com.mojang.serialization.MapCodec;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

public class RotorStation extends DecorStation {
    public static final BooleanProperty MARCHE = BooleanProperty.create("marche");
    private final MapCodec<RotorStation> codec;

    public RotorStation(Properties proprietes, double[][] formeNord, boolean mural) {
        super(proprietes, formeNord, mural);
        this.codec = simpleCodec(p -> new RotorStation(p, formeNord, mural));
        registerDefaultState(defaultBlockState().setValue(MARCHE, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return codec;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> constructeur) {
        super.createBlockStateDefinition(constructeur);
        constructeur.add(MARCHE);
    }
}
