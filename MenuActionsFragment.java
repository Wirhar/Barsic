package com.my.rnbarsic;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.cardview.widget.CardView;
import androidx.fragment.app.Fragment;

import java.util.ArrayList;

public class MenuActionsFragment extends Fragment {

    private CardView cardBrowser;
    private CardView cardFileManager;
    private CardView cardNewDocument;
    private ParserLogger logger;
    private boolean isLocked = false;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.page_menu_actions, container, false);

        try {
            logger = new ParserLogger(requireContext(), "MenuActionsFragment");
            logger.log("MenuActionsFragment created");
        } catch (Exception e) {
            e.printStackTrace();
        }

        initViews(view);
        setupListeners();

        return view;
    }

    private void initViews(View view) {
        cardBrowser = view.findViewById(R.id.cardBrowser);
        cardFileManager = view.findViewById(R.id.cardFileManager);
        cardNewDocument = view.findViewById(R.id.cardNewDocument);
    }

    private void setupListeners() {
        if (cardBrowser != null) {
            cardBrowser.setOnClickListener(v -> {
                if (isLocked) {
                    if (logger != null) logger.log("Browser click blocked - app is locked");
                    return;
                }
                if (logger != null) logger.log("Opening browser");
                Intent intent = new Intent(requireContext(), MAS_www.class);
                intent.putExtra("urlkey", "https://www.yandex.ru/");
                intent.putExtra("list", new ArrayList<>());
                startActivity(intent);
            });
        }

        if (cardFileManager != null) {
            cardFileManager.setOnClickListener(v -> {
                if (isLocked) {
                    if (logger != null) logger.log("FileManager click blocked - app is locked");
                    return;
                }
                if (logger != null) logger.log("Opening file explorer");
                Intent intent = new Intent(requireContext(), MAS_FileExplorer.class);
                startActivity(intent);
            });
        }

        if (cardNewDocument != null) {
            cardNewDocument.setOnClickListener(v -> {
                if (isLocked) {
                    if (logger != null) logger.log("NewDocument click blocked - app is locked");
                    return;
                }
                if (logger != null) logger.log("Creating new document");
                MAS_TextEditor.newDocument(requireContext());
            });
        }
    }

    public void updateLockState(boolean locked) {
        this.isLocked = locked;
        boolean enabled = !locked;
        float alpha = enabled ? 1.0f : 0.5f;

        if (cardBrowser != null) {
            cardBrowser.setEnabled(enabled);
            cardBrowser.setAlpha(alpha);
        }
        if (cardFileManager != null) {
            cardFileManager.setEnabled(enabled);
            cardFileManager.setAlpha(alpha);
        }
        if (cardNewDocument != null) {
            cardNewDocument.setEnabled(enabled);
            cardNewDocument.setAlpha(alpha);
        }
        
        if (logger != null) {
            logger.log("MenuActionsFragment lock state updated: " + (locked ? "LOCKED" : "UNLOCKED"));
        }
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