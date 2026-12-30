package fr.kodistan.interregne.client.touches;

import com.mojang.blaze3d.platform.InputConstants;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.mixin.client.KeyMappingAccessor;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Applies {@link ReglesTouches} to the running client, whatever its {@code options.txt} holds. The rules become the
 * defaults, so "reset" in the controls screen gives them back; the player's current key is changed once only, and only if
 * it still is the mod's own default. {@code config/interregne-touches.txt} remembers which mappings have been through it.
 */
public final class Touches
{
    private static final String FAITES = "config/interregne-touches.txt";

    private Touches()
    {
    }

    public static void appliquer(final Minecraft minecraft)
    {
        // Read before the defaults are replaced
        final String releve = System.getProperty("interregne.touches.releve");
        if (releve != null)
        {
            relever(minecraft, Path.of(releve));
        }
        for (final KeyMapping mapping : minecraft.options.keyMappings)
        {
            if (mapping.getName().startsWith(ReglesTouches.RETIREES))
            {
                mapping.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.UNKNOWN);
            }
        }
        minecraft.options.keyMappings = java.util.Arrays.stream(minecraft.options.keyMappings)
          .filter(m -> !m.getName().startsWith(ReglesTouches.RETIREES)).toArray(KeyMapping[]::new);
        final Path fichier = minecraft.gameDirectory.toPath().resolve(FAITES);
        final Set<String> faites = lire(fichier);
        boolean changees = false;
        boolean nouvelles = false;
        for (final KeyMapping mapping : minecraft.options.keyMappings)
        {
            final ReglesTouches.Situation situation = ReglesTouches.SITUATIONS.get(mapping.getName());
            if (situation != null)
            {
                mapping.setKeyConflictContext(new Contexte(mapping.getKeyConflictContext(), situation));
            }
            final boolean sans = ReglesTouches.SANS_TOUCHE.contains(mapping.getName());
            final String deplacee = ReglesTouches.DEPLACEES.get(mapping.getName());
            if (!sans && deplacee == null)
            {
                continue;
            }
            final InputConstants.Key voulue = sans ? InputConstants.UNKNOWN : InputConstants.getKey(deplacee);
            final boolean intacte = mapping.getKey().equals(mapping.getDefaultKey()) && mapping.getKeyModifier() == mapping.getDefaultKeyModifier();
            ((KeyMappingAccessor) mapping).interregne$setDefaultKey(voulue);
            if (faites.add(mapping.getName()))
            {
                nouvelles = true;
                if (intacte && !mapping.getKey().equals(voulue))
                {
                    mapping.setKeyModifierAndCode(KeyModifier.NONE, voulue);
                    changees = true;
                    InterregneMod.LOGGER.info("[Touches] {} → {}", mapping.getName(), voulue.getName());
                }
            }
        }
        changees |= parLettre(minecraft, faites);
        nouvelles |= changees;
        KeyMapping.resetMapping();
        if (changees)
        {
            minecraft.options.save();
        }
        if (nouvelles)
        {
            ecrire(fichier, faites);
        }
        ReglesTouches.problemes(java.util.Arrays.stream(minecraft.options.keyMappings).map(Touches::touche).toList())
          .forEach(p -> InterregneMod.LOGGER.warn("[Touches] {}", p));
        if (releve != null)
        {
            minecraft.stop();
        }
    }

    /**
     * Puts the actions named by their letter on the key printing it on this keyboard ({@link ReglesTouches#PAR_LETTRE}),
     * once per layout, and only if the player has not chosen a key of their own. Whatever sat on that key at its default
     * and may not share it is left without a key.
     *
     * @return whether a key changed
     */
    private static boolean parLettre(final Minecraft minecraft, final Set<String> faites)
    {
        boolean changees = false;
        for (final KeyMapping mapping : minecraft.options.keyMappings)
        {
            final Character lettre = ReglesTouches.PAR_LETTRE.get(mapping.getName());
            if (lettre == null)
            {
                continue;
            }
            final String nom = ReglesTouches.toucheDeLettre(lettre, Touches::imprime);
            final InputConstants.Key voulue = InputConstants.getKey(nom);
            final InputConstants.Key avant = mapping.getDefaultKey();
            if (voulue.equals(avant))
            {
                continue;
            }
            final boolean intacte = mapping.getKey().equals(avant) && mapping.getKeyModifier() == mapping.getDefaultKeyModifier();
            ((KeyMappingAccessor) mapping).interregne$setDefaultKey(voulue);
            if (!faites.add("lettre " + mapping.getName() + " " + nom) || !intacte)
            {
                continue;
            }
            mapping.setKeyModifierAndCode(KeyModifier.NONE, voulue);
            changees = true;
            InterregneMod.LOGGER.info("[Touches] {} → {} (la lettre {} de ce clavier)", mapping.getName(), nom, lettre);
            for (final KeyMapping autre : minecraft.options.keyMappings)
            {
                if (autre != mapping && autre.getKey().equals(voulue) && autre.getKey().equals(autre.getDefaultKey())
                      && !ReglesTouches.partagent(autre.getName(), mapping.getName()))
                {
                    ((KeyMappingAccessor) autre).interregne$setDefaultKey(InputConstants.UNKNOWN);
                    autre.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.UNKNOWN);
                    InterregneMod.LOGGER.info("[Touches] {} déliée : {} prend sa touche", autre.getName(), mapping.getName());
                }
            }
        }
        return changees;
    }

    /** What a key prints on this keyboard, as the controls screen shows it; null when GLFW cannot tell. */
    private static String imprime(final String nom)
    {
        final InputConstants.Key key = InputConstants.getKey(nom);
        return org.lwjgl.glfw.GLFW.glfwGetKeyName(key.getValue(), 0);
    }

    private static ReglesTouches.Touche touche(final KeyMapping mapping)
    {
        return new ReglesTouches.Touche(mapping.getName(), mapping.getKey().getName(), mapping.getKeyModifier().name());
    }

    /** Writes {@code mod/env/touches.tsv}: the mod jars loaded and every mapping with the default its mod gave it. */
    private static void relever(final Minecraft minecraft, final Path sortie)
    {
        final List<String> lignes = new ArrayList<>();
        lignes.add("# Relevé des touches du pack : ./gradlew runClient -PreleveTouches (voir CLAUDE.md), ne pas éditer à la main");
        ModList.get().getModFiles().stream().map(f -> f.getFile().getFileName()).filter(n -> n.endsWith(".jar")).sorted()
          .forEach(n -> lignes.add("# mod " + n));
        java.util.Arrays.stream(minecraft.options.keyMappings)
          .map(m -> m.getName() + "\t" + m.getDefaultKey().getName() + "\t" + m.getDefaultKeyModifier().name())
          .sorted().forEach(lignes::add);
        try
        {
            Files.write(sortie, lignes, StandardCharsets.UTF_8);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("[Touches] relevé impossible", e);
        }
    }

    private static Set<String> lire(final Path fichier)
    {
        try
        {
            return Files.exists(fichier) ? new LinkedHashSet<>(Files.readAllLines(fichier, StandardCharsets.UTF_8)) : new LinkedHashSet<>();
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("[Touches] {} illisible", fichier, e);
            return new LinkedHashSet<>();
        }
    }

    private static void ecrire(final Path fichier, final Set<String> faites)
    {
        try
        {
            Files.createDirectories(fichier.getParent());
            Files.write(fichier, faites, StandardCharsets.UTF_8);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("[Touches] {} non écrit", fichier, e);
        }
    }

    static boolean dans(final ReglesTouches.Situation situation)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final Entity monture = minecraft.player == null ? null : minecraft.player.getVehicle();
        final boolean selle = monture instanceof AbstractHorse;
        final boolean navire = monture != null && "smallships".equals(BuiltInRegistries.ENTITY_TYPE.getKey(monture.getType()).getNamespace());
        return switch (situation)
        {
            // Inside a screen the key keeps its usual meaning (the backpack opens from the inventory, mounted or not)
            case A_PIED -> !selle || minecraft.screen != null;
            case EN_SELLE -> selle && minecraft.screen == null;
            case EN_NAVIRE -> navire;
            case HORS_NAVIRE -> !navire;
        };
    }

    record Contexte(IKeyConflictContext base, ReglesTouches.Situation situation) implements IKeyConflictContext
    {
        @Override
        public boolean isActive()
        {
            return base.isActive() && dans(situation);
        }

        @Override
        public boolean conflicts(final IKeyConflictContext autre)
        {
            if (autre instanceof Contexte contexte && exclusives(situation, contexte.situation))
            {
                return false;
            }
            return autre == this || base.conflicts(autre instanceof Contexte contexte ? contexte.base : autre);
        }

        private static boolean exclusives(final ReglesTouches.Situation a, final ReglesTouches.Situation b)
        {
            return a == ReglesTouches.Situation.A_PIED && b == ReglesTouches.Situation.EN_SELLE
              || a == ReglesTouches.Situation.EN_SELLE && b == ReglesTouches.Situation.A_PIED
              || a == ReglesTouches.Situation.EN_NAVIRE && b == ReglesTouches.Situation.HORS_NAVIRE
              || a == ReglesTouches.Situation.HORS_NAVIRE && b == ReglesTouches.Situation.EN_NAVIRE;
        }
    }
}
