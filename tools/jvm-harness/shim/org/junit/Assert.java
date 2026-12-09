package org.junit;
import java.util.Objects;
public class Assert {
  public static void fail(String m){ throw new AssertionError(m); }
  public static void assertTrue(boolean b){ if(!b) throw new AssertionError("expected true"); }
  public static void assertTrue(String m, boolean b){ if(!b) throw new AssertionError(m); }
  public static void assertFalse(boolean b){ if(b) throw new AssertionError("expected false"); }
  public static void assertFalse(String m, boolean b){ if(b) throw new AssertionError(m); }
  public static void assertNull(Object o){ if(o!=null) throw new AssertionError("expected null but was <"+o+">"); }
  public static void assertNull(String m, Object o){ if(o!=null) throw new AssertionError(m+" (was <"+o+">)"); }
  public static void assertNotNull(Object o){ if(o==null) throw new AssertionError("expected not null"); }
  public static void assertNotNull(String m, Object o){ if(o==null) throw new AssertionError(m); }
  public static void assertEquals(Object e,Object a){ if(!Objects.equals(e,a)) throw new AssertionError("expected:<"+e+"> but was:<"+a+">"); }
  public static void assertEquals(String m,Object e,Object a){ if(!Objects.equals(e,a)) throw new AssertionError(m+" expected:<"+e+"> but was:<"+a+">"); }
  public static void assertEquals(long e,long a){ if(e!=a) throw new AssertionError("expected:<"+e+"> but was:<"+a+">"); }
  public static void assertEquals(String m,long e,long a){ if(e!=a) throw new AssertionError(m+" expected:<"+e+"> but was:<"+a+">"); }
  public static void assertEquals(double e,double a,double d){ if(Double.compare(e,a)!=0 && !(Math.abs(e-a)<=d)) throw new AssertionError("expected:<"+e+"> but was:<"+a+">"); }
  public static void assertEquals(String m,double e,double a,double d){ if(Double.compare(e,a)!=0 && !(Math.abs(e-a)<=d)) throw new AssertionError(m+" expected:<"+e+"> but was:<"+a+">"); }
  public static void assertNotEquals(Object u,Object a){ if(Objects.equals(u,a)) throw new AssertionError("unexpected equal <"+a+">"); }
  public static void assertSame(Object e,Object a){ if(e!=a) throw new AssertionError("not same"); }
  public static void assertArrayEquals(byte[] e, byte[] a){ if(!java.util.Arrays.equals(e,a)) throw new AssertionError("arrays differ"); }
}
