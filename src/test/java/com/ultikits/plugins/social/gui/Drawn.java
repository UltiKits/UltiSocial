package com.ultikits.plugins.social.gui;

import com.ultikits.ultitools.ui.Choice;
import com.ultikits.ultitools.ui.Layout;
import com.ultikits.ultitools.ui.UiIcon;
import com.ultikits.ultitools.ui.layout.*;

import java.util.ArrayList;
import java.util.List;

/** One page as it was drawn: a line for each shape, text, head and button, with canvas coordinates. */
record Drawn(int height, List<String> parts, List<String> below, Choice<?> plain) {
    static Drawn of(Layout<?> layout, BuildScope scope) {
        var parts = new ArrayList<String>();
        var below = new ArrayList<String>();
        Node<?> root = layout.root();
        if (root instanceof FormPage<?> form) {
            form.controls().values().forEach(node -> walk(node, 0, 0, scope, below));
            root = form.header();
        }
        walk(root, 0, 0, scope, parts);
        int height = ((UiComponent<?>) root).build(scope) instanceof Node.Stack<?> stack ? stack.height() : 0;
        return new Drawn(height, parts, below, (Choice<?>) layout.fallback());
    }

    private static void walk(Node<?> node, int x, int y, BuildScope scope, List<String> out) {
        switch (node) {
            case Shape<?> shape -> {
                var style = ((Node.Box<?>) shape.build(scope)).style();
                out.add("rect %d,%d %dx%d %06x".formatted(x, y, style.width(), style.height(), style.fill()));
            }
            case UiComponent<?> component -> walk(component.build(scope), x, y, scope, out);
            case Node.Stack<?> stack -> stack.layers().forEach(at -> walk(at.child(), x + at.x(), y + at.y(), scope, out));
            case Node.Target<?> target -> {
                if (target.action() != null) out.add("key %d,%d %s".formatted(x, y, target.key() == null ? "" : target.key().split("-")[0]));
                walk(target.child(), x, y, scope, out);
            }
            case Node.Box<?> box -> walk(box.child(), x, y, scope, out);
            case Node.Align<?> align -> walk(align.child(), x, y, scope, out);
            case Node.Label<?> label -> out.add("text %d,%d %s %06x %s".formatted(x, y, label.size(), label.color(), scope.plain(label.text())));
            case Node.Icon<?> icon -> out.add((icon.icon() instanceof UiIcon.Head ? "head" : "item") + " %d,%d".formatted(x, y));
            default -> throw new AssertionError(node);
        }
    }
}
