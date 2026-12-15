package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.entity.ArenaMannequin;
import fr.kodistan.interregne.arena.entity.ArenaMannequinHostile;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Supplier;

/**
 * The training dummy of the arena (demande de Duncan du 2026-12-12): its entity, its egg in the arena's creative tab,
 * {@code /arene dev mannequin}, and its death, which is a player's death through the very code of the players
 * ({@link ArenaKillCredit}, {@link ArenaScoring}, {@link ArenaKO}). Creative and dev commands only: the egg does
 * nothing in the hands of a player in survival or adventure, so no real game can farm a dummy.
 */
public final class ArenaMannequins
{
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, InterregneMod.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(InterregneMod.MODID);

    /** Never saved: a dummy left behind is gone at the next restart. Summoned by its egg or the dev command only. */
    public static final Supplier<EntityType<ArenaMannequin>> MANNEQUIN = ENTITIES.register("arena_mannequin",
      () -> EntityType.Builder.<ArenaMannequin>of(ArenaMannequin::new, MobCategory.MISC)
             .sized(0.6F, 1.8F)
             .clientTrackingRange(10)
             .noSave()
             .noSummon()
             .build("arena_mannequin"));

    public static final DeferredItem<Egg> EGG =
      ITEMS.registerItem("arena_mannequin_egg", properties -> new Egg(properties, MANNEQUIN));

    public static final Supplier<EntityType<ArenaMannequinHostile>> HOSTILE = ENTITIES.register("arena_mannequin_hostile",
      () -> EntityType.Builder.<ArenaMannequinHostile>of(ArenaMannequinHostile::new, MobCategory.MISC)
             .sized(0.6F, 1.8F)
             .clientTrackingRange(10)
             .noSave()
             .noSummon()
             .build("arena_mannequin_hostile"));

    public static final DeferredItem<Egg> HOSTILE_EGG =
      ITEMS.registerItem("arena_mannequin_hostile_egg", properties -> new Egg(properties, HOSTILE));

    private ArenaMannequins()
    {
    }

    /** From {@link ArenaItemParts#register}, whose creative tab shows the egg. */
    static void register(final IEventBus modBus)
    {
        ENTITIES.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(EntityAttributeCreationEvent.class, event -> {
            event.put(MANNEQUIN.get(), ArenaMannequin.attributes().build());
            event.put(HOSTILE.get(), ArenaMannequinHostile.hostileAttributes().build());
        });
        ArenaRuntime.addCloseHook((level, arena) -> ArenaMannequin.in(level, arena).forEach(ArenaMannequin::discard));
        ArenaCommands.addDev("mannequin", () -> Commands.literal("mannequin").executes(context -> {
            final ServerPlayer player = ArenaCommands.devPlayer(context);
            if (player == null)
            {
                return 0;
            }
            ArenaCommands.devLog(context.getSource(), "mannequin");
            final Vec3 at = player.position().add(player.getLookAngle().multiply(3, 0, 3));
            return spawn(player.serverLevel(), at, player.getYRot() + 180) == null ? 0 : 1;
        })
          // Where it is said, without a player in game: for the RouteShot passes (« execute in <arène> run … »)
          .then(Commands.argument("pos", Vec3Argument.vec3()).executes(context -> {
              final Vec3 at = Vec3Argument.getVec3(context, "pos");
              ArenaCommands.devLog(context.getSource(), "mannequin en " + at);
              return spawn(context.getSource().getLevel(), at, 0) == null ? 0 : 1;
          })));
    }

    /** A dummy standing at {@code at}, facing {@code yaw}; null when the level refused it. */
    @Nullable
    public static ArenaMannequin spawn(final ServerLevel level, final Vec3 at, final float yaw)
    {
        return spawn(MANNEQUIN.get(), level, at, yaw);
    }

    /** {@link #spawn(ServerLevel, Vec3, float)} for either dummy. */
    @Nullable
    public static ArenaMannequin spawn(final EntityType<? extends ArenaMannequin> type, final ServerLevel level, final Vec3 at, final float yaw)
    {
        final ArenaMannequin dummy = type.create(level);
        if (dummy == null)
        {
            return null;
        }
        dummy.moveTo(at.x, at.y, at.z, yaw, 0);
        dummy.setYHeadRot(yaw);
        dummy.setYBodyRot(yaw);
        return level.addFreshEntity(dummy) ? dummy : null;
    }

    /**
     * A dummy died: in an arena, the death of a player (credit, score, Influence, events for the announcer, the crowd and
     * the feed, the kill listeners), then the knock-out.
     *
     * @return false out of the arenas: an ordinary mob's death
     */
    public static boolean onDeath(final ArenaMannequin dummy, final ServerLevel level, final DamageSource source)
    {
        if (dummy.arena() == null)
        {
            return false;
        }
        ArenaKillCredit.onDeath(dummy, source);
        ArenaKO.play(level, dummy.position(), source);
        return true;
    }

    /** The dummy's egg: in creative only, it puts a dummy where it is used. */
    public static final class Egg extends Item
    {
        private final Supplier<? extends EntityType<? extends ArenaMannequin>> dummy;

        public Egg(final Properties properties, final Supplier<? extends EntityType<? extends ArenaMannequin>> dummy)
        {
            super(properties);
            this.dummy = dummy;
        }

        @Override
        public InteractionResult useOn(final UseOnContext context)
        {
            final Player player = context.getPlayer();
            if (player == null || !player.isCreative())
            {
                if (player != null && !context.getLevel().isClientSide)
                {
                    player.displayClientMessage(Component.translatable("item.interregne.arena_mannequin_egg.creative_only").withStyle(ChatFormatting.RED), true);
                }
                return InteractionResult.FAIL;
            }
            if (context.getLevel() instanceof ServerLevel level)
            {
                final BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
                spawn(dummy.get(), level, Vec3.atBottomCenterOf(pos), player.getYRot() + 180);
            }
            return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
        }

        @Override
        public void appendHoverText(final ItemStack stack, final TooltipContext context, final List<Component> lines, final TooltipFlag flag)
        {
            lines.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("item.interregne.arena_mannequin_egg.creative_only").withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
