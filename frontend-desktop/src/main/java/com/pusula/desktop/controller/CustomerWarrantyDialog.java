package com.pusula.desktop.controller;
import com.pusula.desktop.api.RetailApi;
import com.pusula.desktop.api.RetailApi.WarrantyRow;
import com.pusula.desktop.network.RetrofitClient;
import com.pusula.desktop.util.SessionManager;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Window;
import retrofit2.*;
import java.util.*;

final class CustomerWarrantyDialog {
    static void open(Window owner,Long customer){
        var dialog=new Dialog<Void>();dialog.initOwner(owner);dialog.setTitle("Garanti takibi");
        var rows=FXCollections.<WarrantyRow>observableArrayList();var shown=new FilteredList<>(rows);
        var search=new TextField();search.setPromptText("Kalem, seri veya fiş ara");
        var status=new ComboBox<String>();status.getItems().add("Tümü");
        for(var s:List.of("ACTIVE","EXPIRING","EXPIRED","PENDING","UNKNOWN"))status.getItems().add(WarrantyRow.stateLabel(s));status.getSelectionModel().selectFirst();
        Runnable filter=()->shown.setPredicate(w->(status.getSelectionModel().getSelectedIndex()==0||WarrantyRow.stateLabel(w.status()).equals(status.getValue()))&&w.display().toLowerCase(Locale.forLanguageTag("tr")).contains(search.getText().toLowerCase(Locale.forLanguageTag("tr"))));
        search.textProperty().addListener((o,x,y)->filter.run());status.setOnAction(e->filter.run());
        var list=new ListView<>(shown);list.setPlaceholder(new Label("Gösterilecek garanti yok."));list.setCellFactory(v->new ListCell<>(){protected void updateItem(WarrantyRow w,boolean empty){super.updateItem(w,empty);setText(empty||w==null?null:w.display());setWrapText(true);}});
        var msg=new Label();var retry=new Button("Yenile");var pane=new VBox(8,new HBox(8,search,status,retry),msg,list);
        dialog.getDialogPane().setContent(pane);dialog.getDialogPane().setPrefSize(760,440);dialog.setResizable(true);dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        var api=RetrofitClient.getClient().create(RetailApi.class);String session=SessionManager.getToken();
        retry.setOnAction(e->{if(!Objects.equals(session,SessionManager.getToken())){dialog.close();return;}
            msg.setText("Garantiler yükleniyor…");retry.setDisable(true);
            api.warranties(customer).enqueue(new Callback<>() {
                public void onResponse(Call<List<WarrantyRow>> c,Response<List<WarrantyRow>> response){Platform.runLater(()->{
                    if(!dialog.isShowing())return;if(!Objects.equals(session,SessionManager.getToken())){dialog.close();return;}
                    retry.setDisable(false);if(response.isSuccessful()&&response.body()!=null){rows.setAll(response.body());msg.setText(rows.size()+" garanti kaydı");}else msg.setText("Garantiler yüklenemedi. Yeniden deneyin.");});}
                public void onFailure(Call<List<WarrantyRow>> c,Throwable error){Platform.runLater(()->{if(dialog.isShowing()){retry.setDisable(false);msg.setText("Garantiler yüklenemedi. Yeniden deneyin.");}});}
            });
        });
        dialog.setOnShown(e->retry.fire());dialog.showAndWait();
    }
}
