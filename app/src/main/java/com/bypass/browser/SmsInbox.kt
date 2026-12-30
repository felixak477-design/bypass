package com.bypass.browser

import android.content.ContentValues
import android.content.Context
import android.telephony.SmsManager
import android.provider.Telephony
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class InboxSms(val address:String, val body:String, val date:Long, val type:Int)

@Composable
fun SmsInbox(onMakeDefaultSms:()->Unit) {
    val context = LocalContext.current
    var messages by remember { mutableStateOf(emptyList<InboxSms>()) }
    var selected by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf("") }
    var searchText by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        val list = mutableListOf<InboxSms>()
        try {
            context.contentResolver.query(Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.ADDRESS,Telephony.Sms.BODY,Telephony.Sms.DATE,Telephony.Sms.TYPE),
                null,null,Telephony.Sms.DATE+" DESC")?.use { cursor ->
                while(cursor.moveToNext()) list.add(InboxSms(cursor.getString(0).orEmpty(),cursor.getString(1).orEmpty(),cursor.getLong(2),cursor.getInt(3)))
            }
        } catch (_:SecurityException) { }
        messages=list
    }
    val threads=messages.distinctBy { it.address }
    Column(Modifier.fillMaxSize().background(Color(0xFF080610)).padding(12.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text(selected ?: "Messages",color=Color(0xFFF4EEFF),fontSize=22.sp,modifier=Modifier.weight(1f))
            TextButton(onClick={reload++}) { Text("Refresh",color=Color(0xFFB56CFF)) }
            if(selected!=null) TextButton(onClick={selected=null;searchText=""}) { Text("Inbox",color=Color(0xFFB56CFF)) }
        }
        if(selected==null) {
            OutlinedTextField(value=searchText,onValueChange={searchText=it},modifier=Modifier.fillMaxWidth(),singleLine=true,placeholder={Text("Search number or message…")},shape=RoundedCornerShape(22.dp))
            val filteredThreads = threads.filter { thread -> searchText.isBlank() || thread.address.contains(searchText,true) || thread.body.contains(searchText,true) }
            if(filteredThreads.isEmpty()) {
                Surface(color=Color(0xFF171126),shape=RoundedCornerShape(18.dp),modifier=Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        Text("Your SMS inbox",color=Color(0xFFF4EEFF),fontSize=18.sp)
                        Text("Choose BYPASS as your default SMS app to access and send phone text messages.",color=Color.LightGray)
                        Button(onClick=onMakeDefaultSms) { Text("Set as default SMS app") }
                    }
                }
            } else LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                items(filteredThreads) { item ->
                    Surface(color=Color(0xFF171126),shape=RoundedCornerShape(16.dp),modifier=Modifier.fillMaxWidth().clickable { selected=item.address }) {
                        Column(Modifier.padding(14.dp)) {
                            Text(item.address,color=Color(0xFFB56CFF),fontSize=16.sp)
                            Text(item.body,color=Color(0xFFF4EEFF),maxLines=2,fontSize=13.sp)
                        }
                    }
                }
            }
        } else {
            val thread=messages.filter { it.address==selected }.sortedByDescending { it.date }
            OutlinedTextField(value=searchText,onValueChange={searchText=it},modifier=Modifier.fillMaxWidth(),singleLine=true,placeholder={Text("Search conversation…")},shape=RoundedCornerShape(22.dp))
            val visibleThread = thread.filter { sms -> searchText.isBlank() || sms.body.contains(searchText,true) }
            LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                items(visibleThread) { sms ->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=if(sms.type==Telephony.Sms.MESSAGE_TYPE_SENT) Arrangement.End else Arrangement.Start) {
                        Surface(color=if(sms.type==Telephony.Sms.MESSAGE_TYPE_SENT) Color(0xFF51258B) else Color(0xFF171126),shape=RoundedCornerShape(15.dp)) {
                            Text(sms.body,color=Color.White,modifier=Modifier.padding(12.dp))
                        }
                    }
                }
            }
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                OutlinedTextField(value=draft,onValueChange={draft=it},modifier=Modifier.weight(1f),placeholder={Text("Text message…")},shape=RoundedCornerShape(22.dp))
                Button(onClick={
                    val message=draft.trim()
                    val number=selected
                    if(message.isNotEmpty() && !number.isNullOrBlank()) try {
                        SmsManager.getDefault().sendTextMessage(number,null,message,null,null)
                        val values=ContentValues().apply { put(Telephony.Sms.ADDRESS,number); put(Telephony.Sms.BODY,message); put(Telephony.Sms.DATE,System.currentTimeMillis()); put(Telephony.Sms.TYPE,Telephony.Sms.MESSAGE_TYPE_SENT); put(Telephony.Sms.READ,1); put(Telephony.Sms.SEEN,1) }
                        context.contentResolver.insert(Telephony.Sms.Sent.CONTENT_URI,values)
                        draft=""
                        reload++
                    } catch(e:Exception) {
                        Toast.makeText(context,"Unable to send. Check SMS permission and default-app status.",Toast.LENGTH_LONG).show()
                    }
                },enabled=draft.isNotBlank()) { Text("Send") }
            }
        }
    }
}
