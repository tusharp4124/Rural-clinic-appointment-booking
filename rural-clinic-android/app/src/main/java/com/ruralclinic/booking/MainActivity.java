package com.ruralclinic.booking;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.util.Patterns;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.gms.tasks.Task;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.QuerySnapshot;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int INK = Color.rgb(23, 53, 46);
    private static final int GREEN = Color.rgb(0, 100, 81);
    private static final int PALE = Color.rgb(221, 238, 229);
    private static final int PAPER = Color.rgb(241, 246, 242);
    private static final DateTimeFormatter DATE = DateTimeFormatter
            .ofPattern("EEE, d MMM yyyy · h:mm a 'IST'", Locale.ENGLISH)
            .withZone(ZoneId.of("Asia/Kolkata"));

    private FirebaseAuth auth;
    private BookingRepository repository;
    private LinearLayout screen;
    private boolean viewingAppointments;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        auth = FirebaseAuth.getInstance();
        repository = new BookingRepository();
        if (auth.getCurrentUser() == null) showAuth(false);
        else showDashboard(state != null && state.getBoolean("viewingAppointments"));
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putBoolean("viewingAppointments", viewingAppointments);
        super.onSaveInstanceState(outState);
    }

    private void showAuth(boolean registering) {
        newScreen();
        heading("Rural Clinic", "Book a visit at a participating clinic.");
        LinearLayout panel = card(screen);
        label(panel, registering ? "Create account" : "Patient sign in", 22, true);

        EditText email = field(panel, "Email address",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText password = field(panel, "Password",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        TextView status = label(panel, "", 14, false);
        Button submit = button(panel, registering ? "Create account" : "Sign in", true);
        Button switchMode = button(panel, registering ? "Back to sign in" : "Create an account", false);
        switchMode.setOnClickListener(view -> showAuth(!registering));
        LinearLayout authScreen = screen;
        submit.setOnClickListener(view -> {
            String address = email.getText().toString().trim();
            String secret = password.getText().toString();
            if (!Patterns.EMAIL_ADDRESS.matcher(address).matches()) {
                email.setError("Enter a valid email address");
                return;
            }
            if (secret.length() < 6) {
                password.setError("Use at least 6 characters");
                return;
            }
            submit.setEnabled(false);
            switchMode.setEnabled(false);
            status.setText("Connecting to Firebase…");
            Task<AuthResult> task = registering
                    ? auth.createUserWithEmailAndPassword(address, secret)
                    : auth.signInWithEmailAndPassword(address, secret);
            task.addOnCompleteListener(result -> {
                if (isDestroyed() || screen != authScreen) return;
                submit.setEnabled(true);
                switchMode.setEnabled(true);
                if (result.isSuccessful()) showDashboard(false);
                else status.setText(registering
                        ? "Could not create your account. Check your connection and try another email or password."
                        : "Could not sign in. Check your connection, email and password.");
            });
        });
    }

    private void showDashboard(boolean mine) {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            showAuth(false);
            return;
        }
        viewingAppointments = mine;
        newScreen();
        LinearLayout currentScreen = screen;
        heading("Rural Clinic", "Clinic appointments · India Standard Time");
        LinearLayout tabs = new LinearLayout(this);
        screen.addView(tabs);
        tab(tabs, "Find slots", !mine, () -> showDashboard(false));
        tab(tabs, "My visits", mine, () -> showDashboard(true));

        LinearLayout actions = new LinearLayout(this);
        screen.addView(actions);
        tab(actions, "Refresh", false, () -> showDashboard(mine));
        tab(actions, "Sign out", false, () -> {
            auth.signOut();
            showAuth(false);
        });

        label(screen, mine ? "My appointments" : "Upcoming clinic slots", 24, true);
        TextView status = label(screen, "Loading…", 15, false);
        LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        screen.addView(results);

        String uid = user.getUid();
        Task<QuerySnapshot> task = mine ? repository.appointments(uid) : repository.upcomingSlots();
        task.addOnCompleteListener(result -> {
            if (isDestroyed() || screen != currentScreen) return;
            if (!result.isSuccessful()) {
                status.setText("Could not load appointments. Check your connection and tap Refresh.");
                return;
            }
            int shown = 0;
            for (DocumentSnapshot doc : result.getResult()) {
                Timestamp startsAt = doc.getTimestamp("startsAt");
                String clinic = doc.getString("clinic");
                String service = doc.getString("service");
                if (startsAt == null || clinic == null || service == null) continue;
                if (!mine && !Boolean.FALSE.equals(doc.getBoolean("booked"))) continue;
                addVisit(results, doc.getId(), clinic, service, startsAt, uid, mine);
                shown++;
            }
            if (shown == 0) {
                status.setText(mine ? "You have no booked appointments." : "No open slots in the upcoming schedule.");
            } else {
                status.setVisibility(View.GONE);
            }
        });
    }

    private void addVisit(LinearLayout list, String slotId, String clinic, String service,
                          Timestamp startsAt, String uid, boolean mine) {
        LinearLayout panel = card(list);
        label(panel, clinic, 19, true);
        label(panel, service, 15, false);
        String time = DATE.format(startsAt.toDate().toInstant());
        label(panel, time, 16, true);
        if (startsAt.compareTo(Timestamp.now()) <= 0) {
            label(panel, "Past appointment", 14, false);
            return;
        }
        if (mine) label(panel, "Booked", 14, true);
        Button action = button(panel, mine ? "Cancel booking" : "Book appointment", !mine);
        action.setOnClickListener(view -> new AlertDialog.Builder(this)
                .setTitle(mine ? "Cancel this booking?" : "Confirm this appointment?")
                .setMessage(clinic + "\n" + time)
                .setNegativeButton("Back", null)
                .setPositiveButton(mine ? "Cancel booking" : "Confirm booking",
                        (dialog, which) -> changeBooking(uid, slotId, mine, action))
                .show());
    }

    private void changeBooking(String uid, String slotId, boolean cancel, Button action) {
        LinearLayout currentScreen = screen;
        action.setEnabled(false);
        Task<Void> task = cancel ? repository.cancel(uid, slotId) : repository.book(uid, slotId);
        task.addOnCompleteListener(result -> {
            if (isDestroyed() || screen != currentScreen) return;
            action.setEnabled(true);
            if (result.isSuccessful()) {
                notifyUser(cancel ? "Booking cancelled." : "Appointment booked.");
                showDashboard(true);
                return;
            }
            Exception failure = result.getException();
            if (failure instanceof FirebaseFirestoreException
                    && ((FirebaseFirestoreException) failure).getCode()
                        == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
                notifyUser(failure.getMessage());
                showDashboard(cancel);
            } else {
                notifyUser("Could not save the change. Refresh to check your bookings before retrying.");
            }
        });
    }

    private void newScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(PAPER);
        screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setPadding(dp(20), dp(22), dp(20), dp(28));
        scroll.addView(screen);
        setContentView(scroll);
    }

    private void heading(String title, String subtitle) {
        LinearLayout panel = card(screen);
        panel.setBackground(surface(GREEN, 20));
        label(panel, title, 32, true).setTextColor(Color.WHITE);
        label(panel, subtitle, 16, false).setTextColor(Color.WHITE);
    }

    private LinearLayout card(LinearLayout parent) {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(14), dp(16), dp(14));
        panel.setBackground(surface(Color.WHITE, 16));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(12);
        parent.addView(panel, params);
        return panel;
    }

    private TextView label(LinearLayout parent, String text, int size, boolean bold) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextColor(INK);
        label.setTextSize(size);
        if (bold) label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        label.setPadding(0, dp(3), 0, dp(5));
        parent.addView(label, new LinearLayout.LayoutParams(-1, -2));
        return label;
    }

    private EditText field(LinearLayout parent, String caption, int inputType) {
        TextView captionView = label(parent, caption, 15, true);
        EditText field = new EditText(this);
        field.setId(View.generateViewId());
        captionView.setLabelFor(field.getId());
        field.setSingleLine(true);
        field.setInputType(inputType);
        field.setTextSize(16);
        parent.addView(field, new LinearLayout.LayoutParams(-1, -2));
        return field;
    }

    private Button button(LinearLayout parent, String text, boolean primary) {
        Button button = styledButton(text, primary);
        parent.addView(button, new LinearLayout.LayoutParams(-1, -2));
        return button;
    }

    private void tab(LinearLayout row, String text, boolean primary, Runnable callback) {
        Button button = styledButton(text, primary);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
        params.setMargins(dp(2), 0, dp(2), 0);
        row.addView(button, params);
        button.setOnClickListener(view -> callback.run());
    }

    private Button styledButton(String text, boolean primary) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextColor(primary ? Color.WHITE : INK);
        button.setBackgroundTintList(ColorStateList.valueOf(primary ? GREEN : PALE));
        button.setMinHeight(dp(48));
        return button;
    }

    private GradientDrawable surface(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void notifyUser(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
