package com.ultikits.plugins.social.service;

import com.ultikits.plugins.social.config.SocialConfig;
import com.ultikits.plugins.social.entity.BlacklistData;
import com.ultikits.plugins.social.entity.FriendRequest;
import com.ultikits.plugins.social.entity.FriendshipData;
import com.ultikits.plugins.social.util.ConsoleText;
import com.ultikits.plugins.social.util.Presence;
import com.ultikits.plugins.social.config.ConfigTextDefaults;
import com.ultikits.ultitools.abstracts.UltiToolsPlugin;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.PostConstruct;
import com.ultikits.ultitools.annotations.Scheduled;
import com.ultikits.ultitools.annotations.Service;
import com.ultikits.ultitools.exceptions.DataAccessException;
import com.ultikits.ultitools.interfaces.DataOperator;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.services.TeleportService;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.time.Clock;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.RejectedExecutionException;
import java.util.stream.Collectors;

/**
 * Service for friend system operations.
 *
 * @author wisdomme
 * @version 1.0.0
 */
@Service
public class FriendService {
    
    @Autowired
    private UltiToolsPlugin plugin;

    @Autowired
    private SocialConfig config;

    @Autowired
    private Clock clock;

    private DataOperator<FriendshipData> dataOperator;
    private DataOperator<BlacklistData> blacklistDataOperator;
    
    // Pending friend requests - Map<ReceiverUUID, List<FriendRequest>>
    private final Map<UUID, List<FriendRequest>> pendingRequests = new ConcurrentHashMap<>();
    
    // Cache for friends - Map<PlayerUUID, List<FriendshipData>>
    private final Map<UUID, List<FriendshipData>> friendCache = new ConcurrentHashMap<>();
    
    // Cache for blacklist - Map<PlayerUUID, List<BlacklistData>>
    private final Map<UUID, List<BlacklistData>> blacklistCache = new ConcurrentHashMap<>();
    
    // Cache for completion only: who has blocked a player - Map<PlayerUUID, Set<BlockerUUID>>
    private final Map<UUID, Set<String>> blockerCache = new ConcurrentHashMap<>();

    // Teleport cooldowns - Map<PlayerUUID, LastTeleportTime>
    private final Map<UUID, Long> tpCooldowns = new ConcurrentHashMap<>();
    
    @Autowired
    private Messages messages;

    @Autowired
    private Scheduler scheduler;

    /**
     * Initialize the service.
     */
    @PostConstruct
    public void init() {
        this.dataOperator = plugin.getDataOperator(FriendshipData.class);
        this.blacklistDataOperator = plugin.getDataOperator(BlacklistData.class);
    }

    /**
     * Scheduled cleanup task for expired friend requests.
     */
    @Scheduled(period = 1200, async = true)  // Every minute (60 seconds * 20 ticks)
    public void cleanupExpiredRequests() {
        long now = clock.millis();
        for (List<FriendRequest> requests : pendingRequests.values()) {
            requests.removeIf(req -> req.isExpired(config.getRequestTimeout(), now));
        }
    }
    
