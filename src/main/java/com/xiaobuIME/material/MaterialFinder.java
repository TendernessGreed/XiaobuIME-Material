package com.xiaobuIME.material;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

// 根据宿主 DEX 中的签名、字段、调用关系识别材质判断，不依赖混淆后的类名。
final class MaterialFinder {
    private static final String PARAM="Lcom/oplus/graphics/OplusBlurParam;";
    private static final String EDITOR = "Landroid/view/inputmethod/EditorInfo;";
    private static final String GATE = "(" + EDITOR + ")Z";
    private static final String APPLY = "(" + EDITOR + "Z)V";
    private static final List<String> MARKERS = Arrays.asList("com.heytap.quicksearchbox",
            "com.android.settings","com.android.contacts","com.coloros.filemanager",
            "com.oplus.tips","com.heytap.market","mms_keyboard_material_adapted");

    static final class Ref {
        final String owner, name, desc;
        Ref(String type, String name, String desc) {
            this.owner = type.substring(1,type.length()-1).replace('/','.');
            this.name = name;
            this.desc = desc;
        }
        public String toString() { return owner + "#" + name + desc; }
        public boolean equals(Object other) {
            return other instanceof Ref && toString().equals(other.toString());
        }
        public int hashCode() { return toString().hashCode(); }
    }

    static final class FieldRef {
        final String owner, name, type;
        FieldRef(String type, String name, String descriptor) {
            this.owner=(type.startsWith("L") && type.endsWith(";")
                    ? type.substring(1,type.length()-1) : type).replace('/','.');
            this.name=name; this.type=descriptor;
        }
        public String toString() { return owner+"#"+name+":"+type; }
        public boolean equals(Object other) {
            return other instanceof FieldRef && toString().equals(other.toString());
        }
        public int hashCode() { return toString().hashCode(); }
    }

    static final class Match {
        Ref corners, edge, style;
        final Ref gate, check;
        final List<Ref> callers;
        final List<FieldRef> allowlists = new ArrayList<>();
        Match(Ref g, Ref c, List<Ref> list) { gate=g; check=c; callers=list; }
    }

    private static final class Index {
        final Set<Ref> factories = new HashSet<>();
        final Set<Ref> styles = new HashSet<>();
        final Set<Ref> corners = new HashSet<>();
        final Map<Ref,Ref> edges = new HashMap<>();
        final Map<Ref,Integer> gates = new HashMap<>();
        final Map<Ref,Set<Ref>> callers = new HashMap<>();
        final Set<Ref> blur = new HashSet<>(), theme = new HashSet<>();
        final Map<Ref,Set<Ref>> checks = new HashMap<>();
        final Set<FieldRef> allowlists = new LinkedHashSet<>();

        Match finish() {
            Ref match = null;
            List<Ref> list = new ArrayList<>();
            for (Ref gate : gates.keySet()) {
                Set<Ref> sites = callers.get(gate);
                if (sites == null || sites.isEmpty()) continue;
                // 必须有材质调用上下文，或明确的系统名单和成对的应用/刷新路径。
                boolean direct = !Collections.disjoint(sites,blur);
                boolean pair = false;
                for (Ref a : sites) for (Ref b : sites)
                    if (a.owner.equals(b.owner) && APPLY.equals(a.desc) && "(ZZ)V".equals(b.desc)) pair = true;
                if (!direct && !(pair && gates.get(gate) >= 3)) continue;
                if (match != null) return null;
                match = gate;
                list.addAll(sites);
            }
            if (match == null) return null;
            Set<Ref> readers = new HashSet<>();
            for (Ref reader : checks.keySet()) for (Ref t : theme)
                if (reader.owner.equals(t.owner) && checks.get(reader).contains(t)) readers.add(reader);
            Match result=new Match(match, readers.size()==1 ? readers.iterator().next() : null, list);
            result.allowlists.addAll(allowlists);
            if (corners.size()==1) result.corners=corners.iterator().next();
            result.edge=edges.get(result.corners);
            if (result.corners!=null) {
                for (Ref style:styles) if (style.owner.equals(result.corners.owner)) {
                    if (result.style!=null) { result.style=null; break; }
                    result.style=style;
                }
            }
            return result;
        }
    }

    static Match find(String... paths) throws IOException {
        return findWithReport(null,paths);
    }
    static Match findWithReport(StringBuilder report,String... paths) throws IOException {
        Index index = new Index();
        for (String path : paths) try (ZipFile zip = new ZipFile(path)) {
            Enumeration<? extends ZipEntry> files = zip.entries();
            while (files.hasMoreElements()) {
                ZipEntry e = files.nextElement();
                if (!e.getName().matches("classes[0-9]*\\.dex")) continue;
                if (e.getSize() < 112 || e.getSize() > 40*1024*1024) throw new IOException("DEX 大小异常");
                byte[] bytes = new byte[(int)e.getSize()];
                try (DataInputStream in = new DataInputStream(zip.getInputStream(e))) {
                    in.readFully(bytes);
                }
                new MaterialFinder(bytes).scan(index);
            }
        }
        if(report!=null) report.append("DEX 候选：准入=").append(index.gates.size())
                .append(" 状态=").append(index.checks.size()).append(" 背景=").append(index.corners.size())
                .append(" 样式=").append(index.styles.size()).append(" 原生名单字段=").append(index.allowlists)
                .append("\nbgKeyboardBlur 工厂候选=").append(index.factories.size())
                .append(index.factories.size()==1?" "+index.factories.iterator().next():"");
        return index.finish();
    }

