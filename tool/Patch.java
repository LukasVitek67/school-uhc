import org.objectweb.asm.*;import org.objectweb.asm.tree.*;import java.nio.file.*;import java.util.*;
public class Patch{static final String P="cz/school/uhc/UhcPlugin",F="cz/school/uhc/MatchFixes";static int hits=0;
static MethodInsnNode st(String n,String d){hits++;return new MethodInsnNode(Opcodes.INVOKESTATIC,F,n,d,false);}
static MethodInsnNode ex(String n,String d){hits++;return new MethodInsnNode(Opcodes.INVOKESTATIC,"cz/school/uhc/UhcExtras",n,d,false);}
static InsnList li(AbstractInsnNode... a){InsnList l=new InsnList();for(var i:a)l.add(i);return l;}
static VarInsnNode al(int v){return new VarInsnNode(Opcodes.ALOAD,v);}
static String tx(String s){String r=s.replace("Odpojení = vyřazení.","Dlouhé odpojení = vyřazení.").replace("Po startu odpojení znamená vyřazení!","Po startu dlouhé odpojení znamená vyřazení!");if(!r.equals(s))hits++;return r;}
public static void main(String[] a)throws Exception{Path p=Path.of(a[0]);ClassReader r=new ClassReader(Files.readAllBytes(p));ClassNode n=new ClassNode();r.accept(n,0);
for(var f:n.fields)if(!f.name.equals("ADMIN")&&!f.name.equals("TAG")){f.access&=~Opcodes.ACC_PRIVATE;}
for(MethodNode m:n.methods){if(!m.name.startsWith("lambda")){m.access&=~Opcodes.ACC_PRIVATE;}
for(AbstractInsnNode i:m.instructions.toArray()){
if(i instanceof InvokeDynamicInsnNode d)for(int k=0;k<d.bsmArgs.length;k++)if(d.bsmArgs[k] instanceof String s)d.bsmArgs[k]=tx(s);
if(i instanceof MethodInsnNode c){
if(m.name.equals("begin")&&c.name.equals("setFallDistance"))m.instructions.insert(i,li(al(((VarInsnNode)i.getPrevious().getPrevious()).var),st("reset","(Lorg/bukkit/entity/Player;)V")));
if(m.name.equals("announce")&&c.name.equals("getPlayers")){m.instructions.insert(i,li(al(0),new FieldInsnNode(Opcodes.GETFIELD,P,"roster","Lcz/school/uhc/Roster;"),st("recipients","(Lorg/bukkit/World;Lcz/school/uhc/Roster;)Ljava/util/List;")));m.instructions.remove(i);m.maxStack=Math.max(m.maxStack,3);}
if(m.name.equals("quit")&&c.name.equals("out"))m.instructions.set(i,st("left","(L"+P+";Lorg/bukkit/entity/Player;)V"));}}
if(m.name.equals("join")){m.instructions.insert(li(al(0),al(1),st("returned","(L"+P+";Lorg/bukkit/event/player/PlayerJoinEvent;)V")));m.maxStack=Math.max(m.maxStack,2);}

String X="cz/school/uhc/UhcExtras",PL="L"+P+";",SN="Lorg/bukkit/command/CommandSender;";
if(m.name.equals("onEnable")){m.instructions.insert(li(al(0),ex("enable","("+PL+")V")));}
if(m.name.equals("enablePvp")){m.instructions.insert(li(al(0),ex("pvpStarted","("+PL+")V")));}
if(m.name.equals("setSpawn")){m.instructions.insert(li(al(1),ex("clearPlants","(Lorg/bukkit/entity/Player;)V")));}
if(m.name.equals("onCommand")){LabelNode q=new LabelNode();m.instructions.insert(li(al(0),al(1),al(4),ex("command","("+PL+SN+"[Ljava/lang/String;)Z"),new JumpInsnNode(Opcodes.IFEQ,q),new InsnNode(Opcodes.ICONST_1),new InsnNode(Opcodes.IRETURN),q,new FrameNode(Opcodes.F_SAME,0,null,0,null)));m.maxStack=Math.max(m.maxStack,3);}
if(m.name.equals("onTabComplete"))for(AbstractInsnNode i:m.instructions.toArray())if(i.getOpcode()==Opcodes.ARETURN){m.instructions.insertBefore(i,li(al(1),al(4),ex("tab","(Ljava/util/List;"+SN+"[Ljava/lang/String;)Ljava/util/List;")));m.maxStack=Math.max(m.maxStack,3);}
if(m.name.equals("finish"))m.instructions.insert(li(st("clear","()V")));}
System.out.println("zasahu "+hits);if(hits!=12)throw new Error("cekano 12");ClassWriter w=new ClassWriter(0);n.accept(w);Files.write(p,w.toByteArray());System.out.println("patched");}}
