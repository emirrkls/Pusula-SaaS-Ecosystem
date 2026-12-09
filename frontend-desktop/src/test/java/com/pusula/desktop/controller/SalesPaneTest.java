package com.pusula.desktop.controller;

import java.util.*;
import java.util.concurrent.*;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SalesPaneTest {
    public static class Offline extends CommercialDeviceViewController {
        public void initialize(){setupSaleKinds();}
        @Override void loadParts(){} // FXML test never calls a real catalog.
    }
    @Test void changingTypeSwitchesVisibleCatalogAndExposesPartSearch() throws Exception{
        try{Platform.startup(()->Platform.setImplicitExit(false));}catch(IllegalStateException alreadyStarted){}
        var test=new FutureTask<Void>(()->{
            var loader=new FXMLLoader(getClass().getResource("/view/commercial_device_view.fxml"),ResourceBundle.getBundle("i18n.messages",Locale.forLanguageTag("tr")));
            loader.setControllerFactory(c->new Offline());VBox root=loader.load();new Scene(root);
            @SuppressWarnings("unchecked") var kind=(ComboBox<String>)loader.getNamespace().get("saleKind");
            var devices=(VBox)loader.getNamespace().get("devicePane");var parts=(VBox)loader.getNamespace().get("partsPane");
            assertTrue(devices.isManaged());assertFalse(parts.isVisible());kind.setValue("Yedek parça");
            assertTrue(parts.isVisible());assertTrue(parts.isManaged());assertFalse(devices.isManaged());assertNotNull(parts.lookup("#partQuery"));
            kind.setValue("Cihaz");assertTrue(devices.isVisible());assertFalse(parts.isManaged());return null;
        });Platform.runLater(test);test.get(15,TimeUnit.SECONDS);
    }
}
