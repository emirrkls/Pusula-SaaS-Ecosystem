package com.pusula.desktop.controller;

import com.pusula.desktop.dto.*;
import com.pusula.desktop.util.FxPriceField;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DevicePriceFormTest {
    public static class OfflineSale extends CommercialDeviceSalesDialogController {
        @Override public void initialize() {}
    }
    public static class OfflineProposal extends ProposalEditorController {
        @Override public void initialize() {}
    }
    public static class OfflineDevice extends CommercialDeviceDialogController {
        @Override public void initialize() {}
    }

    @Test void editingLoadsOriginalValuesAndChangingCurrencyRequiresANewRate() throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException alreadyRunning) {}
        var task = new FutureTask<Void>(() -> {
            var card = new CommercialDeviceDTO();
            card.setBrand("Örnek"); card.setModel("Test");
            card.setBuyingFx(FxPrice.parse("USD","600","39,125"));
            card.setSellingFx(FxPrice.parse("EUR","870,50","42,125"));
            card.setBuyingPrice(card.getBuyingFx().toTry());
            card.setSellingPrice(card.getSellingFx().toTry());
            for (String name : List.of("commercial_device_dialog","commercial_device_sales_dialog","proposal_editor")) {
                var loader = new FXMLLoader(getClass().getResource("/view/" + name + ".fxml"),
                        ResourceBundle.getBundle("i18n.messages", Locale.forLanguageTag("tr")));
                loader.setControllerFactory(type -> switch (name) {
                    case "proposal_editor" -> new OfflineProposal();
                    case "commercial_device_sales_dialog" -> new OfflineSale();
                    default -> new OfflineDevice();
                });
                Parent root = loader.load();
                new Scene(root); root.applyCss(); root.layout();
                FxPriceField sell;
                if (loader.getController() instanceof OfflineDevice d) {
                    d.setDevice(card);
                    var buy = (FxPriceField)loader.getNamespace().get("txtBuyingPrice");
                    assertEquals("USD",buy.price().currency());
                    assertEquals(new BigDecimal("23475.00"),buy.getRawValue());
                    sell = (FxPriceField)loader.getNamespace().get("txtSellingPrice");
                } else if (loader.getController() instanceof OfflineSale s) {
                    s.setDevice(card);
                    sell = (FxPriceField)loader.getNamespace().get("sellingPriceField");
                } else {
                    sell = (FxPriceField)loader.getNamespace().get("itemPriceField");
                    sell.setPrice(card.getSellingPrice(),card.getSellingFx());
                }
                assertEquals("EUR",sell.price().currency());
                assertEquals(new BigDecimal("36669.81"),sell.getRawValue());
                @SuppressWarnings("unchecked") var picker = (ComboBox<String>)sell.lookup(".combo-box");
                picker.setValue("GBP");
                assertThrows(IllegalArgumentException.class,sell::price);
                picker.setValue("TRY");
                assertEquals(new BigDecimal("870.50"),sell.getRawValue());
                if (loader.getController() instanceof OfflineProposal editor) {
                    @SuppressWarnings("unchecked") var product =
                            (ComboBox<Object>) loader.getNamespace().get("sourceItemComboBox");
                    var catalog = javafx.collections.FXCollections.<Object>observableArrayList(card);
                    product.setItems(catalog.filtered(entry -> entry == card));
                    product.setValue(card);
                    sell.setPrice(card.getSellingPrice(), card.getSellingFx());
                    editor.resetSourceFields("Hizmet");
                    assertNull(product.getValue());
                    assertEquals(1, catalog.size());
                    assertTrue(sell.isEmpty());
                    assertFalse(picker.isVisible());
                    assertEquals("TRY", picker.getValue());
                }
            }
            return null;
        });
        Platform.runLater(task); task.get(25, TimeUnit.SECONDS);
    }
}
