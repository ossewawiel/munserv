import { apiGet, apiPost, timeAgo } from '../api.js';
import {
  requiredServices, buildChecklistViewModel, stageLabel, stageChipClass,
  checkoutMismatch, checkoutButtonLabel, stepButtonGate, isCheckedOut, rewriteLocalhost, remoteLinkRows,
  evidenceLines,
} from './eyeball.model.mjs';

const HELP_DISMISSED_KEY = 'console-eyeball-help-dismissed';

let root, ctx;
let candidates = [];
let selectedId = null;
let resultsData = null;
let fastState = null;
let remoteInfo = null;
let accounts = {};
let candidatesFetchedAt = 0;
let candidatesTimer = null;
let logService = null;
let logFilter = '';
let autoScroll = true;
let logTimer = null;
let sequence = { running: false, step: null, error: null };
let pendingParam = null;
let candidatesLoading = true;
let candidatesLoadError = null;
let retryTimer = null;
let preparedSummary = [];
let runningStep = null; // 'checkout' | 'prepare' | 'start' | null -- a single step button in flight
let mobileDevices = [];
let mobileLanIp = null;
let mobileApiPort = null;
let mobileEmulatorHost = null;
let mobileReachability = {};
let mobileLoadError = null;
let mobileTimer = null;
let submitting = false;
let submitConfirming = false;

// Human labels for what Prepare actually did, by service name -- the console's own services.yaml
// controls what "prepare" means for a given service (an npm/pnpm install, `flutter pub get`, a
// config file copy); this mirrors the MunServ project's own services.yaml so the stepper can say
// something more useful than "ready".
function prepareLabel(name) {
  if (name === 'mobile') return 'mobile pub get';
  if (name === 'backend') return 'backend config copied';
  return name + ' deps installed';
}

function selected() {
  return candidates.find((c) => c.id === selectedId) || null;
}

async function loadCandidates(force) {
  try {
    const data = await apiGet('/api/eyeball/candidates' + (force ? '?refresh=1' : ''));
    candidates = data.candidates;
    accounts = data.accounts || {};
    candidatesFetchedAt = Date.now();
    candidatesLoading = false;
    candidatesLoadError = null;
    clearTimeout(retryTimer);
    if (pendingParam && candidates.some((c) => c.id === pendingParam)) {
      selectCandidate(pendingParam, { silent: true });
      pendingParam = null;
    } else if (selectedId) {
      const found = candidates.find((c) => c.id === selectedId);
      resultsData = found ? found.results : resultsData;
    }
    renderAll();
  } catch (e) {
    candidatesLoadError = e.message;
    // The server may still be coming up (a deep link opened right after launch): keep the
    // loading state visible and retry on its own rather than leaving "Select a candidate" up
    // with no indication anything is wrong, or making the deep link wait a full minute for the
    // background poll.
    if (candidatesLoading) {
      clearTimeout(retryTimer);
      retryTimer = setTimeout(() => loadCandidates(force), 3000);
    } else {
      ctx.toast('Could not load candidates: ' + e.message, 'error');
    }
    renderAll();
  }
}

function selectCandidate(id, opts) {
  selectedId = id;
  const c = selected();
  resultsData = c ? c.results : null;
  preparedSummary = [];
  submitConfirming = false;
  if (!(opts && opts.silent)) {
    history.replaceState(null, '', '#/eyeball/' + id);
  }
  renderAll();
}

async function saveResults() {
  if (!selectedId || !resultsData) return;
  try {
    await apiPost('/api/eyeball/save', { candidate: selectedId, data: resultsData });
  } catch (e) {
    ctx.toast('Could not save: ' + e.message, 'error');
  }
}

function ensureResultsData() {
  if (!resultsData) resultsData = { candidate: selectedId, checks: {}, observations: [] };
  return resultsData;
}

function setCheckResult(checkId, result) {
  const data = ensureResultsData();
  data.checks[checkId] = data.checks[checkId] || { result: null, note: '', issue_url: null };
  data.checks[checkId].result = data.checks[checkId].result === result ? null : result;
  saveResults();
  renderAll();
}

function setCheckNote(checkId, note) {
  const data = ensureResultsData();
  data.checks[checkId] = data.checks[checkId] || { result: null, note: '', issue_url: null };
  data.checks[checkId].note = note;
  saveResults();
}

function setCheckFileAsImprovement(checkId, value) {
  const data = ensureResultsData();
  data.checks[checkId] = data.checks[checkId] || { result: null, note: '', issue_url: null };
  data.checks[checkId].file_as_improvement = value;
  saveResults();
  renderAll();
}

function addObservation() {
  const data = ensureResultsData();
  data.observations.push({ kind: 'bug', text: '', issue_url: null });
  saveResults();
  renderAll();
}

// --- stepper sequence ------------------------------------------------------

function stepState(candidate) {
  const checkedOut = isCheckedOut(candidate, fastState && fastState.checkout);
  const needed = requiredServices(candidate);
  const rows = fastState ? fastState.services.filter((s) => needed.includes(s.name)) : [];
  const needsPrepare = rows.some((r) => r.needs_prepare);
  const allUp = rows.length > 0 && rows.every((r) => r.up || r.manual);
  const vm = buildChecklistViewModel(candidate, resultsData);
  const tested = vm.total > 0 && vm.done === vm.total;
  return { checkedOut, prepared: !needsPrepare, needsPrepare, allUp, tested, submitted: vm.submitted, needed, rows, done: vm.done, total: vm.total };
}

