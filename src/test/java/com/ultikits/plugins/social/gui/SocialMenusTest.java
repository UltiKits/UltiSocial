package com.ultikits.plugins.social.gui;

import com.ultikits.plugins.social.UltiSocial;
import com.ultikits.ultitools.testkit.ui.TestDialogs;
import com.ultikits.plugins.social.entity.BlacklistData;
import com.ultikits.plugins.social.entity.FriendshipData;
import com.ultikits.plugins.social.service.FriendService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.beans.BeanOverrides;
import com.ultikits.ultitools.testkit.beans.ConfigureTestBeans;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Messages;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.UUID;

import static com.ultikits.ultitools.text.Arg.number;
import static com.ultikits.ultitools.text.Arg.string;
import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(value = UltiSocial.class, config = @ConfigOverride(
    module = UltiSocial.class, entity = com.ultikits.plugins.social.config.SocialConfig.class,
    key = "max_friends", value = "150"))
class SocialMenusTest {
    @Autowired private UltiSocial module;
    @Autowired private SocialMenus menus;
    @Autowired private FriendService friends;
    @Autowired private Messages messages;
    private ServerMock server;
    private PlayerMock viewer;
    private TestTime time;
    private TestDialogs dialogs;

    @ConfigureTestBeans
    static void freezeClock(BeanOverrides beans) {
        beans.replace(UltiSocial.class, Clock.class, Clock.fixed(Instant.EPOCH, ZoneOffset.UTC));
    }

    @BeforeEach
    void prepare(ServerMock server, TestDialogs dialogs) {
        this.server = server;
        this.dialogs = dialogs;
        time = new TestTime(server);
        viewer = server.addPlayer("Viewer");
        viewer.setOp(true);
        viewer.setLocale(Locale.US);
        drain();
    }

    private DialogSteps steps() { return new DialogSteps(dialogs, time, viewer); }

    private void open() {
        menus.openFriends(viewer);
        steps().settle();
        steps().click("open-");
    }

    @Test void storageFailureReportsToPlayerAndLog() throws Exception {
        var field = FriendService.class.getDeclaredField("dataOperator");
        field.setAccessible(true);
        var operator = field.get(friends);
        var broken = org.mockito.Mockito.mock(com.ultikits.ultitools.interfaces.DataOperator.class);
        var failure = new com.ultikits.ultitools.exceptions.DataAccessException(
            com.ultikits.ultitools.exceptions.ErrorCode.DATA_OPERATION_FAILED, "storage-down");
        org.mockito.Mockito.when(broken.query()).thenThrow(failure);
        var logged = new java.util.concurrent.atomic.AtomicReference<Throwable>();
        var handler = new java.util.logging.Handler() {
            public void publish(java.util.logging.LogRecord record) {
                if (record.getThrown() != null) logged.set(record.getThrown());
            }
            public void flush() {}
            public void close() {}
        };
        var logger = server.getPluginManager().getPlugin("UltiTools").getLogger();
        logger.addHandler(handler);
        field.set(friends, broken);
        try {
            menus.openFriends(viewer);
            steps().settle();
            assertThat(viewer.nextComponentMessage()).isNotNull();
            assertThat(logged.get()).isSameAs(failure);
        } finally {
            field.set(friends, operator);
            logger.removeHandler(handler);
        }
    }

    @Test void decoratedTextStaysOnThePanelWithoutPageControls() {
        var row = FriendshipData.create(viewer.getUniqueId(), UUID.randomUUID(), "Friend");
        row.setNickname("&e&nNice\n&oName§m");
        module.getDataOperator(FriendshipData.class).insert(row);
        menus.openFriends(viewer);
        steps().settle();
        assertThat(steps().layout().lines().toString()).contains("Nice Name").doesNotContain("&n", "§m", "item.minecraft.", "block.minecraft.");
        assertThat(steps().layout().targets()).hasSize(2);
        steps().click("open-");
        assertThat(dialogs.current(viewer).orElseThrow().title()).contains("Nice Name");
    }