    /**
     * Send a friend request.
     */
    public boolean sendRequest(Player sender, Player receiver) {
        UUID senderUuid = sender.getUniqueId();
        UUID receiverUuid = receiver.getUniqueId();
        
        // A reciprocal request can create a friendship, so cached lists are insufficient.
        boolean reciprocal = pendingRequests.getOrDefault(senderUuid, List.of()).stream()
            .anyMatch(req -> req.getSender().equals(receiverUuid));
        if (reciprocal ? isRequestBlocked(senderUuid, receiverUuid) : isBlocked(senderUuid, receiverUuid)) {
            messages.send(sender, ConfigTextDefaults.BLOCKED_MESSAGE.player(
                messages, config.getBlockedMessage(), receiver.getName()));
            return false;
        }
        
        // Check if already friends
        if (areFriends(senderUuid, receiverUuid)) {
            messages.send(sender, ConfigTextDefaults.ALREADY_FRIENDS_MESSAGE.player(
                messages, config.getAlreadyFriendsMessage(), receiver.getName()));
            return false;
        }
        
        // Check max friends limit
        if (getFriendCount(senderUuid) >= config.getMaxFriends()) {
            messages.send(sender, ConfigTextDefaults.MAX_FRIENDS_MESSAGE.text(messages, config.getMaxFriendsMessage()));
            return false;
        }
        
        long now = clock.millis();
        int timeout = config.getRequestTimeout();
        // Remove only this pair's stale requests so deny still sees unrelated entries.
        List<FriendRequest> requests = pendingRequests.computeIfAbsent(receiverUuid,
                ignored -> new CopyOnWriteArrayList<>());
        requests.removeIf(req -> req.getSender().equals(senderUuid) && req.isExpired(timeout, now));
        for (FriendRequest req : requests) {
            if (req.getSender().equals(senderUuid)) {
                messages.send(sender, messages.key("social.already.sent.request"), Arg.string("player", receiver.getName()));
                return false;
            }
        }
        
        // Check if receiver has sent request to sender (auto-accept)
        List<FriendRequest> senderRequests = pendingRequests.get(senderUuid);
        if (senderRequests != null) {
            senderRequests.removeIf(req -> req.getSender().equals(receiverUuid) && req.isExpired(timeout, now));
            for (FriendRequest req : senderRequests) {
                if (req.getSender().equals(receiverUuid)) {
                    return acceptValidRequest(sender, receiver.getName(), senderRequests, req, now);
                }
            }
        }
        
        // Add request
        requests.add(FriendRequest.create(senderUuid, sender.getName(), receiverUuid, now));
        
        messages.send(sender, ConfigTextDefaults.REQUEST_SENT_MESSAGE.player(
            messages, config.getRequestSentMessage(), receiver.getName()));
        
        messages.send(receiver, ConfigTextDefaults.REQUEST_RECEIVED_MESSAGE.player(
            messages, config.getRequestReceivedMessage(), sender.getName()));
        
        return true;
    }
    
    /**
     * Accept a friend request.
     */
    public boolean acceptRequest(Player receiver, String senderName) {
        UUID receiverUuid = receiver.getUniqueId();
        List<FriendRequest> requests = pendingRequests.get(receiverUuid);
        
        if (requests == null || requests.isEmpty()) {
            messages.send(receiver, messages.key("social.no.pending.request"), Arg.string("player", senderName));
            return false;
        }
        
        FriendRequest request = null;
        for (FriendRequest req : requests) {
            if (req.getSenderName().equalsIgnoreCase(senderName)) {
                request = req;
                break;
            }
        }
        
        long now = clock.millis();
        if (request == null || request.isExpired(config.getRequestTimeout(), now)) {
            messages.send(receiver, messages.key("social.request.expired"));
            return false;
        }
        if (isRequestBlocked(receiverUuid, request.getSender())) {
            messages.send(receiver, ConfigTextDefaults.BLOCKED_MESSAGE.player(
                messages, config.getBlockedMessage(), request.getSenderName()));
            return false;
        }
        
        return acceptValidRequest(receiver, senderName, requests, request, now);
    }

    private boolean acceptValidRequest(Player receiver, String senderName, List<FriendRequest> requests,
                                       FriendRequest request, long now) {
        UUID receiverUuid = receiver.getUniqueId();
        // A previous commit may have succeeded without returning confirmation.
        UUID senderUuid = request.getSender();
        List<FriendshipData> receiving = storedFriends(receiverUuid);
        List<FriendshipData> sending = storedFriends(senderUuid);
        boolean forward = receiving.stream().anyMatch(row -> senderUuid.toString().equals(row.getFriendUuid()));
        boolean reverse = sending.stream().anyMatch(row -> receiverUuid.toString().equals(row.getFriendUuid()));
        if (forward != reverse) {
            // Leave historical one-way records for review.
            messages.send(receiver, ConfigTextDefaults.ALREADY_FRIENDS_MESSAGE.player(
                messages, config.getAlreadyFriendsMessage(), senderName));
            return false;
        }
        if (!forward) {
            if (receiving.size() >= config.getMaxFriends()) {
                messages.send(receiver, ConfigTextDefaults.MAX_FRIENDS_MESSAGE.text(messages, config.getMaxFriendsMessage()));
                return false;
            }
            if (sending.size() >= config.getMaxFriends()) {
                messages.send(receiver, messages.key("social.sender.friends.full"),
                    Arg.string("player", request.getSenderName()));
                return false;
            }
        }

        try {
            if (!forward) {
                dataOperator.insertAll(List.of(
                    FriendshipData.create(receiverUuid, senderUuid, request.getSenderName(), now),
                    FriendshipData.create(senderUuid, receiverUuid, receiver.getName(), now)));
            }
        } finally {
            // A commit can succeed even when its acknowledgement fails.
            evictFriendLists(receiverUuid, senderUuid);
        }
        requests.remove(request);

        // Notify both players
        messages.send(receiver, ConfigTextDefaults.FRIEND_ADDED_MESSAGE.player(
            messages, config.getFriendAddedMessage(), senderName));
        
        Player sender = Bukkit.getPlayer(request.getSender());
        if (sender != null) {
            messages.send(sender, ConfigTextDefaults.FRIEND_ADDED_MESSAGE.player(
                messages, config.getFriendAddedMessage(), receiver.getName()));
        }
        
        return true;
    }
    