async function refreshFastState() {
  fastState = await apiGet('/api/state');
  return fastState;
}

async function waitForJob(jobId) {
  for (;;) {
    const state = await refreshFastState();
    renderAll();
    const job = state.jobs.find((j) => j.id === jobId);
    if (!job || job.status !== 'running') return job;
    await new Promise((resolve) => setTimeout(resolve, 1500));
  }
}

function scrollFirstCheckIntoView() {
  const first = document.getElementById('first-check');
  if (first) first.scrollIntoView({ behavior: 'smooth', block: 'start' });
}

// The single-step primitives, shared by "Run all steps" and each step's own button. Each posts
// the candidate's branch to prepare/start so the server checks out (or switches) on its own if
// the checkout is missing or on another branch -- pressing "Start" (or "Prepare") on its own,
// without ever pressing "Check out" first, still works.

async function doCheckout(candidate) {
  await apiPost('/api/checkout', { branch: candidate.branch });
  await refreshFastState();
}

async function doPrepareAll(candidate) {
  const state = await refreshFastState();
  const needed = requiredServices(candidate);
  for (const name of needed) {
    const svc = (state.services || []).find((s) => s.name === name);
    if (svc && svc.needs_prepare) {
      const { job } = await apiPost('/api/prepare', { name, branch: candidate.branch });
      const finished = await waitForJob(job.id);
      if (finished && finished.status === 'failed') {
        throw new Error(name + ' prepare failed: ' + finished.message);
      }
      preparedSummary.push(prepareLabel(name));
      renderAll();
    }
  }
}

async function doStart(candidate) {
  const needed = requiredServices(candidate);
  await apiPost('/api/service/start-required', { names: needed, branch: candidate.branch });
  await refreshFastState();
}

async function runStepperSequence(candidate) {
  if (sequence.running || runningStep) return;
  sequence = { running: true, step: 'checkout', error: null };
  preparedSummary = [];
  renderAll();
  try {
    const s0 = stepState(candidate);
    if (!s0.checkedOut) {
      await doCheckout(candidate);
    }
    sequence.step = 'prepare';
    renderAll();
    await doPrepareAll(candidate);
    sequence.step = 'start';
    renderAll();
    await doStart(candidate);
    sequence = { running: false, step: null, error: null };
    renderAll();
    scrollFirstCheckIntoView();
    ctx.toast('Started. Watch the services panel for green.', 'success');
    return;
  } catch (e) {
    sequence = { running: false, step: sequence.step, error: e.message };
    ctx.toast('Could not run the sequence: ' + e.message, 'error');
  } finally {
    renderAll();
  }
}

async function runSingleStep(candidate, key, fn) {
  if (sequence.running || runningStep) return;
  runningStep = key;
  renderAll();
  try {
    await fn(candidate);
    ctx.toast(STEP_DEFS.find((d) => d.key === key).title + ' done.', 'success');
  } catch (e) {
    ctx.toast('Could not ' + key + ': ' + e.message, 'error');
  } finally {
    runningStep = null;
    renderAll();
  }
}

const STEP_DEFS = [
  { key: 'checkout', num: 1, title: 'Check out' },
  { key: 'prepare', num: 2, title: 'Prepare' },
  { key: 'start', num: 3, title: 'Start' },
  { key: 'test', num: 4, title: 'Test' },
  { key: 'submit', num: 5, title: 'Submit' },
];

function stepStatusText(key, s) {
  if (sequence.running && sequence.step === key) return 'running...';
  if (sequence.error && sequence.step === key) return 'failed: ' + sequence.error;
  if (key === 'checkout') return s.checkedOut ? (fastState.checkout.branch || 'checked out') : 'not checked out';
  if (key === 'prepare') {
    if (preparedSummary.length) return preparedSummary.join(' · ');
    return s.needsPrepare ? 'needed' : 'ready';
  }
  if (key === 'start') return s.needed.length ? s.rows.filter((r) => r.up || r.manual).length + '/' + s.needed.length + ' up' : 'no services';
  if (key === 'test') return s.total ? s.done + '/' + s.total + ' ticked' : 'no checks';
  if (key === 'submit') return s.submitted ? 'submitted' : 'not yet';
  return '';
}

function stepDone(key, s) {
  if (key === 'checkout') return s.checkedOut;
  if (key === 'prepare') return s.prepared;
  if (key === 'start') return s.allUp;
  if (key === 'test') return s.tested;
  if (key === 'submit') return s.submitted;
  return false;
}

function stepActionButton(def, s, candidate) {
  const { el } = ctx;
  const key = def.key;
  if (key === 'test') {
    return el('a', {
      href: '#', class: 'step-h-link',
      onclick: (e) => { e.preventDefault(); scrollFirstCheckIntoView(); },
    }, 'Go to checklist');
  }
  if (key === 'submit') return null;

  const busy = (sequence.running && sequence.step === key) || runningStep === key;
  const anyRunning = sequence.running || !!runningStep;
  const mismatch = key === 'checkout' ? checkoutMismatch(candidate, fastState && fastState.checkout) : null;
  const gate = stepButtonGate(key, s);
  const disabled = anyRunning || gate.disabled;
  const title = anyRunning && !busy ? 'Another step is running.' : gate.reason || '';
  const label = key === 'checkout' ? checkoutButtonLabel(mismatch) : def.title;
  const onclick = key === 'checkout' ? () => runSingleStep(candidate, 'checkout', doCheckout)
    : key === 'prepare' ? () => runSingleStep(candidate, 'prepare', doPrepareAll)
      : () => runSingleStep(candidate, 'start', doStart);
  return el('button', { class: 'step-h-action', disabled, title, onclick }, busy ? 'Running...' : label);
}

