package com.pusula.service.ui.technician

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.RequestQuote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import com.pusula.service.ui.components.AppPrimaryButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.activity.compose.BackHandler
import com.pusula.service.ui.components.AppTopBar
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.pusula.service.core.readOnlyProtected
import com.pusula.service.ui.components.AppDashboardSection
import com.pusula.service.ui.components.AppEmptyState
import com.pusula.service.ui.components.AppGhostCard
import com.pusula.service.ui.components.AppHeroCard
import com.pusula.service.ui.components.AppHeroChip
import com.pusula.service.ui.components.AppIconBadge
import com.pusula.service.ui.components.AppQuickActionTile
import com.pusula.service.ui.components.AppStatusBadge
import com.pusula.service.ui.theme.AccentCyan
import com.pusula.service.ui.theme.AccentOrange
import com.pusula.service.ui.theme.AccentPurple
import com.pusula.service.ui.theme.Info
import com.pusula.service.ui.theme.Spacing
import com.pusula.service.ui.theme.Success
import com.pusula.service.util.safeForComposeText
import com.pusula.service.ui.guide.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TicketDetailScreen(
    ticketId: Long,
    onBack: () -> Unit,
    onOpenBarcode: (Long) -> Unit,
    onOpenCollection: (Long) -> Unit,
    onOpenSignature: (Long) -> Unit,
    onOpenPhotos: (Long) -> Unit,
    onGeneratePdf: () -> Unit,
    viewModel: TicketViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val session by viewModel.sessionManager.state.collectAsState()
    var expanded by remember(ticketId) { mutableStateOf(false) }
    var selectedTechName by remember(ticketId) { mutableStateOf("Teknisyen Seç") }

    LaunchedEffect(ticketId) { viewModel.selectTicket(ticketId) }

    BackHandler(onBack = onBack)

    val ticket = uiState.selectedTicket
    val extra=if(session.isAdmin)1 else 0
    val guideList=rememberGuideListState(mapOf("ticket-customer" to 1,"customer-contact" to 1,"ticket-schedule" to 0,"ticket-parts" to 3+extra,
        "ticket-notes" to 4+extra+uiState.usedParts.size,"ticket-status" to 5+extra+uiState.usedParts.size,
        "ticket-history" to 6+extra+uiState.usedParts.size,"ticket-actions" to 7+extra+uiState.usedParts.size+uiState.ticketTimeline.size+(if(ticket?.invoiceTotal!=null)1 else 0)))
    val pdfLoading = uiState.downloadingServicePdfTicketId == ticketId

    Scaffold(topBar = { AppTopBar(title = "İş Emri Detayı", onBack = onBack) }) { padding ->
        if (ticket == null) {
            Box(modifier = Modifier.fillMaxSize().padding(padding).padding(Spacing.lg), contentAlignment = Alignment.Center) {
                AppEmptyState(
                    title = "İş emri yükleniyor",
                    subtitle = "Detaylar hazırlanıyor...",
                    icon = Icons.Outlined.Build,
                    tint = AccentPurple
                )
            }
            return@Scaffold
        }

        val totalAmount = (ticket.quotePartsTotal ?: 0.0) + uiState.usedParts.sumOf { it.sellingPriceSnapshot * it.quantityUsed }

        LazyColumn(
            state=guideList,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(
                start = Spacing.lg,
                end = Spacing.lg,
                top = Spacing.md,
                bottom = Spacing.xxl
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.xl)
        ) {
            item {
                AppHeroCard(
                    modifier=Modifier.guideTourTarget("ticket-schedule"),
                    eyebrow = "Servis fişi #${ticket.id}",
                    title = ticket.customerName.safeForComposeText("Müşteri"),
                    subtitle = ticket.scheduledDate
                        ?.takeIf { it.isNotBlank() }
                        ?.safeForComposeText()
                        ?.takeIf { it.isNotBlank() }
                        ?.let { "Plan: $it" },
                    badge = ticket.status?.let { translateStatus(it) },
                    extraContent = {
                        if (totalAmount > 0.0) {
                            AppHeroChipMoney(totalAmount)
                        }
                    }
                )
            }

            item {
                AppDashboardSection(title = "Müşteri",modifier=Modifier.guideTourTarget("ticket-customer").guideTourTarget("customer-contact")) {
                    AppGhostCard {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            DetailRow(
                                icon = Icons.Outlined.Person,
                                label = "Ad",
                                value = ticket.customerName.safeForComposeText().ifBlank { "-" }
                            )
                            InteractiveContactRow(
                                icon = Icons.Outlined.Phone,
                                label = "Telefon",
                                value = ticket.customerPhone.safeForComposeText().ifBlank { "-" },
                                onClick = {
                                    val raw = ticket.customerPhone.orEmpty()
                                    if (raw.isNotBlank()) openDialer(context, raw)
                                }
                            )
                            InteractiveContactRow(
                                icon = Icons.Outlined.Home,
                                label = "Adres",
                                value = ticket.customerAddress.safeForComposeText().ifBlank { "-" },
                                onClick = {
                                    val raw = ticket.customerAddress.orEmpty()
                                    if (raw.isNotBlank()) openMapsForAddress(context, raw)
                                }
                            )
                        }
                    }
                }
            }

            item {
                    AppDashboardSection(title = "Servis") {
                        ticket.jobType?.let {Text("İş türü: "+com.pusula.service.ui.maintenance.jobTitle(it))}
                        if(!session.isReadOnly && !LocalGuideTour.current && ticket.status !in listOf("CANCELLED","COMPLETED")) com.pusula.service.ui.maintenance.PlanButton(ticket,viewModel::acceptQuoteUpdate)
                    AppGhostCard {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                AppIconBadge(icon = Icons.Outlined.Description, tint = Info, size = 32.dp, iconSize = 16.dp, cornerRadius = 10.dp)
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Açıklama",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = ticket.description
                                            ?.takeIf { it.isNotBlank() }
                                            ?.safeForComposeText()
                                            ?.takeIf { it.isNotBlank() }
                                            ?: "Açıklama girilmemiş",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Atanan teknisyen",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                AppStatusBadge(
                                    text = ticket.assignedTechnicianName.safeForComposeText("Atanmadı")
                                        .ifBlank { "Atanmadı" },
                                    statusKey = if (ticket.assignedTechnicianName.isNullOrBlank()) "PENDING" else "IN_PROGRESS"
                                )
                            }
                            DetailRow(
                                icon = Icons.Outlined.Description,
                                label = "Notlar",
                                value = ticket.notes.safeForComposeText().ifBlank { "-" }
                            )
                            ticket.technicianPrivateNote?.takeIf { it.isNotBlank() }?.let { privateNote ->
                                DetailRow(
                                    icon = Icons.Outlined.Lock,
                                    label = "Teknisyene Özel Not",
                                    value = privateNote.safeForComposeText()
                                )
                            }
                            DetailRow(
                                icon = Icons.Outlined.Build,
                                label = "Garanti çağrısı",
                                value = if (ticket.isWarrantyCall == true) "Evet" else "Hayır"
                            )
                            DetailRow(
                                icon = Icons.Outlined.Build,
                                label = "Bağlı fiş",
                                value = ticket.parentTicketId?.toString() ?: "-"
                            )
                        }
                    }
                }
            }

            if (session.isAdmin) {
                item {
                    AppDashboardSection(title = "Yönetim") {
                        AppGhostCard {
                            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                                OutlinedTextField(
                                    value = selectedTechName,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Teknisyen Yeniden Ata") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                                    modifier = Modifier
                                        .menuAnchor(type = MenuAnchorType.PrimaryNotEditable)
                                        .fillMaxWidth()
                                )
                                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                    uiState.technicians.forEach { tech ->
                                        DropdownMenuItem(
                                            text = { Text(tech.fullName ?: "Teknisyen #${tech.id}") },
                                            onClick = {
                                                selectedTechName = tech.fullName ?: "Teknisyen #${tech.id}"
                                                expanded = false
                                                viewModel.assignTechnician(ticketId, tech.id)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                AppDashboardSection(
                    title = "Kullanılan Parçalar",
                    modifier=Modifier.guideTourTarget("ticket-parts"),
                    subtitle = if (uiState.usedParts.isEmpty()) null else "${uiState.usedParts.size} kalem"
                ) {
                    if (uiState.usedParts.isEmpty()) {
                        AppEmptyState(
                            title = if(ticket.quoteLines.isNullOrEmpty()) "Henüz parça eklenmemiş" else "Teklif dışında parça eklenmemiş",
                            subtitle = "Barkod taratarak parça ekleyebilirsiniz.",
                            icon = Icons.Outlined.Inventory2,
                            tint = AccentPurple
                        )
                    }
                }
            }
            if(ticket.status=="COMPLETED") item{if(!session.isReadOnly && !LocalGuideTour.current && session.role in listOf("COMPANY_ADMIN","SUPER_ADMIN")) com.pusula.service.ui.proposal.ManualWarranty(ticket,uiState.usedParts,viewModel::acceptQuoteUpdate)}
            items(ticket.quoteLines.orEmpty(),key={"quote-"+it.key}){line->
                if(!session.isReadOnly && !LocalGuideTour.current)com.pusula.service.ui.proposal.QuoteUseEditor(ticket,line,viewModel::acceptQuoteUpdate) else Text(line.description+" × "+line.planned)
            }
            items(uiState.usedParts, key = { it.id ?: it.inventoryId }) { part ->
                AppGhostCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md)
                    ) {
                        AppIconBadge(icon = Icons.Outlined.Inventory2, tint = AccentCyan)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = part.partName,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1
                            )
                            Text(
                                text = "${formatPartQuantity(part.quantityUsed)} ${partUnitLabel(part.unitOfMeasure)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "₺${"%.2f".format(part.sellingPriceSnapshot * part.quantityUsed)}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Success
                        )
                    }
                }
            }

            item {
                var newTechnicianNote by remember(ticketId) { mutableStateOf("") }
                var importantNote by remember(ticketId) { mutableStateOf(false) }
                AppDashboardSection(title = "Teknisyen Notları",modifier=Modifier.guideTourTarget("ticket-notes")) {
                    AppGhostCard {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                            if (uiState.technicianNotes.isEmpty()) {
                                Text(
                                    if (uiState.technicianNotesLoading) "Notlar yükleniyor…" else "Henüz teknisyen notu eklenmemiş.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                uiState.technicianNotes.forEach { note ->
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            note.authorName,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                        if (note.important) Text("Önemli", style = MaterialTheme.typography.labelSmall, color = AccentOrange)
                                        Text(note.content, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                            if (ticket.status != "COMPLETED" && ticket.status != "CANCELLED") {
                                OutlinedTextField(
                                    value = newTechnicianNote,
                                    onValueChange = { newTechnicianNote = it },
                                    label = { Text("Yeni teknisyen notu") },
                                    minLines = 3,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (!session.isAdmin) Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = importantNote, onCheckedChange = { importantNote = it })
                                    Text("Yöneticiye önemli olarak bildir", style = MaterialTheme.typography.bodySmall)
                                }
                                AppPrimaryButton(
                                    text = if (uiState.technicianNoteSaving) "Kaydediliyor…" else "Not Ekle",
                                    onClick = {
                                        viewModel.addTechnicianNote(ticketId, newTechnicianNote, importantNote) {
                                            newTechnicianNote = ""
                                            importantNote = false
                                        }
                                    },
                                    enabled = newTechnicianNote.isNotBlank() && !uiState.technicianNoteSaving,
                                    modifier = Modifier.fillMaxWidth().readOnlyProtected(session.isReadOnly)
                                )
                            }
                        }
                    }
                }
            }

            item {
                AppDashboardSection(title = "Durum ve Kapatma",modifier=Modifier.guideTourTarget("ticket-status")) {
                    AppGhostCard {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                            Text(
                                text = "Mevcut durum: ${ticket.status?.let { translateStatus(it) } ?: "-"}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (ticket.status != "COMPLETED" && ticket.status != "CANCELLED") {
                                var statusExpanded by remember(ticketId, ticket.status) { mutableStateOf(false) }
                                var selectedStatus by remember(ticketId, ticket.status) {
                                    mutableStateOf(ticket.status ?: "IN_PROGRESS")
                                }
                                ExposedDropdownMenuBox(
                                    expanded = statusExpanded,
                                    onExpandedChange = { statusExpanded = it }
                                ) {
                                    OutlinedTextField(
                                        value = translateStatus(selectedStatus),
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text("Durumu güncelle") },
                                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = statusExpanded) },
                                        modifier = Modifier
                                            .menuAnchor(type = MenuAnchorType.PrimaryNotEditable)
                                            .fillMaxWidth()
                                    )
                                    ExposedDropdownMenu(
                                        expanded = statusExpanded,
                                        onDismissRequest = { statusExpanded = false }
                                    ) {
                                        ticketStatusOptions.forEach { (code, label) ->
                                            DropdownMenuItem(
                                                text = { Text(label) },
                                                onClick = {
                                                    selectedStatus = code
                                                    statusExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }
                                AppPrimaryButton(
                                    text = if (uiState.statusUpdating) "Güncelleniyor…" else "Durumu Kaydet",
                                    onClick = { viewModel.updateTicketStatus(ticketId, selectedStatus) },
                                    enabled = !uiState.statusUpdating && selectedStatus != ticket.status,
                                    modifier = Modifier.fillMaxWidth().readOnlyProtected(session.isReadOnly)
                                )
                                OutlinedButton(
                                    onClick = { onOpenCollection(ticketId) },
                                    modifier = Modifier.fillMaxWidth().readOnlyProtected(session.isReadOnly)
                                ) {
                                    Text("Tahsilat ile İşi Kapat")
                                }
                                var showCloseConfirm by remember { mutableStateOf(false) }
                                OutlinedButton(
                                    onClick = { showCloseConfirm = true },
                                    modifier = Modifier.fillMaxWidth().readOnlyProtected(session.isReadOnly)
                                ) {
                                    Text("Garanti Kapsamında Kapat")
                                }
                                if (showCloseConfirm) {
                                    AlertDialog(
                                        onDismissRequest = { showCloseConfirm = false },
                                        title = { Text("İşi kapat") },
                                        text = { Text("Bu fiş garanti kapsamında 0 TL ile kapatılacak. Parça maliyetleri rapora yansımaya devam edecek. Emin misiniz?") },
                                        confirmButton = {
                                            TextButton(onClick = {
                                                showCloseConfirm = false
                                                viewModel.closeTicketWithoutCollection(ticketId)
                                            }) { Text("Kapat") }
                                        },
                                        dismissButton = {
                                            TextButton(onClick = { showCloseConfirm = false }) { Text("Vazgeç") }
                                        }
                                    )
                                }
                            } else {
                                Text(
                                    text = "Bu fiş kapatılmış.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item {
                AppDashboardSection(
                    title = "Fiş Geçmişi",
                    modifier=Modifier.guideTourTarget("ticket-history"),
                    subtitle = if (uiState.ticketTimeline.isEmpty()) null else "${uiState.ticketTimeline.size} kayıt"
                ) {
                    if (uiState.timelineLoading) {
                        CircularProgressIndicator(modifier = Modifier.padding(Spacing.md))
                    } else if (uiState.ticketTimeline.isEmpty()) {
                        AppEmptyState(
                            title = "Henüz kayıt yok",
                            subtitle = "Fiş üzerindeki işlemler burada listelenir.",
                            icon = Icons.Outlined.Description,
                            tint = AccentPurple
                        )
                    }
                }
            }
            items(uiState.ticketTimeline, key = { it.id ?: it.timestamp ?: it.hashCode() }) { log ->
                AppGhostCard {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formatTimelineTimestamp(log.timestamp),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = log.userName ?: "Sistem",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = log.description ?: timelineActionLabel(log.actionType),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (!log.oldValue.isNullOrBlank() || !log.newValue.isNullOrBlank()) {
                            Text(
                                text = listOfNotNull(
                                    log.oldValue?.takeIf { it.isNotBlank() }?.let { "Önce: $it" },
                                    log.newValue?.takeIf { it.isNotBlank() }?.let { "Sonra: $it" }
                                ).joinToString("  →  "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (ticket.invoiceTotal != null) item {
                AppDashboardSection(title = "Ücret ve Tahsilat Özeti") {
                    AppGhostCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Parça toplamı: ₺${"%.2f".format(ticket.partsTotal ?: 0.0)}")
                            Text("Servis / işçilik: ₺${"%.2f".format(ticket.laborFee ?: 0.0)}")
                            if ((ticket.discountAmount ?: 0.0) > 0) {
                                Text("Ara toplam: ₺${"%.2f".format(ticket.invoiceTotal + (ticket.discountAmount ?: 0.0))}")
                                Text("İskonto: −₺${"%.2f".format(ticket.discountAmount)}")
                            }
                            Text("Fiş toplamı: ₺${"%.2f".format(ticket.invoiceTotal)}", fontWeight = FontWeight.Bold)
                            Text("Tahsil edilen: ₺${"%.2f".format(ticket.collectedAmount ?: 0.0)}")
                            if ((ticket.billingPartyAmount ?: 0.0) > 0) Text("${ticket.billingPartyName ?: "Kurum"} carisine: ₺${"%.2f".format(ticket.billingPartyAmount)}")
                            Text("Müşteri carisine: ₺${"%.2f".format(((ticket.outstandingAmount ?: 0.0) - (ticket.billingPartyAmount ?: 0.0)).coerceAtLeast(0.0))}")
                        }
                    }
                }
            }

            item {
                AppDashboardSection(title = "İşlemler",modifier=Modifier.guideTourTarget("ticket-actions")) {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.md)
                        ) {
                            AppQuickActionTile(
                                label = "Barkod",
                                icon = Icons.Outlined.QrCodeScanner,
                                tint = Info,
                                onClick = { onOpenBarcode(ticketId) },
                                modifier = Modifier.weight(1f).readOnlyProtected(session.isReadOnly)
                            )
                            AppQuickActionTile(
                                label = "Tahsilat",
                                icon = Icons.Outlined.RequestQuote,
                                tint = Success,
                                onClick = { onOpenCollection(ticketId) },
                                modifier = Modifier.weight(1f).readOnlyProtected(session.isReadOnly)
                            )
                            AppQuickActionTile(
                                label = "İmza",
                                icon = Icons.Outlined.Build,
                                tint = AccentOrange,
                                onClick = { onOpenSignature(ticketId) },
                                modifier = Modifier.weight(1f).readOnlyProtected(session.isReadOnly)
                            )
                            AppQuickActionTile(
                                label = "Servis Görselleri",
                                icon = Icons.Outlined.PhotoLibrary,
                                tint = Info,
                                onClick = { onOpenPhotos(ticketId) },
                                modifier = Modifier.weight(1f).readOnlyProtected(session.isReadOnly)
                            )
                            AppQuickActionTile(
                                label = if (pdfLoading) "Hazırlanıyor..." else "PDF",
                                icon = Icons.Outlined.PictureAsPdf,
                                tint = AccentPurple,
                                onClick = onGeneratePdf,
                                modifier = Modifier.weight(1f),
                                loading = pdfLoading
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(icon: ImageVector, label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        AppIconBadge(icon = icon, tint = Info, size = 32.dp, iconSize = 16.dp, cornerRadius = 10.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

/**
 * Phone / address: one continuous tap target (icon + texts), subtle shape; value uses primary when active.
 */
@Composable
private fun InteractiveContactRow(
    icon: ImageVector,
    label: String,
    value: String,
    onClick: () -> Unit
) {
    val active = value.isNotBlank() && value != "-"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (active) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(vertical = 4.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        AppIconBadge(
            icon = icon,
            tint = if (active) MaterialTheme.colorScheme.primary else Info,
            size = 32.dp,
            iconSize = 16.dp,
            cornerRadius = 10.dp
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal
            )
        }
    }
}

private fun openDialer(context: Context, rawPhone: String) {
    val normalized = rawPhone.trim()
    if (normalized.isBlank()) return
    val telBody = buildString {
        var seenDigit = false
        normalized.forEach { ch ->
            when {
                ch.isDigit() -> {
                    append(ch)
                    seenDigit = true
                }
                ch == '+' && !seenDigit && isEmpty() -> append(ch)
            }
        }
    }.ifBlank { normalized.filter { it.isDigit() || it == '+' } }
    if (telBody.isBlank()) return
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:$telBody"))
        )
    }
}

private fun openMapsForAddress(context: Context, address: String) {
    val q = address.trim()
    if (q.isBlank()) return
    val uri = Uri.parse(
        "https://www.google.com/maps/search/?api=1&query=" + Uri.encode(q)
    )
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    }
}

@Composable
private fun AppHeroChipMoney(amount: Double) {
    AppHeroChip(text = "Toplam ₺${"%.2f".format(amount)}")
}

private fun translateStatus(status: String): String = when (status.uppercase()) {
    "PENDING" -> "Bekliyor"
    "ASSIGNED" -> "Atandı"
    "IN_PROGRESS" -> "Devam Ediyor"
    "COMPLETED" -> "Tamamlandı"
    "CANCELLED" -> "İptal"
    else -> status
}

private val ticketStatusOptions = listOf(
    "PENDING" to "Bekliyor",
    "ASSIGNED" to "Atandı",
    "IN_PROGRESS" to "Devam Ediyor",
    "COMPLETED" to "Tamamlandı",
    "CANCELLED" to "İptal"
)

private fun timelineActionLabel(actionType: String?): String = when (actionType?.uppercase()) {
    "CREATE" -> "Kayıt oluşturuldu"
    "UPDATE" -> "Güncelleme"
    "DELETE" -> "Silme"
    else -> actionType ?: "İşlem"
}

private fun formatTimelineTimestamp(raw: String?): String {
    if (raw.isNullOrBlank()) return "-"
    return raw.replace('T', ' ').take(16)
}

private fun formatPartQuantity(value: Double): String = java.text.DecimalFormat("0.###").format(value)

private fun partUnitLabel(unit: String?): String = when (unit ?: "ADET") {
    "KG" -> "kg"; "GRAM" -> "gr"; "METRE" -> "m"; "LITRE" -> "lt"; else -> "adet"
}
