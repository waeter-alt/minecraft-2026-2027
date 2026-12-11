// [claude-build] La lampe de service en cage (refonte de la piscine), suspendue au plafond : allumee ou eteinte, posee par le generateur.
// Modeles : atelier/modeles/piscine/*.bbmodel (atelier/scripts/piscine_blocs.py).
package fr.atelier.grappin;

import com.mojang.serialization.MapCodec;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

public class LampeStation extends DecorStation {
    public static final BooleanProperty ALLUMEE = BooleanProperty.create("allumee");
    private final MapCodec<LampeStation> codec;

    public LampeStation(Properties proprietes, double[][] formeNord, boolean mural) {
        super(proprietes, formeNord, mural);
        this.codec = simpleCodec(p -> new LampeStation(p, formeNord, mural));
        registerDefaultState(defaultBlockState().setValue(ALLUMEE, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return codec;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> constructeur) {
        super.createBlockStateDefinition(constructeur);
        constructeur.add(ALLUMEE);
    }
}
