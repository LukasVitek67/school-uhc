const {Server,sleep,check,say}=require('./lib');const fs=require('fs');const [,,dir,java,port,ver]=process.argv;
(async()=>{const s=new Server(dir,java,+port,ver);const cd=dir+'/plugins/SchoolUHC';fs.mkdirSync(cd,{recursive:true});
fs.writeFileSync(cd+'/config.yml','world: uhc\ngrace-seconds: 5\nborder-start: 200\nborder-end: 50\nshrink-seconds: 400\nreconnect-seconds: 12\n');await s.start();try{
for(const x of ['forceload add -32 -32 48 48','fill -20 150 -20 40 150 20 stone','setworldspawn 0 151 0','gamerule spawn_monsters false','gamerule doMobSpawning false'])await s.ask(x);
const B={};const conn=async n=>{B[n]=await s.bot(n);B[n]._client.on('error',()=>{});await sleep(900);return B[n]};
for(const n of ['Adm','Bob','Cyr','Dan'])await conn(n);const A=B.Adm;await s.ask('op Adm');
await s.ask('kill @e[type=!player]');await s.ask('clear @a');await s.ask('tp @a 10 151 10');
const setup=async()=>{await s.ask('tp Adm 0 151 0');await say(A,'/uhc setspawn red');await s.ask('tp Adm 20 151 0');await say(A,'/uhc setspawn blue');for(const [n,t] of [['Adm','red'],['Bob','red'],['Cyr','blue'],['Dan','blue']])console.log(n,(await say(B[n],'/uhc join '+t,300)).slice(0,90));return say(A,'/uhc start',1200)};
const has=(n,i)=>B[n].inventory.items().some(x=>x.name===i);const saw=re=>A.msgs.some(m=>re.test(m));
console.log(await setup());
await s.ask('give Bob diamond 5');await s.ask('give Cyr emerald 7');await s.ask('tp Cyr 15 151 15');await s.ask('tp Bob -12 151 12');
B.Bob.quit();await sleep(4000);check('odpojeni ohlaseno',saw(/Bob se odpojil/),A.msgs.slice(-2).join('|'));check('po 4 s porad ve hre',!saw(/Bob vypadl/));
await conn('Bob');check('navrat: survival + veci',B.Bob.game.gameMode==='survival'&&has('Bob','diamond'),B.Bob.game.gameMode);check('navrat ohlasen',saw(/Bob je zp/));
await sleep(10000);check('po navratu uz nevypadne',!saw(/Bob vypadl/));
B.Bob.quit();await sleep(5000);check('zasoba je spolecna: po 5 s jeste zije',!saw(/Bob vypadl/),A.msgs.slice(-1));await sleep(5000);check('zasoba vycerpana => vyrazen',saw(/Bob vypadl/),A.msgs.slice(-1));
const it=await s.ask('execute as @e[type=item] run data get entity @s Item');check('diamanty na zemi',/diamond/.test(it),it);
await conn('Bob');await sleep(1000);check('pozde zpet => spectator bez veci',B.Bob.game.gameMode==='spectator'&&!has('Bob','diamond'),B.Bob.game.gameMode);
B.Cyr.quit();await sleep(1000);await s.ask('kill Dan',1000);check('zapas ceka na odpojeneho',!saw(/V\u00edt\u011bz\u00ed/));await sleep(13000);check('vyprsi posledni souper => vyhra',saw(/V\u00edt\u011bz\u00ed/),A.msgs.slice(-2).join('|'));
check('po konci Bob survival',B.Bob.game.gameMode==='survival');const e=await s.ask('execute as @e[type=item] run data get entity @s Item');check('smaragdy na zemi 7x',/emerald/.test(e)&&/7/.test(e),e);await s.ask('kill @e[type=item]');await conn('Cyr');check('Cyr zpet po konci bez veci',!has('Cyr','emerald')&&B.Cyr.game.gameMode==='survival',B.Cyr.game.gameMode);
// druhy zapas: konec behem odpojeni
await s.ask('kill @e[type=item]');await s.ask('clear @a');await s.ask('xp set @a 0 levels');await s.ask('xp set @a 0 points');A.msgs.length=0;const g=await setup();check('druhy zapas zacne',/za\u010d\u00edn\u00e1/.test(g),g);
await s.ask('give Bob diamond 5');B.Bob.quit();await sleep(800);await s.ask('kill Cyr');await s.ask('kill Dan',1500);check('vyhra s odpojenym spoluhracem',saw(/V\u00edt\u011bz\u00ed/));A.msgs.length=0;
await sleep(13000);check('zadny opozdeny casovac',!saw(/Bob vypadl/),A.msgs.join('|'));await conn('Bob');check('Bob po konci ma veci',has('Bob','diamond')&&B.Bob.game.gameMode==='survival');
console.log('CHYBY',s.log.split('\n').filter(l=>/ERROR|Exception|at cz\.school/.test(l)).slice(0,10).join('\n'));
}catch(e){console.log('HARNESS',e.message)}await s.stop();process.exit()})().catch(e=>{console.log('FATAL',e.message);process.exit(1)});
