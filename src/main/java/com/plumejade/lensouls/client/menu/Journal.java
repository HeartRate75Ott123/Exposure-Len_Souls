package com.plumejade.lensouls.client.menu;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;

/** Plain text pack notes. A complete, valid header is required before replacing the live page. */
record Journal(String version, List<URI> sites, String body) {
    static final String DEFAULT = """
            version=v0.2.5-Beta
            bbsmc=https://bbsmc.net/modpack/minecraft-photo-wanderer
            xyebbs=https://www.xyebbs.com/resources/41799
            ifdian=https://ifdian.net/a/heartRate75PlumeJade
            ---
            # 摄影奇境
            Photo Wanderer  /  Plume Jade

            # 更新日志
            暂无更新记录。
            """;

    static Journal parse(String content) {
        String[] lines=content.replaceFirst("^\uFEFF","").split("\\R",6);
        if(lines.length!=6 || !lines[4].trim().equals("---") || lines[5].isBlank())
            throw new IllegalArgumentException("请保留分隔线与正文");
        var header=new java.util.Properties();
        for(int i=0;i<4;i++) {
            int sep=lines[i].indexOf('=');
            if(sep<=0) throw new IllegalArgumentException("请检查前四行的等号");
            header.setProperty(lines[i].substring(0,sep).trim(),lines[i].substring(sep+1).trim());
        }
        String version=header.getProperty("version","");
        if(version.isBlank() || version.length()>64) throw new IllegalArgumentException("请检查版本号");
        var sites=List.of("bbsmc","xyebbs","ifdian").stream().map(key->{
            URI uri=URI.create(header.getProperty(key,""));
            if(!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost()==null || uri.getUserInfo()!=null)
                throw new IllegalArgumentException("请检查链接");
            return uri;
        }).toList();
        return new Journal(version,sites,lines[5]);
    }

    static String read(Path file) throws IOException {
        if(Files.notExists(file)) {
            Files.createDirectories(file.getParent());
            Files.writeString(file,DEFAULT,StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW);
        }
        if(Files.size(file)>262144) throw new IOException("日志超过 256 KiB");
        return Files.readString(file,StandardCharsets.UTF_8);
    }
}
