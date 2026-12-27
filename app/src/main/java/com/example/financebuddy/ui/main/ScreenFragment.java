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
            Shell app = ((MainActivity) requireActivity()).shell();
            if (app.showsFilter()) return;   // the filter stays within reach
            if (y > oldY + 4) app.binding.addButton.hide(); else if (y < oldY - 4 || y == 0) app.syncAddButton();
        });
        if (requireArguments().getInt("screen") == 21) ((MainActivity) requireActivity()).shell().spendingLogScreen.handleBack(getViewLifecycleOwner());
        if (requireArguments().getInt("screen") == 18) ((MainActivity) requireActivity()).shell().moneyScreen.handleBack(getViewLifecycleOwner());
        if (requireArguments().getInt("screen") == 3) ((MainActivity) requireActivity()).shell().goalsScreen.handleBack(getViewLifecycleOwner());
        return view;
    }
    @Override public void onStart() {
        super.onStart();
        ((MainActivity) requireActivity()).show(requireArguments().getInt("screen"), content);
        ((MainActivity) requireActivity()).shell().syncAddButton();   // after show(): it reads the screen just drawn
    }
    @Override public void onDestroyView() {
        ((MainActivity) requireActivity()).hide(content);
        content = null;
        super.onDestroyView();
    }
}
