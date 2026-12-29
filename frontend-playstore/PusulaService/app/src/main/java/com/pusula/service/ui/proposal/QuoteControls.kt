package com.pusula.service.ui.proposal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.pusula.service.data.model.*
import com.pusula.service.data.remote.ApiService
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@HiltViewModel
class QuoteTools
@Inject
constructor(val api: ApiService, val session: com.pusula.service.core.SessionManager) : ViewModel()

data class Choice(val id: Long, val name: String, val price: Double, val sellingFx: FxPrice? = null)

@Composable
fun LaborChoice(pick: (String) -> Unit, vm: QuoteTools = hiltViewModel()) {
    var names by remember { mutableStateOf(emptyList<String>()) }
    var menu by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        try {
            names = vm.api.recentServices()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            /* Manual entry remains available. */
        }
    }
    if (names.isNotEmpty())
        Box {
            TextButton(onClick = { menu = true }) { Text("Önceki hizmetlerden seç") }
            DropdownMenu(menu, { menu = false }) {
                names.forEach { n ->
                    DropdownMenuItem(
                        text = { Text(n) },
                        onClick = {
                            pick(n)
                            menu = false
                        },
                    )
                }
            }
        }
}

@Composable
fun CatalogChoice(
    kind: String,
    title: String,
    pick: (Choice) -> Unit,
    vm: QuoteTools = hiltViewModel(),
) {
    var choices by remember(kind) { mutableStateOf(emptyList<Choice>()) }
    var menu by remember(kind) { mutableStateOf(false) }
    var failure by remember(kind) { mutableStateOf("") }
    var attempt by remember(kind) { mutableIntStateOf(0) }
    LaunchedEffect(kind, attempt) {
        try {
            failure = ""
            choices =
                if (kind == "PART")
                    vm.api.inventory().map { Choice(it.id, it.partName, it.sellPrice ?: 0.0) }
                else
                    vm.api.quoteDevices().map {
                        Choice(it.id, it.brand + " " + it.model, it.sellingPrice ?: 0.0, it.sellingFx)
                    }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failure = "Katalog yüklenemedi."
        }
    }
    Box {
        TextButton(onClick = { if (failure.isEmpty()) menu = true else attempt++ }) {
            Text(
                if (failure.isNotEmpty()) "Kataloğu tekrar yükle"
                else title.ifBlank { "Katalogdan seç" }
            )
        }
        DropdownMenu(menu, { menu = false }) {
            choices.forEach { c ->
                DropdownMenuItem(
                    text = { Text(c.name + (c.sellingFx?.let { " · " + it.display() } ?: "")) },
                    onClick = {
                        pick(c)
                        menu = false
                    },
                )
            }
        }
    }
}

@Composable
fun QuoteUseEditor(
    ticket: FieldTicketDTO,
    line: QuoteLine,
    onSaved: (FieldTicketDTO) -> Unit,
    vm: QuoteTools = hiltViewModel(),
) {
    var qty by remember(ticket.id, line) { mutableStateOf((line.used ?: line.planned).toString()) }
    var serial by remember(ticket.id, line) { mutableStateOf(line.serials.orEmpty()) }
    var free by remember(ticket.id, line) { mutableStateOf(line.covered) }
    var error by remember(ticket.id, line) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().padding(8.dp)) {
        Text(
            (when(line.kind){"DEVICE"->"Cihaz";"PART"->"Parça";else->"İşçilik"})+" · "+line.description +
                " · Planlanan: " +
                line.planned +
                " · Kullanılan: " +
                (line.used?.toString() ?: "Onay bekliyor")
        )
        if (
            ticket.status != "COMPLETED" &&
                ticket.status != "CANCELLED" &&
                ticket.quoteUsageLocked != true
        ) {
            OutlinedTextField(qty, { qty = it }, label = { Text("Kullanılan adet") })
            if (line.kind == "DEVICE")
                OutlinedTextField(
                    serial,
                    { serial = it },
                    label = { Text("Seri numaraları (virgülle, isteğe bağlı)") },
                )
            Row {
                Checkbox(free, { free = it })
                Text("Garanti kapsamında ücretsiz")
            }
            TextButton(
                enabled = !busy && (qty.toIntOrNull() ?: -1) in 0..line.planned,
                onClick = {
                    busy = true
                    scope.launch {
                        try {
                            onSaved(
                                vm.api.confirmQuote(
                                    ticket.id,
                                    line.key,
                                    LineUse(qty.toInt(), serial, free),
                                )
                            )
                            error = ""
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error =
                                "Kaydedilemedi. Adedi, seri numaralarını ve bağlantıyı kontrol edin."
                        } finally {
                            busy = false
                        }
                    }
                },
            ) {
                Text(if (busy) "Kaydediliyor…" else "Kullanımı onayla")
            }
            if (error.isNotBlank()) Text(error)
        }
    }
}

