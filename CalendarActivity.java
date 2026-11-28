package com.my.rnbarsic;

import android.os.Bundle;
import android.view.MenuItem;

import androidx.appcompat.app.AppCompatActivity;

public class CalendarActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_calendar);

        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("📅 Календарь");
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        // Добавляем фрагмент календаря
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.calendarContainer, new CalendarFragment())
                .commit();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}