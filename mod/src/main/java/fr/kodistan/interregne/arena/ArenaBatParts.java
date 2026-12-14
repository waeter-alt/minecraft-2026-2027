package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.item.ArenaBatItem;
import com.mojang.brigadier.arguments.FloatArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The baseball bat (T10, mod/docs/mode-pvp.md, 5.5): its item, {@link ArenaBat}'s listeners and hooks (death, exit,
 * HUD), the bat as a rare item ({@link ArenaRewards}) and {@code /arene dev donner batte}.
 */
public final class ArenaBatParts
{
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(InterregneMod.MODID);

    public static final DeferredItem<ArenaBatItem> BAT = ITEMS.register("arena_bat", () -> new ArenaBatItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));

    private ArenaBatParts()
    {
    }

    /** Called once from the mod constructor, through {@link ArenaRegistries}. */
    public static void register(final IEventBus modBus)
    {
        ITEMS.register(modBus);
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> ArenaBat.tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener(ItemTossEvent.class, ArenaBat::onToss);
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, ArenaBat::onJoin);
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> ArenaBat.reset());

        // At a death and again at the exit (the death hooks run there too): the bat and what it set aside go with the kit
        ArenaSessions.addDeathHook(ArenaBat::clear);
        ArenaHud.addProvider(ArenaBat::fillHud);
        ArenaRewards.register("batte", ArenaBat::newBat);
        ArenaCommands.addDev("donner batte", () -> Commands.literal("donner").then(Commands.literal("batte").executes(context -> {
            final ServerPlayer player = ArenaCommands.devPlayer(context);
            if (player == null)
            {
                return 0;
            }
            ArenaCommands.devLog(context.getSource(), "batte donnée à " + player.getGameProfile().getName());
            if (!ArenaBat.give(player))
            {
                context.getSource().sendFailure(Component.literal("Pas de batte pour un joueur mort"));
                return 0;
            }
            context.getSource().sendSuccess(() -> Component.literal("Batte donnée"), false);
            return 1;
        })));
        // For the RouteShot passes (« execute in <arène> run … »): the dummies there thrown as by a full swing aimed up
        ArenaCommands.addDev("ejecter", () -> Commands.literal("ejecter").then(Commands.argument("pos", Vec3Argument.vec3())
          .then(Commands.argument("yaw", FloatArgumentType.floatArg()).executes(context -> {
              final Vec3 at = Vec3Argument.getVec3(context, "pos");
              ArenaCommands.devLog(context.getSource(), "éjection des mannequins en " + at);
              return ArenaBat.ejectForDev(context.getSource().getLevel(), at, FloatArgumentType.getFloat(context, "yaw"));
          }))));
    }
}
