package com.example.financebuddy.ui.common;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * P1.3: a list the user puts in order by dragging the ≡ handle. Screen-reader users get Move up, Move down and
 * Move to top as accessibility actions on each row's own tappable view. The list only reports the new order;
 * the screen saves it and redraws from Room. Rows are drawn by the screen, so any row design fits.
 */
public final class ReorderList<T> extends RecyclerView.Adapter<ReorderList<T>.Row> {
    public interface RowView<T> {
        /** Builds the row's content. Return the view that takes taps (it receives the move actions). */
        View draw(T item, LinearLayout into);
    }
    public interface Listener<T> { void reorder(List<T> inOrder); }

    private final List<T> items;
    private final RowView<T> rows;
    private final Listener<T> listener;
    private final String what;
    private final java.util.function.Function<T, String> name;
    private final int muted;
    private ItemTouchHelper touch;

    private ReorderList(List<T> items, RowView<T> rows, java.util.function.Function<T, String> name, String what, int muted, Listener<T> listener) {
        this.items = new ArrayList<>(items); this.rows = rows; this.name = name; this.what = what; this.muted = muted; this.listener = listener;
    }

    /** @param what the noun for announcements, e.g. "goal" */
    public static <T> RecyclerView create(Context context, List<T> items, RowView<T> rows, java.util.function.Function<T, String> name, String what, int muted, Listener<T> listener) {
        RecyclerView list = new FullHeight(context);
        list.setLayoutManager(new LinearLayoutManager(context));
        list.setNestedScrollingEnabled(false);
        list.setItemAnimator(null);   // rows redraw from Room after a save; no flicker
        list.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ReorderList<T> adapter = new ReorderList<>(items, rows, name, what, muted, listener);
        list.setAdapter(adapter);
        if (items.size() > 1) { adapter.touch = new ItemTouchHelper(adapter.new Gestures()); adapter.touch.attachToRecyclerView(list); }
        return list;
    }

    /** Lays out every row inside the screen's scroll view (lists here are short). */
    private static final class FullHeight extends RecyclerView {
        FullHeight(Context context) { super(context); }
        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            if (MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED) heightSpec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
            super.onMeasure(widthSpec, heightSpec);
        }
    }

    @Override public int getItemCount() { return items.size(); }
    @NonNull @Override public Row onCreateViewHolder(@NonNull ViewGroup parent, int type) { return new Row(parent.getContext()); }

    @SuppressLint("ClickableViewAccessibility")
    @Override public void onBindViewHolder(@NonNull Row row, int position) {
        T item = items.get(position);
        row.body.removeAllViews();
        View tappable = rows.draw(item, row.body);
        row.handle.setVisibility(items.size() > 1 ? View.VISIBLE : View.GONE);
        // Dragging starts from the handle only, so scrolling over a row never moves it.
        row.handle.setOnTouchListener((v, e) -> { if (e.getActionMasked() == MotionEvent.ACTION_DOWN && touch != null) touch.startDrag(row); return false; });
        if (tappable == null) return;
        if (position > 0) {
            ViewCompat.addAccessibilityAction(tappable, "Move up", (v, a) -> moveTo(row, position - 1));
            if (position > 1) ViewCompat.addAccessibilityAction(tappable, "Move to top", (v, a) -> moveTo(row, 0));
        }
        if (position < items.size() - 1) ViewCompat.addAccessibilityAction(tappable, "Move down", (v, a) -> moveTo(row, position + 1));
    }

    private boolean moveTo(Row row, int to) {
        int from = row.getBindingAdapterPosition();
        if (from < 0 || to < 0 || to >= items.size() || from == to) return false;
        T moved = items.remove(from);
        items.add(to, moved);
        notifyDataSetChanged();
        row.itemView.announceForAccessibility(name.apply(moved) + " moved to " + (to + 1) + " of " + items.size());
        listener.reorder(new ArrayList<>(items));
        return true;
    }

    private final class Gestures extends ItemTouchHelper.SimpleCallback {
        private List<T> before;
        Gestures() { super(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0); }
        @Override public boolean isLongPressDragEnabled() { return false; }
        @Override public void onSelectedChanged(RecyclerView.ViewHolder holder, int state) {
            super.onSelectedChanged(holder, state);
            if (state == ItemTouchHelper.ACTION_STATE_DRAG) { before = new ArrayList<>(items); if (holder != null) holder.itemView.setAlpha(0.85f); }
        }
        @Override public boolean onMove(@NonNull RecyclerView list, @NonNull RecyclerView.ViewHolder from, @NonNull RecyclerView.ViewHolder to) {
            int a = from.getBindingAdapterPosition(), b = to.getBindingAdapterPosition();
            if (a < 0 || b < 0) return false;
            Collections.swap(items, a, b);
            notifyItemMoved(a, b);
            return true;
        }
        @Override public void clearView(@NonNull RecyclerView list, @NonNull RecyclerView.ViewHolder holder) {
            super.clearView(list, holder);
            holder.itemView.setAlpha(1f);
            if (before != null && !before.equals(items)) listener.reorder(new ArrayList<>(items));   // one save per drag
            before = null;
        }
        @Override public void onSwiped(@NonNull RecyclerView.ViewHolder holder, int direction) { }
    }

    final class Row extends RecyclerView.ViewHolder {
        final TextView handle;
        final LinearLayout body;
        Row(Context context) {
            super(new LinearLayout(context));
            float density = context.getResources().getDisplayMetrics().density;
            LinearLayout box = (LinearLayout) itemView;
            box.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            box.setGravity(Gravity.CENTER_VERTICAL);
            handle = new TextView(context);
            handle.setText("≡"); handle.setTextSize(22); handle.setGravity(Gravity.CENTER); handle.setTextColor(muted);
            handle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);   // the row's actions replace it
            box.addView(handle, new LinearLayout.LayoutParams(Math.round(40 * density), Math.round(48 * density)));
            body = new LinearLayout(context); body.setOrientation(LinearLayout.VERTICAL);
            box.addView(body, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
    }
}
