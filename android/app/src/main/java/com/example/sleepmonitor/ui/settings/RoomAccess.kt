package com.example.sleepmonitor.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.sleepmonitor.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable private fun SecretField(value:String,change:(String)->Unit,label:String){
    OutlinedTextField(value,change,Modifier.fillMaxWidth(),singleLine=true,label={Text(label)},
        keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=androidx.compose.ui.text.input.KeyboardType.Password),
        visualTransformation=PasswordVisualTransformation())
}

@Composable fun RoomLogin(){
    val c=LocalContext.current
    val coroutine=rememberCoroutineScope()
    var admin by remember{mutableStateOf(false)}
    var name by remember{mutableStateOf("")}
    var password by remember{mutableStateOf("")}
    var error by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    Surface(Modifier.fillMaxSize()){
        Column(Modifier.systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Spacer(Modifier.height(32.dp))
            Text(if(admin)"Quản trị tài khoản" else "Đăng nhập",style=MaterialTheme.typography.headlineMedium)
            if(!admin)OutlinedTextField(name,{name=it},Modifier.fillMaxWidth(),singleLine=true,label={Text("Tên tài khoản")})
            SecretField(password,{password=it},if(admin)"Mã Admin" else "Mã hoặc mật khẩu")
            if(error.isNotEmpty())Text(error,color=MaterialTheme.colorScheme.error)
            Button(onClick={
                busy=true;error=""
                coroutine.launch{
                    try{withContext(Dispatchers.IO){RoomAccount.login(c,name,password,admin)}}
                    catch(e:CancellationException){throw e}
                    catch(e:Exception){error=e.localizedMessage?:"Chưa kết nối được máy chủ"}
                    finally{busy=false}
                }
            },enabled=!busy&&password.isNotEmpty()&&(admin||name.isNotBlank()),modifier=Modifier.fillMaxWidth()){
                Text(if(busy)"Đang đăng nhập…" else "Đăng nhập")
            }
            TextButton({admin=!admin;password="";error=""},enabled=!busy){Text(if(admin)"Đăng nhập khách hàng" else "Đăng nhập Admin")}
            TextButton({c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+c.packageName)))}){Text("Quyền vị trí để nhận biết Jizy")}
        }
    }
}

private data class Member(val id:String,val name:String)
private data class MemberAction(val member:Member,val reset:Boolean)

