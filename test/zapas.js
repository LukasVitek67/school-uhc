const {Server,sleep,check,say,results}=require('./lib');const fs=require('fs');
const [,,dir,java,port,ver,count='30']=process.argv;const N=+count;
(async()=>{const s=new Server(dir,java,+port,ver);
 const cd=dir+'/plugins/SchoolUHC';fs.rmSync(cd,{recursive:true,force:true});fs.mkdirSync(cd,{recursive:true});
 fs.writeFileSync(cd+'/config.yml','world: uhc\ngrace-seconds: 15\nborder-start: 200\nborder-end: 50\nshrink-seconds: 40\n');
 await s.start();
 try{
 check('plugin enabled',/Enabling SchoolUHC/.test(s.log)&&!/Error occurred|Could not load/.test(s.log));
 for(const x of ['forceload add -32 -32 48 48','fill -20 150 -20 40 150 20 stone','setworldspawn 0 151 0','gamerule spawn_monsters false','gamerule doMobSpawning false','worldborder set 5000'])await s.ask(x);
 const size=async()=>+((await s.ask('worldborder get')).match(/currently (\d+)/)||[])[1];
 s.noRespawn='P'+(N>15?15:N/2);const B=[];for(let i=0;i<N;i++){const b=await s.bot('P'+i);B.push(b);b._client.on('error',()=>{})}
 const A=B[0];await s.ask('kill @e[type=!player]');await s.ask('op P0');await s.ask('tp @a 10 151 10');
 await s.ask('tp P0 0 151 0');await say(A,'/uhc setspawn red');await s.ask('tp P0 20 151 0');await say(A,'/uhc setspawn blue');
 for(let i=0;i<N;i++)await say(B[i],'/uhc join '+(i<15?'red':'blue'),150);
 await sleep(500);console.log(B[N-1].msgs.slice(-2).join(' | '));
 const R=B[1],U=B[N-1];
 for(const x of ['clear @a','effect clear @a','xp set @a 0 levels','xp set @a 0 points','gamemode survival @a'])await s.ask(x);await s.ask('damage P1 12');const go=await say(A,'/uhc start',1500);await s.ask('kill @e[type=!player]',100);check('start '+N,/začíná/.test(go),go);
 check('HP full at start',R.health===20,R.health);
 const hit=async(x,y)=>{await s.ask(`effect give ${y.username} instant_health 1 5`,300);await s.ask(`tp ${x.username} ${y.username}`,500);const h=y.health;const e=x.players[y.username]?.entity;if(!e)return 'noentity';x.attack(e);await sleep(700);return +(h-y.health).toFixed(2)};
 const g1=await hit(R,U);check('grace enemy blocked',g1===0,g1);
 for(let i=0;i<60&&!A.msgs.some(m=>/PvP.*(hranic|Hranic)|[Hh]ranic.*/.test(m));i++)await sleep(500);
 const t0=Date.now(),b0=await size();console.log(A.msgs.slice(-1)[0]);
 const g2=await hit(R,U);check('PvP after grace',g2>0,g2);
 const g3=await hit(R,B[2]);check('friendly fire blocked',g3===0,g3);
 await s.ask(`damage P${N-1} 3 minecraft:arrow by P1`);
 const t1=Date.now(),b1=await size();const rate=(b0-b1)/((t1-t0)/1000);check('border speed ~3.75/s',Math.abs(rate-3.75)<1,`${b0}->${b1} rate ${rate.toFixed(2)}`);
 if(process.env.CRASH){s.p.kill();await s.exit;s.log='';await s.start();console.log('after crash border',await size(),await s.ask('uhc status'));}
 else{
 // natural regen
 await s.ask('effect clear @a');await s.ask('damage P1 4');await s.ask('effect give P1 saturation 1 5');const h=R.health;await sleep(6000);check('no natural regen',R.health<=h,h+'->'+R.health);
 await s.ask('give P1 golden_apple');
 const D=B[N>15?15:N/2];await s.ask('kill '+D.username,3000);for(let i=(N>15?15:N/2)+1;i<N;i++)await s.ask('kill P'+i,120);await sleep(2500);
 console.log(A.msgs.slice(-3).join(' | '));check('red wins',A.msgs.some(m=>/Vítězí/.test(m)));
 check('dead-screen player sees winner',D.msgs.some(m=>/Vítězí/.test(m)),D.msgs.slice(-2).join(' | '));D.respawn();await sleep(1500);check('border restored',await size()===5000,await size());await sleep(1000);
 check('all survival after end',B.every(b=>b.game.gameMode==='survival'),B.filter(b=>b.game.gameMode!=='survival').map(b=>b.username+b.game.gameMode).join());
 const tps=await s.ask('tps');console.log(tps);
 }
 const bad=s.log.split('\n').filter(l=>/ERROR|Exception|at cz\.school|SchoolUHC.*WARN|moved wrongly/.test(l));console.log('ERRORS',bad.slice(0,15).join('\n'));
 }catch(e){console.log('HARNESS',e.message)}
 await s.stop();process.exit()})().catch(e=>{console.log('FATAL',e.message);process.exit(1)});
