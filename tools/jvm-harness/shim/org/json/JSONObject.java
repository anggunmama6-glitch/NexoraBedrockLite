package org.json;
import java.util.*;
/** Shim minimal yang meniru perilaku org.json:json 20240303 untuk harness uji lokal. */
public class JSONObject {
    public static final Object NULL = new Object() { @Override public boolean equals(Object o){return o==this||o==null;} @Override public int hashCode(){return 0;} @Override public String toString(){return "null";} };
    final LinkedHashMap<String,Object> map = new LinkedHashMap<>();
    public JSONObject() {}
    public JSONObject(String src) { Parser p = new Parser(src); Object v = p.value(); p.end(); if(!(v instanceof JSONObject)) throw new JSONException("A JSONObject text must begin with '{'"); map.putAll(((JSONObject)v).map); }
    public Object remove(String k){return map.remove(k);}
    public boolean has(String k){return map.containsKey(k);}
    public boolean isNull(String k){Object o=map.get(k);return o==null||o==NULL;}
    public Object get(String k){ Object o=map.get(k); if(o==null) throw new JSONException("JSONObject[\""+k+"\"] not found."); return o; }
    public JSONObject put(String k,Object v){ if(k==null) throw new NullPointerException("Null key."); if(v==null) map.remove(k); else map.put(k,v); return this; }
    public JSONObject put(String k,int v){return put(k,(Object)Integer.valueOf(v));}
    public JSONObject put(String k,long v){return put(k,(Object)Long.valueOf(v));}
    public JSONObject put(String k,boolean v){return put(k,(Object)Boolean.valueOf(v));}
    public JSONObject put(String k,double v){return put(k,(Object)Double.valueOf(v));}
    public String getString(String k){Object o=get(k); if(o instanceof String) return (String)o; throw new JSONException("JSONObject[\""+k+"\"] is not a string.");}
    public String optString(String k,String d){Object o=map.get(k); return (o==null||o==NULL)?d:o.toString();}
    public String optString(String k){return optString(k,"");}
    public boolean getBoolean(String k){Object o=get(k); if(o instanceof Boolean) return (Boolean)o; if(o instanceof String){String s=(String)o; if(s.equalsIgnoreCase("true"))return true; if(s.equalsIgnoreCase("false"))return false;} throw new JSONException("JSONObject[\""+k+"\"] is not a Boolean.");}
    public boolean optBoolean(String k,boolean d){try{return isNull(k)?d:getBoolean(k);}catch(JSONException e){return d;}}
    public int getInt(String k){Object o=get(k); if(o instanceof Number) return ((Number)o).intValue(); try{return Integer.parseInt(o.toString());}catch(Exception e){throw new JSONException("JSONObject[\""+k+"\"] is not an int.");}}
    public int optInt(String k,int d){try{return isNull(k)?d:getInt(k);}catch(JSONException e){return d;}}
    public long getLong(String k){Object o=get(k); if(o instanceof Number) return ((Number)o).longValue(); try{return Long.parseLong(o.toString());}catch(Exception e){throw new JSONException("JSONObject[\""+k+"\"] is not a long.");}}
    public double getDouble(String k){Object o=get(k); if(o instanceof Number) return ((Number)o).doubleValue(); try{return Double.parseDouble(o.toString());}catch(Exception e){throw new JSONException("JSONObject[\""+k+"\"] is not a double.");}}
    public JSONArray getJSONArray(String k){Object o=get(k); if(o instanceof JSONArray) return (JSONArray)o; throw new JSONException("JSONObject[\""+k+"\"] is not a JSONArray.");}
    public JSONArray optJSONArray(String k){Object o=map.get(k); return o instanceof JSONArray?(JSONArray)o:null;}
    public JSONObject getJSONObject(String k){Object o=get(k); if(o instanceof JSONObject) return (JSONObject)o; throw new JSONException("JSONObject[\""+k+"\"] is not a JSONObject.");}
    public JSONObject optJSONObject(String k){Object o=map.get(k); return o instanceof JSONObject?(JSONObject)o:null;}
    public Iterator<String> keys(){return map.keySet().iterator();}
    public int length(){return map.size();}
    @Override public String toString(){ StringBuilder sb=new StringBuilder("{"); boolean f=true; for(Map.Entry<String,Object> e:map.entrySet()){ if(!f)sb.append(','); f=false; sb.append(quote(e.getKey())).append(':').append(str(e.getValue())); } return sb.append('}').toString(); }
    public String toString(int indent){ return pretty(this,indent,0); }
    static String pretty(Object v,int ind,int lvl){ String pad=" ".repeat(ind*(lvl+1)), end=" ".repeat(ind*lvl);
        if(v instanceof JSONObject){ JSONObject o=(JSONObject)v; if(o.map.isEmpty()) return "{}"; StringBuilder sb=new StringBuilder("{\n"); int n=0; for(Map.Entry<String,Object> e:o.map.entrySet()){ sb.append(pad).append(quote(e.getKey())).append(": ").append(pretty(e.getValue(),ind,lvl+1)); if(++n<o.map.size()) sb.append(','); sb.append('\n'); } return sb.append(end).append('}').toString(); }
        if(v instanceof JSONArray){ JSONArray a=(JSONArray)v; if(a.list.isEmpty()) return "[]"; StringBuilder sb=new StringBuilder("[\n"); for(int i=0;i<a.list.size();i++){ sb.append(pad).append(pretty(a.list.get(i),ind,lvl+1)); if(i<a.list.size()-1) sb.append(','); sb.append('\n'); } return sb.append(end).append(']').toString(); }
        return str(v); }
    static String str(Object v){ if(v==null||v==NULL) return "null"; if(v instanceof String) return quote((String)v); if(v instanceof Number||v instanceof Boolean||v instanceof JSONObject||v instanceof JSONArray) return v.toString(); return quote(v.toString()); }
    static String quote(String s){ StringBuilder sb=new StringBuilder("\""); for(char c: s.toCharArray()){ switch(c){case '"':sb.append("\\\"");break;case '\\':sb.append("\\\\");break;case '\n':sb.append("\\n");break;case '\r':sb.append("\\r");break;case '\t':sb.append("\\t");break; default: if(c<0x20) sb.append(String.format("\\u%04x",(int)c)); else sb.append(c);} } return sb.append('"').toString(); }
    static class Parser {
        final String s; int i=0; Parser(String s){this.s=s;}
        void ws(){while(i<s.length()&&Character.isWhitespace(s.charAt(i)))i++;}
        void end(){ws(); if(i<s.length()) throw new JSONException("Unexpected data after value at "+i);}
        Object value(){ ws(); if(i>=s.length()) throw new JSONException("Unexpected end");
            char c=s.charAt(i);
            if(c=='{'){ i++; JSONObject o=new JSONObject(); ws(); if(i<s.length()&&s.charAt(i)=='}'){i++;return o;}
                while(true){ ws(); if(i>=s.length()||s.charAt(i)!='"') throw new JSONException("Expected key at "+i); String k=string(); ws(); if(i>=s.length()||s.charAt(i)!=':') throw new JSONException("Expected ':'"); i++; Object v=value(); if(o.map.containsKey(k)) throw new JSONException("Duplicate key \""+k+"\""); o.map.put(k,v==null?NULL:v); ws(); if(i>=s.length()) throw new JSONException("Unterminated object"); char d=s.charAt(i++); if(d=='}')return o; if(d!=',') throw new JSONException("Expected ',' or '}'"); } }
            if(c=='['){ i++; JSONArray a=new JSONArray(); ws(); if(i<s.length()&&s.charAt(i)==']'){i++;return a;}
                while(true){ Object v=value(); a.list.add(v==null?NULL:v); ws(); if(i>=s.length()) throw new JSONException("Unterminated array"); char d=s.charAt(i++); if(d==']')return a; if(d!=',') throw new JSONException("Expected ',' or ']'"); } }
            if(c=='"') return string();
            if(s.startsWith("true",i)){i+=4;return Boolean.TRUE;} if(s.startsWith("false",i)){i+=5;return Boolean.FALSE;} if(s.startsWith("null",i)){i+=4;return NULL;}
            int st=i; while(i<s.length()&&"+-0123456789.eE".indexOf(s.charAt(i))>=0)i++; if(st==i) throw new JSONException("Unexpected character '"+c+"' at "+i);
            String n=s.substring(st,i); try{ if(n.contains(".")||n.contains("e")||n.contains("E")) return Double.valueOf(n); long l=Long.parseLong(n); if(l>=Integer.MIN_VALUE&&l<=Integer.MAX_VALUE) return (int)l; return l; }catch(NumberFormatException e){throw new JSONException("Bad number "+n);} }
        String string(){ i++; StringBuilder sb=new StringBuilder(); while(true){ if(i>=s.length()) throw new JSONException("Unterminated string"); char c=s.charAt(i++); if(c=='"')return sb.toString(); if(c=='\\'){ char d=s.charAt(i++); switch(d){case 'n':sb.append('\n');break;case 't':sb.append('\t');break;case 'r':sb.append('\r');break;case 'b':sb.append('\b');break;case 'f':sb.append('\f');break;case 'u':sb.append((char)Integer.parseInt(s.substring(i,i+4),16));i+=4;break;default:sb.append(d);} } else sb.append(c); } }
    }
}
