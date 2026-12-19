// [claude-build] Essais dans le jeu (./gradlew runGameTestServer) des monstres du Donjon Suspendu : la sentinelle de racines et l'archer
// d'ecorce se battent comme le zombie et le squelette, mais restent eux-memes (jamais bebe, ni brulure au soleil, l'archer garde son arc).
package fr.atelier.grappin;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Grappin.MODID)
@PrefixGameTestTemplate(false)
public final class MonstresGameTests {
    private MonstresGameTests() {
    }

    /** Comme /summon : le monstre passe par finalizeSpawn (c'est la que le zombie tire au sort bebe, jockey et renforts). */
    private static <T extends Mob> T invoque(GameTestHelper aide, net.minecraft.world.entity.EntityType<T> type) {
        T m = aide.spawnWithNoFreeWill(type, 1, 2, 1);
        ServerLevel niveau = aide.getLevel();
        m.finalizeSpawn(niveau, niveau.getCurrentDifficultyAt(m.blockPosition()), MobSpawnType.COMMAND, null);
        return m;
    }

    /** Luca, 12/12 : quand le Leviathan expose sa perle (son point faible), elle s'illumine (contour lumineux dore, vu a travers les murs). */
    @GameTest(template = "vide")
    public static void perleDuLeviathanIlluminee(GameTestHelper aide) {
        Leviathan l = aide.spawnWithNoFreeWill(Grappin.LEVIATHAN.get(), 1, 2, 1);
        aide.assertTrue(!l.isCurrentlyGlowing(), "le Leviathan brille alors que sa perle est fermee");
        l.ouvrirPerle();
        aide.assertTrue(l.isCurrentlyGlowing(), "la perle ouverte ne brille pas");
        aide.assertTrue(l.getTeamColor() == Leviathan.COULEUR_PERLE, "la perle ne brille pas en dore");
        l.fermerPerle();
        aide.assertTrue(!l.isCurrentlyGlowing(), "la perle refermee brille encore");
        l.discard();
        aide.succeed();
    }

    @GameTest(template = "vide")
    public static void sentinellePasBebe(GameTestHelper aide) {
        for (int i = 0; i < 40; i++) {
            SentinelleRacines s = invoque(aide, Grappin.SENTINELLE.get());
            aide.assertTrue(!s.isBaby(), "une sentinelle est nee bebe");
            aide.assertTrue(s.getVehicle() == null, "une sentinelle monte un poulet");
            s.setBaby(true);
            aide.assertTrue(!s.isBaby(), "une sentinelle est devenue bebe");
            s.discard();
        }
        aide.succeed();
    }

    @GameTest(template = "vide")
    public static void pasDeBrulure(GameTestHelper aide) {
        aide.getLevel().setDayTime(6000);
        SentinelleRacines s = invoque(aide, Grappin.SENTINELLE.get());
        ArcherEcorce a = invoque(aide, Grappin.ARCHER.get());
        s.setItemSlot(EquipmentSlot.HEAD, net.minecraft.world.item.ItemStack.EMPTY);
        a.setItemSlot(EquipmentSlot.HEAD, net.minecraft.world.item.ItemStack.EMPTY);
        aide.runAfterDelay(80, () -> {
            aide.assertTrue(s.getRemainingFireTicks() <= 0 && !s.isOnFire(), "la sentinelle brule au soleil");
            aide.assertTrue(a.getRemainingFireTicks() <= 0 && !a.isOnFire(), "l'archer brule au soleil");
            aide.assertTrue(s.isAlive() && a.isAlive(), "un monstre est mort au soleil");
            aide.succeed();
        });
    }

    /** Le donjon invoque avec des donnees ({Tags:[...]}) : /summon saute alors finalizeSpawn, et l'archer doit quand meme avoir son arc. */
    @GameTest(template = "vide")
    public static void archerArcSansFinalize(GameTestHelper aide) {
        ArcherEcorce a = aide.spawnWithNoFreeWill(Grappin.ARCHER.get(), 1, 2, 1);
        aide.assertTrue(a.getMainHandItem().is(Items.BOW), "l'archer invoque avec des donnees n'a pas d'arc");
        aide.assertTrue(a.chanceArcTombe() == 0.0F, "l'arc de l'archer invoque avec des donnees peut tomber");
        aide.succeed();
    }

