import SwiftUI

enum CustomerWorkspace:Equatable { case sales, warranties }

struct CustomerWorkspacePicker:View {
    let workspace:CustomerWorkspace
    let presetProduct:String?
    let initialKind:String
    init(workspace:CustomerWorkspace,presetProduct:String?=nil,initialKind:String="DEVICE"){self.workspace=workspace;self.presetProduct=presetProduct;self.initialKind=initialKind}
    @ObservedObject private var session=SessionManager.shared
    @State private var customers:[CustomerDTO]=[]
    @State private var search = ""
    @State private var error = ""
    @State private var loading=true
    @State private var attempt=0
    var body:some View {
        List {
            if loading { ProgressView("Müşteriler yükleniyor…") }
            else if !error.isEmpty {Text(error);Button("Tekrar dene"){attempt+=1}}
            else {
                let visible=customers.filter{$0.id != nil && (search.isEmpty || $0.name.localizedCaseInsensitiveContains(search))}
                if visible.isEmpty {Text("Müşteri bulunamadı.")}
                Section("Müşteri seçin") {
                    ForEach(visible){c in
                        if let id=c.id {
                            NavigationLink(c.name){
                                if workspace == .sales { RetailSalesView(customerId:id,scope:session.onboardingAccountIdentifier,presetProduct:presetProduct,initialKind:initialKind) }
                                else { CustomerWarrantyCenter(customerId:id) }
                            }
                        }
                    }
                }
            }
        }.searchable(text:$search,prompt:"Müşteri ara")
        .navigationTitle(workspace == .sales ? "Satış" : "Garanti takibi")
        .task(id:"\(session.authenticatedSnapshot?.revision.uuidString ?? "")-\(attempt)") {
            customers=[];error="";loading=true
            guard let snapshot=session.authenticatedSnapshot else {loading=false;return}
            do {let list:[CustomerDTO]; if workspace == .sales {list=try await NetworkManager.shared.request(.GET,path:"/api/retail-sales/customers",authTokenOverride:snapshot.token)} else {list=try await CustomerService.getCustomers(authToken:snapshot.token)}
                guard !Task.isCancelled,session.isCurrent(snapshot) else{return};customers=list
            } catch {guard !Task.isCancelled,session.isCurrent(snapshot) else{return};self.error="Müşteriler yüklenemedi."}
            loading=false
        }
    }
}

struct CustomerWarrantyCenter:View {
    let customerId:Int
    init(customerId:Int){self.customerId=customerId}
    @ObservedObject private var session=SessionManager.shared
    @State private var rows:[TrackedWarranty]=[]
    @State private var search = ""
    @State private var filter = ""
    @State private var error = ""
    @State private var loading=true
    @State private var attempt=0
    var body:some View {
        List {
            Picker("Durum",selection:$filter){
                Text("Tümü").tag("");Text("Aktif").tag("ACTIVE");Text("30 gün içinde biten").tag("EXPIRING")
                Text("Süresi dolan").tag("EXPIRED");Text("Henüz başlamayan").tag("PENDING");Text("Tarihi belirsiz").tag("UNKNOWN")
            }
            if loading {ProgressView("Garantiler yükleniyor…")}
            else if !error.isEmpty {Text(error);Button("Tekrar dene"){attempt+=1}}
            else {
                let visible=rows.filter{$0.matches(search,status:filter)}
                if visible.isEmpty {Text(rows.isEmpty ? "Bu müşteri için garanti kaydı yok." : "Bu filtreye uygun garanti yok.")}
                ForEach(visible){w in
                    VStack(alignment:.leading,spacing:4){
                        Text(w.label).font(.headline)
                        Text("\(w.typeLabel) · \(w.months) ay"+(w.defaultTerm ? " (varsayılan)" : ""))
                        Text("\(w.statusLabel) · \(w.reference)").font(.subheadline)
                        if let start=w.start,let end=w.end {Text("\(start) → \(end)").font(.caption)}
                        if let serial=w.serial,!serial.isEmpty {Text("Seri: \(serial)").font(.caption)}
                    }.padding(.vertical,3)
                }
            }
        }.searchable(text:$search,prompt:"Kalem, seri veya fiş ara").navigationTitle("Garanti takibi")
        .task(id:"\(customerId)-\(session.authenticatedSnapshot?.revision.uuidString ?? "")-\(attempt)"){
            rows=[];error="";loading=true
            guard let snap=session.authenticatedSnapshot else {loading=false;return}
            do {let result:[TrackedWarranty]=try await NetworkManager.shared.request(.GET,path:"/api/customers/\(customerId)/warranties",authTokenOverride:snap.token)
                guard !Task.isCancelled,session.isCurrent(snap) else{return};rows=result
            } catch {guard !Task.isCancelled,session.isCurrent(snap) else{return};self.error="Garanti takibi yüklenemedi."}
            loading=false
        }
    }
}
