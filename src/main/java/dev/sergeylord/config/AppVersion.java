package dev.sergeylord.config;

import java.io.InputStream;
import java.util.Properties;

/** Текущая версия приложения (из version.properties при сборке). */
public final class AppVersion {

    private static final String FALLBACK = "0.0.0";

    private AppVersion() {
    }

    public static String current() {
        try (InputStream in = AppVersion.class.getResourceAsStream("/dev/sergeylord/version.properties")) {
            if (in == null) {
                return FALLBACK;
            }
            Properties p = new Properties();
            p.load(in);
            String v = p.getProperty("version", FALLBACK).trim();
            if (v.isBlank() || v.contains("@VERSION")) {
                return FALLBACK;
            }
            return v;
        } catch (Exception e) {
            return FALLBACK;
        }
    }
}
