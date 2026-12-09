package com.pusula.service.ui.maintenance

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.pusula.service.data.model.*
import com.pusula.service.ui.proposal.QuoteTools
import java.time.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val kinds=linkedMapOf("INSTALLATION" to "Montaj","MAINTENANCE" to "Bakım","REPAIR" to "Arıza","SURVEY" to "Keşif","OTHER" to "Diğer")
internal fun jobTitle(code:String)=kinds[code]?:"Belirtilmemiş"
private fun today()=LocalDate.now(ZoneId.of("Europe/Istanbul"))
@Composable private fun Menu(title:String, choices:List<Pair<String,String>>,select:(String)->Unit){
    var expanded by remember { mutableStateOf(false) }
    Box { OutlinedButton(onClick={expanded=true}){Text(title)}
        DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){choices.forEach{(key,label)->DropdownMenuItem(text={Text(label)},onClick={select(key);expanded=false})}} }
}
@Composable fun JobPicker(value:String,select:(String)->Unit)=Menu("İş türü: "+(kinds[value]?:"Seçin"),kinds.toList(),select)
@Composable private fun DateChoice(day:LocalDate,select:(LocalDate)->Unit){
    val ctx=LocalContext.current
    OutlinedButton(onClick={DatePickerDialog(ctx,{_,y,m,d->select(LocalDate.of(y,m+1,d))},day.year,day.monthValue-1,day.dayOfMonth).show()}){Text("Tarih: "+day)}
}
@Composable fun PlanButton(ticket:FieldTicketDTO,saved:(FieldTicketDTO)->Unit){
    var open by remember(ticket.id){mutableStateOf(false)}
    TextButton(onClick={open=true}){Text("İş türü ve sonraki bakım")}
    if(open) PlanEditor(ticket,{open=false},{open=false;saved(it)})
}
@Composable private fun PlanEditor(t:FieldTicketDTO,close:()->Unit,saved:(FieldTicketDTO)->Unit,vm:QuoteTools=hiltViewModel()){
    var kind by remember{mutableStateOf(t.jobType?:"OTHER")}
    var unit by remember{mutableStateOf(t.equipmentId?:0L)}
    var label by remember{mutableStateOf("")}
    var enabled by remember{mutableStateOf(t.nextMaintenanceDate!=null)}
    var date by remember{mutableStateOf(t.nextMaintenanceDate?.let{LocalDate.parse(it)}?:today().plusMonths(6))}
    var lead by remember{mutableStateOf((t.maintenanceLeadDays?:7).toString())}
    var units by remember{mutableStateOf(emptyList<MaintUnit>())}
    var error by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)};var ready by remember{mutableStateOf(false)};var refresh by remember{mutableIntStateOf(0)}
    val scope=rememberCoroutineScope();val eligible=kind=="INSTALLATION"||kind=="MAINTENANCE"
    LaunchedEffect(t.id,refresh){try{units=vm.api.maintUnits(t.id);ready=true;error=""}catch(e:CancellationException){throw e}catch(e:Exception){error="Cihazlar yüklenemedi."}}
    AlertDialog(onDismissRequest={if(!busy)close()},title={Text("İş ve bakım planı")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
        JobPicker(kind){kind=it}
        if(eligible){
            Menu(units.find{it.id==unit}?.label?:if(unit<0)"Yeni cihaz" else "Cihaz seç",listOf("0" to "Seçilmedi")+units.map{it.id.toString() to it.label}+listOf("-1" to "Yeni cihaz")){unit=it.toLong()}
            if(unit<0)OutlinedTextField(label,{label=it},label={Text("Cihaz adı ve konumu")})
            Row {Checkbox(checked=enabled,onCheckedChange={enabled=it});Text("Sonraki bakımı planla")}
            if(enabled){DateChoice(date){date=it};Row{listOf(3,6,12).forEach{m->TextButton(onClick={date=today().plusMonths(m.toLong())}){Text("+$m ay")}}}
                OutlinedTextField(lead,{lead=it.filter(Char::isDigit).take(3)},label={Text("Kaç gün önce ofise bildirilsin?")})
                Text("Hatırlatma fiş tamamlanınca etkinleşir; müşteriye mesaj gitmez.")}
        }
        if(error.isNotBlank())Text(error);if(!ready)TextButton(onClick={refresh++}){Text("Cihaz listesini yenile")}
    }},confirmButton={TextButton(enabled=ready&&!busy&&(!eligible||((unit>=0L||label.isNotBlank())&&(!enabled||(unit!=0L&&date>today()&&lead.toIntOrNull() in 0..365)))),onClick={busy=true;scope.launch{try{
        val updated=vm.api.maintPlan(t.id,MaintPlan(kind,unit.takeIf{eligible&&it>0},label.takeIf{eligible&&unit<0},date.toString().takeIf{eligible&&enabled},lead.toIntOrNull()?.takeIf{eligible&&enabled}));saved(updated)
    }catch(e:CancellationException){throw e}catch(e:Exception){error="Plan kaydedilemedi. Cihaz adını ve tarihleri kontrol edin."}finally{busy=false}}}){Text("Kaydet")}},dismissButton={TextButton(onClick=close,enabled=!busy){Text("Kapat")}})
}
@Composable fun Office(readOnly:Boolean,vm:QuoteTools=hiltViewModel()){
    var rows by remember{mutableStateOf(emptyList<MaintUnit>())};var refresh by remember{mutableIntStateOf(0)}
    var adding by remember{mutableStateOf(false)}
    var selected by remember{mutableStateOf<MaintUnit?>(null)};var error by remember{mutableStateOf("")}
    LaunchedEffect(refresh){try{rows=vm.api.maintenanceOffice();error=""}catch(e:CancellationException){throw e}catch(e:Exception){error="Bakımlar yüklenemedi."}}
    LazyColumn(Modifier.fillMaxSize().padding(16.dp)){item{if(!readOnly)Button(onClick={adding=true}){Text("Manuel bakım planla")};TextButton(onClick={refresh++}){Text("Bakımları yenile")};if(error.isNotEmpty())Text(error) else if(rows.isEmpty())Text("Henüz bakım kaydı yok.")}
        items(rows,key={it.id}){r->
            val state=r.bookedTicketId?.let{"Randevulu #$it"}?:when(r.status){"OVERDUE"->"Gecikmiş";"UPCOMING"->"Aranacak";else->"Planlandı"}
            ListItem(headlineContent={Text(r.customerName.orEmpty()+" · "+r.label)},supportingContent={Text(r.dueDate.orEmpty()+" · "+state)},trailingContent={if(!readOnly&&r.bookedTicketId==null)TextButton(onClick={selected=r}){Text("Planla")}});HorizontalDivider()
        }}
    if(adding&&!readOnly) ManualOfficePlan(vm,{adding=false},{adding=false;refresh++})
    selected?.let{r->OfficeAction(r,{selected=null},{selected=null;refresh++},vm)}
}
@Composable private fun ManualOfficePlan(vm:QuoteTools,close:()->Unit,done:()->Unit){
    var customers by remember{mutableStateOf(emptyList<CustomerDTO>())};var customer by remember{mutableStateOf<Long?>(null)}
    var units by remember{mutableStateOf(emptyList<MaintUnit>())};var unit by remember{mutableStateOf<Long?>(null)}
    var query by remember{mutableStateOf("")};var name by remember{mutableStateOf("")};var lead by remember{mutableStateOf("7")}
    var day by remember{mutableStateOf(today().plusDays(1))};var loaded by remember{mutableStateOf<Long?>(null)}
    var error by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)};var retry by remember{mutableIntStateOf(0)}
    val scope=rememberCoroutineScope()
    LaunchedEffect(retry){try{customers=vm.api.customers()}catch(e:CancellationException){throw e}catch(e:Exception){error="Müşteriler yüklenemedi."}}
    LaunchedEffect(customer,retry){unit=null;name="";units=emptyList();loaded=null;customer?.let{id->try{units=vm.api.customerUnits(id);loaded=id;error=""}catch(e:CancellationException){throw e}catch(e:Exception){error="Cihazlar yüklenemedi."}}}
    AlertDialog(onDismissRequest={if(!busy)close()},title={Text("Manuel bakım planla")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
        OutlinedTextField(query,{query=it},label={Text("Müşteri ara")})
        Menu(customers.find{it.id==customer}?.name?:"Müşteri seç",customers.filter{it.id!=null&&it.name.contains(query,true)}.map{it.id.toString() to it.name}){customer=it.toLong()}
        if(loaded!=null&&loaded==customer){Menu(units.find{it.id==unit}?.label?:"Yeni cihaz",listOf("" to "Yeni cihaz")+units.filter{it.dueDate==null}.map{it.id.toString() to it.label}){unit=it.toLongOrNull()}
            if(unit==null)OutlinedTextField(name,{name=it},label={Text("Cihaz adı ve konumu")})
            if(units.any{it.dueDate!=null})Text("Mevcut planları bakım takviminden erteleyebilirsiniz.")}
        DateChoice(day){day=it};OutlinedTextField(lead,{lead=it.filter(Char::isDigit).take(3)},label={Text("Kaç gün önce ofise bildirilsin?")})
        Text("Servis fişi açılmaz. Randevuyu ofis müşteriyle görüştükten sonra oluşturur.")
        if(error.isNotEmpty()){Text(error);TextButton(onClick={retry++}){Text("Bilgileri yenile")}}
    }},confirmButton={TextButton(enabled=!busy&&customer!=null&&loaded==customer&&day>today()&&lead.toIntOrNull() in 0..365&&(unit!=null||name.isNotBlank()),onClick={
        val id=customer?:return@TextButton;val plan=ManualMaintenance(id,unit,name.takeIf{unit==null},day.toString(),lead.toInt())
        busy=true;scope.launch{try{vm.api.manualMaintenance(plan);done()}catch(e:CancellationException){throw e}catch(e:Exception){error="Plan kaydedilemedi. Mevcut planı, cihazı ve tarihi kontrol edin."}finally{busy=false}}
    }){Text(if(busy)"Kaydediliyor…" else "Planı kaydet")}},dismissButton={TextButton(enabled=!busy,onClick=close){Text("Kapat")}})
}
@Composable private fun OfficeAction(r:MaintUnit,close:()->Unit,done:()->Unit,vm:QuoteTools){
    var book by remember{mutableStateOf(true)};var day by remember{mutableStateOf(today().plusDays(1))}
    var time by remember{mutableStateOf(LocalTime.of(9,0))};var error by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope();val ctx=LocalContext.current
    AlertDialog(onDismissRequest={if(!busy)close()},title={Text(r.label)},text={Column{
        r.customerPhone?.takeIf{it.isNotBlank()}?.let{androidx.compose.foundation.text.selection.SelectionContainer{Text("Telefon: "+it)}}
        Menu(if(book)"Randevu oluştur" else "Bakımı ertele",listOf("book" to "Randevu oluştur","postpone" to "Bakımı ertele")){book=it=="book"}
        DateChoice(day){day=it};if(book)OutlinedButton(onClick={TimePickerDialog(ctx,{_,h,m->time=LocalTime.of(h,m)},time.hour,time.minute,true).show()}){Text("Saat: "+time)}
        if(error.isNotEmpty())Text(error)
    }},confirmButton={TextButton(enabled=!busy,onClick={busy=true;scope.launch{try{
        vm.api.maintChange(r.id,if(book)"book" else "postpone",MaintChange(r.revision,r.sourceTicketId,day.toString().takeUnless{book},day.atTime(time).toString().takeIf{book}));done()
    }catch(e:CancellationException){throw e}catch(e:Exception){error="İşlem tamamlanamadı. Tarihi kontrol edin veya listeyi yenileyin."}finally{busy=false}}}){Text(if(book)"Müşteriyle anlaşıldı, iş emri aç" else "Ertele")}},dismissButton={TextButton(enabled=!busy,onClick=close){Text("Kapat")}})
}
