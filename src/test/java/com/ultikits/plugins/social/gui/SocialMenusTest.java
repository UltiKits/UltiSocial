package com.ultikits.plugins.social.gui;

import com.ultikits.plugins.social.UltiSocial;
import com.ultikits.plugins.social.entity.BlacklistData;
import com.ultikits.plugins.social.entity.FriendshipData;
import com.ultikits.plugins.social.service.FriendService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.item.DataPatch;
import com.ultikits.ultitools.item.ItemRenderer;
import com.ultikits.ultitools.item.ItemSpec;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.beans.BeanOverrides;
import com.ultikits.ultitools.testkit.beans.ConfigureTestBeans;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.ui.GridSession;
import com.ultikits.ultitools.ui.GridSlot;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.GameMode;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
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
    @Autowired private ItemRenderer itemRenderer;
    private ServerMock server;
    private PlayerMock viewer;
    private TestTime time;

    @ConfigureTestBeans
    static void freezeClock(BeanOverrides beans) {
        beans.replace(UltiSocial.class, Clock.class, Clock.fixed(Instant.EPOCH, ZoneOffset.UTC));
    }

    @BeforeEach
    void prepare(ServerMock server) {
        this.server = server;
        time = new TestTime(server);
        viewer = server.addPlayer("Viewer");
        viewer.setOp(true);
        viewer.setLocale(Locale.US);
        drain();
    }

    @ParameterizedTest
    @ValueSource(strings = {"小明", "Abcdefghijklmnopq"})
    void offlineMenuHeadsUseOnlyTheUuidAndStillDisplayTheStoredName(String storedName) {
        var targetUuid = UUID.randomUUID();
        module.getDataOperator(FriendshipData.class).insert(
            FriendshipData.create(viewer.getUniqueId(), targetUuid, storedName));
        module.getDataOperator(BlacklistData.class).insert(
            BlacklistData.create(viewer.getUniqueId(), targetUuid, storedName));
        friends.clearCache(viewer.getUniqueId());

        var friendSession = menus.openFriends(viewer);
        assertOfflineHeadProfile(friendSession, targetUuid);
        assertFriendHeadCustomName(friendSession, storedName);
        var blockSession = menus.openBlacklist(viewer);
        assertOfflineHeadProfile(blockSession, targetUuid);
        assertBlacklistHeadCustomName(blockSession.current().item(GridSlot.ofIndex(0)).orElseThrow().icon(), storedName);
    }

    @Test
    void onlineMenuHeadUsesTheLiveProfileRatherThanTheStoredName() {
        var target = server.addPlayer("Target");
        module.getDataOperator(FriendshipData.class).insert(
            FriendshipData.create(viewer.getUniqueId(), target.getUniqueId(), "OldName"));
        friends.clearCache(viewer.getUniqueId());

        var profile = menuHeadProfile(menus.openFriends(viewer));
        assertThat(profile.uuid()).isEqualTo(target.getUniqueId());
        assertThat(profile.name()).isEqualTo(target.getName());
    }

    @Test
    void onlineBlacklistHeadKeepsTheColoredPrefixAndStoredNameOverTheProfileName() {
        var target = server.addPlayer("Target");
        String storedName = "OldName";
        module.getDataOperator(BlacklistData.class).insert(
            BlacklistData.create(viewer.getUniqueId(), target.getUniqueId(), storedName, null, 0L));
        friends.clearCache(viewer.getUniqueId());

        var session = menus.openBlacklist(viewer);
        var profile = menuHeadProfile(session);
        assertThat(profile.uuid()).isEqualTo(target.getUniqueId());
        assertThat(profile.name()).isEqualTo(target.getName());
        assertBlacklistHeadCustomName(session.current().item(GridSlot.ofIndex(0)).orElseThrow().icon(), storedName);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void personalInventoryIsUsableButIconsAreStillProtected(boolean blacklist) {
        if (blacklist) {
            menus.openBlacklist(viewer);
        } else {
            menus.openFriends(viewer);
        }
        time.advanceTicks(1);
        assertThat(viewer.getOpenInventory().getTopInventory().getSize()).isEqualTo(54);
        viewer.getOpenInventory().setItem(54, ItemStack.of(Material.STONE));
        assertThat(click(54, ClickType.LEFT, InventoryAction.PICKUP_ALL).isCancelled()).isFalse();
        assertThat(click(49, ClickType.LEFT, InventoryAction.PICKUP_ALL).isCancelled()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void refreshAfterLastEntryDisappearsReturnsToPreviousPage(boolean blacklist) {
        var owner = viewer.getUniqueId();
        for (int i = 0; i < 46; i++) {
            if (blacklist) {
                module.getDataOperator(BlacklistData.class).insert(BlacklistData.create(owner, UUID.randomUUID(), "B" + i));
            } else {
                module.getDataOperator(FriendshipData.class).insert(FriendshipData.create(owner, UUID.randomUUID(), "F" + i));
            }
        }
        var session = blacklist ? menus.openBlacklist(viewer) : menus.openFriends(viewer);
        time.advanceTicks(1);
        click(53, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        time.advanceTicks(2);
        assertThat(pageNumber(session)).isEqualTo("Page 2 / 2");
        if (blacklist) {
            click(0, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        } else {
            // Another session removed a friend before this favorite refresh.
            module.getDataOperator(FriendshipData.class).delById(friends.getFriends(owner).getFirst().getId());
            click(0, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        }
        time.advanceTicks(2);
        assertThat(pageNumber(session)).isEqualTo("Page 1 / 1");
        assertThat(session.current().item(GridSlot.ofIndex(44))).isPresent();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void sameSlotRapidLeftClickPagesOnceAndDoubleClickNeverPages(boolean blacklist) {
        for (int index = 0; index < 136; index++) {
            if (blacklist) {
                module.getDataOperator(BlacklistData.class).insert(
                    BlacklistData.create(viewer.getUniqueId(), UUID.randomUUID(), "Blocked" + index));
            } else {
                module.getDataOperator(FriendshipData.class).insert(
                    FriendshipData.create(viewer.getUniqueId(), UUID.randomUUID(), "Friend" + index));
            }
        }
        var session = blacklist ? menus.openBlacklist(viewer) : menus.openFriends(viewer);
        time.advanceTicks(1);
        assertThat(pageNumber(session)).isEqualTo("Page 1 / 4");
        click(53, ClickType.DOUBLE_CLICK, InventoryAction.COLLECT_TO_CURSOR);
        time.advanceTicks(2);
        assertThat(pageNumber(session)).isEqualTo("Page 1 / 4");
        click(53, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        click(53, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        time.advanceTicks(2);
        assertThat(pageNumber(session)).isEqualTo("Page 2 / 4");
        click(53, ClickType.RIGHT, InventoryAction.PICKUP_HALF);
        click(53, ClickType.RIGHT, InventoryAction.PICKUP_HALF);
        time.advanceTicks(2);
        assertThat(pageNumber(session)).isEqualTo("Page 4 / 4");
        click(45, ClickType.RIGHT, InventoryAction.PICKUP_HALF);
        time.advanceTicks(2);
        assertThat(pageNumber(session)).isEqualTo("Page 3 / 4");
    }

    @Test
    void blacklistTitleTracksUnblocksInTheOpenMenu() {
        assertThat(friends.addToBlacklist(viewer, server.addPlayer("First"), null)).isTrue();
        assertThat(friends.addToBlacklist(viewer, server.addPlayer("Second"), null)).isTrue();
        drain();
        var session = menus.openBlacklist(viewer);
        time.advanceTicks(1);
        assertThat(render(session.current().title())).isEqualTo("Blacklist Management (2)");

        click(0, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        time.advanceTicks(2);
        assertThat(friends.getBlacklist(viewer.getUniqueId())).hasSize(1);
        assertThat(render(session.current().title())).isEqualTo("Blacklist Management (1)");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void blacklistKeepsLeftAndShiftLeftUnblockAndBackButton(boolean shift) {
        PlayerMock blocked = server.addPlayer("Blocked");
        assertThat(friends.addToBlacklist(viewer, blocked, null)).isTrue();
        drain();
        var session = menus.openBlacklist(viewer);
        time.advanceTicks(1);
        assertThat(viewer.getOpenInventory().getTopInventory().getItem(0).getType()).isEqualTo(Material.PLAYER_HEAD);
        click(0, ClickType.RIGHT, InventoryAction.PICKUP_HALF);
        click(0, ClickType.SHIFT_RIGHT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        time.advanceTicks(2);
        assertThat(friends.getBlacklist(viewer.getUniqueId())).hasSize(1);
        click(0, shift ? ClickType.SHIFT_LEFT : ClickType.LEFT,
            shift ? InventoryAction.MOVE_TO_OTHER_INVENTORY : InventoryAction.PICKUP_ALL);
        time.advanceTicks(2);
        assertThat(friends.getBlacklist(viewer.getUniqueId())).isEmpty();
        new MessageAssertions(messages).assertMessage(viewer, messages.key("social.player.unblocked"), string("player", "Blocked"));
        assertThat(viewer.getOpenInventory().getTopInventory().getItem(22).getType()).isEqualTo(Material.EMERALD);
        click(47, ClickType.RIGHT, InventoryAction.PICKUP_HALF);
        time.advanceTicks(2);
        assertThat(session.isOpen()).isFalse();
        assertThat(viewer.getOpenInventory().getTopInventory().getItem(49).getType()).isEqualTo(Material.BOOK);
    }

    @Test
    void refreshReturnsToFirstPageWhenAllRowsDisappear() {
        var rows = module.getDataOperator(BlacklistData.class);
        for (int entry = 0; entry < 91; entry++) {
            rows.insert(BlacklistData.create(viewer.getUniqueId(), UUID.randomUUID(), "Blocked" + entry));
        }
        var session = menus.openBlacklist(viewer);
        time.advanceTicks(1);
        click(53, ClickType.RIGHT, InventoryAction.PICKUP_HALF);
        click(53, ClickType.RIGHT, InventoryAction.PICKUP_HALF);
        time.advanceTicks(2);
        assertThat(pageNumber(session)).isEqualTo("Page 3 / 3");

        var cached = friends.getBlacklist(viewer.getUniqueId());
        cached.subList(0, 90).forEach(row -> rows.delById(row.getId()));
        click(0, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        time.advanceTicks(2);
        assertThat(pageNumber(session)).isEqualTo("Page 1 / 1");
    }

    @Test
    void unblockTargetsClickedUuidWhenNamesMatch() {
        var owner = viewer.getUniqueId();
        var rows = module.getDataOperator(BlacklistData.class);
        var newer = UUID.randomUUID();
        rows.insert(BlacklistData.create(owner, UUID.randomUUID(), "Shared", null, 1L));
        rows.insert(BlacklistData.create(owner, newer, "Shared", null, 2L));
        friends.clearCache(owner);
        menus.openBlacklist(viewer);
        time.advanceTicks(1);
        click(1, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        time.advanceTicks(2);
        assertThat(friends.isBlockedBy(owner, newer)).isTrue();
        assertThat(friends.getBlacklist(owner)).hasSize(1);
    }

    @Test
    void favoriteTargetsClickedUuidWhenNamesMatch() {
        var owner = viewer.getUniqueId();
        var rows = module.getDataOperator(FriendshipData.class);
        rows.insert(FriendshipData.create(owner, UUID.randomUUID(), "Shared", 1L));
        rows.insert(FriendshipData.create(owner, UUID.randomUUID(), "Shared", 2L));
        friends.clearCache(owner);
        menus.openFriends(viewer);
        time.advanceTicks(1);
        var clicked = friends.getFriends(owner).get(1).getFriendUuid();
        click(1, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        time.advanceTicks(2);
        assertThat(friends.getFriends(owner)).filteredOn(FriendshipData::isFavorite)
            .extracting(FriendshipData::getFriendUuid).containsExactly(clicked);
    }

    @Test
    void blacklistHeadShowsTimestampAndOnlyNonemptyReason() {
        var rows = module.getDataOperator(BlacklistData.class);
        for (String reason : new String[]{null, "", "&a<red>"}) {
            var row = BlacklistData.create(viewer.getUniqueId(), UUID.randomUUID(), "Blocked", reason);
            row.setCreatedTime(0);
            rows.insert(row);
        }
        var session = menus.openBlacklist(viewer);
        time.advanceTicks(1);
        var timestamp = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").format(new java.util.Date(0));
        int withReason = 0;
        for (int slot = 0; slot < 3; slot++) {
            var icon = session.current().item(GridSlot.ofIndex(slot)).orElseThrow().icon();
            assertBlacklistHeadCustomName(icon, "Blocked");
            var lore = icon.lore().stream().map(this::render).toList();
            assertThat(lore).startsWith("Blocked: " + timestamp).endsWith("", "Left-click: Unblock player",
                "Once unblocked, they can be added as a friend again");
            if (lore.size() == 5) {
                assertThat(lore.get(1)).isEqualTo("Reason: &a<red>");
                withReason++;
            } else {
                assertThat(lore).hasSize(4);
            }
        }
        assertThat(withReason).isOne();
    }

    @Test
    void onlineHeadShowsNicknameFavoriteWorldGameModeDateAndControls() {
        PlayerMock target = server.addPlayer("Target");
        target.setGameMode(GameMode.ADVENTURE);
        var row = FriendshipData.create(viewer.getUniqueId(), target.getUniqueId(), target.getName());
        row.setCreatedTime(0);
        row.setFavorite(true);
        row.setNickname("Nickname");
        module.getDataOperator(FriendshipData.class).insert(row);
        friends.clearCache(viewer.getUniqueId());
        var session = menus.openFriends(viewer);
        time.advanceTicks(1);
        var item = session.current().item(GridSlot.ofIndex(0)).orElseThrow().icon();
        assertThat(viewer.getOpenInventory().getTopInventory().getItem(0).getType()).isEqualTo(Material.PLAYER_HEAD);
        assertFriendHeadCustomName(session, "★ Nickname (Target)");
        assertThat(item.lore().stream().map(this::render)).containsExactly("● Online",
            "World: " + target.getWorld().getName(), "Mode: Adventure",
            "Added: " + new java.text.SimpleDateFormat("yyyy-MM-dd").format(new java.util.Date(0)), "",
            "Left-click: Teleport to friend", "Right-click: Send private message", "Shift+Left-click: Remove from favorites",
            "Shift+Right-click: Remove friend");
    }

    @Test
    void onlineHeadDisplaysFavoriteStarAfterToggleAndReopen() {
        linkedTarget();
        var session = menus.openFriends(viewer);
        time.advanceTicks(1);
        click(0, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        time.advanceTicks(2);
        assertFriendHeadCustomName(session, "★ Target");

        viewer.closeInventory();
        var reopened = menus.openFriends(viewer);
        time.advanceTicks(1);
        assertFriendHeadCustomName(reopened, "★ Target");

        click(0, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        time.advanceTicks(2);
        assertFriendHeadCustomName(reopened, "Target");
    }

    @ParameterizedTest
    @ValueSource(strings = {"offline-before-click", "offline-after-click", "removed-before-click", "removed-after-click",
        "viewer-blocks", "target-blocks", "unrelated-block", "unchanged"})
    void teleportRevalidatesCurrentTargetAndBothStorageDirections(String change) {
        PlayerMock target = linkedTarget();
        target.teleport(target.getLocation().add(5, 0, 0));
        var start = viewer.getLocation();
        var session = menus.openFriends(viewer);
        time.advanceTicks(1);
        if (change.equals("offline-before-click")) target.disconnect();
        if (change.equals("removed-before-click")) deletePair(target);
        drain();
        click(0, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        time.advanceTicks(1);
        if (change.equals("offline-after-click")) {
            target.disconnect();
            drain();
        }
        if (change.equals("removed-after-click")) deletePair(target);
        if (change.equals("viewer-blocks")) storeBlock(viewer, target);
        if (change.equals("target-blocks")) storeBlock(target, viewer);
        if (change.equals("unrelated-block")) storeBlock(target, server.addPlayer("Unrelated"));
        time.advanceTicks(3);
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
        assertThat(session.isOpen()).isEqualTo(change.equals("offline-before-click"));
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
            menus.openFriends(viewer);
            time.advanceTicks(1);
            click(0, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        }
        time.advanceTicks(3);
    }

    @Test
    void sameTickTeleportClicksDoNotMoveTwiceOrReportTwice() {
        var target = linkedTarget();
        var secondTarget = server.addPlayer("Zebra");
        assertThat(friends.sendRequest(viewer, secondTarget)).isTrue();
        assertThat(friends.acceptRequest(secondTarget, viewer.getName())).isTrue();
        target.teleport(target.getLocation().add(8, 0, 0));
        secondTarget.teleport(secondTarget.getLocation().add(16, 0, 0));
        drain();
        menus.openFriends(viewer);
        time.advanceTicks(1);
        assertThat(click(0, ClickType.LEFT, InventoryAction.PICKUP_ALL).isCancelled()).isTrue();
        assertThat(click(1, ClickType.LEFT, InventoryAction.PICKUP_ALL).isCancelled()).isTrue();
        time.advanceTicks(4);
        assertThat(viewer.getLocation()).isEqualTo(target.getLocation());
        assertThat(friends.canTeleport(viewer.getUniqueId())).isFalse();
        new MessageAssertions(messages).assertMessage(viewer, messages.key("social.tp.success"), string("player", "Target"));
        assertThat(viewer.nextComponentMessage()).isNull();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void ordinaryRightClickPreservesBothRowsWhenFriendIsOffline(boolean onlineAtRender) {
        var target = linkedTarget();
        if (!onlineAtRender) target.disconnect();
        menus.openFriends(viewer);
        time.advanceTicks(1);
        if (onlineAtRender) target.disconnect();
        drain();

        click(0, ClickType.RIGHT, InventoryAction.PICKUP_HALF);
        time.advanceTicks(2);

        var rows = module.getDataOperator(FriendshipData.class);
        assertThat(rows.query().where("player_uuid").eq(viewer.getUniqueId().toString()).list()).hasSize(1);
        assertThat(rows.query().where("player_uuid").eq(target.getUniqueId().toString()).list()).hasSize(1);
        new MessageAssertions(messages).assertMessage(viewer, messages.key("social.friend.not.online"),
            string("player", "Target"));
        assertThat(viewer.nextComponentMessage()).isNull();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void closingBeforeTheNextUiTickDiscardsTheQueuedFriendRemoval(boolean closeBeforeTick) {
        var target = linkedTarget();
        var session = menus.openFriends(viewer);
        time.advanceTicks(1);
        assertThat(click(0, ClickType.SHIFT_RIGHT, InventoryAction.MOVE_TO_OTHER_INVENTORY).isCancelled()).isTrue();
        assertThat(session.isOpen()).isTrue();
        assertThat(friends.areFriends(viewer.getUniqueId(), target.getUniqueId())).isTrue();

        if (closeBeforeTick) viewer.closeInventory();
        time.advanceTicks(2);

        assertThat(friends.areFriends(viewer.getUniqueId(), target.getUniqueId())).isEqualTo(closeBeforeTick);
        assertThat(friends.areFriends(target.getUniqueId(), viewer.getUniqueId())).isEqualTo(closeBeforeTick);
        if (!closeBeforeTick) {
            new MessageAssertions(messages).assertMessage(viewer, messages.key("social.friend.removed"), string("player", "Target"));
        }
        assertThat(viewer.nextComponentMessage()).isNull();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void disabledAndCooldownTeleportKeepTheMenuOpen(boolean enabled) {
        var target = linkedTarget();
        target.teleport(target.getLocation().add(8, 0, 0));
        var before = viewer.getLocation();
        friends.getConfig().setTpToFriendEnabled(enabled);
        if (enabled) friends.setTpCooldown(viewer.getUniqueId());
        try {
            var session = menus.openFriends(viewer);
            time.advanceTicks(1);
            assertThat(session.current().item(GridSlot.ofIndex(0)).orElseThrow().icon().lore()
                .stream().map(this::render).anyMatch("Left-click: Teleport to friend"::equals)).isEqualTo(enabled);
            click(0, ClickType.LEFT, InventoryAction.PICKUP_ALL);
            time.advanceTicks(3);
            assertThat(viewer.getLocation()).isEqualTo(before);
            assertThat(session.isOpen()).isTrue();
            if (enabled) {
                new MessageAssertions(messages).assertMessage(viewer, messages.key("social.tp.cooldown"),
                    number("seconds", 30));
            } else {
                assertThat(friends.canTeleport(viewer.getUniqueId())).isTrue();
            }
            assertThat(viewer.nextComponentMessage()).isNull();
        } finally {
            friends.getConfig().setTpToFriendEnabled(true);
        }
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
        menus.openFriends(viewer);
        time.advanceTicks(1);
        click(0, ClickType.SHIFT_RIGHT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        click(0, ClickType.SHIFT_RIGHT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        time.advanceTicks(2);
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
        new MessageAssertions(messages).assertMessage(viewer, messages.key("social.request.received"), string("player", "Requester"));
    }

    @Test
    void pendingRequestsClosesBeforeTheFollowingTickDispatchesTheCommand() {
        PlayerMock requester = server.addPlayer("Requester");
        assertThat(friends.sendRequest(requester, viewer)).isTrue();
        drain();
        var session = menus.openFriends(viewer);
        time.advanceTicks(1);
        var displayedMenu = viewer.getOpenInventory().getTopInventory();
        assertThat(displayedMenu.getItem(47).getType()).isEqualTo(Material.WRITABLE_BOOK);
        assertThat(click(47, ClickType.LEFT, InventoryAction.PICKUP_ALL).isCancelled()).isTrue();
        assertThat(session.isOpen()).isTrue();
        assertThat(viewer.nextComponentMessage()).isNull();
        time.advanceTicks(1);
        assertThat(session.isOpen()).isFalse();
        assertThat(viewer.getOpenInventory().getTopInventory()).isNotSameAs(displayedMenu);
        assertThat(viewer.nextComponentMessage()).isNull();
        time.advanceTicks(1);
        new MessageAssertions(messages).assertMessage(viewer, messages.key("social.requests.header"));
        new MessageAssertions(messages).assertMessage(viewer, messages.key("social.requests.entry"), string("player", "Requester"));
    }

    @Test
    void paneShownWithoutPendingRequestsHasNoClickAction() {
        var session = menus.openFriends(viewer);
        time.advanceTicks(1);
        assertRequestsClickOnlyShowsThePane(session);

        // A request that arrives later must not turn the pane still on screen into a button.
        assertThat(friends.sendRequest(server.addPlayer("Requester"), viewer)).isTrue();
        drain();
        assertRequestsClickOnlyShowsThePane(session);
    }

    @Test
    void requestsButtonBecomesAPaneWhenTheLastRequestIsGone() {
        assertThat(friends.sendRequest(server.addPlayer("Requester"), viewer)).isTrue();
        var session = menus.openFriends(viewer);
        time.advanceTicks(1);
        assertThat(viewer.getOpenInventory().getTopInventory().getItem(47).getType()).isEqualTo(Material.WRITABLE_BOOK);
        assertThat(friends.denyRequest(viewer, "Requester")).isTrue();
        drain();

        assertRequestsClickOnlyShowsThePane(session);
        assertRequestsClickOnlyShowsThePane(session);
    }

    private void assertRequestsClickOnlyShowsThePane(GridSession session) {
        assertThat(click(47, ClickType.LEFT, InventoryAction.PICKUP_ALL).isCancelled()).isTrue();
        time.advanceTicks(10);
        assertThat(session.isOpen()).isTrue();
        assertThat(viewer.nextComponentMessage()).isNull();
        assertThat(viewer.getOpenInventory().getTopInventory().getItem(47).getType())
            .isEqualTo(Material.GRAY_STAINED_GLASS_PANE);
    }

    @Test
    void friendIconKeepsShiftFavoriteRightHintAndShiftRightRemoval() {
        PlayerMock target = server.addPlayer("Target");
        assertThat(friends.sendRequest(viewer, target)).isTrue();
        assertThat(friends.acceptRequest(target, viewer.getName())).isTrue();
        drain();
        menus.openFriends(viewer);
        time.advanceTicks(1);
        click(0, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        time.advanceTicks(2);
        assertThat(friends.getFriends(viewer.getUniqueId())).singleElement().satisfies(friend ->
            assertThat(friend.isFavorite()).isTrue());
        new MessageAssertions(messages).assertMessage(viewer, messages.key("social.favorite.updated"));
        click(0, ClickType.RIGHT, InventoryAction.PICKUP_HALF);
        time.advanceTicks(2);
        new MessageAssertions(messages).assertMessage(viewer, messages.key("social.msg.use.command"), string("player", "Target"));
        assertThat(friends.areFriends(viewer.getUniqueId(), target.getUniqueId())).isTrue();
        menus.openFriends(viewer);
        time.advanceTicks(1);
        click(0, ClickType.SHIFT_RIGHT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        time.advanceTicks(2);
        assertThat(friends.areFriends(viewer.getUniqueId(), target.getUniqueId())).isFalse();
        assertThat(friends.areFriends(target.getUniqueId(), viewer.getUniqueId())).isFalse();
        assertThat(viewer.nextComponentMessage()).isNotNull();
        assertThat(viewer.nextComponentMessage()).isNull();
    }

    private String pageNumber(GridSession session) {
        var indicator = session.current().item(GridSlot.ofIndex(49)).orElseThrow();
        return render(indicator.icon().name());
    }

    private String render(com.ultikits.ultitools.text.Text text) {
        return PlainTextComponentSerializer.plainText().serialize(messages.render(text, viewer));
    }

    private static void assertOfflineHeadProfile(GridSession session, UUID targetUuid) {
        var profile = menuHeadProfile(session);
        assertThat(profile.uuid()).isEqualTo(targetUuid);
        assertThat(profile.name()).isNull();
    }

    private void assertFriendHeadCustomName(GridSession session, String expected) {
        var spec = session.current().item(GridSlot.ofIndex(0)).orElseThrow().icon();
        var customName = itemRenderer.render(spec, viewer).getData(DataComponentTypes.CUSTOM_NAME);
        assertThat(customName).as("Paper player head custom name for %s", expected).isNotNull();
        assertThat(PlainTextComponentSerializer.plainText().serialize(customName)).isEqualTo(expected);
    }

    private void assertBlacklistHeadCustomName(ItemSpec spec, String storedName) {
        var expected = MiniMessage.miniMessage().deserialize("<!italic><red>✖ <white><player>",
            Placeholder.unparsed("player", storedName));
        assertThat(itemRenderer.render(spec, viewer).getData(DataComponentTypes.CUSTOM_NAME)).isEqualTo(expected);
    }

    private static ResolvableProfile menuHeadProfile(GridSession session) {
        var head = session.current().item(GridSlot.ofIndex(0)).orElseThrow().icon();
        assertThat(head.itemType()).isEqualTo(Material.PLAYER_HEAD.getKey());
        var patch = head.patches().stream().filter(candidate -> candidate.type().equals(DataComponentTypes.PROFILE))
            .findFirst().orElseThrow();
        return (ResolvableProfile) ((DataPatch.Assign<?>) patch).value();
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

    private InventoryClickEvent click(int slot, ClickType kind, InventoryAction action) {
        var event = new InventoryClickEvent(viewer.getOpenInventory(), InventoryType.SlotType.CONTAINER,
            slot, kind, action);
        server.getPluginManager().callEvent(event);
        return event;
    }

    private void drain() {
        while (viewer.nextComponentMessage() != null) {
            continue;
        }
    }
}
