package fr.kodistan.interregne.arena.build;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDimensions;
import fr.kodistan.interregne.rpg.RpgCompat;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.puffish.skillsmod.api.SkillsAPI;
import net.puffish.skillsmod.reward.builtin.AttributeReward;
import net.spell_engine.api.entity.SpellEntity;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.container.SpellContainer;
import net.spell_engine.api.spell.registry.SpellRegistry;
import net.spell_engine.api.spell.summon.SpellSummoned;
import net.spell_engine.entity.SpellCloud;
import net.spell_engine.internals.SpellExecution;
import net.spell_engine.internals.casting.SpellCast;
import net.spell_engine.internals.casting.SpellCaster;
import net.spell_engine.internals.container.SpellContainerSource;
import net.spell_engine.internals.target.SpellTarget;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lends a build to an arena player and takes it back (docs/oneshot/arenes-combat-conception.md, 3). In memory only: a
 * crash leaves nothing on the player, and the arena's exit destroys everything they carry anyway. Each call can be
 * repeated: the exit hook may run twice.
 * <p>
 * The weapon carries the active spells ({@link ArenaBuildItems}); the passives and the modifiers ({@link ArenaBuild#prets})
 * are one server side spell container. What the player's own skill tree gives them is put aside meanwhile, never touched in
 * the saved tree, and given back with the build.
 */
public final class ArenaBuildLoan
{
    /** What a player is lent now. */
    public record Porte(ArenaBuild build, int niveau)
    {
    }

    /** Our key among the player's server side spell containers; every other one comes from the skill tree. */
    public static final String CLE = "interregne:arene_build";

    private static final Map<UUID, Porte> PORTES = new ConcurrentHashMap<>();

    private ArenaBuildLoan()
    {
    }

    /** Takes back the build worn, if any, with all it left behind, and lends this one. */
    public static void apply(final ServerPlayer player, final ArenaBuild build, final int niveau)
    {
        retirer(player);
        final Porte porte = new Porte(build, Math.clamp(niveau, 1, ArenaBuild.NIVEAU_MAX));
        PORTES.put(player.getUUID(), porte);
        placer(player, porte);
        isoler(player, porte);
    }

    /**
     * Takes back everything lent for a build and gives the skill tree back; harmless without one. A copy of the player's
     * own equipment stays, and so do the spells' cooldowns: a change of build must not recharge them.
     */
    public static void clear(final ServerPlayer player)
    {
        if (retirer(player) && arbre())
        {
            Arbre.rendre(player);
        }
    }

    /** At a respawn or a reconnection: the same build, new. Nothing without one. */
    public static void reapply(final ServerPlayer player)
    {
        final Porte porte = worn(player);
        if (porte != null)
        {
            apply(player, porte.build(), porte.niveau());
        }
    }

    @Nullable
    public static Porte worn(final ServerPlayer player)
    {
        return PORTES.get(player.getUUID());
    }

    /**
     * The player got a kill in an arena. The arena cancels the death and heals the victim within the blow, so a bonus
     * that waits for a target without life left never sees one: it is fired from here.
     */
    public static void onKill(final ServerPlayer killer)
    {
        final Porte porte = worn(killer);
        if (porte != null && RpgCompat.spellEngine())
        {
            Sorts.onKill(killer, porte);
        }
    }

    /**
     * Every server tick: the skill tree gives its rewards again at each point spent, level gained or reset, so what came
     * back is taken out again.
     */
    public static void tick(final MinecraftServer server)
    {
        PORTES.forEach((id, porte) -> {
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null)
            {
                isoler(player, porte);
            }
        });
    }

    /** The player is gone: their next body starts with no build. */
    static void forget(final UUID player)
    {
        PORTES.remove(player);
    }

    /** At the server stop: in solo, the next world must not inherit it. */
    static void reset()
    {
        PORTES.clear();
    }

    /** @return whether a build was worn */
    private static boolean retirer(final ServerPlayer player)
    {
        final boolean porte = PORTES.remove(player.getUUID()) != null;
        if (ArenaBuildItems.retirer(player, marque -> !marque.equals(ArenaBuildItems.PERSO)) > 0)
        {
            player.inventoryMenu.broadcastChanges();
        }
        if (porte && RpgCompat.spellEngine())
        {
            Sorts.retirer(player);
        }
        return porte;
    }

    private static void isoler(final ServerPlayer player, final Porte porte)
    {
        if (RpgCompat.spellEngine())
        {
            Sorts.poser(player, porte);
        }
        if (arbre())
        {
            Arbre.ecarter(player);
        }
    }

    private static boolean arbre()
    {
        return RpgCompat.puffishSkills() && ModList.get().isLoaded(Arbre.SKILL_TREE);
    }

    /** Names Spell Engine types: only loaded when the mod is there. */
    private static final class Sorts
    {
        private static List<ArenaBuild> lus = List.of();
        private static Set<Holder<MobEffect>> effets = Set.of();

        /** The passives and modifiers of the build, alone in the table: the skill tree's go. */
        static void poser(final ServerPlayer player, final Porte porte)
        {
            final Map<String, SpellContainer> conteneurs = ((SpellContainerSource.Owner) player).serverSideSpellContainers();
            boolean change = conteneurs.keySet().removeIf(cle -> !cle.equals(CLE));
            if (!conteneurs.containsKey(CLE))
            {
                conteneurs.put(CLE, new SpellContainer(SpellContainer.ContentType.NONE, "", "", 0, porte.build().prets(porte.niveau())));
                change = true;
            }
            if (change)
            {
                SpellContainerSource.setDirtyServerSide(player);
            }
        }

        /** The bonuses go, with the cast in progress, the effects, the summons and the traps of the build. */
        static void retirer(final ServerPlayer player)
        {
            if (((SpellContainerSource.Owner) player).serverSideSpellContainers().remove(CLE) != null)
            {
                SpellContainerSource.setDirtyServerSide(player);
            }
            final SpellCaster.Player lanceur = (SpellCaster.Player) player;
            lanceur.getInteractor().requestClear();
            lanceur.setMeleeSkillAttack(null);
            lanceur.setActiveMeleeSkill(null);
            effets(player).forEach(player::removeEffect);
            for (final ServerLevel level : player.server.getAllLevels())
            {
                if (level == player.level() || ArenaDimensions.isArena(level))
                {
                    final List<Entity> siens = new ArrayList<>();
                    level.getAllEntities().forEach(entity -> {
                        if (invoque(entity, player))
                        {
                            siens.add(entity);
                        }
                    });
                    siens.forEach(Entity::discard);
                }
            }
        }

        /**
         * Something a spell of this player left standing: a summon (wolf, elemental, hydra, emitter, lightwell), a cloud
         * (banner, bear trap, wall, roots, roll trap) or the priest's barrier.
         */
        private static boolean invoque(final Entity entity, final ServerPlayer player)
        {
            if (entity instanceof SpellCloud nuage)
            {
                return nuage.getOwner() == player;
            }
            if (entity instanceof SpellSummoned && entity instanceof OwnableEntity invocation)
            {
                return player.getUUID().equals(invocation.getOwnerUUID());
            }
            if (entity instanceof SpellEntity.Spawned)
            {
                // The barrier says whose it is in its saved data only
                final CompoundTag tag = entity.saveWithoutId(new CompoundTag());
                return tag.contains("OwnerId") && tag.getInt("OwnerId") == player.getId();
            }
            return false;
        }

        /**
         * The effects the spells of the builds can give their own caster, read in the spells themselves. Two kinds stay on
         * the player: the harmful ones (an enemy put them there, a change of build is no cure) and the game's own, which
         * the arena gives too.
         */
        private static Set<Holder<MobEffect>> effets(final ServerPlayer player)
        {
            final List<ArenaBuild> builds = ArenaBuilds.all();
            if (lus != builds)
            {
                final Registry<Spell> registre = SpellRegistry.from(player.level());
                final Set<Holder<MobEffect>> trouves = new LinkedHashSet<>();
                final Set<String> vus = new HashSet<>();
                final Deque<String> aLire = new ArrayDeque<>();
                builds.forEach(build -> aLire.addAll(build.identifiants()));
                while (!aLire.isEmpty())
                {
                    final String id = aLire.pop();
                    final Spell sort = vus.add(id) ? registre.get(ResourceLocation.parse(id)) : null;
                    if (sort == null)
                    {
                        continue;
                    }
                    if (sort.deliver != null && sort.deliver.stash_effect != null)
                    {
                        ajouter(trouves, sort.deliver.stash_effect.id);
                    }
                    impacts(sort.impacts, trouves, aLire);
                    sort.modifiers.forEach(modificateur -> impacts(modificateur.impacts, trouves, aLire));
                }
                effets = trouves;
                lus = builds;
            }
            return effets;
        }

        private static void impacts(final List<Spell.Impact> impacts, final Set<Holder<MobEffect>> trouves, final Deque<String> aLire)
        {
            for (final Spell.Impact impact : impacts)
            {
                if (impact.action == null)
                {
                    continue;
                }
                if (impact.action.status_effect != null)
                {
                    ajouter(trouves, impact.action.status_effect.effect_id);
                }
                if (impact.action.summon != null)
                {
                    impact.action.summon.behaviour.actions.stream().filter(action -> action.spell_cast != null)
                      .forEach(action -> aLire.add(action.spell_cast.spell_id));
                }
            }
        }

        private static void ajouter(final Set<Holder<MobEffect>> trouves, @Nullable final String id)
        {
            if (id != null && !id.isEmpty())
            {
                final ResourceLocation lieu = ResourceLocation.parse(id);
                BuiltInRegistries.MOB_EFFECT.getHolder(lieu)
                  .filter(effet -> effet.value().getCategory() != MobEffectCategory.HARMFUL && !lieu.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE))
                  .ifPresent(trouves::add);
            }
        }

        static void onKill(final ServerPlayer killer, final Porte porte)
        {
            final Registry<Spell> registre = SpellRegistry.from(killer.level());
            for (final String id : porte.build().prets(porte.niveau()))
            {
                registre.getHolder(ResourceLocation.parse(id)).filter(sort -> attendLaMort(sort.value())).ifPresent(sort ->
                  SpellExecution.performSpell(killer.level(), killer, sort, SpellTarget.SearchResult.of(killer), SpellCast.Action.TRIGGER, 1));
            }
        }

        /** A passive fired by a blow that leaves its target without life. */
        private static boolean attendLaMort(final Spell sort)
        {
            return sort.passive != null && sort.passive.triggers.stream().anyMatch(declencheur -> declencheur.target_conditions != null
              && declencheur.target_conditions.stream().anyMatch(condition -> condition.health_percent_below <= 0));
        }
    }

    /**
     * The attributes the skill tree gives. Their ids are drawn at random at each start, so they are told by their
     * namespace; the mod's effects use it too (Killing Spree, Vengeance…), under the name of the effect, and stay. Only
     * loaded when both skill mods are there.
     */
    private static final class Arbre
    {
        static final String SKILL_TREE = "skill_tree_rpgs";
        private static final ResourceLocation SORTS = ResourceLocation.fromNamespaceAndPath(SKILL_TREE, "spell");
        private static final ResourceLocation CONDITIONNELS = ResourceLocation.fromNamespaceAndPath(SKILL_TREE, "conditional_attribute");
        /** Skill Tree RPGs is not in the compile classpath: this one method of it is called by its name. */
        private static final Method LISTE = liste();
        private static List<Holder<Attribute>> attributs = List.of();

        private static Method liste()
        {
            try
            {
                return Class.forName("net.skill_tree_rpgs.attributes.ConditionalAttributeHolder").getMethod("getConditionalModifiers");
            }
            catch (final ReflectiveOperationException e)
            {
                InterregneMod.LOGGER.error("Arène : bonus conditionnels de l'arbre de compétences introuvables, pas mis de côté sous un build", e);
                return null;
            }
        }

        static void ecarter(final ServerPlayer player)
        {
            // The list first: left full, it would put its modifiers back at the next change of weapon
            if (LISTE != null)
            {
                try
                {
                    ((List<?>) LISTE.invoke(player)).clear();
                }
                catch (final ReflectiveOperationException e)
                {
                    throw new IllegalStateException(e);
                }
            }
            if (attributs.isEmpty())
            {
                attributs = BuiltInRegistries.ATTRIBUTE.holders().filter(DefaultAttributes.getSupplier(EntityType.PLAYER)::hasAttribute)
                              .map(holder -> (Holder<Attribute>) holder).toList();
            }
            for (final Holder<Attribute> attribut : attributs)
            {
                final AttributeInstance instance = player.getAttribute(attribut);
                if (instance == null)
                {
                    continue;
                }
                for (final AttributeModifier modificateur : instance.getModifiers())
                {
                    final String source = modificateur.id().getNamespace();
                    if ((source.equals(SkillsAPI.MOD_ID) || source.equals(SKILL_TREE)) && !BuiltInRegistries.MOB_EFFECT.containsKey(modificateur.id()))
                    {
                        instance.removeModifier(modificateur.id());
                    }
                }
            }
        }

        /** Never Skill.unlock nor resetSkills: they write in the saved tree. */
        static void rendre(final ServerPlayer player)
        {
            SkillsAPI.updateRewards(player, SORTS);
            SkillsAPI.updateRewards(player, AttributeReward.class);
            SkillsAPI.updateRewards(player, CONDITIONNELS);
        }
    }

    private static void placer(final ServerPlayer player, final Porte porte)
    {
        final ArenaBuildItems.Tenue tenue = ArenaBuildItems.tenue(porte.build(), porte.niveau());
        porter(player, EquipmentSlot.HEAD, tenue.tete());
        porter(player, EquipmentSlot.CHEST, tenue.torse());
        porter(player, EquipmentSlot.LEGS, tenue.jambes());
        porter(player, EquipmentSlot.FEET, tenue.pieds());
        porter(player, EquipmentSlot.OFFHAND, tenue.gauche());
        ranger(player.getInventory(), 0, tenue.main());
        // The arrows in the bag: the hotbar keeps its places for the arena's equipment and what is picked up
        ranger(player.getInventory(), Inventory.getSelectionSize(), tenue.fleches());
        player.inventoryMenu.broadcastChanges();
    }

    private static void porter(final ServerPlayer player, final EquipmentSlot slot, final ItemStack stack)
    {
        if (stack.isEmpty())
        {
            return;
        }
        final ItemStack pris = player.getItemBySlot(slot);
        player.setItemSlot(slot, stack);
        rendre(player.getInventory(), pris);
    }

    private static void ranger(final Inventory inventory, final int index, final ItemStack stack)
    {
        if (stack.isEmpty())
        {
            return;
        }
        final ItemStack pris = inventory.getItem(index);
        inventory.setItem(index, stack);
        rendre(inventory, pris);
    }

    /** What held the place (equipment of the arena, something picked up) goes to the bag: the build is always worn. */
    private static void rendre(final Inventory inventory, final ItemStack pris)
    {
        if (!pris.isEmpty())
        {
            inventory.placeItemBackInInventory(pris);
        }
    }
}
