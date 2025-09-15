package com.example.myapplication;

public final class NetUtils {
    private NetUtils() {}

    public enum Mode { EMULATOR1_LOCAL, EMULATOR2 }

    // Выбери режим под свой сценарий
    public static final Mode MODE = Mode.EMULATOR2;

    public static String host() {
        switch (MODE) {
            case EMULATOR1_LOCAL: return "127.0.0.1";  // client and server
            case EMULATOR2:       return "10.0.2.2";   // second client
            default:              return "127.0.0.1";
        }
    }

    public static int port() {
        switch (MODE) {
            case EMULATOR1_LOCAL: return 6000; // server
            case EMULATOR2:       return 5600; // client
            default:              return 6000;
        }
    }
}
