package me.d3fault.tierlist.data;

import java.util.Collection;

/** Implement this to move to SQLite or MySQL. */
public interface Storage {
    Collection<PlayerData> load();

    /** Called off the main thread (and on it during shutdown). */
    void save(Collection<PlayerData> players);
}
