package android.content;
import android.content.res.Resources;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
public class Context {
 public static final int MODE_PRIVATE=0;
 public static final String CLIPBOARD_SERVICE="clipboard";
 private final Resources resources=new Resources();
 private final ClipboardManager clipboard=new ClipboardManager();
 private final Map<String,Map<String,Object>> prefs=new HashMap<>();
 public Resources getResources(){return resources;}
 public Object getSystemService(String name){return clipboard;}
 public SharedPreferences getSharedPreferences(String name,int mode){
  Map<String,Object> store=prefs.computeIfAbsent(name,k->new HashMap<>());
  return new SharedPreferences(){
   @Override public Map<String,?> getAll(){return new HashMap<>(store);}
   @Override public String getString(String k,String def){Object v=store.get(k);return v instanceof String s?s:def;}
   @Override public Set<String> getStringSet(String k,Set<String> def){return def;}
   @Override public int getInt(String k,int def){Object v=store.get(k);return v instanceof Integer i?i:def;}
   @Override public long getLong(String k,long def){Object v=store.get(k);return v instanceof Long l?l:def;}
   @Override public float getFloat(String k,float def){Object v=store.get(k);return v instanceof Float f?f:def;}
   @Override public boolean getBoolean(String k,boolean def){Object v=store.get(k);return v instanceof Boolean b?b:def;}
   @Override public boolean contains(String k){return store.containsKey(k);}
   @Override public Editor edit(){
    return new Editor(){
     private final Map<String,Object> pending=new HashMap<>();
     private final Set<String> removed=new HashSet<>();
     private boolean clear;
     @Override public Editor putString(String k,String v){pending.put(k,v);return this;}
     @Override public Editor putStringSet(String k,Set<String> v){pending.put(k,v);return this;}
     @Override public Editor putInt(String k,int v){pending.put(k,v);return this;}
     @Override public Editor putLong(String k,long v){pending.put(k,v);return this;}
     @Override public Editor putFloat(String k,float v){pending.put(k,v);return this;}
     @Override public Editor putBoolean(String k,boolean v){pending.put(k,v);return this;}
     @Override public Editor remove(String k){removed.add(k);return this;}
     @Override public Editor clear(){clear=true;return this;}
     @Override public boolean commit(){apply();return true;}
     @Override public void apply(){
      if(clear)store.clear();
      for(String k:removed)store.remove(k);
      for(Map.Entry<String,Object> e:pending.entrySet()){
       if(e.getValue()==null)store.remove(e.getKey());else store.put(e.getKey(),e.getValue());
      }
     }
    };
   }
   @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){}
   @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){}
  };
 }
}
