// Režimy, nastavení, přihlášky, diváci a pád serveru.
const { run, sleep, check, say, has } = require('./lib');

run(async s => {
  await s.conf({ mode: 'teams', teams: 2, 'team-size': 15, 'auto-balance': 'ano', 'friendly-fire': 'ne', 'border-start': 200, 'border-end': 50, 'grace-seconds': 600, 'shrink-seconds': 60, 'reconnect-seconds': 30, 'starter-food': 10, 'final-heal': 'ano', 'golden-heads': 'ano', 'show-health': 'ano', 'final-glow': 'ano' });

  // příkaz set
  const set = async (t, re) => { const out = await s.ask('uhc set ' + t, 200); check('set ' + t, re.test(out), out.split('INFO]: ').pop()); };
  await set('grace-seconds 10m', /10:00/);
  await set('grace-seconds 90s', /1:30/);
  await set('teams 9', /Neplatn/);
  await set('teams abc', /Neplatn/);
  await set('border-end 500', /nem..e b.t v/);
  await set('nic 5', /nen/);
  await set('teams', /2 a. 8/);
  await set('friendly-fire ano', /ano/);
  await set('friendly-fire ne', /ne/);

  await s.prepare();
  const names = ['Adm', 'Bob', 'Cyr', 'Dan', 'Eva'];
  const B = {};
  for (const n of names) B[n] = await s.bot(n);
  const all = Object.values(B);
  const A = B.Adm;
  await s.ask('op Adm'); await s.ask('deop Bob');
  const clean = async () => { for (const b of all) if (b.health <= 0) b.respawn(); await sleep(500); await say(A, '/uhc clean'); };

  // práva a přihlášky
  check('běžný hráč nemění nastavení', /Pouze pro/.test(await say(B.Bob, '/uhc set teams 3')));
  check('start bez hráčů odmítnut', /alespoň dva/.test(await say(A, '/uhc start')));
  check('neexistující tým', /Takový tým/.test(await say(B.Bob, '/uhc join green')));
  await s.conf({ teams: 4 });
  check('čtvrtý tým po změně', /Žlutí/.test(await say(B.Bob, '/uhc join yellow')));
  check('český název týmu', /Zelení/.test(await say(B.Bob, '/uhc join zelena')));
  await s.conf({ 'team-size': 1 });
  check('plný tým', /plný/.test(await say(B.Cyr, '/uhc join green')));
  await say(A, '/uhc join red'); await say(B.Cyr, '/uhc join'); await say(B.Dan, '/uhc join'); await say(B.Eva, '/uhc join');
  await clean();
  check('moc hráčů na týmy', /Hráčů je 5/.test(await say(A, '/uhc start')));
  await s.conf({ 'team-size': 15 });

  // nevyrovnané týmy
  for (const b of all) await say(b, '/uhc join red', 200);
  await s.conf({ 'auto-balance': 'ne' });
  check('všichni v jednom týmu bez vyrovnání', /ve dvou/.test(await say(A, '/uhc start')));
  await s.conf({ 'auto-balance': 'ano', teams: 3 });
  const go = await say(A, '/uhc start', 1500);
  check('tři týmy vyrovnané 2:2:1', /začíná! 2 : 2 : 1/.test(go), go);
  check('přesunutý hráč to ví', all.some(b => b.msgs.some(m => /Pro vyrovnání hraješ/.test(m))));
  check('během zápasu se nastavení nemění', /už běží/.test(await say(A, '/uhc set teams 2')));
  check('během zápasu se nejde přihlásit', /Zápas běží/.test(await say(B.Bob, '/uhc join')));

  // opozdilec je divák a nenapovídá
  const late = await s.bot('Pozde'); await sleep(800);
  check('opozdilec je divák', late.game.gameMode === 'spectator', late.msgs.join('|'));
  let n = B.Bob.msgs.length; late.chat('Bob je v jeskyni'); await sleep(500);
  check('divák neradí živým', !B.Bob.msgs.slice(n).some(m => /jeskyni/.test(m)));
  check('divák nepošle soukromou zprávu', /nejde posílat/.test(await say(late, '/msg Bob tajne')) && !B.Bob.msgs.some(m => /tajne/.test(m)));
  check('živý soukromou zprávu pošle', (await say(B.Bob, '/msg Cyr ahojky'), B.Cyr.msgs.some(m => /ahojky/.test(m))));

  // pád serveru během zápasu
  await s.ask('save-all flush', 2500);
  await s.kill(); await sleep(1500); await s.start();
  check('po pádu je hranice zpět', !/currently (200|1\d\d) /.test(await s.ask('worldborder get')), await s.ask('worldborder get'));
  for (const name of [...names, 'Pozde']) B[name] = await s.bot(name);
  await sleep(800);
  check('po pádu jsou všichni v survivalu', Object.values(B).every(b => b.game.gameMode === 'survival'), Object.values(B).map(b => b.username + ':' + b.game.gameMode).join());
  B.Pozde.quit(); delete B.Pozde;
  const adm = B.Adm; const list = names.map(x => B[x]);

  // každý sám za sebe
  await s.conf({ mode: 'ffa', 'grace-seconds': 5 });
  for (const b of list) await say(b, '/uhc join', 200);
  await say(adm, '/uhc clean');
  const ffa = await say(adm, '/uhc start', 1500);
  check('ffa začne', /každý sám za sebe! Hráčů: 5/.test(ffa), ffa);
  check('ffa nemá týmový chat', /jen v zápase/.test(await say(adm, '/uhc team ahoj')));
  const spots = list.map(b => b.entity.position);
  const far = Math.min(...spots.flatMap((p, i) => spots.slice(i + 1).map(q => p.distanceTo(q))));
  check('spawny jsou daleko od sebe', far > 40, far.toFixed(0) + ' bloků');
  await s.ask('damage Cyr 8'); B.Cyr.quit(); // při posledním léčení bude odpojený
  const hit = async (x, y) => { await s.ask(`tp ${x.username} ${y.username}`, 700); const h = y.health; const e = x.players[y.username]?.entity; if (!e) return 'nevidí'; await x.lookAt(e.position.offset(0, 1, 0), true); x.attack(e); await sleep(700); return +(h - y.health).toFixed(1); };
  for (let i = 0; i < 40 && !adm.msgs.some(m => /PvP je aktivní/.test(m)); i++) await sleep(300);
  check('ffa PvP funguje', (n = await hit(B.Bob, B.Dan)) > 0, n);
  B.Cyr = await s.bot('Cyr'); await sleep(1000);
  check('odpojený dostal poslední léčení po návratu', B.Cyr.health === 20, B.Cyr.health);
  await s.ask('kill Bob', 800); await s.ask('kill Cyr', 800);
  check('ffa počítá živé', adm.msgs.some(m => /Zbývá hráčů: 3/.test(m)));
  check('ffa ještě nekončí', !adm.msgs.some(m => /Vítězí/.test(m)));
  await s.ask('kill Dan', 800); await s.ask('kill Eva', 1500);
  check('ffa vítěz je hráč', adm.msgs.some(m => /Vítězí Adm!/.test(m)), adm.msgs.slice(-2).join('|'));
  await sleep(1500);
  const now = names.map(x => B[x]);
  check('po konci všichni survival', now.every(b => b.game.gameMode === 'survival'));

  // remíza a druhé kolo bez nového přihlašování
  for (const b of now) b.msgs.length = 0;
  await say(adm, '/uhc clean');
  check('druhé kolo bez přihlašování', /Hráčů: 5/.test(await say(adm, '/uhc start', 1500)));
  await s.ask('kill @a', 2500);
  check('remíza', adm.msgs.some(m => /Remíza/.test(m)), adm.msgs.slice(-2).join('|'));

  // zranění spoluhráčů zapnuté a ochrana nula
  await s.conf({ mode: 'teams', teams: 2, 'friendly-fire': 'ano', 'grace-seconds': 0 });
  for (const b of now) { b.msgs.length = 0; await say(b, '/uhc join ' + (b === adm || b === B.Bob ? 'red' : 'blue'), 200); }
  await say(adm, '/uhc clean'); await say(adm, '/uhc start', 2000);
  check('ochrana 0 = PvP hned', adm.msgs.some(m => /PvP je aktivní/.test(m)));
  const mates = adm.msgs.join('|');
  check('friendly-fire ano zraňuje tým', (n = await hit(adm, B.Bob)) > 0, n + ' ' + mates.slice(0, 80));
  await say(adm, '/uhc stop');
  check('stop zruší přihlášky', /Přihlášených: 0/.test(await say(adm, '/uhc status')));
  await s.conf({ 'friendly-fire': 'ne' });
});
