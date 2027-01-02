package com.ultikits.plugins.social.gui;

import com.ultikits.plugins.social.TypingPlayer;
import com.ultikits.plugins.social.UltiSocial;
import com.ultikits.plugins.social.service.FriendService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.testkit.ui.TestDialogs;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Coordinates, colors and wording that this module shares with the other modules' request windows, forms and results. */
@UltiToolsTest(UltiSocial.class)
class SharedStyleTest {
    private static final String WIDE = "WWWWWWWWWWWWWWWW";
    @Autowired private SocialMenus menus;
    @Autowired private FriendService friends;
    @Autowired private Messages messages;
    private ServerMock server;
    private TestDialogs dialogs;
    private DialogSteps steps;
    private PlayerMock viewer;
    private PlayerMock other;

    @BeforeEach
    void prepare(ServerMock server, TestDialogs dialogs) {
        this.server = server;
        this.dialogs = dialogs;
        viewer = join("Viewer");
        other = join("Other");
        steps = new DialogSteps(dialogs, new TestTime(server), viewer);
        while (viewer.nextComponentMessage() != null) {
            continue;
        }
    }

    private PlayerMock join(String name) {
        return TypingPlayer.join(server, name);
    }

    private void befriend(PlayerMock friend) {
        assertThat(friends.sendRequest(friend, viewer)).isTrue();
        assertThat(friends.acceptRequest(viewer, friend.getName())).isTrue();
    }

    private PanelProbe probe(boolean plain) { return new PanelProbe(menus, viewer, messages, plain); }

    private static String plain(Component text) { return PlainTextComponentSerializer.plainText().serialize(text); }

    @ParameterizedTest
    @CsvSource({"en,Wants to be your friend", "zh,想和你成为好友"})
    void theRequestWindowHasTheSharedCoordinates(String language, String wish) {
        viewer.setLocale(Locale.forLanguageTag(language));
        friends.sendRequest(other, viewer);
        try (var probe = probe(false)) {
            menus.openRequest(viewer, "Other");
            steps.settle();
            var page = probe.drawn();
            assertThat(page.height()).isEqualTo(108);
            assertThat(page.parts()).contains("rect 0,0 288x26 48334e", "rect 0,29 288x47 352e44",
                "rect 12,42 24x24 57647d", "rect 13,43 22x22 0e1321", "head 16,46",
                "text 44,43 MEDIUM fff9ee Other", "text 44,56 SMALL c0c9df " + wish, "key 0,88 DENY", "key 147,88 ACCEPT");
            // Two lines on the card: the name and the wish.
            assertThat(page.parts()).filteredOn(part -> part.matches("text \\d+,(29|[3-6]\\d|7[0-5]) .*")).hasSize(2);
        }
    }

    @Test
    void aRefusedAnswerGetsABarAboveTheButtons() {
        friends.sendRequest(other, viewer);
        friends.getConfig().setMaxFriends(0);
        try (var probe = probe(false)) {
            menus.openRequest(viewer, "Other");
            steps.settle();
            steps.click("ACCEPT");
            assertThat(probe.drawn().parts()).contains("rect 0,0 288x26 48334e", "rect 0,80 288x14 4a2a35",
                "text 8,84 SMALL ffa39b You have reached the maximum number of friends!", "key 0,98 DENY", "head 16,46");
        } finally {
            friends.getConfig().setMaxFriends(50);
        }
    }

    @Test
    void thePlainRequestWindowPutsTheAnswersSideBySide() {
        friends.sendRequest(other, viewer);
        try (var probe = probe(true)) {
            menus.openRequest(viewer, "Other");
            steps.settle();
            assertThat(probe.drawn().plain().columns()).isEqualTo(2);
            assertThat(dialogs.current(viewer).orElseThrow().buttons()).containsExactly("Deny", "Accept", "Leave");
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "en|Other wants to be your friend (60s left) [View request]|Open the request, or type /friend accept Other",
        "zh|Other 想和你成为好友（还剩 60 秒） [查看请求]|打开请求，也可以输入 /friend accept Other 接受"})
    void theChatLineIsShortAndTheCommandIsInTheHoverText(String language, String line, String hint) {
        viewer.setLocale(Locale.forLanguageTag(language));
        friends.sendRequest(other, viewer);
        var message = viewer.nextComponentMessage();
        assertThat(plain(message)).isEqualTo(line);
        var button = button(message);
        assertThat(button.color()).isEqualTo(NamedTextColor.AQUA);
        assertThat(button.hoverEvent().action()).isEqualTo(HoverEvent.Action.SHOW_TEXT);
        assertThat(plain((Component) button.hoverEvent().value())).isEqualTo(hint);
    }

