import Foundation

struct SupportContact: Decodable { let enabled: Bool; let email: String; let website: String }
struct SupportTicketDTO: Decodable, Identifiable {
    let id: Int; let number: String; let subject: String; let category: String; let status: String
    let priority: String; let platform: String; let appVersion: String; let updatedAt: String; let unread: Bool
}
struct SupportAttachmentDTO: Decodable, Identifiable { let id: Int; let fileName: String; let mediaType: String; let size: Int }
struct SupportMessageDTO: Decodable, Identifiable {
    let id: Int; let body: String; let staff: Bool; let internalNote: Bool; let createdAt: String; let attachments: [SupportAttachmentDTO]
}
struct SupportDetailDTO: Decodable { let ticket: SupportTicketDTO; let messages: [SupportMessageDTO]; let nextBefore: Int? }
struct SupportAlertDTO: Decodable, Identifiable { let id:Int; let ticketId:Int }
extension SupportDetailDTO {
    func pendingReceipts(excluding seen:Set<Int>) -> [Int] {
        messages.filter { $0.staff && !$0.internalNote && !seen.contains($0.id) }.map { $0.id }
    }
    func mergingLatest(_ newer:SupportDetailDTO) -> SupportDetailDTO {
        guard newer.ticket.id==ticket.id else {return self}
        guard let last=messages.last?.id,newer.messages.contains(where:{$0.id==last}) else{return newer}
        return SupportDetailDTO(ticket:newer.ticket,messages:messages+newer.messages.filter{$0.id>last},nextBefore:nextBefore)
    }
}
struct SupportPageDTO: Decodable { let items: [SupportTicketDTO]; let page: Int; let hasNext: Bool; let unreadCount: Int }
struct SupportUpload: Codable, Equatable, Identifiable {
    var id: String { String(dataBase64.prefix(80)) }
    let mediaType: String; let dataBase64: String
}
struct SupportDraft: Codable, Equatable {
    var clientKey = UUID().uuidString
    var subject = ""
    var category = "QUESTION"
    var body = ""
    var platform = "IOS"
    var appVersion = ""
    var attachments: [SupportUpload] = []
    var frozen = false
    // Stored with the frozen payload, never with a token. No automatic background submission.
    var ticketId: Int?
    var hasContent: Bool { frozen || !subject.isEmpty || !body.isEmpty || !attachments.isEmpty }
}
struct SupportCreateRequest: Encodable {
    let clientKey: String; let subject: String; let category: String; let body: String
    let platform: String; let appVersion: String; let attachments: [SupportUpload]
    init(_ draft: SupportDraft) { clientKey=draft.clientKey;subject=draft.subject;category=draft.category;body=draft.body;platform=draft.platform;appVersion=draft.appVersion;attachments=draft.attachments }
}
struct SupportReplyRequest: Encodable {
    let clientKey: String; let body: String; let internalNote = false; let attachments: [SupportUpload]
    init(_ draft: SupportDraft) { clientKey=draft.clientKey;body=draft.body;attachments=draft.attachments }
}
enum SupportPresentation {
    static func label(_ value: String) -> String { NSLocalizedString("support.value." + value, comment: "Support status/category") }
    static let fallbackEmail = "destek@pusulaiklimlendirme.store"
    static func displayDate(_ raw:String)->String {
        let parser=ISO8601DateFormatter()
        let candidate=raw.range(of:"(Z|[+-][0-9]{2}:[0-9]{2})$",options:.regularExpression)==nil ? raw+"+03:00" : raw
        parser.formatOptions=[.withInternetDateTime,.withFractionalSeconds]
        var date=parser.date(from:candidate)
        if date==nil {parser.formatOptions=[.withInternetDateTime];date=parser.date(from:candidate)}
        guard let date else{return raw}
        let formatter=DateFormatter();formatter.locale=Locale(identifier:"tr_TR");formatter.timeZone=TimeZone(identifier:"Europe/Istanbul")
        formatter.dateFormat="d MMM · HH:mm"
        return formatter.string(from:date)
    }
}
