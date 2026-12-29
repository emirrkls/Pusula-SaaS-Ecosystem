package com.pusula.service.ui.proposal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.pusula.service.data.model.*
import kotlinx.coroutines.CancellationException

internal fun RetailProduct.matchesSale(kind:String,q:String)=this.kind==kind && label.contains(q.trim(),ignoreCase=true)
@Composable internal fun SaleKinds(value:String,set:(String)->Unit){
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){listOf("DEVICE" to "Cihaz","PART" to "Yedek parça").forEach{(k,n)->FilterChip(selected=value==k,onClick={set(k)},label={Text(n)})}}
}
@Composable fun SaleEntry(vm:QuoteTools=hiltViewModel()){
    val session by vm.session.state.collectAsState()
    if((!session.isAdmin && !session.isTechnician)||session.isReadOnly||session.features["COMMERCIAL_DEVICES"]!=true)return
    var kind by remember{mutableStateOf(if(session.isTechnician)"PART" else "DEVICE")}
    var products by remember{mutableStateOf(emptyList<RetailProduct>())};var customers by remember{mutableStateOf(emptyList<CustomerDTO>())}
    var customerStep by remember{mutableStateOf(false)};var buyer by remember{mutableStateOf<Long?>(null)}
    var preset by remember{mutableStateOf<RetailProduct?>(null)};var query by remember{mutableStateOf("")}
    var refresh by remember{mutableIntStateOf(0)};var error by remember{mutableStateOf("")}
    LaunchedEffect(refresh){try{customers=vm.api.saleBuyers();products=vm.api.retailCatalog();error=""}catch(e:CancellationException){throw e}catch(e:Exception){error="Satış bilgileri yüklenemedi."}}
    LazyColumn(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
        item{
            if(error.isNotEmpty()){Text(error);TextButton(onClick={refresh++}){Text("Tekrar dene")}}
            if(customerStep){TextButton(onClick={customerStep=false;preset=null;query=""}){Text("Ürün seçimine dön")}}
            else {
                if(session.isAdmin)SaleKinds(kind){kind=it;query=""}
                if(session.isAdmin && kind=="DEVICE") DevicePriceManager(vm) { refresh++ }
                Button(onClick={customerStep=true;preset=null;query=""}){Text("Müşteriden başlayarak satış yap")}
            }
            OutlinedTextField(query,{query=it},singleLine=true,label={Text(if(customerStep)"Müşteri ara" else if(kind=="PART")"Yedek parça ara" else "Cihaz ara")})
        }
        if(customerStep){val visible=customers.filter{it.name.contains(query.trim(),true)}
            if(visible.isEmpty())item{Text("Müşteri bulunamadı.")}
            items(visible){c->TextButton(onClick={buyer=c.id}){Text(c.name)}}}
        else {val visible=products.filter{it.matchesSale(kind,query)}
            if(visible.isEmpty())item{Text("Eşleşen ürün bulunamadı.")}
            items(visible){p->TextButton(onClick={preset=p;customerStep=true;query=""}){Text(p.label+" · "+p.priceLabel()+" · Stok: "+p.stock)}}}
    }
    buyer?.let{RetailSales(it,vm,kind,preset){buyer=null;refresh++}}
}
@Composable fun FieldStock(vm:QuoteTools=hiltViewModel()){
    var rows by remember{mutableStateOf(emptyList<InventoryItemDTO>())};var query by remember{mutableStateOf("")}
    var refresh by remember{mutableIntStateOf(0)};var error by remember{mutableStateOf("")}
    LaunchedEffect(refresh){try{rows=vm.api.inventory();error=""}catch(e:CancellationException){throw e}catch(e:Exception){error="Stok yüklenemedi."}}
    LazyColumn(Modifier.padding(16.dp)){item{OutlinedTextField(query,{query=it},label={Text("Parça adı veya barkod")});TextButton(onClick={refresh++}){Text("Yenile")};if(error.isNotEmpty())Text(error)}
        val visible=rows.filter{it.partName.contains(query,true)||it.barcode?.contains(query)==true}
        if(visible.isEmpty()&&error.isEmpty())item{Text("Gösterilecek stok yok.")}
        items(visible){p->ListItem(headlineContent={Text(p.partName)},supportingContent={Text("Stok: "+p.quantity+" · Satış: "+(p.sellPrice?.let{"$it TL"}?:"Belirtilmedi"))})}}
}
