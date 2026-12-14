import unittest

from pool_booking import book_client, register_visit


class PoolBookingTests(unittest.TestCase):
    def setUp(self):
        self.clients = [{"id": 1, "active": True}]
        self.sessions = [{"id": 10, "capacity": 1, "status": "open"}]
        self.bookings = []
        self.visits = []

    def test_booking_succeeds(self):
        booking, code = book_client(1, 10, self.clients, self.sessions, self.bookings, 1)
        self.assertEqual(code, "OK")
        self.assertEqual(booking["status"], "confirmed")

    def test_inactive_client_is_rejected(self):
        self.clients[0]["active"] = False
        booking, code = book_client(1, 10, self.clients, self.sessions, self.bookings, 1)
        self.assertIsNone(booking)
        self.assertEqual(code, "CLIENT_UNAVAILABLE")

    def test_capacity_is_enforced(self):
        self.bookings.append({"id": 2, "client_id": 9, "session_id": 10, "status": "confirmed"})
        booking, code = book_client(1, 10, self.clients, self.sessions, self.bookings, 3)
        self.assertIsNone(booking)
        self.assertEqual(code, "SESSION_FULL")

    def test_duplicate_booking_is_rejected(self):
        self.bookings.append({"id": 2, "client_id": 1, "session_id": 10, "status": "confirmed"})
        booking, code = book_client(1, 10, self.clients, self.sessions, self.bookings, 3)
        self.assertIsNone(booking)
        self.assertEqual(code, "DUPLICATE_BOOKING")

    def test_attendance_updates_booking(self):
        self.bookings.append({"id": 2, "client_id": 1, "session_id": 10, "status": "confirmed"})
        visit, code = register_visit(2, self.bookings, self.visits, 1, True)
        self.assertEqual(code, "OK")
        self.assertEqual(visit["result"], "attended")
        self.assertEqual(self.bookings[0]["status"], "attended")

    def test_repeat_visit_is_rejected(self):
        self.bookings.append({"id": 2, "client_id": 1, "session_id": 10, "status": "confirmed"})
        register_visit(2, self.bookings, self.visits, 1, True)
        visit, code = register_visit(2, self.bookings, self.visits, 2, True)
        self.assertIsNone(visit)
        self.assertEqual(code, "VISIT_ALREADY_RECORDED")

    def test_invalid_identifiers_are_rejected(self):
        for invalid_id in (0, -1, True, 1.0, "1"):
            with self.subTest(invalid_id=invalid_id):
                self.assertEqual(
                    book_client(invalid_id, 10, self.clients, self.sessions, self.bookings, 1),
                    (None, "INVALID_ID"),
                )
                self.assertEqual(
                    register_visit(invalid_id, self.bookings, self.visits, 1, True),
                    (None, "INVALID_ID"),
                )
        self.assertEqual(book_client(1, 10, self.clients, self.sessions, self.bookings, 0), (None, "INVALID_ID"))
        self.assertFalse(self.bookings)
        self.assertFalse(self.visits)

    def test_invalid_admission_preserves_booking(self):
        booking, _ = book_client(1, 10, self.clients, self.sessions, self.bookings, 1)
        self.assertEqual(register_visit(1, self.bookings, self.visits, 1, "false"), (None, "INVALID_ADMISSION"))
        self.assertEqual(booking["status"], "confirmed")
        self.assertFalse(self.visits)

    def test_new_ids_must_not_collide(self):
        self.sessions[0]["capacity"] = 2
        self.clients.append({"id": 2, "active": True})
        book_client(1, 10, self.clients, self.sessions, self.bookings, 1)
        self.assertEqual(
            book_client(2, 10, self.clients, self.sessions, self.bookings, 1),
            (None, "ID_IN_USE"),
        )
        book_client(2, 10, self.clients, self.sessions, self.bookings, 2)
        register_visit(1, self.bookings, self.visits, 1, True)
        self.assertEqual(register_visit(2, self.bookings, self.visits, 1, True), (None, "ID_IN_USE"))
        self.assertEqual(self.bookings[1]["status"], "confirmed")

    def test_attendance_keeps_the_place_occupied(self):
        self.clients.append({"id": 2, "active": True})
        book_client(1, 10, self.clients, self.sessions, self.bookings, 1)
        register_visit(1, self.bookings, self.visits, 1, True)
        self.assertEqual(
            book_client(2, 10, self.clients, self.sessions, self.bookings, 2),
            (None, "SESSION_FULL"),
        )

    def test_attended_client_cannot_rebook(self):
        self.sessions[0]["capacity"] = 2
        book_client(1, 10, self.clients, self.sessions, self.bookings, 1)
        register_visit(1, self.bookings, self.visits, 1, True)
        self.assertEqual(
            book_client(1, 10, self.clients, self.sessions, self.bookings, 2),
            (None, "DUPLICATE_BOOKING"),
        )

    def test_refusal_releases_the_place(self):
        self.clients.append({"id": 2, "active": True})
        book_client(1, 10, self.clients, self.sessions, self.bookings, 1)
        visit, code = register_visit(1, self.bookings, self.visits, 1, False)
        self.assertEqual(code, "OK")
        self.assertEqual(visit["result"], "not_admitted")
        self.assertEqual(book_client(2, 10, self.clients, self.sessions, self.bookings, 2)[1], "OK")


if __name__ == "__main__":
    unittest.main()
