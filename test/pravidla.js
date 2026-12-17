const {Server,sleep,check,say}=require('./lib');const fs=require('fs');const {Vec3}=require('vec3');const [,,dir,java,port,ver]=process.argv;
(async()=>{const s=new Server(dir,java,+port,ver);const cd=dir+'/plugins/SchoolUHC';fs.mkdirSync(cd,{recursive:true});
fs.writeFileSync(cd+'/config.yml','world: uhc\ngrace-seconds: 45\nborder-start: '+(process.env.B||1000)+'\nborder-end: 50\nshrink-seconds: 45\nreconnect-seconds: 20\n');await s.start();try{
await s.ask('gamerule doMobSpawning false');await s.ask('gamerule spawn_mobs false');
let t=Date.now();s.cmd('uhc prepare');await s.wait(/Hotovo, sv|nen\S+\. Zkus|za\S*t\.$/,0,420000);console.log('prepare',((Date.now()-t)/1000).toFixed(0)+'s',s.log.split('\n').filter(l=>/Spawny|Hled|Generuju|Hotovo|vhodn/i.test(l)).join(' ').replace(/\x1b\[[0-9;]*m/g,''));
console.log((await s.ask('tps')),await s.ask('mspt'));
const B=[];for(const n of ['Adm','Bob','Cyr','Dan']){const b=await s.bot(n);b._client.on('error',()=>{});b.bars=[];b.on('bossBarCreated',x=>b.bars.push(x));b.on('bossBarUpdated',x=>b.last=x);B.push(b)}const [A,bo,cy,da]=B;await s.ask('op Adm');
console.log('lobby',String(A.entity.position),A.blockAt(A.entity.position.offset(0,-1,0))?.name);
for(const [b,c] of [[A,'red'],[bo,'red'],[cy,'blue'],[da,'blue']])await say(b,'/uhc join '+c,250);
await s.ask('give Bob dirt 3');await s.ask('xp add Cyr 5 levels');await s.ask('effect give Dan speed 100');
check('bez clean start odmitne',/nen\u00ed p\u0159ipraven/.test(await say(A,'/uhc start')));console.log(await say(A,'/uhc clean'));check('pravidla',/Jeden \u017eivot/.test(await say(bo,'/uhc rules')));
const g=await say(A,'/uhc start',1500);check('start na pevnine',/za\u010d\u00edn\u00e1/.test(g),g);
for(const b of B)console.log(b.username,String(b.entity.position),'na',b.blockAt(b.entity.position.offset(0,-.5,0))?.name,'hp',b.health);
check('10 steaku',A.inventory.items().some(i=>i.name==='cooked_beef'&&i.count===10));
const obj=Object.values(A.scoreboards||{}).map(o=>o.name+':'+JSON.stringify(Object.fromEntries(Object.entries(o.itemsMap||{}).map(([k,v])=>[k,v.value]))));check('zdravi v TAB/pod jmenem',obj.some(o=>/uhc_tab/.test(o)&&/20/.test(o)),obj.join(' '));
const bt=()=>JSON.stringify(A.last?.title||A.bars[0]?.title).replace(/\\?"/g,'').slice(0,160);await sleep(1200);check('bossbar PvP',/PvP za/.test(bt()),bt());
// lava
await s.ask('tp Cyr Adm',500);await s.ask('give Adm lava_bucket');const eq=async n=>{const i=A.inventory.items().find(x=>x.name===n);if(i)await A.equip(i,'hand')};
const pour=async()=>{await eq('lava_bucket');await A.look(0,-Math.PI/2,true);await sleep(200);A.activateItem();await sleep(800);return !A.inventory.items().some(x=>x.name==='lava_bucket')};
check('lava u soupere v ochrane blokovana',!(await pour()),A.msgs.slice(-1));await s.ask('tp Cyr ~60 ~30 ~',400);await s.ask('execute at Adm run tp Cyr ~40 ~20 ~',500);
// tym chat
let n1=bo.msgs.length,n2=cy.msgs.length;await say(A,'/uhc team tajny plan');check('tymovy chat',bo.msgs.slice(n1).some(m=>/tajny/.test(m))&&!cy.msgs.slice(n2).some(m=>/tajny/.test(m)));
await s.ask('effect give Cyr slow_falling 10');await s.ask('damage Bob 8');
for(let i=0;i<100&&!A.msgs.some(m=>/PvP je akt/.test(m));i++)await sleep(500);await sleep(600);check('posledni leceni',bo.health===20,bo.health);console.log('bar2',(await sleep(1200),bt()));
// zabiti + hlava
await s.ask('give Adm netherite_sword');await s.ask('give Adm gold_ingot 8');await s.ask('give Adm crafting_table');await s.ask('effect clear Cyr');await s.ask('execute at Adm run tp Cyr ~1 ~ ~',600);await s.ask('damage Cyr 17',700);await eq('netherite_sword');await sleep(900);
const e=A.players.Cyr?.entity;if(e){await A.lookAt(e.position.offset(0,1,0),true);A.attack(e)}await sleep(1500);check('zabito hracem',A.msgs.some(m=>/Cyr was slain by Adm/.test(m)),A.msgs.slice(-2).join('|'));
const it=await s.ask('execute as @e[type=item] run data get entity @s Item.id');await s.ask('execute as @e[type=item] run tp @s Adm',1500);check('hlava spadla a sebrana',A.inventory.items().some(i=>i.name==='player_head'),it);
// mrtvy chat
n1=A.msgs.length;n2=da.msgs.length;cy.chat('souper je v jeskyni');await sleep(700);check('mrtvy neradi zivym',!A.msgs.slice(n1).some(m=>/jeskyni/.test(m))&&!da.msgs.slice(n2).some(m=>/jeskyni/.test(m)));n1=cy.msgs.length;A.chat('ahoj vsichni');await sleep(600);check('zivy chat vidi vsichni',cy.msgs.slice(n1).some(m=>/ahoj/.test(m)));
// craft
await s.ask('execute at Adm run setblock ~2 ~ ~ crafting_table',500);const tb=A.findBlock({matching:b=>b.name==='crafting_table',maxDistance:5});const w=await A.openBlock(tb);const find=n=>w.items().find(i=>i.name===n).slot;
await A.clickWindow(find('gold_ingot'),0,0);for(const k of [1,2,3,4,6,7,8,9])await A.clickWindow(k,1,0);await A.clickWindow(find('player_head'),0,0);await A.clickWindow(5,0,0);await sleep(500);check('recept zlata hlava',w.slots[0]?.name==='golden_apple',w.slots[0]?.name);await A.clickWindow(0,0,1);await sleep(500);A.closeWindow(w);await sleep(300);
{const C=s.log.match(/St\S+ed (-?\d+) (-?\d+)\./);for(const b of ['Adm','Bob','Dan'])await s.ask('execute positioned '+C[1]+' 0 '+C[2]+' positioned over motion_blocking_no_leaves run tp '+b+' ~ ~ ~',150)}await s.ask('damage Adm 14',600);await s.ask('effect clear Adm');const h0=A.health;await eq('golden_apple');await A.consume().catch(e=>console.log(e.message));await sleep(11500);check('hlava leci 8 HP',Math.abs(A.health-h0-8)<1.1,h0+'->'+A.health);
const C=s.log.match(/St\S+ed (-?\d+) (-?\d+)\./);const W=async()=>{for(const b of ['Adm','Bob','Dan'])await s.ask('execute positioned '+C[1]+' 0 '+C[2]+' positioned over motion_blocking_no_leaves run tp '+b+' ~ ~ ~',150)};await W();
for(let i=0;i<60&&!/Fin/.test(bt());i++)await sleep(1000);check('finale bar',/Fin/.test(bt()),bt());const gl=await s.ask('data get entity Dan active_effects');check('zare ve finale',/glowing/.test(gl),gl);
await s.ask('kill Dan',2500);check('vyhra',A.msgs.some(m=>/V\u00edt\u011bz\u00ed/.test(m)));const c=A.bars.length;A.last=null;await sleep(2500);check('bar po konci zmizel',A.last===null);
await say(A,'/uhc join red');await say(bo,'/uhc join blue');await say(cy,'/uhc join blue');await say(da,'/uhc join red');await say(A,'/uhc clean');const g2=await say(A,'/uhc start',2000);check('druhy zapas',/za\u010d\u00edn\u00e1/.test(g2),g2);await say(A,'/uhc stop');
console.log('CHYBY',s.log.split('\n').filter(l=>/ERROR|Exception|at cz\.school|Can't keep/.test(l)).slice(0,12).join('\n'));
}catch(e){console.log('HARNESS',e.stack.slice(0,500));console.log(s.log.split('\n').filter(l=>/ERROR|Exception|at cz/.test(l)).slice(0,10).join('\n'))}await s.stop();process.exit()})().catch(e=>{console.log('FATAL',e.message);process.exit(1)});
