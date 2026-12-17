package com.example.financebuddy.ui.planner;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Typeface;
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
import com.example.financebuddy.data.entity.ScenarioItem;
import com.example.financebuddy.ui.common.Money;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * S3's expense items: drag ≡ to reorder, swipe sideways to remove (the screen offers Undo), tap to open.
 * Screen-reader users get the same through the Move up / Move down / Remove accessibility actions.
 * The list only reports what the user did; the screen saves it and redraws from Room.
 */
public final class PlanItemsList extends RecyclerView.Adapter<PlanItemsList.Row> {
    public interface Listener {
        void open(ScenarioItem item);
        /** The item ids in their new order, once a drag ends (or after an accessibility move). */
        void reorder(List<Long> ids);
        void remove(ScenarioItem item);
    }

    private final List<ScenarioItem> items;
    private final String currency;
    private final boolean editable;
    private final Listener listener;
    private final int muted;
    private ItemTouchHelper touch;

    private PlanItemsList(List<ScenarioItem> items, String currency, boolean editable, int muted, Listener listener) {
        this.items = new ArrayList<>(items); this.currency = currency; this.editable = editable; this.muted = muted; this.listener = listener;
    }

    /** Builds the list view. Its height wraps all rows, because it sits inside the screen's own scroll view. */
    public static RecyclerView create(Context context, List<ScenarioItem> items, String currency, boolean editable, int muted, Listener listener) {
        RecyclerView list = new FullHeight(context);
        list.setLayoutManager(new LinearLayoutManager(context));
        list.setNestedScrollingEnabled(false);
        list.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        PlanItemsList adapter = new PlanItemsList(items, currency, editable, muted, listener);
        list.setAdapter(adapter);
        if (editable) { adapter.touch = new ItemTouchHelper(adapter.new Gestures()); adapter.touch.attachToRecyclerView(list); }
        return list;
    }

    /**
     * Inside a ScrollView the list is measured "unspecified" but with the space left on screen as a hint, and
     * RecyclerView would lay out only that many rows. Dropping the hint lays out every row (a plan has few).
     */
    private static final class FullHeight extends RecyclerView {
        FullHeight(Context context) { super(context); }
        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            if (MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED) heightSpec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
            super.onMeasure(widthSpec, heightSpec);
        }
    }

    private List<Long> ids() { List<Long> ids = new ArrayList<>(); for (ScenarioItem i : items) ids.add(i.id); return ids; }

    @Override public int getItemCount() { return items.size(); }

    @NonNull @Override public Row onCreateViewHolder(@NonNull ViewGroup parent, int viewType) { return new Row(parent.getContext()); }

    @SuppressLint("ClickableViewAccessibility")
    @Override public void onBindViewHolder(@NonNull Row row, int position) {
        ScenarioItem i = items.get(position);
        row.name.setText(i.name);
        row.detail.setText((i.category.isEmpty() ? "" : i.category + " · ") + PlannerText.frequency(i.frequency, i.customInterval));
        row.amount.setText(Money.bare(i.realisticMinor, currency) + "\nrealistic");
        row.itemView.setOnClickListener(v -> listener.open(i));
        row.itemView.setContentDescription(i.name + ", " + row.detail.getText() + ", realistic " + Money.format(i.realisticMinor, currency));
        row.handle.setVisibility(editable ? View.VISIBLE : View.GONE);
        // Dragging starts from the handle only, so a long press or a scroll on the row never moves it by accident.
        row.handle.setOnTouchListener((v, e) -> { if (e.getActionMasked() == MotionEvent.ACTION_DOWN && touch != null) touch.startDrag(row); return false; });
        ViewCompat.removeAccessibilityAction(row.itemView, row.up);
        ViewCompat.removeAccessibilityAction(row.itemView, row.down);
        ViewCompat.removeAccessibilityAction(row.itemView, row.delete);
        row.up = row.down = row.delete = 0;
        if (!editable) return;
        if (position > 0) row.up = ViewCompat.addAccessibilityAction(row.itemView, "Move up", (v, a) -> moveBy(row, -1));
        if (position < items.size() - 1) row.down = ViewCompat.addAccessibilityAction(row.itemView, "Move down", (v, a) -> moveBy(row, 1));
        row.delete = ViewCompat.addAccessibilityAction(row.itemView, "Remove", (v, a) -> { listener.remove(i); return true; });
    }

    private boolean moveBy(Row row, int step) {
        int from = row.getBindingAdapterPosition(), to = from + step;
        if (from < 0 || to < 0 || to >= items.size()) return false;
        Collections.swap(items, from, to);
        listener.reorder(ids());
        return true;
    }

    private final class Gestures extends ItemTouchHelper.SimpleCallback {
        private List<Long> before;
        Gestures() { super(ItemTouchHelper.UP | ItemTouchHelper.DOWN, ItemTouchHelper.START | ItemTouchHelper.END); }
        @Override public boolean isLongPressDragEnabled() { return false; }
        @Override public void onSelectedChanged(RecyclerView.ViewHolder holder, int state) {
            super.onSelectedChanged(holder, state);
            if (state == ItemTouchHelper.ACTION_STATE_DRAG) before = ids();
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
            if (before != null && !before.equals(ids())) listener.reorder(ids());   // one save per drag
            before = null;
        }
        @Override public void onSwiped(@NonNull RecyclerView.ViewHolder holder, int direction) {
            int at = holder.getBindingAdapterPosition();
            if (at < 0) return;
            ScenarioItem gone = items.remove(at);
            notifyItemRemoved(at);
            listener.remove(gone);
        }
    }

    final class Row extends RecyclerView.ViewHolder {
        final TextView handle, name, detail, amount;
        int up, down, delete;
        Row(Context context) {
            super(new LinearLayout(context));
            float density = context.getResources().getDisplayMetrics().density;
            int dp8 = Math.round(8 * density);
            LinearLayout box = (LinearLayout) itemView;
            box.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            box.setGravity(Gravity.CENTER_VERTICAL);
            box.setMinimumHeight(Math.round(64 * density));
            box.setPadding(0, dp8 / 2, 0, dp8 / 2);
            android.util.TypedValue ripple = new android.util.TypedValue();
            context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
            box.setBackgroundResource(ripple.resourceId);
            handle = new TextView(context);
            handle.setText("≡"); handle.setTextSize(24); handle.setGravity(Gravity.CENTER);
            handle.setTextColor(muted);
            handle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            box.addView(handle, new LinearLayout.LayoutParams(Math.round(48 * density), Math.round(48 * density)));
            LinearLayout middle = new LinearLayout(context); middle.setOrientation(LinearLayout.VERTICAL);
            name = new TextView(context); name.setTextSize(16); name.setTypeface(Typeface.DEFAULT_BOLD);
            detail = new TextView(context); detail.setTextSize(13); detail.setTextColor(muted);
            middle.addView(name); middle.addView(detail);
            box.addView(middle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            amount = new TextView(context); amount.setTextSize(14); amount.setGravity(Gravity.END);
            amount.setPadding(dp8, 0, dp8, 0);
            box.addView(amount);
            box.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        }
    }
}
