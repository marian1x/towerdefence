'use strict';
// The keeper's page. Everything that comes from the server is put into the page as text, never as HTML:
// players choose their own names.

let token = '';
let firstPassword = false;
let refreshTimer = 0;
let range = 30;
const list = { text: '', show: 'all', sort: 'lastSeen', down: true };
const view = document.getElementById('view');

// ------------------------------------------------------------ small tools

/** h('p.dim', {title: 'x'}, 'text', child, [children]) */
function h(what, props, ...children) {
    const [tag, ...classes] = what.split('.');
    const el = document.createElement(tag || 'div');
    if (classes.length) el.className = classes.join(' ');
    if (props instanceof Node || Array.isArray(props) || typeof props !== 'object' || props === null) children.unshift(props);
    else for (const [k, v] of Object.entries(props)) {
        if (k.startsWith('on')) el.addEventListener(k.slice(2), v);
        else if (k in el && k !== 'list') el[k] = v;
        else if (v !== null && v !== undefined && v !== false) el.setAttribute(k, v === true ? '' : v);
    }
    add(el, children);
    return el;
}

function add(el, children) {
    for (const c of children.flat(9)) if (c !== null && c !== undefined && c !== false && c !== '') el.append(c instanceof Node ? c : String(c));
    return el;
}

function svg(tag, attrs, ...children) {
    const el = document.createElementNS('http://www.w3.org/2000/svg', tag);
    for (const [k, v] of Object.entries(attrs)) el.setAttribute(k, v);
    return add(el, children);
}

