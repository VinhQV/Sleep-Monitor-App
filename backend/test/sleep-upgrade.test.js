import test from 'node:test';
import assert from 'node:assert/strict';
import {startSystem} from '../src/system.js';
import {config} from '../src/config.js';
import {createAssistant,validateChat} from '../src/assistant.js';

async function fixture(t) {
  const system = await startSystem({...config, host:'127.0.0.1', port:0, mqttPort:0, database:':memory:'});
  t.after(() => system.close());
  return async (path, body, method='POST', status=200) => {
    const response = await fetch('http://127.0.0.1:'+system.httpPort+'/api/'+path, {
      method, headers:{'X-API-Key':config.apiKey, 'Content-Type':'application/json'},body:JSON.stringify(body)
    });
    const data = await response.json();
    assert.equal(response.status,status,JSON.stringify(data));
    return data;
  };
}

test('two alarms, offline fallback, persistent board ACK and snooze are idempotent', async t => {
  const api = await fixture(t);
  const now = Date.now();
  const alarm = {at:now,minute:420,days:31,offset:420};
  const plan = {client:'phone',revision:1,alarms:[{...alarm,id:'A'},{...alarm,id:'B'}]};
  const sensor = wake => api('device/environment',{temperature:21,humidity:51,lightAdc:1854,wake});
  const initial = await api('alarms',plan);
  assert.equal(initial.online,false);
  const receipt = {clock:true,version:0,active:[],events:[]};
  const reply = await sensor(receipt);
  assert.deepEqual(reply.wake.alarms,plan.alarms);
  assert.equal((await api('alarms',plan)).synced,false);
  receipt.version = reply.wake.version;
  receipt.active = ['A','B'];
  await sensor(receipt);
  assert.deepEqual(await api('alarms',plan),{online:true,synced:true,active:['A','B'],events:[]});
  const events = [{id:'A',at:now,until:now+300000},{id:'B',at:now,until:0}];
  await sensor({...receipt,active:[],events});
  await sensor({...receipt,active:[],events});
  assert.deepEqual((await api('alarms',plan)).events,events);
  const change = {...plan,revision:2,alarms:[{...alarm,id:'A',at:now+300000}]};
  assert.deepEqual((await api('alarms',change)).events,[]);
  await api('alarms',plan,'POST',409);
  assert.deepEqual((await sensor(receipt)).wake.alarms,change.alarms);
  await api('alarms',{...plan,revision:3,alarms:[]});
  assert.deepEqual((await sensor(receipt)).wake.alarms,[]);
});

test('night summaries separate ADC, lux, missing intervals and recorded awakenings', async t => {
  const api = await fixture(t);
  const start = Date.now()-3600000;
  const row = {id:'sleep',start,end:start+3000,quality:4,notes:'',version:0,interrupted:true};
  const legacy = await api('sessions/sleep',row,'PUT');
  assert.equal(legacy.awakenings,null);
  const saved = await api('sessions/sleep',{...legacy,awakenings:3},'PUT');
  assert.equal(saved.awakenings,3);
  await api('device/environment',{temperature:24,humidity:40,lightAdc:1000,lightMillivolts:860});
  await api('device/environment',{temperature:26,humidity:null,lightAdc:2000,lightMillivolts:1440});
  const metrics = await api('night-metrics',{windows:[{start,end:start+3000},{start,end:Date.now()+1}]});
  assert.equal(metrics.items[0].samples,0);
  assert.equal(metrics.items[0].temperature,null);
  assert.equal(metrics.items[1].temperature,25);
  assert.equal(metrics.items[1].humidity,40);
  assert.equal(metrics.items[1].lightAdc,1500);
  assert.equal(metrics.items[1].light,null);
  await api('night-metrics',{windows:[{start,end:start}]},'POST',400);
});

test('assistant forwards only numerical sleep metrics, excluding diary fields', () => {
  const context = {source:'live',days:[],analysis:{from:'2026-10-01',to:'2026-10-30',
    period:{sessions:6,ADC:256,notes:'private',recordedAwakenings:3}}};
  const payload = {messages:[{role:'user',content:'Tóm tắt'}],context};
  const clean = validateChat(payload).context.analysis.period;
  assert.deepEqual(clean,{sessions:6,ADC:256,recordedAwakenings:3});
  context.analysis.period.ADC = 'invalid';
  assert.throws(() => validateChat(payload));
});

