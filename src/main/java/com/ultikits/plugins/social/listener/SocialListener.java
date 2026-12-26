package com.ultikits.plugins.social.listener;

import com.ultikits.plugins.social.service.FriendService;
import com.ultikits.plugins.social.config.ConfigTextDefaults;
import com.ultikits.plugins.social.util.Presence;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.EventListener;
import com.ultikits.ultitools.services.NotificationService;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/**
 * Listener for social events.
 * Handles friend notifications on join, quit and world change.
 *
 * @author wisdomme
 * @version 2.0.0
 */
@EventListener
public class SocialListener implements Listener {
    
    @Autowired
    private FriendService friendService;
    
    @Autowired(required = false)
    private NotificationService notificationService;
    
    @Autowired
    private Messages messages;
    
    // Only accessed on the server thread. Quit drops the arriving player's entry; unload drops all.
    private final Map<UUID, Long> worldArrivalNotifications = new HashMap<>();
    private LongSupplier nanoTime = System::nanoTime;

    /**
     * Explicit permission denial suppresses both receiving and announcing world arrivals. Unset
     * permissions allow this opt-in feature without requiring global Bukkit permission registration.
     */
    private static boolean allowsWorldNotifications(Player player) {
        return !player.isPermissionSet("ultisocial.notify.world")
                || player.hasPermission("ultisocial.notify.world");
    }

    /**
     * Observe a completed world switch, never a login or a cancellable teleport intent. Notify only
     * visible, unblocked friends already in the destination world. One monotonic cooldown covers all
     * destinations for the arriving player; suppressed events do not extend it. No file is written.
     */
    @EventHandler
    public void onPlayerChangedWorld(PlayerChangedWorldEvent event) {
        if (!friendService.getConfig().isNotifyFriendWorldChange()) {
            return;
        }
        Player player = event.getPlayer();
        if (!allowsWorldNotifications(player)) {
            return;
        }
        UUID playerId = player.getUniqueId();
        long now = nanoTime.getAsLong();
        long cooldown = TimeUnit.SECONDS.toNanos(friendService.getConfig().getFriendWorldChangeCooldown());
        Long last = worldArrivalNotifications.get(playerId);
        if (last != null && now - last < cooldown) {
            return;
        }
        boolean notified = false;
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getUniqueId().equals(playerId)
                    || !online.getWorld().equals(player.getWorld())
                    || !allowsWorldNotifications(online)
                    || !Presence.isOnlineFor(online, player)
                    || !friendService.areFriends(online.getUniqueId(), playerId)
                    || friendService.isBlocked(online.getUniqueId(), playerId)) {
                continue;
            }
            notifyPlayer(online, Text.of(messages.key("social.friend.world.changed"),
                Arg.string("player", player.getName()), Arg.string("world", player.getWorld().getName())));
            notified = true;
        }
        if (notified) {
            worldArrivalNotifications.put(playerId, now);
        }
    }

    private void notifyPlayer(Player player, Text message) {
        if (notificationService != null) {
            notificationService.sendMessageNotification(player, message);
        } else {
            messages.send(player, message);
        }
    }

    /** The player may have changed their name since they last joined. */
    @EventHandler
    public void updateNamesOnJoin(PlayerJoinEvent event) {
        friendService.updateStoredNames(event.getPlayer());
    }

    /**
     * Runs last: plugins that hide a joining player do so in their own join listener. One that hides them
     * only after the event is too late for this notice.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!friendService.getConfig().isNotifyFriendOnline()) {
            return;
        }
        
        // Notify friends that player is online
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.equals(player)) continue;
            
            if (Presence.isOnlineFor(online, player)
                    && friendService.areFriends(online.getUniqueId(), player.getUniqueId())
                    && !friendService.isBlocked(online.getUniqueId(), player.getUniqueId())) {
                notifyPlayer(online, ConfigTextDefaults.FRIEND_ONLINE_MESSAGE.player(messages,
                    friendService.getConfig().getFriendOnlineMessage(), player.getName()));
            }
        }
    }
    
    /** Clear cache and session-only arrival throttle, even when offline notifications are disabled. */
    @EventHandler
    public void clearCacheOnQuit(PlayerQuitEvent event) {
        worldArrivalNotifications.remove(event.getPlayer().getUniqueId());
        friendService.clearCache(event.getPlayer().getUniqueId());
    }

    /** Runs first: some plugins show a hidden player again in their own quit listener. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (!friendService.getConfig().isNotifyFriendOffline()) {
            return;
        }
        
        // Notify friends that player is offline
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.equals(player)) continue;
            
            if (Presence.isOnlineFor(online, player)
                    && friendService.areFriends(online.getUniqueId(), player.getUniqueId())
                    && !friendService.isBlocked(online.getUniqueId(), player.getUniqueId())) {
                notifyPlayer(online, ConfigTextDefaults.FRIEND_OFFLINE_MESSAGE.player(messages,
                    friendService.getConfig().getFriendOfflineMessage(), player.getName()));
            }
        }
    }
}
