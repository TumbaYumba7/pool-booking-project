"""Procedural reference implementation for pool booking and visit registration."""

OCCUPIED_STATUSES = {"confirmed", "attended"}


def _positive_id(value):
    return type(value) is int and value > 0


def book_client(client_id, session_id, clients, sessions, bookings, next_id):
    if not all(_positive_id(value) for value in (client_id, session_id, next_id)):
        return None, "INVALID_ID"

    client = next((row for row in clients if row["id"] == client_id), None)
    if client is None or not client["active"]:
        return None, "CLIENT_UNAVAILABLE"

    session = next((row for row in sessions if row["id"] == session_id), None)
    if session is None or session["status"] != "open":
        return None, "SESSION_UNAVAILABLE"

    occupied = 0
    used_id = False
    for row in bookings:
        if row["id"] == next_id:
            used_id = True
        if row["session_id"] == session_id and row["status"] in OCCUPIED_STATUSES:
            if row["client_id"] == client_id:
                return None, "DUPLICATE_BOOKING"
            occupied += 1
    if occupied >= session["capacity"]:
        return None, "SESSION_FULL"
    if used_id:
        return None, "ID_IN_USE"

    booking = {
        "id": next_id,
        "client_id": client_id,
        "session_id": session_id,
        "status": "confirmed",
    }
    bookings.append(booking)
    return booking, "OK"


def register_visit(booking_id, bookings, visits, next_id, admitted):
    if not all(_positive_id(value) for value in (booking_id, next_id)):
        return None, "INVALID_ID"
    if type(admitted) is not bool:
        return None, "INVALID_ADMISSION"

    booking = next((row for row in bookings if row["id"] == booking_id), None)
    if booking is None:
        return None, "BOOKING_NOT_CONFIRMED"
    used_id = False
    for row in visits:
        if row["booking_id"] == booking_id:
            return None, "VISIT_ALREADY_RECORDED"
        if row["id"] == next_id:
            used_id = True
    if booking["status"] != "confirmed":
        return None, "BOOKING_NOT_CONFIRMED"
    if used_id:
        return None, "ID_IN_USE"

    result = "attended" if admitted else "not_admitted"
    visit = {"id": next_id, "booking_id": booking_id, "result": result}
    visits.append(visit)
    booking["status"] = result
    return visit, "OK"
