// Draws the mod's hologram-style GUI sprites inside Blockbench and writes them into the resource pack.
// Run from Blockbench (desktop) with: eval(require('fs').readFileSync('D:/BTM/art/ui_sprites.js', 'utf8'))
// Each sprite is added as a texture of the open project (so it can be inspected or touched up by hand there),
// then saved as src/main/resources/assets/btm/textures/gui/sprites/<name>.png with its nine-slice .mcmeta.
(function () {
    const fs = require('fs');
    const path = require('path');
    const OUT = 'D:/BTM/src/main/resources/assets/btm/textures/gui/sprites';

    // Palette: deep navy translucent fills, cyan edges, a light highlight, gold for "selected".
    const C = {
        out: [3, 10, 22, 235],      // dark outer outline, separates the frame from bright terrain
        edge: [38, 150, 214, 255],  // cyan edge
        dim: [24, 86, 132, 255],    // dim edge
        light: [150, 232, 255, 255],// highlight / corner brackets
        glow: [40, 110, 170, 120],  // inner glow ring
        fill: [7, 22, 44, 215],     // panel fill
        head: [14, 46, 84, 235],    // header fill
        well: [2, 8, 18, 205],      // slot interior
        gold: [255, 206, 92, 255],
        goldDim: [170, 122, 40, 255],
        white: [235, 250, 255, 255],
        green: [124, 255, 170, 255],
    };

    function img(w, h) {
        return { w, h, d: new Uint8ClampedArray(w * h * 4) };
    }
    function px(im, x, y, c) {
        if (x < 0 || y < 0 || x >= im.w || y >= im.h) return;
        const i = (y * im.w + x) * 4;
        im.d[i] = c[0]; im.d[i + 1] = c[1]; im.d[i + 2] = c[2]; im.d[i + 3] = c[3];
    }
    function get(im, x, y) {
        if (x < 0 || y < 0 || x >= im.w || y >= im.h) return 0;
        return im.d[(y * im.w + x) * 4 + 3];
    }

    // Distance of a pixel from a cut-corner rectangle's edge: 0 = outermost ring, negative = outside the cut corner.
    function ring(w, h, x, y, cut) {
        const dx = Math.min(x, w - 1 - x), dy = Math.min(y, h - 1 - y);
        return Math.min(dx, dy, dx + dy - cut);
    }
    function near(w, h, x, y, len) {
        const dx = Math.min(x, w - 1 - x), dy = Math.min(y, h - 1 - y);
        return dx < len && dy < len;
    }

    // A framed box: rings[k] colours ring k (null = skip), fill for the rest; brackets light the edge ring near corners.
    function box(w, h, o) {
        const im = img(w, h);
        for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
            const r = ring(w, h, x, y, o.cut);
            if (r < 0) continue;
            let c = r < o.rings.length ? o.rings[r] : o.fill;
            if (o.bracket && r === o.bracketRing && near(w, h, x, y, o.bracketLen)) c = o.bracket;
            if (c) px(im, x, y, c);
        }
        return im;
    }

    // Glyph from rows of '#' (main), '+' (highlight); a dark outline is added round it.
    function glyph(rows, main, hi) {
        const h = rows.length + 2, w = rows[0].length + 2;
        const im = img(w, h);
        rows.forEach((row, y) => [...row].forEach((ch, x) => {
            if (ch === '#') px(im, x + 1, y + 1, main);
            if (ch === '+') px(im, x + 1, y + 1, hi);
        }));
        const solid = (x, y) => get(im, x, y) > 0 && !(im.d[(y * w + x) * 4] === C.out[0] && im.d[(y * w + x) * 4 + 1] === C.out[1] && im.d[(y * w + x) * 4 + 2] === C.out[2]);
        const marks = [];
        for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
            if (get(im, x, y)) continue;
            for (let j = -1; j <= 1; j++) for (let i = -1; i <= 1; i++) if (solid(x + i, y + j)) { marks.push([x, y]); j = i = 2; }
        }
        marks.forEach(([x, y]) => px(im, x, y, C.out));
        return im;
    }

    const S = {}; // name -> [image, nine-slice border or 0]

    // Main panel: cut corners, cyan edge with light corner brackets, inner glow ring.
    S.panel = [box(32, 32, { cut: 3, rings: [C.out, C.edge, C.glow], fill: C.fill, bracket: C.light, bracketRing: 1, bracketLen: 8 }), 8];
    // Header bar / title plate: brighter fill, plus a light "emitter" tick in each end.
    S.header = (() => {
        const im = box(32, 16, { cut: 3, rings: [C.out, C.edge, C.glow], fill: C.head, bracket: C.light, bracketRing: 1, bracketLen: 6 });
        for (let y = 5; y <= 10; y++) { px(im, 4, y, C.light); px(im, 27, y, C.light); }
        for (let y = 6; y <= 9; y++) { px(im, 6, y, C.edge); px(im, 25, y, C.edge); }
        return [im, { left: 8, right: 8, top: 5, bottom: 5 }];
    })();
    // Inset panel for information: darker, dim edge.
    S.inset = [box(16, 16, { cut: 1, rings: [C.out, C.dim], fill: [4, 14, 30, 200] }), 4];

    // List rows: a left accent bar shows hover (light) and selected (gold).
    function row(edge, fill, accent, top) {
        const im = box(32, 20, { cut: 1, rings: [C.out, edge], fill });
        if (top) for (let x = 3; x < 29; x++) px(im, x, 2, top);
        for (let y = 3; y <= 16; y++) { px(im, 2, y, accent); px(im, 3, y, accent); }
        return [im, 5];
    }
    S.row = row(C.dim, [8, 26, 50, 190], C.dim);
    S.row_hover = row(C.edge, [16, 48, 86, 215], C.light, [40, 110, 170, 160]);
    S.row_selected = row(C.goldDim, [24, 52, 84, 225], C.gold, [120, 100, 50, 150]);

    // Power sockets: a dark well inside a framed ring; brackets mark the state.
    function socket(edge, bracket, glow, fill) {
        const im = box(32, 32, { cut: 3, rings: [C.out, edge, C.out, glow], fill, bracket, bracketRing: 1, bracketLen: 9 });
        return [im, 8];
    }
    S.socket = socket(C.dim, C.edge, [20, 60, 100, 200], C.well);
    S.socket_hover = socket(C.edge, C.light, [40, 110, 170, 220], [6, 20, 40, 215]);
    S.socket_selected = socket(C.edge, C.gold, [120, 96, 40, 220], [10, 24, 44, 215]);

    // HUD: one bar frame, the power badge, ability slots.
    S.hud_frame = [box(16, 16, { cut: 2, rings: [C.out, C.dim], fill: [5, 16, 34, 190], bracket: C.edge, bracketRing: 1, bracketLen: 5 }), 5];
    S.hud_badge = [box(24, 24, { cut: 2, rings: [C.out, C.edge, C.glow], fill: [6, 20, 40, 220], bracket: C.light, bracketRing: 1, bracketLen: 6 }), 6];
    S.hud_slot = [box(20, 20, { cut: 1, rings: [C.out, C.dim], fill: C.well }), 4];
    S.hud_slot_empty = [box(20, 20, { cut: 1, rings: [[3, 10, 22, 150], [24, 70, 110, 150]], fill: [2, 8, 18, 120] }), 4];

    // Buttons.
    function button(edge, fill, top, bracket) {
        const im = box(32, 20, { cut: 2, rings: [C.out, edge], fill, bracket, bracketRing: 1, bracketLen: 5 });
        for (let x = 3; x < 29; x++) px(im, x, 2, top);
        for (let x = 3; x < 29; x++) px(im, x, 17, [3, 10, 22, 120]);
        return [im, 5];
    }
    S.button = button(C.edge, [14, 60, 104, 230], [60, 150, 210, 200], C.light);
    S.button_hover = button(C.light, [26, 96, 156, 240], [150, 232, 255, 220], C.white);

    // Arrows: a 2 px chevron with a light tip.
    function chevron(main, hi, right) {
        const rows = [];
        for (let y = 0; y < 14; y++) {
            const t = Math.abs(y - 6.5), x = Math.round(t * 5 / 6.5);
            let r = '';
            for (let i = 0; i < 8; i++) r += (i === x || i === x + 1) ? (t < 1.5 ? '+' : '#') : (i === x + 2 && t >= 1.5 ? '#' : '.');
            rows.push(right ? [...r].reverse().join('') : r);
        }
        return [glyph(rows, main, hi), 0];
    }
    S.arrow_left = chevron(C.edge, C.light, false);
    S.arrow_left_hover = chevron(C.light, C.white, false);
    S.arrow_right = chevron(C.edge, C.light, true);
    S.arrow_right_hover = chevron(C.light, C.white, true);

    // "Always on" glyph for passive abilities: an infinity loop.
    S.passive = [glyph([
        '.##...##.',
        '#..#.#..#',
        '#...#...#',
        '#..#.#..#',
        '.##...##.',
    ], C.green, C.green), 0];

    // Screen tabs: cut top corners only; the selected tab is brighter, gold along the top, and open at the bottom to join the panel.
    function tab(edge, fill, top, open) {
        const w = 32, h = 16, rings = [C.out, edge], im = img(w, h);
        for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
            const dx = Math.min(x, w - 1 - x), r = Math.min(dx, y, dx + y - 2, open ? 99 : h - 1 - y);
            if (r < 0) continue;
            px(im, x, y, r < rings.length ? rings[r] : fill);
        }
        for (let x = 3; x < w - 3; x++) px(im, x, open ? 1 : 2, top);
        return [im, 5];
    }
    S.tab = tab(C.dim, [8, 26, 50, 190], [24, 70, 110, 160]);
    S.tab_hover = tab(C.edge, [16, 48, 86, 215], [80, 180, 230, 200]);
    S.tab_selected = tab(C.edge, [24, 52, 84, 230], C.gold, true);

    // Skill tree nodes: a socket in small; the state is in the edge and brackets.
    function node(rings, fill, bracket) {
        return [box(24, 24, { cut: 3, rings, fill, bracket, bracketRing: 1, bracketLen: 6 }), 6];
    }
    S.node = node([C.out, C.dim, C.out, [20, 60, 100, 200]], C.well, C.edge);
    S.node_available = node([C.out, [70, 200, 255, 255], C.out, [40, 130, 200, 230]], [8, 30, 56, 225], C.white);
    // Owned: a dim gold edge so the bright pale-gold brackets stand out, over a warm gold-tinted well.
    S.node_owned = node([C.out, C.goldDim, C.out, [150, 112, 40, 230]], [48, 38, 16, 225], [255, 240, 170, 255]);
    S.node_dim = node([[3, 10, 22, 130], [24, 70, 110, 120]], [2, 8, 18, 100], null);
    // Pulsing halo drawn 2 px round an available node: brightest just outside its edge, fading both ways.
    S.node_glow = (() => {
        const im = img(28, 28), a = [50, 150, 110, 40];
        for (let y = 0; y < 28; y++) for (let x = 0; x < 28; x++) {
            const r = ring(28, 28, x, y, 5);
            if (r >= 0 && r < a.length) px(im, x, y, [110, 225, 255, a[r]]);
        }
        return [im, 0];
    })();

    // Tree links: 3 px wide, dark outline, 1 px centre (SkillTreeTab.Link draws them at that shape).
    S.link = [box(3, 3, { cut: 0, rings: [C.out], fill: C.edge }), 1];
    S.link_owned = [box(3, 3, { cut: 0, rings: [C.out], fill: C.gold }), 1];

    // Padlock for nodes gated by an advancement or mastery: light shackle, gold body, dark keyhole (7x9 with outline).
    S.padlock = [glyph([
        '.+++.',
        '+...+',
        '+...+',
        '#####',
        '##.##',
        '##.##',
        '#####',
    ], C.gold, C.light), 0];

    // Write PNGs, mcmeta and Blockbench textures.
    const written = [];
    for (const [name, [im, border]] of Object.entries(S)) {
        const canvas = document.createElement('canvas');
        canvas.width = im.w; canvas.height = im.h;
        const ctx = canvas.getContext('2d');
        ctx.putImageData(new ImageData(im.d, im.w, im.h), 0, 0);
        const url = canvas.toDataURL('image/png');
        const file = path.join(OUT, name + '.png');
        fs.mkdirSync(path.dirname(file), { recursive: true });
        fs.writeFileSync(file, Buffer.from(url.split(',')[1], 'base64'));
        const meta = file + '.mcmeta';
        if (border) fs.writeFileSync(meta, JSON.stringify({ gui: { scaling: { type: 'nine_slice', width: im.w, height: im.h, border } } }, null, 2) + '\n');
        else if (fs.existsSync(meta)) fs.unlinkSync(meta);
        if (typeof Texture !== 'undefined' && typeof Project !== 'undefined' && Project) {
            Texture.all.filter(t => t.name === name).forEach(t => t.remove(true));
            new Texture({ name }).fromDataURL(url).add(false);
        }
        written.push(name + ' ' + im.w + 'x' + im.h + (border ? ' b' + JSON.stringify(border) : ''));
    }
    return written;
})();
