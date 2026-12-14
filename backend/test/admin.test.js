import test from 'node:test';
import assert from 'node:assert/strict';
import {randomBytes} from 'node:crypto';
import {config} from '../src/config.js';
import {startSystem} from '../src/system.js';

test('admin lifecycle, audit and hardware diagnostics are isolated from private data', async () => {
  const admin = randomBytes(20).toString('hex');
  const system = await startSystem({...config, adminCode:admin, database:':memory:',
    apiKey:'device-fixture', host:'127.0.0.1', port:0, mqttPort:0});
  const request = async (key, path, method='GET', body, status=200) => {
    const res = await fetch('http://127.0.0.1:' + system.httpPort + '/api' + path, {
      method, headers:{'X-API-Key':key,'Content-Type':'application/json'}, body:body && JSON.stringify(body)
    });
    const json = await res.json();
    assert.equal(res.status, status, path + ' ' + (json.error || ''));
    return json;
  };
  const overview = () => request(admin, '/admin/overview');
  const login = (username,password,status) => request('', '/auth/login','POST',{username,password},status);
  const create = name => request(admin,'/admin/members','POST',{name},201);
  try {
    const account = await create('Ánh');
    const path = '/admin/members/' + account.id;
    const {token} = await login('Ánh',account.code);
    await request(token,'/sessions/private','PUT',{id:'private',start:Date.now()-60000,end:null,
      quality:0,notes:'journal-fixture',version:0});
    for (const key of [token,'device-fixture','']) {
      const status = key===token ? 403 : 401;
      await request(key,'/admin/overview','GET',undefined,status);
      await request(key,path,'PUT',{name:'Other'},status);
      for (const action of ['lock','unlock','signout']) {
        await request(key,path+'/'+action,'POST',{},status);
      }
    }
    const initial = await overview();
    assert.equal(initial.device.online,false);
    assert.equal(initial.members[0].sessions,1);
    assert.ok(initial.members[0].lastLogin);
    assert.equal(initial.week.length,7);
    assert.equal(initial.week[6].total,1);
    for (const sensitive of [account.code,token,admin,'journal-fixture','hash','password']) {
      assert.ok(!JSON.stringify(initial).includes(sensitive));
    }
    await create('Phúc');
    await request(admin,path,'PUT',{name:' phúc '},409);
    await request(admin,path,'PUT',{name:'Minh'});
    await login('Ánh',account.code,401);
    const next = await login('Minh',account.code);
    assert.equal(next.id,account.id);
    assert.equal((await request(token,'/account')).name,'Minh');
    assert.equal((await overview()).members.find(m=>m.id===account.id).sessions,2);
    await request(admin,path+'/signout','POST',{});
    for (const key of [token,next.token]) await request(key,'/account','GET',undefined,401);
    const fresh = await login('Minh',account.code);
    await request(admin,path+'/lock','POST',{});
    await request(admin,path+'/lock','POST',{});
    await request(fresh.token,'/account','GET',undefined,401);
    await login('Minh',account.code,401);
    const locked = await overview();
    assert.equal(locked.members.find(m=>m.id===account.id).locked,true);
    assert.equal(locked.events.filter(e=>e.kind==='lock').length,1);
    await request(admin,path+'/unlock','POST',{});
    const resumed = await login('Minh',account.code);
    assert.equal((await request(resumed.token,'/sessions'))[0].notes,'journal-fixture');
    await request('device-fixture','/device/environment','POST',{temperature:24,humidity:65,lightAdc:1566,
      rfid:false,wake:{clock:true,version:0,active:[],events:[]}});
    const live = (await overview()).device;
    for (const field of ['online','reader','synced','clock','light','climate']) assert.equal(live[field],true,field);
    for (const field of ['temperature','rfid','present','humidity','lightAdc','active']) assert.ok(!(field in live));
    system.store.set('status',{...system.store.get('status'),lastSeen:Date.now()-20000});
    const stale = (await overview()).device;
    for (const field of ['online','reader','synced','clock','light','climate']) assert.equal(stale[field],false,field);
    await request(admin,path,'DELETE');
    await request(admin,path+'/unlock','POST',{},404);
    assert.equal((await overview()).events[0].kind,'revoke');
  } finally {
    await system.close();
  }
});
