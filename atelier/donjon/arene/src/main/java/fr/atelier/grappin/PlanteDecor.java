// [claude-build] Une plante de decor (parterre, grappe de cerisier, lierre, racines) : ni collision ni support exige, la ou le donjon la
// pose elle reste. Elle suit le decalage au hasard de Minecraft (les parterres), ce qui casse l'alignement des touffes.
package fr.atelier.grappin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class PlanteDecor extends Block {
    private final VoxelShape contour;

    public PlanteDecor(Properties proprietes, VoxelShape contour) {
        super(proprietes);
        this.contour = contour;
    }

    @Override
    protected VoxelShape getShape(BlockState etat, BlockGetter niveau, BlockPos pos, CollisionContext contexte) {
        Vec3 d = etat.getOffset(niveau, pos);
        return contour.move(d.x, d.y, d.z);
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState etat, BlockGetter niveau, BlockPos pos) {
        return true;
    }
}