function stepperRow(candidate) {
  const { el } = ctx;
  const s = stepState(candidate);
  const mismatch = checkoutMismatch(candidate, fastState && fastState.checkout);
  const items = STEP_DEFS.map((def) => {
    const done = stepDone(def.key, s);
    const failed = sequence.error && sequence.step === def.key;
    return el('div', { class: 'step-h-item' + (done ? ' done' : '') + (failed ? ' failed' : '') },
      el('div', { class: 'step-h-icon' }, done ? '✓' : String(def.num)),
      el('div', { class: 'step-h-body' },
        el('div', { class: 'step-h-title' }, def.title),
        el('div', { class: 'step-h-status' }, stepStatusText(def.key, s)),
        def.key === 'checkout' && mismatch ? el('div', { class: 'step-h-warn' }, 'checkout is on ' + mismatch) : null,
        stepActionButton(def, s, candidate)));
  });
  return el('div', { class: 'stepper-h' },
    el('div', { class: 'step-h-primary' },
      el('button', {
        class: 'primary', disabled: sequence.running || !!runningStep,
        onclick: () => runStepperSequence(candidate),
      }, sequence.running ? 'Running...' : 'Run all steps'),
      el('div', { class: 'step-h-primary-subtitle' }, 'check out → prepare → start')),
    ...items);
}

// --- right column: services + log panel -------------------------------

function serviceRow(row) {
  const { el } = ctx;
  const dotClass = row.manual ? 'manual' : row.up ? 'up' : 'down';
  const isLogTarget = logService === row.name;
  return el('div', { class: 'service-row' + (isLogTarget ? ' selected' : ''), onclick: () => { logService = row.name; renderAll(); startLogPolling(); } },
    el('span', { class: 'dot ' + dotClass }),
    el('span', { class: 'name' }, row.name),
    row.exit_code != null && !row.up
      ? el('span', { class: 'remedy' }, 'exited ' + row.exit_code + (row.last_log_line ? ' · ' + row.last_log_line : '') + ' · ' + row.remedy)
      : null,
    el('div', { style: 'display:flex;gap:4px', onclick: (e) => e.stopPropagation() },
      row.needs_prepare ? el('button', { onclick: () => apiPost('/api/prepare', { name: row.name }).catch((e) => ctx.toast(e.message, 'error')) }, 'Prepare') : null,
      !row.manual ? el('button', { onclick: () => apiPost('/api/service/start', { name: row.name }).catch((e) => ctx.toast(e.message, 'error')) }, 'Start') : null,
      !row.manual ? el('button', { onclick: () => apiPost('/api/service/stop', { name: row.name }).catch((e) => ctx.toast(e.message, 'error')) }, 'Stop') : null));
}

async function pollLog() {
  if (!logService) return;
  try {
    const data = await apiGet('/api/log?name=' + encodeURIComponent(logService) + '&kind=start');
    const pre = document.getElementById('log-pre');
    if (!pre) return;
    const lines = data.log.split('\n');
    const filtered = logFilter ? lines.filter((l) => l.toLowerCase().includes(logFilter.toLowerCase())) : lines;
    pre.textContent = filtered.join('\n');
    if (autoScroll) pre.scrollTop = pre.scrollHeight;
  } catch (e) { /* transient */ }
}

function startLogPolling() {
  clearInterval(logTimer);
  if (logService) {
    pollLog();
    logTimer = setInterval(pollLog, 2000);
  }
}

function logPanel() {
  const { el, emptyState } = ctx;
  if (!logService) return emptyState('No service selected', 'Click a service on the left to tail its log.');
  return el('div', {},
    el('div', { style: 'display:flex;gap:6px;margin-bottom:6px' },
      el('input', { placeholder: 'Filter...', value: logFilter, oninput: (e) => { logFilter = e.target.value; pollLog(); } }),
      el('label', { style: 'font-size:12px;display:flex;align-items:center;gap:4px;white-space:nowrap' },
        el('input', { type: 'checkbox', checked: autoScroll, onchange: (e) => { autoScroll = e.target.checked; } }),
        'Auto-scroll')),
    el('div', { class: 'log-drawer' }, el('pre', { id: 'log-pre' }, '')));
}

// --- right column: phone panel -----------------------------------------

async function loadMobileState() {
  try {
    const data = await apiGet('/api/mobile/devices');
    mobileDevices = data.devices || [];
    mobileLanIp = data.lan_ip;
    mobileApiPort = data.api_port;
    mobileEmulatorHost = data.emulator_host;
    mobileReachability = data.reachability || {};
    mobileLoadError = null;
  } catch (e) {
    mobileLoadError = e.message;
  }
  renderAll();
}