    @Test
    void theProfileShowsResultsInABarFourPixelsBelowTheCard() {
        befriend(other);
        try (var probe = probe(false)) {
            menus.openFriends(viewer);
            steps.settle();
            steps.click("open-");
            // Nothing to report: the released page stays as it is.
            assertThat(probe.drawn().height()).isEqualTo(144);
            assertThat(probe.drawn().parts()).contains("rect 0,32 288x48 352e44", "key 0,94 STAR", "key 0,121 BACK");
            steps.click("MSG");
            steps.time().advance(Duration.ofSeconds(1));
            dialogs.submit(viewer, Map.of("message", "hi"));
            steps.settle();
            assertThat(probe.drawn().parts()).contains("rect 0,32 288x48 352e44", "rect 0,84 288x14 48334e",
                "text 8,88 SMALL 91edb4 Message sent to Other", "key 0,102 STAR", "key 0,129 BACK");
            other.disconnect();
            steps.click("BACK");
            steps.click("open-");
            assertThat(probe.drawn().parts()).contains("rect 0,84 288x14 48334e",
                "text 8,88 SMALL c0c9df You can send a message once they are online", "key 0,102 STAR");
        }
    }

    /** At 1280x720 and scale 3 a plain page shows 174 pixels: 27 for a line of text, 22 for a row of buttons. */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void everyPlainProfileButtonIsInViewWithoutScrolling(boolean nickname) {
        befriend(other);
        if (nickname) friends.setNickname(viewer.getUniqueId(), "Other", "Buddy");
        try (var probe = probe(true)) {
            menus.openFriends(viewer);
            steps.settle();
            dialogs.clickName(viewer, dialogs.current(viewer).orElseThrow().buttons().getFirst());
            steps.settle();
            dialogs.clickName(viewer, "Message");
            steps.settle();
            steps.time().advance(Duration.ofSeconds(1));
            assertThat(dialogs.current(viewer).orElseThrow().buttons()).endsWith("Leave").doesNotContain("Cancel");
            dialogs.submit(viewer, Map.of("message", "hi"));
            steps.settle();
            var shown = dialogs.current(viewer).orElseThrow();
            assertThat(shown.body()).hasSize(3).contains("● Online · World: world · Mode: Survival", "Message sent to Other");
            assertThat(shown.buttons()).containsExactly("Back", "Favorite", "Message", "Remove friend", "Teleport", "Block", "Leave");
            var page = probe.drawn().plain();
            int rows = Math.ceilDiv(page.options().size(), page.columns());
            assertThat(shown.body().size() * 27 + rows * 22).isLessThanOrEqualTo(174);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2})
    void requestCardsLookLikeTheCardsOfOnlineFriends(int count) {
        var guests = List.of(other, join("Third")).subList(0, count);
        try (var probe = probe(false)) {
            guests.forEach(guest -> friends.sendRequest(guest, viewer));
            menus.openRequests(viewer);
            steps.settle();
            var requests = probe.drawn();
            guests.forEach(guest -> friends.acceptRequest(viewer, guest.getName()));
            menus.openFriends(viewer);
            steps.settle();
            var list = probe.drawn();
            String card = count == 1 ? "rect 0,33 288x47 " : "rect 0,32 142x24 ";
            assertThat(requests.parts()).contains(card + "332f45", "rect 0,0 288x26 48334e");
            // The head decides how far the framework moves the page down, and with it where the header is.
            assertThat(heads(requests)).isEqualTo(heads(list)).hasSize(count);
            if (count == 2) assertThat(list.parts()).contains(card + "332f45");
        }
    }