    /**
     * Deny a friend request.
     */
    public boolean denyRequest(Player receiver, String senderName) {
        UUID receiverUuid = receiver.getUniqueId();
        List<FriendRequest> requests = pendingRequests.get(receiverUuid);
        
        if (requests == null || requests.isEmpty()) {
            messages.send(receiver, messages.key("social.no.pending.request"), Arg.string("player", senderName));
            return false;
        }
        
        FriendRequest request = null;
        for (FriendRequest req : requests) {
            if (req.getSenderName().equalsIgnoreCase(senderName)) {
                request = req;
                break;
            }
        }
        
        if (request == null) {
            messages.send(receiver, messages.key("social.request.not.exist"));
            return false;
        }
        
        requests.remove(request);
        
        messages.send(receiver, ConfigTextDefaults.REQUEST_DENIED_MESSAGE.player(
            messages, config.getRequestDeniedMessage(), senderName));
        
        return true;
    }
    
    private List<FriendshipData> matchingFriends(List<FriendshipData> friends, String name) {
        return friends.stream().filter(friend -> friend.getFriendName().equalsIgnoreCase(name))
            .limit(2).toList();
    }

    /** Resolve a command target, replying to the caller if the name is missing or ambiguous. */
    public FriendshipData resolveFriend(Player player, String name, String missingKey) {
        var matches = matchingFriends(reloadFriends(player.getUniqueId()), name);
        if (matches.size() == 1) {
            return matches.getFirst();
        }
        messages.send(player, messages.key(matches.isEmpty() ? missingKey : "social.name.ambiguous"),
            Arg.string("player", name));
        return null;
    }

    public boolean removeFriend(Player player, String friendName) {
        FriendshipData toRemove = resolveFriend(player, friendName, "social.not.friend");
        if (toRemove == null) {
            return false;
        }
        removeStoredFriend(player, toRemove, friendName);
        return true;
    }

    /**
     * Execute a queued GUI removal by pair identity against current storage, not its old GUI/cache
     * entry. A previous click may already have removed the pair: that is a silent no-op here, while
     * the explicit {@link #removeFriend(Player, String)} command retains its not-friend reply.
     */
    public void removeFriendIfPresent(Player player, UUID friendUuid) {
        FriendshipData current = dataOperator.query()
            .where("player_uuid").eq(player.getUniqueId().toString())
            .where("friend_uuid").eq(friendUuid.toString())
            .first();
        if (current != null) {
            removeStoredFriend(player, current, current.getFriendName());
        }
    }

    private void removeStoredFriend(Player player, FriendshipData friendship, String friendName) {
        removeFriendByUuid(player.getUniqueId(), UUID.fromString(friendship.getFriendUuid()));
        messages.send(player, ConfigTextDefaults.FRIEND_REMOVED_MESSAGE.player(
            messages, config.getFriendRemovedMessage(), friendName));
    }

    /**
     * Authorize one queued GUI teleport using current stored pair records. The normal list predicates
     * are cache-backed, so they cannot observe a removal/block committed on another server. This is
     * an action-time check, not an atomic cross-server revocation guarantee.
     *
     * @return true only while the stored friendship exists and neither direction is blocked;
     *         otherwise sends the existing refusal, drops both players' cached friend and block lists
     *         so the next list shows the stored state, and returns false without consuming cooldown
     */
    public boolean validateTeleportFriendship(Player player, UUID friendUuid, String friendName) {
        UUID playerUuid = player.getUniqueId();
        if (refuseIfBlocked(player, friendUuid, friendName)) {
            return false;
        }
        if (!dataOperator.query()
                .where("player_uuid").eq(playerUuid.toString())
                .where("friend_uuid").eq(friendUuid.toString())
                .exists()) {
            evictPairCaches(playerUuid, friendUuid);
            messages.send(player, messages.key("social.not.friend"), Arg.string("player", friendName));
            return false;
        }
        return true;
    }

