package org.junit;
public class Assume {
  public static class AssumptionViolatedException extends RuntimeException { public AssumptionViolatedException(String m){super(m);} }
  public static void assumeTrue(boolean b){ if(!b) throw new AssumptionViolatedException("assumption"); }
  public static void assumeTrue(String m, boolean b){ if(!b) throw new AssumptionViolatedException(m); }
}
