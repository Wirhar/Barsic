package com.my.rnbarsic;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.cardview.widget.CardView;
import androidx.fragment.app.Fragment;

public class EmptyFragment extends Fragment {

    private ParserLogger logger;
    private CardView cardMotorList;
    private CardView cardTechUnitList;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.page_empty, container, false);

        try {
            logger = new ParserLogger(requireContext(), "EmptyFragment");
            logger.log("EmptyFragment created");
        } catch (Exception e) {
            e.printStackTrace();
        }

        cardMotorList = view.findViewById(R.id.cardMotorList);
        cardTechUnitList = view.findViewById(R.id.cardTechUnitList);

        if (cardMotorList != null) {
            cardMotorList.setOnClickListener(v -> {
                if (logger != null) logger.log("Card clicked - opening MotorListActivity");
                Intent intent = new Intent(getActivity(), MotorListActivity.class);
                startActivity(intent);
            });
        }

        if (cardTechUnitList != null) {
            cardTechUnitList.setOnClickListener(v -> {
                if (logger != null) logger.log("Card clicked - opening TechUnitListActivity");
                Intent intent = new Intent(getActivity(), TechUnitListActivity.class);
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