    @Test void longBlockReasonWrapsAtWordsAndKeepsItsOriginalHint() {
        String reason = "&nFirst\n" + "blueberries ".repeat(11) + "last";
        module.getDataOperator(BlacklistData.class).insert(
            BlacklistData.create(viewer.getUniqueId(), UUID.randomUUID(), "Blocked", reason, 1L));
        menus.openBlacklist(viewer);
        steps().settle();
        steps().click("open-");
        var lines = steps().layout().lines();
        assertThat(lines).anyMatch(line -> line.startsWith("blueberries"));
        assertThat(String.join(" ", lines)).contains("First " + reason.substring(8)).doesNotContain("&n");
        assertThat(steps().layout().targets().toString()).contains("&nFirst");
    }

    @Test void longReasonPagesDoNotChangeTheListPage() {
        String reason = "first " + "blueberries ".repeat(36) + "last";
        module.getDataOperator(BlacklistData.class).insert(
            BlacklistData.create(viewer.getUniqueId(), UUID.randomUUID(), "Blocked", reason, 1L));
        try (var probe = new PanelProbe(menus, viewer, messages, false)) {
            menus.openBlacklist(viewer);
            steps().settle();
            steps().click("open-");
            assertThat(steps().layout().lines().toString()).contains("first").doesNotContain("last");
            steps().click("pager.NEXT");
            assertThat(steps().layout().lines().toString()).contains("last");
            steps().click("pager.PREVIOUS");
            assertThat(steps().layout().lines().toString()).contains("first");
            steps().click("BACK");
            assertThat(steps().layout().targets()).noneMatch(t -> t.clickable() && t.key().startsWith("pager"));
        }
    }

    @Test void opensDialog() {
        menus.openFriends(viewer);
        steps().settle();
        assertThat(dialogs.layout(viewer)).isPresent();
    }

    @ParameterizedTest
    @ValueSource(strings = {"offline-before-click", "offline-after-click", "removed-before-click", "removed-after-click",
        "viewer-blocks", "target-blocks", "unrelated-block", "unchanged"})
    void teleportRevalidatesCurrentTargetAndBothStorageDirections(String change) {
        PlayerMock target = linkedTarget();
        target.teleport(target.getLocation().add(5, 0, 0));
        var start = viewer.getLocation();
        open();
        time.advanceTicks(1);
        if (change.equals("offline-before-click")) target.disconnect();
        if (change.equals("removed-before-click")) deletePair(target);
        drain();
        dialogs.clickKey(viewer, steps().key("TP"));
        time.advanceTicks(1);
        if (change.equals("offline-after-click")) {
            target.disconnect();
            drain();
        }
        if (change.equals("removed-after-click")) deletePair(target);
        if (change.equals("viewer-blocks")) storeBlock(viewer, target);
        if (change.equals("target-blocks")) storeBlock(target, viewer);
        if (change.equals("unrelated-block")) storeBlock(target, server.addPlayer("Unrelated"));
        steps().settle();
        var replies = new MessageAssertions(messages);
        if (change.equals("unchanged") || change.equals("unrelated-block")) {
            assertThat(viewer.getLocation()).isEqualTo(target.getLocation());
            assertThat(friends.canTeleport(viewer.getUniqueId())).isFalse();
            replies.assertMessage(viewer, messages.key("social.tp.success"), string("player", "Target"));
        } else {
            assertThat(viewer.getLocation()).isEqualTo(start);
            assertThat(friends.canTeleport(viewer.getUniqueId())).isTrue();
            var key = change.startsWith("offline") ? "social.friend.not.online"
                : change.startsWith("removed") ? "social.not.friend" : "social.blocked";
            replies.assertMessage(viewer, messages.key(key), string("player", "Target"));
        }
        assertThat(dialogs.current(viewer)).isEmpty();
        assertThat(viewer.nextComponentMessage()).isNull();
    }

