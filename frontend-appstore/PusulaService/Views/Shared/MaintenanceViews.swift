import SwiftUI

private let jobKinds = ["INSTALLATION":"Montaj", "MAINTENANCE":"Bakım", "REPAIR":"Arıza", "SURVEY":"Keşif", "OTHER":"Diğer"]
struct JobKindPicker: View {
    static func title(_ code:String)->String { jobKinds[code] ?? "Belirtilmemiş" }
    @Binding var selection: String
    var body: some View {
        Picker("İş türü", selection: $selection) {
            ForEach(["INSTALLATION","MAINTENANCE","REPAIR","SURVEY","OTHER"],id:\.self) { Text(jobKinds[$0] ?? $0).tag($0) }
        }
    }
}
private enum MaintenanceDates {
    static func formatter(_ pattern: String) -> DateFormatter {
        let f=DateFormatter();f.locale=Locale(identifier:"en_US_POSIX");f.timeZone=TimeZone(identifier:"Europe/Istanbul");f.dateFormat=pattern;return f
    }
    static let day = formatter("yyyy-MM-dd")
    static let time = formatter("yyyy-MM-dd'T'HH:mm:ss")
    static let zone = TimeZone(identifier:"Europe/Istanbul") ?? .current
}
struct MaintenanceTicketButton:View {
    let ticket:FieldTicketDTO
    let saved:(FieldTicketDTO)->Void
    @State private var open=false
    var body:some View {
        Button {open=true} label:{Label("İş türü ve sonraki bakım",systemImage:"calendar.badge.clock")}
            .sheet(isPresented:$open){MaintenanceTicketEditor(ticket:ticket){saved($0);open=false}}
    }
}
private struct MaintenanceTicketEditor:View {
    let ticket:FieldTicketDTO
    let saved:(FieldTicketDTO)->Void
    @Environment(\.dismiss) private var dismiss
    @State private var rows:[UnitRow]=[]
    @State private var kind="OTHER"
    @State private var unit=0
    @State private var label=""
    @State private var plan=false
    @State private var day=Date()
    @State private var lead=7
    @State private var busy=false
    @State private var ready=false
    @State private var error=""
    var eligible:Bool {kind=="INSTALLATION" || kind=="MAINTENANCE"}
    var body:some View {
        NavigationStack {Form {
            JobKindPicker(selection:$kind)
            if eligible {
                Picker("Müşteri cihazı",selection:$unit){ Text("Cihaz seçilmedi").tag(0);ForEach(rows){Text($0.label).tag($0.id)};Text("Yeni cihaz").tag(-1) }
                if unit == -1 {TextField("Örn. Salon · Split klima",text:$label)}
                Toggle("Sonraki bakım tarihi belirle",isOn:$plan)
                if plan {
                    DatePicker("Bakım tarihi",selection:$day,in:Date()...,displayedComponents:.date)
                    HStack {ForEach([3,6,12],id:\.self){m in Button("+\(m) ay"){day=Calendar.current.date(byAdding:.month,value:m,to:Date()) ?? day}.buttonStyle(.borderless)}}
                    Stepper("\(lead) gün önce ofise bildir",value:$lead,in:0...365)
                    Text("Plan fiş tamamlanınca başlar. Müşteriye mesaj gönderilmez.").font(.footnote)
                }
            }
            if !error.isEmpty {Text(error).foregroundStyle(.red)}
            if !ready && !busy {Button("Cihaz listesini yenile"){Task{await load()}}}
            Button("Kaydet"){Task{await submit()}}.disabled(!ready || busy || (eligible && ((plan && unit==0) || (unit == -1 && label.trimmingCharacters(in:.whitespaces).isEmpty))))
        }.navigationTitle("İş ve bakım planı").toolbar{Button("Kapat"){dismiss()}.disabled(busy)}}
        .environment(\.timeZone,MaintenanceDates.zone)
        .task {kind=ticket.jobType ?? "OTHER";unit=ticket.equipmentId ?? 0;plan=ticket.nextMaintenanceDate != nil;lead=ticket.maintenanceLeadDays ?? 7;day=ticket.nextMaintenanceDate.flatMap(MaintenanceDates.day.date(from:)) ?? Calendar.current.date(byAdding:.month,value:6,to:Date()) ?? Date();await load()}
    }
    private func load() async {
        let id=ticket.id
        busy=true;defer{busy=false}
        do {rows=try await NetworkManager.shared.get("/api/maintenance/tickets/\(id)/equipment");ready=true;error=""}catch{self.error=error.localizedDescription}
    }
    private func submit() async {
        busy=true;defer{busy=false}
        do {let updated:FieldTicketDTO=try await NetworkManager.shared.put("/api/maintenance/tickets/\(ticket.id)/plan",body:UnitPlan(jobType:kind,equipmentId:eligible && unit>0 ? unit:nil,newEquipmentLabel:eligible && unit == -1 ? label:nil,nextMaintenanceDate:eligible && plan ? MaintenanceDates.day.string(from:day):nil,maintenanceLeadDays:eligible && plan ? lead:nil))
            saved(updated)
        } catch{self.error=error.localizedDescription}
    }
}
struct MaintenanceOfficeView:View {
    @State private var rows:[UnitRow]=[]
    @State private var selected:UnitRow?
    @State private var error=""
    var body:some View {List {
        if !error.isEmpty {Text(error).foregroundStyle(.red)}
        if rows.isEmpty && error.isEmpty {Text("Henüz takip edilecek bakım yok.")}
        ForEach(rows){r in Button {selected=r} label:{VStack(alignment:.leading){Text(r.customerName ?? "Müşteri").font(.headline);Text(r.label);Text("\(r.dueDate ?? "") · \(r.bookedTicketId.map{"Randevulu #\($0)"} ?? (r.status=="OVERDUE" ? "Gecikmiş":r.status=="UPCOMING" ? "Aranacak":"Planlandı"))").font(.caption)}}}
    }.navigationTitle("Bakım takibi").task{await load()}.refreshable{await load()}.sheet(item:$selected){r in OfficeAction(row:r){selected=nil;Task{await load()}}} }
    private func load() async {do{rows=try await NetworkManager.shared.get("/api/maintenance");error=""}catch{self.error=error.localizedDescription}}
}
private struct OfficeAction:View {
    let row:UnitRow
    let done:()->Void
    @State private var value=Date().addingTimeInterval(86400)
    @State private var book=true
    @State private var busy=false
    @State private var error=""
    var body:some View {NavigationStack {Form{
        Text(row.customerName ?? "Müşteri");Text(row.label)
        if let phone=row.customerPhone,!phone.isEmpty { Text("Telefon: "+phone).textSelection(.enabled) }
        if let ticket=row.bookedTicketId {Text("Randevu iş emri #\(ticket)")}
        else if !SessionManager.shared.isReadOnly {
            Picker("İşlem",selection:$book){Text("Randevu oluştur").tag(true);Text("Bakımı ertele").tag(false)}
            DatePicker(book ? "Anlaşılan tarih ve saat":"Yeni bakım tarihi",selection:$value,in:Date()...,displayedComponents:book ? [.date,.hourAndMinute]:[.date])
            Button(book ? "Müşteriyle anlaşıldı, iş emri aç":"Tarihi değiştir"){Task{await submit()}}.disabled(busy)
        }
        if !error.isEmpty{Text(error).foregroundStyle(.red)}
    }.navigationTitle("Bakım kaydı").toolbar{Button("Kapat"){done()}.disabled(busy)}}.environment(\.timeZone,MaintenanceDates.zone)}
    private func submit() async {busy=true;defer{busy=false};do{let _:UnitResult=try await NetworkManager.shared.post("/api/maintenance/\(row.id)/\(book ? "book":"postpone")",body:OfficeChange(revision:row.revision,sourceTicketId:row.sourceTicketId,date:book ? nil:MaintenanceDates.day.string(from:value),appointment:book ? MaintenanceDates.time.string(from:value):nil));done()}catch{self.error=error.localizedDescription}}
}
