const {spawn}=require('child_process'),fs=require('fs'),path=require('path'),mineflayer=require('mineflayer');
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
class Server{
 constructor(dir,java,port,version){Object.assign(this,{dir,java,port,version,log:''});}
 async start(){this.p=spawn(this.java,['-Djdk.net.unixdomain.tmpdir=C:/nonexistent-dir','-Xmx3G','-jar','paper.jar','--nogui'],{cwd:this.dir,windowsHide:true});
  const f=d=>{this.log+=d.toString()};this.p.stdout.on('data',f);this.p.stderr.on('data',f);
  this.exit=new Promise(r=>this.p.on('exit',r));process.on('exit',()=>this.p.kill());await this.wait(/Done \(/,0,400000);}
 cmd(c){this.p.stdin.write(c+'\n')}
 async wait(re,from=0,ms=15000){const t=performance.now();while(performance.now()-t<ms){const m=this.log.slice(from).match(re);if(m)return m;if((this.p.exitCode!==null||this.p.signalCode))throw Error('server exit '+this.log.slice(-3000));await sleep(50)}throw Error('timeout '+re+'\n'+this.log.slice(-1500))}
 async ask(c,ms=700){const n=this.log.length;this.cmd(c);await sleep(ms);return this.log.slice(n).replace(/\x1b\[[0-9;]*m/g,'').trim()}
 async stop(){this.cmd('stop');await this.wait(/All RegionFile I.O tasks to complete$|All RegionFile I\/O tasks to complete\s/,0,40000).catch(()=>{});const p=this.p;p.stdin.end();const k=setTimeout(()=>p.kill(),5000);await this.exit;clearTimeout(k)}
 async bot(name){const b=mineflayer.createBot({host:'127.0.0.1',port:this.port,username:name,auth:'offline',version:this.version,respawn:name!==this.noRespawn,viewDistance:'tiny',checkTimeoutInterval:60000});
  b.msgs=[];b.on('messagestr',m=>b.msgs.push(m));b.on('kicked',r=>b.kick=JSON.stringify(r));b.on('error',e=>b.err=e.message);
  await new Promise((r,j)=>{b.once('spawn',r);b.once('kicked',k=>j(Error('kick '+JSON.stringify(k))));b.once('error',j);setTimeout(()=>j(Error('spawn timeout '+name)),30000)});return b}
}
const results=[];
const check=(n,ok,info='')=>{results.push([n,ok]);console.log((ok?'PASS ':'FAIL ')+n+(info!==''?'  ['+String(info).replace(/\s+/g,' ').slice(0,230)+']':''))};
async function say(b,c,ms=700){const n=b.msgs.length;b.chat(c);await sleep(ms);return b.msgs.slice(n).join(' | ')}
module.exports={Server,sleep,check,say,results,mineflayer};