    @ParameterizedTest
    @CsvSource({"command,false", "menu,false", "bukkit,false", "command,true", "menu,true"})
    void cancelledTeleportAllowsImmediateRetry(String source, boolean relocate) throws ReflectiveOperationException {
        if (!source.equals("bukkit")) {
            checkCancelledTeleport(source, relocate);
            return;
        }
        var service = SocialMenus.class.getDeclaredField("teleportService");
        service.setAccessible(true);
        var original = service.get(menus);
        try {
            service.set(menus, null);
            checkCancelledTeleport(source, relocate);
        } finally {
            service.set(menus, original);
        }
    }

    private void checkCancelledTeleport(String source, boolean relocate) {
        var target = linkedTarget();
        target.teleport(target.getLocation().add(6, 0, 0));
        var start = viewer.getLocation();
        var safeLocation = start.clone().add(0, 0, 8);
        server.getPluginManager().registerEvents(new Listener() {
            private boolean first = true;

            @EventHandler
            public void cancelFirst(PlayerTeleportEvent event) {
                if (first && event.getPlayer().equals(viewer)) {
                    first = false;
                    event.setCancelled(true);
                    if (relocate) viewer.teleport(safeLocation);
                }
            }
        }, MockBukkit.createMockPlugin());

        attemptTeleport(source);
        assertThat(viewer.getLocation()).isEqualTo(relocate ? safeLocation : start);
        assertThat(friends.getRemainingCooldown(viewer.getUniqueId())).isZero();
        assertThat(viewer.nextComponentMessage()).isNull();

        attemptTeleport(source);
        assertThat(viewer.getLocation()).isEqualTo(target.getLocation());
        assertThat(friends.getRemainingCooldown(viewer.getUniqueId())).isEqualTo(30);
        new MessageAssertions(messages).assertMessage(viewer, messages.key("social.tp.success"), string("player", "Target"));
        assertThat(viewer.nextComponentMessage()).isNull();
    }