    /**
     * The check before every action towards a friend. It reads both block directions from storage; if that
     * fails, the exception ends the action. A block sends the configured reply and returns true.
     */
    public boolean refuseIfBlocked(Player player, UUID friendUuid, String friendName) {
        if (!isCurrentlyBlocked(player.getUniqueId(), friendUuid)) {
            return false;
        }
        messages.send(player, ConfigTextDefaults.BLOCKED_MESSAGE.player(
            messages, config.getBlockedMessage(), friendName));
        return true;
    }

    /**
     * The friend as lists show them: {@code null}, that is offline, also while either player has blocked the
     * other. Uses the cached blacklists, and only those of online players.
     */
    public Player findOnlineFriend(Player viewer, UUID friendUuid) {
        Player friend = Presence.find(viewer, friendUuid);
        return friend == null || isBlocked(viewer.getUniqueId(), friendUuid) ? null : friend;
    }

    /** The friends without a block in either direction, for completion. At most three reads, however many friends. */
    public List<FriendshipData> getUnblockedFriends(UUID playerUuid) {
        Set<String> blocked = new HashSet<>(blockerCache.computeIfAbsent(playerUuid, ignored ->
            blacklistDataOperator.query().where("blocked_uuid").eq(playerUuid.toString()).list().stream()
                .map(BlacklistData::getPlayerUuid).collect(Collectors.toSet())));
        getBlacklist(playerUuid).forEach(row -> blocked.add(row.getBlockedUuid()));
        return getFriends(playerUuid).stream().filter(friend -> !blocked.contains(friend.getFriendUuid())).toList();
    }

    private void evictPairCaches(UUID playerUuid, UUID friendUuid) {
        clearCache(playerUuid);
        clearCache(friendUuid);
    }

    private boolean isRequestBlocked(UUID first, UUID second) {
        if (!isCurrentlyBlocked(first, second)) {
            return false;
        }
        cancelRequests(first, second);
        return true;
    }

    /** Reads both directions from storage; if there is a block, both players' cached lists are dropped. */
    private boolean isCurrentlyBlocked(UUID first, UUID second) {
        if (!isCurrentlyBlockedBy(first, second) && !isCurrentlyBlockedBy(second, first)) {
            return false;
        }
        evictPairCaches(first, second);
        return true;
    }

    private void cancelRequests(UUID first, UUID second) {
        List<FriendRequest> incoming = pendingRequests.get(first);
        if (incoming != null) {
            incoming.removeIf(req -> req.getSender().equals(second));
        }
        List<FriendRequest> outgoing = pendingRequests.get(second);
        if (outgoing != null) {
            outgoing.removeIf(req -> req.getSender().equals(first));
        }
    }

    private boolean isCurrentlyBlockedBy(UUID blockerUuid, UUID blockedUuid) {
        return blacklistDataOperator.query()
            .where("player_uuid").eq(blockerUuid.toString())
            .where("blocked_uuid").eq(blockedUuid.toString())
            .exists();
    }
    
    /**
     * Get all friends for a player.
     */
    public List<FriendshipData> getFriends(UUID playerUuid) {
        if (friendCache.containsKey(playerUuid)) {
            return friendCache.get(playerUuid);
        }
        return reloadFriends(playerUuid);
    }

    private List<FriendshipData> reloadFriends(UUID playerUuid) {
        List<FriendshipData> friends = storedFriends(playerUuid);

        // Sort by favorite, then by name
        friends.sort((a, b) -> {
            if (a.isFavorite() != b.isFavorite()) {
                return b.isFavorite() ? 1 : -1;
            }
            return a.getFriendName().compareToIgnoreCase(b.getFriendName());
        });

        friendCache.put(playerUuid, friends);
        return friends;
    }
    
    /**
     * Get friend count.
     */
    public int getFriendCount(UUID playerUuid) {
        return getFriends(playerUuid).size();
    }
    
