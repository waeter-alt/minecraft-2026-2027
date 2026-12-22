package fr.kodistan.interregne.arena;

import com.mojang.brigadier.context.CommandContext;
import fr.kodistan.interregne.arena.entity.ArenaThrownItem;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/**
 * {@code /arene dev objet <grenade|fumigene> <x> <y> <z>} (retours 2, conception 2.4): a grenade or a smoke bomb lands at
 * once at the given point, by the same way as a thrown one ({@link ArenaItemParts#impact}), with no throw to aim. For the
 * captures and the smoke measure ({@code client/dev/arena/SmokeBench}), and for trying them alone. Typed by a player,
 * the item is theirs (a grenade spares them, a smoke spares their colony); from a function or the console, nobody's.
 */
final class ArenaItemDev
{
    private ArenaItemDev()
    {
    }

    /** Called once from {@link ArenaItemParts#register}. */
    static void register()
    {
        ArenaCommands.addDev("objet", () -> Commands.literal("objet")
          .then(Commands.literal(ArenaThrownItem.GRENADE)
            .then(Commands.argument("pos", Vec3Argument.vec3()).executes(context -> land(context, ArenaThrownItem.GRENADE))))
          .then(Commands.literal(ArenaThrownItem.SMOKE)
            .then(Commands.argument("pos", Vec3Argument.vec3()).executes(context -> land(context, ArenaThrownItem.SMOKE)))));
    }

    private static int land(final CommandContext<CommandSourceStack> context, final String kind)
    {
        final CommandSourceStack source = context.getSource();
        final Vec3 at = Vec3Argument.getVec3(context, "pos");
        final ItemStack look = new ItemStack(ArenaThrownItem.GRENADE.equals(kind) ? ArenaItemParts.GRENADE.get() : ArenaItemParts.SMOKE.get());
        final ArenaThrownItem thrown;
        if (source.getEntity() instanceof LivingEntity thrower && thrower.level() == source.getLevel())
        {
            thrown = ArenaThrownItem.thrownBy(thrower, kind, look);
        }
        else
        {
            thrown = new ArenaThrownItem(ArenaItemParts.THROWN.get(), source.getLevel());
            // The kind is only set by thrownBy, which needs a thrower: the saved form sets it without one
            final CompoundTag tag = new CompoundTag();
            tag.putString("kind", kind);
            thrown.readAdditionalSaveData(tag);
            thrown.setItem(look);
        }
        thrown.moveTo(at.x, at.y, at.z);
        ArenaCommands.devLog(source, String.format(Locale.ROOT, "objet %s en %.1f %.1f %.1f", kind, at.x, at.y, at.z));
        thrown.land(at);
        source.sendSuccess(() -> Component.literal("Objet : " + kind), false);
        return 1;
    }
}