async function installToDevice(deviceId) {
  try {
    await apiPost('/api/mobile/install', { device_id: deviceId });
    await refreshFastState();
  } catch (e) {
    ctx.toast('Could not install: ' + e.message, 'error');
  }
}

async function runOnDevice(deviceId) {
  try {
    await apiPost('/api/mobile/run', { device_id: deviceId });
    await refreshFastState();
    logService = 'mobile';
    startLogPolling();
    ctx.toast('flutter run starting - watch the log below.', 'success');
  } catch (e) {
    ctx.toast('Could not run: ' + e.message, 'error');
  }
}

async function stopMobileRun() {
  try {
    await apiPost('/api/service/stop', { name: 'mobile' });
    await refreshFastState();
  } catch (e) {
    ctx.toast('Could not stop: ' + e.message, 'error');
  }
}

function currentMobileInstallJob() {
  const jobs = (fastState && fastState.jobs) || [];
  return jobs.filter((j) => j.service === 'mobile' && j.kind === 'install')
    .sort((a, b) => b.started_at - a.started_at)[0] || null;
}

function mobileRunRow() {
  const rows = (fastState && fastState.services) || [];
  return rows.find((r) => r.name === 'mobile') || null;
}

function reachabilityLine(label, status) {
  const { el } = ctx;
  if (!status || status.reachable === null || status.reachable === undefined) return null;
  if (status.reachable) {
    return el('div', { style: 'font-size:12px;color:var(--good);margin-top:2px' }, label + ' reachable from phone');
  }
  return el('div', { style: 'font-size:12px;color:var(--bad);margin-top:2px' },
    label + ' not reachable from phone.',
    status.remedy ? el('div', {}, el('code', {}, status.remedy)) : null);
}

function phoneDeviceRow(d, disabled, disabledReason) {
  const { el } = ctx;
  const unauthorized = d.state !== 'device';
  const rowDisabled = disabled || unauthorized;
  const title = unauthorized ? 'Accept the debugging prompt on the phone first.' : disabledReason;
  const label = (d.model ? d.model.replace(/_/g, ' ') : d.id) + ' · ' + d.state;
  const reach = mobileReachability[d.id];
  return el('div', { style: 'padding:6px 0' },
    el('div', { class: 'service-row' },
      el('span', { class: 'dot ' + (unauthorized ? 'down' : 'up') }),
      el('span', { class: 'name' }, label),
      el('div', { style: 'display:flex;gap:4px' },
        el('button', { disabled: rowDisabled, title, onclick: () => installToDevice(d.id) }, 'Install latest'),
        el('button', { disabled: rowDisabled, title, onclick: () => runOnDevice(d.id) }, 'Run'))),
    reach ? el('div', { style: 'padding-left:17px' },
      reachabilityLine('Backend', reach.backend), reachabilityLine('Web', reach.web)) : null);
}

function noDeviceHelp() {
  const { el, emptyState } = ctx;
  return el('div', { style: 'margin-top:8px' },
    emptyState('No device connected'),
    el('ol', { class: 'steps', style: 'margin-top:6px' },
      el('li', {}, 'On the phone: Settings -> About phone -> tap "Build number" seven times to enable Developer options.'),
      el('li', {}, 'Settings -> Developer options -> turn on USB debugging (or Wireless debugging).'),
      el('li', {}, 'Plug in the phone by USB, or pair it under Wireless debugging -> Pair device with a code.'),
      el('li', {}, 'Accept the "Allow USB debugging" prompt that appears on the phone.'),
      el('li', {}, 'Run '), el('code', {}, 'adb devices'), ' in a terminal to confirm it shows up, then Refresh here.'),
    el('div', { style: 'margin-top:8px;font-size:12px;color:var(--muted)' },
      'No phone handy? The emulator already reaches the backend on ',
      el('code', {}, (mobileEmulatorHost || '10.0.2.2') + ':' + (mobileApiPort || 8080)),
      ' -- see the manual mobile row in Services above.'));
}

function phonePanel() {
  const { el } = ctx;
  if (!fastState) return null;
  const installJob = currentMobileInstallJob();
  const installRunning = installJob && installJob.status === 'running';
  const runRow = mobileRunRow();
  const runRunning = !!(runRow && runRow.running);
  const busy = installRunning || runRunning;
  const busyReason = installRunning ? 'An install is already running.'
    : runRunning ? 'flutter run is already running on this phone.' : '';
  const addr = mobileLanIp ? 'http://' + mobileLanIp + ':' + (mobileApiPort || 8080) : null;
  return el('div', { id: 'phone-panel' },
    el('div', { style: 'font-size:12px;color:var(--muted)' },
      'Your phone will call: ', addr ? el('code', {}, addr) : el('span', {}, 'could not detect a LAN address on this machine')),
    el('div', { style: 'font-size:11px;color:var(--muted);margin-top:2px;margin-bottom:8px' },
      'The phone must be on the same network as this machine, and the backend service above must be running.'),
    mobileLoadError ? el('div', { class: 'step-h-warn' }, 'Could not list devices: ' + mobileLoadError) : null,
    mobileDevices.length
      ? mobileDevices.map((d) => phoneDeviceRow(d, busy, busyReason))
      : noDeviceHelp(),
    installJob ? el('div', { style: 'margin-top:8px;font-size:12px;color:var(--muted)' },
      'Install: ' + (installJob.status === 'running' ? 'running...' : installJob.status + ' - ' + installJob.message)) : null,
    runRunning ? el('div', { style: 'margin-top:8px;font-size:12px;color:var(--muted);display:flex;gap:6px;align-items:center' },
      el('span', {}, 'flutter run is active - see its log below.'),
      el('button', { onclick: stopMobileRun }, 'Stop')) : null);
}

