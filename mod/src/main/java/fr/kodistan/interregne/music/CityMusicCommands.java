package fr.kodistan.interregne.music;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.politics.Empire;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * /interregne musique cite definir &lt;rayon&gt; | retirer | info : where the imperial city's theme plays.
 * The citadel's generation sets it by itself ({@link #setForCitadel}); this is for a hand-built city or a correction.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class CityMusicCommands
{
    private CityMusicCommands()
    {
    }

    @SubscribeEvent
    public static void onRegister(final RegisterCommandsEvent event)
    {
        event.getDispatcher().register(Commands.literal("interregne")
          .then(Commands.literal("musique").requires(source -> source.hasPermission(2))
                  .then(Commands.literal("cite")
                          .then(Commands.literal("definir")
                                  .then(Commands.argument("rayon", IntegerArgumentType.integer(10, 400))
                                          .executes(CityMusicCommands::define)))
                          .then(Commands.literal("retirer").executes(CityMusicCommands::remove))
                          .then(Commands.literal("info").executes(CityMusicCommands::info)))));
    }

    /**
     * The zone of a citadel generated around {@code centre}, walls included, plus the margin outside.
     */
    public static void setForCitadel(final CommandSourceStack source, final BlockPos centre, final int half)
    {
        MusicSync.setCityZone(source.getServer(), CityZone.square(source.getLevel().dimension().location().toString(), centre.getX(), centre.getZ(), half + CityZone.MARGIN));
    }

    private static int define(final CommandContext<CommandSourceStack> context)
    {
        final CommandSourceStack source = context.getSource();
        final int radius = IntegerArgumentType.getInteger(context, "rayon");
        final BlockPos centre = BlockPos.containing(source.getPosition());
        final CityZone zone = CityZone.square(source.getLevel().dimension().location().toString(), centre.getX(), centre.getZ(), radius);
        MusicSync.setCityZone(source.getServer(), zone);
        source.sendSuccess(() -> Component.literal("Zone musicale de la cité impériale : " + describe(zone)), true);
        return 1;
    }

    private static int remove(final CommandContext<CommandSourceStack> context)
    {
        final CommandSourceStack source = context.getSource();
        if (Empire.get(source.getServer()).cityZone() == null)
        {
            source.sendFailure(Component.literal("Aucune zone musicale de cité n'est définie."));
            return 0;
        }
        MusicSync.setCityZone(source.getServer(), null);
        source.sendSuccess(() -> Component.literal("Zone musicale de la cité impériale retirée : plus de thème de cité."), true);
        return 1;
    }

    private static int info(final CommandContext<CommandSourceStack> context)
    {
        final CommandSourceStack source = context.getSource();
        final CityZone zone = Empire.get(source.getServer()).cityZone();
        source.sendSuccess(() -> Component.literal(zone == null
          ? "Aucune zone musicale de cité n'est définie (/interregne musique cite definir <rayon>)."
          : "Zone musicale de la cité impériale : " + describe(zone)), false);
        return zone == null ? 0 : 1;
    }

    private static String describe(final CityZone zone)
    {
        final double[] b = zone.bounds();
        return "x " + Math.round(b[0]) + " à " + Math.round(b[2]) + ", z " + Math.round(b[1]) + " à " + Math.round(b[3]) + " (" + zone.dimension() + ")"
               + (zone.walls().isEmpty() ? ", carré" : ", enceinte de " + zone.walls().size() + " côtés, " + zone.towers().size() + " tours, " + zone.boxes().size() + " rectangles (barbacane, pont)");
    }
}
