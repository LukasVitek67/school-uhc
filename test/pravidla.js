// Herní pravidla: ochrana, léčení, zlatá hlava, chaty, finále a klikací menu nastavení.
const { run, sleep, check, say, barText, has } = require('./lib');

run(async s => {
  await s.conf({ mode: 'teams', teams: 2, 'team-size': 15, 'border-start': 200, 'border-end': 50, 'grace-seconds': 50, 'shrink-seconds': 45, 'reconnect-seconds': 20, 'starter-food': 10, 'final-heal': 'ano', 'golden-heads': 'ano', 'show-health': 'ano', 'final-glow': 'ano' });
  await s.prepare();
  const [A, bo, cy, da] = [await s.bot('Adm'), await s.bot('Bob'), await s.bot('Cyr'), await s.bot('Dan')];
  const bots = [A, bo, cy, da]; await s.ask('op Adm'); await s.ask('clear @a');

  // menu
  A.chat('/uhc settings');
  const menu = await new Promise(r => A.once('windowOpen', r)); await sleep(500);
  const food = menu.slots.findIndex(i => i?.name === 'cooked_beef');
  const click = async (slot, button, mode = 0) => { await A.clickWindow(slot, button, mode).catch(() => {}); await sleep(500); };
  check('menu má všech 16 parametrů', menu.slots.slice(0, 16).every(Boolean) && food >= 0);
  await click(food, 0); check('levý klik přidá', /: 11 /.test(await s.ask('uhc set starter-food')), await s.ask('uhc set starter-food'));
  await click(food, 1); check('pravý klik ubere', /: 10 /.test(await s.ask('uhc set starter-food')));
  await click(food, 0, 1); check('shift přidá pět', /: 15 /.test(await s.ask('uhc set starter-food')));
  const sword = menu.slots.findIndex(i => i?.name === 'iron_sword');
  await click(sword, 0); check('klik přepne režim', /každý sám/.test(await s.ask('uhc set mode')));
  await click(sword, 0); check('druhý klik přepne zpět', /týmy/.test(await s.ask('uhc set mode')));
  A.closeWindow(menu); await sleep(400);
  check('z menu nejde nic vzít', A.inventory.items().length === 0, A.inventory.items().map(i => i.name).join());
  await s.conf({ 'starter-food': 10 });

  for (const [b, c] of [[A, 'red'], [bo, 'red'], [cy, 'blue'], [da, 'blue']]) await say(b, '/uhc join ' + c, 250);
  await s.ask('give Bob dirt 3'); await s.ask('xp add Cyr 5 levels'); await s.ask('effect give Dan speed 100');
  const no = await say(A, '/uhc start');
  check('start s věcmi odmítnut', /Bob \(má věci\)/.test(no) && /Cyr \(má XP\)/.test(no) && /Dan \(má efekt\)/.test(no), no);
  await say(A, '/uhc clean');
  check('pravidla', /Jeden život/.test(await say(bo, '/uhc rules')));
  const go = await say(A, '/uhc start', 1500); check('start', /začíná/.test(go), go);
  check('10 steaků a plné životy', bots.every(b => b.health === 20 && b.inventory.items().some(i => i.name === 'cooked_beef' && i.count === 10)));
  const boards = Object.values(A.scoreboards || {}).map(o => o.name + JSON.stringify(Object.values(o.itemsMap || {}).map(v => v.value)));
  check('životy v TAB a pod jménem', boards.some(o => /uhc_tab.*20/.test(o)) && boards.some(o => /uhc_name/.test(o)), boards.join(' '));
  const rule = async () => (await s.ask('gamerule locatorBar', 300)) + (await s.ask('gamerule locator_bar', 300));
  check('ukazatel hráčů je v zápase vypnutý', /: false/.test(await rule()), await rule());
  await sleep(1200); check('lišta PvP', /PvP za/.test(barText(A)), barText(A));

  const home = async (names = ['Adm', 'Bob', 'Dan']) => { for (const b of names) await s.ask(`execute positioned ${s.center[0]} 0 ${s.center[1]} positioned over motion_blocking_no_leaves run tp ${b} ~ ~ ~`, 150); };
  // ochrana: láva, oheň, TNT, rány
  await s.ask('tp Cyr Adm'); for (const i of ['lava_bucket', 'flint_and_steel', 'tnt']) await s.ask('give Adm ' + i, 200);
  const hold = async n => { const i = A.inventory.items().find(x => x.name === n); if (i) await A.equip(i, 'hand'); };
  const use = async n => {
    await hold(n); const from = A.msgs.length; await A.look(0.8, n === 'tnt' ? -0.75 : -Math.PI / 2.6, true); await sleep(250);
    if (n === 'lava_bucket') A.activateItem();
    else { const b = A.blockAtCursor(4); if (b) await A._genericPlace(b, A.entity.position.offset(0, 1, 0).minus(A.entity.position), { forceLook: 'ignore' }).catch(() => {}); }
    await sleep(700); return A.msgs.slice(from).some(m => /Do začátku PvP/.test(m));
  };
  // Rovná plošina, ať je kam položit TNT.
  await s.ask('execute at Adm run fill ~-4 ~-1 ~-4 ~4 ~-1 ~4 stone'); await s.ask('execute at Adm run fill ~-4 ~ ~-4 ~4 ~3 ~4 air');
  for (const i of ['lava_bucket', 'flint_and_steel', 'tnt']) check(i + ' u soupeře v ochraně blokováno', await use(i), A.msgs.slice(-1));
  const foe = () => A.players.Cyr?.entity;
  A.attack(foe()); await sleep(600); check('rána v ochraně nezraní', cy.health === 20, cy.health);
  await home(['Cyr']); await sleep(400);
  await use('tnt'); check('daleko od soupeře TNT jde', !has(A, 'tnt'), A.inventory.items().map(i => i.name).join());
  await s.ask('clear Adm lava_bucket'); await s.ask('clear Adm flint_and_steel'); await s.ask('clear Adm tnt');
  let n1 = bo.msgs.length, n2 = cy.msgs.length; await say(A, '/uhc team tajny plan');
  check('týmový chat', bo.msgs.slice(n1).some(m => /tajny/.test(m)) && !cy.msgs.slice(n2).some(m => /tajny/.test(m)));

  await s.ask('damage Bob 8');
  for (let i = 0; i < 130 && !A.msgs.some(m => /PvP je akt/.test(m)); i++) await sleep(500);
  await home(['Adm', 'Bob', 'Cyr', 'Dan']); // hranice se v testu zmenšuje rychle
  await sleep(100); check('poslední léčení', bo.health === 20, bo.health);
  await s.ask('damage Bob 6'); await s.ask('effect give Bob saturation 1 5'); const h1 = bo.health; await sleep(5000);
  check('životy se samy neléčí', bo.health <= h1, h1 + '->' + bo.health);
  await sleep(500); check('lišta hranice', /Hranice \d+ → 50/.test(barText(A)), barText(A));
  await s.ask('tp Bob Adm'); const h2 = bo.health; const mate = A.players.Bob?.entity; if (mate) A.attack(mate); await sleep(600);
  check('spoluhráče nezraní', bo.health === h2, h2 + '->' + bo.health);

  // zabití, hlava, recept, léčení
  for (const i of ['netherite_sword', 'gold_ingot 8', 'crafting_table']) await s.ask('give Adm ' + i, 200);
  await s.ask('tp Cyr Adm', 600); await s.ask('damage Cyr 17', 700); await hold('netherite_sword'); await sleep(900);
  if (foe()) { await A.lookAt(foe().position.offset(0, 1, 0), true); A.attack(foe()); } await sleep(1500);
  check('zabito hráčem', A.msgs.some(m => /Cyr was slain by Adm/.test(m)), A.msgs.slice(-2).join('|'));
  await s.ask('execute as @e[type=item] run tp @s Adm', 1500); check('hlava spadla', has(A, 'player_head'));
  n1 = A.msgs.length; n2 = da.msgs.length; cy.chat('souper je v jeskyni'); await sleep(700);
  check('mrtvý neradí živým', ![...A.msgs.slice(n1), ...da.msgs.slice(n2)].some(m => /jeskyni/.test(m)));
  n1 = cy.msgs.length; A.chat('ahoj vsichni'); await sleep(600); check('živý chat vidí všichni', cy.msgs.slice(n1).some(m => /ahoj/.test(m)));
  await s.ask('execute at Adm run setblock ~2 ~ ~ crafting_table');
  // Stůl občas napoprvé nereaguje, když se bot ještě hýbe po teleportu.
  let w = null;
  for (let i = 0; i < 3 && !w; i++) {
    const table = A.findBlock({ matching: b => b.name === 'crafting_table', maxDistance: 5 });
    w = table && await Promise.race([A.openBlock(table).catch(() => null), sleep(4000)]);
    if (!w) console.log('stůl se neotevřel', String(table?.position), String(A.entity.position), A.game.gameMode, A.health);
  }
  const slot = n => w.items().find(i => i.name === n).slot;
  await A.clickWindow(slot('gold_ingot'), 0, 0); for (const k of [1, 2, 3, 4, 6, 7, 8, 9]) await A.clickWindow(k, 1, 0);
  await A.clickWindow(slot('player_head'), 0, 0); await A.clickWindow(5, 0, 0); await sleep(500);
  check('recept zlaté hlavy', w.slots[0]?.name === 'golden_apple'); await A.clickWindow(0, 0, 1); await sleep(500); A.closeWindow(w);
  await home(); await s.ask('damage Adm 14', 600); await s.ask('effect clear Adm'); const h0 = A.health;
  await hold('golden_apple'); await A.consume().catch(e => console.log(e.message)); await sleep(11500);
  check('hlava léčí 8 HP', Math.abs(A.health - h0 - 8) < 1.1, h0 + '->' + A.health);

  // finále a konec
  await home(); for (let i = 0; i < 60 && !/Fin/.test(barText(A)); i++) await sleep(1000);
  check('lišta finále', /Finále, hranice 50/.test(barText(A)), barText(A)); await sleep(1200);
  check('záře ve finále', /glowing/.test(await s.ask('data get entity Dan active_effects')));
  await s.ask('kill Dan', 2500); check('výhra týmu', A.msgs.some(m => /Vítězí tým Červení/.test(m)));
  check('lišta po konci zmizela', !A.bar);
  check('ukazatel hráčů po konci vrácen', /: true/.test(await rule()), await rule());
});
