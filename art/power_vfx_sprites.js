// Draws the power VFX art inside Blockbench and writes it into the resource pack: particle sprites (white, tinted in game),
// the fireball and meteor entity textures, and the Pyromancer, Stormcaller and Voidwalker power and ability icons.
// Run from Blockbench (desktop) with: eval(require('fs').readFileSync('D:/BTM/art/power_vfx_sprites.js', 'utf8'))
// Each image is also added as a texture of the open project so it can be inspected or touched up there.
(function () {
    const fs = require('fs');
    const path = require('path');
    const RES = 'D:/BTM/src/main/resources/assets/btm/textures';

    let seed = 1337;
    function rnd() { seed = (seed * 1103515245 + 12345) & 0x7fffffff; return seed / 0x7fffffff; }
    function img(w, h) { return { w, h, d: new Uint8ClampedArray(w * h * 4) }; }
    function px(im, x, y, c) {
        x = Math.round(x); y = Math.round(y);
        if (x < 0 || y < 0 || x >= im.w || y >= im.h) return;
        const i = (y * im.w + x) * 4;
        im.d[i] = c[0]; im.d[i + 1] = c[1]; im.d[i + 2] = c[2]; im.d[i + 3] = c.length > 3 ? c[3] : 255;
    }
    function alpha(im, x, y) { return x < 0 || y < 0 || x >= im.w || y >= im.h ? 0 : im.d[(y * im.w + x) * 4 + 3]; }
    const clamp = (v, a, b) => Math.max(a, Math.min(b, v));

    // ---- particle sprites: white/grey with soft alpha; the game tints them ----
    function glow(size, r, core) {
        const im = img(size, size), c = (size - 1) / 2;
        for (let y = 0; y < size; y++) for (let x = 0; x < size; x++) {
            const d = Math.hypot(x - c, y - c) / r;
            if (d > 1) continue;
            const l = Math.round(255 * clamp(1.15 - d * (1 - core), 0, 1));
            px(im, x, y, [255, l, l > 200 ? 255 : l, Math.round(255 * clamp(1.2 - d, 0, 1))]);
        }
        return im;
    }
    function grey(im) { // luminance only, so tints come out clean
        for (let i = 0; i < im.d.length; i += 4) { const l = Math.max(im.d[i], im.d[i + 1], im.d[i + 2]); im.d[i] = im.d[i + 1] = im.d[i + 2] = l; }
        return im;
    }
    const P = {};
    [3.6, 3.0, 2.3, 1.5].forEach((r, i) => P['particle/ember_' + i] = grey(glow(8, r, 0.35)));

    // Flame tongue: heat falls off with height and with distance from the centre line, with flicker noise.
    for (let f = 0; f < 6; f++) {
        const im = img(16, 16), grow = [0.7, 0.95, 1.0, 0.9, 0.75, 0.55][f], wob = f * 0.9;
        for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
            const h = (15 - y) / (15 * grow);            // 0 at base, 1 at tip
            if (h > 1) continue;
            const cx = 7.5 + Math.sin(h * 3 + wob) * 1.5 * h;
            const half = 6 * grow * Math.pow(1 - h, 0.6) * (h < 0.15 ? 0.6 + h * 2.6 : 1);
            const t = Math.abs(x - cx) / Math.max(half, 0.01);
            if (t > 1) continue;
            const heat = clamp((1 - t) * (1 - h * 0.85) + (rnd() - 0.5) * 0.18 - f * 0.06, 0, 1);
            if (heat < 0.05) continue;
            const l = Math.round(90 + 165 * heat);
            px(im, x, y, [l, l, l, Math.round(255 * clamp(heat * 2.2, 0, 1))]);
        }
        P['particle/flame_' + f] = im;
    }

    // Spark: a four-point star with diagonal glints, shrinking.
    [3.5, 3, 2, 1].forEach((len, i) => {
        const im = img(8, 8), c = 3.5;
        for (let y = 0; y < 8; y++) for (let x = 0; x < 8; x++) {
            const dx = Math.abs(x - c), dy = Math.abs(y - c);
            const arm = (dx < 0.6 && dy < len + 0.1) || (dy < 0.6 && dx < len + 0.1);
            const diag = Math.abs(dx - dy) < 0.6 && dx < len * 0.5;
            if (!arm && !diag) continue;
            const d = Math.max(dx, dy) / (len + 0.5);
            const l = Math.round(255 - 80 * d);
            px(im, x, y, [l, l, l, diag && !arm ? 150 : 255]);
        }
        P['particle/spark_' + i] = im;
    });

    // Void mote: a hollow ring that closes into a dot.
    [[3.2, 1.2], [2.6, 1.3], [2.0, 1.6], [1.4, 2]].forEach(([r, w], i) => {
        const im = img(8, 8), c = 3.5;
        for (let y = 0; y < 8; y++) for (let x = 0; x < 8; x++) {
            const d = Math.abs(Math.hypot(x - c, y - c) - r * (i === 3 ? 0 : 1));
            if (d > w) continue;
            const l = Math.round(255 - 90 * d / w);
            px(im, x, y, [l, l, l, Math.round(255 * (1 - 0.6 * d / w))]);
        }
        P['particle/void_mote_' + i] = im;
    });

    // Shockwave ring, drawn flat on the ground: thick and bright, thinning and fading.
    [[3.2, 255], [2.6, 230], [1.9, 190], [1.3, 140]].forEach(([w, a], i) => {
        const im = img(32, 32), c = 15.5, r = 13.5;
        for (let y = 0; y < 32; y++) for (let x = 0; x < 32; x++) {
            const dist = Math.hypot(x - c, y - c), d = dist - r;
            const inner = d < 0 ? clamp(1 + d / (w * 2.2), 0, 1) : clamp(1 - d / (w * 0.6), 0, 1); // soft trailing edge inside
            if (inner <= 0) continue;
            const l = Math.round(170 + 85 * inner);
            px(im, x, y, [l, l, l, Math.round(a * inner * inner)]);
        }
        P['particle/shockwave_' + i] = im;
    });

    // ---- fireball and meteor textures (64x64 box UV for geo/entity/fireball.geo.json) ----
    function region(im, u, v, w, h, colour) {
        for (let y = v; y < v + h; y++) for (let x = u; x < u + w; x++) px(im, x, y, colour(x - u, y - v, rnd()));
    }
    function mix(a, b, t) { return a.map((v, i) => Math.round(v + (b[i] - v) * t)); }
    function ramp(stops, t) {
        t = clamp(t, 0, 0.999) * (stops.length - 1);
        const i = Math.floor(t);
        return mix(stops[i], stops[i + 1], t - i);
    }
    const FIRE = [[120, 16, 4, 150], [214, 58, 10, 190], [255, 122, 26, 220], [255, 211, 77, 240], [255, 250, 215, 255]];
    function orb(core, inner, outer, tail) {
        const im = img(64, 64);
        region(im, 0, 0, 16, 8, (x, y, n) => core(n));
        region(im, 0, 8, 24, 12, (x, y, n) => inner(n, y / 12));
        region(im, 0, 20, 32, 16, (x, y, n) => outer(n, y / 16, x));
        region(im, 0, 36, 14, 7, (x, y, n) => tail(n, 0.9));
        region(im, 16, 36, 12, 6, (x, y, n) => tail(n, 0.6));
        region(im, 30, 36, 10, 5, (x, y, n) => tail(n, 0.3));
        return im;
    }
    P['entity/fireball'] = orb(
        n => ramp(FIRE, 0.85 + n * 0.15),
        (n, y) => mix(ramp(FIRE, 0.55 + n * 0.35), [0, 0, 0, 0], 0).map((v, i) => i === 3 ? Math.round(150 + n * 80) : v),
        (n, y, x) => { const c = ramp(FIRE, 0.15 + n * 0.45); c[3] = (x + Math.floor(y * 16)) % 3 === 0 && n < 0.4 ? 0 : Math.round(60 + n * 90); return c; },
        (n, heat) => { const c = ramp(FIRE, heat * 0.6 + n * 0.35); c[3] = Math.round(110 + heat * 110 * n); return c; });
    const ROCK = [[28, 20, 18], [52, 38, 32], [78, 58, 46]];
    P['entity/meteor'] = orb(
        n => n > 0.86 ? ramp(FIRE, 0.7 + n * 0.3) : ramp(ROCK, n).concat([255]),   // rock with glowing cracks
        (n, y) => { const c = ramp(FIRE, 0.45 + n * 0.4); c[3] = Math.round(120 + n * 80); return c; },
        (n, y, x) => { const c = ramp(FIRE, 0.05 + n * 0.45); c[3] = n < 0.3 ? 0 : Math.round(50 + n * 90); return c; },
        (n, heat) => { const c = ramp(FIRE, heat * 0.55 + n * 0.35); c[3] = Math.round(100 + heat * 120 * n); return c; });

    // ---- 16x16 icons: shapes filled by "heat", shaded, then outlined like the other icons ----
    const PAL = { h: [255, 248, 200], l: [255, 211, 77], m: [255, 122, 26], d: [200, 54, 10], r: [122, 22, 6], o: [52, 12, 2] };
    function heatColour(t, pal) { pal = pal || PAL; return t > 0.8 ? pal.h : t > 0.6 ? pal.l : t > 0.38 ? pal.m : t > 0.18 ? pal.d : pal.r; }
    function icon(field, extras, pal) {
        pal = pal || PAL;
        const im = img(16, 16);
        for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
            const v = field(x, y);
            if (v == null) continue;
            px(im, x, y, Array.isArray(v) ? v : heatColour(v, pal));
        }
        const out = [];
        for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
            if (alpha(im, x, y)) continue;
            if (alpha(im, x - 1, y) || alpha(im, x + 1, y) || alpha(im, x, y - 1) || alpha(im, x, y + 1)) out.push([x, y]);
        }
        out.forEach(([x, y]) => px(im, x, y, pal.o));
        if (extras) extras(im);
        return im;
    }
    function flameField(cx, base, w, h, x, y, lean) {
        const t = (base - y) / h;
        if (t < 0 || t > 1) return null;
        const c = cx + (lean || 0) * t * t;
        const half = w * Math.pow(1 - t, 0.75) * (t < 0.2 ? 0.75 + t * 1.25 : 1);
        const s = Math.abs(x - c) / half;
        if (s > 1) return null;
        return clamp((1 - s) * 0.9 + (1 - t) * 0.35 - 0.12, 0, 1);
    }
    // A comet: a head disc plus a tapering tail from (hx,hy) towards (tx,ty).
    function cometField(hx, hy, r, tx, ty, x, y) {
        const dx = tx - hx, dy = ty - hy, len = Math.hypot(dx, dy);
        const along = ((x - hx) * dx + (y - hy) * dy) / len, across = Math.abs((x - hx) * dy - (y - hy) * dx) / len;
        const head = Math.hypot(x - hx, y - hy);
        if (head <= r) return clamp(1 - head / r * 0.7 + (hx - x + hy - y) * 0.03, 0, 1);
        if (along < 0 || along > len) return null;
        const half = r * (1 - along / len) * (1 + 0.25 * Math.sin(along * 1.7));
        if (across > half) return null;
        return clamp((1 - along / len) * 0.75 - across / Math.max(half, 0.1) * 0.25, 0.05, 1);
    }
    const I = {};
    I['power/pyromancer'] = icon((x, y) => {
        const big = flameField(7.5, 14.5, 5.6, 13.5, x, y, 1.2);
        const left = flameField(3.2, 14.5, 2.4, 7, x, y, -1);
        const right = flameField(12, 14.5, 2.2, 6, x, y, 1);
        const v = [big, left == null ? null : left * 0.7, right == null ? null : right * 0.7].filter(v => v != null);
        return v.length ? Math.max(...v) : null;
    });
    I['ability/fireball'] = icon((x, y) => cometField(9.8, 5.8, 3.9, 0.5, 15.5, x, y));
    I['ability/flame_dash'] = icon((x, y) => {
        if (y === 3 && x >= 1 && x <= 5 || y === 12 && x >= 0 && x <= 4) return null;
        return cometField(11.8, 8, 3.2, -1, 8, x, y);
    }, im => {
        for (let x = 1; x <= 6; x++) px(im, x, 3, x < 4 ? PAL.d : PAL.m);
        for (let x = 0; x <= 5; x++) px(im, x, 12, x < 3 ? PAL.d : PAL.m);
    });
    // A ring of fire seen from above: a bright band with flame tongues licking outwards.
    I['ability/inferno_ring'] = icon((x, y) => {
        const dx = x - 7.5, dy = y - 7.5, r = Math.hypot(dx, dy), ang = Math.atan2(dy, dx);
        const band = Math.abs(r - 4.4);
        if (band < 1.3) return clamp(0.95 - band * 0.35, 0, 1);
        const k = (ang / (Math.PI * 2) * 8 + 8.25) % 1;          // 8 tongues, slightly swirled
        const len = r - 5.6, half = (1 - Math.abs(k - 0.5) * 2);
        if (r > 5.6 && len < 2.6 * half) return clamp(0.55 - len * 0.15, 0.05, 1);
        return null;
    });
    I['ability/meteor'] = icon((x, y) => {
        const rock = Math.hypot(x - 5, y - 10.5);
        if (rock <= 3.7) {
            const crack = (x + y * 2) % 5 === 0 && rock < 3;
            return crack ? PAL.l : rock > 3 ? PAL.m : (x + y < 15 ? [104, 78, 62] : [58, 42, 36]);
        }
        return cometField(5, 10.5, 4.2, 15.5, 0, x, y);
    });
    I['ability/ember_soul'] = icon((x, y) => {
        const hx = (x - 7.5) / 6.6, hy = -(y - 7.2) / 6.2 + 0.05;
        const heart = Math.pow(hx * hx + hy * hy - 0.62, 3) - hx * hx * hy * hy * hy * 0.9; // heart curve, point down
        if (heart > 0) return null;
        const f = flameField(7.5, 13, 3.6, 10, x, y, 0.6);
        return f != null ? Math.max(0.55, f) : (x + y < 13 ? 0.32 : 0.2);
    }, im => {
        [[1, 1], [14, 2], [13, 14], [2, 13]].forEach(([x, y]) => px(im, x, y, PAL.l));
    });

    // ---- Stormcaller icons: white-hot cores, cyan and deep blue, outlined in navy ----
    const STORM = { h: [255, 255, 255], l: [190, 240, 255], m: [111, 216, 255], d: [46, 139, 255], r: [24, 70, 160], o: [8, 22, 52] };
    function inPoly(pts, x, y) {
        let inside = false;
        for (let i = 0, j = pts.length - 1; i < pts.length; j = i++) {
            const [xi, yi] = pts[i], [xj, yj] = pts[j];
            if ((yi > y) !== (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside;
        }
        return inside;
    }
    function segDist(x, y, [ax, ay], [bx, by]) {
        const dx = bx - ax, dy = by - ay, t = clamp(((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy), 0, 1);
        return Math.hypot(x - ax - t * dx, y - ay - t * dy);
    }
    function lineDist(x, y, pts) { let d = 99; for (let i = 0; i + 1 < pts.length; i++) d = Math.min(d, segDist(x, y, pts[i], pts[i + 1])); return d; }
    // A bolt polygon, lit from the top left.
    function bolt(pts, x, y) { return inPoly(pts, x + 0.5, y + 0.5) ? clamp(1.05 - (x + y) / 45, 0.62, 1) : null; }
    I['power/stormcaller'] = icon((x, y) => {
        const b = bolt([[9, 7], [5.5, 12], [8, 12], [6, 16], [11.5, 10], [9, 10], [11, 7]], x, y);
        if (b != null) return b;
        const cloud = Math.hypot(x - 4.5, y - 6) < 3 || Math.hypot(x - 8.5, y - 4.5) < 3.8 || Math.hypot(x - 12, y - 6.2) < 2.8 || (y >= 5.5 && y <= 8 && x >= 3 && x <= 13);
        return cloud ? (y < 4 + (x % 3 === 0 ? 1 : 0) ? 0.45 : y < 6.5 ? 0.3 : 0.2) : null;
    }, null, STORM);
    I['ability/lightning_bolt'] = icon((x, y) => bolt([[10, 0], [3, 9], [7.5, 9], [4.5, 16], [13, 6.5], [8.5, 6.5], [12.5, 0]], x, y), im => {
        [[2, 14], [1, 12], [8, 15], [13, 13]].forEach(([x, y]) => px(im, x, y, STORM.l));
    }, STORM);
    I['ability/chain_lightning'] = icon((x, y) => {
        const nodes = [[2.5, 12.5], [8, 3.5], [13, 11]];
        for (const [nx, ny] of nodes) { const d = Math.hypot(x - nx, y - ny); if (d < 2) return d < 1 ? 1 : 0.55; }
        const d = Math.min(lineDist(x, y, [[2.5, 12.5], [6, 9.5], [4.5, 7], [8, 3.5]]), lineDist(x, y, [[8, 3.5], [10, 8], [11, 6.5], [13, 11]]));
        return d < 0.6 ? 0.9 : d < 1.1 ? 0.45 : null;
    }, null, STORM);
    I['ability/thunder_leap'] = icon((x, y) => {
        if (inPoly([[8, 0.5], [2.5, 6.5], [13.5, 6.5]], x + 0.5, y + 0.5)) return clamp(1 - y / 14, 0.6, 1);
        if (x >= 6 && x <= 9 && y > 6 && y <= 10) return x === 6 ? 0.7 : 0.55;
        const e = Math.hypot((x - 7.5) / 6.8, (y - 13.2) / 1.9);
        if (Math.abs(e - 0.85) < 0.2) return x % 4 === 1 ? 0.95 : 0.5;
        return null;
    }, null, STORM);
    I['ability/storm_shield'] = icon((x, y) => {
        const half = y <= 7 ? 6.5 : 6.5 * (1 - (y - 7) / 8.3);
        const edge = half - Math.abs(x - 7.5);
        if (y < 1 || y > 15 || edge < 0) return null;
        const b = bolt([[9.5, 3], [5, 9], [7.5, 9], [6, 13.5], [11, 7], [8.5, 7], [10.5, 3]], x, y);
        if (b != null) return b;
        return edge < 1 || y < 2 ? 0.5 : 0.22;
    }, null, STORM);
    I['ability/static_charge'] = icon((x, y) => {
        const dx = Math.abs(x - 7.5), dy = Math.abs(y - 7.5), far = Math.max(dx, dy), near = Math.min(dx, dy);
        if (near < 1.6 * (1 - far / 7.2)) return clamp(1.05 - far / 8, 0.3, 1);
        if (Math.abs(dx - dy) < 0.8 && far < 3.5) return 0.5;
        return null;
    }, im => {
        [[1, 2], [2, 1], [13, 1], [14, 2], [1, 13], [14, 14], [13, 13]].forEach(([x, y]) => px(im, x, y, STORM.m));
    }, STORM);

    // ---- Voidwalker icons: pale-violet highlights over violet and deep purple, outlined near-black ----
    const VOID = { h: [240, 226, 255], l: [200, 160, 255], m: [155, 92, 255], d: [96, 40, 180], r: [42, 11, 74], o: [12, 3, 24] };
    I['power/voidwalker'] = icon((x, y) => {
        const dx = x - 7.5, dy = y - 7.5, r = Math.hypot(dx, dy), a = Math.atan2(dy, dx);
        if (r > 7.2) return null;
        if (r < 1.8) return VOID.r.concat([255]);           // the dark heart
        const arm = Math.cos(a * 3 + r * 0.95);              // three arms winding inwards
        return arm > 0.35 ? clamp(1.1 - r / 9, 0.4, 1) : arm > -0.2 ? 0.3 : 0.12;
    }, null, VOID);
    function slit(cx, top, bottom, x, y) {                   // a rift: a thin tapering tear with a dark core
        if (y < top || y > bottom) return null;
        const t = (y - top) / (bottom - top), half = 1.6 * Math.sin(t * Math.PI), d = Math.abs(x - cx - Math.sin(y * 1.3) * 0.5);
        return d > half ? null : d < half * 0.4 ? VOID.r.concat([255]) : d < half * 0.75 ? 0.5 : 0.85;
    }
    I['ability/void_step'] = icon((x, y) => {
        const a = slit(3, 2, 14, x, y), b = slit(12, 1, 13, x, y);
        if (a != null) return a;
        if (b != null) return b;
        return y === 7 + (x % 2) && x > 5 && x < 10 && x % 2 === 0 ? 0.65 : null;
    }, null, VOID);
    I['ability/void_lance'] = icon((x, y) => {
        const d = segDist(x, y, [1.5, 14.5], [13, 3]);
        const tip = Math.hypot(x - 13, y - 3);
        if (tip < 2.4) return tip < 1.2 ? 1 : 0.7;
        return d < 0.7 ? VOID.r.concat([255]) : d < 1.5 ? 0.62 : d < 2.1 ? 0.3 : null;
    }, im => {
        [[14, 6], [10, 1], [15, 2]].forEach(([x, y]) => px(im, x, y, VOID.l));
    }, VOID);
    I['ability/gravity_well'] = icon((x, y) => {
        const dx = x - 7.5, dy = y - 7.5, r = Math.hypot(dx, dy);
        if (r < 2.6) return r < 1.9 ? [6, 0, 14, 255] : 0.95;          // black core, bright horizon
        const disc = Math.hypot(dx / 7.2, dy / 2.4);                    // tilted accretion disc
        if (disc < 1 && disc > 0.55) return dx * (dy + 0.5) < 0 ? 0.7 : 0.45;
        const a = Math.atan2(dy, dx), arm = Math.cos(a * 2 - r * 1.1);
        return r < 7 && arm > 0.75 ? 0.25 : null;
    }, null, VOID);
    I['ability/shadow_cloak'] = icon((x, y) => {
        const hood = Math.hypot((x - 7.5) / 5, (y - 6.5) / 5.6) < 1, robe = y >= 6 && y <= 15 && Math.abs(x - 7.5) <= 2.5 + (y - 6) * 0.55;
        if (!hood && !robe) return null;
        const face = Math.hypot((x - 7.5) / 2.8, (y - 7) / 3) < 1;
        if (face) return (y === 7 && (x === 6 || x === 9)) ? VOID.h : [8, 2, 16, 255];
        return x < 7.5 - (y > 10 ? 1 : 0) ? 0.3 : 0.16;
    }, im => {
        [[1, 13], [14, 12], [0, 9], [15, 15]].forEach(([x, y]) => px(im, x, y, VOID.d));
    }, VOID);
    I['ability/abyssal_sight'] = icon((x, y) => {
        const dx = x - 7.5, dy = y - 7.5;
        if (Math.abs(dy) > 5.2 * Math.cos(dx / 7.6 * Math.PI / 2) || Math.abs(dx) > 7.4) return null;   // almond
        const r = Math.hypot(dx, dy);
        if (Math.abs(dx) < 0.8 && Math.abs(dy) < 3.2) return [8, 2, 16, 255];     // slit pupil
        if (r < 3.6) return r < 2.2 ? 1 : 0.68;                                     // glowing iris
        return dy < 0 ? 0.3 : 0.18;
    }, null, VOID);

    // ---- write ----
    const written = [];
    for (const [name, im] of Object.entries(Object.assign({}, P, I))) {
        const canvas = document.createElement('canvas');
        canvas.width = im.w; canvas.height = im.h;
        canvas.getContext('2d').putImageData(new ImageData(im.d, im.w, im.h), 0, 0);
        const url = canvas.toDataURL('image/png');
        const file = path.join(RES, name + '.png');
        fs.mkdirSync(path.dirname(file), { recursive: true });
        fs.writeFileSync(file, Buffer.from(url.split(',')[1], 'base64'));
        if (typeof Texture !== 'undefined' && typeof Project !== 'undefined' && Project) {
            const tex = name.replace('/', '_');
            Texture.all.filter(t => t.name === tex).forEach(t => t.remove(true));
            new Texture({ name: tex }).fromDataURL(url).add(false);
        }
        written.push(name + ' ' + im.w + 'x' + im.h);
    }
    return written;
})();
