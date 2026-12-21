package fr.kodistan.interregne.client.music;

import com.mojang.brigadier.arguments.StringArgumentType;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.music.MusicSource;
import fr.kodistan.interregne.music.TrackPools;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

import java.util.List;
import java.util.Locale;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * Client command {@code /musique}: says which source owns the music, which pool and which track are active, and where
 * the city zone is. {@code /musique pistes} lists every pool; {@code /musique forcer cite|domaine|palais|donjon1|donjon2|donjon3|colonie|survie|auto} pretends
 * to be in a zone, to hear a pool without walking to it.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class MusicDebugCommand
{
    private MusicDebugCommand()
    {
    }

    @SubscribeEvent
    public static void onCommands(final RegisterClientCommandsEvent event)
    {
        event.getDispatcher().register(literal("musique")
          .executes(context -> status())
          .then(literal("pistes").executes(context -> pools()))
          .then(literal("forcer")
                  .then(argument("zone", StringArgumentType.word())
                          .suggests((context, builder) -> SharedSuggestionProvider.suggest(List.of("cite", "domaine", "palais", "donjon1", "donjon2", "donjon3", "colonie", "survie", "auto"), builder))
                          .executes(context -> force(StringArgumentType.getString(context, "zone"))))));
    }

    private static int status()
    {
        final Minecraft mc = Minecraft.getInstance();
        final MusicSource owner = ClientMusic.owner();
        say("Source active : " + owner.label() + (ClientMusic.forced() != null ? " (FORCÉE par /musique forcer)" : ""));

        final CityZone city = ClientMusic.cityZone();
        if (city == null)
        {
            say("Zone de la cité : aucune (la génération de la cité la pose ; pour une cité faite à la main : /interregne musique cite definir <rayon>)");
        }
        else if (mc.player != null)
        {
            final double[] b = city.bounds();
            final double edge = city.distance(mc.player.getX(), mc.player.getZ());
            say("Zone de la cité : x " + Math.round(b[0]) + " à " + Math.round(b[2]) + ", z " + Math.round(b[1]) + " à " + Math.round(b[3]) + ", " + city.dimension() + " ; "
                  + (ClientMusic.tracker().inCity() ? "tu es dedans" : "tu es dehors, " + ClientMusic.zoneImperiale().nom()) + (edge > 0 ? " (" + Math.round(edge) + " blocs du bord)" : ""));
        }
        say("Colonie : " + (ClientMusic.inColony() ? ClientMusic.colonyName() : "aucune") + " (zone de la colonie)");
        say("Mini-jeu : " + (ClientMusic.miniGame() == null ? "aucun"
          : ClientMusic.miniGame() + (ClientMusic.miniGameTrack() == null ? " (pool minijeu vide : partie en silence)" : " → " + ClientMusic.miniGameTrack())));

        say("Palais : " + (ClientMusic.dansLePalais() ? "tu es dedans" : "tu es dehors") + " ; donjon : " + (ClientMusic.donjon() == 0 ? "aucun" : ClientMusic.donjon()));
        final List<String> pool = owner.isTheme() ? ClientMusic.pool(owner.themePool()) : switch (owner)
        {
            case MINIGAME -> ClientMusic.pool(TrackPools.MINIGAME);
            case ARENE -> ClientMusic.pool("arene");
            case COLONY -> ClientMusic.pool(TrackPools.COLONY);
            default -> ClientMusic.pool(TrackPools.CREATIVE);
        };
        say("Pool : " + owner.label() + (owner == MusicSource.SURVIVAL ? " (pool créative mêlée à la musique de Minecraft)" : "") + ", " + pool.size() + " piste(s)");

        final ZoneMusicInstance track = ClientMusic.current();
        if (track != null)
        {
            say("Piste en cours : " + track.event() + " (volume du fondu " + Math.round(track.level() * 100) + " %)");
        }
        else if (owner != MusicSource.SURVIVAL)
        {
            say("Piste en cours : aucune, la prochaine dans " + Math.max(0, ClientMusic.gap() / 20) + " s");
        }
        else
        {
            say("Piste en cours : celle de Minecraft" + (ClientMusic.pending() != null
              ? " ; la prochaine sera " + ClientMusic.pending().getEvent().value().getLocation()
              : ClientMusic.decided() ? " ; la prochaine sera aussi une de Minecraft" : ""));
        }
        say("Musique de Minecraft : " + (ClientMusic.tracker().silencesVanilla()
          ? "coupée" + (owner == MusicSource.SURVIVAL ? " (reprise dans " + ClientMusic.tracker().holdLeft() / 20 + " s)" : "")
          : "active"));
        say("Curseur Musique : " + Math.round(mc.options.getSoundSourceVolume(SoundSource.MUSIC) * 100) + " %");
        return 1;
    }

    private static int pools()
    {
        final List<String> names = new java.util.ArrayList<>(TrackPools.THEME_POOLS);
        names.addAll(List.of(TrackPools.COLONY, TrackPools.CREATIVE, TrackPools.MINIGAME));
        for (final String name : names)
        {
            final List<String> tracks = ClientMusic.pool(name);
            say("Pool « " + name + " » : " + (tracks.isEmpty() ? "vide" : tracks.size() + " piste(s)"));
            for (final String track : tracks)
            {
                say("  - " + track + (TrackPools.isPlaceholder(track, name) ? "  [PLACEHOLDER]" : ""));
            }
        }
        return 1;
    }

    private static int force(final String zone)
    {
        final MusicSource source = switch (zone.toLowerCase(Locale.ROOT))
        {
            case "cite" -> MusicSource.CITY;
            case "domaine" -> MusicSource.DOMAINE;
            case "palais" -> MusicSource.PALAIS;
            case "donjon1" -> MusicSource.DONJON_1;
            case "donjon2" -> MusicSource.DONJON_2;
            case "donjon3" -> MusicSource.DONJON_3;
            case "colonie" -> MusicSource.COLONY;
            case "survie" -> MusicSource.SURVIVAL;
            default -> null;
        };
        ClientMusic.force(source);
        say(source == null ? "Zone réelle rétablie." : "Zone forcée : " + source.label() + " (jusqu'à /musique forcer auto ou la déconnexion)");
        return 1;
    }

    private static void say(final String text)
    {
        InterregneMod.LOGGER.info("[Musique] {}", text);
        if (Minecraft.getInstance().player != null)
        {
            Minecraft.getInstance().player.sendSystemMessage(Component.literal(text));
        }
    }
}