test('RC522 is edge triggered and missing readings never wake a sleeper', async t => {
  const api = await fixture(t);
  const sensor = rfid => api('device/environment',{temperature:null,humidity:null,lightAdc:50,rfid});
  const status = () => api('rfid',undefined,'GET');
  const diary = () => api('sessions',undefined,'GET');
  await sensor(true);
  assert.deepEqual(await diary(),[]);
  await sensor(false);
  await api('rfid',{enabled:true},'PUT');
  await api('device/environment',{rfid:'false'},'POST',400);
  await sensor(true);
  const id = (await status()).sessionId;
  assert.match(id,/^rfid-/);
  await Promise.all([sensor(true),sensor(true)]);
  await sensor(undefined);
  assert.deepEqual(await status(),{enabled:true,busy:false,present:null,sessionId:id});
  assert.equal((await diary())[0].end,null);
  await sensor(true);
  await sensor(false);
  await sensor(false);
  const rows = await diary();
  assert.equal(rows.length,1);
  assert.ok(rows[0].end>rows[0].start);
  assert.equal(rows[0].version,2);
  const racedWake = {...rows[0],version:1,end:rows[0].end+1};
  const same = await api('sessions/'+id,racedWake,'PUT');
  assert.equal(same.end,rows[0].end);
  assert.equal(same.version,2);
  assert.equal((await status()).sessionId,null);

  const manual = {id:'manual',start:Date.now(),end:null,notes:'',quality:0,version:0};
  await api('sessions/manual',manual,'PUT');
  await sensor(true);
  await sensor(false);
  assert.equal((await diary()).find(row=>row.id==='manual').end,null);
  assert.equal((await diary()).length,2);
});

test('a manual wake overrides the card until the next placement',async t=>{
  const api = await fixture(t);
  const sensor = rfid => api('device/environment',{temperature:22,humidity:60,rfid});
  await api('rfid',{enabled:true},'PUT');
  await sensor(true);
  const [row] = await api('sessions',undefined,'GET');
  await api('sessions/'+row.id,{...row,end:row.start+100},'PUT');
  await sensor(true);
  assert.equal((await api('rfid',undefined,'GET')).sessionId,null);
  await sensor(false);
  await sensor(true);
  assert.notEqual((await api('rfid',undefined,'GET')).sessionId,row.id);
  await sensor(false);
  await api('rfid',{enabled:false},'PUT');
  await sensor(true);
  assert.equal((await api('sessions',undefined,'GET')).length,2);
});


test('room context keeps numerical evidence, excludes notes and validates sample counts', () => {
  const limits = {temperatureMin:18,temperatureMax:27,humidityMin:40,humidityMax:70,lightMax:150,notes:'private'};
  const recent = {temperatureCount:13,temperatureOutside:7,humidityCount:12,humidityOutside:3,
    luxCount:0,luxOutside:0,owner:'private'};
  const context = {source:'demo',days:[],analysis:{from:'2026-10-01',to:'2026-10-30',
    selectedDate:'2026-10-13',reference:'selected',selected:{TEMP:27.1,notes:'private'},
    similar:{sessions:4,rating:3.5,notes:'private'},limits},
    environment:{source:'demo',timestamp:Date.now(),online:true,temperature:28,limits,recent}};
  const payload = {messages:[{role:'user',content:'Phòng ngủ'}],context};
  const clean = validateChat(payload).context;
  assert.equal(clean.analysis.similar.sessions,4);
  assert.equal(clean.analysis.selected.TEMP,27.1);
  assert.equal(clean.environment.recent.temperatureOutside,7);
  assert.equal(clean.environment.limits.temperatureMax,27);
  assert.ok(!JSON.stringify(clean).includes('private'));
  recent.luxOutside=1;
  assert.throws(()=>validateChat(payload));
  recent.luxOutside=0;
  context.analysis.selectedDate='2026-11-01';
  assert.throws(()=>validateChat(payload));
});

test('room review only streams grounded facts even when the model invents numbers', async () => {
  const limits = {temperatureMin:18,temperatureMax:27,humidityMin:40,humidityMax:70,lightMax:150};
  const recent = {temperatureCount:25,temperatureOutside:17,humidityCount:25,humidityOutside:16,
    luxCount:25,luxOutside:0};
  const context = {source:'demo',days:[],environment:{source:'demo',online:true,timestamp:Date.now(),
    temperature:29.2,humidity:75,light:5,limits,recent}};
  const body = {roomReview:true,context,messages:[{role:'user',content:'Phân tích phòng'}]};
  let choice = 'Độ ẩm 75% trong ngưỡng, 25/25 mẫu trên ngưỡng';
  const assistant = createAssistant({provider:'ollama',model:'fixture'},async () =>
    Response.json({message:{content:choice},done:true}));
  const frames = [];
  const result = await assistant.reply(body,undefined,chunk=>frames.push(chunk));
  assert.deepEqual(frames,[result.text]);
  assert.match(result.text,/17\/25 mẫu ngoài ngưỡng/);
  assert.match(result.text,/75% trên ngưỡng 40–70%, 16\/25/);
  assert.doesNotMatch(result.text,/25\/25/);
  assert.match(result.text,/Làm mát/);
  choice = 'D';
  assert.match((await assistant.reply(body)).text,/máy hút ẩm/);
  context.environment.online=false;
  await assert.rejects(assistant.reply(body),{status:400});
  delete context.environment;
  context.analysis = {reference:'selected',from:'2026-12-01',to:'2026-12-12',selectedDate:'2026-12-08',
    limits,selected:{TEMP:24,HUMID:59,ADC:344},latest:{TEMP:32}};
  const previous = await assistant.reply(body);
  assert.match(previous.text,/2026-12-08/);
  assert.match(previous.text,/24 °C/);
  assert.doesNotMatch(previous.text,/32 °C|344 lux/);
});
