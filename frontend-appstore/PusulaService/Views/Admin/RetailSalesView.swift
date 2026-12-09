import SwiftUI

// Wire models are shared with the native app's local contract tests.
struct RetailSalesView:View {
    let customerId:Int, scope:String
    let presetProduct:String?
    @ObservedObject private var session=SessionManager.shared
    @State private var kind:String
    @State private var query=""
    init(customerId:Int,scope:String,presetProduct:String?=nil,initialKind:String="DEVICE"){
        self.customerId=customerId;self.scope=scope;self.presetProduct=presetProduct
        _kind=State(initialValue:SessionManager.shared.isTechnician ? "PART":initialKind)
    }
    @State private var products:[StoreProduct]=[]
    @State private var history:[SaleReceipt]=[]
    @State private var cart:[CartLine]=[]
    @State private var pick=""
    @State private var qty="1"
    @State private var negotiated=""
    @State private var saleDay=Date()
    @State private var months=""
    @State private var serial=""
    @State private var provider="SERVICE"
    @State private var payment="CASH"
    @State private var install=false
    @State private var busy=false
    @State private var ready=false
    @State private var error=""
    @State private var confirm=false
    @State private var acknowledged:SaleReceipt?
    @State private var claimMessage=""
    private var keyName:String {
        if session.isTechnician, let t=session.token, let c=session.companyId, let actor=SupportService.accountKey(t,company:c){return "retail-tech.\(actor).\(customerId)"}
        return "retail-attempt.\(scope).\(customerId)"
    }
    private var total:Decimal { cart.reduce(0){ $0+rounded($1.unitPrice * $1.quantity) } }
    private func rounded(_ input:Decimal)->Decimal{var x=input,y=Decimal();NSDecimalRound(&y,&x,2,.plain);return y}
    var body:some View {
        Form {
            if let r=acknowledged {
                Section("Satış kaydedildi"){Text("Satış #\(r.id) · \(r.total.formatted(.currency(code:"TRY")))")
                    Button("Yeni satış"){UserDefaults.standard.removeObject(forKey:keyName);acknowledged=nil;cart=[];install=false;saleDay=Date();negotiated="";payment="CASH"}}
            } else if ready {
                Section("Sepete ekle"){
                    if !session.isTechnician {Picker("Satış türü",selection:$kind){Text("Cihaz").tag("DEVICE");Text("Yedek parça").tag("PART")}.pickerStyle(.segmented).onChange(of:kind){_,_ in pick="";query="";negotiated=""}}
                    TextField(kind=="PART" ? "Yedek parça ara":"Cihaz ara",text:$query).onChange(of:query){_,_ in if !products.contains(where:{$0.choice==pick && $0.matches(kind,query)}){pick="";negotiated=""}}
                    let visible=products.filter{$0.matches(kind,query)}
                    if visible.isEmpty {Text("Eşleşen ürün bulunamadı.")}
                    Picker("Ürün",selection:$pick){Text("Ürün seçin").tag("");ForEach(visible,id:\.choice){p in Text("\(p.label) · \(p.price.formatted(.currency(code:"TRY")))").tag(p.choice)}}
                    TextField("Miktar",text:$qty).keyboardType(.decimalPad)
                    if !session.isTechnician {TextField("Satış birim fiyatı (boşsa katalog fiyatı)",text:$negotiated).keyboardType(.decimalPad)
                        .onChange(of:pick){_,_ in negotiated=""}}
                    TextField("Seri numarası (isteğe bağlı)",text:$serial)
                    TextField("Garanti süresi (ay)",text:$months).keyboardType(.numberPad)
                    if (Int(months) ?? 0)>0 {Picker("Garanti sağlayıcısı",selection:$provider){Text("Servis").tag("SERVICE");Text("Üretici").tag("MANUFACTURER")}}
                    Button("Sepete ekle"){addLine()}
                }
                if !cart.isEmpty {Section("Satış kalemleri"){ForEach(cart.indices,id:\.self){n in
                    let l=cart[n]
                    HStack {Text(products.first{$0.id==l.productId && $0.kind==l.kind}?.label ?? l.kind);Spacer();Text("\(l.quantity.formatted()) × \(l.unitPrice.formatted(.currency(code:"TRY")))");Button("Sil"){cart.remove(at:n)}.buttonStyle(.borderless)}
                };Text("Toplam: \(total.formatted(.currency(code:"TRY")))")}
                    Section("Ödeme"){Picker("Yöntem",selection:$payment){Text("Nakit").tag("CASH");Text("Kart").tag("CREDIT_CARD");Text("Cari").tag("CURRENT_ACCOUNT")}
                        DatePicker("Satış tarihi",selection:$saleDay,in:...Date(),displayedComponents:.date)
                            .environment(\.timeZone,RetailInput.businessCalendar.timeZone)
                        if !session.isTechnician {Toggle("Ayrıca montaj fişi aç",isOn:$install)}
                        Button(busy ? "Kaydediliyor…" : "Satışı tamamla"){confirm=true}}
                }
            }
            if !error.isEmpty {Text(error).foregroundStyle(.red);Button("Bilgileri yenile"){Task {await load()}}}
            if !claimMessage.isEmpty {Text(claimMessage)}
            Section("Satış ve ürün garantileri"){if history.isEmpty {Text("Kayıtlı satış yok.")}; ForEach(history){r in
                DisclosureGroup("#\(r.id) · \(r.saleDate) · \(r.total.formatted(.currency(code:"TRY")))"){
                    if let t=r.installationTicketId {Text("Montaj fişi #\(t)")}
                    ForEach(r.lines.indices,id:\.self){n in let l=r.lines[n];Text("\(l.label) × \(l.quantity.formatted())"+((l.serial ?? "").isEmpty ? "" : " · \(l.serial ?? "")")+(l.warrantyEnd.map{" · \((l.provider=="MANUFACTURER") ? "Üretici" : "Servis") garantisi: \($0)"} ?? ""))
                        if l.warrantyActive && !session.isTechnician {Button("Garanti servisi aç"){Task{await claim(r.id,n)}}}
                    }
                }
            }}
        }.disabled(busy).interactiveDismissDisabled(busy).navigationTitle("Satış")
        .confirmationDialog("Satış kaydedilsin mi?",isPresented:$confirm){Button("Onayla"){Task{await send()}}}
        .task {await load()}
    }
    @MainActor private func claim(_ id:Int,_ n:Int) async {
        guard !busy else{return};busy=true;defer{busy=false}
        do{let r:SaleClaim=try await NetworkManager.shared.put("/api/retail-sales/\(id)/lines/\(n)/claims/\(UUID().uuidString)",body:[String:String]());claimMessage="Garanti servisi #\(r.ticketId)"}
        catch{self.error=error.localizedDescription}
    }
    @MainActor private func load() async {
        do {
            let h:[SaleReceipt]=try await NetworkManager.shared.get("/api/retail-sales/customer/\(customerId)")
            history=h
            if let key=UserDefaults.standard.string(forKey:keyName){acknowledged=h.first{$0.requestKey.uuidString.lowercased()==key.lowercased()}}
            products=try await NetworkManager.shared.get("/api/retail-sales/catalog")
            if pick.isEmpty,let presetProduct,products.contains(where:{$0.choice==presetProduct && $0.matches(kind,query)}){pick=presetProduct}
            ready=true;error=""
        }catch{self.error=error.localizedDescription}
    }
    private func addLine(){
        guard let p=products.first(where:{$0.choice==pick && $0.matches(kind,query)}),let q=RetailInput.quantity(qty),q>0,
              let m=Int(months.isEmpty ? "0" : months),(0...600).contains(m) else {error="Ürün, miktar ve garanti süresini kontrol edin.";return}
        if let issue=RetailInput.cartIssue(product:p,quantity:q,serial:serial,lines:cart){error=issue;return}
        let price = negotiated.isEmpty ? nil : RetailInput.unitPrice(negotiated)
        guard negotiated.isEmpty || price != nil else {error="Satış fiyatını en fazla iki ondalık basamakla girin.";return}
        cart.append(CartLine(kind:p.kind,productId:p.id,quantity:q,expectedUnitPrice:p.price,serial:serial,months:m,provider:m>0 ? provider:nil,negotiatedPrice:price))
        qty="1";months="";serial="";negotiated="";error=""
    }
    @MainActor private func send() async {
        guard !busy,!cart.isEmpty else{return};busy=true;defer{busy=false}
        let prefs=UserDefaults.standard, k=prefs.string(forKey:keyName) ?? UUID().uuidString
        prefs.set(k,forKey:keyName)
        do{let r:SaleReceipt=try await NetworkManager.shared.put("/api/retail-sales/\(k)",body:RetailOrder(customerId:customerId,payment:payment,install:install,lines:cart,saleDate:RetailInput.businessDate(saleDay)))
            acknowledged=r;cart=[];history.removeAll{$0.id==r.id};history.insert(r,at:0);error=""
        }catch{self.error=error.localizedDescription}
    }
}
