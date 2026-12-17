package com.xiaobuIME.material;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.*;

// 两段各 1 MiB，整批切换，避免切断 UTF-8 字符。调用方在同一后台线程排队。
final class LogStore {
    static final int LIMIT=1024*1024;
    private final File old,current;
    LogStore(File dir) {
        old=new File(dir,"previous.log");
        current=new File(dir,"current.log");
    }
    void append(String batch) throws IOException {
        byte[] bytes=(batch+"\n").getBytes(StandardCharsets.UTF_8);
        if(bytes.length>LIMIT) throw new IOException("日志批次过大");
        if(current.length()+bytes.length>LIMIT) {
            Files.deleteIfExists(old.toPath());
            Files.move(current.toPath(),old.toPath());
        }
        try(FileOutputStream out=new FileOutputStream(current,true)) { out.write(bytes); }
    }
    String read() throws IOException {
        StringBuilder text=new StringBuilder();
        for(File file:new File[]{old,current}) if(file.isFile())
            text.append(new String(Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8));
        return text.toString();
    }
    void clear() throws IOException {
        Files.deleteIfExists(old.toPath());
        Files.deleteIfExists(current.toPath());
    }
    static String line(String level,String message) {
        return new SimpleDateFormat("MM-dd HH:mm:ss.SSS",Locale.ROOT).format(new Date())
                +" ["+level+"] "+message;
    }
    // 异常消息可能包含路径、包名或编辑器信息，仅读取异常类型和限定范围内的栈帧。
    static String failure(Throwable error) {
        StringBuilder out=new StringBuilder(error.getClass().getName());
        int count=0;
        for(StackTraceElement frame:error.getStackTrace()) {
            String name=frame.getClassName();
            if(!name.startsWith("com.xiaobuIME.material.") && !name.startsWith("com.oplus.")
                    && !name.startsWith("io.github.libxposed.")) continue;
            out.append("\n    ").append(name).append('#').append(frame.getMethodName())
                    .append(':').append(frame.getLineNumber());
            if(++count==6) break;
        }
        return out.toString();
    }
}
