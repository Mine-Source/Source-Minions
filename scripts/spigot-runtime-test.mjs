import fs from 'node:fs';
import path from 'node:path';
import { spawn } from 'node:child_process';
import mineflayer from 'mineflayer';
import { Vec3 } from 'vec3';

const dir = path.join(process.cwd(), '.spigot-test');
fs.rmSync(dir, { recursive: true, force: true });
fs.mkdirSync(path.join(dir, 'plugins'), { recursive: true });

for (const [source, target] of [
  ['spigot-1.21.8.jar', path.join(dir, 'spigot.jar')],
  ['target/SourceMinions-1.1.0.jar', path.join(dir, 'plugins', 'SourceMinions-1.1.0.jar')],
  ['target/SourceMinionsSpigotQA.jar', path.join(dir, 'plugins', 'SourceMinionsSpigotQA.jar')]
]) {
  if (!fs.existsSync(source)) throw new Error(`Missing required Spigot runtime artifact: ${source}`);
  fs.copyFileSync(source, target);
}

fs.writeFileSync(path.join(dir, 'eula.txt'), 'eula=true\n');
fs.writeFileSync(path.join(dir, 'server.properties'), [
  'server-port=25566',
  'server-ip=127.0.0.1',
  'online-mode=false',
  'spawn-protection=0',
  'max-players=5',
  'view-distance=4',
  'simulation-distance=4',
  'generate-structures=false',
  'motd=SourceMinions isolated Spigot runtime test',
  'enable-command-block=false',
  'allow-flight=true'
].join('\n') + '\n');

const logPath = path.join(dir, 'server.log');
const testPath = path.join(dir, 'test.log');
let server;
let bot;
let logBuffer = '';

function log(line) {
  console.log(line);
  fs.appendFileSync(testPath, line + '\n');
}

function append(chunk) {
  const value = chunk.toString();
  logBuffer += value;
  fs.appendFileSync(logPath, value);
  process.stdout.write(value);
}

function consoleCommand(command) {
  if (!server || server.exitCode !== null || !server.stdin.writable) {
    throw new Error('Spigot console is not writable');
  }
  log(`[CONSOLE] ${command}`);
  server.stdin.write(command + '\n');
}

const wait = ms => new Promise(resolve => setTimeout(resolve, ms));

async function waitForLog(pattern, timeoutMs = 120000) {
  const start = Date.now();
  while (Date.now() - start < timeoutMs) {
    pattern.lastIndex = 0;
    if (pattern.test(logBuffer)) return;
    if (!server || server.exitCode !== null) throw new Error(`Spigot exited before log pattern: ${pattern}`);
    await wait(300);
  }
  throw new Error(`Timed out waiting for Spigot log pattern: ${pattern}`);
}

function connectBot() {
  return new Promise((resolve, reject) => {
    const client = mineflayer.createBot({
      host: '127.0.0.1',
      port: 25566,
      username: 'SourceMinionsQA',
      auth: 'offline',
      version: '1.21.8'
    });
    const messages = [];
    const timer = setTimeout(() => {
      client.quit();
      reject(new Error('Timed out waiting for Spigot test player'));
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

async function waitForMessage(messages, fromIndex, pattern, timeoutMs = 20000) {
  const start = Date.now();
  while (Date.now() - start < timeoutMs) {
    const match = messages.slice(fromIndex).find(message => pattern.test(message));
    if (match) return match;
    await wait(200);
  }
  throw new Error(`Timed out waiting for player message: ${pattern}`);
}

async function waitForInventory(client, predicate, timeoutMs = 30000) {
  const start = Date.now();
  while (Date.now() - start < timeoutMs) {
    const found = client.inventory.items().find(predicate);
    if (found) return found;
    await wait(250);
  }
  throw new Error('Timed out waiting for the signed minion item');
}

async function stopServer() {
  if (!server || server.exitCode !== null) return;
  const child = server;
  const exited = new Promise(resolve => {
    if (child.exitCode !== null) resolve(child.exitCode);
    else child.once('exit', resolve);
  });
  consoleCommand('stop');
  const code = await Promise.race([exited, wait(30000).then(() => null)]);
  if (code === null) {
    child.kill('SIGTERM');
    throw new Error('Spigot did not stop gracefully within 30 seconds');
  }
  if (code !== 0) throw new Error(`Spigot exited with code ${code}`);
}

try {
  log('Starting official Spigot 1.21.8 runtime smoke test.');
  server = spawn('java', ['-Xms512M', '-Xmx2G', '-jar', 'spigot.jar', '--nogui'], {
    cwd: dir,
    stdio: ['pipe', 'pipe', 'pipe']
  });
  server.stdout.on('data', append);
  server.stderr.on('data', append);
  server.on('exit', (code, signal) => log(`Spigot process exited code=${code} signal=${signal}`));

  await waitForLog(/Done \([\d.]+s\)!/);
  await waitForLog(/SourceMinions ready:/);
  await waitForLog(/SourceMinions Spigot QA helper enabled\./);

  consoleCommand('op SourceMinionsQA');
  await wait(1200);
  const { client, messages } = await connectBot();
  bot = client;

  client.chat('/gamemode creative');
  await wait(700);
  let messageIndex = messages.length;
  client.chat('/minions version');
  await waitForMessage(messages, messageIndex, /1\.1\.0/);
  messageIndex = messages.length;
  client.chat('/minions language en');
  await wait(700);
  client.chat('/minions give SourceMinionsQA minion cobblestone 1 1');
  const item = await waitForInventory(client, stack => stack.name === 'cobblestone');

  client.chat('/fill ~-3 ~-1 ~-3 ~3 ~-1 ~3 stone');
  await wait(500);
  client.chat('/fill ~-3 ~ ~-3 ~3 ~2 ~3 air');
  await wait(700);
  const ground = client.blockAt(client.entity.position.offset(0, -1, 0));
  if (!ground || ground.boundingBox !== 'block') throw new Error('Could not prepare minion placement floor');

  await client.equip(item, 'hand');
  try {
    await client.placeBlock(ground, new Vec3(0, 1, 0));
  } catch (error) {
    log(`Placement returned the expected cancelled-block response: ${error.message}`);
  }
  await waitForMessage(messages, messageIndex, /minion placed/i);
  await wait(500);

  consoleCommand('spigotqa visual');
  await waitForLog(/SPIGOT_QA_VISUAL_SIZE_PASS small=true|SPIGOT_QA_FAIL/);
  if (/SPIGOT_QA_FAIL/.test(logBuffer)) throw new Error('Spigot minion visual QA helper failed');

  log('SPIGOT_RUNTIME_RESULT=PASS');
  client.quit();
  bot = null;
  await stopServer();
} catch (error) {
  log(`SPIGOT_RUNTIME_RESULT=FAIL: ${error.stack || error}`);
  if (bot) {
    try { bot.quit(); } catch {}
  }
  try { await stopServer(); } catch (stopError) { log(String(stopError)); }
  process.exitCode = 1;
}
