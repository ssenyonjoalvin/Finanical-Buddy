package com.example.financebuddy.ui.main;

import com.example.financebuddy.MainActivity;
import com.example.financebuddy.databinding.ActivityMainBinding;
import com.example.financebuddy.ui.FinanceViewModel;
import com.example.financebuddy.ui.ScenarioScreen;
import com.example.financebuddy.ui.ScenarioViewModel;
import com.example.financebuddy.ui.common.Ui;
import java.time.LocalDate;

/**
 * The state MainActivity and its screens share: which screen is open, the filters and the latest data.
 * One instance per activity. (4.1 step 2: these were MainActivity's private fields.)
 */
public final class Shell {
    public final MainActivity host;
    public final Ui ui;
    public ActivityMainBinding binding;
    public FinanceViewModel model;
    public ScenarioViewModel scenarioModel;
    public ScenarioScreen scenarioScreen;
    /** S2, screen 11. */
    public com.example.financebuddy.ui.planner.NewScenarioScreen newScenario;
    public FinanceViewModel.State data = new FinanceViewModel.State();
    public int screen = 0;
    /** The Goals page: 0 Goals, 1 Wish list. Saved across rotation. */
    public int goalsSegment = 0;
    /** The scenario shown on screen 10 (S3). */
    public long scenarioId;
    /** Debts' payoff plan (4.5): 0 snowball, 1 avalanche; the extra amount as typed. */
    public int payoffStrategy;
    public String payoffExtra = "";
    /** The Money page: 0 Money, 1 History. Saved across rotation. */
    public int moneyTab;
    /** UI refresh, Activity: search field shown; pill filter 0 all, 1 income, 2 expenses. */
    public boolean activitySearch; public int activityFilter;
    /** UI refresh, Debts: sort pill 0 priority, 1 smallest first, 2 highest rate. */
    public int debtSort;
    public DebtPayoffCard payoff;
    /** Phase 5: More › Import statement (screen 17). */
    public StatementImportScreen statementImport;
    /** Home spending chart: 0 week, 1 month, 2 year. */
    public int homeChart = 1;
    /** Home: charts and insights shown. Goals: the drag-to-reorder list shown. */
    public boolean homeDetails, goalsReorder;
    /** The visible screen's column (from its ScreenFragment); null between screens. */
    public android.widget.LinearLayout content;
    public androidx.navigation.NavController nav;
    public String currency = "UGX", period = "This month", query = "";
    public LocalDate customStart = LocalDate.now().withDayOfMonth(1), customEnd = LocalDate.now();
    public boolean backupExport;
    public com.example.financebuddy.platform.AppLockController lock;
    /** Light-theme colours; MainActivity swaps them for dark mode before creating the screens. */
    public int GREEN = 0xff167354, RED = 0xffbb3535, ORANGE = 0xff9a5b10;

    public AppScreen common;
    public OverviewScreen overviewScreen;
    public ActivityScreen activityScreen;
    public GoalsScreen goalsScreen;
    /** Goals › Wish list. */
    public WishlistScreen wishlistScreen;
    public MoreScreen moreScreen;
    public DebtsScreen debtsScreen;
    public WalletsScreen walletsScreen;
    public SchedulesScreen schedulesScreen;
    /** Settings › Categories (screen 20). */
    public CategoriesScreen categoriesScreen;
    /** Past spending per day, week or month (screen 21). */
    public SpendingLogScreen spendingLogScreen;
    /** The day's spending to tick, on Home and Routine. */
    public DayChecklist dayChecklist;
    /** Refocus P1.1: the Money tab. */
    public MoneyScreen moneyScreen;
    /** P1.2: decide what new money is for. */
    public AllocateScreen allocateScreen;

    public final com.example.financebuddy.ui.common.HomeWidgets homeWidgets;
    /** UI refresh kit: icons, rows, pills, the main button, sheets, steps, motion. */
    public final com.example.financebuddy.ui.common.Kit kit;
    public Shell(MainActivity host) { this.host = host; ui = new Ui(host); homeWidgets = new com.example.financebuddy.ui.common.HomeWidgets(ui); kit = new com.example.financebuddy.ui.common.Kit(ui); }

    /**
     * Whether the floating + belongs on a screen. Screens that list one kind of thing have their own labelled add
     * button at the top (Goals 3, Debts 5, Bills 6, Plans 7, the plan page 10, Categories 20), so + would only repeat it.
     * Pages for filling in or deciding one thing (new plan 11, which has "+ Add row", payoff plan 16, Allocate 19) have none: + would cover their own buttons.
     */
    static boolean showsAddButton(int screen) {
        switch (screen) { case 3: case 5: case 6: case 7: case 10: case 11: case 16: case 19: case 20: return false; default: return true; }
    }
    /** Shows or hides + for the current screen. Every place that brings + back must use this, never show() directly. */
    public void syncAddButton() {
        if (!showsAddButton(screen)) { binding.addButton.hide(); return; }
        boolean filter = showsFilter();
        binding.addButton.setIconResource(filter ? com.example.financebuddy.R.drawable.ic_k_filter : com.example.financebuddy.R.drawable.ic_k_add);
        if (filter) { binding.addButton.setText("Filter"); binding.addButton.setContentDescription("Filter the history"); binding.addButton.show(); return; }
        boolean expense = addsExpense(screen);
        binding.addButton.setText(expense ? "Expense" : "Add");
        binding.addButton.setContentDescription(expense ? "Record an expense" : "Add");
        binding.addButton.show();
    }
    /** On the history the floating button filters the list instead of adding to it, and stays while scrolling. */
    public boolean showsFilter() { return screen == 2 || screen == 18 && moneyTab == 1; }
    /** Home, Activity, Routine, Money and the spending log: + goes straight to the quick expense sheet, and says so. */
    public static boolean addsExpense(int screen) { return screen == 0 || screen == 2 || screen == 9 || screen == 18 || screen == 21; }

    /** Call once, after the colours are final. */
    public void createScreens() {
        common = new AppScreen(this) {};
        overviewScreen = new OverviewScreen(this);
        moneyScreen = new MoneyScreen(this);
        allocateScreen = new AllocateScreen(this);
        activityScreen = new ActivityScreen(this);
        goalsScreen = new GoalsScreen(this);
        wishlistScreen = new WishlistScreen(this);
        moreScreen = new MoreScreen(this);
        debtsScreen = new DebtsScreen(this);
        payoff = new DebtPayoffCard(this);
        statementImport = new StatementImportScreen(this);
        walletsScreen = new WalletsScreen(this);
        schedulesScreen = new SchedulesScreen(this);
        categoriesScreen = new CategoriesScreen(this);
        dayChecklist = new DayChecklist(this);
        spendingLogScreen = new SpendingLogScreen(this);
    }
}
