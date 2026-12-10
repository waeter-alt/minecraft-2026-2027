package fr.kodistan.interregne.client.shader;

import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Which Solas settings a graphics card gets on first launch, and when the settings file may still be changed for the
 * player. Pure logic, so it is tested without a game (the costs behind the tiers are in mod/docs/shader-solas.md).
 */
public final class ShaderTier
{
    /** HAUT = Kodistan settings, MOYEN and BAS = Solas's own MEDIUM and LOW profiles, AUCUN = shader turned off once. */
    public enum Tier
    {
        HAUT, MOYEN, BAS, AUCUN
    }

    private static final Pattern RTX = Pattern.compile("rtx\\s*(\\d{4})");
    private static final Pattern GTX = Pattern.compile("gtx\\s*(\\d{3,4})");
    private static final Pattern RX = Pattern.compile("rx\\s*(\\d{3,4})");

    private ShaderTier()
    {
    }

    /**
     * Tier for an OpenGL renderer string ("NVIDIA GeForce GTX 1060 6GB/PCIe/SSE2", "Intel(R) UHD Graphics 620"...).
     * The thresholds follow the frame rates estimated for each card in mod/docs/shader-solas.md, aiming at 60 frames a
     * second at 1080p; a card nobody recognises gets the middle tier rather than a guess at either end.
     */
    public static Tier forRenderer(final String renderer)
    {
        if (renderer == null || renderer.isBlank())
        {
            return Tier.MOYEN;
        }
        final String s = renderer.toLowerCase(Locale.ROOT);
        if (s.contains("llvmpipe") || s.contains("softpipe") || s.contains("swrast") || s.contains("basic render"))
        {
            // No graphics card at all: the processor draws the picture
            return Tier.AUCUN;
        }
        if (s.contains("intel") || s.contains("hd graphics") || s.contains("iris"))
        {
            return intel(s);
        }
        if (s.contains("apple"))
        {
            return s.contains("pro") || s.contains("max") || s.contains("ultra") ? Tier.HAUT : Tier.MOYEN;
        }
        Matcher m = RTX.matcher(s);
        if (m.find())
        {
            return m.group(1).equals("2050") ? Tier.MOYEN : Tier.HAUT;
        }
        if (s.contains("rtx"))
        {
            // Workstation RTX cards ("RTX A2000", "RTX 2000 Ada")
            return Tier.HAUT;
        }
        m = GTX.matcher(s);
        if (m.find())
        {
            return gtx(Integer.parseInt(m.group(1)));
        }
        if (s.matches(".*\\bmx\\s*\\d{3}.*") || s.matches(".*\\bgt\\s*\\d{3,4}.*"))
        {
            return Tier.BAS;
        }
        if (s.contains("radeon") || s.contains("amd"))
        {
            return amd(s);
        }
        return Tier.MOYEN;
    }

    private static Tier intel(final String s)
    {
        if (s.contains("arc"))
        {
            // Discrete Arc A380 / A580 / A750 / B580; "Arc(TM) Graphics" alone is the integrated one of recent laptops
            final Matcher m = Pattern.compile("\\b([ab])(\\d)\\d\\d").matcher(s);
            if (!m.find())
            {
                return Tier.BAS;
            }
            return m.group(2).equals("3") ? Tier.MOYEN : Tier.HAUT;
        }
        // Iris Xe holds the LOW profile; older HD / UHD Graphics do not hold any shader
        return s.contains("iris") ? Tier.BAS : Tier.AUCUN;
    }

    private static Tier gtx(final int n)
    {
        if (n >= 1000)
        {
            final int generation = n / 100;
            final int model = n % 100;
            if (generation == 16)
            {
                return model >= 60 ? Tier.HAUT : Tier.MOYEN;
            }
            return model >= 70 ? Tier.HAUT : model >= 60 ? Tier.MOYEN : Tier.BAS;
        }
        // GTX 9xx and 7xx
        return n % 100 >= 70 ? Tier.MOYEN : Tier.BAS;
    }

    private static Tier amd(final String s)
    {
        if (s.contains("vega 56") || s.contains("vega 64"))
        {
            return Tier.HAUT;
        }
        final Matcher m = RX.matcher(s);
        if (m.find())
        {
            final int n = Integer.parseInt(m.group(1));
            if (n >= 1000)
            {
                final int series = n / 1000;
                final int level = n % 1000 / 100;
                if (series >= 9 || level >= 6)
                {
                    return Tier.HAUT;
                }
                return level >= 4 ? Tier.MOYEN : Tier.BAS;
            }
            // RX 470 / 480 / 570 / 580 / 590 hold MEDIUM, the smaller ones LOW
            return n % 100 >= 70 ? Tier.MOYEN : Tier.BAS;
        }
        // Integrated Radeon: the 780M and newer are close to a GTX 1650
        if (s.matches(".*\\b(780m|880m|890m|8050s|8060s)\\b.*"))
        {
            return Tier.MOYEN;
        }
        if (s.contains("graphics") || s.contains("vega") || s.matches(".*\\b\\d{3}m\\b.*"))
        {
            return Tier.BAS;
        }
        return Tier.MOYEN;
    }

    /**
     * An options file reduced to what Iris reads from it: comments and blank lines dropped, lines trimmed and sorted
     * (Iris rewrites the file in its own order when a player opens the shader menu).
     */
    public static String normalize(final String options)
    {
        if (options == null)
        {
            return "";
        }
        return Arrays.stream(options.split("\\R"))
          .map(String::trim)
          .filter(l -> !l.isEmpty() && !l.startsWith("#"))
          .sorted()
          .collect(Collectors.joining("\n"));
    }

    /**
     * Whether the settings file may still be replaced: missing, still the one the pack installs, or still the one this
     * mod wrote last time. Anything else is a player's own choice, made in the shader menu, and is never touched.
     */
    public static boolean ours(final String current, final String shipped, final String lastWritten)
    {
        if (current == null)
        {
            return true;
        }
        final String now = normalize(current);
        return now.equals(normalize(shipped)) || (lastWritten != null && now.equals(normalize(lastWritten)));
    }
}
