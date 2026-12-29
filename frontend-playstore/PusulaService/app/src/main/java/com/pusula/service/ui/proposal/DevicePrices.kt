package com.pusula.service.ui.proposal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pusula.service.data.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun DevicePriceInput(title: String, draft: PriceDraft, change: (PriceDraft) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val decimal = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(draft.amount, { change(draft.copy(amount = it)) }, Modifier.weight(1f),
            label = { Text(title) }, keyboardOptions = decimal, singleLine = true)
        Box {
            TextButton(onClick = { expanded = true }) { Text(draft.currency + " ▾") }
            DropdownMenu(expanded, { expanded = false }) {
                PriceDraft.codes.forEach { code ->
                    DropdownMenuItem(text = { Text(code) }, onClick = {
                        if (code != draft.currency) change(draft.copy(currency = code, rate = ""))
                        expanded = false
                    })
                }
            }
        }
    }
    if (draft.currency != "TRY") {
        OutlinedTextField(draft.rate, { change(draft.copy(rate = it)) }, Modifier.fillMaxWidth(),
            label = { Text("1 " + draft.currency + " kaç TL?") }, keyboardOptions = decimal, singleLine = true)
        Text(draft.parse()?.let { "TL karşılığı: " + it.lira().toPlainString() + " ₺" }
            ?: "Geçerli tutar ve pozitif kur girin (en fazla 6 ondalık).",
            style = MaterialTheme.typography.bodySmall)
    } else if (draft.amount.isNotBlank() && draft.parse() == null) {
        Text("Geçerli bir tutar girin (en fazla 2 ondalık).", color = MaterialTheme.colorScheme.error)
    }
}

@Composable
internal fun DevicePriceManager(vm: QuoteTools, onSaved: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text("Cihaz alış ve satış fiyatları") }
    if (!open) return
    var devices by remember { mutableStateOf<List<QuoteDevice>?>(null) }
    var current by remember { mutableStateOf<QuoteDevice?>(null) }
    var search by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        try { devices = vm.api.quoteDevices() }
        catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { message = "Cihazlar yüklenemedi. Lütfen tekrar açın." }
    }
    val device = current
    var buy by remember(device) { mutableStateOf(PriceDraft.from(device?.buyingFx, device?.buyingPrice)) }
    var sell by remember(device) { mutableStateOf(PriceDraft.from(device?.sellingFx, device?.sellingPrice?.toBigDecimal())) }
    AlertDialog(
        onDismissRequest = { if (!busy) open = false },
        title = { Text(if (device == null) "Cihaz fiyatları" else device.brand + " " + device.model) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.error)
                if (device == null) {
                    OutlinedTextField(search, { search = it }, label = { Text("Marka veya model") }, singleLine = true)
                    if (devices == null && message.isBlank()) CircularProgressIndicator()
                    val results = devices.orEmpty().filter { (it.brand + " " + it.model).contains(search.trim(), true) }
                    if (devices != null && results.isEmpty()) Text("Cihaz bulunamadı.")
                    LazyColumn(Modifier.heightIn(max = 330.dp)) {
                        items(results, key = { it.id }) { row ->
                            TextButton(onClick = { current = row }) { Text(row.brand + " " + row.model) }
                        }
                    }
                } else Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DevicePriceInput("Alış fiyatı", buy) { if (!busy) buy = it }
                    DevicePriceInput("Satış fiyatı", sell) { if (!busy) sell = it }
                    Text("Değişiklikler daha önce kaydedilen teklifleri etkilemez.")
                }
            }
        },
        confirmButton = {
            if (device != null) TextButton(enabled = !busy && buy.parse() != null && sell.parse() != null,
                onClick = {
                    val prices = DevicePriceChange(buy.parse() ?: return@TextButton, sell.parse() ?: return@TextButton)
                    busy = true
                    scope.launch {
                        try {
                            vm.api.updateDevicePrices(device.id, prices)
                            open = false
                            onSaved()
                        } catch (cancel: CancellationException) { throw cancel }
                        catch (_: Exception) { message = "Fiyatlar kaydedilemedi. Tekrar deneyin." }
                        finally { busy = false }
                    }
                }) { Text(if (busy) "Kaydediliyor…" else "Kaydet") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = {
            if (device == null) open = false else { current = null; message = "" }
        }) { Text(if (device == null) "Kapat" else "Geri") } }
    )
}