    /**
     * Check if two players are friends.
     */
    public boolean areFriends(UUID player1, UUID player2) {
        List<FriendshipData> friends = getFriends(player1);
        for (FriendshipData friend : friends) {
            if (friend.getFriendUuid().equals(player2.toString())) {
                return true;
            }
        }
        return false;
    }
    
    /**
     * Get pending requests for a player.
     */
    public List<FriendRequest> getPendingRequests(UUID playerUuid) {
        List<FriendRequest> requests = pendingRequests.get(playerUuid);
        if (requests == null) {
            return Collections.emptyList();
        }
        
        // Filter out expired
        long now = clock.millis();
        requests.removeIf(req -> req.isExpired(config.getRequestTimeout(), now));
        List<FriendRequest> snapshot = new ArrayList<>(requests.size());
        for (FriendRequest request : requests) {
            snapshot.add(FriendRequest.create(request.getSender(), request.getSenderName(),
                    request.getReceiver(), request.getTimestamp()));
        }
        return snapshot;
    }
    
    /**
     * Toggle favorite status.
     */
    public void toggleFavorite(UUID playerUuid, String friendName) {
        var matches = matchingFriends(getFriends(playerUuid), friendName);
        if (matches.size() == 1) {
            toggleFavorite(playerUuid, matches.getFirst());
        }
    }

    public void toggleFavoriteByUuid(UUID playerUuid, UUID friendUuid) {
        getFriends(playerUuid).stream().filter(friend -> friendUuid.toString().equals(friend.getFriendUuid()))
            .findFirst().ifPresent(friend -> toggleFavorite(playerUuid, friend));
    }

    private void toggleFavorite(UUID playerUuid, FriendshipData friend) {
        friend.setFavorite(!friend.isFavorite());
        writeFriend(friend);
        friendCache.remove(playerUuid);
    }

    /**
     * Write only the field just edited. Log failures, including a row removed after caching.
     */
    private void writeFriend(FriendshipData friend) {
        try {
            var edit = friend.getLastEdit();
            dataOperator.update(edit.column(), edit.value(), friend.getId());
            // The column update returns no count. Check for a row removed since the menu opened.
            if (dataOperator.getById(friend.getId()) == null) {
                plugin.getLogger().error(ConsoleText.render(messages, "social.log.friend.update.failed"));
            }
        } catch (DataAccessException e) {
            plugin.getLogger().error(ConsoleText.render(messages, "social.log.friend.update.failed"), e);
        }
    }

    /**
     * Set nickname for a friend.
     */
    public void setNickname(UUID playerUuid, String friendName, String nickname) {
        var matches = matchingFriends(getFriends(playerUuid), friendName);
        if (matches.size() == 1) {
            FriendshipData friend = matches.getFirst();
            friend.setNickname(nickname);
            writeFriend(friend);
            friendCache.remove(playerUuid);
        }
    }

    /**
     * Check teleport cooldown.
     */
    public boolean canTeleport(UUID playerUuid) {
        return lastTeleportStillCooling(playerUuid, clock.millis()) == null;
    }
    
    /** Executes an already validated friend teleport on the server thread. */
    public void teleportToFriend(Player player, Player target, String name, TeleportService service) {
        Location destination = target.getLocation();
        if (service != null) {
            // The service returns void. A cancellation listener can move the player elsewhere.
            Location origin = player.getLocation();
            service.teleport(player, destination);
            Location arrival = player.getLocation();
            if (origin.equals(arrival) || !destination.getWorld().equals(arrival.getWorld())
                    || !destination.toVector().equals(arrival.toVector())) {
                return;
            }
        } else if (!player.teleport(destination)) {
            return;
        }
        setTpCooldown(player.getUniqueId());
        messages.send(player, messages.key("social.tp.success"), Arg.string("player", name));
    }

    /**
     * Set teleport cooldown, dropping every entry that no cooldown the setting allows could still
     * reach, so the table holds only players who teleported within the longest allowed cooldown
     * (maintainer decision 2026-09-27: expired entries are removed and the cooldown itself behaves as
     * before; a reconnect does not reset it). An entry past the current cooldown is kept: raising
     * {@code tp_to_friend.cooldown} and reloading makes it count again, as it always did.
     */
    public void setTpCooldown(UUID playerUuid) {
        long now = clock.millis();
        tpCooldowns.values().removeIf(lastTp -> now - lastTp > LONGEST_COOLDOWN_MILLIS);
        tpCooldowns.put(playerUuid, now);
    }

