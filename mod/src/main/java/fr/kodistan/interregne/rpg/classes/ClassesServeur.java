package fr.kodistan.interregne.rpg.classes;

import fr.kodistan.interregne.network.ClasseChoisirPayload;
import fr.kodistan.interregne.network.ClasseEtatPayload;
import fr.kodistan.interregne.network.ClassePlusTardPayload;
import fr.kodistan.interregne.network.ClasseReponsePayload;
import fr.kodistan.interregne.network.Net;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Server side of the class screen. Skeleton: the logic comes next.
 */
public final class ClassesServeur
{
    private ClassesServeur()
    {
    }

    public static void register(final IEventBus modBus)
    {
    }

    public static void registerPayloads(final PayloadRegistrar registrar)
    {
        registrar.playToServer(ClasseChoisirPayload.TYPE, ClasseChoisirPayload.STREAM_CODEC, ClassesServeur::onChoisir);
        registrar.playToServer(ClassePlusTardPayload.TYPE, ClassePlusTardPayload.STREAM_CODEC, ClassesServeur::onPlusTard);
        Net.toClient(registrar, ClasseEtatPayload.TYPE, ClasseEtatPayload.STREAM_CODEC,
          p -> fr.kodistan.interregne.client.rpg.classes.ClientClasses.recevoir(p));
        Net.toClient(registrar, ClasseReponsePayload.TYPE, ClasseReponsePayload.STREAM_CODEC,
          p -> fr.kodistan.interregne.client.rpg.classes.ClientClasses.recevoir(p));
    }

    private static void onChoisir(final ClasseChoisirPayload payload, final IPayloadContext context)
    {
    }

    private static void onPlusTard(final ClassePlusTardPayload payload, final IPayloadContext context)
    {
    }
}
