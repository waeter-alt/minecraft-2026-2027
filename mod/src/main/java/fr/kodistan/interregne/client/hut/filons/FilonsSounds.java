package fr.kodistan.interregne.client.hut.filons;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The game's sounds, vanilla ones played in the UI (heard by the player alone, wherever the camera is): a clink for each
 * nugget broken, a little rising bell tune when the time is up.
 */
public final class FilonsSounds
{
    /** The end tune: milliseconds after the end, note block pitch (an arpeggio up, then the octave). */
    private static final long[][] TUNE = {{0, 0}, {110, 4}, {220, 7}, {380, 12}};

    private static final Deque<long[]> pending = new ArrayDeque<>();
    private static long tuneStart;

    private FilonsSounds()
    {
    }

    public static void nugget()
    {
        final float pitch = 0.9f + ThreadLocalRandom.current().nextFloat() * 0.25f;
        play(SoundEvents.EXPERIENCE_ORB_PICKUP, pitch, 0.6f);
        play(SoundEvents.AMETHYST_BLOCK_HIT, pitch * 1.2f, 0.8f);
    }

    public static void end()
    {
        pending.clear();
        for (final long[] note : TUNE)
        {
            pending.add(note);
        }
        tuneStart = Util.getMillis();
        tick();
    }

    /**
     * Plays the tune's notes whose time has come; called every frame of the hut window.
     */
    public static void tick()
    {
        final long since = Util.getMillis() - tuneStart;
        while (!pending.isEmpty() && pending.peek()[0] <= since)
        {
            final long[] note = pending.poll();
            play(SoundEvents.NOTE_BLOCK_BELL.value(), (float) Math.pow(2, (note[1] - 12) / 12.0) * 2f, 0.7f);
        }
    }

    private static void play(final SoundEvent sound, final float pitch, final float volume)
    {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }
}
