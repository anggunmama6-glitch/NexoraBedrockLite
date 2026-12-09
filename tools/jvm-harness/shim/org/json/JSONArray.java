package org.json;
import java.util.*;
public class JSONArray {
    final ArrayList<Object> list = new ArrayList<>();
    public JSONArray() {}
    public JSONArray(String src){ JSONObject.Parser p=new JSONObject.Parser(src); Object v=p.value(); p.end(); if(!(v instanceof JSONArray)) throw new JSONException("A JSONArray text must start with '['"); list.addAll(((JSONArray)v).list); }
    public int length(){return list.size();}
    public JSONArray put(Object v){list.add(v==null?JSONObject.NULL:v);return this;}
    public JSONArray put(int v){return put((Object)Integer.valueOf(v));}
    public JSONArray put(long v){return put((Object)Long.valueOf(v));}
    public JSONArray put(boolean v){return put((Object)Boolean.valueOf(v));}
    public Object get(int i){ if(i<0||i>=list.size()) throw new JSONException("JSONArray["+i+"] not found."); return list.get(i);}
    public boolean isNull(int i){Object o=i>=0&&i<list.size()?list.get(i):null;return o==null||o==JSONObject.NULL;}
    public int getInt(int i){Object o=get(i); if(o instanceof Number) return ((Number)o).intValue(); try{return Integer.parseInt(o.toString());}catch(Exception e){throw new JSONException("JSONArray["+i+"] is not a number.");}}
    public String getString(int i){Object o=get(i); if(o instanceof String) return (String)o; throw new JSONException("JSONArray["+i+"] is not a string.");}
    public String optString(int i){Object o=i>=0&&i<list.size()?list.get(i):null; return (o==null||o==JSONObject.NULL)?"":o.toString();}
    public JSONObject getJSONObject(int i){Object o=get(i); if(o instanceof JSONObject) return (JSONObject)o; throw new JSONException("JSONArray["+i+"] is not a JSONObject.");}
    public JSONObject optJSONObject(int i){Object o=i>=0&&i<list.size()?list.get(i):null; return o instanceof JSONObject?(JSONObject)o:null;}
    public JSONArray getJSONArray(int i){Object o=get(i); if(o instanceof JSONArray) return (JSONArray)o; throw new JSONException("JSONArray["+i+"] is not a JSONArray.");}
    public String toString(int indent){ return JSONObject.pretty(this,indent,0); }
    @Override public String toString(){ StringBuilder sb=new StringBuilder("["); for(int i=0;i<list.size();i++){ if(i>0)sb.append(','); sb.append(JSONObject.str(list.get(i))); } return sb.append(']').toString(); }
}
