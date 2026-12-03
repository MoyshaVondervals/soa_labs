%dw 2.0
ns soap http://schemas.xmlsoap.org/soap/envelope/
ns br urn:soa:worker-bridge:v1
ns hr urn:soa:hr:v1

fun location(l) = {
    hr#x: l.x as Number,
    hr#y: l.y as Number,
    hr#z: l.z as Number,
    (hr#name: l.name) if (l.name != null)
}

fun worker(w) = {
    hr#id: w.id as Number,
    hr#name: w.name as String,
    hr#coordinates: {hr#x: w.coordinates.x as Number, hr#y: w.coordinates.y as Number},
    hr#creationDate: w.creationDate as String,
    hr#salary: w.salary as Number,
    (hr#endDate: w.endDate) if (w.endDate != null),
    hr#position: w.position as String,
    hr#status: w.status as String,
    hr#person: {
        (hr#passportID: w.person.passportID) if (w.person.passportID != null),
        hr#eyeColor: w.person.eyeColor as String,
        hr#hairColor: w.person.hairColor as String,
        (hr#nationality: w.person.nationality) if (w.person.nationality != null),
        (hr#location: location(w.person.location)) if (w.person.location != null)
    }
}

fun command(envelope) = do {
    var args = envelope.soap#Envelope.soap#Body.br#assignOrganization
    ---
    {
        workerId: args.br#workerId as Number,
        expectedOrganizationId: args.br#expectedOrganizationId as Number,
        organizationId: args.br#organizationId as Number
    }
}

fun success(body) = {
    soap#Envelope: { soap#Body: {
        br#assignOrganizationResponse: {
            br#worker: worker(body.worker),
            br#organizationId: body.organizationId as Number
        }
    } }
}

fun fault(status, message, violations = []) = {
    soap#Envelope: { soap#Body: {
        soap#Fault: {
            faultcode: if (status < 500) "soap:Client" else "soap:Server",
            faultstring: message,
            detail: { br#WorkerBridgeFault: {
                hr#status: status,
                hr#message: message,
                (violations map ((v) -> { hr#violations: { hr#field: v.field, hr#message: v.message } }))
            } }
        }
    } }
}
