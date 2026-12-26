package com.ultikits.plugins.social.util;

import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** The one rule for who counts as online: a player hidden from the viewer is offline for that viewer. */
public final class Presence {
    private Presence() {
    }

    /** @param target the online player, or {@code null} if there is none */
    public static boolean isOnlineFor(Player viewer, Player target) {
        return target != null && viewer.canSee(target);
    }

    /** The online player with this UUID, or {@code null} if they are offline for the viewer. */
    public static Player find(Player viewer, UUID targetUuid) {
        Player target = Bukkit.getPlayer(targetUuid);
        return isOnlineFor(viewer, target) ? target : null;
    }
}
