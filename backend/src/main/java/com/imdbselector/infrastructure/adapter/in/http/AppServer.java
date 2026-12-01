package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.infrastructure.config.AppAssembler;
import com.imdbselector.infrastructure.config.AppConfig;

public final class AppServer {
    public static void main(String[] args) {
        AppConfig config = AppConfig.load();
        AppAssembler assembler = new AppAssembler(config);
        Runtime.getRuntime().addShutdownHook(new Thread(assembler::close));
        assembler.javalin().start(config.server().port());
    }
}
