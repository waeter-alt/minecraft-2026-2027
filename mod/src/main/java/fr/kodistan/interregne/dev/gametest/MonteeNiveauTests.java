package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.MonteeNiveauPayload;
import fr.kodistan.interregne.rpg.RpgCompat;
import fr.kodistan.interregne.rpg.niveau.MonteeNiveauServeur;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.puffish.skillsmod.api.Category;
import net.puffish.skillsmod.api.Experience;
import net.puffish.skillsmod.api.Skill;
import net.puffish.skillsmod.api.SkillsAPI;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Level-up detection on a real server with the real Pufferfish's Skills (docs/rpg-niveau.md): run with
 * {@code ./gradlew runGameTestServer}, whose mods folder holds Puffish and Skill Tree (env/mods.txt, gametest lines).
 * The players are fake ones, so their packets are caught by MonteeNiveauServeur's test hook instead of the network.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class MonteeNiveauTests
{
    private static final ResourceLocation CLASSE = ResourceLocation.fromNamespaceAndPath("skill_tree_rpgs", "class_skills");

    /** Payloads sent to the players of these tests only: everyone else's still go out. */
    private static final Map<UUID, List<CustomPacketPayload>> ENVOIS = new ConcurrentHashMap<>();

    private MonteeNiveauTests()
    {
    }

    /** A fake player followed as if they had just logged in, with the class tree unlocked. */
    private static Optional<Joueur> joueur(final GameTestHelper helper)
    {
        if (!RpgCompat.puffishSkills())
        {
            helper.fail("Pufferfish's Skills absent du dossier run/gametest/mods (lignes gametest de env/mods.txt, puis syncEnv)");
            return Optional.empty();
        }
        final Optional<Category> categorie = SkillsAPI.getCategory(CLASSE);
        if (categorie.isEmpty() || categorie.get().getExperience().isEmpty())
        {
            helper.fail("catégorie " + CLASSE + " introuvable ou sans expérience : Skill Tree RPG pas chargé ?");
            return Optional.empty();
        }
        MonteeNiveauServeur.envoiPourTest = (player, payload) -> {
            final List<CustomPacketPayload> liste = ENVOIS.get(player.getUUID());
            if (liste == null)
            {
                return false;
            }
            liste.add(payload);
            return true;
        };
        final ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "rpg-niveau"));
        ENVOIS.put(player.getUUID(), new CopyOnWriteArrayList<>());
        categorie.get().unlock(player);
        MonteeNiveauServeur.suivre(player);
        ENVOIS.get(player.getUUID()).clear();
        return Optional.of(new Joueur(player, categorie.get(), categorie.get().getExperience().get()));
    }

    private record Joueur(ServerPlayer player, Category categorie, Experience xp)
    {
        /** Exactly enough experience for {@code niveaux} more levels, in one call. */
        void monter(final GameTestHelper helper, final int niveaux)
        {
            final int depart = xp.getLevel(player);
            // Puffish's getRequiredTotal(n) is the experience that completes level n, i.e. reaches level n + 1
            xp.addTotal(player, xp.getRequiredTotal(player, depart + niveaux - 1) - xp.getTotal(player));
            if (xp.getLevel(player) != depart + niveaux)
            {
                helper.fail("préparation : niveau " + xp.getLevel(player) + " au lieu de " + (depart + niveaux));
            }
        }

        List<MonteeNiveauPayload> annonces()
        {
            return ENVOIS.get(player.getUUID()).stream()
              .filter(MonteeNiveauPayload.class::isInstance)
              .map(MonteeNiveauPayload.class::cast)
              .toList();
        }

        void fin()
        {
            ENVOIS.remove(player.getUUID());
            MonteeNiveauServeur.oublier(player.getUUID());
        }
    }

    /** Three levels gained in one tick: one payload, "+3", detected without waiting for the one-second poll. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void troisNiveauxDUnCoupUneSeuleAnnonce(final GameTestHelper helper)
    {
        joueur(helper).ifPresent(j -> {
            final int avant = j.xp().getLevel(j.player());
            j.monter(helper, 3);
            // Fake players are not in the player list, so the 20-tick poll never sees them: only the NewPoint signal can
            helper.runAfterDelay(30, () -> {
                final List<MonteeNiveauPayload> annonces = j.annonces();
                j.fin();
                if (annonces.size() != 1)
                {
                    helper.fail("attendu 1 annonce, reçu " + annonces.size() + " : " + annonces);
                    return;
                }
                final MonteeNiveauPayload annonce = annonces.get(0);
                final List<MonteeNiveauPayload.Montee> attendu = List.of(new MonteeNiveauPayload.Montee(CLASSE, avant, avant + 3));
                if (!annonce.montees().equals(attendu) || annonce.pointsGagnes() != 3)
                {
                    helper.fail("annonce " + annonce + ", attendu " + attendu + " et +3 points");
                    return;
                }
                helper.succeed();
            });
        });
    }

    /** A skill given back refunds its point and fires Puffish's NewPoint, but no level went up: nothing to announce. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void competenceRendueAucuneAnnonce(final GameTestHelper helper)
    {
        joueur(helper).ifPresent(j -> {
            j.monter(helper, 1);
            helper.runAfterDelay(5, () -> {
                final Optional<Skill> competence = j.categorie().streamSkills()
                  .filter(s -> s.getState(j.player()) == Skill.State.AFFORDABLE)
                  .findFirst();
                if (competence.isEmpty())
                {
                    j.fin();
                    helper.fail("aucune compétence achetable avec le point gagné");
                    return;
                }
                competence.get().unlock(j.player());
                if (competence.get().getState(j.player()) != Skill.State.UNLOCKED)
                {
                    j.fin();
                    helper.fail("préparation : la compétence " + competence.get().getId() + " ne s'est pas débloquée");
                    return;
                }
                helper.runAfterDelay(5, () -> {
                    ENVOIS.get(j.player().getUUID()).clear();
                    final int signaux = MonteeNiveauServeur.SIGNAUX.get();
                    competence.get().lock(j.player());
                    helper.runAfterDelay(30, () -> {
                        final List<MonteeNiveauPayload> annonces = j.annonces();
                        j.fin();
                        if (MonteeNiveauServeur.SIGNAUX.get() == signaux)
                        {
                            helper.fail("Puffish n'a pas signalé le point rendu : le test ne prouve rien");
                            return;
                        }
                        if (!annonces.isEmpty())
                        {
                            helper.fail("fausse annonce après une compétence rendue : " + annonces);
                            return;
                        }
                        helper.succeed();
                    });
                });
            });
        });
    }

    /** Puffish's own chat line would double ours: its rule is turned off when the server starts. */
    @GameTest(template = "empty")
    public static void regleAnnoncePuffishCoupee(final GameTestHelper helper)
    {
        if (!RpgCompat.puffishSkills())
        {
            helper.fail("Pufferfish's Skills absent du dossier run/gametest/mods");
            return;
        }
        final Optional<GameRules.Key<GameRules.BooleanValue>> cle = MonteeNiveauServeur.cleRegleAnnonce();
        if (cle.isEmpty())
        {
            helper.fail("règle " + MonteeNiveauServeur.REGLE_ANNONCE_PUFFISH + " introuvable");
            return;
        }
        if (helper.getLevel().getServer().getGameRules().getBoolean(cle.get()))
        {
            helper.fail(MonteeNiveauServeur.REGLE_ANNONCE_PUFFISH + " encore vraie après le démarrage");
            return;
        }
        helper.succeed();
    }
}
