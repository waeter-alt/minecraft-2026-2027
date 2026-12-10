// [claude-build] La roue a aubes de la salle des soufflets (Tour des Souffles) : un tourbillon de la Cape lestee a sa portee la lance
// (CapeEvenements) ; elle tourne `elan` secondes puis s'arrete. Le datapack lit `lancee` et, quand toutes tournent ensemble, les passe
// `fixee` (elles ne s'arretent plus). `facing` = le cote que regarde sa face ; `phase` = l'image montree pendant la rotation.
package fr.atelier.grappin;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.MapCodec;
import org.slf4j.Logger;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class RoueAubes extends HorizontalDirectionalBlock implements SimpleWaterloggedBlock {
    public static final BooleanProperty LANCEE = BooleanProperty.create("lancee");
    public static final BooleanProperty FIXEE = BooleanProperty.create("fixee");
    public static final IntegerProperty PHASE = IntegerProperty.create("phase", 0, 1);
    public static final IntegerProperty ELAN = IntegerProperty.create("elan", 0, RoueCalcul.DUREE);
    public static final BooleanProperty EAU = BlockStateProperties.WATERLOGGED;
    public static final MapCodec<RoueAubes> CODEC = simpleCodec(RoueAubes::new);
    private static final VoxelShape FORME = Block.box(2, 0, 4, 14, 16, 14);
    private static final Logger LOG = LogUtils.getLogger();

    public RoueAubes(Properties proprietes) {
        super(proprietes);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LANCEE, false).setValue(FIXEE, false)
                .setValue(PHASE, 0).setValue(ELAN, 0).setValue(EAU, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> constructeur) {
        constructeur.add(FACING, LANCEE, FIXEE, PHASE, ELAN, EAU);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext contexte) {
        return defaultBlockState().setValue(FACING, contexte.getHorizontalDirection().getOpposite())
                .setValue(EAU, contexte.getLevel().getFluidState(contexte.getClickedPos()).getType() == Fluids.WATER);
    }

    @Override
    protected VoxelShape getShape(BlockState etat, BlockGetter niveau, BlockPos pos, CollisionContext contexte) {
        return FORME;
    }

    @Override
    protected FluidState getFluidState(BlockState etat) {
        return etat.getValue(EAU) ? Fluids.WATER.getSource(false) : super.getFluidState(etat);
    }

    @Override
    protected BlockState updateShape(BlockState etat, Direction direction, BlockState voisin, LevelAccessor niveau, BlockPos pos, BlockPos posVoisin) {
        if (etat.getValue(EAU)) {
            niveau.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(niveau));
        }
        return super.updateShape(etat, direction, voisin, niveau, pos, posVoisin);
    }

    /** Un coup de tourbillon : la roue repart pour RoueCalcul.DUREE secondes. */
    static void lancer(Level niveau, BlockPos pos, BlockState etat) {
        if (etat.getValue(FIXEE)) {
            return;
        }
        niveau.playSound(null, pos, SoundEvents.WOODEN_TRAPDOOR_OPEN, SoundSource.BLOCKS, 1.5F, 0.6F);
        niveau.playSound(null, pos, SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_AMBIENT, SoundSource.BLOCKS, 2.0F, 1.0F);
        niveau.setBlock(pos, etat.setValue(LANCEE, true).setValue(ELAN, RoueCalcul.DUREE), Block.UPDATE_ALL);
    }

    /** Le clic droit d'un joueur sur une roue (RoueClic l'envoie) : tout est reverifie ici. */
    static void cliquer(Player joueur, BlockPos pos) {
        Level niveau = joueur.level();
        if (joueur.isSpectator() || !niveau.isLoaded(pos) || joueur.getEyePosition().distanceTo(Vec3.atCenterOf(pos)) > RoueCalcul.PORTEE_CLIC + 2) {
            return;
        }
        BlockState etat = niveau.getBlockState(pos);
        if (!(etat.getBlock() instanceof RoueAubes)) {
            return;
        }
        boolean freinee = !etat.getValue(FIXEE) && briserFreins(joueur, pos);
        LOG.info("[Roue] clic de {} en {} : {}", joueur.getScoreboardName(), pos.toShortString(),
                freinee ? "freins brises" : etat.getValue(FIXEE) ? "verrouillee" : "lancee");
        if (freinee) {
            return;     // elle ne part qu'au clic suivant : lancee maintenant, le donjon (Roue Maitresse) la remettrait aussitot a l'arret
        }
        if (!etat.getValue(FIXEE)) {
            lancer(niveau, pos, etat);
            return;
        }
        // Le donjon reecrit la barre d'action toutes les deux secondes : le coup de bois et les etincelles disent que le clic a porte.
        niveau.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 2.0F, 0.6F);
        if (niveau instanceof ServerLevel monde) {
            monde.sendParticles(ParticleTypes.WAX_ON, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 30, 0.6, 0.6, 0.6, 0.5);
        }
        joueur.displayClientMessage(Component.translatable("message.donjon.roue_aubes.verrouillee").withStyle(ChatFormatting.YELLOW), true);
    }

    /** Un frein : un bloc que le tourbillon sait briser (tag donjon:cassable), colle a la roue. */
    static boolean estFrein(Level niveau, BlockPos bloc, BlockPos roue) {
        return bloc.distManhattan(roue) == 1 && niveau.getBlockState(bloc).is(CapeEvenements.CASSABLE);
    }

    private static boolean briserFreins(Player joueur, BlockPos roue) {
        Level niveau = joueur.level();
        boolean brises = false;
        for (Direction cote : Direction.values()) {
            BlockPos voisin = roue.relative(cote);
            if (estFrein(niveau, voisin, roue)) {
                niveau.destroyBlock(voisin, false, joueur);
                brises = true;
            }
        }
        return brises;
    }

    /** Toute roue lancee a une image en attente, qu'elle le soit par un tourbillon ou par une fonction du donjon. */
    @Override
    protected void onPlace(BlockState etat, Level niveau, BlockPos pos, BlockState avant, boolean deplace) {
        super.onPlace(etat, niveau, pos, avant, deplace);
        if (etat.getValue(LANCEE)) {
            niveau.scheduleTick(pos, this, RoueCalcul.PERIODE);
        }
    }

    @Override
    protected void tick(BlockState etat, ServerLevel monde, BlockPos pos, RandomSource alea) {
        if (!etat.getValue(LANCEE)) {
            return;
        }
        boolean fixee = etat.getValue(FIXEE);
        int avant = etat.getValue(ELAN);
        int elan = RoueCalcul.apres(avant, fixee, monde.getGameTime());
        boolean tourne = RoueCalcul.tourne(elan, fixee);
        monde.setBlock(pos, etat.setValue(ELAN, elan).setValue(LANCEE, tourne).setValue(PHASE, tourne ? 1 - etat.getValue(PHASE) : 0),
                Block.UPDATE_CLIENTS);
        if (tourne) {
            monde.scheduleTick(pos, this, RoueCalcul.PERIODE);
        }
        if (!tourne) {
            monde.playSound(null, pos, SoundEvents.WOODEN_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 1.5F, 0.5F);
        } else if (Math.floorMod(monde.getGameTime(), 20L) < RoueCalcul.PERIODE) {
            // un coup de bois par seconde : on entend la roue faiblir (les dernieres secondes, plus grave)
            monde.playSound(null, pos, SoundEvents.WOOD_STEP, SoundSource.BLOCKS, 1.2F, !fixee && elan <= 6 ? 0.5F : 0.8F);
        }
    }

    @Override
    public void animateTick(BlockState etat, Level niveau, BlockPos pos, RandomSource alea) {
        if (!etat.getValue(LANCEE)) {
            return;
        }
        for (int i = 0; i < 4; i++) {
            double angle = alea.nextDouble() * Math.PI * 2;
            double x = pos.getX() + 0.5 + Math.cos(angle) * 0.8, y = pos.getY() + 1.1 + Math.sin(angle) * 0.8;
            niveau.addParticle(etat.getValue(EAU) ? ParticleTypes.BUBBLE : ParticleTypes.SPLASH, x, y, pos.getZ() + 0.4, -Math.sin(angle) * 0.2,
                    Math.cos(angle) * 0.2, 0);
        }
    }
}
