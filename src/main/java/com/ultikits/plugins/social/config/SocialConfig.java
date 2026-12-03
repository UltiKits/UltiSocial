package com.ultikits.plugins.social.config;

import com.ultikits.ultitools.abstracts.AbstractConfigEntity;
import com.ultikits.ultitools.annotations.ConfigEntity;
import com.ultikits.ultitools.annotations.ConfigEntry;
import com.ultikits.ultitools.annotations.config.NotEmpty;
import com.ultikits.ultitools.annotations.config.Range;

import lombok.Getter;
import lombok.Setter;

/**
 * Social system configuration.
 *
 * @author wisdomme
 * @version 1.0.0
 */
@Getter
@Setter
@ConfigEntity("config/social.yml")
public class SocialConfig extends AbstractConfigEntity {

    @Range(min = 1, max = 500)
    @ConfigEntry(path = "max_friends", comment = "{social.config.max.friends}")
    private int maxFriends = 50;

    @Range(min = 10, max = 3600)
    @ConfigEntry(path = "request_timeout", comment = "{social.config.request.timeout}")
    private int requestTimeout = 60;

    @ConfigEntry(path = "notifications.friend_online", comment = "{social.config.notifications.friend.online}")
    private boolean notifyFriendOnline = true;

    @ConfigEntry(path = "notifications.friend_offline", comment = "{social.config.notifications.friend.offline}")
    private boolean notifyFriendOffline = true;

    @ConfigEntry(path = "notifications.friend_world_change.enabled", comment = "{social.config.notifications.friend.world.change.enabled}")
    private boolean notifyFriendWorldChange = false;

    @Range(min = 0, max = 3600)
    @ConfigEntry(path = "notifications.friend_world_change.cooldown", comment = "{social.config.notifications.friend.world.change.cooldown}")
    private int friendWorldChangeCooldown = 30;

    @ConfigEntry(path = "tp_to_friend.enabled", comment = "{social.config.tp.to.friend.enabled}")
    private boolean tpToFriendEnabled = true;

    /**
     * The longest teleport cooldown the setting accepts, in seconds. A cooldown entry older than this
     * cannot matter under any valid setting, which is what lets the service drop it.
     */
    public static final int MAX_TP_COOLDOWN_SECONDS = 3600;

    @Range(min = 0, max = MAX_TP_COOLDOWN_SECONDS)
    @ConfigEntry(path = "tp_to_friend.cooldown", comment = "{social.config.tp.to.friend.cooldown}")
    private int tpCooldown = 30;
    
    static final String SHIPPED_GUI_TITLE = "&6好友列表 &7({COUNT}/{MAX})";
    static final String SHIPPED_FRIEND_ADDED_MESSAGE = "&a你和 {PLAYER} 成为了好友！";
    static final String SHIPPED_FRIEND_REMOVED_MESSAGE = "&c你已删除好友 {PLAYER}";
    static final String SHIPPED_FRIEND_ONLINE_MESSAGE = "&a你的好友 {PLAYER} 上线了！";
    static final String SHIPPED_FRIEND_OFFLINE_MESSAGE = "&7你的好友 {PLAYER} 下线了";
    static final String SHIPPED_REQUEST_SENT_MESSAGE = "&a已向 {PLAYER} 发送好友请求！";
    static final String SHIPPED_REQUEST_RECEIVED_MESSAGE = "&e{PLAYER} 想和你成为好友！输入 /friend accept {PLAYER} 接受";
    static final String SHIPPED_REQUEST_DENIED_MESSAGE = "&c已拒绝 {PLAYER} 的好友请求";
    static final String SHIPPED_MAX_FRIENDS_MESSAGE = "&c你的好友数量已达上限！";
    static final String SHIPPED_ALREADY_FRIENDS_MESSAGE = "&c你已经和 {PLAYER} 是好友了！";
    static final String SHIPPED_BLOCKED_MESSAGE = "&c无法与 {PLAYER} 进行好友操作，因为存在黑名单关系";

    @NotEmpty
    @ConfigEntry(path = "gui_title", comment = "{social.config.gui.title}")
    private String guiTitle = SHIPPED_GUI_TITLE;

    @NotEmpty
    @ConfigEntry(path = "messages.friend_added", comment = "{social.config.messages.friend.added}")
    private String friendAddedMessage = SHIPPED_FRIEND_ADDED_MESSAGE;

    @NotEmpty
    @ConfigEntry(path = "messages.friend_removed", comment = "{social.config.messages.friend.removed}")
    private String friendRemovedMessage = SHIPPED_FRIEND_REMOVED_MESSAGE;

    @NotEmpty
    @ConfigEntry(path = "messages.friend_online", comment = "{social.config.messages.friend.online}")
    private String friendOnlineMessage = SHIPPED_FRIEND_ONLINE_MESSAGE;

    @NotEmpty
    @ConfigEntry(path = "messages.friend_offline", comment = "{social.config.messages.friend.offline}")
    private String friendOfflineMessage = SHIPPED_FRIEND_OFFLINE_MESSAGE;

    @NotEmpty
    @ConfigEntry(path = "messages.request_sent", comment = "{social.config.messages.request.sent}")
    private String requestSentMessage = SHIPPED_REQUEST_SENT_MESSAGE;

    @NotEmpty
    @ConfigEntry(path = "messages.request_received", comment = "{social.config.messages.request.received}")
    private String requestReceivedMessage = SHIPPED_REQUEST_RECEIVED_MESSAGE;

    @NotEmpty
    @ConfigEntry(path = "messages.request_denied", comment = "{social.config.messages.request.denied}")
    private String requestDeniedMessage = SHIPPED_REQUEST_DENIED_MESSAGE;

    @NotEmpty
    @ConfigEntry(path = "messages.max_friends_reached", comment = "{social.config.messages.max.friends.reached}")
    private String maxFriendsMessage = SHIPPED_MAX_FRIENDS_MESSAGE;

    @NotEmpty
    @ConfigEntry(path = "messages.already_friends", comment = "{social.config.messages.already.friends}")
    private String alreadyFriendsMessage = SHIPPED_ALREADY_FRIENDS_MESSAGE;

    @NotEmpty
    @ConfigEntry(path = "messages.blocked", comment = "{social.config.messages.blocked}")
    private String blockedMessage = SHIPPED_BLOCKED_MESSAGE;

    public SocialConfig(String configFilePath) {
        super(configFilePath);
    }
}