    /** An entry older than this cannot block a teleport under any valid {@code tp_to_friend.cooldown}. */
    private static final long LONGEST_COOLDOWN_MILLIS = SocialConfig.MAX_TP_COOLDOWN_SECONDS * 1000L;
    
    /**
     * Get remaining cooldown in seconds.
     */
    public int getRemainingCooldown(UUID playerUuid) {
        long now = clock.millis();
        Long lastTp = lastTeleportStillCooling(playerUuid, now);
        if (lastTp == null) {
            return 0;
        }
        long remaining = (config.getTpCooldown() * 1000L) - (now - lastTp);
        return Math.max(0, (int) (remaining / 1000));
    }

    /**
     * The player's last teleport time while its cooldown is still running, or {@code null}. An entry
     * that no allowed cooldown could reach is dropped when it is read; one merely past the current
     * cooldown is kept, since a raised cooldown makes it count again.
     */
    private Long lastTeleportStillCooling(UUID playerUuid, long now) {
        Long lastTp = tpCooldowns.get(playerUuid);
        if (lastTp == null) {
            return null;
        }
        long elapsed = now - lastTp;
        if (elapsed > LONGEST_COOLDOWN_MILLIS) {
            tpCooldowns.remove(playerUuid, lastTp);
            return null;
        }
        return elapsed > config.getTpCooldown() * 1000L ? null : lastTp;
    }
    
    /**
     * Bring the names other players' friend lists, blacklists and pending requests hold for a joining
     * player up to date (UltiKits/UltiSocial#108). Call on the server thread; the tables are read and
     * written in the background. A failure is logged and the next join tries again.
     */
    public void updateStoredNames(Player player) {
        UUID playerUuid = player.getUniqueId();
        String name = player.getName();
        for (List<FriendRequest> requests : pendingRequests.values()) {
            for (FriendRequest request : requests) {
                if (request.getSender().equals(playerUuid)) {
                    request.setSenderName(name);
                }
            }
        }
        scheduler.async().run(() -> {
            try {
                writeStoredNames(playerUuid.toString(), name);
            } catch (DataAccessException e) {
                plugin.getLogger().warn(e, ConsoleText.render(messages, "social.log.name.update.failed",
                    Arg.string("player", name)));
            } finally {
                // Lists are loaded on the server thread, so dropping them there cannot race with a
                // load that still read the old name.
                try {
                    scheduler.global().run(() -> evictListsWithOldName(playerUuid.toString(), name));
                } catch (RejectedExecutionException ignored) {
                    // The module was unloaded meanwhile, and its cached lists went with it.
                }
            }
        });
    }

    /** Write the name column alone, by row id: a row deleted meanwhile stays deleted, other edits stay. */
    private void writeStoredNames(String playerUuid, String name) {
        for (FriendshipData row : dataOperator.query().where("friend_uuid").eq(playerUuid).list()) {
            if (!name.equals(row.getFriendName())) {
                dataOperator.update("friend_name", name, row.getId());
            }
        }
        for (BlacklistData row : blacklistDataOperator.query().where("blocked_uuid").eq(playerUuid).list()) {
            if (!name.equals(row.getBlockedName())) {
                blacklistDataOperator.update("blocked_name", name, row.getId());
            }
        }
    }

    private void evictListsWithOldName(String playerUuid, String name) {
        friendCache.values().removeIf(friends -> friends.stream().anyMatch(row ->
            playerUuid.equals(row.getFriendUuid()) && !name.equals(row.getFriendName())));
        blacklistCache.values().removeIf(entries -> entries.stream().anyMatch(row ->
            playerUuid.equals(row.getBlockedUuid()) && !name.equals(row.getBlockedName())));
    }

    /**
     * Clear cache for player.
     */
    public void clearCache(UUID playerUuid) {
        friendCache.remove(playerUuid);
        blacklistCache.remove(playerUuid);
        blockerCache.remove(playerUuid);
    }
    
    // ==================== Blacklist Methods ====================
    
