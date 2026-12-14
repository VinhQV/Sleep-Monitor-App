import {assert} from './domain.js';

const validId = value => typeof value === 'string' && /^[a-zA-Z0-9_-]{1,40}$/.test(value);
const integer = (v, min, max) => Number.isSafeInteger(v) && v >= min && v <= max;
const empty = () => ({version:0, clients:[], events:[]});

// Each installation owns only its schedules. A board receives no account or diary fields.
export function syncAlarms(store, owner, body, now = Date.now()) {
  const {client, revision, alarms} = body;
  assert(validId(client) && integer(revision,1,Number.MAX_SAFE_INTEGER),'Phiên bản lịch không hợp lệ');
  assert(Array.isArray(alarms) && alarms.length <= 16,'XIAO lưu tối đa 16 báo thức');
  const rows = alarms.map(({id,at,minute,days,offset}) => {
    assert(validId(id) && integer(at,1577836800000,4102444800000) && integer(minute,0,1439)
      && integer(days,0,127) && integer(offset,-720,840),'Lịch báo thức không hợp lệ');
    return {id,at,minute,days,offset};
  });
  const state = store.get('wakeSchedules') || empty();
  const old = state.clients.find(c => c.client === client);
  assert(!old || old.owner === owner,'Lịch thuộc tài khoản khác',403);
  assert(!old || revision >= old.revision,'Lịch cũ hơn bản đã lưu',409);
  if (!old || revision > old.revision) {
    const others = state.clients.filter(c => c !== old);
    const ids = [...others.flatMap(c => c.rows), ...rows].map(r => r.id);
    assert(ids.length <= 16 && new Set(ids).size === ids.length,'Trùng lịch hoặc vượt 16 báo thức IoT',409);
    state.clients = [...others, {owner,client,revision,rows}];
    state.events = state.events.filter(e => state.clients.some(c => c.rows.some(r => r.id === e.id && r.at === e.at)));
    state.version++;
    store.set('wakeSchedules',state);
  } else {
    assert(JSON.stringify(rows) === JSON.stringify(old.rows),'Lịch cần phiên bản mới',409);
  }
  const board = store.get('wakeReceipt');
  const online = !!board && now - board.time < 15000 && board.clock && store.get('status')?.enabled !== false;
  const synced = online && board.version === state.version;
  const own = id => rows.some(r => r.id === id);
  return {online,synced,active:synced ? board.active.filter(own) : [],
    events:state.events.filter(e => own(e.id))};
}

export function boardExchange(store, receipt, now = Date.now()) {
  const state = store.get('wakeSchedules') || empty();
  const alarms = state.clients.flatMap(c => c.rows);
  const {version, clock, active, events} = receipt;
  assert(Number.isSafeInteger(version) && typeof clock === 'boolean' &&
    Array.isArray(active) && active.length <= 16 && Array.isArray(events) && events.length <= 16,
    'Xác nhận báo thức không hợp lệ');
  const accepted = [];
  for (const e of events) {
    assert(validId(e.id) && Number.isSafeInteger(e.at) &&
      (e.until === 0 || integer(e.until,e.at+1,now+16*60000)),'Thao tác trên XIAO không hợp lệ');
    const row = alarms.find(a => a.id === e.id && a.at === e.at);
    const previous = state.events.find(old => old.id === e.id && old.at === e.at);
    if (row && !previous) state.events.push({id:e.id,at:e.at,until:e.until});
    if (row && previous && previous.until !== 0) previous.until = e.until;
    accepted.push(e.id);
  }
  if (events.length) store.set('wakeSchedules',state);
  store.set('wakeReceipt',{time:now,version,clock,active:active.filter(validId)});
  return {version:state.version,accepted,...(version === state.version ? {} : {alarms})};
}