    @ParameterizedTest
    @CsvSource({"requests,1", "requests,2", "requests,6", "requests,8", "friends,1", "friends,2", "friends,8", "blocks,1", "blocks,2", "blocks,8"})
    void headsAreCenteredInTheirCards(String screen, int count) {
        for (int i = 0; i < count; i++) {
            var guest = join("Guest" + i);
            if (screen.equals("blocks")) friends.addToBlacklist(viewer, guest, null);
            else friends.sendRequest(guest, viewer);
            if (screen.equals("friends")) friends.acceptRequest(viewer, guest.getName());
        }
        try (var probe = probe(false)) {
            switch (screen) {
                case "requests" -> menus.openRequests(viewer);
                case "friends" -> menus.openFriends(viewer);
                default -> menus.openBlacklist(viewer);
            }
            steps.settle();
            int top = 0, bottom = 0, heads = 0;
            for (String part : probe.drawn().parts()) {
                var at = part.split("[ ,x]");
                if (top < 0) {
                    top = Integer.parseInt(at[2]);
                    bottom = top + Integer.parseInt(at[4]);
                }
                if (part.startsWith("key ")) {
                    // The next line is the card.
                    if (part.endsWith(" open")) top = -1;
                    else assertThat(Integer.parseInt(at[2])).isGreaterThanOrEqualTo(bottom);
                }
                if (part.startsWith("head")) {
                    int y = Integer.parseInt(at[2]);
                    assertThat(Math.abs(2 * (y + 8) - top - bottom)).isLessThanOrEqualTo(1);
                    // The head is the middle eight pixels of its icon. A full page cannot move it to a text row.
                    if (count > 6) assertThat((y + 4) % 9).isEqualTo(8);
                    heads++;
                }
            }
            assertThat(heads).isEqualTo(count);
        }
    }

    private static Component button(Component message) {
        if (message.clickEvent() != null) return message;
        return message.children().stream().map(SharedStyleTest::button).filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    private static List<String> heads(Drawn page) { return page.parts().stream().filter(part -> part.startsWith("head")).toList(); }

    @ParameterizedTest
    @CsvSource({"1,84,125", "2,60,144", "4,87,144", "6,114,155"})
    void aListKeepsItsHeaderAndCountsNextToAResult(int rest, int bar, int height) {
        for (int i = 0; i <= rest; i++) friends.sendRequest(join("Guest" + i), viewer);
        try (var probe = probe(false)) {
            menus.openRequest(viewer, "Guest0");
            steps.settle();
            steps.click("DENY");
            var page = probe.drawn();
            assertThat(page.height()).isEqualTo(height);
            assertThat(page.parts()).contains("rect 0," + bar + " 288x14 48334e",
                "text 8," + (bar + 4) + " SMALL 91edb4 You denied Guest0's friend request", "key 0," + (height - 23) + " FRIENDS");
            assertThat(page.parts()).anyMatch(part -> part.endsWith("TITLE fff9ee Friend requests"))
                .anyMatch(part -> part.endsWith("ffb7c9 " + rest + " pending"));
        }
    }

    @Test
    void aLongResultOnAFullPageIsCutButWholeOnHover() {
        for (int i = 0; i < 9; i++) friends.sendRequest(join(WIDE.substring(1) + i), viewer);
        try (var probe = probe(false)) {
            menus.openRequest(viewer, WIDE.substring(1) + 8);
            steps.settle();
            steps.click("DENY");
            assertThat(steps.layout().lines()).contains("Friend requests");
            assertThat(steps.layout().targets()).anyMatch(target ->
                target.name().equals("You denied " + WIDE.substring(1) + "8's friend request"));
        }
    }

    @Test
    void backBelowTheFormIsDrawnLikeTheOtherQuietButtons() {
        befriend(other);
        try (var probe = probe(false)) {
            menus.openFriends(viewer);
            steps.settle();
            steps.click("open-");
            steps.click("MSG");
            steps.time().advance(Duration.ofSeconds(1));
            assertThat(probe.drawn().below()).satisfiesExactly(
                key -> assertThat(key).startsWith("key 0,0"),
                shadow -> assertThat(shadow).isEqualTo("rect 0,0 278x15 0d1120"),
                face -> assertThat(face).isEqualTo("rect 0,0 278x13 38435c"),
                light -> assertThat(light).isEqualTo("rect 2,0 274x1 57647d"),
                edge -> assertThat(edge).isEqualTo("rect 1,12 276x1 283041"),
                text -> assertThat(text).matches("text \\d+,3 BODY fff9ee Back"));
        }
    }
}
