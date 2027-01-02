package com.ultikits.plugins.social.gui;

import com.ultikits.plugins.social.RequestNotice;
import com.ultikits.plugins.social.UltiSocial;
import com.ultikits.plugins.social.entity.BlacklistData;
import com.ultikits.plugins.social.entity.FriendRequest;
import com.ultikits.plugins.social.entity.FriendshipData;
import com.ultikits.plugins.social.service.FriendService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.beans.BeanOverrides;
import com.ultikits.ultitools.testkit.beans.ConfigureTestBeans;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.testkit.ui.TestDialogs;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static com.ultikits.ultitools.text.Arg.string;
import static org.assertj.core.api.Assertions.assertThat;

/** The request list, the request window and the private message form. */
@UltiToolsTest(UltiSocial.class)
class RequestAndMessageTest {
    private static final AtomicLong NOW = new AtomicLong();
    private static final String WIDE = "WWWWWWWWWWWWWWWW";
    @Autowired private UltiSocial module;
    @Autowired private SocialMenus menus;
    @Autowired private FriendService friends;
    @Autowired private Messages messages;
    private ServerMock server;
    private TestDialogs dialogs;
    private TestTime time;
    private PlayerMock viewer;
    private PlayerMock other;

    @ConfigureTestBeans
    static void movableClock(BeanOverrides beans) {
        beans.replace(UltiSocial.class, Clock.class, new Clock() {
            @Override public ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(ZoneId zone) { return this; }
            @Override public Instant instant() { return Instant.ofEpochMilli(NOW.get()); }
        });
    }

    @BeforeEach
    void prepare(ServerMock server, TestDialogs dialogs) {
        this.server = server;
        this.dialogs = dialogs;
        time = new TestTime(server);
        NOW.set(1_000_000);
        viewer = join("Viewer");
        other = join("Other");
        drain();
    }

    @AfterEach
    void clear() {
        friends.getConfig().setMaxFriends(50);
        friends.getConfig().setRequestTimeout(60);
        friends.getConfig().setBlockedMessage(null);
    }

    private PlayerMock join(String name) {
        var player = server.addPlayer(name);
        player.setOp(true);
        player.setLocale(Locale.US);
        return player;
    }

    private DialogSteps steps() { return new DialogSteps(dialogs, time, viewer); }

    private void command(String input) {
        assertThat(server.dispatchCommand(viewer, "friend " + input)).isTrue();
        steps().settle();
    }

    private void request() {
        assertThat(friends.sendRequest(other, viewer)).isTrue();
        drain();
    }

    private void befriend() {
        request();
        assertThat(friends.acceptRequest(viewer, other.getName())).isTrue();
        drain();
    }

    private void compose() {
        menus.openFriends(viewer);
        steps().settle();
        steps().click("open-");
        steps().click("MSG");
        time.advance(Duration.ofSeconds(1));
    }

    private void send(String text) {
        dialogs.submit(viewer, Map.of("message", text));
        steps().settle();
    }

    private void drain() {
        for (var player : List.of(viewer, other)) {
            while (player.nextComponentMessage() != null) {
                continue;
            }
        }
    }

    private void told(PlayerMock who, String key, Arg... args) {
        new MessageAssertions(messages).assertMessage(who, messages.key(key), args);
    }

    private String text(Text text) {
        return PlainTextComponentSerializer.plainText().serialize(messages.render(text, viewer));
    }

    private String page() { return String.join(" ", steps().layout().lines()); }

    private boolean areFriends() {
        return friends.menuFriends(viewer.getUniqueId()).size() == 1 && friends.menuFriends(other.getUniqueId()).size() == 1;
    }

    // Requests

    @Test
    void aRequestOnlyOpensWhenThePlayerAsksForIt() {
        assertThat(friends.sendRequest(other, viewer)).isTrue();
        steps().settle();
        assertThat(dialogs.current(viewer)).isEmpty();
        RequestNotice.assertNext(messages, viewer, "Other");
        assertThat(viewer.nextComponentMessage()).isNull();
    }

