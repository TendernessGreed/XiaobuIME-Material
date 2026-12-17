package com.xiaobuIME.material;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.nio.charset.StandardCharsets;
import java.util.regex.*;

// 不解压到磁盘，不复制原始行、系统路径或其他模块信息。
final class LspImport {
    private static final String[] KNOWN={"未接入输入法服务","状态接收器不可用","未找到唯一的原生材质应用判断",
        "保留原生材质参数","保留原生圆角","宿主接口不匹配","未定位到唯一键盘背景","键盘圆角已接入"};
    private static final Pattern TIME=Pattern.compile("\\b\\d{2}:\\d{2}:\\d{2}(?:[.,]\\d{1,3})?");
    private static final Pattern ERROR=Pattern.compile("\\b(?:[A-Za-z]+\\.)*([A-Za-z]+(?:Exception|Error))\\b");
    private final StringBuilder output=new StringBuilder();
    private int remaining=16*1024*1024;
    private boolean follow;

    static String read(InputStream input) throws IOException {
        LspImport scan=new LspImport();
        BufferedInputStream source=new BufferedInputStream(input);
        source.mark(4);
        boolean zip=source.read()=='P' && source.read()=='K';
        source.reset();
        if(zip) {
            try(ZipInputStream entries=new ZipInputStream(source)) {
                for(int i=0;i<80 && scan.remaining>0 && scan.output.length()<18000;i++) {
                    ZipEntry entry=entries.getNextEntry();
                    if(entry==null) break;
                    String name=entry.getName().toLowerCase(Locale.ROOT);
                    scan.scan(entries,name.endsWith(".txt") || name.contains(".log") || name.contains("module"));
                }
            }
        } else scan.scan(source,true);
        return scan.output.toString();
    }

    private void scan(InputStream stream,boolean text) throws IOException {
        follow=false;
        byte[] buf=new byte[8192];
        ByteArrayOutputStream line=new ByteArrayOutputStream();
        while(remaining>0 && output.length()<18000) {
            int n=stream.read(buf,0,Math.min(remaining,buf.length));
            if(n<0) break;
            remaining-=n;
            if(!text) continue;
            for(int i=0;i<n;i++) {
                if(buf[i]=='\n') { accept(line);line.reset(); }
                else if(line.size()<4096) line.write(buf[i]);
            }
        }
        if(line.size()>0) accept(line);
    }

    private void accept(ByteArrayOutputStream bytes) {
        if(output.length()>=18000) return;
        String line=new String(bytes.toByteArray(),StandardCharsets.UTF_8);
        boolean tagged=line.contains("XiaobuMaterial") || line.contains("com.xiaobuIME.material");
        if(!tagged && !follow) return;
        follow=tagged;
        String label=null;
        for(String key:KNOWN) if(line.contains(key)) { label=key; break; }
        Matcher error=ERROR.matcher(line);
        if(error.find()) label=(label==null?"异常":label)+" "+error.group(1);
        if(label==null && tagged) {
            String lower=line.toLowerCase(Locale.ROOT);
            label=lower.contains("fail")?"加载或运行失败":lower.contains("load")?"加载事件":"模块相关事件";
        }
        if(label==null) return;
        Matcher time=TIME.matcher(line);
        output.append("[LSP 导入] ").append(time.find()?time.group():"时间未知").append(' ').append(label).append('\n');
    }
}
