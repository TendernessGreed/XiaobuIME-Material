package com.xiaobuIME.material;

import java.io.*;
import java.util.*;
import java.util.zip.*;

// Java 管理 APK 文件生命周期。DEX 解析、跨文件匹配和歧义判断由 Rust 完成。
final class MaterialFinder implements Closeable {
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

    private final Iterator<String> paths;
    private ZipFile zip;
    private Enumeration<? extends ZipEntry> entries;

    private MaterialFinder(String[] sources) {
        paths=Arrays.asList(sources).iterator();
    }

    @Override public void close() throws IOException {
        if (zip!=null) zip.close();
        zip=null;
    }

    // 由 JNI 回调。一次只返回一个 DEX，读取失败时异常原样传给扫描线程。
    private byte[] nextDex() throws IOException {
        while (true) {
            if (zip==null || !entries.hasMoreElements()) {
                close();
                if (!paths.hasNext()) return null;
                zip=new ZipFile(paths.next());
                entries=zip.entries();
                continue;
            }
            ZipEntry e=entries.nextElement();
            if (!e.getName().matches("classes[0-9]*\\.dex")) continue;
            if (e.getSize()<112 || e.getSize()>40*1024*1024) throw new IOException("DEX 大小异常");
            byte[] bytes=new byte[(int)e.getSize()];
            try (DataInputStream in=new DataInputStream(zip.getInputStream(e))) {
                in.readFully(bytes);
            }
            return bytes;
        }
    }

    private static Ref ref(DataInputStream in) throws IOException {
        return in.readBoolean() ? new Ref(in.readUTF(),in.readUTF(),in.readUTF()) : null;
    }

    static Match find(String... paths) throws IOException {
        return findWithReport(null,paths);
    }

    static Match findWithReport(StringBuilder report,String... paths) throws IOException {
        byte[] result;
        try (MaterialFinder source=new MaterialFinder(paths)) {
            result=NativeCore.scan(source);
        }
        if (result==null) throw new IOException("DEX 格式或索引异常");
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(result));
        int gates=in.readInt(), checks=in.readInt(), corners=in.readInt(), styles=in.readInt(), factories=in.readInt();
        Ref factory=ref(in);
        List<FieldRef> fields=new ArrayList<>();
        for (int n=in.readInt(); n>0; n--) {
            Ref f=ref(in);
            fields.add(new FieldRef(f.owner,f.name,f.desc));
        }
        if (report!=null) report.append("DEX 候选：准入=").append(gates)
                .append(" 状态=").append(checks).append(" 背景=").append(corners)
                .append(" 样式=").append(styles).append(" 原生名单字段=").append(fields)
                .append("\nbgKeyboardBlur 工厂候选=").append(factories)
                .append(factory==null?"":" "+factory);
        Ref gate=ref(in);
        if (gate==null) return null;
        Match match=new Match(gate,ref(in),new ArrayList<>());
        match.allowlists.addAll(fields);
        for (int n=in.readInt(); n>0; n--) match.callers.add(ref(in));
        match.corners=ref(in);
        match.edge=ref(in);
        match.style=ref(in);
        if (in.available()!=0) throw new IOException("DEX 结果格式异常");
        return match;
    }
}