const num = n => Number(n ?? 0).toLocaleString('en-US');
const date = ms => ms ? new Date(ms).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' }) : 'unknown';
const time = ms => ms ? new Date(ms).toLocaleString('en-GB', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' }) : 'unknown';
const localTime = ms => new Date(ms - new Date(ms).getTimezoneOffset() * 60000).toISOString().slice(0, 16);
const mb = b => b >= 1e9 ? (b / 1e9).toFixed(1) + ' GB' : Math.round(b / 1e6) + ' MB';

function span(ms) {
    const m = Math.max(0, Math.round(ms / 60000));
    if (m < 1) return 'under a minute';
    if (m < 60) return m + ' min';
    if (m < 48 * 60) return Math.floor(m / 60) + ' h ' + String(m % 60).padStart(2, '0') + ' min';
    return Math.floor(m / 1440) + ' days';
}
const ago = (ms, now) => ms ? (now - ms < 60000 ? 'just now' : span(now - ms) + ' ago') : 'unknown';

function toast(text) {
    const t = document.getElementById('toast');
    t.textContent = text;
    t.classList.add('on');
    clearTimeout(toast.timer);
    toast.timer = setTimeout(() => t.classList.remove('on'), 3500);
}

async function call(path, body) {
    const options = body === undefined ? {} : {
        method: 'POST', headers: { 'Content-Type': 'application/json', 'X-AOS-Token': token }, body: JSON.stringify(body),
    };
    let r;
    try {
        r = await fetch('api/' + path, { ...options, credentials: 'same-origin' });
    } catch {
        throw new Error('The server can\u2019t be reached');
    }
    const data = await r.json().catch(() => ({ error: r.status === 429 ? 'Too many requests. Please wait a moment.' : 'The game server doesn\u2019t answer (' + r.status + ')' }));
    if (r.status === 401 && path !== 'login') {
        token = '';
        showLogin();
        throw new Error('Please log in again');
    }
    if (!r.ok || data.error) throw new Error(data.error ?? 'Error ' + r.status);
    return data;
}

/** Sends a change, says so and shows the page again. */
async function change(path, body, done) {
    try {
        await call(path, body);
        toast(done ?? 'Done');
        route();
    } catch (e) {
        toast(e.message);
    }
}

// ------------------------------------------------------------ forms

function field(label, name, value, options = {}) {
    const { hint, type = 'text', choices, rows, ...rest } = options;
    let input;
    if (choices) input = h('select', { name }, choices.map(([v, t]) => h('option', { value: v, selected: String(v) === String(value) }, t)));
    else if (rows) input = h('textarea', { name, rows, value: value ?? '', ...rest });
    else if (type === 'checkbox') return h('label', h('input', { type, name, checked: !!value }), label, hint && h('span.hint', hint));
    else input = h('input', { name, type, value: value ?? '', ...rest });
    return h('label', label, hint && h('span.hint', hint), input);
}

const amount = (label, name, value = '', hint) => field(label, name, value, { type: 'number', min: 0, step: 1, inputMode: 'numeric', hint });

function values(form) {
    const out = {};
    for (const el of form.elements) {
        if (!el.name) continue;
        if (el.type === 'checkbox') out[el.name] = el.checked;
        else if (el.type === 'number') { if (el.value !== '') out[el.name] = Math.trunc(Number(el.value)); }
        else out[el.name] = el.value;
    }
    return out;
}

/** A dialog with fields; [send] gets their values and may throw. */
function ask(title, fields, button, send, options = {}) {
    const fail = h('p.fail', { role: 'alert' });
    const ok = h('button.main' + (options.danger ? '.danger' : ''), { type: 'submit' }, button);
    const form = h('form', { onsubmit: async e => {
        e.preventDefault();
        ok.disabled = true;
        fail.textContent = '';
        try {
            await send(values(form));
            box.close();
            toast(options.done ?? 'Done');
            route();
        } catch (error) {
            fail.textContent = error.message;
        }
        ok.disabled = false;
    } }, h('h2', title), options.text && h('p.dim', options.text), fields, fail,
        h('div.row', h('button', { type: 'button', onclick: () => box.close() }, 'Cancel'), ok));
    const box = h('dialog' + (options.wide ? '.wide' : ''), { onclose: () => box.remove() }, form);
    document.body.append(box);
    box.showModal();
}

const typed = name => field('Type \u201c' + name + '\u201d to confirm', 'confirm', '', { required: true, autocomplete: 'off' });

// ------------------------------------------------------------ tables and charts

function table(columns, rows, options = {}) {
    if (!rows.length) return h('p.dim', options.empty ?? 'Nothing here yet.');
    return h('div.scroll', h('table',
        h('thead', h('tr', columns.map(c => h('th' + (c.num ? '.num' : ''), { scope: 'col' }, c.sort ? h('button', { type: 'button', onclick: c.sort }, c.title) : c.title)))),
        h('tbody', rows.map(r => h('tr' + (options.off?.(r) ? '.off' : ''), columns.map(c => h('td' + (c.num ? '.num' : ''), c.cell(r))))))));
}

function niceTop(max) {
    if (max <= 4) return 4;
    const p = 10 ** Math.floor(Math.log10(max));
    return [1, 2, 4, 5, 10].map(s => s * p).find(s => s >= max);
}

function tip(x, y, value, label) {
    const t = document.getElementById('tip');
    if (value === null) { t.hidden = true; return; }
    t.replaceChildren(h('b', value), h('span', label));
    t.hidden = false;
    const w = t.offsetWidth;
    t.style.left = Math.min(Math.max(8, x - w / 2), innerWidth - w - 8) + 'px';
    t.style.top = Math.max(8, y - t.offsetHeight - 14) + 'px';
}

/** One series over time: columns for days, a line for hours. points: [{label, short, value}] */
function chart(title, unit, points, kind) {
    const box = h('div.chart');
    const card = h('section.card', h('div.charthead', h('h2', title), h('button.small', { type: 'button', onclick: e => {
        const asTable = e.target.textContent === 'Table';
        e.target.textContent = asTable ? 'Chart' : 'Table';
        asTable ? showTable() : draw();
    } }, 'Table')), box);
    const shown = v => num(v) + ' ' + (v === 1 ? unit[0] : unit[1]);

    function showTable() {
        observer.disconnect();
        box.replaceChildren(h('div.charttable', table(
            [{ title: 'When', cell: p => p.label }, { title: title, num: true, cell: p => num(p.value) }], [...points].reverse())));
    }

    function draw() {
        const W = Math.max(260, box.clientWidth || 500), H = 190, L = 34, R = 10, T = 18, B = 24;
        const top = niceTop(Math.max(...points.map(p => p.value)));
        const step = (W - L - R) / points.length;
        const x = i => L + step * (i + 0.5);
        const y = v => T + (H - T - B) * (1 - v / top);
        const el = svg('svg', { viewBox: `0 0 ${W} ${H}`, role: 'group', 'aria-label': title });
        for (const v of [0, top / 2, top]) {
            el.append(svg('line', { x1: L, x2: W - R, y1: y(v), y2: y(v), class: v ? 'gridline' : 'base' }), svg('text', { x: L - 7, y: y(v) + 4, 'text-anchor': 'end' }, num(v)));
        }
        const every = Math.ceil(points.length / Math.max(2, Math.floor((W - L) / 74)));
        points.forEach((p, i) => { if ((points.length - 1 - i) % every === 0) el.append(svg('text', { x: Math.min(x(i), W - R - 16), y: H - 6, 'text-anchor': 'middle' }, p.short)); });
        let best = 0;
        points.forEach((p, i) => { if (p.value >= points[best].value) best = i; });
        if (kind === 'bars') {
            const w = Math.min(24, Math.max(2, step - 2));
            points.forEach((p, i) => {
                const h0 = y(0) - y(p.value), r = Math.min(4, w / 2, h0);
                const l = x(i) - w / 2, t = y(p.value), b = y(0);
                const g = svg('g', { class: 'col', tabindex: 0, role: 'img', 'aria-label': `${p.label}: ${shown(p.value)}` },
                    svg('rect', { class: 'hit', x: x(i) - step / 2, y: T, width: step, height: H - T - B }),
                    p.value > 0 && svg('path', { class: 'bar', d: `M${l} ${b}V${t + r}Q${l} ${t} ${l + r} ${t}H${l + w - r}Q${l + w} ${t} ${l + w} ${t + r}V${b}Z` }));
                const show = () => { const c = g.getBoundingClientRect(); tip(c.left + c.width / 2, c.top + t, shown(p.value), p.label); };
                g.addEventListener('pointerenter', show);
                g.addEventListener('focus', show);
                g.addEventListener('pointerleave', () => tip(0, 0, null));
                g.addEventListener('blur', () => tip(0, 0, null));
                el.append(g);
            });
        } else {
            const d = points.map((p, i) => `${i ? 'L' : 'M'}${x(i)} ${y(p.value)}`).join('');
            const cross = svg('line', { class: 'cross', y1: T, y2: y(0), visibility: 'hidden' });
            const dot = svg('circle', { class: 'dot', r: 5, visibility: 'hidden' });
            const hit = svg('rect', { class: 'hit', x: L, y: 0, width: W - L - R, height: H, tabindex: 0, role: 'img', 'aria-label': `${title}, use the arrow keys` });
            let at = points.length - 1;
            const show = i => {
                at = Math.min(points.length - 1, Math.max(0, i));
                for (const [k, v] of [['x1', x(at)], ['x2', x(at)], ['visibility', 'visible']]) cross.setAttribute(k, v);
                for (const [k, v] of [['cx', x(at)], ['cy', y(points[at].value)], ['visibility', 'visible']]) dot.setAttribute(k, v);
                const c = el.getBoundingClientRect();
                tip(c.left + x(at) * c.width / W, c.top + y(points[at].value), shown(points[at].value), points[at].label);
            };
            const hide = () => { cross.setAttribute('visibility', 'hidden'); dot.setAttribute('visibility', 'hidden'); tip(0, 0, null); };
            hit.addEventListener('pointermove', e => show(Math.floor(((e.clientX - el.getBoundingClientRect().left) * W / el.getBoundingClientRect().width - L) / step)));
            hit.addEventListener('pointerleave', hide);
            hit.addEventListener('focus', () => show(at));
            hit.addEventListener('blur', hide);
            hit.addEventListener('keydown', e => { if (e.key === 'ArrowLeft') show(at - 1); if (e.key === 'ArrowRight') show(at + 1); });
            el.append(svg('path', { class: 'area', d: `${d}L${x(points.length - 1)} ${y(0)}L${x(0)} ${y(0)}Z` }), svg('path', { class: 'line', d }), cross, dot, hit);
        }
        if (points[best].value > 0) el.append(svg('text', { class: 'cap', x: Math.min(W - R - 8, Math.max(L + 8, x(best))), y: y(points[best].value) - 6, 'text-anchor': 'middle', 'pointer-events': 'none' }, num(points[best].value)));
        box.replaceChildren(el);
        observer.observe(box);
    }
    let width = 0;
    const observer = new ResizeObserver(() => { if (box.clientWidth !== width) { width = box.clientWidth; draw(); } });
    observer.observe(box);
    return card;
}

const tile = (label, value, note) => h('div.tile', h('div.label', label), h('div.value', value), note && h('div.note', note));
const tag = (text, kind) => h('span.tag' + (kind ? '.' + kind : ''), text);
const facts = pairs => h('dl.facts', pairs.filter(Boolean).map(([k, v]) => h('div', h('dt', k), h('dd', v))));
const head = (title, ...rest) => h('div.head', h('div.grow', h('h1', title)), rest);
const playerLink = p => p.id ? h('a', { href: '#/player/' + p.id }, p.name) : p.name;

function phaseTag(w, now) {
    if (w.phase === 'ENDED') return tag('Season over');
    if (w.phase === 'LOCKED') return tag('Maintenance', 'warn');
    if (w.startMs > now) return tag('Opens ' + time(w.startMs));
    return tag('Day ' + w.day, 'good');
}

// ------------------------------------------------------------ overview

async function showOverview() {
    const o = await call('overview');
    const today = o.days.at(-1), yesterday = o.days.at(-2);
    const day = d => new Date(d * 86400000);
    const label = d => day(d).toLocaleDateString('en-GB', { weekday: 'short', day: 'numeric', month: 'short', timeZone: 'UTC' });
    const short = d => day(d).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', timeZone: 'UTC' });
    const burned = d => d.blessed + d.charged + d.fueled + d.lured;
    const days = key => o.days.slice(-range).map(d => ({ label: label(d.day), short: short(d.day), value: key === 'burned' ? burned(d) : d[key] }));
    const s = o.system;
    const meter = (name, used, max, text) => {
        const bar = h('div');
        bar.style.width = Math.min(100, 100 * used / max) + '%';
        return [h('div', h('b', name), ' ', h('span.dim', text)), h('div.meter', bar)];
    };
    return [
        head('Overview', h('div.seg', { role: 'group', 'aria-label': 'Days shown' }, [14, 30, 60].map(n =>
            h('button', { type: 'button', 'aria-pressed': String(n === range), onclick: () => { range = n; route(); } }, n + ' days')))),
        o.damaged.map(d => h('section.card.notice.bad', h('b', 'World ' + d.id + ' can\u2019t be opened. '), d.why)),
        o.reports > 0 && h('section.card.notice', h('b', o.reports === 1 ? 'One report waits for you. ' : num(o.reports) + ' reports wait for you. '), h('a', { href: '#/chat' }, 'Look at the chat')),
        h('div.tiles',
            tile('Online now', num(o.online.length), o.parties ? `${o.parties} ${o.parties === 1 ? 'party' : 'parties'} open` : 'peak today ' + num(today.peak)),
            tile('Players today', num(today.players), 'yesterday ' + num(yesterday.players)),
            tile('New today', num(today.newPlayers), 'yesterday ' + num(yesterday.newPlayers)),
            tile('Raids today', num(today.raids), today.raids ? Math.round(100 * today.raidsWon / today.raids) + '% won' : 'none yet'),
            tile('Attacks today', num(today.sieges), today.sieges ? Math.round(100 * today.siegesWon / today.sieges) + '% broke the Keep' : 'between rulers'),
            tile('Camps attacked today', num(today.camps), today.camps ? Math.round(100 * today.campsWon / today.camps) + '% won' : 'none yet'),
            tile('Blows against beasts today', num(today.blows), today.beasts ? num(today.beasts) + (today.beasts === 1 ? ' beast fell' : ' beasts fell') : 'none fell'),
            tile('Jewels set today', num(today.forged), today.forged ? num(today.broken) + ' broke' : 'none yet'),
            tile('Jewels burned today', num(burned(today)), `${num(today.blessed)} blessings, ${num(today.charged)} charges, ${num(today.fueled)} fuel, ${num(today.lured)} lures`),
            tile('Chat lines today', num(today.messages), today.reports ? num(today.reports) + (today.reports === 1 ? ' report' : ' reports') : 'nothing reported'),
            tile('Registered', num(o.players), 'players in total')),
        h('div.cols.two',
            chart('Players per day', ['player', 'players'], days('players'), 'bars'),
            chart('Most online per hour, last 3 days', ['player', 'players'], o.hours.map(p => ({ label: time(p.ms), short: new Date(p.ms).toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit' }), value: p.players })), 'line'),
            chart('New players per day', ['new player', 'new players'], days('newPlayers'), 'bars'),
            chart('Raids per day', ['raid', 'raids'], days('raids'), 'bars'),
            chart('Attacks between rulers per day', ['attack', 'attacks'], days('sieges'), 'bars'),
            chart('Attacks on camps and ruins per day', ['attack', 'attacks'], days('camps'), 'bars'),
            chart('Great beasts brought down per day', ['beast', 'beasts'], days('beasts'), 'bars'),
            chart('Sieges watched per day', ['time', 'times'], days('watched'), 'bars'),
            chart('Chat lines per day', ['line', 'lines'], days('messages'), 'bars'),
            chart('Jewels and artifacts found per day', ['find', 'finds'], days('finds'), 'bars'),
            chart('Jewels burned per day', ['jewel', 'jewels'], days('burned'), 'bars'),
            chart('Jewels fused per day', ['new jewel', 'new jewels'], days('fused'), 'bars'),
            chart('Battles with help from charges per day', ['battle', 'battles'], days('charms'), 'bars'),
            chart('Hunts per day', ['hunt', 'hunts'], days('hunts'), 'bars'),
            chart('Market deals per day', ['deal', 'deals'], days('trades'), 'bars')),
        h('div.cols',
            h('section.card', h('h2', 'Online now'), table([
                { title: 'Player', cell: playerLink },
                { title: 'Where', cell: p => p.party ? 'Party ' + p.party : p.world ? (o.worlds.find(w => w.id === p.world)?.name ?? 'Online city') : 'Menu or offline game' },
                { title: 'Since', num: true, cell: p => span(o.now - p.since) }], o.online, { empty: 'Nobody is online.' })),
            h('section.card', h('h2', 'Worlds'), table([
                { title: 'World', cell: w => h('a', { href: '#/world/' + w.id }, w.name) },
                { title: 'State', cell: w => phaseTag(w, o.now) },
                { title: 'Players', num: true, cell: w => num(w.players - w.ais) }, { title: 'AI', num: true, cell: w => num(w.ais) }], o.worlds, { empty: 'No worlds yet.' })),
            h('section.card', h('h2', 'Game server'),
                meter('Memory', s.memoryUsed, s.memoryMax, mb(s.memoryUsed) + ' of ' + mb(s.memoryMax)),
                meter('Storage', s.diskTotal - s.diskFree, s.diskTotal, mb(s.diskFree) + ' free'),
                facts([['Running for', span(o.now - o.startedMs)], s.load >= 0 && ['Load', s.load.toFixed(2) + ' on ' + s.processors + ' cores'], ['City rules', 'version ' + s.rules], ['Java', s.java]]))),
    ];
}

// ------------------------------------------------------------ worlds

const RULES = [
    ['Speed and income', [
        ['buildSpeed', 'Building speed', 'percent; 200 is twice as fast'], ['income', 'Income', 'percent of the normal income'],
        ['raidCoins', 'Coins from raids', 'percent'], ['builders', 'Builders', '1 to 5'],
        ['storage', 'Storage', 'of each resource per Keep level'], ['plunder', 'Lost raid costs', 'percent of the store']]],
    ['A new city starts with', [['startGold', 'Gold'], ['startWood', 'Wood'], ['startStone', 'Stone'], ['startCoins', 'Coins']]],
    ['Head start for latecomers', [
        ['lateAfterDays', 'From day', 'who joins later gets it; 0 turns it off'], ['lateSpeed', 'Speed', 'percent, for building and income'],
        ['lateKeep', 'Until Keep level', 'then the normal speed returns']]],
    ['Attacks between rulers', [
        ['shieldDays', 'Shield for newcomers', 'days'], ['shieldHours', 'Shield after a lost defence', 'hours; a quarter of it after a won one'],
        ['siegeLoot', 'Loot', 'percent of the store if the whole Keep falls'], ['theft', 'Stolen jewels', 'percent of such victories that take a jewel from outside the vault'], ['sieges', 'Rulers may attack each other', null, 'checkbox']]],
    ['Map and armies', [
        ['marchSpeed', 'Speed of armies', 'percent; at 100 an army needs 10 seconds per cell, about 1 to 5 minutes to a neighbour'],
        ['wilds', 'Loot of camps and ruins', 'percent; 0 takes all of them off the map'],
        ['bosses', 'Hoards of the great beasts', 'percent; 0 means that none come'],
        ['bossMinutes', 'Rage of a beast', 'minutes in which the blows of all armies add up; afterwards its wounds close'],
        ['watching', 'Everybody may watch sieges live', null, 'checkbox']]],
    ['Jewels and artifacts', [
        ['jewels', 'How often they drop', 'percent; 100 is one jewel per 1,500 raiders, 0 is never'],
        ['blessHours', 'A burned jewel blesses for', 'hours, 0 to 72; a great jewel four times as long; 0 means no blessings'],
        ['charges', 'A burned jewel loads the Keep with', 'charges, 0 to 100; its weapons use one in every battle; 0 means they fire for free'],
        ['arkFuel', 'Fuel of the Ark', 'percent; at 100 its five stages burn 26 jewels, 0 is none']]],
    ['Market', [
        ['marketFee', 'Fee', 'percent of the coins paid; they disappear'], ['marketDays', 'Waiting time', 'days until a new ruler may trade'],
        ['market', 'Rulers may trade with each other', null, 'checkbox']]],
    ['Chat and alliances', [
        ['allianceSize', 'Size of an alliance', 'rulers; 0 means no new alliances and no alliance page'],
        ['chat', 'Rulers may write to each other', null, 'checkbox']]],
    ['Season', [
        ['research', 'Speed of great works', 'percent, on top of the building speed; at 100 the Ark leaves after about 170 days at the earliest'],
        ['events', 'Weekly events', null, 'checkbox'],
        ['autoEnd', 'The season ends when the Ark of a player leaves', null, 'checkbox']]],
];
const reached = p => p.era + (p.ark > 0 ? ', Ark ' + p.ark + '/5' : p.works > 0 ? ', ' + p.works + '/5 works' : '');
const ruleFields = rules => RULES.map(([title, fields]) => [h('h3', title), h('div.grid', fields.map(([name, label, hint, type]) =>
    type ? field(label, name, rules[name], { type }) : amount(label, name, rules[name], hint)))]);
const LEVELS = [['EASY', 'Easy'], ['NORMAL', 'Normal'], ['HARD', 'Hard']];
const levelName = l => LEVELS.find(([v]) => v === l)?.[1] ?? l;
const aiFields = ai => [h('div.grid',
    amount('Number of AI rulers', 'aiCount', ai.count, '0 to 50; 0 sends them all away'),
    field('How well they play', 'aiLevel', ai.level ?? '', { choices: [['', 'A mixture'], ...LEVELS] }),
    amount('Head start', 'aiHeadStart', ai.headStartDays, 'days a new AI has already played')),
    field('Make room for players', 'aiMakeRoom', ai.makeRoom, { type: 'checkbox', hint: 'One AI leaves for every real player, so the number above is all rulers together.' }),
    field('They attack other rulers', 'aiSieges', ai.sieges, { type: 'checkbox', hint: 'Newcomers are safe behind their shield.' })];
function takeAi(v) {
    const { aiCount, aiLevel, aiHeadStart, aiMakeRoom, aiSieges, ...rest } = v;
    return { ...rest, ai: { count: aiCount ?? 0, level: aiLevel || null, headStartDays: aiHeadStart ?? 0, makeRoom: aiMakeRoom, sieges: aiSieges } };
}
function takeRules(v) {
    const rules = {};
    for (const [, fields] of RULES) for (const [name] of fields) { if (name in v) rules[name] = v[name]; delete v[name]; }
    return { ...v, rules };
}

async function showWorlds() {
    const all = await call('worlds');
    return [
        head('Worlds', h('button.main', { type: 'button', onclick: () => createWorld(all.defaults, all.aiDefaults) }, 'New world')),
        all.damaged.map(d => h('section.card.notice.bad', h('b', 'World ' + d.id + ' can\u2019t be opened. '), d.why)),
        h('section.card', table([
            { title: 'World', cell: w => [h('a', { href: '#/world/' + w.id }, w.name), h('span.dim.small', ' #' + w.id)] },
            { title: 'State', cell: w => phaseTag(w, all.now) },
            { title: 'New rulers', cell: w => w.phase === 'ENDED' ? '' : w.open ? 'Welcome' : 'Closed' },
            { title: 'Players', num: true, cell: w => num(w.players - w.ais) + ' / ' + num(w.maxPlayers) },
            { title: 'AI rulers', num: true, cell: w => num(w.ais) },
            { title: 'Speed', num: true, cell: w => w.rules.buildSpeed + '%' },
            { title: 'Opened', num: true, cell: w => date(w.startMs) }], all.worlds, { empty: 'There is no world yet. Create the first one.' })),
        all.archived.length > 0 && h('section.card', h('h2', 'Archive'), h('p.dim', 'Archived worlds are closed for players, but nothing in them is lost.'), table([
            { title: 'World', cell: a => '#' + a.id }, { title: 'Archived', cell: a => time(a.sinceMs) },
            { title: '', num: true, cell: a => h('button.small', { type: 'button', onclick: () => change('world/restore', { key: a.key }, 'The world is back') }, 'Bring back') }], all.archived)),
    ];
}

function createWorld(defaults, ai) {
    ask('New world', [
        field('Name', 'name', '', { required: true, maxLength: 24, placeholder: 'Aurora' }),
        field('Opens', 'opens', '', { type: 'datetime-local', hint: 'Leave empty to open it now. Players see the date in their list.' }),
        field('Message to the players', 'message', '', { maxLength: 300 }),
        amount('Most players', 'maxPlayers', 1000),
        h('details', h('summary', 'AI rulers'), aiFields(ai)),
        h('details', h('summary', 'Rules'), ruleFields(defaults)),
    ], 'Create the world', async v => {
        const { opens, ...rest } = takeAi(takeRules(v));
        await call('world/create', { ...rest, startMs: opens ? new Date(opens).getTime() : 0 });
    }, { wide: true, done: 'The world is open' });
}

async function showWorld(id) {
    const { world: w, ranking, finale, alliances, beasts, beastKinds, now } = await call('world?id=' + encodeURIComponent(id));
    const ended = w.phase === 'ENDED';
    const form = h('form', { onsubmit: e => {
        e.preventDefault();
        const { opens, ...rest } = takeRules(values(form));
        change('world/configure', { id: w.id, ...rest, startMs: opens ? new Date(opens).getTime() : 0 }, 'Saved');
    } },
        h('div.grid',
            field('Name', 'name', w.name, { required: true, maxLength: 24 }),
            field('State', 'phase', w.phase, { choices: [['OPEN', 'Open'], ['LOCKED', 'Maintenance: looking only']] }),
            amount('Most players', 'maxPlayers', w.maxPlayers),
            w.players === 0 && field('Opens', 'opens', localTime(w.startMs), { type: 'datetime-local' })),
        field('Message to everybody in this world', 'message', w.message, { maxLength: 300, hint: 'Shown in the list of worlds and in the city.' }),
        field('New rulers are welcome', 'open', w.open, { type: 'checkbox' }),
        h('details', h('summary', 'Rules'), h('p.dim.small', 'Cities first collect what they earned under the old rules. Work already started keeps its time.'), ruleFields(w.rules)),
        h('button.main', { type: 'submit' }, 'Save'));
    const aiForm = h('form', { onsubmit: e => {
        e.preventDefault();
        change('world/configure', { id: w.id, ...takeAi(values(aiForm)) }, 'Saved. They come and go one by one.');
    } }, h('p.dim', 'Rulers played by the server. They build, fight raids and attack like players, by the same rules, and players see an \u201cAI\u201d next to their name. ' +
        'They can\u2019t win the season while a real player takes part.'), aiFields(w.ai), h('button.main', { type: 'submit' }, 'Save'));
    return [
        head(w.name, phaseTag(w, now), h('span.dim', `${num(w.players - w.ais)} players and ${num(w.ais)} AI rulers, opened ${date(w.startMs)}`)),
        !ended && h('div.cols',
            h('section.card', h('h2', 'Settings'), form),
            h('section.card', h('h2', `AI rulers (${num(w.ais)} here now)`), aiForm),
            h('section.card', h('h2', 'Actions'),
                h('div.row',
                    h('button', { type: 'button', onclick: () => giftAll(w) }, 'Gift to everybody'),
                    h('button', { type: 'button', onclick: () => messageAll(w) }, 'Message to everybody'),
                    h('button', { type: 'button', onclick: () => { location.hash = '#/market/' + w.id; } }, 'Market'),
                    h('button', { type: 'button', onclick: () => { location.hash = '#/chat/' + w.id; } }, 'Chat'),
                    h('button.danger', { type: 'button', onclick: () => { location.hash = '#/finale/' + w.id; } }, 'End the season\u2026'),
                    archiveButton(w)))),
        ended && h('section.card', h('h2', 'The season is over'),
            h('p', 'Every visitor sees the Ark leave the winner\u2019s city, followed by this story.'), finale && story(finale),
            h('div.row', h('button', { type: 'button', onclick: () => ask('Reopen ' + w.name, [], 'Reopen', () => call('world/reopen', { id: w.id }), { text: 'The story is removed and the cities go on where they stopped.' }) }, 'Reopen the season'), archiveButton(w))),
        alliances.length > 0 && h('section.card', h('h2', `Alliances (${alliances.length})`), table([
            { title: 'Alliance', cell: a => [h('b', a.name), h('span.dim', ' [' + a.tag + ']')] }, { title: 'Leader', cell: a => a.leader },
            { title: 'Members', num: true, cell: a => num(a.members) + ' / ' + num(w.rules.allianceSize) }, { title: 'Strength', num: true, cell: a => num(a.strength) },
            { title: 'New members', cell: a => a.open ? 'Everybody' : 'On request' }, { title: 'Motto', cell: a => a.motto },
            { title: '', num: true, cell: a => !ended && h('div.row',
                h('button.small', { type: 'button', onclick: () => ask('Change ' + a.name, [field('Name', 'name', a.name, { required: true, maxLength: 20 }), field('Short name', 'tag', a.tag, { required: true, maxLength: 4 }), field('Motto', 'motto', a.motto, { maxLength: 120 })],
                    'Save', v => call('alliance/rename', { world: w.id, alliance: a.id, ...v })) }, 'Rename'),
                h('button.small.danger', { type: 'button', onclick: () => ask('Dissolve ' + a.name, typed(a.name), 'Dissolve', v => call('alliance/dissolve', { world: w.id, alliance: a.id, ...v }), { danger: true, text: 'All members lose their alliance and its chat. This can\u2019t be undone.' }) }, 'Dissolve\u2026')) }], alliances)),
        !ended && h('section.card', h('div.head', h('div.grow', h('h2', 'Great beasts')),
            w.rules.bosses > 0 && h('button', { type: 'button', onclick: () => ask('Send a beast', [h('div.grid',
                field('Beast', 'kind', beastKinds[0].id, { choices: beastKinds.map(k => [k.id, `${k.label} (at least ${k.armies} armies)`]) }),
                amount('Province', 'province', 1), amount('Level', 'level', Math.max(3, ranking[0]?.keep ?? 3), 'about the Keep of the rulers who should fight it'))],
                'Send it', v => call('beast/send', { world: w.id, ...v }), { text: 'It takes the place of a beast that is already there. Everybody reads about it in the chat.', done: 'It has arrived' }) }, 'Send a beast')),
            w.rules.bosses === 0 ? h('p.dim', 'Switched off in the rules.') : table([
                { title: 'Province', num: true, cell: b => b.province + 1 }, { title: 'Beast', cell: b => [b.kind, h('span.dim', ' level ' + b.level)] },
                { title: 'Life', num: true, cell: b => b.there ? num(b.life) + ' / ' + num(b.full) : '' },
                { title: 'State', cell: b => !b.there ? (b.fellMs ? 'Fell ' + ago(b.fellMs, now) : 'Has left') + ', the next one comes in ' + span(Math.max(0, b.backMs - now)) :
                    b.rageMs ? [tag('rages', 'warn'), ' for ' + span(b.rageMs - now)] : 'Leaves in ' + span(Math.max(0, b.leavesMs - now)) },
                { title: 'Blows', cell: b => b.hunters.map(x => x.name + ' ' + x.points).join(', ') },
                { title: '', num: true, cell: b => b.there && h('button.small.danger', { type: 'button', onclick: () => ask('Take the ' + b.kind + ' away?', [], 'Take it away', () => call('beast/remove', { world: w.id, province: b.province + 1 }), { danger: true }) }, 'Take away') }],
                beasts, { empty: 'None yet. The first one comes to a province as soon as somebody there has a Keep of level 3.' })),
        h('section.card', h('h2', 'Ranking'), table([
            { title: '#', num: true, cell: p => p.hidden ? '\u2013' : ranking.filter(q => !q.hidden).indexOf(p) + 1 },
            { title: 'Ruler', cell: p => [p.tag && h('span.dim', '[' + p.tag + '] '), playerLink(p), ' ', p.ai && tag('AI, ' + levelName(p.ai).toLowerCase()), p.shieldMs > now && tag('shield'), p.online && tag('online', 'good'), p.marchTo && tag('marches to ' + p.marchTo), p.banned && tag('banned', 'bad'), p.hidden && tag('not ranked'), p.suspicious > 0 && tag(p.suspicious + ' suspicious raids', 'warn')] },
            { title: 'Keep', num: true, cell: p => p.keep }, { title: 'Age', cell: reached }, { title: 'Next raid', num: true, cell: p => num(p.wave) },
            { title: 'Strength', num: true, cell: p => num(p.strength) },
            { title: 'Raids won / lost', num: true, cell: p => num(p.raidsWon) + ' / ' + num(p.raidsLost) },
            { title: 'Attacks won / lost', num: true, cell: p => num(p.siegesWon) + ' / ' + num(p.siegesLost) },
            { title: 'Defences won / lost', num: true, cell: p => num(p.defended) + ' / ' + num(p.sacked) },
            { title: 'Coins', num: true, cell: p => num(p.coins) }, { title: 'Buildings', num: true, cell: p => p.buildings },
            { title: 'Days', num: true, cell: p => p.daysActive }, { title: 'Last seen', num: true, cell: p => p.ai ? '' : ago(p.lastSeen, now) }],
            ranking, { empty: 'Nobody lives here yet.', off: p => p.hidden || p.banned })),
    ];
}

async function showMarket(id) {
    const { name, stalls, deals, now } = await call('market?id=' + encodeURIComponent(id));
    const who = p => p.playerId ? h('a', { href: '#/player/' + p.playerId }, p.name) : p.name;
    const price = p => [p.coins > 0 && num(p.coins) + ' coins', p.items || p.wants].filter(Boolean).join(' and ') || 'offers only';
    return [
        head('Market of ' + name, h('a', { href: '#/world/' + id }, 'Back to the world')),
        h('section.card', h('h2', `On offer (${stalls.length})`), table([
            { title: 'Item', cell: s => s.item }, { title: 'Seller', cell: s => [who(s), s.ai && [' ', tag('AI')]] }, { title: 'Price', cell: price },
            { title: 'Offers', num: true, cell: s => num(s.bids) }, { title: 'Since', num: true, cell: s => ago(s.sinceMs, now) },
            { title: '', num: true, cell: s => h('button.small.danger', { type: 'button', onclick: () => change('market/close', { world: id, stall: s.id }, 'It is back with its owner') }, 'Take down') }],
            stalls, { empty: 'Nothing is for sale.' })),
        h('section.card', h('h2', 'Latest deals'), h('p.dim', 'Something rare for almost nothing between the same two rulers is the sign of a second account.'), table([
            { title: 'When', cell: d => ago(d.ms, now) }, { title: 'Item', cell: d => d.item }, { title: 'Seller', cell: who }, { title: 'Buyer', cell: d => d.buyer },
            { title: 'Price', cell: price }, { title: 'Fee', num: true, cell: d => num(d.fee) }], deals, { empty: 'No deals yet.' })),
    ];
}

function mutePlayer(id, name) {
    ask(name + ' may not write', [
        field('For how long', 'hours', 24, { choices: [[1, '1 hour'], [24, '1 day'], [72, '3 days'], [168, '1 week'], [720, '30 days'], [0, 'For good']] }),
        field('Reason', 'reason', '', { required: true, maxLength: 300, hint: 'The player sees this text.' })],
        'Silence', v => call('player/mute', { id, reason: v.reason, hours: Number(v.hours) }), { danger: true, done: 'Silenced', text: 'The player can still play and read, but not write to anybody.' });
}

async function showChat(id) {
    const { worlds, lines, reports, words, now } = await call('chat?id=' + encodeURIComponent(id));
    if (!id && worlds.length) { location.replace('#/chat/' + worlds[0].id); return []; }
    const who = l => [l.tag && h('span.dim', '[' + l.tag + '] '), l.playerId ? h('a', { href: '#/player/' + l.playerId }, l.name) : l.name, l.muted && [' ', tag('silenced', 'warn')]];
    const room = l => l.room === 'WORLD' ? 'Everybody' : l.room === 'ALLIANCE' ? l.alliance : 'Private, to ' + l.to;
    const open = reports.filter(r => !r.verdict), old = reports.filter(r => r.verdict);
    const wordForm = h('form', { onsubmit: e => { e.preventDefault(); change('chat/words', values(wordForm), 'Saved'); } },
        field('Words', 'words', words.join('\n'), { rows: 6, hint: 'One per line. They become stars in the chat and can\u2019t be used in names of alliances, on top of the built-in list. A * at the end also catches longer words: spam*' }),
        h('button.main', { type: 'submit' }, 'Save'));
    const sayForm = h('form', { onsubmit: e => { e.preventDefault(); change('chat/say', { world: id, ...values(sayForm) }, 'Said'); } },
        field('Say something to everybody', 'text', '', { required: true, maxLength: 200, hint: 'Shown in the chat of this world with the name \u201cServer\u201d.' }), h('button.main', { type: 'submit' }, 'Say it'));
    return [
        head('Chat', h('div.seg', { role: 'group', 'aria-label': 'World' }, worlds.map(w => h('button', { type: 'button', 'aria-pressed': String(w.id === id), onclick: () => { location.hash = '#/chat/' + w.id; } }, w.name)))),
        h('section.card', h('h2', `Reports (${open.length} open)`), h('p.dim', 'From all worlds. A line that three players have reported is hidden until you decide. Private lines appear only here, and only if one of the two has reported them.'),
            open.length === 0 && h('p.dim', 'Nothing was reported.'),
            open.map(r => h('div.report', h('p.small.dim', `${ago(r.ms, now)}, ${r.worldName}, ${room(r.line)}. ${r.reason}. Reported by ${r.by}`),
                r.before.map(l => h('p.small.dim', who(l), ': ', l.text)), h('p', h('b', who(r.line), ': '), r.line.text, r.line.gone && [' ', tag('hidden', 'warn')]),
                h('div.row',
                    h('button.small.danger', { type: 'button', onclick: () => change('chat/report', { report: r.id, remove: true }, r.line.id ? 'Removed' : 'Closed') }, r.line.id ? 'Remove the line' : 'The report is right'),
                    h('button.small', { type: 'button', onclick: () => change('chat/report', { report: r.id, remove: false }, 'Closed') }, 'Nothing wrong'),
                    r.line.playerId && h('button.small', { type: 'button', onclick: () => mutePlayer(r.line.playerId, r.line.name) }, 'Silence the player\u2026')))),
            old.length > 0 && h('details', h('summary', `Decided (${old.length})`), table([
                { title: 'When', cell: r => ago(r.ms, now) }, { title: 'Who', cell: r => who(r.line) }, { title: 'Text', cell: r => r.line.text }, { title: 'Reason', cell: r => r.reason }, { title: 'Reports', num: true, cell: r => r.count },
                { title: 'Decision', cell: r => tag(r.verdict, r.verdict === 'removed' ? 'bad' : 'good') }], old))),
        h('div.cols', h('section.card', sayForm), h('section.card', wordForm)),
        h('section.card', h('h2', 'Latest lines'), h('p.dim', 'The room for everybody and those of the alliances, the newest first.'), table([
            { title: 'When', cell: l => ago(l.ms, now) }, { title: 'Room', cell: room }, { title: 'Who', cell: l => l.voice === 'NEWS' ? h('span.dim', 'News') : who(l) }, { title: 'Text', cell: l => l.text },
            { title: '', num: true, cell: l => l.voice !== 'NEWS' && h('div.row', h('button.small' + (l.gone ? '' : '.danger'), { type: 'button', onclick: () => change('chat/line', { world: id, line: l.id, gone: !l.gone }, l.gone ? 'It is back' : 'Removed') }, l.gone ? 'Put back' : 'Remove'),
                l.playerId && !l.muted && h('button.small', { type: 'button', onclick: () => mutePlayer(l.playerId, l.name) }, 'Silence\u2026')) }],
            [...lines].reverse(), { empty: 'Nobody has said anything yet.', off: l => l.gone })),
    ];
}

const archiveButton = w => h('button.danger', { type: 'button', onclick: () => ask('Archive ' + w.name, typed(w.name), 'Archive', v => call('world/archive', { id: w.id, ...v }).then(() => { location.hash = '#/worlds'; }),
    { danger: true, text: 'The world disappears for its players. You can bring it back from the archive.' }) }, 'Archive\u2026');

const amounts = () => h('div.grid', amount('Gold', 'gold'), amount('Wood', 'wood'), amount('Stone', 'stone'), amount('Coins', 'coins'));

function giftAll(w) {
    ask('Gift to everybody in ' + w.name, [amounts(), field('Message', 'text', '', { maxLength: 300, placeholder: 'Thank you for playing!' })], 'Send the gift',
        v => call('world/gift', { id: w.id, ...v }), { text: `Every one of the ${num(w.players)} cities gets this.`, done: 'The gift is on its way' });
}

function messageAll(w) {
    ask(w ? 'Message to everybody in ' + w.name : 'Message to all players', field('Message', 'text', '', { rows: 4, required: true, maxLength: 300 }), 'Send',
        v => call('message', { world: w?.id ?? '', ...v }), { text: 'Players see it at once, or the next time they come online.', done: 'Sent' });
}

const story = f => f.heroes.map(x => h('details', h('summary', `${x.rank}. ${x.name}, ${x.title}`), x.paragraphs.map(p => h('p.pre', p)))).concat(f.farewell ? h('p.pre', f.farewell) : []);

async function showFinale(id) {
    const [{ finale: f }, { world: w }] = await Promise.all([call('finale?id=' + encodeURIComponent(id)), call('world?id=' + encodeURIComponent(id))]);
    if (w.phase === 'ENDED') { location.hash = '#/world/' + id; return []; }
    if (!f.heroes.length) return [head('End the season of ' + w.name), h('p', 'Nobody lives in this world yet, so there is no story to tell.')];
    const heroes = f.heroes.map(x => ({ x, title: field('Title', 't', x.title, { maxLength: 80 }), text: field('Story', 's', x.paragraphs.join('\n\n'), { rows: 12, hint: 'An empty line starts a new paragraph.' }) }));
    const farewell = field('Your farewell to the players', 'farewell', '', { rows: 4, maxLength: 1200, hint: 'Shown on the last page, after the three stories.' });
    const value = l => l.querySelector('input, textarea').value;
    return [
        head('End the season of ' + w.name),
        h('section.card.notice', h('b', 'What happens: '), 'all cities stop, and every player sees the Orbital Ark leave the winner\u2019s city, followed by the stories below. ',
            'The stories were written from what these rulers really did. Change whatever you like. ',
            'If somebody here cheated, take them out of the ranking first (on their player page) and come back.'),
        heroes.map(({ x, title, text }) => h('section.card', h('h2', `${x.rank}. ${x.name}`), facts(x.facts.map(q => [q.label, q.value])), h('br'), title, text)),
        f.others.length > 0 && h('section.card', h('h2', 'Also remembered'), h('p', f.others.join(', '))),
        h('section.card', farewell, h('button.main.danger', { type: 'button', onclick: () => ask('End the season now?', typed(w.name), 'End the season', v => call('world/end', {
            id: w.id, ...v, finale: { ...f, farewell: value(farewell), heroes: heroes.map(({ x, title, text }) => ({ ...x, title: value(title), paragraphs: value(text).split(/\n\s*\n/) })) },
        }).then(() => { location.hash = '#/world/' + w.id; }), { danger: true, text: 'The world ends for all players at this moment.', done: 'The Ark is on its way' }) }, 'End the season\u2026')),
    ];
}

// ------------------------------------------------------------ players

const SORTS = { name: p => p.name.toLowerCase(), keep: p => p.keep * 1e6 + p.wave, wave: p => p.wave, playMs: p => p.playMs, firstSeen: p => p.firstSeen, lastSeen: p => p.online ? Infinity : p.lastSeen, stars: p => p.card?.stars ?? -1, sessions: p => p.sessions };

async function showPlayers() {
    const { players, now } = await call('players');
    const holder = h('section.card');
    const SHOW = { all: ['All', () => true], online: ['Online', p => p.online], banned: ['Banned', p => p.ban], watch: ['To watch', p => p.suspicious > 0 || p.warnings > 0 || p.note] };
    const buttons = Object.entries(SHOW).map(([key, [label, test]]) => h('button', { type: 'button', onclick: () => { list.show = key; draw(); } }, `${label} (${players.filter(test).length})`));
    const by = key => () => { if (list.sort === key) list.down = !list.down; else { list.sort = key; list.down = key !== 'name'; } draw(); };
    const title = (key, text) => text + (list.sort === key ? (list.down ? ' \u2193' : ' \u2191') : '');

    function draw() {
        buttons.forEach((b, i) => b.setAttribute('aria-pressed', String(Object.keys(SHOW)[i] === list.show)));
        const q = list.text.trim().toLowerCase();
        const rank = SORTS[list.sort];
        const rows = players.filter(p => SHOW[list.show][1](p) && (!q || p.name.toLowerCase().includes(q) || p.phoneName.toLowerCase().includes(q) || p.id.includes(q)))
            .sort((a, b) => (rank(a) < rank(b) ? -1 : rank(a) > rank(b) ? 1 : 0) * (list.down ? -1 : 1));
        holder.replaceChildren(table([
            { title: title('name', 'Player'), sort: by('name'), cell: p => [playerLink(p), ' ', p.online && tag('online', 'good'), p.ban && tag('banned', 'bad'), p.suspicious > 0 && tag(p.suspicious + ' suspicious raids', 'warn'), p.warnings > 0 && tag(p.warnings + (p.warnings === 1 ? ' warning' : ' warnings'), 'warn')] },
            { title: title('keep', 'Best Keep'), num: true, sort: by('keep'), cell: p => p.keep || '\u2013' },
            { title: title('wave', 'Raid'), num: true, sort: by('wave'), cell: p => p.wave || '\u2013' },
            { title: 'Worlds', num: true, cell: p => p.worlds.length || '\u2013' },
            { title: title('stars', 'Campaign stars'), num: true, sort: by('stars'), cell: p => p.card ? num(p.card.stars) : '\u2013' },
            { title: title('playMs', 'Time online'), num: true, sort: by('playMs'), cell: p => p.playMs ? span(p.playMs) : '\u2013' },
            { title: title('firstSeen', 'Joined'), num: true, sort: by('firstSeen'), cell: p => date(p.firstSeen) },
            { title: title('lastSeen', 'Last seen'), num: true, sort: by('lastSeen'), cell: p => p.online ? 'now' : ago(p.lastSeen, now) }],
            rows.slice(0, 500), { empty: 'No player matches.', off: p => p.ban }), rows.length > 500 ? h('p.dim', `The first 500 of ${num(rows.length)}. Search to find the others.`) : '');
    }
    draw();
    return [
        head('Players', h('button', { type: 'button', onclick: () => messageAll(null) }, 'Message to all players')),
        h('div.row', h('div.search', h('input', { type: 'search', placeholder: 'Name or player number', 'aria-label': 'Search players', value: list.text, oninput: e => { list.text = e.target.value; draw(); } })), h('div.seg', { role: 'group', 'aria-label': 'Show' }, buttons)),
        h('br'), holder,
    ];
}

async function showPlayer(id) {
    const { player: p, cities, log, eras, maxKeep, kinds, now } = await call('player?id=' + encodeURIComponent(id));
    if (p.ai) return [
        head(p.name, tag('AI ruler')),
        h('section.card', h('p', 'This ruler is played by the server. If you remove the city, another AI takes its place; change the number of AI rulers on the page of the world.')),
        cities.map(c => city(p, c, eras, maxKeep, kinds, now)),
        h('section.card', h('h2', 'What was done'), logTable(log, now)),
    ];
    const send = (path, body, done) => change('player/' + path, { id: p.id, ...body }, done);
    const note = h('textarea', { rows: 3, value: p.note, 'aria-label': 'Private note', maxLength: 2000, placeholder: 'Only you can see this.' });
    return [
        head(p.name, p.online ? tag('online for ' + span(now - p.onlineSince), 'good') : h('span.dim', 'last seen ' + ago(p.lastSeen, now)), p.ban && tag('banned', 'bad'), p.mute && tag('silenced', 'warn')),
        p.mute && h('section.card.notice', h('b', p.mute.untilMs ? 'May not write until ' + time(p.mute.untilMs) + '. ' : 'May not write any more. '), 'Reason: ' + p.mute.reason, ' ',
            h('button.small', { type: 'button', onclick: () => send('unmute', {}, 'May write again') }, 'Let them write')),
        p.ban && h('section.card.notice.bad', h('b', p.ban.untilMs ? 'Banned until ' + time(p.ban.untilMs) + '. ' : 'Banned for good. '), 'Reason: ' + p.ban.reason, ' ',
            h('button.small', { type: 'button', onclick: () => send('unban', {}, 'The ban is lifted') }, 'Lift the ban')),
        h('div.cols',
            h('section.card', h('h2', 'Player'), facts([
                ['Number', p.id], p.alias && ['Name on the phone', p.phoneName], ['Joined', date(p.firstSeen)], ['Visits', num(p.sessions)], ['Time online', p.playMs ? span(p.playMs) : '\u2013'],
                ['Warnings', num(p.warnings)], ['Refused orders', num(p.refused)],
                p.card && ['Campaign stars', num(p.card.stars)], p.card && ['Commander rank', num(p.card.rank)], p.card && ['Battles won', num(p.card.battlesWon)], p.card && ['App version', num(p.card.appVersion)]]),
                h('p.dim.small', 'Refused orders are counted since the server started; a few are normal. Campaign numbers come from the player\u2019s own phone.')),
            h('section.card', h('h2', 'Moderation'),
                h('div.row',
                    h('button', { type: 'button', onclick: () => letter(p, 'NEWS') }, 'Message'),
                    h('button', { type: 'button', onclick: () => letter(p, 'WARNING') }, 'Warn'),
                    !p.mute && h('button', { type: 'button', onclick: () => mutePlayer(p.id, p.name) }, 'Silence\u2026'),
                    !p.ban && h('button.danger', { type: 'button', onclick: () => banPlayer(p) }, 'Ban\u2026'),
                    p.online && h('button', { type: 'button', onclick: () => send('kick', {}, 'Disconnected') }, 'Disconnect'),
                    h('button', { type: 'button', onclick: () => ask('Rename ' + p.name, field('New name', 'name', p.alias || p.name, { maxLength: 18, hint: 'Leave it empty to give the player\u2019s own name back.' }), 'Rename', v => call('player/rename', { id: p.id, ...v })) }, 'Rename'),
                    h('button.danger', { type: 'button', onclick: () => ask('Delete ' + p.name, typed(p.name), 'Delete for good', v => call('player/delete', { id: p.id, ...v }).then(() => { location.hash = '#/players'; }),
                        { danger: true, text: 'The player and all their cities are deleted. This can\u2019t be undone. If the phone connects again, it starts as a new player.' }) }, 'Delete\u2026')),
                h('h3', 'Private note'), note,
                h('div.row', h('button.small', { type: 'button', onclick: () => send('note', { note: note.value }, 'Note saved') }, 'Save the note')),
                p.letters.length > 0 && [h('h3', 'Not read yet'), p.letters.map(l => h('p.small.pre', h('span.dim', time(l.sentMs) + ' '), l.text))])),
        cities.length === 0 && h('section.card', h('p.dim', 'This player has no online city.')),
        cities.map(c => city(p, c, eras, maxKeep, kinds, now)),
        h('section.card', h('h2', 'What was done'), logTable(log, now)),
    ];
}

function letter(p, kind) {
    ask(kind === 'WARNING' ? 'Warn ' + p.name : 'Message to ' + p.name, field('Text', 'text', '', { rows: 4, required: true, maxLength: 300 }), 'Send', v => call('player/letter', { id: p.id, kind, ...v }),
        { done: 'Sent', text: kind === 'WARNING' ? 'The player has to confirm that they have read it.' : null });
}

function banPlayer(p) {
    ask('Ban ' + p.name, [
        field('For how long', 'hours', 24, { choices: [[1, '1 hour'], [24, '1 day'], [72, '3 days'], [168, '1 week'], [720, '30 days'], [0, 'For good']] }),
        field('Reason', 'reason', '', { required: true, maxLength: 300, hint: 'The player sees this text.' })],
        'Ban', v => call('player/ban', { id: p.id, reason: v.reason, hours: Number(v.hours) }), { danger: true, done: 'Banned', text: 'The player can\u2019t use the online city, parties or online matches. The city stays as it is.' });
}

const PLACES = { BAG: 'at hand', GROUND: 'on the battlefield', VAULT: 'in the vault', WORN: 'worn by the Keep', MARKET: 'on the market' };
const SOURCES = { FOUND: 'found', WON: 'won in an attack', EVENT: 'event or gift', PURCHASED: 'bought with money', MADE: 'made or bought with coins' };
const steps = n => Array.from({ length: n + 1 }, (_, i) => [i, i]);

function city(p, c, eras, maxKeep, kinds, now) {
    const at = { world: c.worldId, id: p.id };
    const ended = c.phase === 'ENDED';
    const send = (path, body, done) => change('city/' + path, { ...at, ...body }, done);
    const d = c.deeds;
    return h('section.card', h('div.head', h('div.grow', h('h2', 'City in ', h('a', { href: '#/world/' + c.worldId }, c.worldName))),
        c.raidSince && tag('fighting a raid since ' + span(now - c.raidSince), 'warn'), c.siegeSince && tag('attacking ' + c.siegeOf + ' since ' + span(now - c.siegeSince), 'warn'), c.hidden && tag('not ranked'), c.suspicious > 0 && tag(c.suspicious + ' suspicious raids', 'warn')),
        facts([['Keep', c.keep + ' of ' + maxKeep], c.alliance && ['Alliance', c.alliance], ['Age', reached({ ...c, era: eras.find(e => e.id === c.era)?.label })], ['Great work', c.work ? c.work + ', done in ' + span(c.workEnds - now) : 'none'],
            c.event && ['Event', c.event + ', ' + num(c.points) + ' points'], ['Next raid', num(c.wave)], ['Coins', num(c.coins)],
            ['Gold / wood / stone', `${num(c.gold)} / ${num(c.wood)} / ${num(c.stone)}`], ['Income per hour', `${num(c.income.gold)} / ${num(c.income.wood)} / ${num(c.income.stone)}`],
            ['Raids won / lost', num(Math.max(d.raidsWon, c.wave - 1)) + ' / ' + num(d.raidsLost)], ['Best streak', num(d.bestStreak)], ['Strength', num(c.strength)], ['Shield', c.shieldMs > now ? 'for ' + span(c.shieldMs - now) : 'none'],
            ['Attacks won / lost', num(d.siegesWon) + ' / ' + num(d.siegesLost)], ['Defences won / lost', num(d.defended) + ' / ' + num(d.sacked)],
            c.ai && ['Plays', levelName(c.ai)], c.ai && ['Next visit', c.nextVisit > now ? 'in ' + span(c.nextVisit - now) : 'now'], ['Raiders stopped', num(d.kills)], ['Days active', num(d.daysActive)],
            c.marchTo && ['Army on the road', `${num(c.marchSoldiers)} soldiers, ` + (c.marchHome ? 'home in ' + span(c.marchHome - now) : c.marchArrives > now ? `at ${c.marchTo} in ` + span(c.marchArrives - now) : 'waiting before ' + c.marchTo)],
            ['Camps and ruins taken', num(d.camps ?? 0)], ['Great beasts brought down', num(d.bosses ?? 0)],
            [c.marchTo ? 'Soldiers at home' : 'Soldiers', c.troops.map(t => `${t.count} ${t.name}`).join(', ') || 'none'], ['Walls', num(c.walls)],
            ['Jewels in the army / Keep', '+' + c.armor + ' / +' + c.keepGem], ['Keep archers / cannons', c.keepArchers + ' / ' + c.keepCannons], ['Skin of the Keep', c.skin ?? 'none'],
            ['Charges of the Keep', num(c.charges)], c.blessings.length > 0 && ['Blessings', c.blessings.map(b => b.name + ' for ' + span(b.endsMs - now)).join(', ')], (c.ark > 0 || c.fuel > 0 || c.era === 'CYBERPUNK') && ['Jewels in the tanks of the Ark', num(c.fuel)], ['Jewels used up', num(d.jewelsUsed ?? 0)],
            ['Hunts', num(d.hunts)], ['Finds picked up', num(d.finds)]]),
        c.suspicious > 0 && h('p.dim.small', 'A suspicious raid was reported as over sooner than the game can play it, even at triple speed.'),
        h('br'),
        h('div.row',
            !ended && h('button', { type: 'button', onclick: () => ask('Change this city', [h('div.grid',
                field('Keep level', 'keep', c.keep, { choices: Array.from({ length: maxKeep }, (_, i) => [i + 1, i + 1]) }), field('Age', 'era', c.era, { choices: eras.map(e => [e.id, e.label]) }),
                field('Great works done in this age', 'works', c.works, { choices: steps(4) }), field('Stages of the Ark', 'ark', c.ark, { choices: steps(5), hint: 'only in the last age; 5 ends the season' }),
                amount('Next raid', 'wave', c.wave), amount('Coins', 'coins', c.coins), amount('Gold', 'gold', c.gold), amount('Wood', 'wood', c.wood), amount('Stone', 'stone', c.stone),
                field('Jewels in the army', 'armor', c.armor, { choices: steps(5) }), field('Jewels in the Keep', 'keepGem', c.keepGem, { choices: steps(5) }),
                field('Keep archers', 'keepArchers', c.keepArchers, { choices: steps(3) }), field('Keep cannons', 'keepCannons', c.keepCannons, { choices: steps(3) }),
                amount('Charges of the Keep', 'charges', c.charges), amount('Jewels in the tanks of the Ark', 'fuel', c.fuel))],
                'Save', v => {
                    const body = { ...at };
                    for (const k of ['wave', 'coins', 'gold', 'wood', 'stone', 'charges', 'fuel']) if (k in v && v[k] !== c[k]) body[k] = v[k];
                    for (const k of ['keep', 'works', 'ark', 'armor', 'keepGem', 'keepArchers', 'keepCannons']) if (Number(v[k]) !== c[k]) body[k] = Number(v[k]);
                    if (v.era !== c.era) body.era = v.era;
                    return call('city/set', body);
                }, { text: 'The player sees the change at once. You can take it back in the log.' }) }, 'Edit'),
            !ended && h('button', { type: 'button', onclick: () => ask('Gift to ' + p.name, [amounts(), field('Message', 'text', '', { maxLength: 300 })], 'Send the gift', v => call('city/grant', { ...at, ...v }), { done: 'Sent' }) }, 'Gift'),
            !ended && h('button', { type: 'button', onclick: () => ask('Give an item to ' + p.name, [field('Item', 'kind', kinds[0].id, { choices: kinds.map(k => [k.id, k.label]) }),
                amount('How many', 'count', 1), field('Message', 'text', '', { maxLength: 300 })], 'Give it', v => call('city/item', { ...at, ...v }), { done: 'Sent' }) }, 'Give an item'),
            !ended && h('button.danger', { type: 'button', onclick: () => ask('Penalty for ' + p.name, [amounts(), field('What is it for?', 'text', '', { required: true, maxLength: 300, hint: 'The player sees this text.' })], 'Take it away',
                v => call('city/grant', { ...at, ...v, fine: true }), { danger: true, done: 'The penalty is paid' }) }, 'Penalty\u2026'),
            !ended && c.jobs.length > 0 && h('button', { type: 'button', onclick: () => send('finish', {}, 'Everything is built') }, 'Finish building work'),
            !ended && c.work && h('button', { type: 'button', onclick: () => send('finishwork', {}, 'The great work is done') }, 'Finish the great work'),
            !ended && c.ai && h('button', { type: 'button', onclick: () => ask('How well should ' + p.name + ' play?', field('Level', 'level', c.ai, { choices: LEVELS }), 'Save', v => call('city/ai', { ...at, ...v })) }, 'AI level'),
            !ended && h('button', { type: 'button', onclick: () => ask('Shield for ' + p.name, amount('Hours from now', 'hours', c.shieldMs > now ? Math.ceil((c.shieldMs - now) / 3600000) : 24, '0 takes the shield away'), 'Save', v => call('city/shield', { ...at, ...v }), { text: 'Nobody can attack a city behind a shield. It ends when its ruler attacks somebody.' }) }, 'Shield'),
            !ended && c.siegeSince && h('button', { type: 'button', onclick: () => send('endsiege', {}, 'The siege is called off') }, 'Call off the siege'),
            !ended && c.marchTo && !c.siegeSince && h('button', { type: 'button', onclick: () => send('marchhome', {}, 'The army is home') }, 'Bring the army home'),
            !ended && c.raidSince && h('button', { type: 'button', onclick: () => send('endraid', {}, 'The raid is over') }, 'End the raid'),
            h('button', { type: 'button', onclick: () => send('hide', { hidden: !c.hidden }) }, c.hidden ? 'Put into the ranking' : 'Take out of the ranking'),
            !ended && h('button.danger', { type: 'button', onclick: () => ask('Reset the city of ' + p.name, typed(p.name), 'Reset', v => call('city/reset', { ...at, ...v }), { danger: true, text: 'The player starts again with an empty city. Coins and items are gone too.' }) }, 'Reset\u2026'),
            h('button.danger', { type: 'button', onclick: () => ask('Remove the city of ' + p.name, typed(p.name), 'Remove', v => call('city/remove', { ...at, ...v }), { danger: true, text: 'This can\u2019t be undone.' }) }, 'Remove\u2026')),
        c.jobs.length > 0 && [h('h3', 'Under construction'), c.jobs.map(j => h('p.small', `${j.what} level ${j.level}, ready in ${span(j.endsMs - now)}`))],
        c.sieges.length > 0 && h('details', h('summary', `Attacks and defences (${c.sieges.length})`), table([
            { title: 'When', cell: e => ago(e.ms, now) }, { title: 'What', cell: e => [e.attack ? 'Attacked ' : 'Attacked by ', e.name, e.ai && [' ', tag('AI')]] },
            { title: 'Result', cell: e => e.broken ? 'left' : tag(e.won ? 'Keep broken' : 'held out', e.won === e.attack ? 'good' : 'bad') }, { title: 'Keep damage', num: true, cell: e => e.damage + '%' },
            { title: 'Gold / wood / stone', num: true, cell: e => `${num(e.gold)} / ${num(e.wood)} / ${num(e.stone)}` }, { title: 'Soldiers fallen', num: true, cell: e => num(e.soldiersLost) }], c.sieges)),
        c.items.length > 0 && h('details', h('summary', `Jewels, artifacts and skins (${c.items.length})`), table([
            { title: 'Item', cell: i => i.name }, { title: 'Where', cell: i => PLACES[i.place] }, { title: 'From', cell: i => SOURCES[i.source] }, { title: 'Since', num: true, cell: i => date(i.bornMs) },
            { title: '', num: true, cell: i => !ended && h('button.small.danger', { type: 'button', onclick: () => ask('Take the ' + i.name + '?', [], 'Take it', () => call('city/item', { ...at, item: i.id }), { danger: true }) }, 'Take') }], c.items)),
        h('details', h('summary', `Buildings and towers (${c.structures.length})`), table([
            { title: 'Building', cell: s => [s.name, ' ', (s.power > 0 || s.haste > 0) && tag('jewels +' + s.power + (s.haste ? ' / +' + s.haste : ''))] }, { title: 'Place', num: true, cell: s => s.x + ', ' + s.y }, { title: 'Kills', num: true, cell: s => num(s.kills) },
            { title: 'Level', num: true, cell: s => ended ? s.level : h('select', { 'aria-label': 'Level of ' + s.name, onchange: e => send('structure', { x: s.x, y: s.y, level: Number(e.target.value) }, 'Changed') },
                Array.from({ length: s.max }, (_, i) => h('option', { value: i + 1, selected: i + 1 === s.level }, i + 1))) },
            { title: '', num: true, cell: s => !ended && h('button.small.danger', { type: 'button', onclick: () => send('structure', { x: s.x, y: s.y, level: 0 }, 'Removed') }, 'Remove') }], c.structures)));
}

// ------------------------------------------------------------ log, scores, account

const logTable = (log, now) => table([
    { title: 'When', cell: e => h('span', { title: new Date(e.ms).toLocaleString() }, ago(e.ms, now)) }, { title: 'What', cell: e => tag(e.action) },
    { title: '', cell: e => h('span.pre', e.playerId ? h('a', { href: '#/player/' + e.playerId }, e.text) : e.text) },
    { title: '', num: true, cell: e => e.undone ? h('span.dim', 'taken back') : e.canUndo && h('button.small', { type: 'button', onclick: () => ask('Take this back?', h('p.pre', e.text), 'Take back', () => call('log/undo', { entry: e.id }),
        { text: 'The city returns exactly as it was before this change. What the player did since then is lost.' }) }, 'Take back') }], log, { empty: 'Nothing was changed yet.' });

async function showLog() {
    const { log, now } = await call('log');
    return [head('Log'), h('section.card', logTable(log, now))];
}

async function showScores() {
    const { boards } = await call('scores');
    return [head('Leaderboards'), h('p.dim', 'Boards of the Daily and Weekly Challenge, Endless and the campaign, the latest first.'),
        boards.length === 0 && h('section.card', 'No scores yet.'),
        boards.map((b, i) => h('section.card', h('details', { open: i < 2 }, h('summary', `${b.board} (${b.entries.length})`), table([
            { title: '#', num: true, cell: e => b.entries.indexOf(e) + 1 }, { title: 'Name', cell: e => e.name }, { title: 'Score', num: true, cell: e => num(e.score) },
            { title: 'Stars', num: true, cell: e => e.stars }, { title: 'Wave', num: true, cell: e => e.wave }, { title: 'When', num: true, cell: e => time(e.at) },
            { title: '', num: true, cell: e => h('button.small.danger', { type: 'button', onclick: () => ask(`Remove the score of ${e.name}?`, [], 'Remove', () => call('scores/remove', { board: b.board, name: e.name }), { danger: true, text: `${num(e.score)} points on ${b.board}. This can\u2019t be undone.` }) }, 'Remove') }], b.entries))))];
}

async function showAccount() {
    const fail = h('p.fail', { role: 'alert' });
    const form = h('form', { onsubmit: async e => {
        e.preventDefault();
        const v = values(form);
        if (v.new !== v.again) { fail.textContent = 'The new passwords are different'; return; }
        try {
            await call('password', { old: v.old, new: v.new });
            firstPassword = false;
            form.reset();
            fail.textContent = '';
            toast('The password is changed');
            route();
        } catch (error) { fail.textContent = error.message; }
    } }, h('h2', 'Change the password'),
        field('Current password', 'old', '', { type: 'password', autocomplete: 'current-password', required: true }),
        field('New password', 'new', '', { type: 'password', autocomplete: 'new-password', required: true, minLength: 10, hint: 'At least 10 characters.' }),
        field('New password again', 'again', '', { type: 'password', autocomplete: 'new-password', required: true }), fail, h('button.main', { type: 'submit' }, 'Change'));
    return [head('Account', h('button', { type: 'button', onclick: async () => { await call('logout', {}).catch(() => {}); token = ''; showLogin(); } }, 'Log out')),
        firstPassword && h('section.card.notice', 'You are still using the first password. Please choose your own.'),
        h('section.card', form)];
}

function showLogin() {
    clearTimeout(refreshTimer);
    document.getElementById('top').hidden = true;
    const fail = h('p.fail', { role: 'alert' });
    const button = h('button.main', { type: 'submit' }, 'Log in');
    const form = h('form', { onsubmit: async e => {
        e.preventDefault();
        button.disabled = true;
        try {
            const s = await call('login', { password: form.elements.password.value });
            enter(s);
        } catch (error) { fail.textContent = error.message; }
        button.disabled = false;
    } }, h('h1', 'Ages of Siege'), h('p.dim', 'Server administration'), field('Password', 'password', '', { type: 'password', autocomplete: 'current-password', required: true }), fail, button);
    view.replaceChildren(h('section.card.login', form));
    form.elements.password.focus();
}

// ------------------------------------------------------------ pages

const PAGES = [['', 'Overview', showOverview], ['worlds', 'Worlds', showWorlds], ['players', 'Players', showPlayers], ['chat', 'Chat', showChat], ['scores', 'Leaderboards', showScores], ['log', 'Log', showLog], ['account', 'Account', showAccount]];
const INNER = { world: ['worlds', showWorld], market: ['worlds', showMarket], finale: ['worlds', showFinale], player: ['players', showPlayer] };
let turn = 0;
let shown = '';

async function route() {
    if (!token) return;
    clearTimeout(refreshTimer);
    const mine = ++turn;
    const [page = '', id = ''] = location.hash.replace(/^#\/?/, '').split('/');
    const [section, show] = INNER[page] ?? [page, (PAGES.find(p => p[0] === page) ?? PAGES[0])[2]];
    document.getElementById('nav').replaceChildren(...PAGES.map(([key, label]) => h('a', { href: '#/' + key, 'aria-current': key === section ? 'page' : null }, label)));
    let content;
    try {
        content = await show(decodeURIComponent(id));
    } catch (e) {
        content = [h('section.card.notice.bad', e.message)];
    }
    if (mine !== turn || !token) return;
    tip(0, 0, null);
    const scroll = shown === location.hash ? scrollY : 0;
    view.replaceChildren(add(document.createDocumentFragment(), [content]));
    scrollTo(0, scroll);
    shown = location.hash;
    if (page === '') refreshTimer = setTimeout(refresh, 15000);
}

/** The overview keeps itself up to date while somebody looks at it. */
function refresh() {
    if (document.hidden || view.contains(document.activeElement) || [...view.querySelectorAll('button')].some(b => b.textContent === 'Chart')) refreshTimer = setTimeout(refresh, 5000);
    else route();
}

function enter(s) {
    token = s.token;
    firstPassword = s.firstPassword;
    document.getElementById('top').hidden = false;
    if (firstPassword) location.hash = '#/account';
    route();
}

addEventListener('hashchange', route);
call('session').then(s => s.loggedIn ? enter(s) : showLogin()).catch(e => view.replaceChildren(h('section.card.notice.bad', e.message)));
