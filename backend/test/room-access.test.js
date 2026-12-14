import test from 'node:test';
import assert from 'node:assert/strict';
import {randomBytes} from 'node:crypto';
import {config,defaultSettings} from '../src/config.js';
import {openDatabase} from '../src/database.js';
import {memberAuth,fingerprint} from '../src/member-auth.js';
import {startSystem} from '../src/system.js';

test('room onboarding separates admin, customer journals and device writes',async()=>{
  const adminCode=randomBytes(20).toString('hex');
  const cfg={...config,adminCode,apiKey:'test-device',database:':memory:',host:'127.0.0.1',port:0,mqttPort:0};
  const sys=await startSystem(cfg);
  const api=(key,path,method='GET',body)=>fetch('http://127.0.0.1:'+sys.httpPort+'/api'+path,{
    method,headers:{'Content-Type':'application/json','X-API-Key':key},body:body&&JSON.stringify(body)});
  try{
    assert.equal((await api('', '/account')).status,401);
    assert.equal((await api(cfg.apiKey,'/sessions')).status,401);
    assert.equal((await api(adminCode,'/account').then(r=>r.json())).role,'admin');
    for(const path of ['/sessions','/settings','/environment','/detail','/ai/status'])assert.equal((await api(adminCode,path)).status,403);
    assert.equal((await api(cfg.apiKey,'/device/status','POST',{enabled:true})).status,200);
    assert.equal((await api(adminCode,'/admin/room','POST',{})).status,403);
    const first=await api(adminCode,'/admin/members','POST',{name:'An'}).then(r=>r.json());
    const second=await api(adminCode,'/admin/members','POST',{name:'Chi'}).then(r=>r.json());
    const login=(username,password)=>api('','/auth/login','POST',{username,password});
    assert.equal((await api(adminCode,'/admin/members','POST',{name:' an '})).status,409);
    assert.equal((await login('Chi',first.code)).status,401);
    assert.equal((await api(first.code,'/account')).status,401);
    const {token:a}=await login(' an ',first.code).then(r=>r.json());
    const {token:b}=await login('Chi',second.code).then(r=>r.json());
    const {token:other}=await login('An',first.code).then(r=>r.json());
    assert.equal((await api(a,'/account').then(r=>r.json())).room.deviceId,cfg.deviceId);
    assert.equal((await api(a,'/environment')).status,200);
    assert.equal((await api(a,'/settings','PUT',defaultSettings)).status,200);
    for(const [path,method] of [['/admin/members','GET'],['/admin/members/'+first.id+'/reset','POST'],['/device/status','POST']])
      assert.equal((await api(a,path,method)).status,403);
    const s={id:'night',start:Date.now()-10000,end:null,notes:'riêng',version:0,quality:0};
    assert.equal((await api(a,'/sessions/night','PUT',s)).status,200);
    assert.deepEqual(await api(b,'/sessions').then(r=>r.json()),[]);
    assert.equal((await api(b,'/sessions/night','PUT',{...s,notes:'khác'})).status,200);
    const next=randomBytes(14).toString('hex');
    assert.equal((await api(a,'/account/password','POST',{currentPassword:'incorrect',newPassword:next})).status,400);
    assert.equal((await api(a,'/account/password','POST',{currentPassword:first.code,newPassword:next})).status,200);
    assert.equal((await api(other,'/account')).status,401);
    assert.equal((await login('An',first.code)).status,401);
    assert.equal((await login('An',next)).status,200);
    assert.equal((await api(a,'/sessions').then(r=>r.json()))[0].notes,'riêng');
    const reset=await api(adminCode,'/admin/members/'+first.id+'/reset','POST').then(r=>r.json());
    assert.equal((await api(a,'/account')).status,401);
    assert.equal((await login('An',next)).status,401);
    const fresh=await login('An',reset.code).then(r=>r.json());
    assert.equal((await api(fresh.token,'/sessions').then(r=>r.json()))[0].notes,'riêng');
    assert.equal((await api(fresh.token,'/sessions/night','PUT',{...s,end:Date.now(),version:1})).status,200);
    assert.equal((await api(fresh.token,'/rfid','PUT',{enabled:true})).status,200);
    assert.equal((await api(b,'/rfid','PUT',{enabled:true})).status,409);
    const report = rfid => api(cfg.apiKey,'/device/environment','POST',{temperature:23,humidity:55,rfid});
    assert.equal((await report(true)).status,200);
    const state = key => api(key,'/rfid').then(r=>r.json());
    assert.ok((await state(fresh.token)).sessionId);
    assert.deepEqual(await state(b),{enabled:false,busy:true,present:null,sessionId:null});
    assert.equal((await report(false)).status,200);
    const [night] = await api(fresh.token,'/sessions').then(r=>r.json());
    assert.ok(night.id.startsWith('rfid-') && night.end>night.start);
    const otherDiary = await api(b,'/sessions').then(r=>r.json());
    assert.equal(otherDiary.length,1);
    assert.equal(otherDiary[0].end,null);
    assert.equal((await api(fresh.token,'/rfid','PUT',{enabled:false})).status,200);
    assert.equal((await api(fresh.token,'/account/logout','POST',{})).status,200);
    assert.equal((await api(fresh.token,'/account')).status,401);
    assert.equal((await api(adminCode,'/admin/members/'+first.id,'DELETE')).status,200);
    assert.equal((await login('An',reset.code)).status,401);
    assert.equal((await api(b,'/account')).status,200);
  }finally{await sys.close();}
});

test('existing customer codes and colliding usernames migrate with the same diary owners',async()=>{
  const db=openDatabase(':memory:');
  try{
    db.exec('CREATE TABLE room_members(id TEXT PRIMARY KEY,name TEXT NOT NULL,hash TEXT UNIQUE NOT NULL,created INTEGER NOT NULL);CREATE TABLE member_diary(owner TEXT,id TEXT,entry TEXT);');
    const insert=db.prepare('INSERT INTO room_members VALUES(?,?,?,?)');
    insert.run('old-a','Minh',fingerprint('issued-fixture-A'),10);
    insert.run('old-b','minh',fingerprint('issued-fixture-B'),11);
    const accounts=memberAuth(db);
    assert.equal((await accounts.login('Minh','issued-fixture-A')).id,'old-a');
    assert.equal((await accounts.login('minh 2','issued-fixture-B')).id,'old-b');
    assert.equal(memberAuth(db).session('issued-fixture-A'),undefined);
  }finally{db.close();}
});
