package com.xiaobuIME.material;

import java.io.*;
import java.nio.file.*;
import java.util.zip.*;
import java.nio.charset.StandardCharsets;

public class LogTest {
    public static void main(String[] args) throws Exception {
        File dir=Files.createTempDirectory("xiaobu-log-test").toFile();
        LogStore store=new LogStore(dir);
        try {
            String payload="测试".repeat(110000);
            for(int i=1;i<=4;i++) store.append(i+payload);
            String text=store.read();
            if(!text.equals("3"+payload+"\n4"+payload+"\n") || text.getBytes(StandardCharsets.UTF_8).length>2*LogStore.LIMIT)
                throw new AssertionError("轮转或 UTF-8 异常");
            store.clear();
            if(!store.read().isEmpty()) throw new AssertionError("清空失败");
            if(LogStore.failure(new Exception("敏感内容")).contains("敏感内容")) throw new AssertionError("异常泄漏");
            byte[] input=("其他模块 敏感内容\n12:34:56.123 XiaobuMaterial 未接入输入法服务 /private/secret\n"+
                "java.lang.IllegalStateException: secret\n").getBytes(StandardCharsets.UTF_8);
            String direct=LspImport.read(new ByteArrayInputStream(input));
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(ZipOutputStream zip=new ZipOutputStream(bytes)) {
                zip.putNextEntry(new ZipEntry("log/modules_01.log"));
                zip.write(input);
            }
            String zipped=LspImport.read(new ByteArrayInputStream(bytes.toByteArray()));
            if(!direct.equals(zipped) || !direct.contains("12:34:56.123") || !direct.contains("未接入输入法服务")
                    || !direct.contains("IllegalStateException") || direct.contains("secret") || direct.contains("敏感内容"))
                throw new AssertionError("导入摘要不符合预期");
            System.out.println("Log rotation, UTF-8, clear, redaction and LSPosed text/ZIP tests passed");
        } finally {
            store.clear();
            Files.delete(dir.toPath());
        }
    }
}
