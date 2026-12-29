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
let persistedMinionId = null;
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
  // Register the exit listener before sending "stop" so a fast shutdown cannot race past it.
  const process = server;
  const exited = new Promise(resolve => {
    if (process.exitCode !== null) resolve();
    else process.once('exit', resolve);
  });
  consoleCommand('stop');
  await Promise.race([
    exited,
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

  // Expand only the test world minion storage to exercise offline catch-up without a full vault.
  const typesFile = path.join(dir, 'plugins', 'SourceMinions', 'minion-types.yml');
  const typesText = fs.readFileSync(typesFile, 'utf8');
  const defaultMiningStorage = 'storage: [1, 3, 5, 7, 9, 12, 15, 18, 21, 24, 27]';
  if (!typesText.includes(defaultMiningStorage)) throw new Error('Default mining storage tier table not found');
  fs.writeFileSync(typesFile, typesText.replace(defaultMiningStorage,
    'storage: [4, 5, 6, 7, 9, 12, 15, 18, 21, 24, 27]'));
  consoleCommand('minions reload');
  await wait(1500);
  if (/Reload failed:/i.test(logBuffer)) throw new Error('Valid runtime configuration reload failed');

  const validTypesText = fs.readFileSync(typesFile, 'utf8');
  const invalidTypesText = validTypesText.replace(
    'storage: [4, 5, 6, 7, 9, 12, 15, 18, 21, 24, 27]',
    'storage: [not-a-number, 5, 6, 7, 9, 12, 15, 18, 21, 24, 27]');
  if (invalidTypesText === validTypesText) throw new Error('Could not stage invalid type config for rollback test');
  fs.writeFileSync(typesFile, invalidTypesText);
  const invalidReloadStart = logBuffer.length;
  consoleCommand('minions reload');
  await wait(1200);
  if (!/Reload failed:/i.test(logBuffer.slice(invalidReloadStart))) {
    throw new Error('Invalid type configuration was not rejected by safe reload');
  }
  fs.writeFileSync(typesFile, validTypesText);
  const restoredReloadStart = logBuffer.length;
  consoleCommand('minions reload');
  await wait(1200);
  if (/Reload failed:/i.test(logBuffer.slice(restoredReloadStart))) {
    throw new Error('Restored valid type configuration did not reload after rollback test');
  }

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
  await wait(1500);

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
  if (!/^total-produced:\s*[1-9][0-9]*$/mi.test(playerYaml)) {
    throw new Error('Cobblestone minion did not persist any production after live Paper scheduler cycles');
  }
  if (!/vault:\s*\n\s+size: 4/m.test(playerYaml)) {
    throw new Error('Runtime config reload did not apply four-slot mining storage');
  }
  const minionMatch = playerYaml.match(/^  ([0-9a-f-]{36}):\s*$/m);
  if (!minionMatch) throw new Error('Could not find the persisted minion UUID after clean shutdown');
  persistedMinionId = minionMatch[1];

  // Seed a valid, durable overflow queue to verify DROP recovery after a real Paper restart.
  const stagedDropYaml = playerYaml.replace(
    '    full-policy: STOP\n',
    '    full-policy: DROP\n    pending-drops:\n      COBBLESTONE: 3\n');
  if (stagedDropYaml === playerYaml) {
    throw new Error('Could not stage persisted DROP overflow for restart validation');
  }
  fs.writeFileSync(path.join(playerDir, files[0]), stagedDropYaml);
  log('Staged three pending cobblestone items to verify DROP delivery after restart.');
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

  // Keep the owner offline beyond the configured catch-up minimum.
  await wait(23000);
  consoleCommand('minions admin info');
  await wait(1000);
  if (!/minions: 1 \((?:placed|colocados): 1\)/i.test(logBuffer)) {
    throw new Error('Persisted minion was not restored as one placed minion after restart');
  }
  if (!persistedMinionId) throw new Error('Missing minion ID from first boot snapshot');
  consoleCommand(`minions admin info ${persistedMinionId}`);
  await wait(900);
  if (!/producido: [1-9][0-9]*/i.test(logBuffer)) {
    throw new Error('Production statistics did not survive the Paper restart');
  }

  const { client, messages } = await connectBot();
  bot = client;
  await wait(1000);
  client.chat('/minions version');
  await wait(1000);
  if (!messages.some(m => m.includes('1.0.0'))) {
    throw new Error('Plugin player command failed after server restart');
  }

  client.chat(`/minions admin info ${persistedMinionId}`);
  await wait(1800);
  if (!messages.some(m => /produced: [2-9][0-9]*/i.test(m))) {
    throw new Error('Offline catch-up did not add production when the owner rejoined');
  }

  client.chat(`/minions sell ${persistedMinionId}`);
  await wait(900);
  if (!messages.some(m => /Selling is disabled in economy.yml/i.test(m))) {
    throw new Error('Disabled economy did not safely reject selling without Vault');
  }

  client.chat('/minions give SourceMinionsQA upgrade swift_gear');
  await wait(700);
  client.chat('/minions give SourceMinionsQA upgrade resource_optimizer');
  await wait(700);
  client.chat(`/minions preset ${persistedMinionId} balanced_efficiency`);
  await wait(1500);
  if (!messages.some(m => /Preset balanced_efficiency applied/i.test(m))) {
    throw new Error('Signed upgrade preset did not apply to the placed minion');
  }

  client.chat('/minions admin repair');
  await wait(900);
  client.chat('/minions admin save');
  await wait(900);
  client.quit();
  bot = null;
  await stopServer();

  const playerDir = path.join(dir, 'plugins', 'SourceMinions', 'data', 'players');
  const playerFiles = fs.readdirSync(playerDir).filter(name => name.endsWith('.yml'));
  if (playerFiles.length !== 1) throw new Error('Player data file missing after offline/preset test');
  const finalYaml = fs.readFileSync(path.join(playerDir, playerFiles[0]), 'utf8');
  if (!/^\s+offline:\s*[1-9][0-9]*/mi.test(finalYaml)) {
    throw new Error('Offline production statistics were not persisted');
  }
  if (!/swift_gear/.test(finalYaml) || !/resource_optimizer/.test(finalYaml)) {
    throw new Error('Balanced efficiency preset upgrades were not persisted');
  }
  if (!/pending-drops:3/.test(finalYaml)) {
    throw new Error('Persisted DROP overflow was not acknowledged after the minion chunk loaded');
  }
  if (/pending-drops:\s*\n\s+COBBLESTONE:/m.test(finalYaml)) {
    throw new Error('Pending DROP overflow remained queued after its chunk loaded');
  }
  log('PASS: persisted DROP overflow was delivered and acknowledged after restart.');
  log('PASS: offline catch-up, disabled economy, and signed upgrade preset persisted.');
  await runFinalBoot();
}

async function runFinalBoot() {
  startServer();
  await waitForLog(/Done \([\d.]+s\)!/);
  await waitForLog(/Loaded 1 player files \(1 read\)\./);
  await waitForLog(/SourceMinions ready:/);
  const { client, messages } = await connectBot();
  bot = client;
  await wait(800);
  client.chat(`/minions preset ${persistedMinionId} balanced_efficiency`);
  await wait(1200);
  if (!messages.some(m => /already installed or requires no changes/i.test(m))) {
    throw new Error('Installed upgrade preset was not restored after another Paper restart');
  }
  client.chat(`/minions sell ${persistedMinionId}`);
  await wait(800);
  if (!messages.some(m => /Selling is disabled in economy.yml/i.test(m))) {
    throw new Error('Disabled economy state did not survive the final restart');
  }
  client.chat('/minions admin save');
  await wait(900);
  client.quit();
  bot = null;
  await stopServer();
  log('PASS: final boot recovered installed upgrades and disabled-economy configuration.');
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