    /**
     * Add a player to blacklist.
     * This will also remove any existing friendship between the two players.
     *
     * @param blocker The player who is blocking
     * @param blocked The player being blocked
     * @param reason Optional reason for blocking
     * @return true if successfully blocked
     */
    public boolean addToBlacklist(Player blocker, Player blocked, String reason) {
        return addToBlacklist(blocker.getUniqueId(), blocked.getUniqueId(), blocked.getName(), reason);
    }
    
    /**
     * Add a player to blacklist by UUID.
     *
     * @param blockerUuid UUID of the player who is blocking
     * @param blockedUuid UUID of the player being blocked
     * @param blockedName Name of the player being blocked
     * @param reason Optional reason for blocking
     * @return true if successfully blocked
     */
    public boolean addToBlacklist(UUID blockerUuid, UUID blockedUuid, String blockedName, String reason) {
        // Check if already blocked
        if (isBlockedBy(blockerUuid, blockedUuid)) {
            return false;
        }
        
        // Remove friendship if exists (bidirectional)
        removeFriendByUuid(blockerUuid, blockedUuid);
        
        // Create blacklist entry
        BlacklistData blacklist = BlacklistData.create(blockerUuid, blockedUuid, blockedName, reason, clock.millis());
        blacklistDataOperator.insert(blacklist);
        cancelRequests(blockerUuid, blockedUuid);
        
        // Clear cache
        blacklistCache.remove(blockerUuid);
        blockerCache.remove(blockedUuid);
        
        return true;
    }
    
    /**
     * Remove a player from blacklist.
     *
     * @param blocker The player who blocked
     * @param blockedName Name of the blocked player
     * @return true if successfully unblocked
     */
    public boolean removeFromBlacklist(Player blocker, String blockedName) {
        return unblockByName(blocker.getUniqueId(), blockedName) == UnblockResult.REMOVED;
    }

    public enum UnblockResult { REMOVED, NOT_FOUND, AMBIGUOUS, FAILED }

    public UnblockResult unblockByName(UUID blockerUuid, String blockedName) {
        var matches = reloadBlacklist(blockerUuid).stream()
            .filter(entry -> entry.getBlockedName().equalsIgnoreCase(blockedName)).limit(2).toList();
        if (matches.isEmpty()) {
            return UnblockResult.NOT_FOUND;
        }
        if (matches.size() > 1) {
            return UnblockResult.AMBIGUOUS;
        }
        UUID blockedUuid = UUID.fromString(matches.getFirst().getBlockedUuid());
        return removeFromBlacklist(blockerUuid, blockedUuid) ? UnblockResult.REMOVED : UnblockResult.FAILED;
    }

    /**
     * Remove a player from blacklist by UUID.
     *
     * @param blockerUuid UUID of the player who blocked
     * @param blockedUuid UUID of the blocked player
     * @return true if successfully unblocked
     */
    public boolean removeFromBlacklist(UUID blockerUuid, UUID blockedUuid) {
        int removed = blacklistDataOperator.query()
            .where("player_uuid").eq(blockerUuid.toString())
            .where("blocked_uuid").eq(blockedUuid.toString())
            .delete();

        blacklistCache.remove(blockerUuid);
        blockerCache.remove(blockedUuid);
        return removed > 0 && !isCurrentlyBlockedBy(blockerUuid, blockedUuid);
    }
    
    /**
     * Check if player1 has blocked player2 (single direction).
     *
     * @param blockerUuid UUID of potential blocker
     * @param blockedUuid UUID of potentially blocked player
     * @return true if player1 has blocked player2
     */
    public boolean isBlockedBy(UUID blockerUuid, UUID blockedUuid) {
        List<BlacklistData> blacklist = getBlacklist(blockerUuid);
        for (BlacklistData entry : blacklist) {
            if (entry.getBlockedUuid().equals(blockedUuid.toString())) {
                return true;
            }
        }
        return false;
    }
    
    /**
     * Check if there is any block between two players (bidirectional).
     * Returns true if either player has blocked the other.
     *
     * @param uuid1 First player UUID
     * @param uuid2 Second player UUID
     * @return true if either player has blocked the other
     */
    public boolean isBlocked(UUID uuid1, UUID uuid2) {
        return isBlockedBy(uuid1, uuid2) || isBlockedBy(uuid2, uuid1);
    }
    
