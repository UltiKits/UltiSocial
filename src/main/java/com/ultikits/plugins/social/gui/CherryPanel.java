package com.ultikits.plugins.social.gui;

import java.util.List;
import java.util.UUID;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.*;
import com.ultikits.ultitools.ui.layout.*;
import org.bukkit.Material;

import static com.ultikits.ultitools.ui.layout.FontSize.*;

/** Coordinates are panel pixels. Text baselines share the nine-pixel grid. */
final class CherryPanel<A> {
    static final int INK = 0x151929, CARD = 0x252c41, WHITE = 0xfff9ee, MUTED = 0xc0c9df,
        PINK = 0xffb7c9, PLUM = 0x48334e, PURPLE = 0x352e44, GREEN = 0x91edb4, GOLD = 0xffdb87, RED = 0xffa39b;
    private static final Node<?> LANDSCAPE = landscape();
    final Canvas.Builder<A> canvas;
    final BuildScope scope;

    CherryPanel(BuildScope scope, int width, int height) {
        this.scope = scope;
        canvas = Canvas.builder(width, height);
    }

    static <A> Layout<A> page(Text title, Choice<A> plain, UiComponent<A> drawing) {
        var layout = Layout.<A>builder(title).theme(Theme.DARK).noTitle()
            .style(LayoutPart.PLATE, (style, state) -> style.fill(INK).border(0x57647d))
            .style(LayoutPart.LEAVE, (style, state) -> leave(style))
            .root(drawing);
        if (plain != null) layout.fallback(plain);
        return layout.build();
    }

    static Style.Builder leave(Style.Builder style) {
        return style.fill(CARD).textColor(MUTED).border(0x0d1120).borderWidth(1).radius(0).bold(false);
    }

    void rect(int x, int y, int w, int h, int color) {
        canvas.at(x, y, Shape.rectangle().width(w).height(h).fill(color).build());
    }

    void tile(int x, int y, int w, int h, int color) {
        canvas.at(x, y, Shape.rectangle().width(w).height(h).radius(1).fill(color).build());
    }

    void label(int x, int y, Text text, FontSize size, int color, boolean bold) {
        canvas.at(x, y, Node.<A>text(text).size(size).color(color).bold(bold));
    }

    Text caption(Text source) {
        return Text.plain(clean(scope.plain(source)));
    }

    static String clean(String value) {
        return value.replaceAll("(?i)[&§](?:#[0-9a-f]{6}|[0-9a-fk-orx])", "").replaceAll("\\R+", " ");
    }

    void right(int edge, int y, int limit, Text source, FontSize size, int color) {
        Text text = caption(source);
        int width = Math.clamp(scope.width(text, size, false), 1, limit);
        fit(edge - width, y, width, text, size, color, false);
    }

    @SuppressWarnings("unchecked") // Immutable decoration has no actions.
    void header(Text title, Text info) {
        tile(0, 0, 288, 26, PLUM);
        title = caption(title);
        info = caption(info);
        int width = scope.width(title, TITLE, true);
        int end = 281 - Math.min(Math.max(122, 250 - width), scope.width(info, BODY, false));
        if (width > 0 && end >= 185 && width <= 80) canvas.at(108, 0, (Node<A>) LANDSCAPE);
        rect(1, 25, 286, 1, PINK);
        rect(1, 24, 38, 1, PINK);
        canvas.at(6, 5, Node.icon(UiIcon.item(Material.CHERRY_SAPLING), 16));
        fit(27, 9, end - 31, title, TITLE, WHITE, true);
        fit(end, 9, Math.max(1, 281 - end), info, BODY, PINK, false);
    }

    void fit(int x, int y, int width, Text text, FontSize size, int color, boolean bold) {
        canvas.at(x, y, bounded(width, text, size, color, bold, true));
    }

    // Cards and buttons already have a target. Never nest a hover target in them.
    Node<A> bounded(int width, Text text, FontSize size, int color, boolean bold, boolean hover) {
        Node<A> line = Node.<A>text(text).size(size).color(color).bold(bold).overflow(Node.Overflow.ELLIPSIS);
        Node<A> bounded = Node.box(Style.builder().width(width).build(), line);
        return hover && scope.width(text, size, bold) > width ? Node.hover(text, text, bounded) : bounded;
    }

    void portrait(int x, int y, UUID id) {
        tile(x-5, y-5, 18, 18, 0x0d1120);
        tile(x-4, y-4, 16, 16, 0x5b5165);
        tile(x-3, y-3, 14, 14, 0x312d3c);
        canvas.at(x-4, y-4, Node.icon(UiIcon.head(id), 16));
    }

    /** The 24-pixel frame that all request windows share. The head itself is the middle eight pixels of its icon. */
    void framedHead(int x, int y, UUID id) {
        rect(x, y, 24, 24, 0x57647d);
        rect(x+1, y+1, 22, 22, 0x0e1321);
        canvas.at(x+4, y+4, Node.icon(UiIcon.head(id), 16));
    }

    static int resultHeight(int lines) { return lines == 0 ? 0 : 6 + 8 * lines; }

    /** What the last action did, in its own bar. The header stays. */
    void result(int y, List<Text> lines, int color) {
        tile(0, y, 288, resultHeight(lines.size()), color == RED ? 0x4a2a35 : PLUM);
        for (int i = 0; i < lines.size(); i++) fit(8, y + 4 + 8 * i, 272, lines.get(i), SMALL, color, false);
    }