function rightColumn() {
  const { el, emptyState } = ctx;
  if (!fastState) return el('div', { class: 'card' }, emptyState('Loading services...'));
  return el('div', { class: 'eyeball-right' },
    el('div', { class: 'card' },
      el('h3', {}, 'Services'),
      fastState.services.length ? fastState.services.map(serviceRow) : emptyState('No services configured'),
      el('div', { style: 'margin-top:10px;font-size:12px;color:var(--muted)' }, 'Checkout: ',
        el('code', {}, (fastState.checkout.branch || 'none') + (fastState.checkout.sha ? ' @ ' + fastState.checkout.sha : ''))),
      fastState.checkout.notice ? el('div', { style: 'margin-top:6px;font-size:12px;color:var(--muted)' }, fastState.checkout.notice) : null,
      fastState.checkout.local_files_copied && fastState.checkout.local_files_copied.length
        ? el('div', { style: 'margin-top:6px;font-size:12px;color:var(--muted)' },
            'Copied ' + fastState.checkout.local_files_copied.join(', ') + ' from the main checkout.')
        : null,
      el('div', { style: 'margin-top:6px' }, 'Latest OTP: ', el('code', {}, fastState.otp || '-'))),
    remotePanel(),
    el('div', { class: 'card' },
      el('div', { style: 'display:flex;justify-content:space-between;align-items:center' },
        el('h3', {}, 'Phone'),
        el('button', { onclick: loadMobileState }, 'Refresh')),
      phonePanel()),
    el('div', { class: 'card' }, el('h3', {}, 'Log' + (logService ? ': ' + logService : '')), logPanel()));
}

// --- checklist -----------------------------------------------------------

// Clipboard API only exists in secure contexts; the console served over http on a LAN address is
// not one, so fall back to a selected textarea and execCommand.
async function copyText(text) {
  if (navigator.clipboard && window.isSecureContext) {
    await navigator.clipboard.writeText(text);
    return;
  }
  const area = document.createElement('textarea');
  area.value = text;
  document.body.append(area);
  area.select();
  document.execCommand('copy');
  area.remove();
}

function copyButton(text) {
  return ctx.el('button', {
    onclick: () => copyText(text).then(() => ctx.toast('Copied', 'success'), () => ctx.toast('Copy failed', 'error')),
  }, 'Copy');
}

function remotePanel() {
  const { el } = ctx;
  const rows = remoteLinkRows(remoteInfo);
  if (!rows.length) return null;
  const fw = remoteInfo.firewall;
  return el('div', { class: 'card' },
    el('h3', {}, 'Remote access'),
    rows.map((row) => el('div', { class: 'service-row' },
      el('span', { class: 'name' }, row.label),
      el('div', { style: 'display:flex;gap:4px;align-items:center;min-width:0' },
        el('a', { href: row.url, target: '_blank', rel: 'noopener', style: 'overflow:hidden;text-overflow:ellipsis;white-space:nowrap' },
          row.url.replace(/\?token=.*/, '?token=...')),
        copyButton(row.url)))),
    el('div', { style: 'margin-top:10px;font-size:12px;color:var(--muted)' },
      'One-time firewall rule, run on ' + remoteInfo.hostname + ' (needs sudo)' + (fw.active ? ' - ' + fw.active : '') + ':'),
    el('div', { style: 'display:flex;gap:4px;align-items:center;margin-top:4px' },
      el('code', { style: 'overflow-wrap:anywhere' }, fw.command), copyButton(fw.command)),
    el('div', { style: 'margin-top:6px;font-size:12px;color:var(--muted)' },
      'This machine cannot test the rule against itself: open the Web link from another machine on the network to confirm.'));
}

function evidenceBlock(check) {
  const { el } = ctx;
  if (!check.auto) return null;
  if (!check.evidence) return el('div', { class: 'chip' }, 'auto check: not run yet');
  const shot = check.evidence.screenshot;
  return el('div', { style: 'margin:8px 0' },
    el('span', { class: 'chip' }, 'auto check'),
    el('pre', { style: 'white-space:pre-wrap;font-size:12px;margin:6px 0' }, evidenceLines(check.evidence).join('\n')),
    (check.evidence.requests || []).map((r) => el('details', {},
      el('summary', {}, r.method + ' ' + r.path + ' response'),
      el('pre', { style: 'white-space:pre-wrap;font-size:12px' }, r.response))),
    shot ? el('a', { href: '/api/eyeball/evidence?file=' + encodeURIComponent(shot), target: '_blank', rel: 'noopener' },
      el('img', { src: '/api/eyeball/evidence?file=' + encodeURIComponent(shot), style: 'max-width:100%;border:1px solid var(--border)' })) : null);
}

async function runAutoChecks() {
  try {
    const data = await apiPost('/api/eyeball/auto', { candidate: selectedId });
    resultsData = data.data;
    ctx.toast('Auto checks done', 'success');
  } catch (e) {
    ctx.toast('Auto checks failed: ' + e.message, 'error');
  }
  renderAll();
}

