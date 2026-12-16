
package com.bloodmoon.police;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class SessionManager {

    private final Set<UUID> authenticatedPlayers =
            ConcurrentHashMap.newKeySet();

    public boolean isAuthenticated(UUID uuid) {
        return authenticatedPlayers.contains(uuid);
    }

    public void authenticate(UUID uuid) {
        authenticatedPlayers.add(uuid);
    }

    public void logout(UUID uuid) {
        authenticatedPlayers.remove(uuid);
    }

    public void clearAll() {
        authenticatedPlayers.clear();
    }
}
