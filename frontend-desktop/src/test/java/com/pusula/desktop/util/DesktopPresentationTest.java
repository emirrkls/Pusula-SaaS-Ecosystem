package com.pusula.desktop.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DesktopPresentationTest {
    @Test
    void destructiveActionsAreMatchedAsTurkishWords() {
        assertEquals("İptal et", NotificationService.destructiveAction("Servisi İptal Et"));
        assertEquals("Sil", NotificationService.destructiveAction("Müşteriyi Sil"));
        assertEquals("Geri al", NotificationService.destructiveAction("Ödemeyi Geri Al"));
        assertEquals("Kaldır", NotificationService.destructiveAction("Atamayı Kaldır"));
        assertNull(NotificationService.destructiveAction("Tahsilat"));
        assertNull(NotificationService.destructiveAction("İşe Dönüştür"));
        assertNull(NotificationService.destructiveAction(null));
    }

    @Test
    void settingsAndShellUseTheSameRoleLabels() {
        assertEquals("Yönetici", TableUiHelper.roleLabel("COMPANY_ADMIN"));
        assertEquals("Teknisyen", TableUiHelper.roleLabel("TECHNICIAN"));
        assertEquals("—", TableUiHelper.roleLabel(null));
        assertEquals("Başka rol", TableUiHelper.roleLabel("Başka rol"));
    }
}