function checkCard(check, index) {
  const { el } = ctx;
  const publicHost = remoteInfo && remoteInfo.enabled ? remoteInfo.host : null;
  const account = check.as ? accounts[check.as] : null;
  return el('div', { class: 'card', id: index === 0 ? 'first-check' : null },
    el('div', { style: 'display:flex;justify-content:space-between' }, el('h3', {}, check.title), el('span', {}, check.id)),
    (check.services || []).includes('mobile') ? el('a', {
      href: '#phone-panel', style: 'font-size:11px', class: 'step-h-link',
      onclick: (e) => { e.preventDefault(); document.getElementById('phone-panel')?.scrollIntoView({ behavior: 'smooth', block: 'start' }); },
    }, '📱 Phone') : null,
    account ? el('div', { style: 'font-size:12px;color:var(--muted);display:flex;gap:6px;align-items:center' },
      'Account: ', el('code', {}, account.email || account.phone || check.as),
      account.password ? ' / ' + account.password : (account.pin ? ' / PIN ' + account.pin : ''),
      el('button', {
        onclick: () => copyText(account.email || account.phone || '').then(() => ctx.toast('Copied', 'success'), () => ctx.toast('Copy failed', 'error')),
      }, 'Copy')) : null,
    check.url ? el('div', {}, el('a', { href: rewriteLocalhost(check.url, publicHost), target: '_blank', rel: 'noopener' }, el('button', {}, 'Open URL'))) : null,
    el('ol', { class: 'steps' }, check.steps.map((s) => el('li', {}, rewriteLocalhost(s, publicHost)))),
    el('div', {}, el('strong', {}, 'Expected: '), check.expect),
    evidenceBlock(check),
    el('div', { class: 'toggle-group', style: 'margin:8px 0' },
      el('button', { class: 'pass' + (check.result === 'pass' ? ' active' : ''), onclick: () => setCheckResult(check.id, 'pass') }, 'Pass'),
      el('button', { class: 'fail' + (check.result === 'fail' ? ' active' : ''), onclick: () => setCheckResult(check.id, 'fail') }, 'Fail')),
    el('textarea', { class: 'note', placeholder: 'Note (optional)', value: check.note || '', 'data-focus-key': 'note:' + check.id, oninput: (e) => setCheckNote(check.id, e.target.value) }),
    check.result === 'pass' && (check.note || '').trim()
      ? el('label', { style: 'display:flex;align-items:center;gap:6px;font-size:12px;margin:6px 0' },
          el('input', {
            type: 'checkbox', checked: !!check.file_as_improvement, 'data-focus-key': 'improve:' + check.id,
            onchange: (e) => setCheckFileAsImprovement(check.id, e.target.checked),
          }),
          'File as improvement')
      : null,
    check.issue_url ? el('div', {}, el('a', { href: check.issue_url, target: '_blank', rel: 'noopener' }, 'Filed issue'),
      check.file_as_improvement ? el('span', { class: 'chip', style: 'margin-left:6px' }, 'improvement') : null) : null);
}

function observationsCard() {
  const { el } = ctx;
  const data = ensureResultsData();
  return el('div', { class: 'card' },
    el('h3', {}, 'Observations'),
    data.observations.map((obs, idx) => el('div', { style: 'display:flex;gap:8px;margin-bottom:8px' },
      el('select', { onchange: (e) => { obs.kind = e.target.value; saveResults(); } },
        el('option', { value: 'bug', selected: obs.kind === 'bug' }, 'Bug'),
        el('option', { value: 'improvement', selected: obs.kind === 'improvement' }, 'Improvement')),
      el('textarea', { style: 'flex:1', value: obs.text, placeholder: 'What did you notice?', 'data-focus-key': 'obs:' + idx,
        oninput: (e) => { obs.text = e.target.value; saveResults(); } }),
      obs.issue_url ? el('a', { href: obs.issue_url, target: '_blank', rel: 'noopener' }, 'issue') : null)),
    el('button', { onclick: addObservation }, 'Add observation'));
}

// --- submit modal ----------------------------------------------------------
//
// A tester who clicks Submit and sees nothing happen clicks it again -- this is exactly how a PR
// eyeball ended up filing a duplicate issue. The result of a submit (success or failure) is
// always shown in a modal dialog, not a toast: a toast can be missed or dismissed before it is
// read, a modal cannot.

function closeSubmitModal() {
  document.getElementById('eyeball-modal-backdrop')?.remove();
}

function showSubmitModal(contentEl) {
  const { el } = ctx;
  closeSubmitModal();
  const backdrop = el('div', {
    class: 'modal-backdrop', id: 'eyeball-modal-backdrop',
    onclick: (e) => { if (e.target.id === 'eyeball-modal-backdrop') closeSubmitModal(); },
  });
  backdrop.append(el('div', { class: 'modal', role: 'dialog', 'aria-modal': 'true' }, contentEl));
  document.body.append(backdrop);
}

