package com.ultikits.plugins.social.gui;

import com.ultikits.ultitools.testkit.ui.TestLayout;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.ui.*;
import com.ultikits.ultitools.ui.layout.*;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

public final class PanelProbe implements AutoCloseable {
    private final SocialMenus menus;
    private final Field field;
    private final UiService original;
    private volatile Drawn drawn;
    private volatile int hintBytes, pageBytes;

    public PanelProbe(SocialMenus menus, Player player, Messages messages, boolean plain) {
        this.menus = menus;
        try {
            field = SocialMenus.class.getDeclaredField("ui");
            field.setAccessible(true);
            original = (UiService) field.get(menus);
            var proxy = mock(UiService.class);
            doAnswer(call -> {
                UiPage<Object, Object> page = call.getArgument(1);
                return UiPage.of(page.initial()).<Object>view(state -> {
                    Layout<?> layout = (Layout<?>) page.view(state);
                    var scope = TestLayout.scope(layout, player.locale(), text -> {
                        var component = messages.render(text, player);
                        var value = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(component);
                        if (value.matches("Online|Offline|Messaging|Remove friend|Teleport|Favorite|Unblock")) {
                            assertThat(component.color()).isNull();
                            assertThat(component.children()).allMatch(child -> child.color() == null);
                        }
                        return component;
                    });
                    assertThat(layout.explicitTheme()).isSameAs(Theme.DARK);
                    if (layout.fallback() != null) assertThat(layout.fallback().explicitTheme()).isSameAs(Theme.DARK);
                    var title = messages.render(layout.title(), player);
                    assertThat(title.color()).isNull();
                    assertThat(title.children()).allMatch(child -> child.color() == null);
                    if (plain && layout.fallback() instanceof Choice<?> choice) {
                        checkColors(messages.render(choice.title(), player));
                        choice.body().forEach(line -> checkColors(messages.render(line, player)));
                        for (var option : choice.options()) {
                            checkColors(messages.render(option.label(), player));
                            if (option.detail() != null) checkColors(messages.render(option.detail(), player));
                        }
                    }
                    pageBytes = check(layout, scope);
                    drawn = Drawn.of(layout, scope);
                    var oversized = TestLayout.scope(layout, player.locale(), text ->
                        // The labels of the framework's own form buttons are not ours to lengthen.
                        !(text instanceof com.ultikits.ultitools.text.Text.Translated own)
                                || !own.key().namespace().equals(messages.namespace())
                            ? messages.render(text, player)
                            : net.kyori.adventure.text.Component.text("&n&o§mLong\n" + "W".repeat(100)));
                    var large = TestLayout.record(layout, oversized);
                    hintBytes = large.targets().stream().filter(t -> t.hint() != null)
                        .mapToInt(t -> t.hint().getBytes(java.nio.charset.StandardCharsets.UTF_8).length).sum();
                    assertThat(large.lines().toString()).doesNotContain("&n", "&o", "§m", "W".repeat(80));
                    assertThat(large.targets().stream().filter(t -> t.clickable()).map(t -> t.key()).toList())
                        .isEqualTo(TestLayout.record(layout, scope).targets().stream()
                            .filter(t -> t.clickable()).map(t -> t.key()).toList());
                    return plain && !(layout.root() instanceof FormPage<?>) ? TestLayout.plainPages(layout, scope).getFirst() : layout;
                }).onAsync(page::on).labels(page.labels()).show(original, player);
            }).when(proxy).page(eq(player), any());
            field.set(menus, proxy);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    /** The newest page. */
    Drawn drawn() { return drawn; }

    /** Size of the newest page's drawing, before the framework turns it into text. */
    int pageBytes() { return pageBytes; }

    /** Hover text of the newest page when an administrator has made every text about 100 characters long. */
    int hintBytes() { return hintBytes; }

    private static void checkColors(net.kyori.adventure.text.Component component) {
        if (component.color() != null) {
            assertThat(component.color()).as(component.toString()).isEqualTo(net.kyori.adventure.text.format.NamedTextColor.WHITE);
        }
        component.children().forEach(PanelProbe::checkColors);
    }

    static int check(Layout<?> layout, BuildScope scope) {
        var leave = layout.parts().style(layout.theme(), LayoutPart.LEAVE, layout.partState());
        assertThat(leave.fill()).isEqualTo(0x252c41);
        assertThat(leave.textColor()).isEqualTo(0xc0c9df);
        assertThat(leave.topLeftRadius()).isZero();
        var page = (Node.Stack<?>) ((UiComponent<?>) layout.root()).build(scope);
        // A form keeps its drawn part in the header. The inputs and buttons below it are native.
        var root = layout.root() instanceof FormPage<?> form
            ? (Node.Stack<?>) ((UiComponent<?>) form.header()).build(scope) : page;
        assertThat(root.width()).isEqualTo(288);
        assertThat(root.height()).isLessThanOrEqualTo(162);
        assertThat(root.layers()).anyMatch(layer -> layer.child() instanceof Node.Icon<?> icon
            && icon.icon().equals(UiIcon.item(Material.CHERRY_SAPLING)));
        for (var layer : root.layers()) {
            if (layer.child() instanceof Node.Target<?> target && target.key() != null && target.key().startsWith("open-")) {
                var row = (Node.Stack<?>) target.child();
                assertThat(row.layers()).anyMatch(part -> part.child() instanceof Node.Icon<?> icon
                    && icon.icon() instanceof UiIcon.Head);
            }
        }
        var lines = TestLayout.record(layout, scope).lines().toString();
        assertThat(lines).doesNotContain("★", "●", "○", "item.minecraft.", "block.minecraft.");
        int bytes = new com.google.gson.GsonBuilder()
            .registerTypeAdapter(Node.class, (com.google.gson.JsonSerializer<Node<?>>)
                (node, type, context) -> context.serialize(node, node.getClass()))
            .create().toJson(root).getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        System.out.println("Layout JSON bytes " + bytes + " " + scope.locale() + " " + scope.plain(layout.title()));
        assertThat(bytes).isBetween(2000, 120 * 1024 - 1);
        return bytes;
    }

    @Override public void close() {
        try { field.set(menus, original); }
        catch (IllegalAccessException error) { throw new AssertionError(error); }
    }
}
