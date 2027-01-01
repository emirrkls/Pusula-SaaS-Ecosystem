import Foundation

struct CreateTicketRequest: Codable {
    var jobType = "OTHER"
    var equipmentId: Int? = nil
    let customerId: Int
    let description: String
    let notes: String?
    let technicianPrivateNote: String?
    let status: String
    let assignedTechnicianId: Int?
    let scheduledDate: String?
    let scheduledEndDate: String?

    init(customerId: Int, description: String, notes: String? = nil, technicianPrivateNote: String? = nil, assignedTechnicianId: Int? = nil,
         scheduledDate: String? = nil, scheduledEndDate: String? = nil) {
        self.customerId = customerId
        self.description = description
        self.notes = notes
        self.technicianPrivateNote = technicianPrivateNote
        self.status = "PENDING"
        self.assignedTechnicianId = assignedTechnicianId
        self.scheduledDate = scheduledDate
        self.scheduledEndDate = scheduledEndDate
    }
}