    /**
     * Get blacklist for a player.
     *
     * @param playerUuid UUID of the player
     * @return List of blocked players
     */
    public List<BlacklistData> getBlacklist(UUID playerUuid) {
        if (blacklistCache.containsKey(playerUuid)) {
            return blacklistCache.get(playerUuid);
        }
        return reloadBlacklist(playerUuid);
    }

    private List<BlacklistData> reloadBlacklist(UUID playerUuid) {
        List<BlacklistData> blacklist = blacklistDataOperator.query()
            .where("player_uuid").eq(playerUuid.toString())
            .list();

        blacklist = deduplicateBlacklistPairs(blacklist);

        // Sort by time descending
        blacklist.sort((a, b) -> Long.compare(b.getCreatedTime(), a.getCreatedTime()));

        blacklistCache.put(playerUuid, blacklist);
        return blacklist;
    }

    private List<FriendshipData> storedFriends(UUID playerUuid) {
        return deduplicateFriendPairs(dataOperator.query()
            .where("player_uuid").eq(playerUuid.toString()).list());
    }

    private List<FriendshipData> deduplicateFriendPairs(List<FriendshipData> friends) {
        Map<String, FriendshipData> canonicalByPair = new LinkedHashMap<>();
        List<FriendshipData> withoutPairIdentity = new ArrayList<>();
        for (FriendshipData friend : friends) {
            String key = pairKey(friend.getPlayerUuid(), friend.getFriendUuid());
            if (key == null) {
                withoutPairIdentity.add(friend);
                continue;
            }
            FriendshipData existing = canonicalByPair.get(key);
            if (existing == null || compareIds(friend.getId(), existing.getId()) < 0) {
                canonicalByPair.put(key, friend);
            }
        }
        List<FriendshipData> deduplicated = new ArrayList<>(withoutPairIdentity);
        deduplicated.addAll(canonicalByPair.values());
        return deduplicated;
    }

    private List<BlacklistData> deduplicateBlacklistPairs(List<BlacklistData> blacklist) {
        Map<String, BlacklistData> canonicalByPair = new LinkedHashMap<>();
        List<BlacklistData> withoutPairIdentity = new ArrayList<>();
        for (BlacklistData entry : blacklist) {
            String key = pairKey(entry.getPlayerUuid(), entry.getBlockedUuid());
            if (key == null) {
                withoutPairIdentity.add(entry);
                continue;
            }
            BlacklistData existing = canonicalByPair.get(key);
            if (existing == null || compareIds(entry.getId(), existing.getId()) < 0) {
                canonicalByPair.put(key, entry);
            }
        }
        List<BlacklistData> deduplicated = new ArrayList<>(withoutPairIdentity);
        deduplicated.addAll(canonicalByPair.values());
        return deduplicated;
    }

    private String pairKey(String left, String right) {
        if (left == null || right == null) {
            return null;
        }
        return left + "\u0000" + right;
    }

    private int compareIds(String left, String right) {
        if (left == null && right == null) {
            return 0;
        }
        if (left == null) {
            return 1;
        }
        if (right == null) {
            return -1;
        }
        return left.compareTo(right);
    }
    
    /**
     * Get blacklist count for a player.
     *
     * @param playerUuid UUID of the player
     * @return Number of blocked players
     */
    public int getBlacklistCount(UUID playerUuid) {
        return getBlacklist(playerUuid).size();
    }
    
    /** @return true if a friendship was stored in either direction */
    public boolean removeFriendByUuid(UUID playerUuid, UUID friendUuid) {
        // Delete all copies of both directions, including legacy duplicates.
        int[] removed = {0};
        try {
            dataOperator.transaction(() -> {
                removed[0] += dataOperator.query()
                    .where("player_uuid").eq(playerUuid.toString())
                    .where("friend_uuid").eq(friendUuid.toString())
                    .delete();
                removed[0] += dataOperator.query()
                    .where("player_uuid").eq(friendUuid.toString())
                    .where("friend_uuid").eq(playerUuid.toString())
                    .delete();
            });
        } finally {
            evictFriendLists(playerUuid, friendUuid);
        }
        return removed[0] > 0;
    }

    private void evictFriendLists(UUID playerUuid, UUID friendUuid) {
        friendCache.remove(playerUuid);
        friendCache.remove(friendUuid);
    }
    
    public SocialConfig getConfig() {
        return config;
    }
}
