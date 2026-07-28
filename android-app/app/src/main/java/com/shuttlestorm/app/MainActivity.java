package com.shuttlestorm.app;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private static final String BASE_URL = "http://10.0.2.2:5000"; // keep in sync with ApiClient

    private RecyclerView sessionsRecycler;
    private RecyclerView rosterRecycler;
    private SessionAdapter sessionAdapter;
    private RosterAdapter rosterAdapter;
    private SwipeRefreshLayout swipeRefresh;

    private final List<Session> sessions = new ArrayList<>();
    private final List<Booking> rosterItems = new ArrayList<>();

    private String selectedSessionId = null;
    private String selectedLevel = null;
    private String rosterSessionId = "sat-am";

    private EditText inpName, inpPhone;
    private Button btnReserve, btnLvlBeginner, btnLvlIntermediate, btnLvlAdvanced;
    private Button btnTabBook, btnTabRoster;
    private Button btnRosterSatAm, btnRosterSatPm, btnRosterSun;
    private TextView rosterCount;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        bindViews();
        setupSessionsList();
        setupRosterList();
        setupListeners();

        loadSessions();
        loadRoster();
    }

    private void bindViews() {
        sessionsRecycler = findViewById(R.id.sessions_recycler);
        rosterRecycler = findViewById(R.id.roster_recycler);
        swipeRefresh = findViewById(R.id.swipe_refresh);

        inpName = findViewById(R.id.inp_name);
        inpPhone = findViewById(R.id.inp_phone);
        btnReserve = findViewById(R.id.btn_reserve);

        btnLvlBeginner = findViewById(R.id.btn_lvl_beginner);
        btnLvlIntermediate = findViewById(R.id.btn_lvl_intermediate);
        btnLvlAdvanced = findViewById(R.id.btn_lvl_advanced);

        btnTabBook = findViewById(R.id.btn_tab_book);
        btnTabRoster = findViewById(R.id.btn_tab_roster);

        btnRosterSatAm = findViewById(R.id.btn_roster_sat_am);
        btnRosterSatPm = findViewById(R.id.btn_roster_sat_pm);
        btnRosterSun = findViewById(R.id.btn_roster_sun);

        rosterCount = findViewById(R.id.roster_count);
    }

    private void setupSessionsList() {
        sessionAdapter = new SessionAdapter(sessions, session -> {
            selectedSessionId = session.id;
            sessionAdapter.setSelected(session.id);
            updateReserveButtonState();
        });
        sessionsRecycler.setLayoutManager(new LinearLayoutManager(this));
        sessionsRecycler.setAdapter(sessionAdapter);
    }

    private void setupRosterList() {
        rosterAdapter = new RosterAdapter(rosterItems);
        rosterRecycler.setLayoutManager(new LinearLayoutManager(this));
        rosterRecycler.setAdapter(rosterAdapter);
    }

    private void setupListeners() {
        btnTabBook.setOnClickListener(v -> showTab(true));
        btnTabRoster.setOnClickListener(v -> showTab(false));

        btnLvlBeginner.setOnClickListener(v -> pickLevel("Beginner"));
        btnLvlIntermediate.setOnClickListener(v -> pickLevel("Intermediate"));
        btnLvlAdvanced.setOnClickListener(v -> pickLevel("Advanced"));

        btnReserve.setOnClickListener(v -> submitBooking());

        btnRosterSatAm.setOnClickListener(v -> pickRosterSession("sat-am", btnRosterSatAm));
        btnRosterSatPm.setOnClickListener(v -> pickRosterSession("sat-pm", btnRosterSatPm));
        btnRosterSun.setOnClickListener(v -> pickRosterSession("sun-af", btnRosterSun));

        findViewById(R.id.btn_export).setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(BASE_URL + "/api/export"));
            startActivity(intent);
        });

        findViewById(R.id.btn_clear_all).setOnClickListener(v ->
                new androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle("Clear ALL bookings?")
                        .setMessage("This cannot be undone.")
                        .setPositiveButton("Clear", (d, w) -> clearAllBookings())
                        .setNegativeButton("Cancel", null)
                        .show());

        swipeRefresh.setOnRefreshListener(() -> {
            loadSessions();
            loadRoster();
        });

        inpName.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateReserveButtonState();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
    }

    private void showTab(boolean book) {
        findViewById(R.id.book_container).setVisibility(book ? android.view.View.VISIBLE : android.view.View.GONE);
        findViewById(R.id.roster_container).setVisibility(book ? android.view.View.GONE : android.view.View.VISIBLE);

        btnTabBook.setBackgroundTintList(getColorStateList(book ? R.color.lime : R.color.card));
        btnTabBook.setTextColor(getColor(book ? R.color.dark : R.color.white));
        btnTabRoster.setBackgroundTintList(getColorStateList(book ? R.color.card : R.color.lime));
        btnTabRoster.setTextColor(getColor(book ? R.color.white : R.color.dark));

        if (!book) loadRoster();
    }

    private void pickLevel(String level) {
        selectedLevel = level;
        resetLevelButton(btnLvlBeginner);
        resetLevelButton(btnLvlIntermediate);
        resetLevelButton(btnLvlAdvanced);

        Button chosen = level.equals("Beginner") ? btnLvlBeginner
                : level.equals("Intermediate") ? btnLvlIntermediate : btnLvlAdvanced;
        chosen.setBackgroundTintList(getColorStateList(R.color.lime_dark));
        chosen.setTextColor(getColor(R.color.dark));

        updateReserveButtonState();
    }

    private void resetLevelButton(Button b) {
        b.setBackgroundTintList(getColorStateList(R.color.card));
        b.setTextColor(getColor(R.color.white));
    }

    private void pickRosterSession(String id, Button chosen) {
        rosterSessionId = id;
        resetLevelButton(btnRosterSatAm); // reuse same styling helper
        resetLevelButton(btnRosterSatPm);
        resetLevelButton(btnRosterSun);
        chosen.setBackgroundTintList(getColorStateList(R.color.lime));
        chosen.setTextColor(getColor(R.color.dark));
        loadRoster();
    }

    private void updateReserveButtonState() {
        String name = inpName.getText().toString().trim();
        btnReserve.setEnabled(selectedSessionId != null && selectedLevel != null && name.length() > 1);
    }

    private void loadSessions() {
        ApiClient.fetchSessions(new ApiClient.Callback<List<Session>>() {
            @Override
            public void onSuccess(List<Session> result) {
                sessions.clear();
                sessions.addAll(result);
                sessionAdapter.notifyDataSetChanged();
                swipeRefresh.setRefreshing(false);
            }

            @Override
            public void onError(String message) {
                swipeRefresh.setRefreshing(false);
                toast(message);
            }
        });
    }

    private void loadRoster() {
        ApiClient.fetchRoster(rosterSessionId, new ApiClient.Callback<List<Booking>>() {
            @Override
            public void onSuccess(List<Booking> result) {
                rosterItems.clear();
                rosterItems.addAll(result);
                rosterAdapter.notifyDataSetChanged();
                rosterCount.setText(result.size() + " / 24 players booked");
                swipeRefresh.setRefreshing(false);
            }

            @Override
            public void onError(String message) {
                swipeRefresh.setRefreshing(false);
                toast(message);
            }
        });
    }

    private void submitBooking() {
        String name = inpName.getText().toString().trim();
        String phone = inpPhone.getText().toString().trim();

        if (name.isEmpty() || selectedSessionId == null || selectedLevel == null) {
            toast("Please fill all required fields");
            return;
        }

        btnReserve.setEnabled(false);
        btnReserve.setText("Saving...");

        ApiClient.createBooking(selectedSessionId, name, phone, selectedLevel, new ApiClient.Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                btnReserve.setText("⚡ RESERVE MY SPOT — 15 AED");
                toast("⚡ Spot reserved! See you on court!");
                inpName.setText("");
                inpPhone.setText("");
                selectedSessionId = null;
                selectedLevel = null;
                sessionAdapter.setSelected(null);
                resetLevelButton(btnLvlBeginner);
                resetLevelButton(btnLvlIntermediate);
                resetLevelButton(btnLvlAdvanced);
                updateReserveButtonState();
                loadSessions();
            }

            @Override
            public void onError(String message) {
                btnReserve.setText("⚡ RESERVE MY SPOT — 15 AED");
                updateReserveButtonState();
                toast(message);
            }
        });
    }

    private void clearAllBookings() {
        ApiClient.clearAll(new ApiClient.Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                toast("All bookings cleared");
                loadSessions();
                loadRoster();
            }

            @Override
            public void onError(String message) {
                toast(message);
            }
        });
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}