    private void attemptTeleport(String source) {
        if (source.equals("command")) {
            assertThat(server.dispatchCommand(viewer, "friend tp Target")).isTrue();
        } else {
            open();
            time.advanceTicks(1);
            dialogs.clickKey(viewer, steps().key("TP"));
        }
        steps().settle();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void duplicateRemoveClicksOnlyConfirmOnceAndDeleteEveryPairRow(boolean online) {
        PlayerMock target = linkedTarget();
        var rows = module.getDataOperator(FriendshipData.class);
        rows.insert(FriendshipData.create(viewer.getUniqueId(), target.getUniqueId(), target.getName()));
        friends.clearCache(viewer.getUniqueId());
        if (!online) target.disconnect();
        drain();
        open();
        steps().click("REMOVE");
        assertThat(steps().layout().targets().stream().filter(t -> t.clickable()).findFirst().orElseThrow().key()).startsWith("CANCEL");
        assertThat(rows.query().where("player_uuid").eq(viewer.getUniqueId().toString()).list()).hasSize(2);
        dialogs.clickKey(viewer, steps().key("confirm-"));
        if (dialogs.current(viewer).isPresent()) dialogs.clickKey(viewer, steps().key("confirm-"));
        steps().settle();
        var assertions = new MessageAssertions(messages);
        assertions.assertMessage(viewer, messages.key("social.friend.removed"), string("player", "Target"));
        assertThat(viewer.nextComponentMessage()).isNull();
        assertThat(rows.query().where("player_uuid").eq(viewer.getUniqueId().toString()).list()).isEmpty();
        assertThat(rows.query().where("player_uuid").eq(target.getUniqueId().toString()).list()).isEmpty();
        assertThat(friends.removeFriend(viewer, "Target")).isFalse();
        assertions.assertMessage(viewer, messages.key("social.not.friend"), string("player", "Target"));
    }

    @Test
    void stockRequestMessagesFollowEachRecipientInsteadOfTheConfigLanguage() {
        PlayerMock requester = server.addPlayer("Requester");
        requester.setLocale(Locale.SIMPLIFIED_CHINESE);
        drain();
        assertThat(friends.sendRequest(requester, viewer)).isTrue();
        new MessageAssertions(messages).assertMessage(requester, messages.key("social.request.sent"), string("player", "Viewer"));
        com.ultikits.plugins.social.RequestNotice.assertNext(messages, viewer, "Requester");
    }

    @ParameterizedTest
    @CsvSource({"en,false","zh,false","en,true","zh,true"})
    void fullPagesFitAndKeepTheLastPageOnBack(String language, boolean blocks) {
        viewer.setLocale(Locale.forLanguageTag(language));
        var owner = viewer.getUniqueId();
        for (int i = 0; i < 9; i++) {
            String name = "WWWWWWWWWWWWWWW" + i;
            if (blocks) module.getDataOperator(BlacklistData.class).insert(
                BlacklistData.create(owner, UUID.randomUUID(), name, "<red>reason", i + 1L));
            else {
                var row = FriendshipData.create(owner, server.addPlayer(name).getUniqueId(), name);
                row.setFavorite(true);
                row.setNickname("WWWWWWWWWWWWWWWW");
                module.getDataOperator(FriendshipData.class).insert(row);
            }
        }
        try (var probe = new PanelProbe(menus, viewer, messages, false)) {
            if (blocks) menus.openBlacklist(viewer);
            else {
                assertThat(friends.sendRequest(server.addPlayer("Request"), viewer)).isTrue();
                menus.openFriends(viewer);
            }
            steps().settle();
            assertThat(steps().layout().targets().stream().filter(t -> t.clickable() && t.key().startsWith("open-"))).hasSize(8);
            steps().click("pager.NEXT");
            String key = steps().key("open-");
            steps().click(key);
            if (blocks) assertThat(steps().layout().lines().toString()).contains("<red>reason");
            steps().click("BACK");
            assertThat(steps().key("open-")).isEqualTo(key);
            steps().click(key);
            if (blocks) steps().click("UNBLOCK");
            else {
                steps().click("REMOVE");
                assertThat(steps().layout().targets().stream().filter(t -> t.clickable()).findFirst().orElseThrow().key()).startsWith("CANCEL");
                steps().answer(true);
            }
            assertThat(steps().layout().targets().stream().filter(t -> t.clickable() && t.key().startsWith("open-"))).hasSize(8);
            assertThat(steps().layout().targets().toString()).doesNotContain(key);
        }
    }

    /**
     * The framework shows a plain dialog when the finished page exceeds 262,144 bytes. That size is not public, so this
     * limits its two sources. At the limits below the finished page has about 163,000 bytes with the stock texts, and
     * about 215,000 with 100 more Chinese characters in every text.
     */
    @ParameterizedTest
    @ValueSource(strings = {"en", "zh"})
    void theFullestFriendListStaysWellBelowTheSizeLimit(String language) {
        viewer.setLocale(Locale.forLanguageTag(language));
        for (int i = 10; i < 30; i++) {
            String name = "WWWWWWWWWWWWWW" + i;
            var row = FriendshipData.create(viewer.getUniqueId(), server.addPlayer(name).getUniqueId(), name);
            row.setFavorite(true);
            row.setNickname("WWWWWWWWWWWWWWWW");
            module.getDataOperator(FriendshipData.class).insert(row);
        }
        assertThat(friends.sendRequest(server.addPlayer("Request"), viewer)).isTrue();
        try (var probe = new PanelProbe(menus, viewer, messages, false)) {
            menus.openFriends(viewer);
            steps().settle();
            steps().click("pager.NEXT");
            var keys = steps().layout().targets().stream().filter(t -> t.clickable()).map(t -> t.key()).toList();
            assertThat(keys).filteredOn(key -> key.startsWith("open-")).hasSize(8);
            assertThat(keys).contains("ADD", "requests", "pager.PREVIOUS", "pager.NEXT");
            assertThat(probe.pageBytes()).isBetween(100_000, 122_880);
            assertThat(probe.hintBytes()).isBetween(1, 3_200);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"escape","no","death","offline","permission","world","replaced"})
    void removalRequiresCurrentConsent(String reason) {
        var target = linkedTarget();
        open();
        steps().click("REMOVE");
        assertThat(steps().layout().targets().stream().filter(t -> t.clickable()).findFirst().orElseThrow().key()).startsWith("CANCEL");
        switch (reason) {
            case "escape" -> dialogs.close(viewer);
            case "no" -> steps().answer(false);
            case "death" -> viewer.setHealth(0);
            case "offline" -> viewer.disconnect();
            case "world" -> viewer.teleport(server.addSimpleWorld("other").getSpawnLocation());
            case "permission" -> viewer.setOp(false);
            case "replaced" -> {
                deletePair(target);
                module.getDataOperator(FriendshipData.class).insert(
                    FriendshipData.create(viewer.getUniqueId(), target.getUniqueId(), "Replacement"));
            }
        }
        if (!reason.equals("escape") && !reason.equals("no") && dialogs.current(viewer).isPresent()) dialogs.clickKey(viewer, steps().key("confirm-"));
        steps().settle();
        assertThat(friends.menuFriends(viewer.getUniqueId())).hasSize(1);
        assertThat(friends.menuFriends(target.getUniqueId())).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void requestIsCheckedAgain(boolean expired) {
        assertThat(friends.sendRequest(server.addPlayer("Requester"), viewer)).isTrue();
        menus.openFriends(viewer);
        steps().settle();
        if (expired) assertThat(friends.denyRequest(viewer, "Requester")).isTrue();
        drain();
        steps().click("requests");
        if (expired) {
            assertThat(steps().layout().lines()).contains("You have no pending friend requests");
            assertThat(steps().layout().targets()).noneMatch(t -> t.key().startsWith("open-"));
        } else {
            assertThat(steps().layout().targets().toString()).contains("Requester");
        }
        assertThat(viewer.nextComponentMessage()).isNull();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void disabledAndCooldownTeleportKeepTheMenuOpen(boolean enabled) {
        var target = linkedTarget();
        target.teleport(target.getLocation().add(8, 0, 0));
        var before = viewer.getLocation();
        friends.getConfig().setTpToFriendEnabled(enabled);
        if (enabled) friends.setTpCooldown(viewer.getUniqueId());
        try {
            open();
            assertThat(steps().layout().targets().stream().anyMatch(t -> t.name().equals("Teleport"))).isEqualTo(enabled);
            if (enabled) {
                steps().click("TP");
                new MessageAssertions(messages).assertMessage(viewer, messages.key("social.tp.cooldown"), number("seconds", 30));
                assertThat(steps().layout().lines().toString()).contains("30");
            } else assertThat(friends.canTeleport(viewer.getUniqueId())).isTrue();
            assertThat(dialogs.current(viewer)).isPresent();
            assertThat(viewer.getLocation()).isEqualTo(before);
            assertThat(viewer.nextComponentMessage()).isNull();
        } finally {
            friends.getConfig().setTpToFriendEnabled(true);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void sameNameActionsUseUuid(boolean blocks) {
        var owner = viewer.getUniqueId();
        var first = UUID.randomUUID();
        var second = UUID.randomUUID();
        for (var id : java.util.List.of(first, second)) {
            if (blocks) module.getDataOperator(BlacklistData.class).insert(BlacklistData.create(owner, id, "Shared"));
            else module.getDataOperator(FriendshipData.class).insert(FriendshipData.create(owner, id, "Shared"));
        }
        if (blocks) menus.openBlacklist(viewer);
        else menus.openFriends(viewer);
        steps().settle();
        steps().click("open-" + second);
        if (blocks) {
            steps().click("UNBLOCK");
            assertThat(friends.getBlacklist(owner)).extracting(BlacklistData::getBlockedUuid).containsExactly(first.toString());
            assertThat(dialogs.current(viewer).orElseThrow().title()).contains("(1)");
            steps().click("FRIENDS");
            assertThat(dialogs.current(viewer).orElseThrow().title()).contains("Friend List");
        } else {
            steps().click("STAR");
            assertThat(friends.getFriends(owner)).filteredOn(FriendshipData::isFavorite)
                .extracting(FriendshipData::getFriendUuid).containsExactly(second.toString());
            assertThat(steps().layout().targets().toString()).contains("★ Shared");
        }
    }

    // TestDialogs always prefers panels. Present the public fallback through the same page reducer.
    @ParameterizedTest
    @ValueSource(strings = {"Buddy", "0123456789012345678901234567890123456789"})
    void plainProfileKeepsNicknameInBody(String nickname) {
        String player = "Abcdefghijklmnop";
        var row = FriendshipData.create(viewer.getUniqueId(), UUID.randomUUID(), player);
        row.setNickname(nickname);
        row.setFavorite(true);
        module.getDataOperator(FriendshipData.class).insert(row);
        try (var probe = new PanelProbe(menus, viewer, messages, true)) {
            menus.openFriends(viewer);
            steps().settle();
            plainClick(dialogs.current(viewer).orElseThrow().buttons().getFirst());
            var profile = dialogs.current(viewer).orElseThrow();
            assertThat(profile.title()).hasSizeLessThanOrEqualTo(30).contains(player);
            assertThat(profile.body().toString()).contains(nickname, "★");
        }
    }

    @Test
    void customTitleKeepsItsColorAndCounts() {
        var title = com.ultikits.plugins.social.config.ConfigTextDefaults.GUI_TITLE
            .title(messages, "&bViewing {COUNT}/{MAX}", 2, 50);
        assertThat(messages.render(title, viewer)).isEqualTo(net.kyori.adventure.text.Component.text(
            "Viewing 2/50", net.kyori.adventure.text.format.NamedTextColor.AQUA));
    }

    @ParameterizedTest
    @ValueSource(strings = {"en-US", "zh-CN", "fr-FR"})
    void plainListColors(String locale) {
        viewer.setLocale(Locale.forLanguageTag(locale));
        for (int i = 0; i < 9; i++) {
            var row = FriendshipData.create(viewer.getUniqueId(), UUID.randomUUID(), "Friend" + i);
            row.setNickname("Alias" + i);
            row.setFavorite(true);
            module.getDataOperator(FriendshipData.class).insert(row);
        }
        try (var probe = new PanelProbe(menus, viewer, messages, true)) {
            menus.openFriends(viewer);
            steps().settle();
            assertThat(dialogs.current(viewer).orElseThrow().buttons()).hasSizeGreaterThanOrEqualTo(9);
        }
    }

    @Test
    void fallbackKeepsCustomBackLabelAndColor() throws Exception {
        var dir = server.getPluginManager().getPlugin("UltiTools").getDataFolder().toPath()
            .resolve("pluginConfig/UltiSocial/messages");
        java.nio.file.Files.createDirectories(dir);
        var file = dir.resolve("en.yml");
        var original = java.nio.file.Files.exists(file) ? java.nio.file.Files.readAllBytes(file) : null;
        try {
            java.nio.file.Files.writeString(file, "social.gui.back: '<aqua>Home'\n");
            assertThat(server.dispatchCommand(server.getConsoleSender(), "ul reload UltiSocial")).isTrue();
            viewer.setLocale(Locale.FRANCE);
            var back = messages.text("social.gui.back");
            var expected = net.kyori.adventure.text.Component.text("Home", net.kyori.adventure.text.format.NamedTextColor.AQUA);
            for (int i = 0; i < 30 && !messages.render(back, viewer).equals(expected); i++) steps().settle();
            assertThat(messages.render(menus.dialog(viewer, back), viewer)).isEqualTo(expected);
        } finally {
            if (original == null) java.nio.file.Files.deleteIfExists(file);
            else java.nio.file.Files.write(file, original);
        }
    }

    @Test
    void plainRemovalResultIsWhiteWhileChatStaysRed() {
        linkedTarget();
        module.getDataOperator(FriendshipData.class).insert(
            FriendshipData.create(viewer.getUniqueId(), UUID.randomUUID(), "Other"));
        try (var probe = new PanelProbe(menus, viewer, messages, true)) {
            menus.openFriends(viewer);
            steps().settle();
            plainClick(dialogs.current(viewer).orElseThrow().buttons().stream()
                .filter(name -> name.contains("Target")).findFirst().orElseThrow());
            plainClick("Remove friend");
            plainClick("Remove friend");
            assertThat(dialogs.current(viewer).orElseThrow().body().toString()).contains("removed Target");
            new MessageAssertions(messages).assertMessage(viewer, messages.key("social.friend.removed"), string("player", "Target"));
        }
    }

    @Test
    void plainCooldownResultIsWhiteWhileChatStaysRed() {
        linkedTarget();
        friends.setTpCooldown(viewer.getUniqueId());
        try (var probe = new PanelProbe(menus, viewer, messages, true)) {
            menus.openFriends(viewer);
            steps().settle();
            plainClick(dialogs.current(viewer).orElseThrow().buttons().getFirst());
            plainClick("Teleport");
            assertThat(dialogs.current(viewer).orElseThrow().body().toString()).contains("30");
            new MessageAssertions(messages).assertMessage(viewer, messages.key("social.tp.cooldown"), number("seconds", 30));
        }
    }

    @Test
    void plainDialogsShareActionsAndConfirmation() {
        try (var probe = new PanelProbe(menus, viewer, messages, true)) {
            var target = linkedTarget();
            menus.openFriends(viewer);
            steps().settle();
            assertThat(dialogs.layout(viewer)).isEmpty();
            String card = dialogs.current(viewer).orElseThrow().buttons().getFirst();
            assertThat(card).contains("Target", "Online");
            plainClick(card);
            plainClick("Favorite");
            assertThat(friends.menuFriends(viewer.getUniqueId()).getFirst().isFavorite()).isTrue();
            plainClick(dialogs.current(viewer).orElseThrow().buttons().getFirst());
            plainClick("Remove friend");
            assertThat(dialogs.current(viewer).orElseThrow().buttons().getFirst()).isEqualTo("Back");
            plainClick("Back");
            assertThat(friends.menuFriends(viewer.getUniqueId())).hasSize(1);
            plainClick("Remove friend");
            plainClick("Remove friend");
            assertThat(friends.menuFriends(viewer.getUniqueId())).isEmpty();
            storeBlock(viewer, target);
            menus.openBlacklist(viewer);
            steps().settle();
            plainClick(dialogs.current(viewer).orElseThrow().buttons().getFirst());
            plainClick("Unblock");
            assertThat(friends.menuBlocks(viewer.getUniqueId())).isEmpty();
            assertThat(dialogs.current(viewer).orElseThrow().body().toString()).contains("Your blocklist is empty");
        }
    }

    private void plainClick(String name) {
        dialogs.clickName(viewer, name);
        steps().settle();
    }

    @ParameterizedTest
    @ValueSource(strings = {"小明", "Abcdefghijklmnopq", "<red>literal"})
    void offlineCardsKeepUntrustedStoredNamesLiteral(String name) {
        UUID id = UUID.randomUUID();
        module.getDataOperator(FriendshipData.class).insert(FriendshipData.create(viewer.getUniqueId(), id, name));
        module.getDataOperator(BlacklistData.class).insert(BlacklistData.create(viewer.getUniqueId(), id, name));
        menus.openFriends(viewer);
        steps().settle();
        assertThat(steps().layout().targets().toString()).contains(name, id.toString(), "Offline");
        menus.openBlacklist(viewer);
        steps().settle();
        assertThat(steps().layout().targets().toString()).contains(name, id.toString(), "Blocked:");
    }

    @Test
    void duplicateTeleportActionsMoveAndReportOnce() {
        var target = linkedTarget();
        target.teleport(target.getLocation().add(7, 0, 0));
        open();
        var key = steps().key("TP");
        dialogs.clickKey(viewer, key);
        if (dialogs.layout(viewer).isPresent()) dialogs.clickKey(viewer, key);
        steps().settle();
        assertThat(viewer.getLocation()).isEqualTo(target.getLocation());
        new MessageAssertions(messages).assertMessage(viewer, messages.key("social.tp.success"), string("player", "Target"));
        assertThat(viewer.nextComponentMessage()).isNull();
    }

    @ParameterizedTest
    @CsvSource({"STAR,true", "STAR,false", "UNBLOCK,true", "UNBLOCK,false", "TP,true", "TP,false"})
    void retiredViewersCannotCommitActions(String action, boolean death) {
        var target = linkedTarget();
        var owner = viewer.getUniqueId();
        if (action.equals("UNBLOCK")) {
            storeBlock(viewer, target);
            menus.openBlacklist(viewer);
            steps().settle();
            steps().click("open-");
        } else open();
        var key = steps().key(action);
        if (death) viewer.setHealth(0);
        else viewer.disconnect();
        if (dialogs.layout(viewer).isPresent()) dialogs.clickKey(viewer, key);
        steps().settle();
        assertThat(friends.menuFriends(owner)).singleElement().matches(row -> !row.isFavorite());
        assertThat(friends.menuBlocks(owner)).hasSize(action.equals("UNBLOCK") ? 1 : 0);
        assertThat(friends.canTeleport(owner)).isTrue();
    }

    @Test
    void nicknameAndFavoriteSurviveRefresh() {
        var target = linkedTarget();
        target.setGameMode(org.bukkit.GameMode.ADVENTURE);
        open();
        assertThat(steps().layout().lines().toString()).contains("Friends since", target.getWorld().getName(), "Adventure");
        friends.setNickname(viewer.getUniqueId(), "Target", "Buddy");
        steps().click("STAR");
        assertThat(steps().layout().targets().toString()).contains("★ Buddy (Target)");
        open();
        assertThat(dialogs.current(viewer).orElseThrow().title()).contains("Buddy (Target)").doesNotContain("★");
        steps().click("STAR");
        assertThat(steps().layout().targets().toString()).contains("Buddy (Target)").doesNotContain("★");
    }

    private PlayerMock linkedTarget() {
        var target = server.addPlayer("Target");
        assertThat(friends.sendRequest(viewer, target)).isTrue();
        assertThat(friends.acceptRequest(target, viewer.getName())).isTrue();
        drain();
        return target;
    }

    private void deletePair(PlayerMock target) {
        module.getDataOperator(FriendshipData.class).query()
            .where("player_uuid").eq(viewer.getUniqueId().toString())
            .and("friend_uuid").eq(target.getUniqueId().toString()).delete();
    }

    private void storeBlock(PlayerMock blocker, PlayerMock blocked) {
        module.getDataOperator(BlacklistData.class).insert(
            BlacklistData.create(blocker.getUniqueId(), blocked.getUniqueId(), blocked.getName()));
    }

    private void drain() {
        while (viewer.nextComponentMessage() != null) {
            continue;
        }
    }
}
