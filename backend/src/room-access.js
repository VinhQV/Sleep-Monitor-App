import {createHash,randomBytes,timingSafeEqual} from 'node:crypto';
import {mkdirSync,readFileSync,writeFileSync} from 'node:fs';
import {dirname} from 'node:path';
import {assert,validateSession,reconcileCardWake} from './domain.js';
import {adminOverview} from './admin-overview.js';
import {memberAuth} from './member-auth.js';

const digest=value=>createHash('sha256').update(value).digest();
const newCode=()=>randomBytes(20).toString('base64url');
export function localAdminCode(path){
  mkdirSync(dirname(path),{recursive:true});
  try{writeFileSync(path,newCode()+'\n',{flag:'wx',mode:0o600});}
  catch(error){if(error.code!=='EEXIST')throw error;}
  const code=readFileSync(path,'utf8').trim();
  if(code.length<24)throw new Error('Mã Admin trên máy chủ không hợp lệ');
  return code;
}

export function installRoomAccess(app,{db,store,cfg,adminCode}){
  const adminHash=digest(adminCode);
  db.exec(`CREATE TABLE IF NOT EXISTS room_members(id TEXT PRIMARY KEY,name TEXT NOT NULL,hash TEXT NOT NULL UNIQUE,created INTEGER NOT NULL);
    CREATE TABLE IF NOT EXISTS member_diary(owner TEXT NOT NULL,id TEXT NOT NULL,entry TEXT NOT NULL,PRIMARY KEY(owner,id));`);
  const accounts=memberAuth(db,cfg.legacyPhoneKey);
  const attempts=new Map();
  function limitAttempts(req,res,next){
    const now=Date.now();
    for(const [key,window] of attempts)if(window.until<=now)attempts.delete(key);
    const key=req.socket.remoteAddress;
    const window=attempts.get(key)||{count:0,until:now+60000};
    if(window.count>=24 || (!attempts.has(key)&&attempts.size>=1024))
      return res.status(429).json({error:'Đã thử nhiều lần. Vui lòng đợi một phút.'});
    window.count++;attempts.set(key,window);next();
  }
  app.use('/api',(_,res,next)=>{res.setHeader('Cache-Control','no-store');next();});
  app.post('/api/auth/login',limitAttempts,async(req,res)=>{
    res.json(await accounts.login(req.body?.username,req.body?.password));
  });
  function room(){
    const status=store.get('status');
    return {deviceId:cfg.deviceId,added:store.get('room-added')===true,
      online:!!status?.online && status.source==='device' && Date.now()-status.lastSeen<(status.sensorOnly?15000:30000)};
  }
  app.use('/api',(req,res,next)=>{
    const token=req.get('X-API-Key')||'';
    const fingerprint=digest(token);
    if(timingSafeEqual(fingerprint,adminHash))req.account={id:'admin',role:'admin',name:'Admin'};
    else{
      const member=token&&accounts.session(token);
      if(member)req.account={...member,role:'customer'};
    }
    if(!req.account){
      if(token===cfg.apiKey && req.method==='POST' && ['/device/status','/device/environment','/ai/voice'].includes(req.path))return next();
      return res.status(401).json({error:'Mã truy cập không đúng hoặc đã bị thu hồi'});
    }
    if(req.account.role==='admin'){
      const management=(req.method==='GET' && req.path==='/admin/overview')
        ||(req.path==='/admin/members'&&['GET','POST'].includes(req.method))
        ||(req.method==='POST'&&/^\/admin\/members\/[\w-]+\/(reset|lock|unlock|signout)$/.test(req.path))
        ||(['PUT','DELETE'].includes(req.method)&&/^\/admin\/members\/[\w-]+$/.test(req.path));
      if(!management&&!(req.method==='GET'&&req.path==='/account'))
        return res.status(403).json({error:'Thao tác ngoài phạm vi quản trị'});
    }
    if(req.account.role==='customer'){
      const read=req.method==='GET'&&(['/account','/identity','/rfid','/sessions','/settings','/environment','/detail','/ai/status','/ai/voice'].includes(req.path)||/^\/commands\/[\w-]+$/.test(req.path));
      const diary=req.method==='PUT'&&/^\/sessions\/[A-Za-z0-9_-]{1,100}$/.test(req.path);
      const chat=req.method==='POST'&&['/ai/chat','/ai/chat/stream'].includes(req.path);
      const settings=req.method==='PUT'&&['/settings','/rfid'].includes(req.path);
      const action=req.method==='POST'&&['/account/password','/account/logout','/commands','/alarms','/night-metrics'].includes(req.path);
      if(!read&&!diary&&!chat&&!settings&&!action)return res.status(403).json({error:'Tài khoản không có quyền thực hiện thao tác này'});
      if(req.path==='/ai/voice')return res.json({items:[]});
    }
    next();
  });
  app.get('/api/account',(req,res)=>res.json(req.account.role==='admin'?req.account:{...req.account,room:room()}));
  app.post('/api/account/password',limitAttempts,async(req,res)=>{
    await accounts.change(req.account.id,req.get('X-API-Key'),req.body?.currentPassword,req.body?.newPassword);
    res.json({ok:true});
  });
  app.post('/api/account/logout',(req,res)=>{
    accounts.logout(req.get('X-API-Key'));res.json({ok:true});
  });
  app.get('/api/admin/overview',(_,res)=>res.json(adminOverview(db,store,room())));
  app.get('/api/admin/members',(_,res)=>res.json({items:db.prepare('SELECT id,name FROM room_members ORDER BY created DESC').all()}));
  app.post('/api/admin/members',(req,res)=>{
    res.status(201).json(accounts.create(req.body?.name));
  });
  app.post('/api/admin/members/:id/reset',(req,res)=>res.json(accounts.reset(req.params.id)));
  app.put('/api/admin/members/:id',(req,res)=>res.json(accounts.rename(req.params.id,req.body?.name)));
  for (const action of ['lock','unlock','signout']) {
    app.post('/api/admin/members/:id/'+action,(req,res)=>res.json(accounts.manage(req.params.id,action)));
  }
  app.delete('/api/admin/members/:id',(req,res)=>res.json(accounts.manage(req.params.id,'revoke')));
  // Each customer's journal is independent of the legacy room owner's journal.
  app.get('/api/sessions',(req,res,next)=>req.account?.role==='customer'?res.json(memberDiary(db,cfg.deviceId,req.account.id).sessions().sort((a,b)=>b.start-a.start)):next());
  app.put('/api/sessions/:id',(req,res,next)=>{
    if(req.account?.role!=='customer')return next();
    const s=req.body,owner=req.account.id;
    assert(req.params.id===s.id,'ID không khớp');
    res.json(memberDiary(db,cfg.deviceId,owner).saveSession(s));
  });
}

