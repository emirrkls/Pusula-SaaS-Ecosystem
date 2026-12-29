package com.pusula.service.ui.proposal
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pusula.service.data.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

@Composable
fun RetailSales(id:Long, vm:QuoteTools,initialKind:String="DEVICE",initial:RetailProduct?=null,directClose:(()->Unit)?=null){
    val session by vm.session.state.collectAsState()
    if ((!session.isAdmin && !session.isTechnician) || session.isReadOnly || session.features["COMMERCIAL_DEVICES"]!=true) return
    var open by remember(id){mutableStateOf(directClose!=null)}
    val close={open=false;directClose?.invoke();Unit}
    if(directClose==null) TextButton(onClick={open=true}){Text("Satış")}
    if(!open) return
    val prefs=LocalContext.current.getSharedPreferences("retail_attempts",0)
    val pref=if(session.isTechnician){
        val actor=com.pusula.service.data.model.guide.GuideIdentity.scope(session.token,session.companyId)?:return
        "tech-sale-$actor-$id"
    }else "sale-"+session.companyId+"-"+id
    val scope=rememberCoroutineScope()
    var products by remember{mutableStateOf(emptyList<RetailProduct>())}
    var history by remember{mutableStateOf(emptyList<RetailReceipt>())}
    var kind by remember{mutableStateOf(if(session.isTechnician)"PART" else initialKind)}
    var search by remember{mutableStateOf("")}
    var selected by remember{mutableStateOf(initial)}
    val cart=remember{mutableStateListOf<RetailLine>()}
    var serial by remember{mutableStateOf("")};var qty by remember{mutableStateOf("1")};var months by remember{mutableStateOf("")}
    var manufacturer by remember{mutableStateOf(false)};var install by remember{mutableStateOf(false)}
    var payment by remember{mutableStateOf("CASH")};var busy by remember{mutableStateOf(false)}
    var ready by remember{mutableStateOf(false)};var attempt by remember{mutableIntStateOf(0)}
    var menu by remember{mutableStateOf(false)};var msg by remember{mutableStateOf("")}
    var receipt by remember{mutableStateOf<RetailReceipt?>(null)}
    LaunchedEffect(id,attempt){
        try{history=vm.api.retailHistory(id);receipt=history.firstOrNull{it.requestKey.equals(prefs.getString(pref,null),true)}
            products=vm.api.retailCatalog();ready=true;msg=""
        }catch(e:CancellationException){throw e}catch(e:Exception){msg="Satış bilgileri alınamadı."}
    }
    AlertDialog(onDismissRequest={if(!busy)close()}, title={Text("Satış")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
            if(receipt!=null){Text("Satış #"+receipt!!.id+" kaydedildi.");TextButton(onClick={prefs.edit().remove(pref).apply();receipt=null;cart.clear();install=false;attempt++}){Text("Yeni satış")}}
            else if(ready && !busy){
                if(!session.isTechnician) SaleKinds(kind){kind=it;selected=null;search=""}
                OutlinedTextField(search,{search=it;if(selected?.matchesSale(kind,it)!=true)selected=null},singleLine=true,label={Text(if(kind=="PART")"Yedek parça ara" else "Cihaz ara")})
                val visible=products.filter{it.matchesSale(kind,search)}
                if(visible.isEmpty())Text("Eşleşen ürün bulunamadı.")
                Box{TextButton(onClick={menu=true}){Text(selected?.let { it.label + " · " + it.priceLabel() } ?: "Katalogdan ürün seç")};DropdownMenu(menu,{menu=false}){visible.forEach{p->DropdownMenuItem(text={Text(p.label+" · "+p.priceLabel())},onClick={selected=p;menu=false})}}}
                OutlinedTextField(qty,{qty=it},label={Text("Miktar")});OutlinedTextField(serial,{serial=it},label={Text("Seri (isteğe bağlı)")})
                OutlinedTextField(months,{months=it},label={Text("Garanti (ay)")})
                if((months.toIntOrNull()?:0)>0) Row{Checkbox(manufacturer,{manufacturer=it});Text(if(manufacturer)"Üretici garantisi" else "Servis garantisi")}
                TextButton(onClick={val p=selected;val q=qty.replace(',','.').toBigDecimalOrNull();val m=months.ifBlank{"0"}.toIntOrNull()
                    if(p!=null && q!=null && q.signum()>0 && m!=null && m in 0..600){cart.add(RetailLine(p.kind,p.id,q,p.price,serial,m,if(m==0)null else if(manufacturer)"MANUFACTURER" else "SERVICE"));qty="1";serial="";months="";msg=""}else msg="Ürün, miktar ve süreyi kontrol edin."
                }){Text("Sepete ekle")}
                cart.forEachIndexed{n,l-> Row{Text((products.firstOrNull{it.kind==l.kind && it.id==l.productId}?.label ?: l.kind)+" × "+l.quantity,Modifier.weight(1f));TextButton(onClick={cart.removeAt(n)}){Text("Sil")}}}
                Text("Toplam: "+cart.fold(BigDecimal.ZERO){acc,l->acc+(l.quantity*l.expectedUnitPrice).setScale(2,RoundingMode.HALF_UP)}+" TL")
                Row{listOf("CASH" to "Nakit","CREDIT_CARD" to "Kart","CURRENT_ACCOUNT" to "Cari").forEach{(code,label)->TextButton(onClick={payment=code}){Text(if(payment==code)"✓ "+label else label)}}}
                if(!session.isTechnician)Row{Checkbox(install,{install=it});Text("Ayrıca montaj fişi aç")}
            }
            if(msg.isNotEmpty()){Text(msg);TextButton(enabled=!busy,onClick={attempt++}){Text("Bilgileri yenile")}}
            if(history.isNotEmpty())Text("Satışlar ve ürün garantileri")
            history.forEach{r->Text("#"+r.id+" · "+r.saleDate+" · "+r.total+" TL"+(r.installationTicketId?.let{" · Montaj #"+it} ?: ""));r.lines.forEachIndexed{index,l->Text(l.label+" × "+l.quantity+(l.serial?.takeIf{it.isNotEmpty()}?.let{" · "+it} ?: "")+(l.warrantyEnd?.let{" · "+(if(l.provider=="MANUFACTURER") "Üretici" else "Servis")+" garantisi: "+it} ?: ""));if(l.warrantyActive && !session.isTechnician)TextButton(enabled=!busy,onClick={busy=true;scope.launch{try{val claim=vm.api.retailClaim(r.id,index,UUID.randomUUID().toString());msg="Garanti servisi #"+claim.ticketId}catch(e:CancellationException){throw e}catch(e:Exception){msg="Garanti servisi açılamadı."}finally{busy=false}}}){Text("Garanti servisi aç")}}}
        }
    },confirmButton={TextButton(enabled=ready && receipt==null && cart.isNotEmpty() && !busy,onClick={
        if(!busy){busy=true;val key=prefs.getString(pref,null) ?: UUID.randomUUID().toString()
        val order=RetailOrder(id,payment,install,cart.toList())
        scope.launch{try{check(prefs.edit().putString(pref,key).commit());val r=vm.api.retailSell(key,order);receipt=r;history=listOf(r)+history.filterNot{it.id==r.id};cart.clear();msg=""}
            catch(e:CancellationException){throw e}catch(e:Exception){msg="Satış doğrulanamadı. Bilgileri yenileyip aynı işlemi tekrar deneyin."}finally{busy=false}}}
    }){Text(if(busy)"Kaydediliyor…" else "Satışı tamamla")}},dismissButton={TextButton(enabled=!busy,onClick=close){Text("Kapat")}})
}
