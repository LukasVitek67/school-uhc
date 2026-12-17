// Společné nástroje testů: spuštění serveru, boti a vyhodnocení.
const { spawn } = require('child_process');
const mineflayer = require('mineflayer');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const plain = text => text.replace(/\x1b\[[0-9;]*m/g, '');

class Server {
  constructor(dir, java, port, version) { Object.assign(this, { dir, java, port: +port, version, log: '' }); }

  async start() {
    this.p = spawn(this.java, ['-Djdk.net.unixdomain.tmpdir=C:/nonexistent-dir', '-Dstdout.encoding=UTF-8', '-Xmx4G', '-jar', 'paper.jar', '--nogui'], { cwd: this.dir, windowsHide: true });
    const add = d => { this.log += d.toString(); };
    this.p.stdout.on('data', add); this.p.stderr.on('data', add);
    this.exit = new Promise(r => this.p.on('exit', r));
    process.on('exit', () => this.p.kill());
    await this.wait(/Done \(/, 0, 400000);
    for (const c of ['gamerule doMobSpawning false', 'gamerule spawn_mobs false', 'difficulty normal']) await this.ask(c, 200);
  }

  cmd(c) { this.p.stdin.write(c + '\n'); }

  async wait(re, from = 0, ms = 15000) {
    const t = performance.now();
    while (performance.now() - t < ms) {
      const m = plain(this.log.slice(from)).match(re);
      if (m) return m;
      if (this.p.exitCode !== null || this.p.signalCode) throw Error('server skončil ' + this.log.slice(-3000));
      await sleep(50);
    }
    throw Error('čekání na ' + re + '\n' + this.log.slice(-1500));
  }

  async ask(c, ms = 500) { const n = this.log.length; this.cmd(c); await sleep(ms); return plain(this.log.slice(n)).trim(); }

  /** Nastaví parametry stejným příkazem, jaký používá pořadatel. */
  async conf(values) {
    if (values['border-start']) await this.ask('uhc set border-end 10', 120);
    for (const [k, v] of Object.entries(values)) {
      const out = await this.ask(`uhc set ${k} ${v}`, 150);
      if (/Neplatn|nen|nem/.test(out)) throw Error('nastavení ' + k + ': ' + out);
    }
  }

  async prepare(how = '') {
    const n = this.log.length;
    const t = performance.now();
    this.cmd('uhc prepare ' + how);
    await this.wait(/Hotovo, sv|Zkus/, n, 900000);
    const text = plain(this.log.slice(n));
    if (/Zkus/.test(text)) throw Error('příprava selhala ' + text);
    this.center = text.match(/je (-?\d+) (-?\d+)\./).slice(1).map(Number);
    return { seconds: (performance.now() - t) / 1000, chunks: +text.match(/: (\d+) chunk/)[1] };
  }

  async stop() {
    this.cmd('stop');
    await this.wait(/All RegionFile I\/O tasks to complete/, Math.max(0, this.log.length - 2000), 60000).catch(() => {});
    const k = setTimeout(() => this.p.kill(), 8000);
    this.p.stdin.end();
    await this.exit; clearTimeout(k);
  }

  async kill() { this.p.kill(); await this.exit; this.log = ''; }

  errors() { return plain(this.log).split('\n').filter(l => /ERROR|Exception|at cz\.school|SchoolUHC.*WARN/.test(l)).slice(0, 12).join('\n'); }

  async bot(name, options = {}) {
    const b = mineflayer.createBot({ host: '127.0.0.1', port: this.port, username: name, auth: 'offline', version: this.version, viewDistance: 'tiny', checkTimeoutInterval: 90000, ...options });
    b.msgs = []; b.on('messagestr', m => b.msgs.push(m));
    b._client.on('error', () => {});
    b.on('error', e => { b.err = e.message; });
    b.on('bossBarCreated', x => { b.bar = x; }); b.on('bossBarUpdated', x => { b.bar = x; }); b.on('bossBarDeleted', () => { b.bar = null; });
    await new Promise((ok, no) => {
      b.once('spawn', ok); b.once('kicked', k => no(Error('kick ' + JSON.stringify(k)))); b.once('error', no);
      setTimeout(() => no(Error('spawn timeout ' + name)), 60000);
    });
    return b;
  }
}

let failed = 0;
function check(name, ok, info = '') {
  if (!ok) failed++;
  console.log((ok ? 'PASS ' : 'FAIL ') + name + (info !== '' ? '  [' + String(info).replace(/\s+/g, ' ').slice(0, 230) + ']' : ''));
}
async function say(b, c, ms = 600) { const n = b.msgs.length; b.chat(c); await sleep(ms); return b.msgs.slice(n).join(' | '); }
const barText = b => JSON.stringify(b.bar?.title ?? '').replace(/\\?"/g, '').slice(0, 300);
const has = (b, item) => b.inventory.items().some(i => i.name === item);

/** Spustí server, provede test a server vždy vypne. */
function run(test) {
  const [, , dir, java, port, version, ...rest] = process.argv;
  const s = new Server(dir, java, port, version);
  (async () => {
    await s.start();
    try { await test(s, rest); } catch (e) { failed++; console.log('CHYBA TESTU', e.stack.slice(0, 900)); }
    check('nikdo se neudusil ve zdi', !/suffocated/.test(s.log));
    const errors = s.errors();
    check('server bez chyb', !errors, errors);
    await s.stop();
    console.log(failed ? 'NEPROŠLO ' + failed : 'VŠE PROŠLO');
    process.exit(failed ? 1 : 0);
  })().catch(e => { console.log('FATAL', e.message); process.exit(1); });
}

module.exports = { Server, run, sleep, check, say, barText, has };
