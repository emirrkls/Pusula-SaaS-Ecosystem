package com.pusula.desktop.controller;

import com.pusula.desktop.dto.ServiceTicketDTO;
import com.pusula.desktop.dto.ServiceUsedPartDTO;
import com.pusula.desktop.util.ThemeHelper;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

public class TicketPartActionsLayoutTest {
    public static class OfflineController extends TicketDetailsController {
        @Override public void initialize() { configurePartActionColumn(); } // No technician/API requests.
    }
    @Test void actualPartRowShowsAllLabelsInBothThemesEvenWhenSelectedOrDisabled() throws Exception {
        try { Platform.startup(()->Platform.setImplicitExit(false)); } catch (IllegalStateException alreadyRunning) {}
        var task = new FutureTask<Void>(()->{
            try {
                for(boolean dark : List.of(false,true)) for(boolean completed : List.of(false,true))
                    for(boolean selected : List.of(false,true)) {
                    var loader = new FXMLLoader(getClass().getResource("/view/ticket_details.fxml"),
                            ResourceBundle.getBundle("i18n.messages",Locale.forLanguageTag("tr")));
                    loader.setControllerFactory(c -> new OfflineController());
                    loader.load();
                    @SuppressWarnings("unchecked") TableView<ServiceUsedPartDTO> table =
                            (TableView<ServiceUsedPartDTO>) loader.getNamespace().get("partsTable");
                    ((Pane)table.getParent()).getChildren().remove(table);
                    var f=TicketDetailsController.class.getDeclaredField("currentTicket");f.setAccessible(true);
                    var ticket=new ServiceTicketDTO(); ticket.setStatus(completed?"COMPLETED":"ASSIGNED"); f.set(loader.getController(),ticket);
                    var part=new ServiceUsedPartDTO(); part.setId(1L); part.setQuantityUsed(BigDecimal.TEN);
                    table.getItems().setAll(part);
                    if (selected) table.getSelectionModel().select(0);
                    var root=new StackPane(table); var scene=new Scene(root,720,115);
                    ThemeHelper.applyToScene(scene,dark);root.resize(720,115);root.applyCss();root.layout();
                    var box=(HBox)table.lookup(".part-row-actions"); assertNotNull(box);
                    var names=List.of("Azalt","Artır","Diğer");
                    for(int i=0;i<3;i++){
                        var btn=(ButtonBase)box.getChildren().get(i); assertEquals(completed,btn.isDisabled());
                        String expected=names.get(i);
                        var ink=(Text)btn.lookupAll(".text").stream().filter(n->n instanceof Text t&&t.getText().equals(expected)).findFirst().orElseThrow(
                                ()->new AssertionError("Truncated label: "+btn.getText()));
                        var bounds=box.sceneToLocal(ink.localToScene(ink.getLayoutBounds()));
                        assertTrue(bounds.getMinX()>=0 && bounds.getMaxX()<=box.getWidth()+1,btn.getText());
                        var fg=(Color)ink.getFill(); var bg=(Color)btn.getBackground().getFills().get(btn.getBackground().getFills().size()-1).getFill();
                        assertTrue(contrast(fg,bg)>=4.5,btn.getText()+" contrast "+fg+"/"+bg);
                    }
                    assertTrue(box.getWidth() <= ((TableCell<?,?>)box.getParent()).getWidth());
                    if(!completed && selected && Boolean.getBoolean("pusula.part.snapshots")){
                        var image=root.snapshot(null,null);int w=(int)image.getWidth(),h=(int)image.getHeight();
                        var png=new java.awt.image.BufferedImage(w,h,java.awt.image.BufferedImage.TYPE_INT_ARGB);
                        for(int y=0;y<h;y++)for(int x=0;x<w;x++)png.setRGB(x,y,image.getPixelReader().getArgb(x,y));
                        javax.imageio.ImageIO.write(png,"png",new java.io.File("target/part-actions-"+(dark?"dark":"light")+".png"));
                    }
                }
            } finally {ThemeHelper.applyGlobalTheme(false);}
            return null;
        });
        Platform.runLater(task); task.get(45,TimeUnit.SECONDS);
    }
    private static double lum(Color c){return .2126*lin(c.getRed())+.7152*lin(c.getGreen())+.0722*lin(c.getBlue());}
    private static double lin(double x){return x<=.04045?x/12.92:Math.pow((x+.055)/1.055,2.4);}
    private static double contrast(Color a,Color b){double x=lum(a),y=lum(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
}
