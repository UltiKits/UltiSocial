package com.ultikits.plugins.social;

import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/** The one chat line that announces a friend request, with the button that opens it. */
public final class RequestNotice {
    private RequestNotice() {
    }

    public static void assertNext(Messages messages, PlayerMock recipient, String sender) {
        assertNext(messages, recipient, sender,
            Text.of(messages.key("social.request.received"), Arg.string("player", sender)));
    }

    public static void assertNext(Messages messages, PlayerMock recipient, String sender, Text message) {
        new MessageAssertions(messages).assertMessage(recipient, messages.key("social.request.notice"),
            Arg.text("message", message), Arg.number("seconds", 60),
            Arg.component("view", messages.render(messages.key("social.request.view"), recipient)
                .clickEvent(ClickEvent.runCommand("/friend requests " + sender))
                .hoverEvent(HoverEvent.showText(messages.render(messages.key("social.request.hint"), recipient,
                    Arg.string("player", sender))))));
    }
}
