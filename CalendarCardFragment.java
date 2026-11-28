package com.my.rnbarsic;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.cardview.widget.CardView;
import androidx.fragment.app.Fragment;

public class CalendarCardFragment extends Fragment {

    private ParserLogger logger;
    private CardView cardCalendar;
    private CardView cardDiary;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_calendar_card, container, false);

        try {
            logger = new ParserLogger(requireContext(), "CalendarCardFragment");
            logger.log("CalendarCardFragment created");
        } catch (Exception e) {
            e.printStackTrace();
        }

        cardCalendar = view.findViewById(R.id.cardCalendar);
        cardDiary = view.findViewById(R.id.cardDiary);

        if (cardCalendar != null) {
            cardCalendar.setOnClickListener(v -> {
                if (logger != null) logger.log("Card clicked - opening CalendarActivity");
                Intent intent = new Intent(getActivity(), CalendarActivity.class);
                startActivity(intent);
            });
        }

        if (cardDiary != null) {
            cardDiary.setOnClickListener(v -> {
                if (logger != null) logger.log("Card clicked - opening DiaryActivity");
                Intent intent = new Intent(getActivity(), DiaryActivity.class);
                startActivity(intent);
            });
        }

        return view;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (logger != null) {
            try {
                logger.close();
            } catch (Exception e) {
                e.printStackTrace();
            }
            logger = null;
        }
    }
}