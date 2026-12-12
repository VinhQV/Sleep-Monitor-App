import {createHash,randomBytes,randomUUID,scrypt,timingSafeEqual} from 'node:crypto';
import {promisify} from 'node:util';
import {assert} from './domain.js';

export const fingerprint=value=>createHash('sha256').update(value).digest('hex');
const derive=promisify(scrypt);
const issueCode=()=>randomBytes(18).toString('base64url');
const normalized=name=>name.trim().normalize('NFKC').toLowerCase();
const validSecret=value=>typeof value==='string'&&value.length>0&&value.length<=128;
function transaction(db,work){
  db.exec('BEGIN IMMEDIATE');
  try{const result=work();db.exec('COMMIT');return result;}
  catch(error){db.exec('ROLLBACK');throw error;}
}
async function passwordHash(value){
  const salt=randomBytes(16).toString('hex');
  const hash=await derive(value,salt,32);
  return 'scrypt:'+salt+':'+hash.toString('hex');
}
async function matches(value,stored){
  if(!validSecret(value))return false;
  // Earlier versions issued a random login code and stored its SHA-256 hash.
  if(/^[0-9a-f]{64}$/.test(stored))return timingSafeEqual(Buffer.from(fingerprint(value),'hex'),Buffer.from(stored,'hex'));
  const [type,salt,hash]=stored.split(':');
  return type==='scrypt'&&timingSafeEqual(await derive(value,salt,32),Buffer.from(hash,'hex'));
}

export function memberAuth(db,legacyPhoneKey){
  transaction(db,()=>{
    db.exec(`CREATE TABLE IF NOT EXISTS member_tokens(hash TEXT PRIMARY KEY,member TEXT NOT NULL REFERENCES room_members(id) ON DELETE CASCADE,expires INTEGER NOT NULL);
      CREATE INDEX IF NOT EXISTS member_tokens_owner ON member_tokens(member);`);
    if(!db.prepare('PRAGMA table_info(room_members)').all().some(c=>c.name==='login')){
      db.exec('ALTER TABLE room_members ADD COLUMN login TEXT');
      if(legacyPhoneKey && db.prepare("SELECT 1 FROM member_diary WHERE owner='legacy-phone' LIMIT 1").get())
        db.prepare('INSERT OR IGNORE INTO room_members(id,name,hash,created) VALUES(?,?,?,?)')
          .run('legacy-phone','Điện thoại từ xa',fingerprint(legacyPhoneKey),Date.now());
      const used=new Set();
      for(const row of db.prepare('SELECT id,name FROM room_members ORDER BY created,id').all()){
        const base=row.name.trim()||'Khách';
        let name=base,n=2;
        while(used.has(normalized(name)))name=base+' '+n++;
        used.add(normalized(name));
        db.prepare('UPDATE room_members SET name=?,login=? WHERE id=?').run(name,normalized(name),row.id);
      }
    }
    db.exec('CREATE UNIQUE INDEX IF NOT EXISTS room_login ON room_members(login)');
    db.prepare('DELETE FROM member_tokens WHERE expires<=?').run(Date.now());
  });
  const method={
    create(name){
      assert(typeof name==='string'&&name.trim().length>=1&&name.trim().length<=60,'Tên tài khoản dài từ 1 đến 60 ký tự');
      name=name.trim();
      assert(!db.prepare('SELECT 1 FROM room_members WHERE login=?').get(normalized(name)),'Tên tài khoản đã được dùng',409);
      const id=randomUUID(),code=issueCode();
      db.prepare('INSERT INTO room_members(id,name,hash,created,login) VALUES(?,?,?,?,?)').run(id,name,fingerprint(code),Date.now(),normalized(name));
      return {id,name,code};
    },
    async login(name,password){
      const failure='Tên tài khoản hoặc mật khẩu chưa đúng';
      assert(typeof name==='string' && name.length<=120 && validSecret(password),failure,401);
      const row=db.prepare('SELECT id,name,hash FROM room_members WHERE login=?').get(normalized(name));
      assert(row && await matches(password,row.hash),failure,401);
      const token=issueCode(),expires=Date.now()+30*86400000;
      transaction(db,()=>{
        assert(db.prepare('SELECT 1 FROM room_members WHERE id=? AND hash=?').get(row.id,row.hash),'Mã đã thay đổi. Vui lòng đăng nhập lại',401);
        db.prepare('DELETE FROM member_tokens WHERE expires<=?').run(Date.now());
        db.prepare('INSERT INTO member_tokens VALUES(?,?,?)').run(fingerprint(token),row.id,expires);
      });
      return {id:row.id,name:row.name,role:'customer',token};
    },
    session(token){
      return db.prepare('SELECT m.id,m.name FROM member_tokens t JOIN room_members m ON m.id=t.member WHERE t.hash=? AND t.expires>?').get(fingerprint(token),Date.now());
    },
    async change(id,sessionToken,current,next){
      assert(validSecret(next)&&next.length>=8,'Mật khẩu mới cần từ 8 đến 128 ký tự');
      const row=db.prepare('SELECT hash FROM room_members WHERE id=?').get(id);
      assert(row&&await matches(current,row.hash),'Mật khẩu hiện tại chưa đúng',400);
      assert(current!==next,'Hãy chọn mật khẩu khác mật khẩu hiện tại');
      const hash=await passwordHash(next);
      transaction(db,()=>{
        assert(method.session(sessionToken)?.id===id,'Vui lòng đăng nhập lại',401);
        assert(db.prepare('UPDATE room_members SET hash=? WHERE id=? AND hash=?').run(hash,id,row.hash).changes===1,'Thông tin đăng nhập đã thay đổi',409);
        db.prepare('DELETE FROM member_tokens WHERE member=? AND hash<>?').run(id,fingerprint(sessionToken));
      });
    },
    reset(id){
      const code=issueCode();
      transaction(db,()=>{
        assert(db.prepare('UPDATE room_members SET hash=? WHERE id=?').run(fingerprint(code),id).changes===1,'Không tìm thấy tài khoản',404);
        db.prepare('DELETE FROM member_tokens WHERE member=?').run(id);
      });
      return {code};
    },
    logout(token){db.prepare('DELETE FROM member_tokens WHERE hash=?').run(fingerprint(token));}
  };
  return method;
}
