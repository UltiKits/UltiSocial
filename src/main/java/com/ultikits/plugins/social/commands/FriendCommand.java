package com.ultikits.plugins.social.commands;

import com.ultikits.plugins.social.entity.BlacklistData;
import com.ultikits.plugins.social.entity.FriendRequest;
import com.ultikits.plugins.social.entity.FriendshipData;
import com.ultikits.plugins.social.gui.SocialMenus;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import com.ultikits.plugins.social.service.FriendService;
import com.ultikits.plugins.social.util.Presence;
import com.ultikits.ultitools.abstracts.command.BaseCommandExecutor;
import com.ultikits.ultitools.abstracts.command.validation.validators.SenderTypeValidator;
import com.ultikits.ultitools.annotations.command.*;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.services.TeleportService;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Friend command executor.
 * Supports friend management, blacklist, teleport and messaging.
 *
 * @author wisdomme
 * @version 2.0.0
 */
@CmdExecutor(
    alias = {"friend", "friends", "f"},
    permission = "ultisocial.use",
    description = "social.command.description"
)
public class FriendCommand extends BaseCommandExecutor {
    
    private final FriendService friendService;
    private final TeleportService teleportService;
    
    @Autowired
    private Messages messages;

    @Autowired
    private SocialMenus menus;

    @Autowired
    private Scheduler scheduler;

    public FriendCommand(FriendService friendService, TeleportService teleportService) {
        this.friendService = friendService;
        this.teleportService = teleportService;
        addValidator(new SenderTypeValidator(CmdTarget.CmdTargetType.PLAYER));
    }

    // ==================== Friend Commands ====================
    
    @CmdMapping(format = "")
    public void openFriendList(@CmdSender Player player) {
        menus.openFriends(player);
    }
    
    @CmdMapping(format = "list")
    public void listFriends(@CmdSender Player player) {
        List<FriendshipData> friends = friendService.getFriends(player.getUniqueId());
        
        if (friends.isEmpty()) {
            messages.send(player, messages.key("social.list.empty"));
            return;
        }
        
        messages.send(player, messages.key("social.list.header"), Arg.number("count", friends.size()));
        for (FriendshipData friend : friends) {
            boolean online = friendService.findOnlineFriend(player, UUID.fromString(friend.getFriendUuid())) != null;
            Text status = Text.of(messages.key(online ? "social.status.online" : "social.status.offline"));
            Text favorite = friend.isFavorite()
                ? Text.of(messages.key("social.gui.favorite.star")) : Text.plain("");
            messages.send(player, messages.key("social.list.entry"), Arg.text("favorite", favorite),
                Arg.text("status", status), Arg.string("player", friend.getFriendName()));
        }
    }
    
    @CmdMapping(format = "add <player>")
    public void addFriend(@CmdSender Player sender, @CmdParam("player") String targetName) {
        Player target = Bukkit.getPlayerExact(targetName);
        if (!Presence.isOnlineFor(sender, target)) {
            messages.send(sender, messages.key("social.player.not.online"), Arg.string("player", targetName));
            return;
        }
        
        if (target.equals(sender)) {
            messages.send(sender, messages.key("social.cannot.add.self"));
            return;
        }
        
        friendService.sendRequest(sender, target);
    }
    
    @CmdMapping(format = "accept <player>")
    public void acceptRequest(@CmdSender Player player, @CmdParam("player") String senderName) {
        friendService.acceptRequest(player, senderName);
    }
    
    @CmdMapping(format = "deny <player>")
    public void denyRequest(@CmdSender Player player, @CmdParam("player") String senderName) {
        friendService.denyRequest(player, senderName);
    }
    
    @CmdMapping(format = "remove <player>")
    public void removeFriend(@CmdSender Player player, @CmdParam("player") String friendName) {
        friendService.removeFriend(player, friendName);
    }
    
    @CmdMapping(format = "requests")
    public void viewRequests(@CmdSender Player player) {
        menus.openRequests(player);
    }

    /** The button in the chat notice opens the request it belongs to. */
    @CmdMapping(format = "requests <player>")
    public void viewRequest(@CmdSender Player player, @CmdParam("player") String senderName) {
        menus.openRequest(player, senderName);
    }
    
    // ==================== Teleport Commands ====================
    
    @CmdMapping(format = "tp <player>")
    public void teleportToFriend(@CmdSender Player player, @CmdParam("player") String friendName) {
        if (!friendService.getConfig().isTpToFriendEnabled()) {
            messages.send(player, messages.key("social.tp.disabled"));
            return;
        }
        
        FriendshipData targetFriend = friendService.resolveFriend(player, friendName, "social.not.friend");
        if (targetFriend == null) {
            return;
        }

        UUID friendUuid = UUID.fromString(targetFriend.getFriendUuid());
        if (friendService.refuseIfBlocked(player, friendUuid, friendName)) {
            return;
        }

        Player target = Presence.find(player, friendUuid);
        if (target == null) {
            messages.send(player, messages.key("social.friend.not.online"), Arg.string("player", friendName));
            return;
        }
        
        if (!friendService.canTeleport(player.getUniqueId())) {
            int remaining = friendService.getRemainingCooldown(player.getUniqueId());
            messages.send(player, messages.key("social.tp.cooldown"), Arg.number("seconds", remaining));
            return;
        }
        
        friendService.teleportToFriend(player, target, friendName, teleportService);
    }
    
    // ==================== Message Commands ====================
    
