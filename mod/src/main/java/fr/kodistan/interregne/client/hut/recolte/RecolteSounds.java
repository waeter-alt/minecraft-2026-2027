package fr.kodistan.interregne.client.hut.recolte;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.List;

/**
 * The game's sounds, vanilla ones played in the UI (heard by the player alone), standing in for the mock-up's beeps: a
 * note block pling climbing the major scale with the streak (its 0 to 24 semitones fit the pitch range 0.5 to 2.0
 * exactly) over a soft thump, a low bass for a miss, a knock on wood for a bounce, a hat for each beat of the countdown,
 * bell arpeggios for a milestone (an octave higher for BONUS MAX) and for the end.
 * <p>
 * Notes are timed with {@link Util#getMillis()} and let out from the window's render, not its tick: the 50 ms client
 * tick would round the arpeggios' 60 ms steps to 50 or 100 and break the mock-up's rhythm.
 */
public final class RecolteSounds
{
    private record Pending(RecolteGame.Sound sound, int semitone, long at)
    {
    }

    private static final List<Pending> pending = new ArrayList<>();

    private RecolteSounds()
    {
    }

    /**
     * Takes the game's new sounds and plays those whose time has come; called on every frame of the scene.
     */
    public static void pump(final RecolteGame game)
    {
        final long now = Util.getMillis();
        for (final RecolteGame.SoundEvent event : game.drainSounds())
        {
            pending.add(new Pending(event.sound(), event.semitone(), now + event.delayMs()));
        }
        for (int i = 0; i < pending.size(); )
        {
            final Pending p = pending.get(i);
            if (p.at() <= now)
            {
                pending.remove(i);
                play(p.sound(), p.semitone());
            }
            else
            {
                i++;
            }
        }
    }

    /**
     * Forgets the notes not played yet (the game stopped, the window closed).
     */
    public static void clear()
    {
        pending.clear();
    }

    private static void play(final RecolteGame.Sound sound, final int semitone)
    {
        switch (sound)
        {
            case CATCH ->
            {
                ui(SoundEvents.NOTE_BLOCK_PLING.value(), pitch(semitone - 12), 0.6f);
                ui(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 0.7f, 0.35f);
            }
            case MISS -> ui(SoundEvents.NOTE_BLOCK_BASS.value(), 0.5f, 0.5f);
            case BONK -> ui(SoundEvents.WOOD_HIT, 1.2f, 0.5f);
            case TICK -> ui(SoundEvents.NOTE_BLOCK_HAT.value(), 1.4f, 0.5f);
            case MILESTONE -> ui(SoundEvents.NOTE_BLOCK_BELL.value(), pitch(semitone - 12), 0.6f);
            case MILESTONE_HIGH -> ui(SoundEvents.NOTE_BLOCK_BELL.value(), pitch(semitone), 0.45f);
            case END -> ui(SoundEvents.NOTE_BLOCK_BELL.value(), pitch(semitone - 12), 0.7f);
        }
    }

    private static float pitch(final int semitones)
    {
        return (float) Math.max(0.5, Math.min(2.0, Math.pow(2, semitones / 12.0)));
    }

    private static void ui(final SoundEvent sound, final float pitch, final float volume)
    {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }
}
