import fs from 'node:fs';
import path from 'node:path';
import { spawn } from 'node:child_process';
import mineflayer from 'mineflayer';
import { Vec3 } from 'vec3';

const root = process.cwd();
const dir = path.join(root, '.paper-test');
const depsDir = path.join(root, '.paper-test-deps');
fs.rmSync(dir, { recursive: true, force: true });
fs.mkdirSync(path.join(dir, 'plugins'), { recursive: true });
fs.copyFileSync('paper.jar', path.join(dir, 'paper.jar'));
fs.copyFileSync('target/SourceMinions-1.1.0.jar',
  path.join(dir, 'plugins', 'SourceMinions-1.1.0.jar'));
if (!fs.existsSync('target/SourceMinionsPaperQA.jar')) {
  throw new Error('Paper QA helper plugin was not built');
}
fs.copyFileSync('target/SourceMinionsPaperQA.jar',
  path.join(dir, 'plugins', 'SourceMinionsPaperQA.jar'));
for (const fixture of [
  'FakeGriefPrevention.jar',
  'FakeWorldGuard.jar',
  'FakeBentoBox.jar',
  'FakeSuperiorSkyblock.jar',
  'FakeLands.jar'
]) {
  if (!fs.existsSync(path.join('target', fixture))) {
    throw new Error(`Protection API contract fixture was not built: ${fixture}`);
  }
  fs.copyFileSync(path.join('target', fixture), path.join(dir, 'plugins', fixture));
}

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
let auxiliaryBots = [];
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

async function waitForLog(pattern, timeoutMs = 90000) {
  const start = Date.now();
  while (Date.now() - start < timeoutMs) {
    if (pattern.test(logBuffer)) return;
    if (!server || server.exitCode !== null) throw new Error(`Paper exited before log pattern: ${pattern}`);
    await wait(500);
  }
  throw new Error(`Timed out waiting for Paper log pattern: ${pattern}`);
}

async function crashServer() {
  if (!server || server.exitCode !== null) return;
  const child = server;
  const exited = new Promise(resolve => {
    if (child.exitCode !== null) resolve();
    else child.once('exit', resolve);
  });
  child.kill('SIGKILL');
  const terminated = await Promise.race([
    exited.then(() => true),
    wait(10000).then(() => false)
  ]);
  if (!terminated) throw new Error('Paper process did not terminate after SIGKILL');
  log('Paper process terminated abruptly without running Bukkit shutdown hooks.');
}

async function stopServer() {
  if (!server || server.exitCode !== null) return;
  // Register the exit listener before sending "stop" so a fast shutdown cannot race past it.
  const child = server;
  const exited = new Promise(resolve => {
    if (child.exitCode !== null) resolve();
    else child.once('exit', resolve);
  });
  consoleCommand('stop');
  const cleanShutdown = await Promise.race([
    exited.then(() => true),
    wait(30000).then(() => false)
  ]);
  if (cleanShutdown) return;

  log('Paper did not exit after /stop within 30 seconds; forcing process cleanup for diagnostics.');
  child.kill('SIGTERM');
  const terminated = await Promise.race([
    exited.then(() => true),
    wait(10000).then(() => false)
  ]);
  if (!terminated) child.kill('SIGKILL');
  throw new Error('Paper failed to shut down gracefully within 30 seconds');
}

