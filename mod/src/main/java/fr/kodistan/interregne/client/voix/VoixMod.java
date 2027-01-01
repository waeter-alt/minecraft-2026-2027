package fr.kodistan.interregne.client.voix;

import de.maxhenkel.voicechat.gui.onboarding.OnboardingManager;
import de.maxhenkel.voicechat.voice.client.ClientManager;
import de.maxhenkel.voicechat.voice.client.ClientVoicechat;
import net.minecraft.client.gui.screens.Screen;
import org.jetbrains.annotations.Nullable;

/**
 * The only class touching Simple Voice Chat's types: loaded once ModList says the mod is there.
 */
final class VoixMod
{
    private VoixMod()
    {
    }

    static boolean aFaire()
    {
        return OnboardingManager.isOnboarding();
    }

    static boolean joignable()
    {
        final ClientVoicechat client = ClientManager.getClient();
        return client != null && client.getConnection() != null && client.getConnection().isConnected();
    }

    static Screen guide(@Nullable final Screen parent)
    {
        return OnboardingManager.getOnboardingScreen(parent);
    }
}
