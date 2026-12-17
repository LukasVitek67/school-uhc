// Velký zápas: boti se po začátku PvP sami hledají a bojují, dokud někdo nevyhraje.
// node velky.js <server> <java> <port> <verze> <hráčů> <ffa | počet týmů> [hranice]
// Boti běží po osmi ve vlastních procesech, jinak by brzdil test, a ne server.
const { fork } = require('child_process');
const { Server, run, sleep, check, say, barText } = require('./lib');

if (process.send) worker(); else run(main);

// ------------------------------------------------------------------ proces s boty

function worker() {
  const [, , port, version, ...names] = process.argv;
  const s = new Server('', '', port, version);
  const B = new Map(); const dead = new Set();
  let sides = null, center = null, pvp = false, over = false;

  const join = async name => {
    const b = await s.bot(name); B.set(name, b);
    b.on('death', () => dead.add(name)); b.on('kicked', r => { b.kick = JSON.stringify(r); });
    b.on('messagestr', m => { if (/PvP je aktivní/.test(m)) pvp = true; if (/Vítězí|Remíza/.test(m)) over = true; });
  };

  // Náhradník za živou hru: jdi k nejbližšímu soupeři, jinak ke středu, a sekej.
  const brain = async name => {
    while (!over && !dead.has(name)) {
      await sleep(300 + Math.random() * 150);
      const b = B.get(name);
      if (!b?.entity || b.game.gameMode !== 'survival') continue;
      const me = b.entity.position; let foe = null, best = 40;
      for (const e of Object.values(b.entities)) {
        if (e.type !== 'player' || e === b.entity || !sides[e.username] || sides[e.username] === sides[name]) continue;
        const d = e.position.distanceTo(me); if (d < best) { best = d; foe = e; }
      }
      const [cx, cz] = center;
      await b.lookAt(pvp && foe ? foe.position.offset(0, 1.5, 0) : me.offset(cx - me.x, 1.6, cz - me.z), true).catch(() => {});
      const go = pvp && (foe ? best > 2 : Math.hypot(cx - me.x, cz - me.z) > 4);
      for (const k of ['forward', 'sprint', 'jump']) b.setControlState(k, go);
      if (pvp && foe && best < 3.4) b.attack(foe);
    }
    B.get(name)?.clearControlStates();
  };

  const actions = {
    join: async () => { for (const n of names) await join(n); },
    say: async ({ text }) => { for (const b of B.values()) { b.chat(text); await sleep(60); } await sleep(400); },
    fight: async m => {
      sides = m.sides; center = m.center;
      for (const [n, b] of B) { const i = b.inventory.items().find(x => x.name === 'stone_sword'); if (i) await b.equip(i, 'hand').catch(() => {}); brain(n); }
    },
    quit: async ({ name }) => { if (dead.has(name)) return 'mrtvý'; B.get(name).quit(); return 'odpojen'; },
    back: async ({ name }) => { await join(name); await sleep(800); return B.get(name).msgs.some(m => /je zpět ve hře/.test(m)); },
    report: async () => [...B.values()].map(b => ({
      name: b.username, health: b.health, mode: b.game?.gameMode, kick: b.kick, pos: b.entity && [b.entity.position.x, b.entity.position.y, b.entity.position.z],
      food: !!b.inventory?.items().some(i => i.name === 'cooked_beef'), team: b.msgs.map(m => m.match(/(?:Tvůj tým|hraješ za tým): (\S+)/)?.[1]).filter(Boolean).pop(),
    })),
  };
  process.on('message', async m => {
    try { process.send({ id: m.id, result: await actions[m.action](m) }); } catch (e) { process.send({ id: m.id, error: e.message }); }
  });
  process.on('disconnect', () => process.exit());
}

// ------------------------------------------------------------------ řízení testu

