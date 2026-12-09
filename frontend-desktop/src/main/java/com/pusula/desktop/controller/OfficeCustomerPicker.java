package com.pusula.desktop.controller;
import com.pusula.desktop.api.CustomerApi;
import com.pusula.desktop.dto.CustomerDTO;
import com.pusula.desktop.network.RetrofitClient;
import com.pusula.desktop.util.SessionManager;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import retrofit2.*;
import java.util.*;

final class OfficeCustomerPicker {
    static Optional<CustomerDTO> choose(Window owner) {
        Dialog<CustomerDTO> d=new Dialog<>();d.initOwner(owner);d.setTitle("Müşteri seç");
        TextField search=new TextField();search.setPromptText("Müşteri adıyla ara");ListView<CustomerDTO> list=new ListView<>();
        list.setCellFactory(v->new ListCell<>(){protected void updateItem(CustomerDTO c,boolean empty){super.updateItem(c,empty);setText(empty||c==null?null:c.getName());}});
        var all=new ArrayList<CustomerDTO>();search.textProperty().addListener((o,a,b)->{var tr=Locale.forLanguageTag("tr");list.getItems().setAll(all.stream().filter(c->c.getName().toLowerCase(tr).contains(b.strip().toLowerCase(tr))).toList());});
        var choose=new ButtonType("Seç",ButtonBar.ButtonData.OK_DONE);d.getDialogPane().getButtonTypes().addAll(choose,ButtonType.CANCEL);
        d.getDialogPane().lookupButton(choose).disableProperty().bind(list.getSelectionModel().selectedItemProperty().isNull());
        var msg=new Label("Müşteriler yükleniyor…");d.getDialogPane().setContent(new VBox(8,search,list,msg));
        d.setResultConverter(b->b==choose?list.getSelectionModel().getSelectedItem():null);
        var call=RetrofitClient.getClient().create(CustomerApi.class).getAllCustomers();var token=SessionManager.getToken();
        d.setOnShown(e->call.enqueue(new Callback<>(){
            public void onResponse(Call<List<CustomerDTO>> c,Response<List<CustomerDTO>> r){Platform.runLater(()->{
                if(!d.isShowing())return;if(!Objects.equals(token,SessionManager.getToken())){d.close();return;}
                if(r.isSuccessful()&&r.body()!=null){all.addAll(r.body());list.getItems().setAll(all);search.clear();msg.setText("");}else msg.setText("Müşteriler yüklenemedi.");});}
            public void onFailure(Call<List<CustomerDTO>> c,Throwable t){Platform.runLater(()->msg.setText("Bağlantı kurulamadı."));}
        }));d.setOnHidden(e->call.cancel());return d.showAndWait();
    }
}