function connectBot(username = 'SourceMinionsQA') {
  return new Promise((resolve, reject) => {
    const client = mineflayer.createBot({
      host: '127.0.0.1',
      port: 25565,
      username,
      auth: 'offline',
      version: '1.21.8'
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

async function waitForMessage(messages, fromIndex, predicate, timeoutMs = 5000) {
  const start = Date.now();
  while (Date.now() - start < timeoutMs) {
    const matches = typeof predicate === 'function' ? predicate : value => predicate.test(value);
    const message = messages.slice(fromIndex).find(matches);
    if (message) return message;
    await wait(100);
  }
  return null;
}

function installEconomyProvider() {
  const vault = path.join(depsDir, 'Vault.jar');
  const essentials = path.join(depsDir, 'EssentialsX-2.21.2.jar');
  if (!fs.existsSync(vault) || !fs.existsSync(essentials)) {
    throw new Error('Pinned Vault/EssentialsX test plugins were not downloaded');
  }
  fs.mkdirSync(path.join(dir, 'plugins', 'Essentials', 'userdata'), { recursive: true });
  fs.copyFileSync(vault, path.join(dir, 'plugins', 'Vault.jar'));
  fs.copyFileSync(essentials, path.join(dir, 'plugins', 'EssentialsX-2.21.2.jar'));
  log('Installed pinned Vault 1.7.3 and EssentialsX 2.21.2 for the provider-present boot.');
}

async function runFirstBoot() {
  startServer();
  await waitForLog(/Done \([\d.]+s\)!/);
  await waitForLog(/SourceMinions ready:/);

  // Enable a deterministic cobblestone price for provider-absent and provider-present paths.
  const economyFile = path.join(dir, 'plugins', 'SourceMinions', 'economy.yml');
  let economyText = fs.readFileSync(economyFile, 'utf8');
  if (!/^enabled: false$/m.test(economyText)
      || !economyText.includes('multipliers:\n  default: 1.0')
      || !/^prices:$/m.test(economyText)) {
    throw new Error('Default economy.yml did not match the expected release test fixture');
  }
  economyText = economyText
    .replace(/^enabled: false$/m, 'enabled: true')
    .replace(/^tax-percent: 0\.0$/m, 'tax-percent: 10.0')
    .replace('multipliers:\n  default: 1.0', 'multipliers:\n  default: 2.0')
    .replace(/^prices:$/m, 'prices:\n  COBBLESTONE: 1.0');
  fs.writeFileSync(economyFile, economyText);
  consoleCommand('minions reload');
  await wait(1500);
  if (/Reload failed:/i.test(logBuffer)) throw new Error('Configured Vault economy settings did not reload');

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
  if (!messages.some(m => m.includes('1.1.0'))) {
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

  // Verify the compact ArmorStand model on a real Paper entity (including refresh/adoption path).
  consoleCommand('paperqa visual first');
  await waitForLog(/PAPER_QA_VISUAL_SIZE_PASS|PAPER_QA_FAIL/, 15000);
  if (/PAPER_QA_FAIL/.test(logBuffer)) throw new Error('Compact minion visual size test failed');

  // Exercise chunk unload/load lifecycle callbacks through Paper's event dispatcher.
  consoleCommand('paperqa chunk first');
  await waitForLog(/PAPER_QA_CHUNK_UNLOAD_EVENT|PAPER_QA_FAIL/, 15000);
  if (/PAPER_QA_FAIL/.test(logBuffer)) throw new Error('Paper QA chunk-unload helper reported a failure');
  await waitForLog(/PAPER_QA_CHUNK_LOAD_EVENT|PAPER_QA_FAIL/, 15000);
  if (/PAPER_QA_FAIL/.test(logBuffer)) throw new Error('Paper QA chunk-reload helper reported a failure');
  await waitForLog(/PAPER_QA_CHUNK_WORK_RESUMED|PAPER_QA_FAIL/, 60000);
  if (/PAPER_QA_FAIL/.test(logBuffer)) throw new Error('Minion did not resume after its chunk reloaded');

  // Prove Paper physically unloads and reloads an unpinned chunk, not only that
  // synthetic Bukkit lifecycle events are handled correctly.
  consoleCommand('paperqa chunkphysical first');
  await waitForLog(/PAPER_QA_CHUNK_PHYSICAL_UNLOAD_PASS|PAPER_QA_FAIL/, 15000);
  if (/PAPER_QA_FAIL/.test(logBuffer)) throw new Error('Physical Paper chunk unload test failed');
  await waitForLog(/PAPER_QA_CHUNK_PHYSICAL_RELOAD_PASS|PAPER_QA_FAIL/, 15000);
  if (/PAPER_QA_FAIL/.test(logBuffer)) throw new Error('Physical Paper chunk reload test failed');

  consoleCommand('paperqa protection first');
  await waitForLog(/PAPER_QA_PROTECTION_PASS|PAPER_QA_FAIL/, 15000);
  if (/PAPER_QA_FAIL/.test(logBuffer)) throw new Error('optional protection adapter contract test failed');

  consoleCommand('paperqa dropfailure first');
  await waitForLog(/PAPER_QA_DROP_FAILURE_PASS|PAPER_QA_FAIL/, 15000);
  if (/PAPER_QA_FAIL/.test(logBuffer)) throw new Error('partial DROP spawn recovery test failed');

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
  let stagedDropYaml = playerYaml.replace(
    '    full-policy: STOP\n',
    '    full-policy: DROP\n');
  const vaultStart = stagedDropYaml.indexOf('    vault:');
  if (vaultStart < 0) throw new Error('Could not find the persisted minion vault to stage overflow');
  const fullVaultBlock = [
    '    vault:',
    '      size: 4',
    '      items:',
    "        '0':",
    '          ==: org.bukkit.inventory.ItemStack',
    '          v: 4189',
    '          type: COBBLESTONE',
    '          amount: 64',
    "        '1':",
    '          ==: org.bukkit.inventory.ItemStack',
    '          v: 4189',
    '          type: COBBLESTONE',
    '          amount: 64',
    "        '2':",
    '          ==: org.bukkit.inventory.ItemStack',
    '          v: 4189',
    '          type: COBBLESTONE',
    '          amount: 64',
    "        '3':",
    '          ==: org.bukkit.inventory.ItemStack',
    '          v: 4189',
    '          type: COBBLESTONE',
    '          amount: 64',
    "        '50000':",
    '          ==: org.bukkit.inventory.ItemStack',
    '          v: 4189',
    '          type: DIAMOND',
    '          amount: 1'
  ].join('\n');
  stagedDropYaml = stagedDropYaml.slice(0, vaultStart) + fullVaultBlock + '\n';
  // A malformed persisted depot size must be clamped, not used for an unbounded array allocation.
  const oversizedDepot = stagedDropYaml.replace(/^(depot:\n\s+size:)\s+\d+/m, '$1 2147483647');
  if (oversizedDepot === stagedDropYaml) {
    throw new Error('Could not stage oversized persisted depot size for recovery regression test');
  }
  stagedDropYaml = oversizedDepot;
  // More than three persisted sockets are impossible under the validated configuration limits.
  const oversizedUpgrades = stagedDropYaml.replace(
    /^    upgrades:.*\n(?:    - .*\n)*/m,
    "    upgrades:\n    - '-'\n    - '-'\n    - '-'\n    - '-'\n");
  if (oversizedUpgrades === stagedDropYaml) {
    throw new Error('Could not stage oversized upgrade socket list for recovery regression test');
  }
  stagedDropYaml = oversizedUpgrades;
  if (!/full-policy: DROP/.test(stagedDropYaml) || (stagedDropYaml.match(/amount: 64/g) || []).length !== 4) {
    throw new Error('Could not stage four full cobblestone stacks with DROP overflow policy');
  }
  fs.writeFileSync(path.join(playerDir, files[0]), stagedDropYaml);
  log('Staged a full four-slot cobblestone vault with DROP policy; offline catch-up must create and deliver overflow.');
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
  if (!/Clamped persisted vault size 2147483647 to 540 slots at depot/.test(logBuffer)) {
    throw new Error('Oversized persisted depot was not safely clamped during player-data recovery');
  }
  log('PASS: oversized persisted depot size was clamped without allocating an unbounded vault.');
  if (!/Skipped persisted vault slot 50000 outside the validated size of 4 slots at minion storage/.test(logBuffer)) {
    throw new Error('Out-of-range persisted minion vault slot was not ignored');
  }
  log('PASS: out-of-range persisted minion vault slot was ignored without expanding storage.');
  if (!/Clamped persisted upgrade sockets from 4 to 3/.test(logBuffer)) {
    throw new Error('Oversized persisted upgrade socket list was not safely clamped during player-data recovery');
  }
  log('PASS: oversized persisted upgrade socket list was clamped to the supported maximum.');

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
  if (!messages.some(m => m.includes('1.1.0'))) {
    throw new Error('Plugin player command failed after server restart');
  }

  client.chat(`/minions admin info ${persistedMinionId}`);
  await wait(1800);
  if (!messages.some(m => /produced: [2-9][0-9]*/i.test(m))) {
    throw new Error('Offline catch-up did not add production when the owner rejoined');
  }

  const unavailableStart = messages.length;
  client.chat(`/minions sell ${persistedMinionId}`);
  await wait(900);
  if (!messages.slice(unavailableStart).some(m => /Vault or a compatible economy provider is unavailable/i.test(m))) {
    throw new Error('Enabled economy without Vault did not safely report the missing provider');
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
  if (!/(?:type: COBBLESTONE|id: minecraft:cobblestone)/.test(finalYaml)) {
    throw new Error('Vault-unavailable sale path did not preserve the minion storage contents');
  }
  const fullCobbleStacks = (finalYaml.match(/(?:type: COBBLESTONE\s*\n\s*amount: 64|id: minecraft:cobblestone\s*\n\s*count: 64)/g) || []).length;
  if (fullCobbleStacks !== 4) {
    throw new Error(`Offline DROP overflow altered the four full storage stacks: found ${fullCobbleStacks}`);
  }
  if (!/pending-drops:[1-9][0-9]*/.test(finalYaml)) {
    throw new Error('Real offline production did not create and acknowledge DROP overflow after the minion chunk loaded');
  }
  if (/pending-drops:\s*\n\s+COBBLESTONE:/m.test(finalYaml)) {
    throw new Error('Pending DROP overflow remained queued after its chunk loaded');
  }
  log('PASS: persisted DROP overflow was delivered and acknowledged after restart.');
  log('PASS: offline catch-up, missing-provider handling, and signed upgrade preset persisted.');
  await runFinalBoot();
}

async function runFinalBoot() {
  installEconomyProvider();
  startServer();
  await waitForLog(/Done \([\d.]+s\)!/);
  await waitForLog(/Loaded 1 player files \(1 read\)\./);
  await waitForLog(/SourceMinions ready:/);
  consoleCommand('plugins');
  await wait(1200);
  const pluginSummary = logBuffer.split(String.fromCharCode(10))
    .find(line => line.includes('Essentials (2.21.2)') && line.includes('Vault (1.7.3-b'));
  if (!pluginSummary) throw new Error('Vault/EssentialsX did not both load in Paper: plugin summary missing');
  log('Waiting for Vault to hook EssentialsX economy.');
  await waitForLog(/\[Vault\] \[Economy\] Essentials Economy hooked\./);
  log('PASS: Vault registered the EssentialsX economy provider.');

  const { client, messages } = await connectBot();
  bot = client;
  await wait(800);
  client.chat(`/minions preset ${persistedMinionId} balanced_efficiency`);
  await wait(1200);
  if (!messages.some(m => /already installed or requires no changes/i.test(m))) {
    throw new Error('Installed upgrade preset was not restored after another Paper restart');
  }

  // Exercise the real container-link event, transfer filters/budgets, and unloaded-chunk guard.
  consoleCommand(`paperqa logistics ${persistedMinionId}`);
  await waitForLog(/PAPER_QA_LOGISTICS_PASS|PAPER_QA_FAIL/, 60000);
  if (/PAPER_QA_FAIL/.test(logBuffer)) throw new Error('Paper QA logistics helper reported a failure');

  consoleCommand(`paperqa pickupunloaded ${persistedMinionId}`);
  await waitForLog(/PAPER_QA_PICKUP_UNLOADED_PASS|PAPER_QA_FAIL/, 60000);
  if (/PAPER_QA_FAIL/.test(logBuffer)) throw new Error('Unloaded-area pickup safety test failed');

  consoleCommand(`paperqa deletefailure ${persistedMinionId}`);
  await waitForLog(/PAPER_QA_DELETE_DROP_ROLLBACK_PASS|PAPER_QA_FAIL/, 30000);
  if (/PAPER_QA_FAIL/.test(logBuffer)) throw new Error('Admin delete drop rollback test failed');

  consoleCommand(`paperqa benchmark ${persistedMinionId}`);
  await waitForLog(/PAPER_QA_BENCHMARK_PASS|PAPER_QA_FAIL/, 90000);
  if (/PAPER_QA_FAIL/.test(logBuffer)) throw new Error('64-minion scheduler scale benchmark failed');

  const economyFile = path.join(dir, 'plugins', 'SourceMinions', 'economy.yml');
  let economyText = fs.readFileSync(economyFile, 'utf8');
  economyText = economyText.replace(/^max-payout-per-sale: .*$/m, 'max-payout-per-sale: 0.01');
  fs.writeFileSync(economyFile, economyText);
  const limitReloadStart = logBuffer.length;
  consoleCommand('minions reload');
  await wait(1500);
  if (/Reload failed:/i.test(logBuffer.slice(limitReloadStart))) throw new Error('Payout-limit test configuration did not reload');
  log('Testing max-payout-per-sale rejection.');
  const limitStart = messages.length;
  client.chat(`/minions sell ${persistedMinionId}`);
  const limitMessage = await waitForMessage(messages, limitStart,
    m => /payout exceeds the configured limit/i.test(m), 5000);
  if (!limitMessage) {
    throw new Error('Vault sale did not reject a payout above max-payout-per-sale');
  }

  economyText = economyText.replace(/^max-payout-per-sale: .*$/m, 'max-payout-per-sale: 1000000.0');
  fs.writeFileSync(economyFile, economyText);
  const successReloadStart = logBuffer.length;
  consoleCommand('minions reload');
  await wait(1500);
  if (/Reload failed:/i.test(logBuffer.slice(successReloadStart))) throw new Error('Normal payout configuration did not reload');
  log('Testing successful Vault sale and tax/multiplier calculation.');
  const saleStart = messages.length;
  client.chat(`/minions sell ${persistedMinionId}`);
  const saleMessage = await waitForMessage(messages, saleStart,
    m => /Sold [1-9][0-9]* items\./i.test(m), 5000);
  if (!saleMessage) throw new Error('Vault economy provider did not complete a successful minion sale');

  log('Verifying EssentialsX balance after the Vault deposit.');
  const balanceStart = messages.length;
  client.chat('/balance');
  await wait(1000);
  const balanceMessage = messages.slice(balanceStart).find(m => /\$[0-9]/.test(m));
  const balanceValue = balanceMessage?.match(/\$([0-9,]+(?:\.[0-9]{1,2})?)/)?.[1]?.replace(/,/g, '');
  if (!balanceValue || Number(balanceValue) <= 0) {
    throw new Error(`EssentialsX balance did not reflect the Vault deposit: ${balanceMessage || 'no balance response'}`);
  }

  economyText = economyText.replace(/^enabled: true$/m, 'enabled: false');
  fs.writeFileSync(economyFile, economyText);
  const disabledReloadStart = logBuffer.length;
  consoleCommand('minions reload');
  await wait(1500);
  if (/Reload failed:/i.test(logBuffer.slice(disabledReloadStart))) throw new Error('Disabled economy configuration did not reload');
  const disabledStart = messages.length;
  client.chat(`/minions sell ${persistedMinionId}`);
  await wait(900);
  if (!messages.slice(disabledStart).some(m => /Selling is disabled in economy.yml/i.test(m))) {
    throw new Error('Disabled economy did not safely reject selling after provider success');
  }

  client.chat('/minions admin save');
  await wait(900);
  consoleCommand(`paperqa durable ${persistedMinionId}`);
  await waitForLog(/PAPER_QA_DURABLE_SAVED files=/, 15000);
  consoleCommand(`paperqa journal ${persistedMinionId}`);
  await waitForLog(/PAPER_QA_ECONOMY_JOURNAL_CREATED id=/, 10000);
  client.quit();
  bot = null;
  await crashServer();

  log('Verifying durable economy transaction ledger after abrupt Paper termination.');
  const ledgerFile = path.join(dir, 'plugins', 'SourceMinions', 'data', 'economy-transactions.csv');
  if (!fs.existsSync(ledgerFile)) throw new Error('Successful Vault sale did not create the economy audit ledger');
  const ledgerLines = fs.readFileSync(ledgerFile, 'utf8').trim().split(/\r?\n/);
  if (ledgerLines.length < 2 || !ledgerLines[0].startsWith('timestamp_ms,minion_id,owner_uuid,item_count,gross,tax,multiplier,net')) {
    throw new Error('Economy audit ledger is missing its header or successful sale record');
  }
  const saleColumns = ledgerLines.at(-1).split(',');
  if (saleColumns.length !== 8 || Number(saleColumns[4]) <= 0 || Number(saleColumns[5]) <= 0
      || Number(saleColumns[6]) !== 2.0 || Number(saleColumns[7]) <= 0) {
    throw new Error(`Economy ledger did not persist the configured multiplier/tax/net values: ${ledgerLines.at(-1)}`);
  }
  const playerDataDirectory = path.join(dir, 'plugins', 'SourceMinions', 'data', 'players');
  const playerDataFile = fs.readdirSync(playerDataDirectory).find(file => file.endsWith('.yml'));
  if (!playerDataFile) throw new Error("Could not resolve the test owner's persisted player UUID");
  const ownerUuid = path.basename(playerDataFile, '.yml');
  const essentialsUserFile = path.join(dir, 'plugins', 'Essentials', 'userdata', `${ownerUuid}.yml`);
  if (!fs.existsSync(essentialsUserFile)) throw new Error('EssentialsX did not persist the owner userdata file');
  const essentialsUserData = fs.readFileSync(essentialsUserFile, 'utf8');
  const persistedMoney = essentialsUserData.match(/^money:\s*['"]?([0-9]+(?:\.[0-9]+)?)['"]?\s*$/m)?.[1];
  if (!persistedMoney || Math.abs(Number(persistedMoney) - Number(balanceValue)) > 0.01) {
    throw new Error(`EssentialsX persisted balance does not match the Vault deposit: ${persistedMoney || 'missing'} vs ${balanceValue}`);
  }
  log('PASS: EssentialsX persisted the credited Vault balance to userdata after shutdown.');
  log('PASS: Vault provider, payout limit, tax, multiplier, balance deposit, disabled toggle, and durable ledger.');
  await runCrashRecoveryBoot();
}

async function runCrashRecoveryBoot() {
  startServer();
  await waitForLog(/Done \([\d.]+s\)!/);
  await waitForLog(/Loaded 1 player files \(1 read\)\./);
  await waitForLog(/SourceMinions ready:/);
  if (/Failed to load player file|Could not read player data|PAPER_QA_FAIL/i.test(logBuffer)) {
    throw new Error('Persisted player data did not survive abrupt Paper termination cleanly');
  }
  const { client, messages } = await connectBot();
  bot = client;
  consoleCommand(`paperqa journal ${persistedMinionId}`);
  await waitForLog(/PAPER_QA_ECONOMY_JOURNAL_RECOVERY_PASS id=/, 10000);
  consoleCommand(`minions admin info ${persistedMinionId}`);
  await waitForLog(/(?:produced|producido): [1-9][0-9]*/i, 10000);
  log('PASS: player data, economy ledger, and fail-closed sale marker recovered after abrupt Paper termination without Bukkit shutdown hooks.');
  client.quit();
  bot = null;
  await stopServer();
  await runRealProtectionBoot();
}

async function runRealProtectionBoot() {
  const realDeps = path.join(root, '.paper-test-protection-deps');
  const pluginsDir = path.join(dir, 'plugins');
  for (const name of fs.readdirSync(pluginsDir)) {
    if (/^Fake(?:GriefPrevention|WorldGuard|BentoBox|SuperiorSkyblock|Lands)\.jar$/i.test(name)) {
      fs.rmSync(path.join(pluginsDir, name), { force: true });
    }
  }
  const realPlugins = [
    'worldedit-bukkit-7.3.16.jar',
    'worldguard-bukkit-7.0.14-dist.jar',
    'GriefPrevention-16.18.4.jar',
    'BentoBox-3.7.4.jar',
    'SuperiorSkyblock2-2026.4.jar'
  ];
  for (const name of realPlugins) {
    const source = path.join(realDeps, name);
    if (!fs.existsSync(source)) throw new Error(`Missing real protection plugin artifact: ${name}`);
    fs.copyFileSync(source, path.join(pluginsDir, name));
  }
  const addonDirectory = path.join(pluginsDir, 'BentoBox', 'addons');
  fs.mkdirSync(addonDirectory, { recursive: true });
  fs.copyFileSync(path.join(realDeps, 'BSkyBlock-1.19.1.jar'),
    path.join(addonDirectory, 'BSkyBlock-1.19.1.jar'));
  log('Starting second Paper boot with real WorldEdit, WorldGuard, GriefPrevention, BentoBox/BSkyBlock and SuperiorSkyblock2 2026.4 distributions.');
  startServer();
  await waitForLog(/Done \([\d.]+s\)!/);
  await waitForLog(/SourceMinions ready:/);
  for (const marker of [
    /\[WorldEdit\] Enabling WorldEdit v7\.3\.16/,
    /\[WorldGuard\] Enabling WorldGuard v7\.0\.14/,
    /\[GriefPrevention\] Enabling GriefPrevention v16\.18\.4/,
    /\[BentoBox\] Enabling BentoBox v3\.7\.4/,
    /\[SuperiorSkyblock2\] Enabling SuperiorSkyblock2 v2026\.4/
  ]) {
    if (!marker.test(logBuffer)) throw new Error(`A real protection plugin did not start: ${marker}`);
  }
  if (!/BSkyBlock/i.test(logBuffer)) throw new Error('BentoBox did not report loading the real BSkyBlock addon');
  const { client } = await connectBot();
  bot = client;
  const { client: memberClient } = await connectBot('MinionMemberQA');
  auxiliaryBots.push(memberClient);
  const { client: visitorClient } = await connectBot('MinionVisitorQA');
  auxiliaryBots.push(visitorClient);
  await wait(1500);
  consoleCommand(`paperqa protectionreal ${persistedMinionId}`);
  await waitForLog(/PAPER_QA_REAL_PROTECTION_PASS|PAPER_QA_FAIL/, 120000);
  if (/PAPER_QA_FAIL/.test(logBuffer)) throw new Error('Real protection plugin or island-role runtime test failed');
  await waitForLog(/PAPER_QA_SUPERIORSKYBLOCK_ISLAND_ROLES_PASS/, 5000);
  log('PASS: real protection distributions initialized their SourceMinions adapters; SuperiorSkyblock2 2026.4 also passed an actual island owner/member/visitor permission matrix.');
  client.quit();
  for (const extra of auxiliaryBots) {
    try { extra.quit(); } catch {}
  }
  auxiliaryBots = [];
  bot = null;
  await stopServer();
}

try {
  log('Starting isolated Paper 1.21.8 runtime validation for SourceMinions.');
  await runFirstBoot();
  await runRestartBoot();
  log('PAPER_RUNTIME_RESULT=PASS');
} catch (error) {
  log(`PAPER_RUNTIME_RESULT=FAIL: ${error.stack || error}`);
  if (bot) {
    try { bot.quit(); } catch {}
  }
  for (const extra of auxiliaryBots) {
    try { extra.quit(); } catch {}
  }
  auxiliaryBots = [];
  try { await stopServer(); } catch (stopError) { log(String(stopError)); }
  process.exitCode = 1;
}