async function main(s, [count = '60', mode = 'ffa', border = '400']) {
  const N = +count, ffa = mode === 'ffa', teams = ffa ? 2 : +mode;
  await s.conf({ mode: ffa ? 'ffa' : 'teams', teams, 'team-size': Math.min(100, Math.ceil(N / teams)), 'auto-balance': 'ano', 'friendly-fire': 'ne', 'border-start': border, 'border-end': 30, 'grace-seconds': 30, 'shrink-seconds': 100, 'reconnect-seconds': 60, 'final-glow': 'ano', 'show-health': 'ano' });
  const p = await s.prepare();
  console.log(`příprava ${p.chunks} chunků za ${p.seconds.toFixed(0)} s`);

  const workers = []; let next = 0;
  for (let i = 0; i < N; i += 8) {
    const names = Array.from({ length: Math.min(8, N - i) }, (_, k) => 'P' + (i + k));
    const w = fork(__filename, [s.port, s.version, ...names], { stdio: ['ignore', 'ignore', 'ignore', 'ipc'] });
    const waiting = new Map(); w.names = names;
    w.on('message', m => { const [ok, no] = waiting.get(m.id); waiting.delete(m.id); m.error ? no(Error(m.error)) : ok(m.result); });
    w.ask = (action, data = {}) => new Promise((ok, no) => { const id = ++next; waiting.set(id, [ok, no]); w.send({ id, action, ...data }); });
    workers.push(w);
  }
  const all = async (action, data) => (await Promise.all(workers.map(w => w.ask(action, data)))).flat();
  await all('join');
  const A = await s.bot('Poradatel'); await s.ask('op Poradatel'); // řídí zápas a nehraje
  await all('say', { text: '/uhc join' }); await say(A, '/uhc clean', 800);

  const n = s.log.length, t = performance.now();
  A.chat('/uhc start'); await s.wait(/PvP za/, n, 60000); const startMs = performance.now() - t; await sleep(6000);
  const r = await all('report');
  check(N + ' hráčů odstartovalo', r.length === N && r.every(b => b.mode === 'survival'), `${startMs.toFixed(0)} ms, ${barText(A).slice(0, 90)}`);
  const sides = Object.fromEntries(r.map(b => [b.name, ffa ? b.name : b.team]));
  const groups = {}; for (const b of r) (groups[sides[b.name]] ||= []).push(b.pos);
  const sizes = Object.values(groups).map(g => g.length);
  check('strany', sizes.length === (ffa ? N : teams) && Math.max(...sizes) - Math.min(...sizes) <= 1, sizes.length + ' stran po ' + [...new Set(sizes)].join(' nebo '));
  const first = Object.values(groups).map(g => g[0]);
  const near = Math.min(...first.flatMap((a, i) => first.slice(i + 1).map(b => Math.hypot(a[0] - b[0], a[2] - b[2]))));
  check('odstup soupeřů na startu', near > (ffa ? border / (4 * Math.sqrt(N)) : border / teams), near.toFixed(0) + ' bloků');
  check('všichni mají plné životy a jídlo', r.every(b => b.health > 19.8 && b.food), r.filter(b => b.health <= 19.8 || !b.food).map(b => b.name + ':' + b.health).join());

  console.log('životy podle serveru:', [...new Set((await s.ask('execute as @a[gamemode=survival] run data get entity @s Health')).match(/data: [\d.]+/g))].join(' '));
  await s.ask('give @a stone_sword', 1500); await all('fight', { sides, center: s.center });
  await s.wait(/PvP je akt/, n, 60000); const t0 = performance.now();
  const last = workers[workers.length - 1], gone = last.names[last.names.length - 1];
  const ticks = []; let end = null, back = null, sample = 0;
  while (performance.now() - t0 < 360000) {
    const m = (await s.ask('mspt', 400)).match(/([\d,.]+)\/([\d,.]+)\/([\d,.]+), /); if (m) ticks.push(m.slice(1).map(x => parseFloat(x.replace(',', '.'))));
    end = s.log.slice(n).match(/(V\S+z\S+ (?:t\S+m )?\S+!|Rem\S+za!)/); if (end) break;
    if (++sample === 3) { const state = await last.ask('quit', { name: gone }); back = state === 'mrtvý' ? state : sleep(4000).then(() => last.ask('back', { name: gone })); }
    await sleep(2000);
  }
  const log = s.log.slice(n);
  check('zápas má vítěze', !!end, `${((performance.now() - t0) / 1000).toFixed(0)} s od začátku PvP, zabito hráčem ${(log.match(/was slain by/g) || []).length} z ${N}, ${end?.[0]}`);
  back = await back; check('odpojený se uprostřed boje vrátil', back === true || back === 'mrtvý', back);
  const avg = ticks.map(x => x[0]); const worst = Math.max(...ticks.map(x => x[2]));
  check('server stíhá (průměrný tick pod 50 ms)', avg.reduce((a, b) => a + b, 0) / avg.length < 50, `průměr ${(avg.reduce((a, b) => a + b, 0) / avg.length).toFixed(0)} ms, nejhorších 5 s ${Math.max(...avg).toFixed(0)} ms, nejdelší tick ${worst.toFixed(0)} ms`);
  console.log(await s.ask('tps'));
  await sleep(3000); const z = await all('report');
  const [cx, cz] = s.center;
  check('po konci všichni v survivalu', z.every(b => b.mode === 'survival'), z.filter(b => b.mode !== 'survival').map(b => b.name).join());
  check('po konci všichni v lobby', z.every(b => Math.hypot(b.pos[0] - cx, b.pos[2] - cz) < 80), z.filter(b => Math.hypot(b.pos[0] - cx, b.pos[2] - cz) >= 80).map(b => b.name).join());
  check('nikoho nevyhodil server', z.every(b => !b.kick), z.filter(b => b.kick).map(b => b.name + b.kick).join());
  for (const w of workers) w.kill();
}