    private final byte[] data;
    private final int strings, types, protos, fields, methods;
    private int cursor;
    private MaterialFinder(byte[] b) throws IOException {
        data=b;
        if (i32(0)!=0x0a786564 || i32(36)!=112 || i32(32)!=b.length) throw new IOException("不支持的 DEX");
        strings=i32(60); types=i32(68); protos=i32(76); fields=i32(84); methods=i32(92);
    }
    private int u8(int p) { return data[p]&255; }
    private int u16(int p) { return u8(p) | (u8(p+1)<<8); }
    private int i32(int p) { return u16(p) | (u16(p+2)<<16); }
    private int leb() {
        int v=0;
        for (int n=0;n<=28;n+=7) {
            int b=u8(cursor++);
            v |= (b&127)<<n;
            if (b<128) return v;
        }
        throw new IllegalArgumentException("DEX 索引异常");
    }
    private String str(int id) {
        int p=i32(strings+4*id);
        while ((u8(p++)&128)!=0) {}
        int end=p;
        while (end-p<256 && u8(end)!=0) end++;
        return new String(data,p,end-p,StandardCharsets.UTF_8);
    }
    private String type(int id) { return str(i32(types+4*id)); }
    private Ref ref(int id, String desc) {
        int p=methods+8*id;
        return new Ref(type(u16(p)),str(i32(p+4)),desc);
    }

    private void scan(Index index) {
        // 先过滤原型表，再分别遍历直接方法与虚方法。状态读取只考虑静态方法。
        String[] sig = new String[i32(72)];
        for (int i=0;i<sig.length;i++) {
            int p=protos+12*i;
            String ret=type(i32(p+4));
            if(PARAM.equals(ret) && i32(p+8)==0) sig[i]="()"+PARAM;
            if (!ret.equals("Z") && !ret.equals("V")) continue;
            int off=i32(p+8), count=off==0?0:i32(off);
            if (count>2) continue;
            StringBuilder b=new StringBuilder("(");
            for (int k=0;k<count;k++) b.append(type(u16(off+4+2*k)));
            String desc=b.append(')').append(ret).toString();
            if ("()V".equals(desc) || GATE.equals(desc) || APPLY.equals(desc) || "(ZZ)V".equals(desc)
                    || "()Z".equals(desc) || ("("+EDITOR+")V").equals(desc)) sig[i]=desc;
        }
        for (int i=0;i<i32(96);i++) {
            cursor=i32(i32(100)+32*i+24);
            if (cursor==0) continue;
            int fieldCount=leb()+leb(), direct=leb();
            int virtual=leb();
            for (int n=0;n<fieldCount;n++) {leb(); leb();}
            int id=0;
            for (int n=0;n<direct+virtual;n++) {
                if (n==direct) id=0;
                id+=leb();
                int access=leb(), code=leb();
                if (code==0) continue;
                String desc=sig[u16(methods+8*id+2)];
                if ((access&8)==0 && "()Z".equals(desc)) continue;
                if ("()V".equals(desc)) {
                    if ((access&8)==0) inspectCorners(index,id,code);
                } else if (desc!=null) inspect(index,id,desc,code,sig);
            }
        }
    }

    // 指令长度以 16 位代码单元计，避免把常量操作数或 switch 数据当作指令。
    private void inspectCorners(Index index,int id,int code) {
        int p=code+16,end=p+2*i32(code+12);
        boolean root=false,keyboard=false,params=false,radius=false,drawable=false;
        Ref edge=null;
        while (p<end) {
            int op=u8(p), size=width(p);
            if (size<1 || size>(end-p)/2) return;
            if (op==0x76 && u8(p+1)==7) {
                int target=methods+8*u16(p+2);
                int parameterList=i32(protos+12*u16(target+2)+8);
                if (parameterList!=0 && i32(parameterList)==6 && "<init>".equals(str(i32(target+4)))
                        && "Landroid/view/ViewGroup;".equals(type(u16(parameterList+4)))
                        && "Z".equals(type(u16(parameterList+6)))) {
                    boolean floats=true;
                    for (int k=0;k<4;k++) floats &= "F".equals(type(u16(parameterList+8+k*2)));
                    if (floats) edge=ref(u16(p+2),"(Landroid/view/ViewGroup;ZFFFF)V");
                }
            }
            if (op==0x6e || op==0x74) {
                int target=methods+8*u16(p+2);
                String name=str(i32(target+4));
                if ("Lcom/oplus/view/ViewRootManager;".equals(type(u16(target)))) {
                    params |= name.equals("setBlurParams");
                    radius |= name.equals("setBlurRadius");
                    drawable |= name.equals("getBackgroundBlurDrawable");
                }
                if ("setCornerRadius".equals(name) && "Lcom/oplus/view/ViewRootManager;".equals(type(u16(target)))) root=true;
                if ("getKbBackgroundView".equals(name) || name.startsWith("getBlurDelegateKbLayout")) keyboard=true;
            }
            p+=size*2;
        }
        if (params && radius && drawable) index.styles.add(ref(id,"()V"));
        if (root && keyboard) {
            Ref writer=ref(id,"()V");
            index.corners.add(writer);
            if (edge!=null) index.edges.put(writer,edge);
        }
    }

