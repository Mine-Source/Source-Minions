import fs from 'node:fs';
import path from 'node:path';
import { spawn } from 'node:child_process';
import mineflayer from 'mineflayer';
import { Vec3 } from 'vec3';

const root = process.cwd();
const dir = path.join(root, '.paper-test');
fs.rmSync(dir, { recursive: true, force: true });
fs.mkdirSync(path.join(dir, 'plugins'), { recursive: true });
fs.copyFileSync('paper.jar', path.join(dir, 'paper.jar'));
fs.copyFileSync('target/SourceMinions-1.0.0.jar',
  path.join(dir, 'plugins', 'SourceMinions-1.0.0.jar'));

fs.writeFileSync(path.join(dir, 'eula.txt'), 'eula=true\n');
fs.writeFileSync(path.join(dir, 'server.properties'), [
  'server-port=25565',
  'server-ip=127.0.0.1',
  'online-mode=false',
  'spawn-protection=0',
  'max-players=5',
  'view-distance=4',
  'simulation-distance=4',
  'generate-structures=false',
  'motd=SourceMinions isolated Paper runtime test',
  'enable-command-block=false',
  'allow-flight=true'
].join('\n') + '\n');

const logPath = path.join(dir, 'server.log');
let server;
let logBuffer = '';
let bot;
const wait = ms => new Promise(resolve => setTimeout(resolve, ms));

function log(line) {
  console.log(line);
  fs.appendFileSync(path.join(dir, 'test.log'), line + '\n');
}

function startServer() {
  server = spawn('java', ['-Xms1G', '-Xmx2G', '-jar', 'paper.jar', '--nogui'], {
    cwd: dir,
    stdio: ['pipe', 'pipe', 'pipe']
  });
  logBuffer = '';
  const append = chunk => {
    const text = chunk.toString();
    logBuffer += text;
    fs.appendFileSync(logPath, text);
    process.stdout.write(text);
  };
  server.stdout.on('data', append);
  server.stderr.on('data', append);
  server.on('exit', (code, signal) => log(`Paper process exited code=${code} signal=${signal}`));
  return server;
}

function consoleCommand(command) {
  if (!server || server.killed || !server.stdin.writable) throw new Error('Paper console is not writable');
  log(`[CONSOLE] ${command}`);
  server.stdin.write(command + '\n');
}

async function waitForLog(pattern, timeoutMs = 180000) {
  const start = Date.now();
  while (Date.now() - start < timeoutMs) {
    if (pattern.test(logBuffer)) return;
    if (!server || server.exitCode !== null) throw new Error(`Paper exited before log pattern: ${pattern}`);
    await wait(500);
  }
  throw new Error(`Timed out waiting for Paper log pattern: ${pattern}`);
}

async function stopServer() {
  if (!server || server.exitCode !== null) return;
  consoleCommand('stop');
  await Promise.race([
    new Promise(resolve => server.once('exit', resolve)),
    wait(90000).then(() => { throw new Error('Paper did not stop within 90 seconds'); })
  ]);
}

function connectBot() {
  return new Promise((resolve, reject) => {
    const client = mineflayer.createBot({
      host: '127.0.0.1',
      port: 25565,
      username: 'SourceMinionsQA',
      auth: 'offline',
      version: '1.21.4'
    });
    const messages = [];
    const timer = setTimeout(() => {
      client.quit();
      reject(new Error('Timed out waiting for test player spawn'));
    }, 60000);
    client.on('messagestr', message => {
      messages.push(message);
      log(`[PLAYER] ${message}`);
    });
    client.once('error', error => {
      clearTimeout(timer);
      reject(error);
    });
    client.once('spawn', () => {
      clearTimeout(timer);
      resolve({ client, messages });
    });
  });
}

async function waitForInventory(client, predicate, timeoutMs = 20000) {
  const start = Date.now();
  while (Date.now() - start < timeoutMs) {
    const item = client.inventory.items().find(predicate);
    if (item) return item;
    await wait(250);
  }
  throw new Error('Timed out waiting for SourceMinions item in player inventory');
}

