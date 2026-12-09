package com.pusula.desktop.controller;

import com.pusula.desktop.api.MaintenanceApi;
import com.pusula.desktop.api.MaintenanceApi.*;
import com.pusula.desktop.api.ServiceTicketApi;
import com.pusula.desktop.dto.ServiceTicketDTO;
import com.pusula.desktop.network.RetrofitClient;
import com.pusula.desktop.util.SessionManager;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Window;
import retrofit2.*;
import java.time.*;
import java.util.*;
import java.util.function.Consumer;

final class MaintenanceDialog {
    enum Job {
        INSTALLATION("Montaj"),MAINTENANCE("Bakım"),REPAIR("Arıza"),SURVEY("Keşif"),OTHER("Diğer");
        final String label; Job(String label){this.label=label;}
        public String toString(){return label;}
        boolean eligible(){return this==INSTALLATION||this==MAINTENANCE;}
    }
    private static MaintenanceApi api(){return RetrofitClient.getClient().create(MaintenanceApi.class);}
    private static LocalDate today(){return LocalDate.now(ZoneId.of("Europe/Istanbul"));}
    private static Dialog<Void> dialog(Window owner,String title,VBox body){
        var d=new Dialog<Void>();d.initOwner(owner);d.setTitle(title);d.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        d.getDialogPane().setContent(body);d.getDialogPane().setPrefWidth(580);d.setResizable(true);return d;
    }
    private static <T> void call(Dialog<?> d,Button trigger,Label msg,Call<T> call,Consumer<T> ok){
        String session=SessionManager.getToken();trigger.setDisable(true);msg.setText("İşleniyor…");
        call.enqueue(new Callback<>(){
            private void finish(Runnable fn){Platform.runLater(()->{if(!d.isShowing())return;if(!Objects.equals(session,SessionManager.getToken())){d.close();return;}trigger.setDisable(false);fn.run();});}
            public void onResponse(Call<T> c,Response<T> response){finish(()->{if(response.isSuccessful()&&response.body()!=null){msg.setText("");ok.accept(response.body());}else msg.setText("İşlem tamamlanamadı. Tarihi ve cihazı kontrol edip listeyi yenileyin.");});}
            public void onFailure(Call<T> c,Throwable e){finish(()->msg.setText("Bağlantı kurulamadı. Yeniden deneyin."));}
        });
    }
    static void edit(Window owner,ServiceTicketDTO ticket,Consumer<ServiceTicketDTO> saved){
        var type=new ComboBox<Job>();type.getItems().setAll(Job.values());type.setValue(ticket.getJobType()==null?Job.OTHER:Job.valueOf(ticket.getJobType()));
        var unit=new ComboBox<Unit>();var none=new Unit(null,0,null,null,null,"Cihaz seçilmedi",null,null,null,null);
        var fresh=new Unit(-1L,0,null,null,null,"Yeni cihaz",null,null,null,null);var name=new TextField();name.setPromptText("Örn. Salon · Split klima");
        var enabled=new CheckBox("Sonraki bakımı planla");enabled.setSelected(ticket.getNextMaintenanceDate()!=null);
        var date=new DatePicker(ticket.getNextMaintenanceDate()==null?today().plusMonths(6):LocalDate.parse(ticket.getNextMaintenanceDate()));
        var quick=new HBox(6);for(int months:new int[]{3,6,12}){var b=new Button("+"+months+" ay");b.setOnAction(ev->date.setValue(today().plusMonths(months)));quick.getChildren().add(b);}
        var days=new Spinner<Integer>(0,365,Optional.ofNullable(ticket.getMaintenanceLeadDays()).orElse(7));days.setEditable(false);
        var info=new Label();var refresh=new Button("Cihazları yenile");var save=new Button("Kaydet");save.setDisable(true);
        var device=new VBox(6,new Label("Müşteri cihazı"),unit,name,enabled,date,quick,new Label("Kaç gün önce ofise bildirilsin?"),days,new Label("Plan fiş tamamlanınca başlar. Müşteriye mesaj gönderilmez."));
        Runnable update=()->{device.setVisible(type.getValue().eligible());device.setManaged(device.isVisible());name.setVisible(unit.getValue()==fresh);name.setManaged(name.isVisible());date.setDisable(!enabled.isSelected());days.setDisable(!enabled.isSelected());quick.setDisable(!enabled.isSelected());};
        type.setOnAction(e->update.run());unit.setOnAction(e->update.run());enabled.setOnAction(e->update.run());update.run();
        var d=dialog(owner,"İş türü ve sonraki bakım",new VBox(8,new Label("İş türü"),type,device,info,new HBox(8,refresh,save)));
        refresh.setOnAction(ev->{save.setDisable(true);call(d,refresh,info,api().units(ticket.getId()),rows->{unit.getItems().setAll(none);unit.getItems().addAll(rows);unit.getItems().add(fresh);
            unit.setValue(rows.stream().filter(x->Objects.equals(x.id(),ticket.getEquipmentId())).findFirst().orElse(none));save.setDisable(false);update.run();});});
        save.setOnAction(ev->{boolean has=type.getValue().eligible(),plan=has&&enabled.isSelected();var choice=unit.getValue();
            if(has&&choice==fresh&&name.getText().isBlank()||plan&&(choice==none||date.getValue()==null||!date.getValue().isAfter(today()))){info.setText("Cihazı ve ileri bir bakım tarihini seçin.");return;}
            var p=new Plan(type.getValue().name(),has&&choice!=fresh?choice.id():null,has&&choice==fresh?name.getText():null,plan?date.getValue().toString():null,plan?days.getValue():null);
            call(d,save,info,api().save(ticket.getId(),p),updated->{saved.accept(updated);d.close();});});
        d.setOnShown(e->refresh.fire());d.showAndWait();
    }
    static void office(Window owner){
        var list=new ListView<Unit>();list.setPlaceholder(new Label("Takip edilecek bakım yok."));list.setCellFactory(v->new ListCell<>(){protected void updateItem(Unit r,boolean empty){super.updateItem(r,empty);setText(empty||r==null?null:r.display());}});
        var info=new Label();var refresh=new Button("Yenile");var next=new Button("Randevu / ertele");next.setDisable(true);
        list.getSelectionModel().selectedItemProperty().addListener((o,x,r)->next.setDisable(r==null||r.bookedTicketId()!=null));
        var create=new Button("Manuel bakım planla");
        var d=dialog(owner,"Bakım takibi",new VBox(8,new Label("Bakımı yaklaşan müşteriyi arayıp randevuyu kesinleştirin."),list,info,new HBox(8,create,refresh,next)));
        refresh.setOnAction(ev->call(d,refresh,info,api().office(),rows->list.getItems().setAll(rows)));
        create.setOnAction(ev->{var win=d.getDialogPane().getScene().getWindow();OfficeCustomerPicker.choose(win).ifPresent(c->manual(win,c,refresh::fire));});
        next.setOnAction(ev->{var r=list.getSelectionModel().getSelectedItem();if(r!=null)action(d.getDialogPane().getScene().getWindow(),r,refresh::fire);});
        d.setOnShown(e->refresh.fire());d.showAndWait();
    }
    private static void manual(Window owner,com.pusula.desktop.dto.CustomerDTO customer,Runnable updated){
        var unit=new ComboBox<Unit>();var fresh=new Unit(null,0,customer.getId(),null,null,"Yeni cihaz",null,null,null,null);
        var name=new TextField();name.setPromptText("Örn. Salon · Split klima");
        var date=new DatePicker(today().plusDays(1));var lead=new Spinner<Integer>(0,365,7);
        var save=new Button("Planı kaydet");save.setDisable(true);var refresh=new Button("Cihazları yenile");var msg=new Label();
        var d=dialog(owner,"Manuel bakım planla",new VBox(8,new Label(customer.getName()),unit,name,new Label("Sonraki bakım tarihi"),date,new Label("Kaç gün önce ofise bildirilsin?"),lead,
            new Label("Servis fişi açılmaz. Mevcut planları takvimden erteleyebilirsiniz."),msg,new HBox(8,refresh,save)));
        unit.setOnAction(e->{name.setManaged(unit.getValue()==fresh);name.setVisible(name.isManaged());});
        refresh.setOnAction(ev->{save.setDisable(true);call(d,refresh,msg,api().customerUnits(customer.getId()),rows->{unit.getItems().setAll(fresh);unit.getItems().addAll(rows.stream().filter(u->u.dueDate()==null).toList());unit.setValue(fresh);save.setDisable(false);});});
        save.setOnAction(ev->{var u=unit.getValue();if(u==null || (u==fresh && name.getText().isBlank()) || date.getValue()==null || !date.getValue().isAfter(today())){msg.setText("Cihaz ve ileri bir tarih seçin.");return;}
            refresh.setDisable(true);call(d,save,msg,api().manual(new Manual(customer.getId(),u.id(),u==fresh?name.getText():null,date.getValue().toString(),lead.getValue())),r->{d.close();updated.run();});});
        save.disableProperty().addListener((o,a,b)->{if(!b)refresh.setDisable(false);});
        d.setOnShown(e->refresh.fire());d.showAndWait();
    }
    private static void action(Window owner,Unit r,Runnable updated){
        var date=new DatePicker(today().plusDays(1));var hour=new Spinner<Integer>(0,23,9);var minute=new Spinner<Integer>(0,59,0);
        var book=new Button("Müşteriyle anlaşıldı, iş emri aç");var postpone=new Button("Bakım tarihini ertele");var msg=new Label();
        var phone=new TextField(r.customerPhone());phone.setPromptText("Telefon kayıtlı değil");phone.setEditable(false);
        var d=dialog(owner,r.label(),new VBox(8,new Label(r.display()),phone,date,new HBox(6,new Label("Randevu saati"),hour,minute),msg,new HBox(6,postpone,book)));
        Consumer<Boolean> go=booking->{var dt=date.getValue();if(dt==null){msg.setText("Tarih seçin.");return;}
            var c=new Change(r.revision(),r.sourceTicketId(),booking?null:dt.toString(),booking?dt.atTime(hour.getValue(),minute.getValue()).toString():null);
            var other=booking?postpone:book;var trigger=booking?book:postpone;other.disableProperty().bind(trigger.disableProperty());
            call(d,trigger,msg,api().change(r.id(),booking?"book":"postpone",c),ack->{d.close();updated.run();});
            trigger.disableProperty().addListener((o,x,y)->{if(!y)other.disableProperty().unbind();});};
        book.setOnAction(e->go.accept(true));postpone.setOnAction(e->go.accept(false));d.showAndWait();
    }
}
