package org.junit.rules;
import java.io.*; import java.nio.file.*; import java.util.Comparator;
public class TemporaryFolder {
  private File root;
  public void create() throws IOException { root = Files.createTempDirectory("nexora-test").toFile(); }
  public void delete() { if(root==null) return; try { Files.walk(root.toPath()).sorted(Comparator.reverseOrder()).forEach(p->p.toFile().delete()); } catch(IOException e){} }
  public File getRoot(){ return root; }
  public File newFolder() throws IOException { return Files.createTempDirectory(root.toPath(),"d").toFile(); }
  public File newFolder(String n) throws IOException { File f=new File(root,n); if(!f.mkdirs()) throw new IOException("mkdir "+n); return f; }
  public File newFile() throws IOException { return File.createTempFile("f",".tmp",root); }
  public File newFile(String n) throws IOException { File f=new File(root,n); if(!f.createNewFile()) throw new IOException("exists "+n); return f; }
}