function issueLine(labelText, issueUrl, reused, improvement) {
  const { el } = ctx;
  return el('li', {}, labelText + ': ', el('a', { href: issueUrl, target: '_blank', rel: 'noopener' }, issueUrl),
    reused ? el('span', { class: 'chip', style: 'margin-left:6px' }, 'reused') : null,
    improvement ? el('span', { class: 'chip', style: 'margin-left:6px' }, 'improvement') : null);
}

function submitSuccessModal(candidate, data, closes) {
  const { el } = ctx;
  const sub = data.last_submission || {};
  const checkItems = (candidate.checks || [])
    .map((c) => ({ c, r: data.checks[c.id] }))
    .filter(({ r }) => r && r.issue_url)
    .map(({ c, r }) => issueLine(c.id, r.issue_url, r.issue_reused, r.file_as_improvement));
  const obsItems = (data.observations || [])
    .filter((o) => o.issue_url)
    .map((o, i) => issueLine('Observation ' + (i + 1), o.issue_url, o.issue_reused));
  showSubmitModal(el('div', {},
    el('h3', {}, 'Submitted'),
    el('div', {}, sub.passed + '/' + sub.total + ' passed'),
    sub.label ? el('div', { style: 'margin-top:6px' }, 'Label: ', el('span', { class: 'chip' }, sub.label)) : null,
    sub.comment_url
      ? el('div', { style: 'margin-top:6px' }, 'PR comment: ',
          el('a', { href: sub.comment_url, target: '_blank', rel: 'noopener' }, sub.comment_url))
      : null,
    (checkItems.length || obsItems.length)
      ? el('div', { style: 'margin-top:10px' }, el('strong', {}, 'Issues:'),
          el('ul', { style: 'margin:4px 0 0;padding-left:18px' }, ...checkItems, ...obsItems))
      : null,
    closes ? el('div', { style: 'margin-top:10px' }, 'The check is done. Its services stop in about two minutes.') : null,
    el('div', { style: 'margin-top:14px' },
      el('button', { class: 'primary', onclick: closeSubmitModal }, 'Done'))));
}

function submitErrorModal(message) {
  const { el } = ctx;
  showSubmitModal(el('div', {},
    el('h3', {}, 'Submit failed'),
    el('div', { class: 'step-h-warn', style: 'white-space:pre-wrap' }, message),
    el('div', { style: 'margin-top:14px;display:flex;gap:8px' },
      el('button', { class: 'primary', onclick: () => { closeSubmitModal(); doSubmit(); } }, 'Retry'),
      el('button', { onclick: closeSubmitModal }, 'Close'))));
}

async function doSubmit() {
  if (!selectedId || submitting) return;
  const candidate = selected();
  submitting = true;
  submitConfirming = false;
  renderAll();
  try {
    const data = await apiPost('/api/eyeball/submit', { candidate: selectedId });
    resultsData = data.data;
    submitting = false;
    renderAll();
    submitSuccessModal(candidate, data.data, data.closes);
  } catch (e) {
    submitting = false;
    renderAll();
    submitErrorModal(e.message);
  }
}

function handleSubmitClick() {
  if (submitting) return;
  const vm = buildChecklistViewModel(selected(), resultsData);
  if (vm.submitted && !submitConfirming) {
    submitConfirming = true;
    renderAll();
    return;
  }
  doSubmit();
}

function submitControls(vm) {
  const { el } = ctx;
  if (submitConfirming) {
    return el('div', { style: 'display:flex;gap:8px;align-items:center' },
      el('span', { style: 'font-size:12px;color:var(--muted)' }, 'Submit again? This posts a new PR comment.'),
      el('button', { class: 'primary', onclick: handleSubmitClick }, 'Confirm submit again'),
      el('button', { onclick: () => { submitConfirming = false; renderAll(); } }, 'Cancel'));
  }
  const label = submitting ? 'Submitting...' : vm.submitted ? 'Submit again' : 'Submit';
  return el('div', {},
    el('button', { class: 'primary', disabled: submitting, onclick: handleSubmitClick }, label),
    vm.submitted && resultsData && resultsData.submitted_at
      ? el('div', { style: 'font-size:12px;color:var(--muted);margin-top:4px' },
          'submitted ' + timeAgo(Date.parse(resultsData.submitted_at) / 1000) + ' · ' +
          vm.checks.filter((c) => c.result === 'pass').length + '/' + vm.total + ' passed')
      : null);
}

function checklistSection(candidate) {
  const { el, emptyState } = ctx;
  const vm = buildChecklistViewModel(candidate, resultsData);
  const s = stepState(candidate);
  const gated = !(s.checkedOut && s.allUp);
  return el('div', {},
    gated ? el('div', { class: 'empty-state', style: 'margin-bottom:12px' },
      'Check out and start services first (see the stepper above) - the checklist below still works, it just is not backed by a running environment yet.') : null,
    vm.checks.some((c) => c.auto)
      ? el('div', { style: 'margin-bottom:12px' }, el('button', { onclick: runAutoChecks }, 'Run auto checks')) : null,
    vm.checks.length
      ? vm.checks.map((c, i) => checkCard(c, i))
      : emptyState('No checks in this candidate', candidate.parse_error || 'Its handoff has no Eyeball block.'),
    observationsCard(),
    submitControls(vm));
}

// --- candidate list (left column) ------------------------------------------

