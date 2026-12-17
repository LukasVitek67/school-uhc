// Odpojení a návrat: společná zásoba času, vypadlé věci, konec zápasu během odpojení.
const { run, sleep, check, say, has } = require('./lib');

run(async s => {
  await s.conf({ mode: 'teams', teams: 2, 'team-size': 15, 'border-start': 200, 'border-end': 50, 'grace-seconds': 5, 'shrink-seconds': 600, 'reconnect-seconds': 12, 'starter-food': 10 });
  await s.prepare();
  const B = {};
  const conn = async n => { B[n] = await s.bot(n); await sleep(900); return B[n]; };
  for (const n of ['Adm', 'Bob', 'Cyr', 'Dan']) await conn(n);
  const A = B.Adm; await s.ask('op Adm');
  const saw = re => A.msgs.some(m => re.test(m));
  const start = async () => {
    for (const n of ['Adm', 'Bob']) await say(B[n], '/uhc join red', 250);
    for (const n of ['Cyr', 'Dan']) await say(B[n], '/uhc join blue', 250);
    await say(A, '/uhc clean'); A.msgs.length = 0;
    const out = await say(A, '/uhc start', 1500);
    check('start', /začíná/.test(out), out);
    await s.ask('kill @e[type=item]', 200);
  };
  const ground = () => s.ask('execute as @e[type=item] run data get entity @s Item', 700);

  await start();
  await s.ask('give Bob diamond 5'); await s.ask('give Cyr emerald 7'); await s.ask('damage Bob 6');
  await sleep(6500); await s.ask('damage Bob 6', 700); // až po posledním léčení
  const hp = B.Bob.health, place = B.Bob.entity.position.clone();
  B.Bob.quit(); await sleep(4000);
  check('odpojení ohlášeno', saw(/Bob se odpojil/)); check('po 4 s pořád ve hře', !saw(/Bob vypadl/));
  await conn('Bob');
  check('návrat: survival, věci, životy, místo', B.Bob.game.gameMode === 'survival' && has(B.Bob, 'diamond') && B.Bob.health === hp && B.Bob.entity.position.distanceTo(place) < 2, `${hp}->${B.Bob.health}`);
  check('návrat ohlášen', saw(/Bob je zpět/));
  await sleep(10000); check('po návratu už nevypadne', !saw(/Bob vypadl/));
  await s.ask('tp Adm Bob');
  B.Bob.quit(); await sleep(5000); check('zásoba je společná: po 5 s ještě žije', !saw(/Bob vypadl/));
  await sleep(5000); check('zásoba vyčerpaná = vyřazen', saw(/Bob vypadl/));
  let items = await ground(); check('diamanty na zemi', /diamond/.test(items) || has(A, 'diamond'), items);
  await conn('Bob'); await sleep(1000);
  check('pozdě zpět = divák bez věcí', B.Bob.game.gameMode === 'spectator' && !has(B.Bob, 'diamond'), B.Bob.game.gameMode);
  await s.ask('tp Adm Cyr');
  B.Cyr.quit(); await sleep(1000); await s.ask('kill Dan', 1000); check('zápas čeká na odpojeného', !saw(/Vítězí/));
  await sleep(13000); check('vypršel poslední soupeř = výhra', saw(/Vítězí tým Červení/), A.msgs.slice(-2).join('|'));
  check('po konci Bob survival', B.Bob.game.gameMode === 'survival');
  await conn('Cyr'); check('Cyr zpět po konci bez věcí', !has(B.Cyr, 'emerald') && B.Cyr.game.gameMode === 'survival', B.Cyr.inventory.items().map(i => i.name + i.count).join() + ' ' + B.Cyr.game.gameMode);

  // konec zápasu, zatímco je někdo odpojený
  await start();
  await s.ask('give Bob diamond 5'); B.Bob.quit(); await sleep(800); await s.ask('kill Cyr'); await s.ask('kill Dan', 1500);
  check('výhra s odpojeným spoluhráčem', saw(/Vítězí/)); A.msgs.length = 0;
  await sleep(13000); check('žádný opožděný časovač', !saw(/Bob vypadl/), A.msgs.join('|'));
  await conn('Bob'); check('Bob po konci má věci', has(B.Bob, 'diamond') && B.Bob.game.gameMode === 'survival');
});
