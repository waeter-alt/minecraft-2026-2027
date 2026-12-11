package fr.kodistan.interregne.region;

/**
 * Where cashed crates go: a colony's warehouse racks in play ({@link CrateStores#sink}), a fake set of racks in the
 * GameTests. Cashing stores first and counts what was really taken, so {@link #room} is only an estimate.
 */
public interface CrateSink
{
    enum Reach
    {
        /**
         * No warehouse at all.
         */
        NONE,
        /**
         * A warehouse is built, but its chunk is not loaded: the server cannot reach its racks.
         */
        UNLOADED,
        READY
    }

    Reach reach();

    /**
     * Crates of this type the racks could still take, under the warehouse's own rule (only racks with a free slot).
     */
    int room(Crate crate);

    /**
     * Store up to {@code count} crates.
     *
     * @return how many were stored.
     */
    int store(Crate crate, int count);
}