export function memberDiary(db,deviceId,owner) {
  const sessions = () => db.prepare('SELECT entry FROM member_diary WHERE owner=?').all(owner).map(row=>JSON.parse(row.entry));
  function active() {
    const row = db.prepare("SELECT entry FROM member_diary WHERE owner=? AND json_extract(entry,'$.end') IS NULL AND NOT coalesce(json_extract(entry,'$.deleted'),0) LIMIT 1").get(owner);
    return row && JSON.parse(row.entry);
  }
  function saveSession(s) {
    validateSession(s);
    const entries=sessions(),old=entries.find(row=>row.id===s.id);
    s=reconcileCardWake(old,s);
    const entry={id:s.id,start:s.start,end:s.end,quality:s.quality,notes:s.notes,interrupted:!!s.interrupted,awakenings:s.awakenings??null,deleted:!!s.deleted};
    if(old&&Object.keys(entry).every(key=>(old[key]??null)===entry[key]))return old;
    assert((old?.version||0)===s.version,'Phiên đã thay đổi',409);
    assert(entry.deleted||entry.end!==null||!entries.some(row=>!row.deleted&&row.end===null&&row.id!==s.id),'Đã có phiên đang ghi',409);
    Object.assign(entry,{version:s.version+1,deviceId,updatedAt:Date.now()});
    db.prepare('INSERT OR REPLACE INTO member_diary VALUES(?,?,?)').run(owner,s.id,JSON.stringify(entry));
    return entry;
  }
  return {sessions,active,saveSession};
}
