package com.pusula.service.ui.proposal

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.pusula.service.data.model.TrackedWarranty
import kotlinx.coroutines.CancellationException

@Composable
internal fun WarrantyTracker(id:Long, vm:QuoteTools){
    var open by remember(id){mutableStateOf(false)}
    TextButton(onClick={open=!open}){ Text(if(open) "Garanti takibini kapat" else "Garanti takibi") }
    if(!open)return
    var rows by remember(id){mutableStateOf(emptyList<TrackedWarranty>())}
    var query by remember(id){mutableStateOf("")};var filter by remember(id){mutableStateOf("")}
    var loading by remember(id){mutableStateOf(true)};var failed by remember(id){mutableStateOf(false)}
    var reload by remember(id){mutableIntStateOf(0)};var menu by remember(id){mutableStateOf(false)}
    val states=mapOf("" to "Tümü","ACTIVE" to "Aktif","EXPIRING" to "30 gün içinde bitiyor","EXPIRED" to "Süresi doldu","PENDING" to "Henüz başlamadı","UNKNOWN" to "Tarih belirsiz")
    LaunchedEffect(id,reload){loading=true;failed=false
        try{rows=vm.api.trackedWarranties(id)}catch(e:CancellationException){throw e}catch(_:Exception){failed=true}finally{loading=false}
    }
    Column {
        OutlinedTextField(value=query,onValueChange={query=it},label={Text("Kalem, seri veya fiş ara")},singleLine=true)
        Box {TextButton(onClick={menu=true}){Text("Durum: "+states[filter])}
            DropdownMenu(menu,{menu=false}){states.forEach{(k,v)->DropdownMenuItem(text={Text(v)},onClick={filter=k;menu=false})}}}
        when {loading->Text("Garantiler yükleniyor…");failed->{Text("Garantiler yüklenemedi.");TextButton(onClick={reload++}){Text("Tekrar dene")}}
            else->{val visible=rows.filter{it.matches(query,filter)}
                if(visible.isEmpty())Text(if(rows.isEmpty())"Bu müşteri için garanti kaydı yok." else "Bu filtreye uygun garanti yok.")
                visible.forEach{w->
                    Text(w.label,style=MaterialTheme.typography.titleSmall)
                    Text(w.months.toString()+" ay"+(if(w.defaultTerm)" (varsayılan)" else "")+" · "+(states[w.status]?:"Tarih belirsiz")+" · "+w.reference)
                    if(w.start!=null && w.end!=null)Text(w.start+" → "+w.end)
                    if(!w.serial.isNullOrBlank())Text("Seri: "+w.serial)
                    HorizontalDivider()
                }
            }
        }
    }
}