async function runFirstBoot() {
  startServer();
  await waitForLog(/Done \([\d.]+s\)!/);
  await waitForLog(/SourceMinions ready:/);

  consoleCommand('op SourceMinionsQA');
  await wait(1500);

  const { client, messages } = await connectBot();
  bot = client;
  await wait(1200);
  client.chat('/gamemode creative');
  await wait(800);

  client.chat('/minions version');
  await wait(1200);
  if (!messages.some(m => m.includes('1.0.0'))) {
    throw new Error('Player command /minions version did not return plugin version');
  }

  client.chat('/minions language en');
  await wait(800);
  client.chat('/minions give SourceMinionsQA minion cobblestone 1 1');
  const minionItem = await waitForInventory(client, item => item.name === 'cobblestone');
  log(`Found signed minion item: ${minionItem.name} x${minionItem.count}`);

  // Build a clear 7x7 working pad with a solid floor so a mining minion can
  // perform both its setup and harvest cycles without terrain blocking its area.
  client.chat('/fill ~-3 ~-1 ~-3 ~3 ~-1 ~3 stone');
  await wait(500);
  client.chat('/fill ~-3 ~ ~-3 ~3 ~2 ~3 air');
  await wait(700);
  const ground = client.blockAt(client.entity.position.offset(0, -1, 0));
  if (!ground || ground.boundingBox !== 'block') {
    throw new Error('Could not prepare a solid floor beneath the test minion');
  }

  await client.equip(minionItem, 'hand');
  try {
    await client.placeBlock(ground, new Vec3(0, 1, 0));
  } catch (error) {
    // SourceMinions cancels vanilla block placement after consuming its signed item and
    // creating its own minion record/entity; Mineflayer therefore sees the target remain air.
    log(`Placement packet returned expected cancelled-block response: ${error.message}`);
  }
  await wait(1200);
  if (!messages.some(m => /minion placed/i.test(m))) {
    throw new Error('SourceMinions did not confirm placement of the signed minion item');
  }
  client.chat('/minions admin info');
  await wait(1500);
  if (!messages.some(m => /placed:\s*1/i.test(m))) {
    throw new Error('Server-side admin diagnostics did not confirm exactly one placed minion');
  }

  // Allow at least two 15-second cobblestone-minion actions: setup then harvest.
  await wait(38000);
  client.chat('/minions admin save');
  await wait(2200);
  const livePlayerDir = path.join(dir, 'plugins', 'SourceMinions', 'data', 'players');
  const livePlayerFiles = fs.existsSync(livePlayerDir)
    ? fs.readdirSync(livePlayerDir).filter(name => name.endsWith('.yml'))
    : [];
  if (livePlayerFiles.length !== 1) {
    throw new Error(`Expected one player data file after admin save, found ${livePlayerFiles.length}`);
  }
  const livePlayerFile = path.join(livePlayerDir, livePlayerFiles[0]);
  let liveYaml = '';
  let minionMatch = null;
  const saveDeadline = Date.now() + 15000;
  while (Date.now() < saveDeadline) {
    liveYaml = fs.readFileSync(livePlayerFile, 'utf8');
    minionMatch = liveYaml.match(/^  ([0-9a-f-]{36}):\\s*$/m);
    if (minionMatch) break;
    await wait(250); // DataStore writes player snapshots asynchronously and atomically.
  }
  if (!minionMatch) throw new Error('Could not find the persisted minion UUID in player data after async save');
  const minionId = minionMatch[1];
  client.chat(`/minions admin info ${minionId}`);
  await wait(1500);
  if (!messages.some(m => /produced:\\s*[1-9][0-9]*/i.test(m))) {
    throw new Error('Cobblestone minion did not record production after live Paper scheduler cycles');
  }

  client.chat('/minions admin perf');
  await wait(700);
  client.chat('/minions admin world list');
  await wait(700);
  client.chat('/minions admin type list');
  await wait(700);
  client.chat('/minions admin save');
  await wait(1500);

  client.quit();
  bot = null;
  await stopServer();

  const playerDir = path.join(dir, 'plugins', 'SourceMinions', 'data', 'players');
  const files = fs.existsSync(playerDir)
    ? fs.readdirSync(playerDir).filter(name => name.endsWith('.yml'))
    : [];
  if (files.length !== 1) {
    throw new Error(`Expected one persisted player YAML after clean save, found ${files.length}`);
  }
  const playerYaml = fs.readFileSync(path.join(playerDir, files[0]), 'utf8');
  if (!/cobblestone/.test(playerYaml) || !/placed:\s*true/i.test(playerYaml)) {
    throw new Error('Persisted player data does not contain the placed cobblestone minion');
  }
  if (!fs.existsSync(path.join(dir, 'plugins', 'SourceMinions', 'data', 'secret.key'))) {
    throw new Error('SourceMinions signing key was not created');
  }
  log('PASS: player data and placed minion were durably written before shutdown.');
}

async function runRestartBoot() {
  startServer();
  await waitForLog(/Done \([\d.]+s\)!/);
  await waitForLog(/Loaded 1 player files \(1 read\)\./);
  await waitForLog(/SourceMinions ready:/);

  consoleCommand('minions admin info');
  await wait(1200);
  if (!/minions: 1 \((?:placed|colocados): 1\)/i.test(logBuffer)) {
    throw new Error('Persisted minion was not restored as one placed minion after restart');
  }

  const { client, messages } = await connectBot();
  bot = client;
  await wait(800);
  client.chat('/minions version');
  await wait(1200);
  if (!messages.some(m => m.includes('1.0.0'))) {
    throw new Error('Plugin player command failed after server restart');
  }
  client.chat('/minions admin repair');
  await wait(1000);
  client.chat('/minions admin save');
  await wait(1000);
  client.quit();
  bot = null;
  await stopServer();
  log('PASS: restart recovered the player file and placed minion; admin repair/save commands ran.');
}

try {
  log('Starting isolated Paper 1.21.4 runtime validation for SourceMinions.');
  await runFirstBoot();
  await runRestartBoot();
  log('PAPER_RUNTIME_RESULT=PASS');
} catch (error) {
  log(`PAPER_RUNTIME_RESULT=FAIL: ${error.stack || error}`);
  if (bot) {
    try { bot.quit(); } catch {}
  }
  try { await stopServer(); } catch (stopError) { log(String(stopError)); }
  process.exitCode = 1;
}