@Composable
fun ManualWarranty(
    ticket: FieldTicketDTO, parts:List<UsedPartDTO>,
    onSaved: (FieldTicketDTO) -> Unit,
    vm: QuoteTools = hiltViewModel(),
) {
    var open by remember(ticket.id) { mutableStateOf(false) }
    var key by
        androidx.compose.runtime.saveable.rememberSaveable(ticket.id) {
            mutableStateOf(java.util.UUID.randomUUID().toString())
        }
    var name by remember { mutableStateOf("") }
    var serial by remember { mutableStateOf("") }
    var months by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("DEVICE") }; var part by remember { mutableStateOf<UsedPartDTO?>(null) }; var picking by remember { mutableStateOf(false) }
    var manufacturer by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    TextButton(onClick = { open = true }) { Text("Parça, cihaz veya işçilik garantisi kaydet") }
    if (open)
        AlertDialog(
            onDismissRequest = { if (!busy) open = false },
            title = { Text("Garanti kaydı") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Garanti fişin tamamlanma tarihinde başlar. Stok ve tahsilat değişmez.")
                    Row {
                        listOf("DEVICE" to "Cihaz","PART" to "Parça","LABOR" to "İşçilik").forEach { (k,label) ->
                            TextButton(onClick={kind=k}){Text(if(kind==k) "✓ $label" else label)}
                        }
                    }
                    if(kind=="PART") Box {
                        TextButton(onClick={picking=true}){Text(part?.partName ?: "Fişte kullanılan parçayı seç")}
                        DropdownMenu(picking,{picking=false}){parts.filter{it.id!=null}.forEach{p->DropdownMenuItem(text={Text(p.partName)},onClick={part=p;picking=false})}}
                    } else OutlinedTextField(name,{name=it},label={Text(if(kind=="LABOR") "Yapılan işçilik" else "Ürün / model")})
                    if (kind!="LABOR") OutlinedTextField(
                        serial,
                        { serial = it },
                        label = { Text("Seri (isteğe bağlı)") },
                    )
                    Row {
                        if (kind!="LABOR") Checkbox(manufacturer, { manufacturer = it })
                        Text(if (kind!="LABOR" && manufacturer) "Üretici garantisi" else "Servis garantisi")
                    }
                    OutlinedTextField(months, { months = it }, label = { Text("Garanti (ay)") })
                    if (error.isNotEmpty()) Text(error)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !busy && (if(kind=="PART") part?.id!=null else name.isNotBlank()) && (months.toIntOrNull() ?: 0) in 1..600,
                    onClick = {
                        busy = true
                        scope.launch {
                            try {
                                val t =
                                    vm.api.recordWarranty(
                                        ticket.id,
                                        key,
                                        WarrantyRequest(
                                            kind, if(kind=="PART") part!!.partName else name,
                                            if(kind=="LABOR") "" else serial,
                                            if (kind!="LABOR" && manufacturer) "MANUFACTURER" else "SERVICE",
                                            months.toInt(), if(kind=="PART") part?.id else null,
                                        ),
                                    )
                                onSaved(t)
                                open = false
                                key = java.util.UUID.randomUUID().toString()
                                name = ""
                                serial = ""
                                months = ""
                                error = ""
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                error =
                                    "Kayıt doğrulanamadı. Bilgileri kontrol edip tekrar deneyin."
                            } finally {
                                busy = false
                            }
                        }
                    },
                ) {
                    Text("Kaydet")
                }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { open = false }) { Text("Vazgeç") }
            },
        )
}

@Composable
fun WarrantyHistory(id: Long, vm: QuoteTools = hiltViewModel()) {
    val session by vm.session.state.collectAsState()
    var history by remember(id) { mutableStateOf(emptyList<ServiceTicketDTO>()) }
    var message by remember(id) { mutableStateOf("Yükleniyor…") }
    var attempt by remember(id) { mutableIntStateOf(0) }
    LaunchedEffect(id, attempt) {
        try {
            history = vm.api.quoteHistory(id)
            message =
                if (history.all { it.warrantyCards.isNullOrEmpty() }) "Kayıtlı garanti yok." else ""
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            message = "Garantiler yüklenemedi."
        }
    }
    Column {
        if (session.isAdmin && session.features["CUSTOMER_MANAGEMENT"]==true) WarrantyTracker(id,vm)
        RetailSales(id,vm)
        Text("Cihaz, parça ve işçilik garantileri")
        if (message.isNotBlank()) Text(message)
        if (message == "Garantiler yüklenemedi.")
            TextButton(onClick = { attempt++ }) { Text("Tekrar dene") }
        history.forEach { t ->
            t.warrantyCards.orEmpty().forEach { w ->
                key(t.id, w.ref) {
                    var confirm by remember { mutableStateOf(false) }
                    var result by remember { mutableStateOf("") }
                    var busy by remember { mutableStateOf(false) }
                    val req = remember { java.util.UUID.randomUUID().toString() }
                    val scope = rememberCoroutineScope()
                    Text(
                        "#" +
                            t.id +
                            " · " +
                            w.description +
                            " · " +
                            (if (w.active) "Aktif" else "Süresi dışında") +
                            " · " +
                            (if (w.provider == "MANUFACTURER") "Üretici" else "Servis") +
                            " · " +
                            w.startDate +
                            " → " +
                            w.endDate +
                            " " +
                            w.serial +
                            " " +
                            w.location.orEmpty()
                    )
                    if (
                        session.isAdmin &&
                            !session.isReadOnly &&
                            w.active &&
                            t.status == "COMPLETED"
                    )
                        TextButton(enabled = !busy, onClick = { confirm = true }) {
                            Text("Garanti servisi aç")
                        }
                    if (result.isNotEmpty()) Text(result)
                    if (confirm)
                        AlertDialog(
                            onDismissRequest = { confirm = false },
                            title = { Text("Garanti servisi") },
                            text = { Text(w.description + " için servis fişi açılsın mı?") },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        confirm = false
                                        busy = true
                                        scope.launch {
                                            try {
                                                val ticket = vm.api.openClaim(t.id, w.ref, req)
                                                result = "Garanti servis fişi: #" + ticket.id
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (e: Exception) {
                                                result = "Servis açılamadı. Tekrar deneyin."
                                            } finally {
                                                busy = false
                                            }
                                        }
                                    }
                                ) {
                                    Text("Fiş aç")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { confirm = false }) { Text("Vazgeç") }
                            },
                        )
                }
            }
        }
    }
}
