package com.ultikits.plugins.social.config;

import com.ultikits.plugins.social.util.LegacyConfigText;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;

/** Exact 6.x defaults accepted as built-in text, without rewriting config values. */
public enum ConfigTextDefaults {
    GUI_TITLE("social.gui.friend.list", SocialConfig.SHIPPED_GUI_TITLE,
        "&6Friend List &7({COUNT}/{MAX})"),
    FRIEND_ADDED_MESSAGE("social.friend.added", SocialConfig.SHIPPED_FRIEND_ADDED_MESSAGE,
        "&aYou and {PLAYER} are now friends!"),
    FRIEND_REMOVED_MESSAGE("social.friend.removed", SocialConfig.SHIPPED_FRIEND_REMOVED_MESSAGE,
        "&cYou have removed {PLAYER} from your friends"),
    FRIEND_ONLINE_MESSAGE("social.friend.online", SocialConfig.SHIPPED_FRIEND_ONLINE_MESSAGE,
        "&aYour friend {PLAYER} is now online!"),
    FRIEND_OFFLINE_MESSAGE("social.friend.offline", SocialConfig.SHIPPED_FRIEND_OFFLINE_MESSAGE,
        "&7Your friend {PLAYER} has gone offline"),
    REQUEST_SENT_MESSAGE("social.request.sent", SocialConfig.SHIPPED_REQUEST_SENT_MESSAGE,
        "&aFriend request sent to {PLAYER}!"),
    REQUEST_RECEIVED_MESSAGE("social.request.received", SocialConfig.SHIPPED_REQUEST_RECEIVED_MESSAGE,
        "&e{PLAYER} wants to be your friend! Type /friend accept {PLAYER} to accept"),
    REQUEST_DENIED_MESSAGE("social.request.denied", SocialConfig.SHIPPED_REQUEST_DENIED_MESSAGE,
        "&cYou denied {PLAYER}'s friend request"),
    MAX_FRIENDS_MESSAGE("social.max.friends.reached", SocialConfig.SHIPPED_MAX_FRIENDS_MESSAGE,
        "&cYou have reached the maximum number of friends!"),
    ALREADY_FRIENDS_MESSAGE("social.already.friends", SocialConfig.SHIPPED_ALREADY_FRIENDS_MESSAGE,
        "&cYou are already friends with {PLAYER}!"),
    BLOCKED_MESSAGE("social.blocked", SocialConfig.SHIPPED_BLOCKED_MESSAGE,
        "&cCannot perform friend operations with {PLAYER} due to blacklist");

    private final String key;
    private final String shippedChinese;
    private final String shippedEnglish;

    ConfigTextDefaults(String key, String shippedChinese, String shippedEnglish) {
        this.key = key;
        this.shippedChinese = shippedChinese;
        this.shippedEnglish = shippedEnglish;
    }

    public boolean isBuiltIn(String value) {
        return value == null || shippedChinese.equals(value) || shippedEnglish.equals(value);
    }

    public Text text(Messages messages, String value) {
        return isBuiltIn(value) ? Text.of(messages.key(key)) : Text.literal(LegacyConfigText.text(value));
    }

    public Text player(Messages messages, String value, String player) {
        return isBuiltIn(value) ? Text.of(messages.key(key), Arg.string("player", player))
            : Text.literal(LegacyConfigText.text(value.replace("{PLAYER}", player)));
    }

    public Text title(Messages messages, String value, int count, int max) {
        return isBuiltIn(value) ? Text.of(messages.key(key), Arg.number("count", count), Arg.number("max", max))
            : Text.literal(LegacyConfigText.text(value.replace("{COUNT}", Integer.toString(count))
                .replace("{MAX}", Integer.toString(max))));
    }
}
