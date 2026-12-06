package com.ruralclinic.booking;

import com.google.android.gms.tasks.Task;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;

import java.util.HashMap;
import java.util.Map;

final class BookingRepository {
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    Task<QuerySnapshot> upcomingSlots() {
        return db.collection("slots")
                .whereEqualTo("booked", false)
                .whereGreaterThan("startsAt", Timestamp.now())
                .orderBy("startsAt")
                .limit(100)
                .get(Source.SERVER);
    }

    Task<QuerySnapshot> appointments(String uid) {
        return appointmentsFor(uid).orderBy("startsAt").get(Source.SERVER);
    }

    Task<Void> book(String uid, String slotId) {
        DocumentReference slot = db.collection("slots").document(slotId);
        DocumentReference appointment = appointmentsFor(uid).document(slotId);
        return db.runTransaction(transaction -> {
            DocumentSnapshot current = transaction.get(slot);
            if (!Boolean.FALSE.equals(current.getBoolean("booked"))) {
                throw conflict("This time is already booked or unavailable.");
            }
            checkFuture(current);
            Map<String, Object> booking = new HashMap<>();
            booking.put("clinic", current.getString("clinic"));
            booking.put("service", current.getString("service"));
            booking.put("startsAt", current.getTimestamp("startsAt"));
            booking.put("createdAt", FieldValue.serverTimestamp());
            transaction.set(appointment, booking);
            transaction.update(slot, "booked", true);
            return null;
        });
    }

    Task<Void> cancel(String uid, String slotId) {
        DocumentReference slot = db.collection("slots").document(slotId);
        DocumentReference appointment = appointmentsFor(uid).document(slotId);
        return db.runTransaction(transaction -> {
            DocumentSnapshot booking = transaction.get(appointment);
            DocumentSnapshot current = transaction.get(slot);
            if (!booking.exists() || !Boolean.TRUE.equals(current.getBoolean("booked"))) {
                throw conflict("This booking is already gone or unavailable.");
            }
            checkFuture(current);
            transaction.delete(appointment);
            transaction.update(slot, "booked", false);
            return null;
        });
    }

    private CollectionReference appointmentsFor(String uid) {
        return db.collection("patients").document(uid).collection("appointments");
    }

    private void checkFuture(DocumentSnapshot slot) throws FirebaseFirestoreException {
        Timestamp time = slot.getTimestamp("startsAt");
        if (time == null || time.compareTo(Timestamp.now()) <= 0) {
            throw conflict("This appointment time has already passed.");
        }
    }

    private FirebaseFirestoreException conflict(String message) {
        return new FirebaseFirestoreException(message, FirebaseFirestoreException.Code.FAILED_PRECONDITION);
    }
}