    @ParameterizedTest
    @CsvSource({"true,false", "false,false", "true,true", "false,true"})
    void theWindowFromTheListAnswersTheRequest(boolean accept, boolean plain) {
        request();
        try (var probe = new PanelProbe(menus, viewer, messages, plain)) {
            command("requests");
            if (plain) {
                dialogs.clickName(viewer, dialogs.current(viewer).orElseThrow().buttons().getFirst());
                steps().settle();
                var window = dialogs.current(viewer).orElseThrow();
                assertThat(window.body()).contains("Other", "Wants to be your friend", "60 s left");
                assertThat(window.buttons()).startsWith("Deny", "Accept");
                dialogs.clickName(viewer, accept ? "Accept" : "Deny");
                steps().settle();
            } else {
                steps().click("open-");
                assertThat(steps().layout().lines()).contains("Other", "Wants to be your friend", "60 s left");
                assertThat(steps().layout().targets().stream().filter(t -> t.clickable()).map(t -> t.key().split("-")[0]))
                    .containsExactly("DENY", "ACCEPT");
                steps().click(accept ? "ACCEPT" : "DENY");
            }
            String result = accept ? "You and Other are now friends!" : "You denied Other's friend request";
            var shown = dialogs.current(viewer).orElseThrow();
            assertThat(plain ? shown.body().toString() : page()).contains(result);
        }
        told(viewer, accept ? "social.friend.added" : "social.request.denied", string("player", "Other"));
        assertThat(viewer.nextComponentMessage()).isNull();
        if (accept) told(other, "social.friend.added", string("player", "Viewer"));
        assertThat(other.nextComponentMessage()).isNull();
        assertThat(areFriends()).isEqualTo(accept);
        assertThat(friends.getPendingRequests(viewer.getUniqueId())).isEmpty();
    }

    @Test
    void answeringOneRequestReturnsToTheOthers() {
        request();
        assertThat(friends.sendRequest(join("Third"), viewer)).isTrue();
        drain();
        command("requests Other");
        steps().click("ACCEPT");
        assertThat(page()).contains("You and Other are now friends!", "Third");
        assertThat(steps().layout().targets()).filteredOn(t -> t.key().startsWith("open-")).hasSize(1);
    }

    @Test
    void theChatButtonOfAGoneRequestOpensTheListWithTheReason() {
        command("requests Nobody");
        assertThat(page()).contains("Friend request has expired or does not exist!", "You have no pending friend requests");
        steps().click("FRIENDS");
        assertThat(dialogs.current(viewer).orElseThrow().title()).contains("Friend List");
    }

    @Test
    void theWindowClosesWhenTheRequestExpires() {
        request();
        NOW.addAndGet(58_000);
        command("requests Other");
        assertThat(page()).contains("2 s left");
        time.advanceTicks(30);
        assertThat(dialogs.current(viewer)).as("one second too early").isPresent();
        NOW.addAndGet(2_001);
        time.advanceTicks(50);
        assertThat(dialogs.current(viewer)).isEmpty();
        told(viewer, "social.request.expired");
        assertThat(viewer.nextComponentMessage()).isNull();
        assertThat(areFriends()).isFalse();
    }

    @Test
    void anExpiryDoesNotCloseAnotherPage() {
        request();
        NOW.addAndGet(58_000);
        command("requests Other");
        command("");
        NOW.addAndGet(3_000);
        time.advanceTicks(80);
        assertThat(dialogs.current(viewer).orElseThrow().title()).contains("Friend List");
        assertThat(viewer.nextComponentMessage()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"expired", "denied", "replaced", "blocked"})
    void acceptChecksTheRequestAgain(String change) {
        request();
        command("requests Other");
        switch (change) {
            case "expired" -> NOW.addAndGet(60_001);
            case "denied" -> friends.denyRequest(viewer, "Other");
            case "replaced" -> {
                friends.denyRequest(viewer, "Other");
                NOW.addAndGet(10);
                friends.sendRequest(other, viewer);
            }
            case "blocked" -> module.getDataOperator(BlacklistData.class).insert(
                BlacklistData.create(other.getUniqueId(), viewer.getUniqueId(), "Viewer"));
            default -> throw new AssertionError(change);
        }
        drain();
        steps().click("ACCEPT");
        if (change.equals("blocked")) told(viewer, "social.blocked", string("player", "Other"));
        else told(viewer, "social.request.expired");
        assertThat(viewer.nextComponentMessage()).isNull();
        assertThat(friends.menuFriends(viewer.getUniqueId())).isEmpty();
        assertThat(friends.getPendingRequests(viewer.getUniqueId())).hasSize(change.equals("replaced") ? 1 : 0);
    }

