package com.pusula.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pusula.backend.entity.Notification;
import com.pusula.backend.entity.PushDevice;
import com.pusula.backend.entity.PushPlatform;
import com.pusula.backend.entity.PushEnvironment;
import com.pusula.backend.config.ApplePushProperties;
import com.pusula.backend.event.AdminNotificationCreatedEvent;
import com.pusula.backend.repository.NotificationRepository;
import com.pusula.backend.repository.PushDeviceRepository;
import java.util.List;
import java.util.Optional;
import static org.mockito.Mockito.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SupportPushTest {
    @Test void sendsOnlyToOwnerAndSkipsAlreadyReadReplies() throws Exception {
        var notifications=mock(NotificationRepository.class);
        var devices=mock(PushDeviceRepository.class);
        var crypto=mock(PushTokenCrypto.class);
        var gateway=mock(ApnsGateway.class);
        var settings=new ApplePushProperties();settings.setEnabled(true);
        var listener=new AdminPushNotificationListener(notifications,devices,crypto,gateway,settings,new ObjectMapper());
        var n=Notification.builder().id(19L).companyId(8L).userId(42L).title("Destek").message("Yanıt").build();
        n.setReferenceType("SUPPORT_TICKET");n.setReferenceId(99L);
        when(notifications.findByIdAndCompanyIdAndUserId(19L,8L,42L)).thenReturn(Optional.of(n));
        var device=new PushDevice();device.setTokenCiphertext("hidden");device.setEnvironment(PushEnvironment.SANDBOX);
        when(devices.findByCompanyIdAndUserIdAndActiveTrueAndPlatform(8L,42L,PushPlatform.IOS)).thenReturn(List.of(device));
        when(crypto.decrypt("hidden")).thenReturn("local-test-device");
        when(gateway.send(anyString(),any(),anyString())).thenReturn(ApnsDeliveryResult.acceptedResult());
        listener.onNotification(new AdminNotificationCreatedEvent(8L,82L,19L));
        verifyNoInteractions(gateway,devices);
        var event=new AdminNotificationCreatedEvent(8L,42L,19L);
        listener.onNotification(event);
        verify(gateway).send(eq("local-test-device"),eq(PushEnvironment.SANDBOX),contains("\"supportTicketId\":99"));
        n.setRead(true);listener.onNotification(event);
        verifyNoMoreInteractions(gateway);
    }
    @Test void supportPushCannotOpenAServiceOrder() throws Exception {
        var mapper=new ObjectMapper();
        var listener=new AdminPushNotificationListener(null,null,null,null,null,mapper);
        var n=Notification.builder().id(9L).companyId(12L).userId(26L).title("Destek").message("Yanıt").build();
        n.setReferenceType("SUPPORT_TICKET");n.setReferenceId(42L);
        var payload=mapper.readTree(listener.payload(n,3));
        assertEquals(42,payload.get("supportTicketId").asInt());
        assertFalse(payload.has("ticketId"));assertEquals(12,payload.get("companyId").asInt());
        assertEquals("SUPPORT_REPLY",payload.get("type").asText());
        assertEquals(3,payload.at("/aps/badge").asInt());
    }
}