function candidateRow(c) {
  const { el } = ctx;
  const vm = buildChecklistViewModel(c, c.results);
  const stage = c.stage;
  const passed = vm.checks.filter((chk) => chk.result === 'pass').length;
  return el('div', {
    class: 'candidate-row' + (c.id === selectedId ? ' selected' : ''),
    onclick: () => selectCandidate(c.id),
  },
    el('div', { class: 'cr-top' },
      c.number ? el('span', { class: 'cr-number' }, '#' + c.number) : null,
      el('span', { class: 'chip' }, c.story),
      stage ? el('span', { class: 'chip ' + stageChipClass(stage) }, stageLabel(stage)) : null),
    el('div', { class: 'cr-title' }, c.title),
    el('div', { class: 'cr-progress' },
      el('div', { class: 'progress' }, el('div', { style: 'width:' + (vm.total ? Math.round(100 * vm.done / vm.total) : 0) + '%' })),
      el('span', {}, vm.done + ' of ' + vm.total)),
    vm.submitted && c.results && c.results.submitted_at
      ? el('div', { style: 'font-size:11px;color:var(--muted);margin-top:2px' },
          'submitted ' + timeAgo(Date.parse(c.results.submitted_at) / 1000) + ' · ' + passed + '/' + vm.total + ' passed')
      : null);
}

// --- first-visit helper text -------------------------------------------------

function helpBanner() {
  const { el } = ctx;
  if (localStorage.getItem(HELP_DISMISSED_KEY) === '1') return null;
  const path = (fastState && fastState.checkout && fastState.checkout.path) || 'a separate checkout';
  return el('div', { class: 'eyeball-help' },
    el('span', {}, 'Tests run against a separate copy of the repository at ', el('code', {}, path),
      '; your main checkout is never touched. Run all steps, or use the step buttons one at a time.'),
    el('button', {
      onclick: () => { localStorage.setItem(HELP_DISMISSED_KEY, '1'); renderAll(); },
    }, 'Got it'));
}

// --- top-level render -------------------------------------------------

// Re-rendering replaces every node, so remember which field had the cursor and put it back;
// otherwise the 3s state poll kicks the tester out of the note they are typing.
function captureFocus() {
  const active = document.activeElement;
  if (!active || !root.contains(active) || !active.dataset.focusKey) return null;
  return { key: active.dataset.focusKey, start: active.selectionStart, end: active.selectionEnd };
}

function restoreFocus(saved) {
  if (!saved) return;
  const target = root.querySelector(`[data-focus-key="${CSS.escape(saved.key)}"]`);
  if (!target) return;
  target.focus({ preventScroll: true });
  if (typeof saved.start === 'number' && typeof target.setSelectionRange === 'function') {
    try { target.setSelectionRange(saved.start, saved.end); } catch { /* not a text control */ }
  }
}

function renderAll() {
  const { el } = ctx;
  const focus = captureFocus();
  try {
    root.innerHTML = '';
    const staleText = candidatesLoading ? 'loading...' : 'candidates ' + timeAgo(candidatesFetchedAt / 1000);
    root.append(el('div', { class: 'section-title' }, el('h2', {}, 'Eyeball'),
      el('span', { class: 'stale' }, staleText),
      el('button', { onclick: () => loadCandidates(true) }, 'Refresh')));

    const left = el('div', { class: 'eyeball-left' },
      candidatesLoading && !candidates.length
        ? ctx.emptyState('Loading candidates...', candidatesLoadError ? 'Retrying: ' + candidatesLoadError : null)
        : candidates.map(candidateRow));
    const center = el('div', { class: 'eyeball-center' });
    const current = selected();
    if (current) {
      const banner = helpBanner();
      if (banner) center.append(banner);
      center.append(stepperRow(current));
      center.append(el('h3', {}, 'Checklist'));
      center.append(checklistSection(current));
    } else if (candidatesLoading) {
      center.append(ctx.emptyState('Loading candidates...', pendingParam ? 'Selecting ' + pendingParam + ' as soon as it arrives.' : null));
    } else {
      center.append(ctx.emptyState('Select a candidate', 'Pick a PR (or the smoke checklist) on the left.'));
    }

    root.append(el('div', { class: 'eyeball-layout' }, left, center, rightColumn()));
    restoreFocus(focus);
  } catch (e) {
    // A rendering bug must be visible and diagnosable, never a silently missing section.
    // eslint-disable-next-line no-console
    console.error('eyeball render failed', e);
    root.append(ctx.emptyState('Something went wrong rendering this section', String(e && e.message || e)));
  }
}

export const eyeballSection = {
  async mount(rootEl, context) {
    root = rootEl; ctx = context;
    pendingParam = context.param || null;
    candidatesLoading = true;
    candidatesLoadError = null;
    renderAll();
    try {
      fastState = await apiGet('/api/state');
    } catch (e) { /* covered by global banner */ }
    try {
      remoteInfo = await apiGet('/api/remote');
    } catch (e) { /* covered by global banner */ }
    await loadCandidates(false);
    candidatesTimer = setInterval(() => loadCandidates(false), 60000);
    await loadMobileState();
    mobileTimer = setInterval(loadMobileState, 10000);
  },
  unmount() {
    clearInterval(candidatesTimer);
    clearInterval(logTimer);
    clearInterval(mobileTimer);
    clearTimeout(retryTimer);
  },
  onFastState(data) {
    fastState = data;
    if (root) renderAll();
  },
};
