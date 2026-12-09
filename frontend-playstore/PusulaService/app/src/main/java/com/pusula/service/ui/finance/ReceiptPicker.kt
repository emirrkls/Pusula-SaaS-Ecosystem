package com.pusula.service.ui.finance

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.graphics.BitmapFactory
import android.util.Base64
import kotlinx.coroutines.*

@Composable internal fun ReceiptPicker(value:String?,saving:Boolean,selected:(String?)->Unit,loading:(Boolean)->Unit){
    val resolver=LocalContext.current.contentResolver
    val scope=rememberCoroutineScope();var busy by remember{mutableStateOf(false)};var error by remember{mutableStateOf("")}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->if(uri!=null){
        busy=true;loading(true);scope.launch{try{
            val encoded=withContext(Dispatchers.IO){
                val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                resolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,opts)}
                require(opts.outWidth>0&&opts.outHeight>0)
                var sample=1;while(maxOf(opts.outWidth,opts.outHeight)/sample>2048)sample*=2
                val bitmap=resolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=sample})}?:error("Görsel okunamadı")
                try {val out=java.io.ByteArrayOutputStream();check(bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,85,out));require(out.size() in 1..2097152);Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP)}finally{bitmap.recycle()}
            };selected(encoded);error=""
        }catch(e:CancellationException){throw e}catch(e:Exception){error="Görsel okunamadı. Daha küçük bir fotoğraf seçin."}finally{busy=false;loading(false)}}
    }}
    Column {TextButton(enabled=!busy&&!saving,onClick={picker.launch("image/*")}){Text(if(busy)"Görsel hazırlanıyor…" else if(value==null)"Fiş görseli ekle (isteğe bağlı)" else "Fiş görselini değiştir")}
        if(value!=null)TextButton(enabled=!busy&&!saving,onClick={selected(null)}){Text("Ekli fişi kaldır")};if(error.isNotEmpty())Text(error)}
}
@Composable internal fun ReceiptViewer(id:Long,vm:FinanceViewModel){
    var open by remember(id){mutableStateOf(false)}
    TextButton(onClick={open=true}){Text("Fiş görselini aç")}
    if(open){var photo by remember{mutableStateOf<android.graphics.Bitmap?>(null)};var failed by remember{mutableStateOf(false)}
        LaunchedEffect(id){try{val data=vm.receipt(id);photo=withContext(Dispatchers.Default){val b=Base64.decode(data,Base64.DEFAULT);BitmapFactory.decodeByteArray(b,0,b.size)}}catch(e:CancellationException){throw e}catch(e:Exception){failed=true}}
        AlertDialog(onDismissRequest={open=false},title={Text("Gider fişi")},text={val p=photo;if(p!=null)Image(p.asImageBitmap(),"Gider fişi",Modifier.fillMaxWidth().heightIn(max=480.dp)) else Text(if(failed)"Fiş yüklenemedi." else "Yükleniyor…")},confirmButton={TextButton(onClick={open=false}){Text("Kapat")}})
    }
}
