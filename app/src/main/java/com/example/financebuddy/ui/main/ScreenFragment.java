package com.example.financebuddy.ui.main;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.R;

/**
 * One navigation destination. It owns a scroll view and an empty column; MainActivity draws the
 * screen named by the "screen" argument into that column whenever it becomes visible or the data changes.
 */
public class ScreenFragment extends Fragment {
    private LinearLayout content;

    @Override public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle saved) {
        View view = inflater.inflate(R.layout.fragment_screen, container, false);
        content = view.findViewById(R.id.content);
        // The + button hides while scrolling down so it never covers the rows being read; it returns on the way up.
        view.findViewById(R.id.scroll).setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
            com.google.android.material.floatingactionbutton.FloatingActionButton add = ((MainActivity) requireActivity()).shell().binding.addButton;
            if (y > oldY + 4) add.hide(); else if (y < oldY - 4 || y == 0) add.show();
        });
        return view;
    }
    @Override public void onStart() {
        super.onStart();
        ((MainActivity) requireActivity()).shell().binding.addButton.show();
        ((MainActivity) requireActivity()).show(requireArguments().getInt("screen"), content);
    }
    @Override public void onDestroyView() {
        ((MainActivity) requireActivity()).hide(content);
        content = null;
        super.onDestroyView();
    }
}