@Composable fun AdminAccounts(){
    val c=LocalContext.current
    val api=remember{Api(RoomAccount.connection(c))}
    val scope=rememberCoroutineScope()
    var members by remember{mutableStateOf(emptyList<Member>())}
    var name by remember{mutableStateOf("")}
    var issued by remember{mutableStateOf("")}
    var recipient by remember{mutableStateOf("")}
    var message by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var confirmation by remember{mutableStateOf<MemberAction?>(null)}
    fun action(block:suspend ()->Unit){
        if(busy)return
        busy=true;message=""
        scope.launch{
            try{
                block()
                members=withContext(Dispatchers.IO){JSONObject(api.request("/admin/members")).getJSONArray("items").mapObjects{Member(it.getString("id"),it.getString("name"))}}
            }catch(e:CancellationException){throw e}
            catch(e:Exception){message=e.localizedMessage?:"Chưa kết nối được máy chủ"}finally{busy=false}
        }
    }
    LaunchedEffect(Unit){action{}}
    Surface(Modifier.fillMaxSize()){
        Column(Modifier.systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text("Quản trị tài khoản",style=MaterialTheme.typography.headlineMedium)
            OutlinedTextField(name,{name=it.take(60)},Modifier.fillMaxWidth(),singleLine=true,label={Text("Tên tài khoản khách")})
            Button({action{
                val result=withContext(Dispatchers.IO){JSONObject(api.request("/admin/members","POST",JSONObject().put("name",name.trim())))}
                issued=result.getString("code");recipient=result.getString("name");name=""
            }},enabled=!busy&&name.isNotBlank()){Text("Tạo tài khoản và cấp mã")}
            if(issued.isNotEmpty()){
                Text("Mã đăng nhập mới của "+recipient)
                androidx.compose.foundation.text.selection.SelectionContainer{Text(issued)}
                TextButton({
                    c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Mã đăng nhập",issued))
                    message="Đã sao chép mã"
                }){Text("Sao chép mã")}
            }
            HorizontalDivider()
            Text("Khách hàng ("+members.size+")",style=MaterialTheme.typography.titleMedium)
            members.forEach{member->
                Text(member.name)
                Row{
                    TextButton({confirmation=MemberAction(member,true)},enabled=!busy){Text("Cấp lại mã")}
                    TextButton({confirmation=MemberAction(member,false)},enabled=!busy){Text("Thu hồi")}
                }
            }
            if(message.isNotEmpty())Text(message)
            TextButton({action{}},enabled=!busy){Text("Tải lại danh sách")}
            TextButton({RoomAccount.logout(c)},enabled=!busy){Text("Đăng xuất")}
        }
    }
    confirmation?.let{item->
        val title=if(item.reset)"Cấp lại mã" else "Thu hồi tài khoản"
        AlertDialog(onDismissRequest={confirmation=null},title={Text(title+" · "+item.member.name)},
            text={Text(if(item.reset)"Các phiên đăng nhập cũ sẽ hết hiệu lực. Khách dùng mã mới để đăng nhập lại vào nhật ký hiện tại." else "Khách sẽ mất quyền truy cập tài khoản này.")},
            dismissButton={TextButton({confirmation=null}){Text("Hủy")}},confirmButton={TextButton({
                confirmation=null;action{
                    val path="/admin/members/"+item.member.id
                    if(item.reset){
                        val result=withContext(Dispatchers.IO){JSONObject(api.request(path+"/reset","POST",JSONObject()))}
                        recipient=item.member.name;issued=result.getString("code")
                    }else{
                        withContext(Dispatchers.IO){api.request(path,"DELETE")}
                        if(recipient==item.member.name)issued=""
                    }
                }
            }){Text(title)}})
    }
}

@Composable fun CustomerAccount(connection:Connection){
    val c=LocalContext.current
    val api=remember(connection){Api(connection)}
    val scope=rememberCoroutineScope()
    var form by remember{mutableStateOf(false)}
    var current by remember{mutableStateOf("")}
    var next by remember{mutableStateOf("")}
    var repeat by remember{mutableStateOf("")}
    var message by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    Text("Tài khoản · "+RoomAccount.prefs(c).getString("name",""),style=MaterialTheme.typography.titleMedium)
    TextButton({form=!form;current="";next="";repeat="";message=""},enabled=!busy){Text(if(form)"Đóng" else "Đổi mật khẩu")}
    if(form){
        SecretField(current,{current=it},"Mã hoặc mật khẩu hiện tại")
        SecretField(next,{next=it},"Mật khẩu mới (ít nhất 8 ký tự)")
        SecretField(repeat,{repeat=it},"Nhập lại mật khẩu mới")
        if(repeat.isNotEmpty()&&next!=repeat)Text("Hai mật khẩu mới chưa khớp")
        Button({
            busy=true;message=""
            scope.launch{
                try{
                    val data=JSONObject().put("currentPassword",current).put("newPassword",next)
                    withContext(Dispatchers.IO){api.request("/account/password","POST",data)}
                    current="";next="";repeat="";form=false;message="Đã đổi mật khẩu"
                }catch(e:CancellationException){throw e}
                catch(e:Exception){message=e.localizedMessage?:"Chưa lưu được mật khẩu"}finally{busy=false}
            }
        },enabled=!busy&&current.isNotEmpty()&&next.length in 8..128&&next==repeat){Text("Lưu mật khẩu mới")}
    }
    if(message.isNotEmpty())Text(message)
    TextButton({
        busy=true
        scope.launch{
            try{withContext(Dispatchers.IO){api.request("/account/logout","POST",JSONObject())}}
            catch(e:java.io.IOException){/* Local sign-out works offline. */}
            catch(e:ApiException){/* An expired server session is already signed out. */}
            finally{RoomAccount.logout(c);busy=false}
        }
    },enabled=!busy){Text("Đăng xuất")}
}
