package com.my.rnbarsic;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class CalendarAdapter extends BaseAdapter {
    private Context context;
    private Calendar calendar;
    private List<Date> days;
    private long selectedDate;
    private OnDateSelectedListener onDateSelectedListener;
    private OnDateLongClickListener onDateLongClickListener;
    private CalendarStorageManager storageManager;

    public interface OnDateSelectedListener {
        void onDateSelected(long date);
    }

    public interface OnDateLongClickListener {
        void onDateLongClick(long date);
    }

    public CalendarAdapter(Context context, Calendar calendar, long selectedDate,
                           OnDateSelectedListener onDateSelectedListener,
                           OnDateLongClickListener onDateLongClickListener) {
        this.context = context;
        this.calendar = calendar;
        this.selectedDate = selectedDate;
        this.onDateSelectedListener = onDateSelectedListener;
        this.onDateLongClickListener = onDateLongClickListener;
        this.storageManager = new CalendarStorageManager(context);
        updateDays();
    }

    public void setCalendar(Calendar calendar) {
        this.calendar = calendar;
        updateDays();
        notifyDataSetChanged();
    }

    public void setSelectedDate(long selectedDate) {
        this.selectedDate = selectedDate;
        notifyDataSetChanged();
    }

    private void updateDays() {
        days = new ArrayList<>();
        
        Calendar cal = (Calendar) calendar.clone();
        cal.set(Calendar.DAY_OF_MONTH, 1);
        int firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK);
        
        int offset = firstDayOfWeek - Calendar.MONDAY;
        if (offset < 0) offset += 7;
        
        for (int i = 0; i < offset; i++) {
            days.add(null);
        }
        
        int daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH);
        for (int i = 1; i <= daysInMonth; i++) {
            Calendar dayCal = (Calendar) cal.clone();
            dayCal.set(Calendar.DAY_OF_MONTH, i);
            days.add(dayCal.getTime());
        }
    }

    @Override
    public int getCount() {
        return days.size();
    }

    @Override
    public Object getItem(int position) {
        return days.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        if (convertView == null) {
            convertView = LayoutInflater.from(context).inflate(R.layout.item_calendar_day, parent, false);
        }

        TextView dayText = convertView.findViewById(R.id.dayText);
        TextView eventCountText = convertView.findViewById(R.id.eventCountText);
        View indicatorView = convertView.findViewById(R.id.eventIndicator);

        Date date = days.get(position);
        
        if (date == null) {
            dayText.setText("");
            eventCountText.setVisibility(View.GONE);
            indicatorView.setVisibility(View.GONE);
            convertView.setBackgroundColor(0);
            convertView.setClickable(false);
            return convertView;
        }

        SimpleDateFormat dayFormat = new SimpleDateFormat("d", Locale.getDefault());
        dayText.setText(dayFormat.format(date));

        long dayStart = getStartOfDay(date.getTime());
        int eventCount = storageManager.getEventCountForDate(dayStart);
        
        if (eventCount > 0) {
            indicatorView.setVisibility(View.VISIBLE);
            eventCountText.setText(String.valueOf(eventCount));
            eventCountText.setVisibility(View.VISIBLE);
        } else {
            indicatorView.setVisibility(View.GONE);
            eventCountText.setVisibility(View.GONE);
        }

        if (getStartOfDay(date.getTime()) == getStartOfDay(selectedDate)) {
            convertView.setBackgroundColor(context.getColor(android.R.color.holo_blue_light));
            dayText.setTextColor(context.getColor(android.R.color.white));
        } else {
            convertView.setBackgroundColor(0);
            dayText.setTextColor(context.getColor(android.R.color.white));
        }

        long today = getStartOfDay(System.currentTimeMillis());
        if (getStartOfDay(date.getTime()) == today && getStartOfDay(date.getTime()) != getStartOfDay(selectedDate)) {
            convertView.setBackgroundColor(context.getColor(android.R.color.holo_blue_dark));
        }

        convertView.setOnClickListener(v -> {
            if (onDateSelectedListener != null) {
                onDateSelectedListener.onDateSelected(dayStart);
            }
        });

        convertView.setOnLongClickListener(v -> {
            if (onDateLongClickListener != null) {
                onDateLongClickListener.onDateLongClick(dayStart);
                return true;
            }
            return false;
        });

        return convertView;
    }

    private long getStartOfDay(long timestamp) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(timestamp);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }
}