    void star(int x, int y) {
        rect(x+3, y, 1, 5, GOLD);
        rect(x+2, y+1, 3, 4, GOLD);
        rect(x, y+2, 7, 1, GOLD);
        rect(x+1, y+3, 5, 1, GOLD);
        rect(x+1, y+5, 2, 1, GOLD);
        rect(x+4, y+5, 2, 1, GOLD);
        rect(x+1, y+6, 1, 1, GOLD);
        rect(x+5, y+6, 1, 1, GOLD);
    }

    enum Kind { MAIN, QUIET, REMOVE, CONFIRM, FAVORITE }

    /** Without an action, the button is grey and cannot be clicked. Say why next to it. */
    void button(int x, int y, int w, Text label, Kind kind, String key, A action) {
        boolean off = action == null;
        Text text = caption(label);
        Node<A> face = face(w, 18, text, kind, off);
        if (off) {
            canvas.at(x, y-5, face);
            return;
        }
        var target = Node.target(text, action, face).key(key);
        boolean cut = scope.width(text, SMALL, kind == Kind.MAIN) > w - (kind == Kind.FAVORITE ? 20 : 6);
        canvas.at(x, y-5, cut ? target.hint(label) : target);
    }

    /** One drawing for every button, also for the native one below a form, which has 15 pixels. */
    Node<A> face(int w, int h, Text text, Kind kind, boolean off) {
        var b = new CherryPanel<A>(scope, w, h);
        boolean primary = !off && kind == Kind.MAIN, danger = !off && kind == Kind.CONFIRM;
        b.tile(0, 0, w, h, 0x0d1120);
        b.tile(0, 0, w, h - 2, primary ? PINK : danger ? 0x60333f : off || kind == Kind.REMOVE ? CARD : 0x38435c);
        b.rect(2, 0, w - 4, 1, primary ? 0xffd8ed : danger ? RED : 0x57647d);
        b.rect(1, h - 3, w - 2, 1, primary ? 0xb5818f : danger ? 0x44242d : 0x283041);
        int inset = kind == Kind.FAVORITE ? 14 : 0;
        if (inset > 0) b.star(8, 6);
        int limit = w - inset - 6;
        FontSize size = scope.width(text, BODY, primary) > limit ? SMALL : BODY;
        int width = scope.width(text, size, primary);
        int color = off ? 0xafbcd4 : primary ? INK : danger ? 0xffcbc4 : kind == Kind.REMOVE ? RED : WHITE;
        b.canvas.at((w + inset - Math.min(width, limit)) / 2, h / 2 - 4, bounded(Math.clamp(width, 1, limit), text, size, color, primary, false));
        return b.canvas.build();
    }

    void arrow(int x, int y, boolean next, int color) {
        int tail = x + (next ? 0 : 2);
        rect(tail, y, 1, 2, color);
        rect(tail, y + 3, 1, 2, color);
        rect(x + 1, y + 1, 1, 3, color);
        rect(x + (next ? 2 : 0), y + 2, 1, 1, color);
    }

    void pageKey(int y, boolean next, Text label, A action) {
        var b = new CherryPanel<A>(scope, 27, 16);
        b.tile(0, 0, 27, 16, action == null ? CARD : 0x30394f);
        b.arrow(12, 6, next, action == null ? 0xafbcd4 : PINK);
        Node<A> button = b.canvas.build();
        if (action != null) button = Node.target(label, action, button).key(next ? "pager.NEXT" : "pager.PREVIOUS");
        canvas.at(next ? 261 : 182, y-4, button);
    }

    private static Node<?> landscape() {
        var p = new CherryPanel<Void>(null, 76, 25);
        p.rect(5, 14, 66, 11, 0x70446a);
        p.rect(11, 17, 54, 8, 0xb26088);
        p.rect(17, 20, 42, 5, 0xffadad);
        for (int i = 0; i < 7; i++) {
            p.rect(3 + (i * 17 + 7) % 70, 2 + i * 7 % 16, i % 2 + 1, 1, i % 2 == 0 ? 0xb26088 : PINK);
        }
        p.tile(36, 3, 8, 8, 0xffedba);
        for (int i = 0; i < 2; i++) {
            int x = 23 + i * 32, h = 12 + i * 2;
            for (int k = h; k > 0; k -= 2) {
                p.rect(x - k, 23 - h + k, 2 * k, 2, 0x70446a);
            }
        }
        p.rect(44, 17, 13, 7, INK);
        for (int j = 0; j < 4; j++) p.rect(42 + 2*j, 16 - j*2, 17 - 4*j, 2, INK);
        p.rect(46, 19, 2, 3, 0xffdc81);
        p.rect(53, 19, 2, 3, 0xffdc81);
        p.rect(0, 23, 12, 2, INK);
        p.rect(58, 23, 18, 2, INK);
        int[] heights = {13, 18, 11, 8, 10, 16};
        for (int i = 0; i < heights.length; i++) {
            int x = i < 4 ? 5 + i * 5 : 65 + (i - 4) * 5, h = heights[i], step = (h - 3) / 3;
            p.rect(x - 1, 25 - h, 2, h, INK);
            for (int k = 1; k <= 3; k++) p.rect(x - k, 27 - h + (k - 1) * step, 2*k, step, INK);
        }
        p.tile(1, 10, 11, 7, 0xb26088);
        p.tile(7, 12, 11, 7, PINK);
        p.tile(14, 14, 11, 7, 0xb26088);
        return p.canvas.build();
    }
}
