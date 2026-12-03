package com.glowup.app;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class GlowDb extends SQLiteOpenHelper {
    private static final String DB_NAME = "glowup.db";
    private static final int DB_VERSION = 5;
    GlowDb(Context context) { super(context, DB_NAME, null, DB_VERSION); }
    @Override public void onConfigure(SQLiteDatabase db) { db.setForeignKeyConstraintsEnabled(true); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE plan_days(day_index INTEGER PRIMARY KEY, title TEXT NOT NULL, focus TEXT NOT NULL)");
        db.execSQL("CREATE TABLE plan_exercises(id INTEGER PRIMARY KEY AUTOINCREMENT, day_index INTEGER NOT NULL, name TEXT NOT NULL, equipment TEXT NOT NULL DEFAULT 'Machine', target_sets INTEGER NOT NULL, target_reps INTEGER NOT NULL, target_reps_max INTEGER NOT NULL, sort_order INTEGER NOT NULL, FOREIGN KEY(day_index) REFERENCES plan_days(day_index) ON DELETE CASCADE)");
        db.execSQL("CREATE TABLE workouts(id TEXT PRIMARY KEY, day_index INTEGER NOT NULL, title TEXT NOT NULL, started_at INTEGER NOT NULL, ended_at INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE workout_exercises(id INTEGER PRIMARY KEY AUTOINCREMENT, workout_id TEXT NOT NULL, name TEXT NOT NULL, sort_order INTEGER NOT NULL, FOREIGN KEY(workout_id) REFERENCES workouts(id) ON DELETE CASCADE)");
        db.execSQL("CREATE TABLE workout_sets(id INTEGER PRIMARY KEY AUTOINCREMENT, exercise_id INTEGER NOT NULL, set_no INTEGER NOT NULL, weight_kg REAL NOT NULL DEFAULT 0, reps INTEGER NOT NULL DEFAULT 0, completed INTEGER NOT NULL DEFAULT 0, UNIQUE(exercise_id,set_no), FOREIGN KEY(exercise_id) REFERENCES workout_exercises(id) ON DELETE CASCADE)");
        db.execSQL("CREATE TABLE water_entries(id TEXT PRIMARY KEY, logged_at INTEGER NOT NULL, amount_ml INTEGER NOT NULL)");
        createStepTables(db);
        createDailyTables(db);
        seed(db);
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion) {
        if (oldVersion < 2) createStepTables(db);
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE plan_exercises ADD COLUMN equipment TEXT NOT NULL DEFAULT 'Machine'");
            db.execSQL("ALTER TABLE plan_exercises ADD COLUMN target_reps_max INTEGER NOT NULL DEFAULT 10");
            db.execSQL("UPDATE plan_exercises SET target_reps_max=target_reps");
            seed(db);
        }
        if (oldVersion < 5) createDailyTables(db);
    }
    private void createStepTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS step_days(day_key TEXT PRIMARY KEY, steps INTEGER NOT NULL DEFAULT 0 CHECK(steps>=0))");
        db.execSQL("CREATE TABLE IF NOT EXISTS step_sensor_state(id INTEGER PRIMARY KEY CHECK(id=1), last_total INTEGER NOT NULL, boot_count INTEGER NOT NULL)");
    }
    private void createDailyTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS daily_tasks(id TEXT PRIMARY KEY, task_day TEXT NOT NULL, title TEXT NOT NULL, reminder_at INTEGER NOT NULL DEFAULT 0, is_done INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_daily_tasks_day ON daily_tasks(task_day, is_done, created_at)");
        db.execSQL("CREATE TABLE IF NOT EXISTS meal_entries(id TEXT PRIMARY KEY, logged_at INTEGER NOT NULL, food_name TEXT NOT NULL, brand TEXT NOT NULL DEFAULT '', food_code TEXT NOT NULL DEFAULT '', amount REAL NOT NULL, amount_unit TEXT NOT NULL DEFAULT 'g', nutrients_json TEXT NOT NULL DEFAULT '{}', source TEXT NOT NULL DEFAULT 'Open Food Facts')");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_meal_entries_logged_at ON meal_entries(logged_at DESC)");
    }
    private void seed(SQLiteDatabase db) {
        String[] titles={"Push A","Pull A","Legs A","Push B","Pull B","Legs B"};
        String[] focus={"Chest emphasis · shoulders · triceps","Back width · rear delts · biceps",
                "Quads · calves · abs","Shoulder emphasis · upper chest · triceps",
                "Back thickness · rear delts · biceps","Hamstrings · glutes · calves · abs"};
        PlanEntry[][] routine={
                {
                        p("Flat Chest Press","Chest Press Machine",3,8,12),
                        p("Incline Chest Press","Incline Press Machine",3,10,12),
                        p("Chest Fly","Pec Deck Machine",2,12,15),
                        p("Shoulder Press","Shoulder Press Machine",3,10,12),
                        p("Lateral Raises","Lateral Raise Machine",3,12,15),
                        p("Triceps Pushdown","Cable Machine",3,10,15),
                        p("Overhead Triceps Extension","Cable Machine",2,12,15)
                },
                {
                        p("Wide-Grip Lat Pulldown","Lat Pulldown Machine",3,10,12),
                        p("Neutral-Grip Pulldown","Lat Pulldown Machine",3,10,12),
                        p("Chest-Supported Row","Row Machine",3,10,12),
                        p("Reverse Fly","Reverse Pec Deck",3,12,15),
                        p("Biceps Curl","Biceps Curl Machine",3,10,12),
                        p("Hammer Curl","Cable Rope Machine",2,12,15)
                },
                {
                        p("Leg Press","Leg Press Machine",3,10,12),
                        p("Leg Extension","Leg Extension Machine",3,12,15),
                        p("Seated Leg Curl","Leg Curl Machine",3,10,12),
                        p("Hip Abduction","Hip Abductor Machine",2,15,15),
                        p("Calf Raises","Seated Calf Raise",3,12,15),
                        p("Abdominal Crunch","Ab Crunch Machine",3,15,15),
                        p("Rotary Torso (each side)","Torso Rotation Machine",2,12,12)
                },
                {
                        p("Shoulder Press","Shoulder Press Machine",3,8,12),
                        p("Lateral Raises","Lateral Raise Machine",4,12,15),
                        p("Reverse Pec Deck","Rear Delt Machine",2,12,15),
                        p("Incline Chest Press","Incline Press Machine",3,10,12),
                        p("Pec Deck Fly","Chest Fly Machine",2,12,15),
                        p("Triceps Pushdown","Cable Machine",3,10,12),
                        p("Triceps Extension","Triceps Extension Machine",2,12,15)
                },
                {
                        p("Close-Grip Lat Pulldown","Lat Pulldown Machine",3,10,12),
                        p("Iso-Lateral Row","Row Machine",3,10,12),
                        p("Seated Cable Row","Cable Row Machine",3,10,12),
                        p("Straight-Arm Pulldown","Cable Machine",2,12,15),
                        p("Reverse Pec Deck","Rear Delt Machine",2,12,15),
                        p("Preacher Curl","Biceps Curl Machine",3,10,12),
                        p("Cable Biceps Curl","Cable Machine",2,12,15)
                },
                {
                        p("Lying Leg Curl","Leg Curl Machine",3,10,12),
                        p("Leg Press (feet slightly higher)","Leg Press Machine",3,10,12),
                        p("Leg Extension","Leg Extension Machine",2,12,15),
                        p("Glute Kickback (each leg)","Glute Kickback Machine",3,12,12),
                        p("Hip Adduction","Hip Adductor Machine",2,15,15),
                        p("Standing Calf Raise","Calf Raise Machine",3,12,15),
                        p("Abdominal Crunch","Ab Crunch Machine",3,15,15),
                        p("Abdominal Flexion","Ab Crunch Machine",2,12,15)
                }
        };
        db.beginTransaction();
        try {
            db.delete("plan_exercises",null,null);
            db.delete("plan_days",null,null);
            for(int d=1;d<=6;d++) {
                ContentValues day=new ContentValues(); day.put("day_index",d); day.put("title",titles[d-1]); day.put("focus",focus[d-1]);
                db.insert("plan_days",null,day);
                for(int i=0;i<routine[d-1].length;i++) {
                    PlanEntry entry=routine[d-1][i];
                    ContentValues move=new ContentValues(); move.put("day_index",d); move.put("name",entry.name);
                    move.put("equipment",entry.equipment); move.put("target_sets",entry.sets);
                    move.put("target_reps",entry.minReps); move.put("target_reps_max",entry.maxReps); move.put("sort_order",i);
                    db.insert("plan_exercises",null,move);
                }
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    private static PlanEntry p(String name,String equipment,int sets,int minReps,int maxReps) {
        return new PlanEntry(name,equipment,sets,minReps,maxReps);
    }

    PlanDay getPlanDay(int dayIndex) {
        if(dayIndex<=0) return null;
        SQLiteDatabase db=getReadableDatabase(); PlanDay plan=null;
        try(Cursor c=db.rawQuery("SELECT day_index,title,focus FROM plan_days WHERE day_index=?",
                new String[]{Integer.toString(dayIndex)})) {
            if(c.moveToFirst()) plan=new PlanDay(c.getInt(0),c.getString(1),c.getString(2));
        }
        if(plan==null) return null;
        try(Cursor c=db.rawQuery("SELECT id,day_index,name,equipment,target_sets,target_reps,target_reps_max,sort_order FROM plan_exercises WHERE day_index=? ORDER BY sort_order,id",
                new String[]{Integer.toString(dayIndex)})) {
            while(c.moveToNext()) plan.moves.add(new PlanMove(c.getInt(0),c.getInt(1),c.getString(2),c.getString(3),c.getInt(4),c.getInt(5),c.getInt(6),c.getInt(7)));
        }
        return plan;
    }
    void renamePlanDay(int day,String title) {
        ContentValues v=new ContentValues(); v.put("title",title);
        getWritableDatabase().update("plan_days",v,"day_index=?",new String[]{Integer.toString(day)});
    }
    void addPlanMove(int day,String name,int sets,int reps) {
        int order=0;
        try(Cursor c=getReadableDatabase().rawQuery("SELECT COALESCE(MAX(sort_order),-1)+1 FROM plan_exercises WHERE day_index=?",
                new String[]{Integer.toString(day)})){if(c.moveToFirst())order=c.getInt(0);}
        ContentValues v=new ContentValues(); v.put("day_index",day); v.put("name",name); v.put("equipment","Machine"); v.put("target_sets",sets); v.put("target_reps",reps); v.put("target_reps_max",reps); v.put("sort_order",order);
        getWritableDatabase().insert("plan_exercises",null,v);
    }
    void renamePlanMove(int id,String name) {
        ContentValues v=new ContentValues(); v.put("name",name); getWritableDatabase().update("plan_exercises",v,"id=?",new String[]{Integer.toString(id)});
    }
    void removePlanMove(int id) { getWritableDatabase().delete("plan_exercises","id=?",new String[]{Integer.toString(id)}); }

    Workout getActiveWorkout() {
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,day_index,title,started_at,ended_at FROM workouts WHERE ended_at=0 ORDER BY started_at DESC LIMIT 1",null)){
            return c.moveToFirst()?readWorkout(c):null;
        }
    }
    Workout getWorkout(String id) {
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,day_index,title,started_at,ended_at FROM workouts WHERE id=?",
                new String[]{id})){return c.moveToFirst()?readWorkout(c):null;}
    }
    private Workout readWorkout(Cursor c){return new Workout(c.getString(0),c.getInt(1),c.getString(2),c.getLong(3),c.getLong(4));}

    String startWorkout(int day) {
        Workout active=getActiveWorkout(); if(active!=null)return active.id;
        PlanDay plan=getPlanDay(day); if(plan==null)return null;
        String id=UUID.randomUUID().toString(); long now=System.currentTimeMillis(); SQLiteDatabase db=getWritableDatabase(); db.beginTransaction();
        try {
            ContentValues w=new ContentValues(); w.put("id",id); w.put("day_index",day); w.put("title",plan.title); w.put("started_at",now); w.put("ended_at",0);
            db.insertOrThrow("workouts",null,w);
            for(PlanMove move:plan.moves) {
                ContentValues e=new ContentValues(); e.put("workout_id",id); e.put("name",move.name); e.put("sort_order",move.sortOrder);
                long exerciseId=db.insertOrThrow("workout_exercises",null,e);
                for(int set=1;set<=move.targetSets;set++) insertSet(db,exerciseId,set);
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
        return id;
    }
    private void insertSet(SQLiteDatabase db,long exerciseId,int number) {
        ContentValues v=new ContentValues(); v.put("exercise_id",exerciseId); v.put("set_no",number); v.put("weight_kg",0); v.put("reps",0); v.put("completed",0);
        db.insertWithOnConflict("workout_sets",null,v,SQLiteDatabase.CONFLICT_IGNORE);
    }

    List<SessionMove> getSessionMoves(String workoutId) {
        List<SessionMove> result=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,name,sort_order FROM workout_exercises WHERE workout_id=? ORDER BY sort_order,id",new String[]{workoutId})) {
            while(c.moveToNext()) {
                SessionMove move=new SessionMove(c.getInt(0),c.getString(1),c.getInt(2));
                try(Cursor sets=getReadableDatabase().rawQuery("SELECT id,set_no,weight_kg,reps,completed FROM workout_sets WHERE exercise_id=? ORDER BY set_no",
                        new String[]{Integer.toString(move.id)})) {
                    while(sets.moveToNext()) move.sets.add(new WorkoutSet(sets.getInt(0),sets.getInt(1),sets.getDouble(2),sets.getInt(3),sets.getInt(4)!=0));
                }
                result.add(move);
            }
        }
        return result;
    }
    WorkoutSet getPreviousSet(String exercise,String currentWorkout) {
        String sql="SELECT s.id,s.set_no,s.weight_kg,s.reps,s.completed FROM workout_sets s JOIN workout_exercises e ON e.id=s.exercise_id JOIN workouts w ON w.id=e.workout_id WHERE LOWER(e.name)=LOWER(?) AND w.id<>? AND w.ended_at>0 AND s.completed=1 AND s.weight_kg>0 AND s.reps>0 ORDER BY w.ended_at DESC,s.set_no ASC LIMIT 1";
        try(Cursor c=getReadableDatabase().rawQuery(sql,new String[]{exercise,currentWorkout})) {
            return c.moveToFirst()?new WorkoutSet(c.getInt(0),c.getInt(1),c.getDouble(2),c.getInt(3),true):null;
        }
    }
    void updateSet(int id,double weightKg,int reps,boolean completed) {
        ContentValues v=new ContentValues(); v.put("weight_kg",Math.max(0,weightKg)); v.put("reps",Math.max(0,reps)); v.put("completed",completed?1:0);
        getWritableDatabase().update("workout_sets",v,"id=?",new String[]{Integer.toString(id)});
    }
    void addSet(int exerciseId) {
        int next=1;
        try(Cursor c=getReadableDatabase().rawQuery("SELECT COALESCE(MAX(set_no),0)+1 FROM workout_sets WHERE exercise_id=?",new String[]{Integer.toString(exerciseId)})){if(c.moveToFirst())next=c.getInt(0);}
        insertSet(getWritableDatabase(),exerciseId,next);
    }
    void addSessionMove(String workoutId,String name) {
        int order=0;
        try(Cursor c=getReadableDatabase().rawQuery("SELECT COALESCE(MAX(sort_order),-1)+1 FROM workout_exercises WHERE workout_id=?",new String[]{workoutId})){if(c.moveToFirst())order=c.getInt(0);}
        ContentValues v=new ContentValues(); v.put("workout_id",workoutId); v.put("name",name); v.put("sort_order",order);
        long id=getWritableDatabase().insert("workout_exercises",null,v);
        if(id>0)for(int i=1;i<=3;i++)insertSet(getWritableDatabase(),id,i);
    }
    void renameSessionMove(int id,String name) {
        ContentValues v=new ContentValues(); v.put("name",name); getWritableDatabase().update("workout_exercises",v,"id=?",new String[]{Integer.toString(id)});
    }
    void removeSessionMove(int id){getWritableDatabase().delete("workout_exercises","id=?",new String[]{Integer.toString(id)});}
    void finishWorkout(String id) {
        ContentValues v=new ContentValues(); v.put("ended_at",System.currentTimeMillis()); getWritableDatabase().update("workouts",v,"id=? AND ended_at=0",new String[]{id});
    }

    List<WorkoutSummary> getRecentWorkouts(int limit) {
        List<WorkoutSummary> result=new ArrayList<>();
        String sql="SELECT w.id,w.day_index,w.title,w.started_at,w.ended_at,(SELECT COUNT(*) FROM workout_sets s JOIN workout_exercises e ON e.id=s.exercise_id WHERE e.workout_id=w.id AND s.completed=1) FROM workouts w WHERE w.ended_at>0 ORDER BY w.ended_at DESC LIMIT ?";
        try(Cursor c=getReadableDatabase().rawQuery(sql,new String[]{Integer.toString(limit)})) {
            while(c.moveToNext())result.add(new WorkoutSummary(c.getString(0),c.getInt(1),c.getString(2),c.getLong(3),c.getLong(4),(int)((c.getLong(4)-c.getLong(3))/1000),c.getInt(5)));
        }
        return result;
    }
    List<PersonalRecord> getPersonalRecords() {
        List<PersonalRecord> result=new ArrayList<>(); Set<String> seen=new HashSet<>();
        String sql="SELECT e.name,s.weight_kg,s.reps,w.ended_at FROM workout_sets s JOIN workout_exercises e ON e.id=s.exercise_id JOIN workouts w ON w.id=e.workout_id WHERE w.ended_at>0 AND s.completed=1 AND s.weight_kg>0 AND s.reps>0 ORDER BY s.weight_kg DESC,w.ended_at DESC";
        try(Cursor c=getReadableDatabase().rawQuery(sql,null)) {
            while(c.moveToNext()) { String name=c.getString(0); if(seen.add(name.toLowerCase(Locale.ROOT)))result.add(new PersonalRecord(name,c.getDouble(1),c.getInt(2),c.getLong(3))); }
        }
        return result;
    }
    double[] getWeeklyVolume() {
        double[] values=new double[8]; Calendar start=Calendar.getInstance();
        start.set(Calendar.HOUR_OF_DAY,0); start.set(Calendar.MINUTE,0); start.set(Calendar.SECOND,0); start.set(Calendar.MILLISECOND,0);
        int offset=(start.get(Calendar.DAY_OF_WEEK)+5)%7; start.add(Calendar.DAY_OF_MONTH,-offset-49);
        long first=start.getTimeInMillis(), weekMs=7L*24*60*60*1000;
        String sql="SELECT w.started_at,s.weight_kg,s.reps FROM workouts w JOIN workout_exercises e ON e.workout_id=w.id JOIN workout_sets s ON s.exercise_id=e.id WHERE w.ended_at>0 AND s.completed=1 AND s.weight_kg>0 AND s.reps>0 AND w.started_at>=?";
        try(Cursor c=getReadableDatabase().rawQuery(sql,new String[]{Long.toString(first)})) {
            while(c.moveToNext()){int i=(int)((c.getLong(0)-first)/weekMs);if(i>=0&&i<values.length)values[i]+=c.getDouble(1)*c.getInt(2);}
        }
        return values;
    }
    int getTodayWater() {
        Calendar c=Calendar.getInstance(); c.set(Calendar.HOUR_OF_DAY,0); c.set(Calendar.MINUTE,0); c.set(Calendar.SECOND,0); c.set(Calendar.MILLISECOND,0);
        long start=c.getTimeInMillis(); c.add(Calendar.DAY_OF_YEAR,1); long end=c.getTimeInMillis();
        try(Cursor result=getReadableDatabase().rawQuery("SELECT COALESCE(SUM(amount_ml),0) FROM water_entries WHERE logged_at>=? AND logged_at<?",new String[]{Long.toString(start),Long.toString(end)})){
            return result.moveToFirst()?result.getInt(0):0;
        }
    }
    void addWater(int amount) {
        ContentValues v=new ContentValues(); v.put("id",UUID.randomUUID().toString()); v.put("logged_at",System.currentTimeMillis()); v.put("amount_ml",amount);
        getWritableDatabase().insert("water_entries",null,v);
    }
    List<DailyTask> getTasksForDay(String dayKey) {
        List<DailyTask> values = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,task_day,title,reminder_at,is_done,created_at FROM daily_tasks WHERE task_day=? ORDER BY is_done, CASE WHEN reminder_at>0 THEN reminder_at ELSE 9223372036854775807 END, created_at",
                new String[]{dayKey})) {
            while (c.moveToNext()) values.add(readDailyTask(c));
        }
        return values;
    }
    List<DailyTask> getPendingTaskReminders(long afterMillis) {
        List<DailyTask> values = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,task_day,title,reminder_at,is_done,created_at FROM daily_tasks WHERE is_done=0 AND reminder_at>? ORDER BY reminder_at",
                new String[]{Long.toString(afterMillis)})) {
            while (c.moveToNext()) values.add(readDailyTask(c));
        }
        return values;
    }
    DailyTask getTask(String id) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,task_day,title,reminder_at,is_done,created_at FROM daily_tasks WHERE id=?",
                new String[]{id})) {
            return c.moveToFirst() ? readDailyTask(c) : null;
        }
    }
    private DailyTask readDailyTask(Cursor c) {
        return new DailyTask(c.getString(0), c.getString(1), c.getString(2), c.getLong(3), c.getInt(4) != 0, c.getLong(5));
    }
    String addTask(String dayKey, String title, long reminderAt) {
        String id = UUID.randomUUID().toString();
        ContentValues v = new ContentValues(); v.put("id", id); v.put("task_day", dayKey); v.put("title", title);
        v.put("reminder_at", reminderAt); v.put("is_done", 0); v.put("created_at", System.currentTimeMillis());
        getWritableDatabase().insertOrThrow("daily_tasks", null, v);
        return id;
    }
    void updateTask(String id, String title, long reminderAt) {
        ContentValues v = new ContentValues(); v.put("title", title); v.put("reminder_at", reminderAt);
        getWritableDatabase().update("daily_tasks", v, "id=?", new String[]{id});
    }
    void setTaskDone(String id, boolean done) {
        ContentValues v = new ContentValues(); v.put("is_done", done ? 1 : 0);
        getWritableDatabase().update("daily_tasks", v, "id=?", new String[]{id});
    }
    void deleteTask(String id) { getWritableDatabase().delete("daily_tasks", "id=?", new String[]{id}); }

    List<MealEntry> getMealsForToday() { return getMealsForDay(stepDateKey(System.currentTimeMillis())); }
    List<MealEntry> getMealsForDay(String dayKey) {
        String[] parts=dayKey.split("-");
        if(parts.length!=3)return new ArrayList<>();
        Calendar c=Calendar.getInstance();c.clear();
        c.set(Integer.parseInt(parts[0]),Integer.parseInt(parts[1])-1,Integer.parseInt(parts[2]),0,0,0);
        c.set(Calendar.MILLISECOND,0);
        long start=c.getTimeInMillis();c.add(Calendar.DAY_OF_YEAR,1);return getMealsBetween(start,c.getTimeInMillis());
    }
    private List<MealEntry> getMealsBetween(long start, long end) {
        List<MealEntry> values = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,logged_at,food_name,brand,food_code,amount,amount_unit,nutrients_json,source FROM meal_entries WHERE logged_at>=? AND logged_at<? ORDER BY logged_at DESC",
                new String[]{Long.toString(start), Long.toString(end)})) {
            while (c.moveToNext()) values.add(readMealEntry(c));
        }
        return values;
    }
    List<MealEntry> getRecentMeals(int limit) {
        List<MealEntry> values = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,logged_at,food_name,brand,food_code,amount,amount_unit,nutrients_json,source FROM meal_entries ORDER BY logged_at DESC LIMIT ?",
                new String[]{Integer.toString(Math.max(1, limit))})) {
            while (c.moveToNext()) values.add(readMealEntry(c));
        }
        return values;
    }
    private MealEntry readMealEntry(Cursor c) {
        return new MealEntry(c.getString(0), c.getLong(1), c.getString(2), c.getString(3), c.getString(4),
                c.getDouble(5), c.getString(6), c.getString(7), c.getString(8));
    }
    void addMealEntry(String foodName, String brand, String foodCode, double amount, String amountUnit,
                      String nutrientsJson, String source, long loggedAt) {
        ContentValues v = new ContentValues(); v.put("id", UUID.randomUUID().toString());
        v.put("logged_at", loggedAt); v.put("food_name", foodName); v.put("brand", brand);
        v.put("food_code", foodCode); v.put("amount", amount); v.put("amount_unit", amountUnit);
        v.put("nutrients_json", nutrientsJson); v.put("source", source);
        getWritableDatabase().insertOrThrow("meal_entries", null, v);
    }
    void deleteMealEntry(String id) { getWritableDatabase().delete("meal_entries", "id=?", new String[]{id}); }

    static String stepDateKey(long timestamp) {
        return new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new java.util.Date(timestamp));
    }
    int getTodayStepCount() { return getStepCount(stepDateKey(System.currentTimeMillis())); }
    int getStepCount(String dayKey) { return getStepCount(getReadableDatabase(),dayKey); }
    private int getStepCount(SQLiteDatabase db,String dayKey) {
        try(Cursor c=db.rawQuery("SELECT steps FROM step_days WHERE day_key=?",new String[]{dayKey})){
            return c.moveToFirst()?c.getInt(0):0;
        }
    }
    int[] getStepWeek(long startMillis) {
        Calendar end=Calendar.getInstance(); end.setTimeInMillis(startMillis); end.add(Calendar.DAY_OF_YEAR,6);
        String first=stepDateKey(startMillis),last=stepDateKey(end.getTimeInMillis());
        Map<String,Integer> found=new HashMap<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT day_key,steps FROM step_days WHERE day_key>=? AND day_key<=?",
                new String[]{first,last})){while(c.moveToNext())found.put(c.getString(0),c.getInt(1));}
        int[] values=new int[7]; Calendar day=Calendar.getInstance(); day.setTimeInMillis(startMillis);
        for(int i=0;i<7;i++){Integer value=found.get(stepDateKey(day.getTimeInMillis()));values[i]=value==null?0:value;day.add(Calendar.DAY_OF_YEAR,1);}
        return values;
    }
    void addManualSteps(String dayKey,int amount) {
        if(amount>0)getWritableDatabase().execSQL("INSERT INTO step_days(day_key,steps) VALUES(?,?) ON CONFLICT(day_key) DO UPDATE SET steps=steps+excluded.steps",new Object[]{dayKey,amount});
    }
    synchronized int recordDetectedSteps(int amount,String eventDay,String today) {
        if(amount>0)getWritableDatabase().execSQL("INSERT INTO step_days(day_key,steps) VALUES(?,?) ON CONFLICT(day_key) DO UPDATE SET steps=steps+excluded.steps",new Object[]{eventDay,amount});
        return getStepCount(today);
    }
    synchronized int recordSensorSteps(int total,int bootCount,String eventDay,String today) {
        SQLiteDatabase db=getWritableDatabase(); db.beginTransaction();
        try {
            int delta=0;
            try(Cursor c=db.rawQuery("SELECT last_total,boot_count FROM step_sensor_state WHERE id=1",null)){
                if(c.moveToFirst()){int previous=c.getInt(0),previousBoot=c.getInt(1);
                    delta=bootCount==previousBoot&&total>=previous?total-previous:Math.max(0,total);}
            }
            db.execSQL("INSERT OR REPLACE INTO step_sensor_state(id,last_total,boot_count) VALUES(1,?,?)",new Object[]{Math.max(0,total),bootCount});
            if(delta>0)db.execSQL("INSERT INTO step_days(day_key,steps) VALUES(?,?) ON CONFLICT(day_key) DO UPDATE SET steps=steps+excluded.steps",new Object[]{eventDay,delta});
            int count=getStepCount(db,today); db.setTransactionSuccessful(); return count;
        } finally { db.endTransaction(); }
    }

    JSONObject exportBackup(SharedPreferences prefs) throws Exception {
        JSONObject root=new JSONObject(); root.put("app","GlowUp"); root.put("backupVersion",1); root.put("exportedAt",System.currentTimeMillis());
        SQLiteDatabase db=getReadableDatabase();
        root.put("planDays",tableToJson(db,"plan_days")); root.put("planExercises",tableToJson(db,"plan_exercises"));
        root.put("workouts",tableToJson(db,"workouts")); root.put("workoutExercises",tableToJson(db,"workout_exercises"));
        root.put("workoutSets",tableToJson(db,"workout_sets")); root.put("waterEntries",tableToJson(db,"water_entries"));
        root.put("stepDays",tableToJson(db,"step_days"));
        root.put("dailyTasks",tableToJson(db,"daily_tasks")); root.put("mealEntries",tableToJson(db,"meal_entries"));
        JSONObject settings=new JSONObject();
        String[] ints={"goal_ml","water_interval","water_start_hour","water_start_minute","water_end_hour","water_end_minute","gym_hour","gym_minute"};
        int[] defaults={5000,60,8,0,22,0,19,0};
        for(int i=0;i<ints.length;i++)settings.put(ints[i],prefs.getInt(ints[i],defaults[i]));
        settings.put("step_goal",prefs.getInt("step_goal",10000));
        settings.put("gym_enabled",prefs.getBoolean("gym_enabled",true)); settings.put("water_enabled",prefs.getBoolean("water_enabled",true));
        settings.put("use_lb",prefs.getBoolean("use_lb",false)); root.put("settings",settings);
        return root;
    }
    private JSONArray tableToJson(SQLiteDatabase db,String table) throws Exception {
        JSONArray rows=new JSONArray();
        try(Cursor c=db.rawQuery("SELECT * FROM "+table,null)) {
            while(c.moveToNext()) {
                JSONObject row=new JSONObject();
                for(int i=0;i<c.getColumnCount();i++) switch(c.getType(i)) {
                    case Cursor.FIELD_TYPE_INTEGER: row.put(c.getColumnName(i),c.getLong(i)); break;
                    case Cursor.FIELD_TYPE_FLOAT: row.put(c.getColumnName(i),c.getDouble(i)); break;
                    case Cursor.FIELD_TYPE_STRING: row.put(c.getColumnName(i),c.getString(i)); break;
                    case Cursor.FIELD_TYPE_NULL: row.put(c.getColumnName(i),JSONObject.NULL); break;
                }
                rows.put(row);
            }
        }
        return rows;
    }
    void restoreBackup(JSONObject root,SharedPreferences prefs) throws Exception {
        if(!"GlowUp".equals(root.optString("app"))||root.optInt("backupVersion")!=1)throw new IllegalArgumentException("Unsupported backup");
        SQLiteDatabase db=getWritableDatabase(); db.beginTransaction();
        try {
            JSONArray days=root.optJSONArray("planDays");
            if(days!=null)for(int i=0;i<days.length();i++){JSONObject r=days.getJSONObject(i);ContentValues v=new ContentValues();v.put("day_index",r.getInt("day_index"));v.put("title",r.getString("title"));v.put("focus",r.getString("focus"));db.insertWithOnConflict("plan_days",null,v,SQLiteDatabase.CONFLICT_REPLACE);}
            JSONArray moves=root.optJSONArray("planExercises");
            if(moves!=null)for(int i=0;i<moves.length();i++){JSONObject r=moves.getJSONObject(i);int day=r.getInt("day_index");String name=r.getString("name");if(!exists(db,"SELECT id FROM plan_exercises WHERE day_index=? AND LOWER(name)=LOWER(?)",new String[]{Integer.toString(day),name})){int reps=r.getInt("target_reps");ContentValues v=new ContentValues();v.put("day_index",day);v.put("name",name);v.put("equipment",r.optString("equipment","Machine"));v.put("target_sets",r.getInt("target_sets"));v.put("target_reps",reps);v.put("target_reps_max",r.optInt("target_reps_max",reps));v.put("sort_order",r.optInt("sort_order"));db.insert("plan_exercises",null,v);}}
            JSONArray workouts=root.optJSONArray("workouts");
            if(workouts!=null)for(int i=0;i<workouts.length();i++){JSONObject r=workouts.getJSONObject(i);ContentValues v=new ContentValues();v.put("id",r.getString("id"));v.put("day_index",r.getInt("day_index"));v.put("title",r.getString("title"));v.put("started_at",r.getLong("started_at"));v.put("ended_at",r.optLong("ended_at"));db.insertWithOnConflict("workouts",null,v,SQLiteDatabase.CONFLICT_IGNORE);}
            Map<Integer,Integer> idMap=new HashMap<>(); JSONArray exercises=root.optJSONArray("workoutExercises");
            if(exercises!=null)for(int i=0;i<exercises.length();i++){JSONObject r=exercises.getJSONObject(i);int old=r.getInt("id");String workout=r.getString("workout_id"),name=r.getString("name");int local=findExercise(db,workout,name);if(local<0){ContentValues v=new ContentValues();v.put("workout_id",workout);v.put("name",name);v.put("sort_order",r.getInt("sort_order"));local=(int)db.insert("workout_exercises",null,v);}if(local>0)idMap.put(old,local);}
            JSONArray sets=root.optJSONArray("workoutSets");
            if(sets!=null)for(int i=0;i<sets.length();i++){JSONObject r=sets.getJSONObject(i);Integer exercise=idMap.get(r.getInt("exercise_id"));if(exercise==null)continue;int number=r.getInt("set_no");if(!exists(db,"SELECT id FROM workout_sets WHERE exercise_id=? AND set_no=?",new String[]{exercise.toString(),Integer.toString(number)})){ContentValues v=new ContentValues();v.put("exercise_id",exercise);v.put("set_no",number);v.put("weight_kg",r.optDouble("weight_kg"));v.put("reps",r.optInt("reps"));v.put("completed",r.optInt("completed"));db.insert("workout_sets",null,v);}}
            JSONArray water=root.optJSONArray("waterEntries");
            if(water!=null)for(int i=0;i<water.length();i++){JSONObject r=water.getJSONObject(i);ContentValues v=new ContentValues();v.put("id",r.getString("id"));v.put("logged_at",r.getLong("logged_at"));v.put("amount_ml",r.getInt("amount_ml"));db.insertWithOnConflict("water_entries",null,v,SQLiteDatabase.CONFLICT_IGNORE);}
            JSONArray steps=root.optJSONArray("stepDays");
            if(steps!=null)for(int i=0;i<steps.length();i++){
                JSONObject r=steps.getJSONObject(i);String day=r.getString("day_key");
                int merged=Math.max(getStepCount(db,day),Math.max(0,r.optInt("steps")));
                ContentValues v=new ContentValues();v.put("day_key",day);v.put("steps",merged);
                db.insertWithOnConflict("step_days",null,v,SQLiteDatabase.CONFLICT_REPLACE);
            }
            JSONArray tasks=root.optJSONArray("dailyTasks");
            if(tasks!=null)for(int i=0;i<tasks.length();i++){
                JSONObject r=tasks.getJSONObject(i);ContentValues v=new ContentValues();
                v.put("id",r.getString("id"));v.put("task_day",r.getString("task_day"));v.put("title",r.getString("title"));
                v.put("reminder_at",r.optLong("reminder_at"));v.put("is_done",r.optInt("is_done"));v.put("created_at",r.optLong("created_at"));
                db.insertWithOnConflict("daily_tasks",null,v,SQLiteDatabase.CONFLICT_IGNORE);
            }
            JSONArray meals=root.optJSONArray("mealEntries");
            if(meals!=null)for(int i=0;i<meals.length();i++){
                JSONObject r=meals.getJSONObject(i);ContentValues v=new ContentValues();
                v.put("id",r.getString("id"));v.put("logged_at",r.getLong("logged_at"));v.put("food_name",r.getString("food_name"));
                v.put("brand",r.optString("brand"));v.put("food_code",r.optString("food_code"));v.put("amount",r.optDouble("amount"));
                v.put("amount_unit",r.optString("amount_unit","g"));v.put("nutrients_json",r.optString("nutrients_json","{}"));
                v.put("source",r.optString("source","Open Food Facts"));db.insertWithOnConflict("meal_entries",null,v,SQLiteDatabase.CONFLICT_IGNORE);
            }
            JSONObject s=root.optJSONObject("settings");
            if(s!=null){SharedPreferences.Editor e=prefs.edit();String[] keys={"goal_ml","water_interval","water_start_hour","water_start_minute","water_end_hour","water_end_minute","gym_hour","gym_minute","step_goal"};for(String k:keys)if(s.has(k))e.putInt(k,s.optInt(k));if(s.has("gym_enabled"))e.putBoolean("gym_enabled",s.optBoolean("gym_enabled"));if(s.has("water_enabled"))e.putBoolean("water_enabled",s.optBoolean("water_enabled"));if(s.has("use_lb"))e.putBoolean("use_lb",s.optBoolean("use_lb"));e.apply();}
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
    private boolean exists(SQLiteDatabase db,String sql,String[] args){try(Cursor c=db.rawQuery(sql,args)){return c.moveToFirst();}}
    private int findExercise(SQLiteDatabase db,String workout,String name){try(Cursor c=db.rawQuery("SELECT id FROM workout_exercises WHERE workout_id=? AND LOWER(name)=LOWER(?)",new String[]{workout,name})){return c.moveToFirst()?c.getInt(0):-1;}}

    static final class DailyTask {
        final String id, dayKey, title; final long reminderAt, createdAt; final boolean done;
        DailyTask(String id, String dayKey, String title, long reminderAt, boolean done, long createdAt) {
            this.id=id; this.dayKey=dayKey; this.title=title; this.reminderAt=reminderAt; this.done=done; this.createdAt=createdAt;
        }
    }
    static final class MealEntry {
        final String id, foodName, brand, foodCode, amountUnit, nutrientsJson, source;
        final long loggedAt; final double amount;
        MealEntry(String id,long loggedAt,String foodName,String brand,String foodCode,double amount,String amountUnit,String nutrientsJson,String source) {
            this.id=id;this.loggedAt=loggedAt;this.foodName=foodName;this.brand=brand;this.foodCode=foodCode;
            this.amount=amount;this.amountUnit=amountUnit;this.nutrientsJson=nutrientsJson;this.source=source;
        }
    }
    static final class PlanDay {
        final int dayIndex; final String title,focus; final List<PlanMove> moves=new ArrayList<>();
        PlanDay(int dayIndex,String title,String focus){this.dayIndex=dayIndex;this.title=title;this.focus=focus;}
    }
    static final class PlanMove {
        final int id,dayIndex,targetSets,targetReps,targetRepsMax,sortOrder; final String name,equipment;
        PlanMove(int id,int dayIndex,String name,String equipment,int targetSets,int targetReps,int targetRepsMax,int sortOrder){this.id=id;this.dayIndex=dayIndex;this.name=name;this.equipment=equipment;this.targetSets=targetSets;this.targetReps=targetReps;this.targetRepsMax=targetRepsMax;this.sortOrder=sortOrder;}
    }
    private static final class PlanEntry {
        final String name,equipment; final int sets,minReps,maxReps;
        PlanEntry(String name,String equipment,int sets,int minReps,int maxReps){this.name=name;this.equipment=equipment;this.sets=sets;this.minReps=minReps;this.maxReps=maxReps;}
    }
    static final class Workout {
        final String id,title; final int dayIndex; final long startedAt,endedAt;
        Workout(String id,int dayIndex,String title,long startedAt,long endedAt){this.id=id;this.dayIndex=dayIndex;this.title=title;this.startedAt=startedAt;this.endedAt=endedAt;}
    }
    static final class SessionMove {
        final int id,sortOrder; final String name; final List<WorkoutSet> sets=new ArrayList<>();
        SessionMove(int id,String name,int sortOrder){this.id=id;this.name=name;this.sortOrder=sortOrder;}
    }
    static final class WorkoutSet {
        final int id,number,reps; final double weight; final boolean completed;
        WorkoutSet(int id,int number,double weight,int reps,boolean completed){this.id=id;this.number=number;this.weight=weight;this.reps=reps;this.completed=completed;}
    }
    static final class WorkoutSummary {
        final String id,title; final int dayIndex,durationSeconds,completedSets; final long startedAt,endedAt;
        WorkoutSummary(String id,int dayIndex,String title,long startedAt,long endedAt,int durationSeconds,int completedSets){this.id=id;this.dayIndex=dayIndex;this.title=title;this.startedAt=startedAt;this.endedAt=endedAt;this.durationSeconds=durationSeconds;this.completedSets=completedSets;}
    }
    static final class PersonalRecord {
        final String exercise; final double weight; final int reps; final long when;
        PersonalRecord(String exercise,double weight,int reps,long when){this.exercise=exercise;this.weight=weight;this.reps=reps;this.when=when;}
    }

}