    /** Morts-vivants comme le zombie et le squelette : pas de noyade, Chatiment, soin et degats instantanes inverses, poison sans effet. */
    @GameTest(template = "vide")
    public static void mortsVivants(GameTestHelper aide) {
        aide.assertTrue(Grappin.SENTINELLE.get().is(net.minecraft.tags.EntityTypeTags.ZOMBIES), "la sentinelle n'est pas un zombie");
        aide.assertTrue(Grappin.ARCHER.get().is(net.minecraft.tags.EntityTypeTags.SKELETONS), "l'archer n'est pas un squelette");
        aide.assertTrue(Grappin.SENTINELLE.get().is(net.minecraft.tags.EntityTypeTags.UNDEAD), "la sentinelle n'est pas morte-vivante");
        aide.assertTrue(Grappin.ARCHER.get().is(net.minecraft.tags.EntityTypeTags.UNDEAD), "l'archer n'est pas mort-vivant");
        aide.succeed();
    }

    @GameTest(template = "vide")
    public static void archerTientArc(GameTestHelper aide) {
        ArcherEcorce a = invoque(aide, Grappin.ARCHER.get());
        aide.assertTrue(a.getMainHandItem().is(Items.BOW), "l'archer n'a pas d'arc en main : il ne tirerait pas");
        aide.assertTrue(a.chanceArcTombe() == 0.0F, "l'arc de l'archer peut tomber");
        aide.succeed();
    }

    /** Les monstres du Donjon Suspendu ont leurs propres bruitages (plus de zombie ni de squelette), et chaque son a ses fichiers dans le jar. */
    @GameTest(template = "vide")
    public static void bruitagesRacines(GameTestHelper aide) {
        SentinelleRacines s = aide.spawnWithNoFreeWill(Grappin.SENTINELLE.get(), 1, 2, 1);
        ArcherEcorce a = aide.spawnWithNoFreeWill(Grappin.ARCHER.get(), 1, 2, 1);
        java.util.List<net.minecraft.sounds.SoundEvent> sons = java.util.List.of(s.getAmbientSound(), s.getHurtSound(aide.getLevel().damageSources().generic()),
                s.getDeathSound(), s.getStepSound(), a.getAmbientSound(), a.getHurtSound(aide.getLevel().damageSources().generic()), a.getDeathSound(),
                a.getStepSound());
        for (net.minecraft.sounds.SoundEvent son : sons) {
            aide.assertTrue(son.getLocation().getNamespace().equals(Grappin.MODID), "un monstre du Donjon Suspendu fait encore un bruit vanilla : " + son.getLocation());
        }
        try (java.io.InputStream json = Grappin.class.getResourceAsStream("/assets/donjon/sounds.json")) {
            aide.assertTrue(json != null, "sounds.json manque dans le jar");
            com.google.gson.JsonObject d = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(json, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            for (net.minecraft.sounds.SoundEvent son : sons) {
                com.google.gson.JsonObject e = d.getAsJsonObject(son.getLocation().getPath());
                aide.assertTrue(e != null, "sounds.json ne declare pas " + son.getLocation());
                for (com.google.gson.JsonElement f : e.getAsJsonArray("sounds")) {
                    String chemin = "/assets/donjon/sounds/" + f.getAsString().substring("donjon:".length()) + ".ogg";
                    aide.assertTrue(Grappin.class.getResource(chemin) != null, "fichier son manquant dans le jar : " + chemin);
                }
            }
        } catch (java.io.IOException e) {
            aide.fail("sounds.json illisible : " + e);
        }
        aide.succeed();
    }

    /** Le baigneur noye du Hall de la Station : un zombie qui reste lui-meme (jamais bebe, ni brulure, ni noye), et son agrippement ralentit. */
    @GameTest(template = "vide")
    public static void baigneurResteLuiMeme(GameTestHelper aide) {
        aide.getLevel().setDayTime(6000);
        aide.assertTrue(Grappin.BAIGNEUR.get().is(net.minecraft.tags.EntityTypeTags.ZOMBIES), "le baigneur n'est pas un zombie");
        for (int i = 0; i < 40; i++) {
            BaigneurNoye b = invoque(aide, Grappin.BAIGNEUR.get());
            aide.assertTrue(!b.isBaby() && b.getVehicle() == null, "un baigneur est ne bebe ou monte un poulet");
            aide.assertTrue(b.getMainHandItem().isEmpty(), "un baigneur tient un objet");
            if (i > 0) {
                b.discard();
            }
        }
        aide.runAfterDelay(80, () -> {
            for (BaigneurNoye b : aide.getLevel().getEntitiesOfClass(BaigneurNoye.class, new net.minecraft.world.phys.AABB(aide.absolutePos(net.minecraft.core.BlockPos.ZERO)).inflate(8))) {
                aide.assertTrue(!b.isOnFire() && b.isAlive(), "le baigneur brule au soleil");
                aide.assertTrue(b.getMaxHealth() == (float) BaigneurNoyeLogique.VIE, "le baigneur n'a pas sa vie");
            }
            aide.succeed();
        });
    }

    @GameTest(template = "vide")
    public static void baigneurRalentit(GameTestHelper aide) {
        BaigneurNoye b = invoque(aide, Grappin.BAIGNEUR.get());
        net.minecraft.world.entity.animal.Pig cible = aide.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, 1, 2, 2);
        b.doHurtTarget(cible);
        aide.assertTrue(cible.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "le coup du baigneur ne ralentit pas");
        aide.succeed();
    }