    @Test
    void openingAnExpiredCardKeepsTheListAndSaysWhy() {
        request();
        command("requests");
        NOW.addAndGet(60_001);
        steps().click("open-");
        assertThat(page()).contains("Friend request has expired or does not exist!");
        assertThat(steps().layout().targets()).noneMatch(t -> t.key().startsWith("ACCEPT"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"escape", "death", "offline", "permission", "world"})
    void onlyAnEligiblePlayerAnswers(String reason) {
        request();
        command("requests Other");
        String key = steps().key("ACCEPT");
        switch (reason) {
            case "escape" -> dialogs.close(viewer);
            case "death" -> viewer.setHealth(0);
            case "offline" -> viewer.disconnect();
            case "permission" -> viewer.setOp(false);
            case "world" -> viewer.teleport(server.addSimpleWorld("other").getSpawnLocation());
            default -> throw new AssertionError(reason);
        }
        if (dialogs.current(viewer).isPresent()) dialogs.clickKey(viewer, key);
        steps().settle();
        assertThat(friends.menuFriends(other.getUniqueId())).isEmpty();
        assertThat(friends.getPendingRequests(viewer.getUniqueId())).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "zh"})
    void aRefusedRequestStaysOpenWithTheWholeReason(String language) {
        viewer.setLocale(Locale.forLanguageTag(language));
        var wide = join(WIDE);
        module.getDataOperator(FriendshipData.class).insert(
            FriendshipData.create(wide.getUniqueId(), UUID.randomUUID(), "Somebody"));
        friends.clearCache(wide.getUniqueId());
        // The limit is lowered after the request: sending checks it as well.
        assertThat(friends.sendRequest(wide, viewer)).isTrue();
        friends.getConfig().setMaxFriends(1);
        drain();
        try (var probe = new PanelProbe(menus, viewer, messages, false)) {
            command("requests " + WIDE);
            steps().click("ACCEPT");
            String reason = text(Text.of(messages.key("social.sender.friends.full"), string("player", WIDE)));
            assertThat(page().replace(" ", "")).contains(reason.replace(" ", ""));
            assertThat(steps().key("ACCEPT")).isNotNull();
        }
        assertThat(friends.getPendingRequests(viewer.getUniqueId())).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "zh"})
    void nineWideRequestsFitOnTwoPages(String language) {
        viewer.setLocale(Locale.forLanguageTag(language));
        for (int i = 0; i < 9; i++) assertThat(friends.sendRequest(join("WWWWWWWWWWWWWWW" + i), viewer)).isTrue();
        try (var probe = new PanelProbe(menus, viewer, messages, false)) {
            command("requests");
            assertThat(steps().layout().targets()).filteredOn(t -> t.key().startsWith("open-")).hasSize(8);
            steps().click("pager.NEXT");
            steps().click("open-");
            steps().click("DENY");
            String result = text(Text.of(messages.key("social.request.denied"), string("player", "WWWWWWWWWWWWWWW8")));
            // Four rows of cards leave no space for the result bar. Cut in the header, it is whole on hover.
            var shown = new ArrayList<>(steps().layout().lines());
            steps().layout().targets().forEach(t -> shown.add(t.name()));
            assertThat(shown).contains(result);
        }
    }

    @Test
    void completionOffersPendingSenders() {
        request();
        assertThat(friends.getPendingRequests(viewer.getUniqueId())).extracting(FriendRequest::getSenderName).containsExactly("Other");
        var source = new org.mockbukkit.mockbukkit.command.CommandSourceStackMock(viewer.getLocation(), viewer, viewer);
        var dispatcher = org.mockbukkit.mockbukkit.command.brigadier.PaperCommandsMock.INSTANCE.getDispatcherInternal();
        assertThat(dispatcher.getCompletionSuggestions(dispatcher.parse("friend requests ", source)).join().getList())
            .extracting(com.mojang.brigadier.suggestion.Suggestion::getText).containsExactly("Other");
    }

    // Private messages

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void theFormSendsAndReturnsToTheProfile(boolean plain) {
        befriend();
        if (plain) {
            // A combining mark cannot be drawn, so the framework shows its plain dialogs.
            friends.setNickname(viewer.getUniqueId(), "Other", "Bi\u0301g");
            menus.openFriends(viewer);
            steps().settle();
            dialogs.clickName(viewer, dialogs.current(viewer).orElseThrow().buttons().getFirst());
            steps().settle();
            dialogs.clickName(viewer, "Message");
            steps().settle();
            time.advance(Duration.ofSeconds(1));
            assertThat(dialogs.current(viewer).orElseThrow().buttons()).contains("Back", "Send");
        } else compose();
        assertThat(dialogs.layout(viewer).isEmpty()).isEqualTo(plain);
        assertThat(dialogs.current(viewer).orElseThrow().title()).isEqualTo("Message Other");
        send("  hi <red>there &a  ");
        var prefix = Arg.text("prefix", Text.of(messages.key("social.msg.prefix")));
        told(other, "social.msg.received", prefix, string("sender", "Viewer"), string("message", "hi <red>there &a"));
        told(viewer, "social.msg.sent", prefix, string("receiver", "Other"), string("message", "hi <red>there &a"));
        assertThat(other.nextComponentMessage()).isNull();
        assertThat(viewer.nextComponentMessage()).isNull();
        var shown = dialogs.current(viewer).orElseThrow();
        assertThat(shown.body().toString()).contains("Message sent to Other");
    }

    @Test
    void theFormCannotForgeLinesOrColors() {
        befriend();
        compose();
        // The framework turns a line break away itself. The service is the gate for everything else.
        send("hi §cred\u0007\tend\u2028next");
        var prefix = Arg.text("prefix", Text.of(messages.key("social.msg.prefix")));
        told(other, "social.msg.received", prefix, string("sender", "Viewer"), string("message", "hi  cred end next"));
        assertThat(FriendService.messageBody("a\n[Server] b")).isEqualTo("a [Server] b");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\u00a0", "§"})
    void anEmptyMessageStaysInTheForm(String typed) {
        befriend();
        compose();
        send(typed);
        assertThat(page()).contains("Type a message first");
        assertThat(dialogs.current(viewer).orElseThrow().title()).isEqualTo("Message Other");
        assertThat(viewer.nextComponentMessage()).isNull();
        assertThat(other.nextComponentMessage()).isNull();
        time.advance(Duration.ofSeconds(1));
        dialogs.clickKey(viewer, "CANCEL", Map.of("message", "draft"));
        steps().settle();
        assertThat(steps().key("MSG")).isNotNull();
        assertThat(other.nextComponentMessage()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"offline", "hidden", "removed", "blocked"})
    void sendChecksTheFriendAgain(String change) {
        befriend();
        compose();
        switch (change) {
            case "offline" -> other.disconnect();
            case "hidden" -> viewer.hidePlayer(MockBukkit.createMockPlugin(), other);
            case "removed" -> friends.removeFriendByUuid(other.getUniqueId(), viewer.getUniqueId());
            case "blocked" -> module.getDataOperator(BlacklistData.class).insert(
                BlacklistData.create(other.getUniqueId(), viewer.getUniqueId(), "Viewer"));
            default -> throw new AssertionError(change);
        }
        drain();
        send("secret");
        String key = switch (change) {
            case "removed" -> "social.not.friend";
            case "blocked" -> "social.blocked";
            default -> "social.friend.not.online";
        };
        told(viewer, key, string("player", "Other"));
        assertThat(viewer.nextComponentMessage()).isNull();
        assertThat(other.nextComponentMessage()).isNull();
        assertThat(page()).contains(text(Text.of(messages.key(key), string("player", "Other"))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"death", "permission", "world"})
    void onlyAnEligiblePlayerSends(String reason) {
        befriend();
        compose();
        switch (reason) {
            case "death" -> viewer.setHealth(0);
            case "permission" -> viewer.setOp(false);
            case "world" -> viewer.teleport(server.addSimpleWorld("other").getSpawnLocation());
            default -> throw new AssertionError(reason);
        }
        if (dialogs.current(viewer).isPresent()) send("secret");
        assertThat(other.nextComponentMessage()).isNull();
    }

    @Test
    void closingTheWindowAfterSendStillSendsOnce() {
        befriend();
        compose();
        dialogs.submit(viewer, Map.of("message", "hi"));
        time.advanceTicks(1);
        if (dialogs.current(viewer).isPresent()) dialogs.close(viewer);
        steps().settle();
        var received = new ArrayList<String>();
        for (var line = other.nextComponentMessage(); line != null; line = other.nextComponentMessage()) {
            received.add(PlainTextComponentSerializer.plainText().serialize(line));
        }
        assertThat(received).containsExactly("[PM] Viewer → you: hi");
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "zh"})
    void theProfileShowsEveryWordOfALongRefusal(String language) {
        viewer.setLocale(Locale.forLanguageTag(language));
        other.disconnect();
        other = join(WIDE);
        befriend();
        try (var probe = new PanelProbe(menus, viewer, messages, false)) {
            compose();
            assertThat(dialogs.layout(viewer)).isPresent();
            module.getDataOperator(BlacklistData.class).insert(
                BlacklistData.create(other.getUniqueId(), viewer.getUniqueId(), "Viewer"));
            send("hi");
            assertThat(page().replace(" ", "")).contains(text(Text.of(messages.key("social.blocked"),
                string("player", WIDE))).replace(" ", ""));
            assertThat(steps().layout().targets()).noneMatch(t -> t.key().startsWith("MSG") || t.key().startsWith("TP"));
        }
    }
}
