package com.pusula.desktop.controller;
import com.pusula.desktop.api.RetailApi;
import com.pusula.desktop.api.RetailApi.*;
import com.pusula.desktop.util.SessionManager;
import com.pusula.desktop.network.RetrofitClient;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Window;
import java.math.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.prefs.Preferences;
import retrofit2.*;

public final class RetailSalesDialog {
    private final RetailApi api=RetrofitClient.getClient().create(RetailApi.class);
    private final Long customer;
    private final Preferences prefs=Preferences.userNodeForPackage(RetailSalesDialog.class);
    private final String pref;
    private final Dialog<Void> dialog=new Dialog<>();
    private final ComboBox<String> kind=new ComboBox<>();
    private final TextField search=new TextField();
    private List<Product> catalog=List.of();
    private void filter(){
        products.setValue(null);
        products.getItems().setAll(catalog.stream().filter(p->p.matches("Yedek parça".equals(kind.getValue())?"PART":"DEVICE",search.getText())).toList());
    }
    private final ComboBox<Product> products=new ComboBox<>();
    private final ComboBox<String> provider=new ComboBox<>(), payment=new ComboBox<>();
    private final TextField qty=new TextField("1"), months=new TextField(),serial=new TextField();
    private final ListView<String> list=new ListView<>(),history=new ListView<>();
    private final List<Line> lines=new ArrayList<>();
    private final Map<Integer,Runnable> claimActions=new HashMap<>();
    private final Label msg=new Label(),total=new Label();
    private final CheckBox install=new CheckBox("Ayrıca montaj fişi aç");
    private final Button send=new Button("Satışı tamamla"),next=new Button("Yeni satış"),reload=new Button("Bilgileri yenile");
    private final VBox form=new VBox(8);
    private boolean busy,complete,ready;
    public static void open(Window parent,Long id,Long initial,Runnable updated){new RetailSalesDialog(parent,id,initial,"DEVICE",updated);}
    static void open(Window parent,Long id,Long product,String type,Runnable updated){new RetailSalesDialog(parent,id,product,type,updated);}
    private RetailSalesDialog(Window parent,Long id,Long initial,String type,Runnable updated){
        customer=id;pref="retail-"+SessionManager.getCompanyId()+"-"+id;
        dialog.initOwner(parent);dialog.setTitle("Satış");dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.setOnCloseRequest(ev->{if(busy)ev.consume();});
        provider.getItems().setAll("Servis","Üretici");provider.setValue("Servis");payment.getItems().setAll("Nakit","Kredi kartı","Cari");payment.setValue("Nakit");
        months.setPromptText("Garanti süresi (ay)");serial.setPromptText("Seri numarası (isteğe bağlı)");
        Button add=new Button("Sepete ekle"),remove=new Button("Seçili kalemi çıkar");
        add.setOnAction(ev->{try{var p=Objects.requireNonNull(products.getValue());var n=new BigDecimal(qty.getText().replace(',','.'));
            int m=months.getText().isBlank()?0:Integer.parseInt(months.getText());
            if(n.signum()<=0||m<0||m>600)throw new IllegalArgumentException();
            lines.add(new Line(p.kind(),p.id(),n,p.price(),serial.getText(),m,m==0?null:"Servis".equals(provider.getValue())?"SERVICE":"MANUFACTURER"));
            list.getItems().add(p.label()+" × "+n+" · "+p.price()+" TL");months.clear();serial.clear();qty.setText("1");msg.setText("");refresh();
        }catch(Exception ex){msg.setText("Ürün, miktar ve garanti süresini kontrol edin.");}});
        remove.setOnAction(ev->{int n=list.getSelectionModel().getSelectedIndex();if(n>=0){lines.remove(n);list.getItems().remove(n);refresh();}});
        kind.getItems().setAll("Cihaz","Yedek parça");kind.setValue("PART".equals(type)?"Yedek parça":"Cihaz");
        search.setPromptText("Ürün adıyla ara"); products.setPromptText("Ürün seçin");
        kind.valueProperty().addListener((o,prev,value)->{search.clear();filter();});search.textProperty().addListener((o,a,b)->filter());
        form.getChildren().addAll(kind,search,products,new HBox(8,new Label("Miktar"),qty),new HBox(8,months,provider),serial,add,list,remove,total,payment,install,send);
        next.setOnAction(ev->{prefs.remove(pref);complete=false;lines.clear();list.getItems().clear();install.setSelected(false);msg.setText("");reload.fire();});
        reload.setOnAction(ev->{ready=false;refresh();run(api.history(id),rows->{
            history.getItems().clear();claimActions.clear();String oldKey=prefs.get(pref,"");
            for(var r:rows){history.getItems().add("#"+r.id()+" · "+r.saleDate()+" · "+r.total()+" TL"+(r.installationTicketId()!=null?" · Montaj #"+r.installationTicketId():""));
                for(int index=0;index<r.lines().size();index++){var l=r.lines().get(index);final int n=index;
                    if(l.warrantyActive())claimActions.put(history.getItems().size(),()->{busy=true;refresh();run(api.claim(r.id(),n,UUID.randomUUID().toString()),c->{busy=false;msg.setText("Garanti servisi #"+c.ticketId());refresh();});});
                    history.getItems().add("  "+l.label()+" × "+l.quantity()+(l.serial()==null||l.serial().isBlank()?"":" · "+l.serial())+(l.warrantyEnd()==null?"":" · "+("MANUFACTURER".equals(l.provider())?"Üretici":"Servis")+" garantisi: "+l.warrantyEnd()));}
                if(oldKey.equalsIgnoreCase(r.requestKey())){complete=true;msg.setText("Satış #"+r.id()+" kaydedildi.");}}
            run(api.catalog(),rows2->{catalog=rows2;filter();if(initial!=null)products.getItems().stream().filter(p->p.kind().equals(type)&&initial.equals(p.id())).findFirst().ifPresent(products::setValue);ready=true;refresh();});});});
        send.setOnAction(ev->{if(busy||complete||!ready||lines.isEmpty())return;
            String k=prefs.get(pref,null);if(k==null)k=UUID.randomUUID().toString();
            try{prefs.put(pref,k);prefs.flush();}catch(Exception ex){msg.setText("Satış anahtarı kaydedilemedi.");return;}
            busy=true;refresh();String method=switch(payment.getValue()){case "Nakit"->"CASH";case "Cari"->"CURRENT_ACCOUNT";default->"CREDIT_CARD";};
            run(api.sell(k,new Order(id,method,install.isSelected(),List.copyOf(lines))),r->{busy=false;complete=true;msg.setText("Satış #"+r.id()+" kaydedildi.");refresh();if(updated!=null)updated.run();reload.fire();});});
        list.setPrefHeight(95);history.setPrefHeight(105);msg.setWrapText(true);
        Button claim=new Button("Seçili kalem için garanti servisi aç");claim.setOnAction(ev->{if(busy)return;var action=claimActions.get(history.getSelectionModel().getSelectedIndex());if(action!=null)action.run();else msg.setText("Aktif garantisi olan bir ürün satırı seçin.");});
        var box=new VBox(8,form,msg,next,reload,new Label("Satış ve ürün garantileri"),history,claim);
        var scroll=new ScrollPane(box);scroll.setFitToWidth(true);scroll.setPrefViewportHeight(550);scroll.setPrefViewportWidth(480);
        dialog.getDialogPane().setContent(scroll);reload.fire();dialog.showAndWait();
    }
    private void refresh(){form.setDisable(!ready||busy||complete);send.setDisable(lines.isEmpty());next.setVisible(complete);next.setManaged(complete);reload.setDisable(busy);
        total.setText("Toplam: "+lines.stream().map(l->l.expectedUnitPrice().multiply(l.quantity()).setScale(2,RoundingMode.HALF_UP)).reduce(BigDecimal.ZERO,BigDecimal::add)+" TL");}
    private <T> void run(Call<T> call,Consumer<T> ok){call.enqueue(new Callback<>(){
        public void onResponse(Call<T> c,Response<T> r){Platform.runLater(()->{if(r.isSuccessful()&&r.body()!=null)ok.accept(r.body());else fail("İşlem doğrulanamadı ("+r.code()+"). Bilgileri yenileyin.");});}
        public void onFailure(Call<T> c,Throwable t){Platform.runLater(()->fail("Bağlantı kurulamadı. Bilgileri yenileyip tekrar deneyin."));}
    });}
    private void fail(String s){busy=false;msg.setText(s);refresh();}
}