    /** L'anguille des conduites (secteur A) : un monstre d'eau qui ne quitte pas l'eau, et qui mord. */
    @GameTest(template = "vide", timeoutTicks = 200)
    public static void anguilleResteDansLEau(GameTestHelper aide) {
        for (net.minecraft.core.BlockPos p : net.minecraft.core.BlockPos.betweenClosed(0, 1, 0, 4, 3, 4)) {
            aide.setBlock(p, net.minecraft.world.level.block.Blocks.WATER);
        }
        Anguille a = aide.spawn(Grappin.ANGUILLE.get(), 2, 2, 2);
        aide.runAfterDelay(100, () -> {
            aide.assertTrue(a.isAlive() && a.isInWater(), "l'anguille est sortie de l'eau");
            aide.assertTrue(a.getMaxHealth() == (float) AnguilleLogique.VIE, "l'anguille n'a pas sa vie");
            aide.succeed();
        });
    }

    @GameTest(template = "vide")
    public static void anguilleMord(GameTestHelper aide) {
        Anguille a = invoque(aide, Grappin.ANGUILLE.get());
        net.minecraft.world.entity.animal.Pig cible = aide.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, 1, 2, 2);
        float avant = cible.getHealth();
        a.doHurtTarget(cible);
        aide.assertTrue(cible.getHealth() < avant, "la morsure de l'anguille ne fait rien");
        aide.assertTrue(a.enRepli(), "l'anguille ne se replie pas apres avoir mordu");
        aide.succeed();
    }

    /** Le crabe de rouille (halle haute du secteur B) : dur de face, fragile de dos. */
    @GameTest(template = "vide")
    public static void crabeDurDeFace(GameTestHelper aide) {
        CrabeRouille c = invoque(aide, Grappin.CRABE.get());
        c.setYRot(0);
        c.yBodyRot = 0;
        net.minecraft.world.phys.Vec3 devant = c.position().add(0, 0, 3);       // yRot 0 : le crabe regarde vers +z
        net.minecraft.world.phys.Vec3 derriere = c.position().add(0, 0, -3);
        aide.assertTrue(c.facteurDegats(devant) < 1.0 && c.facteurDegats(derriere) > 1.0, "le crabe n'est pas dur de face et fragile de dos");
        aide.assertTrue(c.getMaxHealth() == (float) CrabeRouilleLogique.VIE, "le crabe n'a pas sa vie");
        aide.assertTrue(c.getMainHandItem().isEmpty(), "le crabe tient un objet");
        aide.succeed();
    }
}
