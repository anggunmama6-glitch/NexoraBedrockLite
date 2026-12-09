package org.junit.runner;
import java.io.File; import java.lang.reflect.*; import java.net.*; import java.nio.file.*; import java.util.*; import java.util.stream.*;
import org.junit.*; import org.junit.rules.TemporaryFolder;
/** Runner minimal yang meniru semantik JUnit4 untuk: @Test(expected), @Before/@After, @Rule TemporaryFolder, Assume. */
public class NexoraRunner {
  public static void main(String[] args) throws Exception {
    Path classesDir = Paths.get(args[0]); String filter = args.length>1?args[1]:"";
    URLClassLoader cl = new URLClassLoader(new URL[]{classesDir.toUri().toURL()}, NexoraRunner.class.getClassLoader());
    List<String> names; try (Stream<Path> s = Files.walk(classesDir)) { names = s.filter(p->p.toString().endsWith("Test.class")).map(p->classesDir.relativize(p).toString().replace(File.separatorChar,'.').replaceAll("\\.class$","")).sorted().collect(Collectors.toList()); }
    int run=0, pass=0, fail=0, skip=0; List<String> failures = new ArrayList<>();
    Map<String,int[]> perClass = new TreeMap<>();
    for (String n : names) { if(!n.contains(filter)) continue; Class<?> c = cl.loadClass(n); if (Modifier.isAbstract(c.getModifiers())) continue;
      List<Method> tests = new ArrayList<>(), befores=new ArrayList<>(), afters=new ArrayList<>();
      for (Method m : c.getMethods()) { if(m.isAnnotationPresent(Test.class)) tests.add(m); if(m.isAnnotationPresent(Before.class)) befores.add(m); if(m.isAnnotationPresent(After.class)) afters.add(m); }
      tests.sort(Comparator.comparing(Method::getName)); int[] pc = perClass.computeIfAbsent(n, k->new int[3]);
      for (Method t : tests) { run++; Object inst = c.getDeclaredConstructor().newInstance(); List<TemporaryFolder> tfs=new ArrayList<>();
        try {
          for (Method m : c.getMethods()) if (m.isAnnotationPresent(Rule.class) && TemporaryFolder.class.isAssignableFrom(m.getReturnType())) { TemporaryFolder tf=(TemporaryFolder)m.invoke(inst); tf.create(); tfs.add(tf);} 
          for (Field f : c.getFields()) if (f.isAnnotationPresent(Rule.class)) { TemporaryFolder tf=(TemporaryFolder)f.get(inst); tf.create(); tfs.add(tf);} 
          for (Method b : befores) b.invoke(inst);
          Throwable thrown=null; try { t.invoke(inst); } catch (InvocationTargetException e) { thrown=e.getCause(); }
          for (Method a : afters) a.invoke(inst);
          Class<? extends Throwable> exp = t.getAnnotation(Test.class).expected();
          if (thrown instanceof Assume.AssumptionViolatedException) { skip++; pc[2]++; continue; }
          if (exp != Test.None.class) { if (thrown!=null && exp.isInstance(thrown)) { pass++; pc[0]++; } else { fail++; pc[1]++; failures.add(n+"."+t.getName()+" expected "+exp.getSimpleName()+" but "+thrown); } }
          else if (thrown==null) { pass++; pc[0]++; } else { fail++; pc[1]++; failures.add(n+"."+t.getName()+" -> "+thrown); if(!(thrown instanceof AssertionError)){ StringBuilder sb=new StringBuilder(); for(int i=0;i<Math.min(6,thrown.getStackTrace().length);i++) sb.append("\n      at ").append(thrown.getStackTrace()[i]); failures.add(sb.toString()); } }
        } catch (Throwable e) { fail++; pc[1]++; failures.add(n+"."+t.getName()+" [setup] -> "+e); }
        finally { for (TemporaryFolder tf: tfs) tf.delete(); }
      } }
    perClass.forEach((k,v)->System.out.printf("%-70s pass=%d fail=%d skip=%d%n", k, v[0], v[1], v[2]));
    System.out.println(); failures.forEach(System.out::println);
    System.out.printf("%nTOTAL run=%d pass=%d fail=%d skipped(assume)=%d%n", run, pass, fail, skip);
    System.exit(fail==0?0:1);
  }
}
