package com.glowup.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.animation.ValueAnimator;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class DailyToolsActivity extends Activity {
    static final String EXTRA_PAGE = "daily_tools_page";
    static final int PAGE_TASKS = 0, PAGE_MEALS = 1;
    private static final int BG=0xFF080B09, SURFACE=0xFF111813, SURFACE_2=0xFF17211A;
    private static final int LINE=0xFF28352B, LIME=0xFFB8FF3B, GREEN=0xFF84D890;
    private static final int WHITE=0xFFF4F7F2, MUTED=0xFF9AA69D, DIM=0xFF7D8A80;
    private static final int NOTIFICATION_REQUEST=74;
    private GlowDb db;
    private LinearLayout root, pageContent;
    private TextView pageTitle, searchStatus;
    private LinearLayout searchResults;
    private EditText searchField;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private Runnable pendingSearch;
    private int searchGeneration, page=PAGE_TASKS;
    private int renderedPage=-1;
    private String searchQuery="";
    private Calendar taskDate=Calendar.getInstance(), mealDate=Calendar.getInstance();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        db=new GlowDb(this);
        page=getIntent().getIntExtra(EXTRA_PAGE,PAGE_TASKS);
        if(page!=PAGE_MEALS)page=PAGE_TASKS;
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        if(Build.VERSION.SDK_INT>=29)getWindow().setNavigationBarContrastEnforced(false);
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        root=column();root.setBackgroundColor(BG);root.setFocusableInTouchMode(true);setContentView(root);
        getWindow().getDecorView().setOnApplyWindowInsetsListener((view,insets)->{
            if(Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars());root.setPadding(bars.left,bars.top,bars.right,bars.bottom);}
            else root.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });
        getWindow().getDecorView().requestApplyInsets();
        render();
    }

    @Override protected void onDestroy() {
        if(pendingSearch!=null)handler.removeCallbacks(pendingSearch);
        searchGeneration++;
        if(db!=null)db.close();
        super.onDestroy();
    }

    private void render() {
        root.removeAllViews();
        LinearLayout header=row();header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(16),dp(7),dp(16),dp(7));
        Button back=button("Back",SURFACE_2,WHITE,12,true);back.setContentDescription("Return to GlowUp home");
        back.setOnClickListener(v->finish());header.addView(back,new LinearLayout.LayoutParams(dp(66),dp(46)));
        LinearLayout heading=column();heading.setPadding(dp(11),0,0,0);
        pageTitle=tx(page==PAGE_TASKS?"Today's notes":"Meals",19,WHITE,true);heading.addView(pageTitle);
        TextView sub=tx(page==PAGE_TASKS?"DAILY LIST":"NUTRITION LOG",9,GREEN,true);sub.setLetterSpacing(.12f);heading.addView(sub);
        header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));root.addView(header,new LinearLayout.LayoutParams(-1,dp(62)));
        ScrollView scroll=new ScrollView(this);scroll.setClipToPadding(false);scroll.setVerticalScrollBarEnabled(false);
        pageContent=column();pageContent.setPadding(dp(20),dp(14),dp(20),dp(26));
        if(page==PAGE_TASKS)renderTasks(pageContent);else renderMeals(pageContent);
        scroll.addView(pageContent,new ScrollView.LayoutParams(-1,-2));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        int previousPage=renderedPage;
        if(previousPage>=0&&previousPage!=page)animatePageTransition(scroll,previousPage,page);
        root.addView(buildSectionNav(),new LinearLayout.LayoutParams(-1,dp(68)));
        renderedPage=page;
    }

    private View buildSectionNav() {
        LinearLayout nav=row();nav.setGravity(Gravity.CENTER);nav.setPadding(dp(10),dp(7),dp(10),dp(6));nav.setBackground(shape(SURFACE,LINE,15,true));
        Button tasks=button("To-do",page==PAGE_TASKS?0xFF26341D:SURFACE_2,page==PAGE_TASKS?LIME:WHITE,13,page==PAGE_TASKS);
        Button meals=button("Meals",page==PAGE_MEALS?0xFF26341D:SURFACE_2,page==PAGE_MEALS?LIME:WHITE,13,page==PAGE_MEALS);
        nav.addView(tasks,new LinearLayout.LayoutParams(0,-1,1));
        LinearLayout.LayoutParams mealsLp=new LinearLayout.LayoutParams(0,-1,1);mealsLp.leftMargin=dp(8);nav.addView(meals,mealsLp);
        tasks.setOnClickListener(v->{if(page!=PAGE_TASKS){page=PAGE_TASKS;render();}});
        meals.setOnClickListener(v->{if(page!=PAGE_MEALS){page=PAGE_MEALS;render();}});
        return nav;
    }

    private void renderTasks(LinearLayout pageView) {
        pageTitle.setText(sameDay(taskDate,Calendar.getInstance())?"Today's notes":"Notes for "+plainDate(taskDate));
        pageView.addView(tx("Your to-do list",24,WHITE,true));
        TextView intro=tx("Keep the important work visible. Set a time and GlowUp will remind you.",13,MUTED,false);
        LinearLayout.LayoutParams introLp=lp(-1,-2);introLp.topMargin=dp(5);pageView.addView(intro,introLp);
        Button taskDay=button(taskDateLabel(),SURFACE_2,GREEN,12,true);LinearLayout.LayoutParams dayLp=lp(-1,dp(46));dayLp.topMargin=dp(12);pageView.addView(taskDay,dayLp);
        taskDay.setOnClickListener(v->chooseTaskDate());
        List<GlowDb.DailyTask> tasks=db.getTasksForDay(taskDateKey());
        int done=0;for(GlowDb.DailyTask task:tasks)if(task.done)done++;
        LinearLayout summary=row();summary.setGravity(Gravity.CENTER_VERTICAL);summary.setPadding(0,dp(16),0,dp(13));
        summary.addView(tx(tasks.isEmpty()?"A clear page for "+taskDateLabel()+".":done+" / "+tasks.size()+" complete",15,WHITE,true),new LinearLayout.LayoutParams(0,-2,1));
        summary.addView(tx("DATE",10,GREEN,true));pageView.addView(summary);
        Button add=button("+  Add a task",LIME,BG,14,true);LinearLayout.LayoutParams addLp=lp(-1,dp(52));addLp.bottomMargin=dp(8);pageView.addView(add,addLp);
        add.setOnClickListener(v->editTask(null));
        if(tasks.isEmpty()){
            TextView empty=tx("Add a task, note the next step, and choose whether you want an alert for this date.",14,MUTED,false);
            empty.setPadding(0,dp(18),0,dp(20));pageView.addView(empty);
        } else {
            for(int i=0;i<tasks.size();i++){
                pageView.addView(taskRow(tasks.get(i)));
                if(i<tasks.size()-1)pageView.addView(divider());
            }
        }
        TextView privacy=tx("Notes and reminder times are saved on this phone.",11,DIM,false);
        LinearLayout.LayoutParams privacyLp=lp(-1,-2);privacyLp.topMargin=dp(18);pageView.addView(privacy,privacyLp);
    }

    private View taskRow(GlowDb.DailyTask task) {
        LinearLayout row=row();row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,dp(12),0,dp(12));
        CheckBox check=new CheckBox(this);check.setChecked(task.done);
        check.setButtonTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{LIME,MUTED}));
        check.setContentDescription(task.done?"Mark task incomplete":"Mark task complete");
        row.addView(check,new LinearLayout.LayoutParams(dp(42),dp(48)));
        LinearLayout text=column();text.setPadding(dp(5),0,dp(8),0);
        TextView title=tx(task.title,15,task.done?MUTED:WHITE,true);title.setBackground(rippleForeground(10));
        if(task.done)title.setPaintFlags(title.getPaintFlags()|android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
        text.addView(title);
        String detail=task.reminderAt>0?"Reminder at "+timeLabel(task.reminderAt):"No reminder set";
        TextView subtitle=tx(detail,11,task.reminderAt>0?GREEN:DIM,false);
        LinearLayout.LayoutParams subLp=lp(-1,-2);subLp.topMargin=dp(3);text.addView(subtitle,subLp);
        row.addView(text,new LinearLayout.LayoutParams(0,-2,1));
        check.setOnCheckedChangeListener((button,checked)->{
            db.setTaskDone(task.id,checked);
            if(checked)ReminderScheduler.cancelTaskReminder(this,task.id);
            else if(task.reminderAt>System.currentTimeMillis())ReminderScheduler.scheduleTaskReminder(this,db.getTask(task.id));
            render();
        });
        text.setOnClickListener(v->editTask(task));
        text.setOnLongClickListener(v->{deleteTask(task);return true;});
        row.setOnLongClickListener(v->{deleteTask(task);return true;});
        row.setContentDescription(task.title+". "+detail+". Tap the box to complete. Tap the name to edit; long press to delete.");
        return row;
    }

    private void editTask(GlowDb.DailyTask existing) {
        LinearLayout form=column();form.setPadding(dp(18),dp(8),dp(18),dp(3));
        EditText title=field(existing==null?"":existing.title,"What do you need to do?",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        title.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);form.addView(title,new LinearLayout.LayoutParams(-1,dp(52)));
        CheckBox remind=new CheckBox(this);remind.setText("Set a reminder");remind.setTextColor(WHITE);
        remind.setButtonTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{LIME,MUTED}));
        remind.setChecked(existing==null?taskDateIsTodayOrFuture():existing.reminderAt>0);
        Calendar selected=defaultReminderTime();
        if(existing!=null&&existing.reminderAt>0)selected.setTimeInMillis(existing.reminderAt);
        int[] time={selected.get(Calendar.HOUR_OF_DAY),selected.get(Calendar.MINUTE)};
        Button timeButton=button(timeLabel(time[0],time[1]),SURFACE_2,WHITE,13,true);
        LinearLayout.LayoutParams timeLp=lp(-1,dp(48));timeLp.topMargin=dp(7);form.addView(remind);
        form.addView(timeButton,timeLp);
        TextView hint=tx("Alerts use GlowUp notifications. Android may deliver them a little late if exact alarms are disabled.",11,MUTED,false);
        LinearLayout.LayoutParams hintLp=lp(-1,-2);hintLp.topMargin=dp(8);form.addView(hint,hintLp);
        timeButton.setEnabled(remind.isChecked());timeButton.setAlpha(remind.isChecked()?1f:.45f);
        remind.setOnCheckedChangeListener((button,checked)->{timeButton.setEnabled(checked);timeButton.setAlpha(checked?1f:.45f);});
        timeButton.setOnClickListener(v->new TimePickerDialog(this,(picker,hour,minute)->{
            time[0]=hour;time[1]=minute;timeButton.setText(timeLabel(hour,minute));
        },time[0],time[1],android.text.format.DateFormat.is24HourFormat(this)).show());
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(existing==null?"Add a task":"Edit task")
                .setView(form).setNegativeButton("Cancel",null).setPositiveButton("Save task",null).create();
        dialog.setOnShowListener(ignored->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String value=title.getText().toString().trim();
            if(value.isEmpty()){title.setError("Add a short task name.");return;}
            long reminderAt=0;
            if(remind.isChecked()){
                Calendar when=(Calendar)taskDate.clone();when.set(Calendar.HOUR_OF_DAY,time[0]);when.set(Calendar.MINUTE,time[1]);when.set(Calendar.SECOND,0);when.set(Calendar.MILLISECOND,0);
                if(when.getTimeInMillis()<=System.currentTimeMillis()){showMessage("Choose a future reminder time on this date, or turn the reminder off.");return;}
                reminderAt=when.getTimeInMillis();
            }
            String id;
            if(existing==null)id=db.addTask(taskDateKey(),value,reminderAt);
            else {id=existing.id;ReminderScheduler.cancelTaskReminder(this,id);db.updateTask(id,value,reminderAt);}
            ReminderScheduler.scheduleTaskReminder(this,db.getTask(id));
            dialog.dismiss();
            if(reminderAt>0)ensureNotificationPermission();
            showMessage(existing==null?"Task saved.":"Task updated.");render();
        }));
        dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().setBackgroundDrawable(shape(SURFACE,LINE,16,true));
    }

    private void deleteTask(GlowDb.DailyTask task) {
        new AlertDialog.Builder(this).setTitle("Delete task?").setMessage("Remove "+task.title+" from this list?")
                .setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{
                    ReminderScheduler.cancelTaskReminder(this,task.id);db.deleteTask(task.id);render();showMessage("Task deleted.");
                }).show();
    }

    private void renderMeals(LinearLayout pageView) {
        pageView.addView(tx("Today's food",24,WHITE,true));
        TextView intro=tx("Log a portion and see its calories, macros, and listed micronutrients.",13,MUTED,false);
        LinearLayout.LayoutParams introLp=lp(-1,-2);introLp.topMargin=dp(5);pageView.addView(intro,introLp);
        List<GlowDb.MealEntry> today=db.getMealsForDay(mealDateKey());
        JSONObject totals=FoodSearchClient.totalMeals(today);
        LinearLayout summary=column();summary.setPadding(dp(16),dp(14),dp(16),dp(13));summary.setBackground(shape(SURFACE,LINE,15,true));
        LinearLayout calLine=row();calLine.setGravity(Gravity.CENTER_VERTICAL);
        calLine.addView(tx(sameDay(mealDate,Calendar.getInstance())?"TODAY":"DAY",10,GREEN,true),new LinearLayout.LayoutParams(0,-2,1));
        TextView calories=tx(today.isEmpty()?"0 kcal":FoodSearchClient.formatValue(totals,"calories"),22,WHITE,true);calLine.addView(calories);
        summary.addView(calLine);
        TextView macros=tx(FoodSearchClient.macroLine(totals),13,WHITE,true);LinearLayout.LayoutParams macroLp=lp(-1,-2);macroLp.topMargin=dp(10);summary.addView(macros,macroLp);
        TextView coverage=tx(today.isEmpty()?"No foods logged on this date":"Totals include values supplied for each logged food; some data may be missing.",11,MUTED,false);
        LinearLayout.LayoutParams coverageLp=lp(-1,-2);coverageLp.topMargin=dp(6);summary.addView(coverage,coverageLp);
        pageView.addView(summary);
        LinearLayout dayNav=row();dayNav.setGravity(Gravity.CENTER_VERTICAL);
        Button previous=button("Previous",SURFACE_2,WHITE,11,true);dayNav.addView(previous,new LinearLayout.LayoutParams(dp(86),dp(44)));
        Button selectedDay=button(mealDateLabel(),SURFACE_2,GREEN,11,true);LinearLayout.LayoutParams selectedLp=new LinearLayout.LayoutParams(0,dp(44),1);selectedLp.leftMargin=dp(6);selectedLp.rightMargin=dp(6);dayNav.addView(selectedDay,selectedLp);
        Button next=button("Next",SURFACE_2,WHITE,11,true);dayNav.addView(next,new LinearLayout.LayoutParams(dp(70),dp(44)));
        LinearLayout.LayoutParams dayNavLp=lp(-1,dp(48));dayNavLp.topMargin=dp(9);pageView.addView(dayNav,dayNavLp);
        previous.setOnClickListener(v->shiftMealDate(-1));selectedDay.setOnClickListener(v->chooseMealDate());
        next.setEnabled(!sameDay(mealDate,Calendar.getInstance()));next.setAlpha(next.isEnabled()?1f:.45f);next.setOnClickListener(v->shiftMealDate(1));
        Button micros=button("Daily micronutrient details",SURFACE_2,GREEN,12,true);LinearLayout.LayoutParams microLp=lp(-1,dp(46));microLp.topMargin=dp(9);pageView.addView(micros,microLp);
        micros.setOnClickListener(v->showDailyMicronutrients(today));

        addSectionHeading(pageView,"Search foods","For home recipes, add ingredients separately; recent foods work offline.");
        LinearLayout searchLine=row();searchLine.setGravity(Gravity.CENTER_VERTICAL);
        searchField=field(searchQuery,"Food or brand name",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        searchField.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        searchLine.addView(searchField,new LinearLayout.LayoutParams(0,dp(50),1));
        Button go=button("Search",LIME,BG,12,true);LinearLayout.LayoutParams goLp=new LinearLayout.LayoutParams(dp(88),dp(50));goLp.leftMargin=dp(7);searchLine.addView(go,goLp);
        pageView.addView(searchLine);
        TextView sourceNote=tx("Search sends the phrase to Open Food Facts. Logged foods stay on this phone.",10,DIM,false);
        LinearLayout.LayoutParams sourceLp=lp(-1,-2);sourceLp.topMargin=dp(5);pageView.addView(sourceNote);
        searchStatus=tx("Recent foods are ready to add again.",11,MUTED,false);LinearLayout.LayoutParams statusLp=lp(-1,-2);statusLp.topMargin=dp(10);pageView.addView(searchStatus,statusLp);
        searchResults=column();pageView.addView(searchResults);
        go.setOnClickListener(v->runFoodSearch());
        searchField.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){
                searchQuery=s.toString();scheduleFoodSearch();
            }
            @Override public void afterTextChanged(Editable s){}
        });
        if(searchQuery.trim().length()>=2)runFoodSearch();else renderRecentFoods();

        addSectionHeading(pageView,"Logged foods - "+mealDateLabel(),"Tap a food for nutrient details. Long press to remove it.");
        if(today.isEmpty()){
            TextView empty=tx("Your meals will appear here as you log them.",13,MUTED,false);pageView.addView(empty);
        } else for(int i=0;i<today.size();i++){
            pageView.addView(mealRow(today.get(i)));
            if(i<today.size()-1)pageView.addView(divider());
        }
        TextView attribution=tx("Nutrition estimates scale Open Food Facts values per 100 g/ml to the portion you enter. Source records can be incomplete or community supplied.",10,DIM,false);
        LinearLayout.LayoutParams attrLp=lp(-1,-2);attrLp.topMargin=dp(18);pageView.addView(attribution,attrLp);
    }

    private void scheduleFoodSearch() {
        if(pendingSearch!=null)handler.removeCallbacks(pendingSearch);
        searchGeneration++;
        String query=searchQuery.trim();
        if(query.length()<2){
            if(searchStatus!=null)searchStatus.setText("Recent foods are ready to add again.");
            if(searchResults!=null)renderRecentFoods();
            return;
        }
        if(searchStatus!=null)searchStatus.setText("Searching Open Food Facts...");
        final int generation=searchGeneration;
        pendingSearch=()->performFoodSearch(query,generation);
        handler.postDelayed(pendingSearch,450);
    }

    private void runFoodSearch() {
        if(pendingSearch!=null)handler.removeCallbacks(pendingSearch);
        searchGeneration++;
        if(searchQuery.trim().length()<2){showMessage("Type at least two characters to search.");return;}
        performFoodSearch(searchQuery.trim(),searchGeneration);
    }

    private void performFoodSearch(String query,int generation) {
        if(searchStatus!=null)searchStatus.setText("Searching Open Food Facts...");
        FoodSearchClient.search(query,(foods,error)->{
            if(isFinishing()||generation!=searchGeneration||page!=PAGE_MEALS)return;
            if(error!=null){searchStatus.setText(error);searchResults.removeAllViews();return;}
            searchStatus.setText(foods.isEmpty()?"No foods with nutrition data matched. Try a simpler name or a brand.":foods.size()+" foods found | values shown per 100 g/ml");
            showFoodResults(foods);
        });
    }

    private void renderRecentFoods() {
        if(searchResults==null)return;searchResults.removeAllViews();
        List<GlowDb.MealEntry> recent=db.getRecentMeals(40);Set<String> seen=new HashSet<>();int shown=0;
        for(GlowDb.MealEntry meal:recent){
            String key=meal.foodCode.isEmpty()?meal.foodName.toLowerCase(Locale.ROOT)+"|"+meal.brand.toLowerCase(Locale.ROOT):meal.foodCode;
            if(!seen.add(key))continue;
            FoodSearchClient.FoodItem food=FoodSearchClient.FoodItem.fromMeal(meal);if(food==null)continue;
            searchResults.addView(foodRow(food));shown++;if(shown>=6)break;
        }
        if(shown==0){TextView empty=tx("No recent foods yet. Search while online to start a reusable list.",12,MUTED,false);empty.setPadding(0,dp(8),0,dp(8));searchResults.addView(empty);}
    }

    private void showFoodResults(List<FoodSearchClient.FoodItem> foods) {
        searchResults.removeAllViews();
        for(int i=0;i<Math.min(12,foods.size());i++){
            searchResults.addView(foodRow(foods.get(i)));
            if(i<Math.min(12,foods.size())-1)searchResults.addView(divider());
        }
    }

    private View foodRow(FoodSearchClient.FoodItem food) {
        LinearLayout row=column();row.setPadding(dp(2),dp(11),dp(2),dp(11));row.setBackground(rippleForeground(12));
        LinearLayout top= row();top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout labels=column();labels.addView(tx(food.name,14,WHITE,true));
        if(!food.brand.isEmpty())labels.addView(tx(food.brand,11,MUTED,false));
        top.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        top.addView(tx(FoodSearchClient.formatValue(food.per100,"calories"),12,GREEN,true));row.addView(top);
        row.addView(tx(FoodSearchClient.macroLine(food.per100)+" per 100 "+food.amountUnit,10,MUTED,false));
        row.setContentDescription("Add "+food.name+", "+FoodSearchClient.formatValue(food.per100,"calories")+" per 100 "+food.amountUnit);
        row.setOnClickListener(v->promptFoodAmount(food));
        return row;
    }

    private void promptFoodAmount(FoodSearchClient.FoodItem food) {
        LinearLayout form=column();form.setPadding(dp(18),dp(6),dp(18),dp(4));
        TextView label=tx("Portion size ("+food.amountUnit+")",12,MUTED,false);form.addView(label);
        EditText amount=field(formatAmount(food.servingAmount),"100",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        LinearLayout.LayoutParams amountLp=lp(-1,dp(50));amountLp.topMargin=dp(4);form.addView(amount,amountLp);
        TextView preview=tx("",12,WHITE,true);LinearLayout.LayoutParams previewLp=lp(-1,-2);previewLp.topMargin=dp(8);form.addView(preview,previewLp);
        TextView source=tx("Based on the source's values per 100 "+food.amountUnit+".",10,MUTED,false);LinearLayout.LayoutParams sourceLp=lp(-1,-2);sourceLp.topMargin=dp(5);form.addView(source,sourceLp);
        Runnable update=()->{
            double qty=parseDouble(amount.getText().toString());JSONObject scaled=FoodSearchClient.scale(food.per100,qty);
            preview.setText(FoodSearchClient.formatValue(scaled,"calories")+"  |  "+FoodSearchClient.macroLine(scaled));
        };
        update.run();amount.addTextChangedListener(new TextWatcher(){@Override public void beforeTextChanged(CharSequence s,int st,int c,int a){}@Override public void onTextChanged(CharSequence s,int st,int before,int count){update.run();}@Override public void afterTextChanged(Editable s){}});
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(food.name).setView(form).setNegativeButton("Cancel",null).setPositiveButton("Log food",null).create();
        dialog.setOnShowListener(ignored->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            double qty=parseDouble(amount.getText().toString());if(qty<=0||qty>3000){amount.setError("Enter a portion from 1 to 3,000 "+food.amountUnit+".");return;}
            db.addMealEntry(food.name,food.brand,food.code,qty,food.amountUnit,food.per100.toString(),FoodSearchClient.SOURCE,mealLogTimestamp());
            dialog.dismiss();searchQuery="";render();showMessage("Food added to today's log.");
        }));
        dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().setBackgroundDrawable(shape(SURFACE,LINE,16,true));
    }

    private View mealRow(GlowDb.MealEntry meal) {
        LinearLayout row=column();row.setPadding(dp(2),dp(12),dp(2),dp(12));row.setBackground(rippleForeground(12));
        LinearLayout top=row();top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout labels=column();labels.addView(tx(meal.foodName,14,WHITE,true));
        String subtitle=(meal.brand.isEmpty()?"":meal.brand+" | ")+formatAmount(meal.amount)+" "+meal.amountUnit+" | "+timeLabel(meal.loggedAt);
        labels.addView(tx(subtitle,10,MUTED,false));top.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        JSONObject portion=FoodSearchClient.scale(parseNutrients(meal.nutrientsJson),meal.amount);
        top.addView(tx(FoodSearchClient.formatValue(portion,"calories"),12,GREEN,true));row.addView(top);
        row.addView(tx(FoodSearchClient.macroLine(portion),11,WHITE,false));
        row.setOnClickListener(v->showMealDetails(meal));row.setOnLongClickListener(v->{deleteMeal(meal);return true;});
        row.setContentDescription(meal.foodName+", "+subtitle+", "+FoodSearchClient.formatValue(portion,"calories")+". Tap for details.");
        return row;
    }

    private void showMealDetails(GlowDb.MealEntry meal) {
        JSONObject portion=FoodSearchClient.scale(parseNutrients(meal.nutrientsJson),meal.amount);
        StringBuilder lines=new StringBuilder();
        lines.append(formatAmount(meal.amount)).append(' ').append(meal.amountUnit).append(" | ")
                .append(FoodSearchClient.formatValue(portion,"calories")).append("\n")
                .append(FoodSearchClient.macroLine(portion)).append("\n\n");
        boolean any=false;
        for(FoodSearchClient.NutrientDef def:FoodSearchClient.NUTRIENTS)if(def.micro&&portion.has(def.key)){
            lines.append(def.label).append("  ").append(FoodSearchClient.formatValue(portion,def.key)).append('\n');any=true;
        }
        if(!any)lines.append("No micronutrient values were listed for this food.");
        showLongMessage(meal.foodName,lines.toString().trim()+"\n\nSource: "+meal.source+". Values may be incomplete.");
    }

    private void showDailyMicronutrients(List<GlowDb.MealEntry> meals) {
        JSONObject totals=FoodSearchClient.totalMeals(meals);StringBuilder lines=new StringBuilder();boolean any=false;
        for(FoodSearchClient.NutrientDef def:FoodSearchClient.NUTRIENTS)if(def.micro&&totals.has(def.key)){
            lines.append(def.label).append("  ").append(FoodSearchClient.formatValue(totals,def.key)).append('\n');any=true;
        }
        if(!any)lines.append("No micronutrient values are available in today's logged foods.");
        else lines.append("\nPartial sum from the nutrients each source record provides.");
        showLongMessage("Today's micronutrients",lines.toString().trim());
    }

    private void deleteMeal(GlowDb.MealEntry meal) {
        new AlertDialog.Builder(this).setTitle("Remove food?").setMessage("Remove "+meal.foodName+" from the selected day's log?")
                .setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,w)->{db.deleteMealEntry(meal.id);render();showMessage("Food removed.");}).show();
    }

    private void showLongMessage(String title,String message) {
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);TextView text=tx(message,13,WHITE,false);text.setPadding(dp(20),dp(6),dp(20),dp(8));scroll.addView(text);
        new AlertDialog.Builder(this).setTitle(title).setView(scroll).setPositiveButton("Done",null).show();
    }

    private void ensureNotificationPermission() {
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFICATION_REQUEST);
    }

    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] grantResults) {
        super.onRequestPermissionsResult(requestCode,permissions,grantResults);
        if(requestCode==NOTIFICATION_REQUEST&&(grantResults.length==0||grantResults[0]!=PackageManager.PERMISSION_GRANTED))
            showMessage("Allow notifications in Android settings to receive task alerts.");
    }

    private Calendar defaultReminderTime() {
        Calendar value=(Calendar)taskDate.clone();
        if(sameDay(taskDate,Calendar.getInstance())){
            value=Calendar.getInstance();value.add(Calendar.MINUTE,30);
            if(!sameDay(value,taskDate)){value=(Calendar)taskDate.clone();value.set(Calendar.HOUR_OF_DAY,23);value.set(Calendar.MINUTE,59);}
            else {int minute=value.get(Calendar.MINUTE);value.set(Calendar.MINUTE,((minute+4)/5)*5);if(value.get(Calendar.MINUTE)>=60)value.add(Calendar.HOUR_OF_DAY,1);}
        } else {value.set(Calendar.HOUR_OF_DAY,9);value.set(Calendar.MINUTE,0);}
        value.set(Calendar.SECOND,0);value.set(Calendar.MILLISECOND,0);return value;
    }

    private void chooseTaskDate(){
        new DatePickerDialog(this,(picker,year,month,day)->{taskDate.set(year,month,day,0,0,0);taskDate.set(Calendar.MILLISECOND,0);render();},taskDate.get(Calendar.YEAR),taskDate.get(Calendar.MONTH),taskDate.get(Calendar.DAY_OF_MONTH)).show();
    }
    private void chooseMealDate(){
        Calendar today=Calendar.getInstance();
        DatePickerDialog picker=new DatePickerDialog(this,(view,year,month,day)->{mealDate.set(year,month,day,0,0,0);mealDate.set(Calendar.MILLISECOND,0);render();},mealDate.get(Calendar.YEAR),mealDate.get(Calendar.MONTH),mealDate.get(Calendar.DAY_OF_MONTH));
        picker.getDatePicker().setMaxDate(today.getTimeInMillis());picker.show();
    }
    private void shiftMealDate(int days){Calendar value=(Calendar)mealDate.clone();value.add(Calendar.DAY_OF_YEAR,days);if(value.after(Calendar.getInstance()))return;mealDate=value;render();}
    private String taskDateKey(){return GlowDb.stepDateKey(taskDate.getTimeInMillis());}
    private String mealDateKey(){return GlowDb.stepDateKey(mealDate.getTimeInMillis());}
    private long mealLogTimestamp(){Calendar value=(Calendar)mealDate.clone();Calendar now=Calendar.getInstance();value.set(Calendar.HOUR_OF_DAY,now.get(Calendar.HOUR_OF_DAY));value.set(Calendar.MINUTE,now.get(Calendar.MINUTE));value.set(Calendar.SECOND,now.get(Calendar.SECOND));value.set(Calendar.MILLISECOND,0);return value.getTimeInMillis();}
    private boolean taskDateIsTodayOrFuture(){Calendar today=Calendar.getInstance();today.set(Calendar.HOUR_OF_DAY,0);today.set(Calendar.MINUTE,0);today.set(Calendar.SECOND,0);today.set(Calendar.MILLISECOND,0);return !taskDate.before(today);}
    private boolean sameDay(Calendar a,Calendar b){return a.get(Calendar.YEAR)==b.get(Calendar.YEAR)&&a.get(Calendar.DAY_OF_YEAR)==b.get(Calendar.DAY_OF_YEAR);}
    private String taskDateLabel(){return sameDay(taskDate,Calendar.getInstance())?"Today - "+plainDate(taskDate):plainDate(taskDate);}
    private String mealDateLabel(){return sameDay(mealDate,Calendar.getInstance())?"Today - "+plainDate(mealDate):plainDate(mealDate);}
    private String plainDate(Calendar value){return new SimpleDateFormat("EEE, d MMM yyyy",Locale.getDefault()).format(value.getTime());}
    private String todayKey(){return GlowDb.stepDateKey(System.currentTimeMillis());}
    private String timeLabel(long timestamp){return android.text.format.DateFormat.getTimeFormat(this).format(new Date(timestamp));}
    private String timeLabel(int hour,int minute){Calendar value=Calendar.getInstance();value.set(Calendar.HOUR_OF_DAY,hour);value.set(Calendar.MINUTE,minute);return timeLabel(value.getTimeInMillis());}
    private String formatAmount(double value){return value==Math.rint(value)?String.format(Locale.getDefault(),"%.0f",value):String.format(Locale.getDefault(),"%.1f",value);}
    private double parseDouble(String value){try{return Double.parseDouble(value.trim());}catch(Exception e){return 0;}}
    private JSONObject parseNutrients(String value){try{return new JSONObject(value);}catch(Exception e){return new JSONObject();}}
    private void showMessage(String value){Toast.makeText(this,value,Toast.LENGTH_SHORT).show();}

    private void addSectionHeading(LinearLayout parent,String title,String subtitle){
        TextView heading=tx(title,17,WHITE,true);LinearLayout.LayoutParams h=lp(-1,-2);h.topMargin=dp(17);parent.addView(heading,h);
        TextView sub=tx(subtitle,11,MUTED,false);LinearLayout.LayoutParams s=lp(-1,-2);s.topMargin=dp(3);parent.addView(sub,s);
    }
    private void animatePageTransition(View content,int fromPage,int toPage){
        if(!ValueAnimator.areAnimatorsEnabled())return;
        content.setTranslationX(toPage>fromPage?dp(12):-dp(12));content.setAlpha(.7f);
        content.animate().translationX(0).alpha(1f).setDuration(220)
                .setInterpolator(new DecelerateInterpolator(1.6f)).start();
    }
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);return l;}
    private TextView tx(String value,float size,int color,boolean bold){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);t.setTypeface(android.graphics.Typeface.create("sans-serif",bold?android.graphics.Typeface.BOLD:android.graphics.Typeface.NORMAL));t.setIncludeFontPadding(true);return t;}
    private EditText field(String value,String hint,int inputType){EditText e=new EditText(this);e.setSingleLine(true);e.setText(value);e.setHint(hint);e.setInputType(inputType);e.setTextSize(14);e.setTextColor(WHITE);e.setHintTextColor(DIM);e.setPadding(dp(12),0,dp(12),0);e.setBackground(shape(SURFACE_2,LINE,10,true));return e;}
    private Button button(String label,int background,int foreground,float size,boolean bold){Button b=new Button(this);b.setText(label);b.setTextColor(foreground);b.setTextSize(size);b.setAllCaps(false);b.setTypeface(android.graphics.Typeface.create("sans-serif",bold?android.graphics.Typeface.BOLD:android.graphics.Typeface.NORMAL));b.setPadding(dp(12),0,dp(12),0);b.setMinHeight(dp(48));b.setBackground(rippleBackground(background,12));b.setStateListAnimator(null);return b;}
    private android.graphics.drawable.Drawable rippleBackground(int fill,int radius){int ripple=fill==LIME?0x33080B09:0x28B8FF3B;return new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(ripple),shape(fill,fill,radius,false),shape(WHITE,WHITE,radius,false));}
    private android.graphics.drawable.Drawable rippleForeground(int radius){return new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x28B8FF3B),null,shape(WHITE,WHITE,radius,false));}
    private View divider(){View v=new View(this);v.setBackgroundColor(LINE);return v;}
    private LinearLayout.LayoutParams lp(int width,int height){return new LinearLayout.LayoutParams(width,height);}
    private android.graphics.drawable.GradientDrawable shape(int fill,int stroke,int radius,boolean outlined){android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));if(outlined)d.setStroke(dp(1),stroke);return d;}
    private int dp(float value){return (int)(value*getResources().getDisplayMetrics().density+0.5f);}
}
