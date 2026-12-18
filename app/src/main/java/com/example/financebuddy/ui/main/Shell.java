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
    /** Plan tab: 0 Budgets, 1 Planner. Goals & Debts tab: 0 Goals, 1 Debts. Saved across rotation. */
    public int planSegment = 0, goalsSegment = 0;
    /** The scenario shown on screen 10 (S3). */
    public long scenarioId;
    /** The daily session shown on screen 15 (S8). */
    public long dailyId;
    /** Debts' payoff plan (4.5): 0 snowball, 1 avalanche; the extra amount as typed. */
    public int payoffStrategy;
    public String payoffExtra = "";
    /** UI refresh, Activity: search field shown; pill filter 0 all, 1 income, 2 expenses. */
    public boolean activitySearch; public int activityFilter;
    /** UI refresh, Budgets: which budget is shown in full (null = the first). */
    public Long selectedBudget;
    /** UI refresh, Debts: sort pill 0 priority, 1 smallest first, 2 highest rate. */
    public int debtSort;
    /** 4.6: which period each repeating budget card shows, as an offset from the current one (0 = now). */
    public final java.util.Map<Long, Integer> periodOffsets = new java.util.HashMap<>();
    public DebtPayoffCard payoff;
    /** Phase 5: More › Import statement (screen 17). */
    public StatementImportScreen statementImport;
    /** Home spending chart: 0 week, 1 month, 2 year. */
    public int homeChart = 1;
    /** Set by Home's "Plan day": open the daily sessions once the planner is on screen. */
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
    public BudgetsScreen budgetsScreen;
    public ActivityScreen activityScreen;
    public GoalsScreen goalsScreen;
    public MoreScreen moreScreen;
    public DebtsScreen debtsScreen;
    public WalletsScreen walletsScreen;
    public SchedulesScreen schedulesScreen;
    /** Refocus P1.1: the Money tab. */
    public MoneyScreen moneyScreen;
    /** P1.2: decide what new money is for. */
    public AllocateScreen allocateScreen;

    public final com.example.financebuddy.ui.common.HomeWidgets homeWidgets;
    /** UI refresh kit: icons, rows, pills, the main button, sheets, steps, motion. */
    public final com.example.financebuddy.ui.common.Kit kit;
    public Shell(MainActivity host) { this.host = host; ui = new Ui(host); homeWidgets = new com.example.financebuddy.ui.common.HomeWidgets(ui); kit = new com.example.financebuddy.ui.common.Kit(ui); }

    /** Call once, after the colours are final. */
    public void createScreens() {
        common = new AppScreen(this) {};
        overviewScreen = new OverviewScreen(this);
        moneyScreen = new MoneyScreen(this);
        allocateScreen = new AllocateScreen(this);
        budgetsScreen = new BudgetsScreen(this);
        activityScreen = new ActivityScreen(this);
        goalsScreen = new GoalsScreen(this);
        moreScreen = new MoreScreen(this);
        debtsScreen = new DebtsScreen(this);
        payoff = new DebtPayoffCard(this);
        statementImport = new StatementImportScreen(this);
        walletsScreen = new WalletsScreen(this);
        schedulesScreen = new SchedulesScreen(this);
    }
}
