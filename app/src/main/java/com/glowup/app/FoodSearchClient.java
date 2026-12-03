package com.glowup.app;

import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class FoodSearchClient {
    interface Callback { void onResult(List<FoodItem> foods, String error); }
    private static final ExecutorService WORKER = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    static final String SOURCE = "Open Food Facts";

    static final class NutrientDef {
        final String key, label, unit, sourceKey;
        final double scale;
        final boolean micro;
        NutrientDef(String key,String label,String unit,String sourceKey,double scale,boolean micro) {
            this.key=key;this.label=label;this.unit=unit;this.sourceKey=sourceKey;this.scale=scale;this.micro=micro;
        }
    }
    static final List<NutrientDef> NUTRIENTS;
    static {
        List<NutrientDef> values = new ArrayList<>();
        values.add(new NutrientDef("calories","Calories","kcal","energy-kcal",1,false));
        values.add(new NutrientDef("protein","Protein","g","proteins",1,false));
        values.add(new NutrientDef("carbohydrate","Carbohydrate","g","carbohydrates",1,false));
        values.add(new NutrientDef("fat","Total fat","g","fat",1,false));
        values.add(new NutrientDef("fiber","Fiber","g","fiber",1,false));
        values.add(new NutrientDef("sugars","Sugars","g","sugars",1,false));
        values.add(new NutrientDef("saturated-fat","Saturated fat","g","saturated-fat",1,false));
        values.add(new NutrientDef("salt","Salt","g","salt",1,false));
        values.add(new NutrientDef("sodium","Sodium","mg","sodium",1000,true));
        values.add(new NutrientDef("cholesterol","Cholesterol","mg","cholesterol",1000,true));
        values.add(new NutrientDef("calcium","Calcium","mg","calcium",1000,true));
        values.add(new NutrientDef("iron","Iron","mg","iron",1000,true));
        values.add(new NutrientDef("potassium","Potassium","mg","potassium",1000,true));
        values.add(new NutrientDef("magnesium","Magnesium","mg","magnesium",1000,true));
        values.add(new NutrientDef("phosphorus","Phosphorus","mg","phosphorus",1000,true));
        values.add(new NutrientDef("zinc","Zinc","mg","zinc",1000,true));
        values.add(new NutrientDef("vitamin-a","Vitamin A","mcg","vitamin-a",1000000,true));
        values.add(new NutrientDef("vitamin-b1","Thiamin (B1)","mg","vitamin-b1",1000,true));
        values.add(new NutrientDef("vitamin-b2","Riboflavin (B2)","mg","vitamin-b2",1000,true));
        values.add(new NutrientDef("vitamin-b3","Niacin (B3)","mg","vitamin-b3",1000,true));
        values.add(new NutrientDef("vitamin-b6","Vitamin B6","mg","vitamin-b6",1000,true));
        values.add(new NutrientDef("vitamin-b9","Folate (B9)","mcg","vitamin-b9",1000000,true));
        values.add(new NutrientDef("vitamin-b12","Vitamin B12","mcg","vitamin-b12",1000000,true));
        values.add(new NutrientDef("vitamin-c","Vitamin C","mg","vitamin-c",1000,true));
        values.add(new NutrientDef("vitamin-d","Vitamin D","mcg","vitamin-d",1000000,true));
        values.add(new NutrientDef("vitamin-e","Vitamin E","mg","vitamin-e",1000,true));
        values.add(new NutrientDef("vitamin-k","Vitamin K","mcg","vitamin-k",1000000,true));
        NUTRIENTS = Collections.unmodifiableList(values);
    }

    static final class FoodItem {
        final String code, name, brand, amountUnit;
        final double servingAmount;
        final JSONObject per100;
        FoodItem(String code,String name,String brand,String amountUnit,double servingAmount,JSONObject per100) {
            this.code=code;this.name=name;this.brand=brand;this.amountUnit=amountUnit;
            this.servingAmount=servingAmount;this.per100=per100;
        }
        String subtitle() { return brand.isEmpty() ? "Open Food Facts" : brand + " | Open Food Facts"; }
        static FoodItem fromProduct(JSONObject product) {
            String name=product.optString("product_name","").trim();
            if(name.isEmpty())name=product.optString("generic_name","").trim();
            JSONObject per100=normalize(product.optJSONObject("nutriments"));
            if(name.isEmpty()||per100.length()==0)return null;
            String brand=product.optString("brands","").trim();
            String code=product.optString("code",product.optString("id","")).trim();
            String serving=product.optString("serving_size","").toLowerCase(Locale.ROOT);
            String quantityUnit=product.optString("product_quantity_unit","").toLowerCase(Locale.ROOT);
            String amountUnit=(serving.contains("ml")||serving.contains("cl")||serving.contains(" fl oz")||quantityUnit.equals("ml")||quantityUnit.equals("l"))?"ml":"g";
            double portion=product.optDouble("serving_quantity",100);
            if(portion<=0||portion>3000)portion=100;
            return new FoodItem(code,name,brand,amountUnit,portion,per100);
        }
        static FoodItem fromMeal(GlowDb.MealEntry meal) {
            try { return new FoodItem(meal.foodCode,meal.foodName,meal.brand,meal.amountUnit,meal.amount,new JSONObject(meal.nutrientsJson)); }
            catch(Exception e) { return null; }
        }
    }

    private FoodSearchClient() { }

    static void search(String query, Callback callback) {
        String term=query==null?"":query.trim();
        if(term.length()<2){MAIN.post(()->callback.onResult(Collections.emptyList(),null));return;}
        WORKER.execute(()->{
            List<FoodItem> foods=new ArrayList<>(); String error=null; HttpURLConnection connection=null;
            try {
                String encoded=URLEncoder.encode(term,StandardCharsets.UTF_8.name());
                String url="https://world.openfoodfacts.org/cgi/search.pl?search_terms="+encoded+"&search_simple=1&action=process&json=1&page_size=15&fields=code,product_name,generic_name,brands,quantity,product_quantity_unit,serving_size,serving_quantity,nutriments";
                connection=(HttpURLConnection)new URL(url).openConnection();
                connection.setRequestMethod("GET");connection.setConnectTimeout(10000);connection.setReadTimeout(12000);
                connection.setRequestProperty("User-Agent","GlowUp/1.0 (Android food log)");
                connection.setRequestProperty("Accept","application/json");
                int status=connection.getResponseCode();
                if(status<200||status>=300)throw new IllegalStateException("Food lookup returned HTTP "+status);
                StringBuilder body=new StringBuilder();
                try(InputStream input=connection.getInputStream();BufferedReader reader=new BufferedReader(new InputStreamReader(input,StandardCharsets.UTF_8))){
                    String line;while((line=reader.readLine())!=null)body.append(line);
                }
                JSONObject root=new JSONObject(body.toString());JSONArray products=root.optJSONArray("products");
                if(products!=null)for(int i=0;i<products.length();i++){
                    FoodItem food=FoodItem.fromProduct(products.optJSONObject(i));if(food!=null)foods.add(food);
                }
            } catch(Exception e) { error="Food lookup is unavailable. Check your connection and try again."; }
            finally { if(connection!=null)connection.disconnect(); }
            List<FoodItem> result=foods;String failure=error;MAIN.post(()->callback.onResult(result,failure));
        });
    }

    static JSONObject normalize(JSONObject raw) {
        JSONObject values=new JSONObject();if(raw==null)return values;
        for(NutrientDef def:NUTRIENTS){
            String rawKey=def.sourceKey+"_100g";
            double value=raw.optDouble(rawKey,Double.NaN);
            if(Double.isNaN(value)||value<0){
                if(def.key.equals("carbohydrate"))value=raw.optDouble("carbohydrates-total_100g",Double.NaN);
                if(def.key.equals("vitamin-b3"))value=raw.optDouble("vitamin-pp_100g",raw.optDouble("niacin_100g",Double.NaN));
                if(def.key.equals("vitamin-b9"))value=raw.optDouble("folates_100g",Double.NaN);
                if(def.key.equals("calories")){
                    double kj=raw.optDouble("energy-kj_100g",raw.optDouble("energy_100g",Double.NaN));
                    if(!Double.isNaN(kj))value=kj/4.184;
                }
            }
            if(!Double.isNaN(value)&&value>=0)try{values.put(def.key,value*def.scale);}catch(Exception ignored){}
        }
        return values;
    }

    static JSONObject scale(JSONObject per100,double amount) {
        JSONObject scaled=new JSONObject();if(per100==null)return scaled;
        for(NutrientDef def:NUTRIENTS)if(per100.has(def.key))try{scaled.put(def.key,per100.optDouble(def.key)*amount/100.0);}catch(Exception ignored){}
        return scaled;
    }

    static JSONObject totalMeals(List<GlowDb.MealEntry> meals) {
        JSONObject total=new JSONObject();
        for(GlowDb.MealEntry meal:meals)try{
            JSONObject portion=scale(new JSONObject(meal.nutrientsJson),meal.amount);
            for(NutrientDef def:NUTRIENTS)if(portion.has(def.key))total.put(def.key,total.optDouble(def.key,0)+portion.optDouble(def.key));
        }catch(Exception ignored){}
        return total;
    }

    static String formatValue(JSONObject values,String key) {
        if(values==null||!values.has(key))return "n/a";
        NutrientDef def=null;for(NutrientDef item:NUTRIENTS)if(item.key.equals(key)){def=item;break;}
        if(def==null)return "n/a";
        double value=values.optDouble(key,0);
        String number=def.unit.equals("kcal")?String.format(Locale.getDefault(),"%.0f",value):
                String.format(Locale.getDefault(),Math.abs(value)>=100?"%.0f":"%.1f",value);
        return number+" "+def.unit;
    }

    static String macroLine(JSONObject values) {
        return "P "+formatValue(values,"protein")+"   C "+formatValue(values,"carbohydrate")+"   F "+formatValue(values,"fat");
    }
}
