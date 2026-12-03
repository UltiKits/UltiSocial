package com.ultikits.plugins.social.commands;

import com.ultikits.plugins.social.UltiSocial;
import com.ultikits.plugins.social.service.FriendService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import java.util.Locale;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static com.ultikits.ultitools.text.Arg.string;
import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(UltiSocial.class)
class FriendCommandDispatchTest {
    @Autowired private FriendService friends;
    @Autowired private Messages messages;
    private ServerMock server;
    private PlayerMock sender;
    private PlayerMock target;

    @BeforeEach
    void friendPair(ServerMock server) {
        this.server = server;
        sender = server.addPlayer("Sender");
        target = server.addPlayer("Target");
        sender.setOp(true);
        target.setOp(true);
        sender.setLocale(Locale.US);
        target.setLocale(Locale.SIMPLIFIED_CHINESE);
        assertThat(friends.sendRequest(sender, target)).isTrue();
        assertThat(friends.acceptRequest(target, sender.getName())).isTrue();
        drain(sender);
        drain(target);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", " \u3000", " \u00a0\u2007\u202f"})
    void omittedOrBlankPrivateMessageIsNotSent(String body) {
        assertThat(server.dispatchCommand(sender, "friend msg Target" + body)).isTrue();
        assertReply(sender, "social.msg.empty");
        assertThat(sender.nextComponentMessage()).isNull();
        assertThat(target.nextComponentMessage()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"&a", "x", "&a <red> {PLAYER}", "  Hello friend "})
    void privateMessageKeepsLiteralTextAndUsesEachRecipientsLanguage(String input) {
        assertThat(server.dispatchCommand(sender, "friend msg Target " + input)).isTrue();
        Arg prefix = Arg.text("prefix", Text.of(messages.key("social.msg.prefix")));
        var body = string("message", input.trim());
        assertReply(sender, "social.msg.sent", prefix, string("receiver", "Target"), body);
        assertReply(target, "social.msg.received", prefix, string("sender", "Sender"), body);
        assertThat(sender.nextComponentMessage()).isNull();
        assertThat(target.nextComponentMessage()).isNull();
    }

    @Test
    void consoleGetsPlayerOnlyReplyForEveryAlias() {
        var console = server.getConsoleSender();
        while (console.nextComponentMessage() != null) {
            continue;
        }
        for (String alias : new String[]{"friend", "friends", "f"}) {
            assertThat(server.dispatchCommand(console, alias + " help")).isTrue();
            assertThat(PlainTextComponentSerializer.plainText().serialize(console.nextComponentMessage()))
                .isEqualTo("This command can only be performed in GAME!");
        }
    }

    private void assertReply(PlayerMock player, String key, Arg... arguments) {
        new MessageAssertions(messages).assertMessage(player, messages.key(key), arguments);
    }

    private static void drain(PlayerMock player) {
        while (player.nextComponentMessage() != null) {
            continue;
        }
    }
}