    private int width(int p) {
        int op=u8(p);
        if (op==0) {
            switch (u8(p+1)) {
                case 1: return 4+2*u16(p+2);
                case 2: return 2+4*u16(p+2);
                case 3: return 4+(u16(p+2)*i32(p+4)+1)/2;
                default: return 1;
            }
        }
        if (op==0x18) return 5;
        if (op==0xfa || op==0xfb) return 4;
        if (op==3 || op==6 || op==9 || op==0x14 || op==0x17 || op==0x1b ||
            (op>=0x24 && op<=0x26) || (op>=0x2a && op<=0x2c) ||
            (op>=0x6e && op<=0x72) || (op>=0x74 && op<=0x78) || op==0xfc || op==0xfd) return 3;
        if (op==2 || op==5 || op==8 || (op>=0x13 && op<=0x1c) || op==0x1f || op==0x20 ||
            op==0x22 || op==0x23 || op==0x29 || (op>=0x2d && op<=0x3d) ||
            (op>=0x44 && op<=0x6d) || (op>=0x90 && op<=0xaf) ||
            (op>=0xd0 && op<=0xe2) || op>=0xfe) return 2;
        return 1;
    }

    private void inspect(Index index,int id,String desc,int code,String[] sig) {
        int p=code+16, end=p+2*i32(code+12);
        if (end<p || end>data.length) throw new IllegalArgumentException("DEX 方法长度异常");
        boolean gate=GATE.equals(desc), query="()Z".equals(desc);
        boolean allowlistMethod=APPLY.equals(desc), allowlistLogA=false, allowlistLogB=false;
        Set<FieldRef> staticFields=null;
        boolean pkg=false, blur=false, key=false, mode=false, flag=false, value=false;
        int score=0;
        Set<Ref> calls=null;
        while (p<end) {
            int op=u8(p), size=width(p);
            if (size<1 || size>(end-p)/2) throw new IllegalArgumentException("DEX 指令长度异常");
            if (op==0x1a || op==0x1b) {
                String s=str(op==0x1a?u16(p+2):i32(p+2));
                if ("bgKeyboardBlur".equals(s) && desc.endsWith(PARAM)) index.factories.add(ref(id,desc));
                if (gate && MARKERS.contains(s)) score++;
                if (s.contains("applyBlurEnable") || s.contains("set blurAppEnable") || s.contains("blur UI refresh")) blur=true;
                if (allowlistMethod) {
                    if ("applyBlurEnable pkg=".equals(s)) allowlistLogA=true;
                    if (" blurApp=".equals(s)) allowlistLogB=true;
                }
                if (s.equals("key_day_night_mode")) key=true;
                if (s.equals("MODE_FOLLOW_SYS")) mode=true;
            } else if (gate && op==0x54) {
                int field=fields+8*u16(p+2);
                if ("packageName".equals(str(i32(field+4))) && EDITOR.equals(type(u16(field)))) pkg=true;
            } else if (allowlistMethod && op==0x62) {
                int field=fields+8*u16(p+2);
                if (staticFields==null) staticFields=new LinkedHashSet<>();
                staticFields.add(new FieldRef(type(u16(field)),str(i32(field+4)),type(u16(field+2))));
            } else if ((op>=0x6e && op<=0x72) || (op>=0x74 && op<=0x78)) {
                int target=u16(p+2);
                if (query && "getValue".equals(str(i32(methods+8*target+4)))) value=true;
                String proto=sig[u16(methods+8*target+2)];
                if ((query?"()Z":GATE).equals(proto)) {
                    if (calls==null) calls=new HashSet<>();
                    calls.add(ref(target,proto));
                }
            } else if (query && op==0x63) flag=true;
            p+=2*size;
        }
        if (gate && pkg) index.gates.put(ref(id,desc),score);
        if (query && key && mode) index.theme.add(ref(id,desc));
        if (allowlistMethod && allowlistLogA && allowlistLogB && staticFields!=null) index.allowlists.addAll(staticFields);
        if (calls==null) return;
        Ref site=ref(id,desc);
        if (query) {
            if (flag && value) index.checks.put(site,calls);
        } else if (!gate) {
            if (blur) index.blur.add(site);
            for (Ref target : calls) index.callers.computeIfAbsent(target,k->new HashSet<>()).add(site);
        }
    }
}