    @CmdMapping(format = "msg <player> <message...>")
    public void sendMessage(@CmdSender Player sender, @CmdParam("player") String friendName, 
                           @CmdParam("message") String[] messageParts) {
        var reply = friendService.sendPrivateMessage(sender, friendName, String.join(" ", messageParts));
        messages.send(sender, reply.text());
        menus.messageAnswered(sender, reply);
    }
    
    // ==================== Blacklist Commands ====================
    
    @CmdMapping(format = "block <player>")
    public void blockPlayer(@CmdSender Player player, @CmdParam("player") String targetName) {
        OfflinePlayer cached = friendService.knownPlayer(targetName);
        if (cached != null) {
            block(player, targetName, cached);
            return;
        }
        // An uncached name can wait for a network request. A player who leaves meanwhile blocks nobody.
        scheduler.async().run(() -> {
            @SuppressWarnings("deprecation")
            OfflinePlayer found = Bukkit.getOfflinePlayer(targetName);
            scheduler.entity(player).run(() -> {
                if (player.isOnline()) {
                    block(player, targetName, found);
                }
            });
        });
    }

    private void block(Player player, String targetName, OfflinePlayer found) {
        // The player with this name can have joined during the lookup.
        Player online = Bukkit.getPlayerExact(targetName);
        OfflinePlayer target = online == null ? found : online;
        Text refusal = friendService.blockRefusal(player, targetName, target);
        if (refusal != null) {
            messages.send(player, refusal);
            return;
        }
        friendService.tellBlocked(player, friendService.block(player.getUniqueId(), target.getUniqueId(),
            friendService.nameToBlock(player, target.getUniqueId(), targetName), targetName));
    }
    
    @CmdMapping(format = "unblock <player>")
    public void unblockPlayer(@CmdSender Player player, @CmdParam("player") String targetName) {
        switch (friendService.unblockByName(player.getUniqueId(), targetName)) {
            case REMOVED -> messages.send(player, messages.key("social.player.unblocked"), Arg.string("player", targetName));
            case NOT_FOUND -> messages.send(player, messages.key("social.not.in.blocklist"), Arg.string("player", targetName));
            case AMBIGUOUS -> messages.send(player, messages.key("social.name.ambiguous"), Arg.string("player", targetName));
            case FAILED -> messages.send(player, messages.key("social.unblock.failed"));
        }
    }

    @CmdMapping(format = "blocklist")
    public void openBlockList(@CmdSender Player player) {
        menus.openBlacklist(player);
    }
    
    // ==================== Help Command ====================
    
    @CmdMapping(format = "help")
    public void help(@CmdSender Player player) {
        messages.send(player, messages.key("social.help.title"));
        messages.send(player, messages.key("social.help.friend"));
        messages.send(player, messages.key("social.help.list"));
        messages.send(player, messages.key("social.help.add"));
        messages.send(player, messages.key("social.help.accept"));
        messages.send(player, messages.key("social.help.deny"));
        messages.send(player, messages.key("social.help.remove"));
        messages.send(player, messages.key("social.help.tp"));
        messages.send(player, messages.key("social.help.msg"));
        messages.send(player, messages.key("social.help.requests"));
        messages.send(player, messages.key("social.help.block.title"));
        messages.send(player, messages.key("social.help.block.command"));
        messages.send(player, messages.key("social.help.unblock"));
        messages.send(player, messages.key("social.help.blocklist"));
    }
    
    @Override
    protected void handleHelp(CommandSender sender) {
        if (sender instanceof Player) {
            help((Player) sender);
        }
    }
    
    // ==================== Tab Complete ====================
    
    @Override
    protected List<String> suggest(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            return List.of();
        }
        List<String> suggestions = new ArrayList<>();

        if (args.length == 2) {
            String subCmd = args[0].toLowerCase(Locale.ROOT);
            
            switch (subCmd) {
                case "add":
                case "block":
                    // Players online for the sender, except the sender
                    for (Player online : Bukkit.getOnlinePlayers()) {
                        if (!online.equals(player) && Presence.isOnlineFor(player, online)) {
                            suggestions.add(online.getName());
                        }
                    }
                    break;
                    
                case "accept":
                case "deny":
                case "requests":
                    // Pending request senders
                    for (FriendRequest req : friendService.getPendingRequests(player.getUniqueId())) {
                        suggestions.add(req.getSenderName());
                    }
                    break;
                    
                case "remove":
                case "tp":
                case "msg":
                    // Friends list; only remove also works while there is a block
                    for (FriendshipData friend : subCmd.equals("remove") ? friendService.getFriends(player.getUniqueId())
                            : friendService.getUnblockedFriends(player.getUniqueId())) {
                        suggestions.add(friend.getFriendName());
                    }
                    break;
                    
                case "unblock":
                    // Blocked users
                    for (BlacklistData blocked : friendService.getBlacklist(player.getUniqueId())) {
                        suggestions.add(blocked.getBlockedName());
                    }
                    break;
                default:
                    // No suggestions for unknown subcommands
                    break;
            }

            return filterStartsWith(suggestions, args[1]);
        }
        
        return suggestions;
    }
    
    /**
     * Filter suggestions that start with given prefix.
     */
    private List<String> filterStartsWith(List<String> suggestions, String prefix) {
        if (prefix == null || prefix.isEmpty()) {
            return suggestions;
        }
        String lowerPrefix = prefix.toLowerCase(Locale.ROOT);
        return suggestions.stream()
            .filter(s -> s.toLowerCase(Locale.ROOT).startsWith(lowerPrefix))
            .collect(Collectors.toList());
    }
}
